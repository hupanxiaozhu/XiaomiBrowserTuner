package com.hupan.hookbrowser.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.hupan.hookbrowser.Config
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.HostContext
import com.hupan.hookbrowser.XLog
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 运行在小米浏览器进程里的导入端。
 *
 * ## 触发时机（2.4.1：不用再冷启动浏览器）
 * 三条触发汇到同一个带缓冲的 [trigger]：
 *  - 进程启动 / Application 就绪后 800ms（首次）；
 *  - 任意 Activity `onResume` 后 1500ms —— 用户从 Edge / Chrome 切回小米浏览器就会走到；
 *  - 收到来源浏览器发来的 [SyncContract.ACTION_SYNC_READY] 后 300ms（导出完成时广播）。
 * 三条都只是「看一眼桥接文件的哈希变没变」，没变就直接返回。
 *
 * ## 做什么
 *  - `edge_bookmarks.json` / `chrome_bookmarks.json` 的 SHA-256 与上次导入不一致 →
 *    调 [XiaomiBookmarks] 镜像到「Edge 书签」/「Chrome 书签」文件夹；
 *  - `edge_passwords.json` / `chrome_passwords.json` 合并去重后交给 [XiaomiPasswords]
 *    在主线程分片写入。
 *
 * 2.7.0 起四个开关默认全关（`Config.SYNC_EDGE_BOOKMARKS` / `SYNC_EDGE_PASSWORDS` /
 * `SYNC_CHROME_BOOKMARKS` / `SYNC_CHROME_PASSWORDS`）；关着时连文件都不读。
 * 已导入文件哈希落在宿主进程自己的 SharedPreferences `hupan_sync_state` 里，
 * 重复触发不会重复写。
 */
internal object XiaomiImporter {

    private const val SP = "hupan_sync_state"
    private const val KEY_BOOKMARKS_HASH = "edge_bookmarks_hash"
    private const val KEY_CHROME_BOOKMARKS_HASH = "chrome_bookmarks_hash"
    private const val KEY_PASSWORDS_HASH = "edge_passwords_hash"

    private val busy = AtomicBoolean(false)
    private val lastTriggerAt = AtomicLong(0L)
    private var installed = false
    private var loader: ClassLoader? = null

    fun install(cl: ClassLoader) {
        if (installed) return
        installed = true
        loader = cl

        // 2.4.1：回到前台就检查一次，不再要求用户划掉重开浏览器
        runCatching {
            Hooks.hookAfter(cl, "android.app.Activity", "onResume") { call ->
                (call.thisObject as? Context)?.let { trigger(it.applicationContext, 1500L) }
            }
        }.onFailure { XLog.v { "onResume 钩子安装失败：${it.javaClass.simpleName}" } }

        HostContext.onApplication { ctx ->
            val app = ctx.applicationContext
            // 2.5.1：迁移解密钩子要等 HyperWeb 可用了再挂
            runCatching { XiaomiPasswords.install(cl) }
                .onFailure { XLog.v { "解密钩子安装失败：${it.javaClass.simpleName}" } }
            registerReadyReceiver(app)
            registerForceReceiver(app)
            trigger(app, 800L)
        }
    }

    private fun registerReadyReceiver(ctx: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trigger(context.applicationContext, 300L)
            }
        }
        runCatching {
            val filter = IntentFilter(SyncContract.ACTION_SYNC_READY)
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(receiver, filter)
            }
        }.onFailure { XLog.v { "注册同步广播接收器失败：${it.javaClass.simpleName}" } }
    }

    /** 模块同步页「立即同步」：清掉已导入哈希（密码）并强制再跑一次导入 / 迁移。 */
    private fun registerForceReceiver(ctx: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != SyncContract.ACTION_FORCE_SYNC) return
                val app = context.applicationContext
                app.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
                    .remove(KEY_PASSWORDS_HASH)
                    .apply()
                lastTriggerAt.set(0L)
                trigger(app, 200L)
            }
        }
        runCatching {
            val filter = IntentFilter(SyncContract.ACTION_FORCE_SYNC)
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(receiver, filter)
            }
        }.onFailure { XLog.v { "注册立即同步接收器失败：${it.javaClass.simpleName}" } }
    }

    /** 带 1 秒节流的异步检查；同一时刻只跑一个导入任务。 */
    private fun trigger(ctx: Context, delayMs: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerAt.get() < 1_000L) return
        lastTriggerAt.set(now)
        Handler(Looper.getMainLooper()).postDelayed({
            if (!busy.compareAndSet(false, true)) return@postDelayed
            val cl = loader ?: ctx.classLoader
            val t = Thread {
                try {
                    runOnce(ctx, cl)
                } catch (e: Throwable) {
                    XLog.e("同步导入异常", e)
                } finally {
                    busy.set(false)
                }
            }
            t.name = "hb-sync-import"
            t.isDaemon = true
            t.start()
        }, delayMs)
    }

    private fun runOnce(ctx: Context, cl: ClassLoader) {
        val prefs = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
        val edgeBookmarksOn = runCatching { Config.onWithMaster(Config.SYNC_EDGE_BOOKMARKS) }
            .getOrDefault(false)
        val edgePasswordsOn = runCatching { Config.onWithMaster(Config.SYNC_EDGE_PASSWORDS) }
            .getOrDefault(false)
        val chromeBookmarksOn = runCatching { Config.onWithMaster(Config.SYNC_CHROME_BOOKMARKS) }
            .getOrDefault(false)
        val chromePasswordsOn = runCatching { Config.onWithMaster(Config.SYNC_CHROME_PASSWORDS) }
            .getOrDefault(false)
        val barMode = runCatching { Config.syncBookmarkBarMode() }
            .getOrDefault(SyncContract.BOOKMARK_BAR_SUB)
        val mode = runCatching { Config.syncBookmarkMode() }
            .getOrDefault(SyncContract.BOOKMARK_MODE_OVERWRITE)
        if (edgeBookmarksOn) {
            importBookmarks(
                ctx, prefs, SyncContract.FILE_BOOKMARKS,
                XiaomiBookmarks.SYNC_EDGE, XiaomiBookmarks.TITLE_EDGE,
                KEY_BOOKMARKS_HASH, barMode, mode,
            )
        }
        if (chromeBookmarksOn) {
            importBookmarks(
                ctx, prefs, SyncContract.FILE_CHROME_BOOKMARKS,
                XiaomiBookmarks.SYNC_CHROME, XiaomiBookmarks.TITLE_CHROME,
                KEY_CHROME_BOOKMARKS_HASH, barMode, mode,
            )
        }
        if (edgePasswordsOn || chromePasswordsOn) {
            importPasswords(ctx, cl, prefs, edgePasswordsOn, chromePasswordsOn)
        }
    }

    private fun read(ctx: Context, name: String): String? =
        runCatching {
            ctx.contentResolver.openInputStream(SyncContract.uriFor(name))?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }
        }.onFailure { e ->
            XLog.v { "读桥接文件 ${name} 失败：${e.javaClass.simpleName}" }
        }.getOrNull()

    private fun importBookmarks(
        ctx: Context,
        prefs: SharedPreferences,
        file: String,
        syncKey: String,
        rootTitle: String,
        hashKey: String,
        barMode: String,
        mode: String,
    ) {
        val text = read(ctx, file) ?: return
        // 2.7.1：把位置/方式也编进哈希，设置一改就会重新导入一次
        val hash = SyncContract.sha256(text + "\u0000" + barMode + "\u0000" + mode)
        if (hash == prefs.getString(hashKey, null)) return
        val ok = runCatching {
            XiaomiBookmarks.import(ctx, text, syncKey, rootTitle, barMode, mode)
        }.getOrDefault(false)
        if (ok) prefs.edit().putString(hashKey, hash).apply()
    }

    private fun importPasswords(
        ctx: Context,
        cl: ClassLoader,
        prefs: SharedPreferences,
        edgeOn: Boolean,
        chromeOn: Boolean,
    ) {
        val combined = JSONArray()
        val digest = StringBuilder()
        var sources = 0
        if (edgeOn && appendSource(ctx, SyncContract.FILE_PASSWORDS, combined, digest)) sources++
        if (chromeOn && appendSource(ctx, SyncContract.FILE_CHROME_PASSWORDS, combined, digest)) {
            sources++
        }
        if (sources == 0) return
        val hash = SyncContract.sha256(digest.toString())
        if (hash == prefs.getString(KEY_PASSWORDS_HASH, null)) return
        if (combined.length() == 0) return
        // 2.5.1：写 Login Data → hook getDecryptPassword → 触发浏览器原生迁移
        val ok = runCatching { XiaomiPasswords.import(ctx, cl, combined, prefs) }
            .onFailure { XLog.e("密码迁移调度异常", it) }
            .getOrDefault(false)
        if (ok) {
            prefs.edit().putString(KEY_PASSWORDS_HASH, hash).apply()
        } else {
            XLog.i("密码迁移：本次未完成，不记录哈希，下次同步重试")
        }
    }

    /** 把一份密码桥接文件的 items 追加进合并数组；返回该文件是否存在并可解析。 */
    private fun appendSource(
        ctx: Context,
        file: String,
        out: JSONArray,
        digest: StringBuilder,
    ): Boolean {
        val text = read(ctx, file)
        digest.append(file).append('=')
            .append(if (text == null) "-" else SyncContract.sha256(text)).append(';')
        if (text == null) return false
        val items = runCatching { JSONObject(text).optJSONArray("items") }.getOrNull() ?: return false
        for (i in 0 until items.length()) {
            items.optJSONObject(i)?.let { out.put(it) }
        }
        return true
    }
}
