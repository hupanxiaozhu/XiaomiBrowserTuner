package com.hupan.hookbrowser.sync

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.os.SystemClock
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.Xp
import org.json.JSONArray
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * 2.5.1：走小米浏览器自带的「WebView 密码 → 「密码」App」迁移通道。
 *
 * ## 背景
 * 浏览器 20.34 的 `MiuiPasswordUIView.insertPasswordEntryForTesting` 依赖的 JNI 已被裁掉，
 * 无法再把密码写进 WebView 密码库。但浏览器里的迁移链路还在：
 *
 *   Login Data（logins 表） → updateEncryptedField() 调 HyperWeb.getStatics()
 *   .getDecryptPassword(byte[]) 得到明文 decrypt_password_value → 整库 AES 加密
 *   → content://com.miui.passwords.importer.provider → 密码 App D2.b.m 入库
 *
 * ## 做法
 *  1. 直接把 Edge 密码写进 `app_miui_webview/Default/Login Data` 的 `logins` 表，
 *     `password_value` 存 `HBPLAIN:` + 明文（其余字段按 Chromium 表结构填齐）；
 *  2. hook `com.android.webview.chromium.MiuiStatics#getDecryptPassword([B)` 的 before：
 *     看到 `HBPLAIN:` 前缀就直接返回明文，不调用原 JNI；其它值照常走原逻辑；
 *  3. 清零浏览器 `MigrationPreferences.migration_attempt_count`，调用
 *     `DataMigrationExecutorService.startDataMigration(ctx)`；
 *  4. 轮询该计数变成 10（`DataMigrationHelper.markTransferDataDone` 在密码 App
 *     确认导入后写入）→ 成功；随后删除 Login Data 里的临时 HBPLAIN 行并记录去重签名。
 *
 * 「密码」App 进程里的 `D2.b.l` 放行钩子见 [PasswordsAppHook]（旧迁移计数为 10 时放行）。
 */
internal object XiaomiPasswords {

    private const val MAGIC = "HBPLAIN:"
    private val MAGIC_BYTES = MAGIC.toByteArray(Charsets.UTF_8)
    private const val MAGIC_HEX = "4842504C41494E3A" // "HBPLAIN:" 的 hex
    private const val CLS_STATICS = "com.android.webview.chromium.MiuiStatics"
    private const val CLS_EXECUTOR =
        "com.android.webview.chromium.autofill.migration.DataMigrationExecutorService"
    private const val CLS_MIGRATION_MANAGER =
        "com.android.webview.chromium.autofill.migration.DataMigrationManager"
    private const val MIG_PREFS = "MigrationPreferences"
    private const val KEY_ATTEMPTS = "migration_attempt_count"
    private const val KEY_SIGS = "imported_password_sigs"
    // 594 条逐条经安全芯片加密，首次迁移可能较久；给足 60 秒
    private const val TIMEOUT_MS = 60_000L
    private const val WEBKIT_EPOCH_DELTA_MS = 11644473600000L

    private const val CREATE_LOGINS_SQL =
        "CREATE TABLE IF NOT EXISTS logins (" +
            "origin_url VARCHAR NOT NULL, action_url VARCHAR, username_element VARCHAR, " +
            "username_value VARCHAR, password_element VARCHAR, password_value BLOB, " +
            "submit_element VARCHAR, signon_realm VARCHAR NOT NULL, date_created INTEGER NOT NULL, " +
            "blacklisted_by_user INTEGER NOT NULL, scheme INTEGER NOT NULL, password_type INTEGER, " +
            "times_used INTEGER, form_data BLOB, display_name VARCHAR, icon_url VARCHAR, " +
            "federation_url VARCHAR, skip_zero_click INTEGER, generation_upload_status INTEGER, " +
            "possible_username_pairs BLOB, id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "date_last_used INTEGER NOT NULL DEFAULT 0, moving_blocked_for BLOB, " +
            "date_password_modified INTEGER NOT NULL DEFAULT 0, sender_email VARCHAR, " +
            "sender_name VARCHAR, date_received INTEGER, " +
            "sharing_notification_displayed INTEGER NOT NULL DEFAULT 0, " +
            "keychain_identifier BLOB, sender_profile_image_url VARCHAR, " +
            "UNIQUE (origin_url, username_element, username_value, password_element, signon_realm))"

    private class Entry(val sig: String, val url: String, val user: String, val pass: String)

    private val hooked = AtomicBoolean(false)
    private val decryptHits = AtomicInteger(0)

    /** 在浏览器进程里安装 getDecryptPassword 钩子（幂等）。 */
    fun install(cl: ClassLoader) {
        if (!hooked.compareAndSet(false, true)) return
        val cls = Xp.findClass(CLS_STATICS, cl)
        if (cls == null) {
            hooked.set(false)
            XLog.i("密码迁移：未找到 $CLS_STATICS，解密钩子未安装")
            return
        }
        val n = Hooks.hookAll(cls, "getDecryptPassword") { call ->
            val b = call.args.firstOrNull() as? ByteArray ?: return@hookAll
            if (startsWithMagic(b)) {
                val hit = decryptHits.incrementAndGet()
                if (hit == 1 || hit % 100 == 0) {
                    XLog.i("密码迁移：getDecryptPassword 命中 $hit 次")
                }
                call.result = String(b, MAGIC_BYTES.size, b.size - MAGIC_BYTES.size, Charsets.UTF_8)
            }
        }
        if (n > 0) {
            XLog.i("密码迁移：getDecryptPassword 钩子已安装（$n 个重载）")
        } else {
            hooked.set(false)
            XLog.i("密码迁移：getDecryptPassword 未挂上")
        }
        // 2.5.4 诊断：记录浏览器迁移各阶段结果
        runCatching {
            Hooks.hookAfter(cl, CLS_MIGRATION_MANAGER, "fetchImporterTransferData") { call ->
                XLog.i("密码迁移：fetchImporterTransferData -> ${bundleSummary(call.result as? Bundle)}")
            }
            Hooks.hookAfter(cl, CLS_MIGRATION_MANAGER, "updateEncryptedField") { call ->
                XLog.i("密码迁移：updateEncryptedField -> ${call.result}")
            }
            Hooks.hookAfter(cl, CLS_MIGRATION_MANAGER, "encryptDatabase") { call ->
                val f = call.result as? File
                XLog.i("密码迁移：encryptDatabase -> ${f?.name} (${f?.length() ?: -1} bytes)")
            }
            Hooks.hookAfter(cl, CLS_MIGRATION_MANAGER, "transferData") { call ->
                XLog.i("密码迁移：transferData 完成")
            }
            Hooks.hookAfter(cl, CLS_MIGRATION_MANAGER, "startMigration") { call ->
                XLog.i("密码迁移：startMigration 返回")
            }
        }.onFailure { XLog.v { "迁移诊断钩子安装失败：${it.javaClass.simpleName}" } }
    }

    private fun startsWithMagic(b: ByteArray): Boolean {
        if (b.size < MAGIC_BYTES.size) return false
        for (i in MAGIC_BYTES.indices) if (b[i] != MAGIC_BYTES[i]) return false
        return true
    }

    /**
     * 在后台线程调用。返回 true 表示迁移完成（或没有新密码），可记录文件哈希。
     */
    fun import(
        ctx: Context,
        cl: ClassLoader,
        items: JSONArray,
        prefs: SharedPreferences,
    ): Boolean {
        install(cl)

        val sigs = HashSet(prefs.getStringSet(KEY_SIGS, emptySet()).orEmpty())
        val seen = HashSet<String>()
        val pending = ArrayList<Entry>()
        var skipped = 0
        var empty = 0
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            val user = o.optString("username")
            val pass = o.optString("password")
            if (pass.isEmpty()) {
                empty++
                continue
            }
            val sig = SyncContract.sha256(url + "\u0000" + user + "\u0000" + pass)
            if (sig in sigs || !seen.add(sig)) {
                skipped++
                continue
            }
            pending.add(Entry(sig, url, user, pass))
        }
        if (pending.isEmpty()) {
            XLog.i("密码迁移：无新增（已导入/重复 $skipped 条，空密码 $empty 条）")
            return true
        }

        val dbPath = resolveLoginDataPath(ctx, cl)
        if (dbPath == null) {
            XLog.i("密码迁移：无法确定 Login Data 路径")
            return false
        }
        val existed = File(dbPath).isFile
        val moduleOwned = !existed || !hasMetaTable(dbPath)
        if (!existed) XLog.i("密码迁移：Login Data 不存在，创建最小库（$dbPath）")
        if (!writePlainRows(dbPath, pending, createIfMissing = !existed)) return false
        XLog.i("密码迁移：已写入 Login Data 临时行 ${pending.size} 条，准备触发原生迁移")

        val migPrefs = ctx.getSharedPreferences(MIG_PREFS, Context.MODE_PRIVATE)
        migPrefs.edit().putInt(KEY_ATTEMPTS, 0).apply()
        val execCls = Xp.findClass(CLS_EXECUTOR, cl)
        if (execCls == null) {
            XLog.i("密码迁移：未找到 $CLS_EXECUTOR")
            return false
        }
        val should = runCatching {
            execCls.getMethod("shouldMigration", Context::class.java).invoke(null, ctx) as? Boolean
        }.getOrNull()
        XLog.i("密码迁移：shouldMigration=$should（attempt_count 已清零）")
        if (should == false) return false
        val start = runCatching {
            execCls.getMethod("startDataMigration", Context::class.java).invoke(null, ctx)
        }
        if (start.isFailure) {
            XLog.e("密码迁移：startDataMigration 调用失败", start.exceptionOrNull())
            return false
        }

        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        var attempts = 0
        while (SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(400L)
            attempts = migPrefs.getInt(KEY_ATTEMPTS, 0)
            if (attempts >= 10) break
        }
        if (attempts < 10) {
            XLog.i("密码迁移：${TIMEOUT_MS / 1000} 秒内未完成（attempt=$attempts），" +
                "临时行保留，下次同步重试")
            return false
        }

        if (moduleOwned) deleteLoginData(dbPath) else cleanupPlainRows(dbPath)
        for (e in pending) sigs.add(e.sig)
        prefs.edit().putStringSet(KEY_SIGS, sigs).apply()
        XLog.i("密码迁移：成功（attempt=$attempts），已入库 ${pending.size} 条并清理临时行")
        return true
    }

    private fun resolveLoginDataPath(ctx: Context, cl: ClassLoader): String? {
        val fromNative = runCatching {
            val hyper = Xp.findClass("hyper.webkit.HyperWeb", cl)
            val statics = Xp.callStatic(hyper, "getStatics")
            Xp.call(statics, "getPasswordLoginDataBase") as? String
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (fromNative != null) return fromNative
        return File(ctx.applicationInfo.dataDir, "app_miui_webview/Default/Login Data").absolutePath
    }

    private fun writePlainRows(dbPath: String, pending: List<Entry>, createIfMissing: Boolean): Boolean {
        return try {
            val file = File(dbPath)
            if (createIfMissing) file.parentFile?.mkdirs()
            val db = if (file.isFile) {
                SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READWRITE)
            } else {
                SQLiteDatabase.openOrCreateDatabase(file, null)
            }
            try {
                // PRAGMA 有返回值，execSQL 会抛「只能 query」，必须走 rawQuery
                db.rawQuery("PRAGMA busy_timeout = 5000", null).use { it.moveToFirst() }
                db.execSQL(CREATE_LOGINS_SQL)
                db.beginTransaction()
                try {
                    db.execSQL(
                        "DELETE FROM logins WHERE hex(password_value) LIKE ?",
                        arrayOf(MAGIC_HEX + "%"),
                    )
                    val webkitNow = (System.currentTimeMillis() + WEBKIT_EPOCH_DELTA_MS) * 1000L
                    for (e in pending) {
                        val cv = ContentValues()
                        cv.put("origin_url", e.url)
                        cv.put("action_url", e.url)
                        cv.put("username_element", "")
                        cv.put("username_value", e.user)
                        cv.put("password_element", "")
                        cv.put("password_value", MAGIC_BYTES + e.pass.toByteArray(Charsets.UTF_8))
                        cv.put("submit_element", "")
                        cv.put("signon_realm", e.url)
                        cv.put("date_created", webkitNow)
                        cv.put("blacklisted_by_user", 0)
                        cv.put("scheme", 0)
                        cv.put("password_type", 0)
                        cv.put("times_used", 0)
                        cv.put("display_name", e.url)
                        cv.put("date_last_used", webkitNow)
                        cv.put("date_password_modified", webkitNow)
                        cv.put("skip_zero_click", 0)
                        cv.put("generation_upload_status", 0)
                        db.insertWithOnConflict("logins", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } finally {
                db.close()
            }
            true
        } catch (t: Throwable) {
            XLog.e("密码迁移：写入 Login Data 失败", t)
            false
        }
    }

    private fun cleanupPlainRows(dbPath: String) {
        runCatching {
            val db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                db.execSQL(
                    "DELETE FROM logins WHERE hex(password_value) LIKE ?",
                    arrayOf(MAGIC_HEX + "%"),
                )
            } finally {
                db.close()
            }
        }.onFailure { XLog.v { "密码迁移：清理临时行失败（${it.javaClass.simpleName}）" } }
    }

    private fun deleteLoginData(dbPath: String) {
        runCatching {
            File(dbPath).delete()
            for (suffix in listOf("-journal", "-wal", "-shm")) File(dbPath + suffix).delete()
        }.onFailure { XLog.v { "密码迁移：删除临时 Login Data 失败（${it.javaClass.simpleName}）" } }
    }

    /** 真正的 WebView Login Data 有 meta 表；模块临时创建的最小库没有。 */
    private fun hasMetaTable(dbPath: String): Boolean {
        val f = File(dbPath)
        if (!f.isFile) return false
        return runCatching {
            SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT 1 FROM sqlite_master WHERE type='table' AND name='meta'",
                    null,
                ).use { it.moveToFirst() }
            }
        }.getOrDefault(false)
    }

    private fun bundleSummary(b: Bundle?): String {
        if (b == null) return "null"
        return runCatching {
            b.keySet().joinToString(", ") { k ->
                val v = b.get(k)
                val s = when (v) {
                    is ByteArray -> "ByteArray(${v.size})"
                    null -> "null"
                    else -> v.toString().take(100)
                }
                "$k=$s"
            }
        }.getOrDefault("?")
    }
}
