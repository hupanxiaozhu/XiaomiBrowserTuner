package com.hupan.hookbrowser.sync

import android.accounts.AccountManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.hupan.hookbrowser.Config
import com.hupan.hookbrowser.HookedCall
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.Xp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 运行在 Chrome 进程里的导出端（2.7.0，基线 Chrome 159.0.8154.112）。
 *
 * ## 书签
 * Chrome 与 Edge 同属 Chromium，本地书签落在 `app_chrome/<profile>/` 下：
 *  - `Bookmarks`：常规本地书签（JSON）；
 *  - `AccountBookmarks`：账号书签功能开启时写出的同结构 JSON（Chrome 159 在手机上实际是这份）。
 * 两种都认，取最近修改且含 `roots` 的那份；不反射 Chromium 内部类，避免版本升级连带失效。
 *
 * ## 密码
 * Chrome 159 已移除旧 `PasswordUiView` / `SavedPasswordEntry` 那套 Java 类（Edge 仍在用），
 * 密码统一交给 GMS「Google 密码管理」：
 *  - Java 侧入口是 `PasswordStoreAndroidBackendDispatcherBridgeImpl`（混淆保留原名），
 *    `create(receiver)` 后 `getAllLogins(jobId, account)` 异步回调；
 *  - 成功结果经混淆监听类 `jvj#onResult(Object)` 拿到 `byte[]`（`ListPasswordsResult` protobuf）；
 *  - 回调对象字段 `W` 是 `jobId`，我们按自己发出的 jobId 认领结果，不跟 Chrome 自身请求串线；
 *  - 字节包用自带小工具按 wire format 解（不依赖被 R8 裁掉字段的 Java proto 类）：
 *    `ListPasswordsResult.password_data(1) -> PasswordWithLocalData.password_specifics_data(1)
 *     -> PasswordSpecificsData{signon_realm=2, origin=3, username_value=6, password_value=8}`。
 * 失败/超时只记日志，不影响 Chrome 本身。
 *
 * 导出结果分别经模块 `SyncProvider` 写成 `chrome_bookmarks.json` / `chrome_passwords.json`，
 * 小米浏览器端的 `XiaomiImporter` 负责镜像书签与触发原生迁移。
 */
internal object ChromeExporter {

    private const val PKG_CHROME = "com.android.chrome"

    /** Chrome 159 混淆后的 GMS 密码库桥接类（按类名反射，找不到只记日志）。 */
    private const val CLS_DISPATCHER =
        "org.chromium.chrome.browser.password_manager.PasswordStoreAndroidBackendDispatcherBridgeImpl"
    private const val CLS_RECEIVER =
        "org.chromium.chrome.browser.password_manager.PasswordStoreAndroidBackendReceiverBridgeImpl"
    private const val CLS_RESULT_CALLBACK = "jvj"

    /** 我们自己发出的 jobId 基址（C++ 侧 jobId 从 0 起逐个小整数，避开碰撞）。 */
    private const val JOB_BASE = 0x4A4B
    private const val JOB_MAX = 8
    private const val PASSWORD_TIMEOUT_MS = 9_000L
    private const val SPLIT_CHROME = "chrome"

    @Volatile
    private var installed = false

    @Volatile
    private var loader: ClassLoader? = null

    @Volatile
    private var appCtx: Context? = null

    /** Chrome 的密码桥接类在 `split_chrome.apk` 里，默认 ClassLoader 看不到，需要另找。 */
    private val callbackHooked = AtomicBoolean(false)
    @Volatile
    private var capturedLoader: ClassLoader? = null
    @Volatile
    private var splitLoader: ClassLoader? = null

    private val bookmarkBusy = AtomicBoolean(false)
    private val bookmarkAt = AtomicLong(0L)
    private val passwordBusy = AtomicBoolean(false)
    private val passwordDoneAt = AtomicLong(0L)
    private val passwordSeq = AtomicLong(0L)
    private val receiverRegistered = AtomicBoolean(false)

    /** 本轮已发出的 getAllLogins：jobId -> 账号标签（只用于日志，不打印账号本身）。 */
    private val pending = ConcurrentHashMap<Int, String>()
    /** 本轮已解析到的密码（url + username + password 哈希去重）。 */
    private val collected = ConcurrentHashMap<String, Cred>()

    private class Cred(val url: String, val user: String, val pass: String)

    fun install(cl: ClassLoader, pkg: String) {
        if (installed) return
        installed = true
        loader = cl
        runCatching {
            Hooks.hookAfter(cl, "android.app.Application", "onCreate") { call ->
                val app = call.thisObject as? Context ?: return@hookAfter
                val ctx = app.applicationContext
                noteLoader(app.javaClass.classLoader)
                registerExportReceiver(ctx)
                ensureCallbackHook(ctx)
                schedule(ctx, 1200L)
            }
            Hooks.hookAfter(cl, "android.app.Activity", "onPause") { call ->
                (call.thisObject as? Context)?.let {
                    noteLoader(it.javaClass.classLoader)
                    schedule(it.applicationContext, 120L)
                }
            }
            Hooks.hookAfter(cl, "android.app.Activity", "onResume") { call ->
                (call.thisObject as? Context)?.let {
                    noteLoader(it.javaClass.classLoader)
                    ensureCallbackHook(it.applicationContext)
                    schedule(it.applicationContext, 1200L)
                }
            }
        }.onFailure { XLog.e("Chrome 同步导出钩子安装失败", it) }
        XLog.i("Chrome 书签/密码导出钩子已安装（$pkg）")
    }

    private fun noteLoader(l: ClassLoader?) {
        if (l != null && capturedLoader == null) capturedLoader = l
    }

    private fun canLoad(l: ClassLoader): Boolean =
        runCatching { Class.forName(CLS_DISPATCHER, false, l) }.isSuccess &&
            runCatching { Class.forName(CLS_RESULT_CALLBACK, false, l) }.isSuccess

    /**
     * 定位能看见 Chrome 密码桥接类的 ClassLoader。
     *
     * Chrome 159 的 `PasswordStoreAndroidBackend*` 与 `jvj` 都在 `split_chrome.apk`，
     * LSPosed 给的默认 ClassLoader 只带 base；候选顺序：split 上下文、宿主 Application
     * 的 ClassLoader、生命周期里捕获到的 Activity/Application 类加载器、默认 ClassLoader。
     */
    private fun resolveLoader(ctx: Context?, cl: ClassLoader?): ClassLoader? {
        splitLoader?.let { return it }
        val candidates = ArrayList<ClassLoader>()
        fun add(l: ClassLoader?) {
            if (l != null && candidates.none { it === l }) candidates.add(l)
        }
        if (ctx != null) {
            runCatching { add(ctx.createContextForSplit(SPLIT_CHROME).classLoader) }
            runCatching { add(ctx.classLoader) }
            runCatching { add(ctx.applicationContext?.classLoader) }
        }
        add(capturedLoader)
        add(cl)
        for (l in candidates) {
            if (canLoad(l)) {
                splitLoader = l
                XLog.i("Chrome 密码桥接类加载器已定位（${l.javaClass.name}）")
                return l
            }
        }
        return null
    }

    /** 在拿到 split ClassLoader 之后，才能挂上 GMS 密码库结果回调监听。 */
    private fun ensureCallbackHook(ctx: Context) {
        if (callbackHooked.get()) return
        val l = resolveLoader(ctx, loader) ?: return
        synchronized(this) {
            if (callbackHooked.get()) return
            val cls = Xp.findClass(CLS_RESULT_CALLBACK, l)
            val n = if (cls != null) {
                Hooks.hookAllAfter(cls, "onResult") { call -> onPasswordCallback(call) }
            } else {
                0
            }
            if (n > 0) {
                callbackHooked.set(true)
                XLog.i("Chrome 密码回调钩子已安装（$n 个重载）")
            } else {
                XLog.i("Chrome 密码回调钩子未挂上（jvj#onResult 不存在）")
            }
        }
    }

    /** 模块同步页的「立即同步」会广播 [SyncContract.ACTION_REQUEST_EXPORT]，在这里响应。 */
    private fun registerExportReceiver(ctx: Context) {
        if (!receiverRegistered.compareAndSet(false, true)) return
        runCatching {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == SyncContract.ACTION_REQUEST_EXPORT) {
                        schedule(context.applicationContext, 100L)
                    }
                }
            }
            val filter = IntentFilter(SyncContract.ACTION_REQUEST_EXPORT)
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(receiver, filter)
            }
        }.onFailure { XLog.v { "Chrome 注册立即导出接收器失败：${it.javaClass.simpleName}" } }
    }

    /** 只在 Chrome 主进程执行（跳过沙箱 / 特权子进程）。 */
    private fun isMainProcess(): Boolean =
        runCatching {
            val cls = Class.forName("android.app.ActivityThread")
            val name = cls.getMethod("currentProcessName").invoke(null) as? String
            name == null || !name.contains(':')
        }.getOrDefault(true)

    private fun schedule(ctx: Context, delayMs: Long) {
        if (!isMainProcess()) return
        runCatching {
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { exportAll(ctx) }.onFailure { XLog.e("Chrome 同步导出调度失败", it) }
            }, delayMs)
        }
    }

    private fun exportAll(ctx: Context) {
        val bookmarksOn = runCatching { Config.onWithMaster(Config.SYNC_CHROME_BOOKMARKS) }
            .getOrDefault(false)
        val passwordsOn = runCatching { Config.onWithMaster(Config.SYNC_CHROME_PASSWORDS) }
            .getOrDefault(false)
        if (bookmarksOn) exportBookmarksAsync(ctx)
        if (passwordsOn) {
            appCtx = ctx.applicationContext
            requestPasswords(ctx)
        }
    }

    // ------------------------------------------------------------------ 书签

    private fun exportBookmarksAsync(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - bookmarkAt.get() < 2_000L) return
        if (!bookmarkBusy.compareAndSet(false, true)) return
        bookmarkAt.set(now)
        val t = Thread {
            try {
                exportBookmarks(ctx)
            } catch (e: Throwable) {
                XLog.e("Chrome 书签导出异常", e)
            } finally {
                bookmarkBusy.set(false)
            }
        }
        t.name = "hb-chrome-bookmarks"
        t.isDaemon = true
        t.start()
    }

    private fun exportBookmarks(ctx: Context) {
        val file = findBookmarksFile(ctx)
        if (file == null) {
            XLog.i("Chrome 书签导出：未找到 Bookmarks / AccountBookmarks 文件")
            return
        }
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return
        if (!text.contains("\"roots\"")) {
            XLog.i("Chrome 书签导出：${file.name} 不含 roots，跳过")
            return
        }
        val out = openBridgeOutput(ctx, SyncContract.FILE_CHROME_BOOKMARKS)
        if (out == null) {
            XLog.i("Chrome 书签导出：桥接通道不可写（模块 Provider 不可用？）")
            return
        }
        out.use { it.write(text.toByteArray(Charsets.UTF_8)); it.flush() }
        XLog.i("Chrome 书签已导出：${text.length} 字符（${file.parentFile?.name}/${file.name}）")
        notifyReady(ctx)
    }

    private fun findBookmarksFile(ctx: Context): File? {
        val base = File(ctx.applicationInfo.dataDir, "app_chrome")
        val candidates = ArrayList<File>()
        fun add(f: File) {
            if (f.isFile && f.length() > 0) candidates.add(f)
        }
        add(File(base, "Default/Bookmarks"))
        add(File(base, "Default/AccountBookmarks"))
        base.listFiles()?.forEach { dir ->
            if (dir.isDirectory) {
                add(File(dir, "Bookmarks"))
                add(File(dir, "AccountBookmarks"))
            }
        }
        return candidates.maxByOrNull { it.lastModified() }
    }

    // ------------------------------------------------------------------ 密码

    private fun requestPasswords(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - passwordDoneAt.get() < 10_000L) return
        if (!passwordBusy.compareAndSet(false, true)) return
        passwordDoneAt.set(now)
        val seq = passwordSeq.incrementAndGet()
        Handler(Looper.getMainLooper()).post {
            try {
                val app = ctx.applicationContext
                val cl = resolveLoader(app, loader)
                if (cl == null) {
                    XLog.i("Chrome 密码导出：未找到 GMS 密码库桥接类（版本不匹配或 split 类加载器不可见）")
                    releasePasswords()
                    return@post
                }
                ensureCallbackHook(app)
                val receiverCls = Xp.findClass(CLS_RECEIVER, cl)
                val dispatcherCls = Xp.findClass(CLS_DISPATCHER, cl)
                if (receiverCls == null || dispatcherCls == null) {
                    XLog.i("Chrome 密码导出：未找到 GMS 密码库桥接类（版本不匹配）")
                    releasePasswords()
                    return@post
                }
                val receiver = Xp.callStatic(receiverCls, "create", 0L)
                if (receiver == null) {
                    XLog.i("Chrome 密码导出：ReceiverBridge.create 失败")
                    releasePasswords()
                    return@post
                }
                val dispatcher = Xp.callStatic(dispatcherCls, "create", receiver)
                if (dispatcher == null) {
                    XLog.i("Chrome 密码导出：DispatcherBridge.create 失败")
                    releasePasswords()
                    return@post
                }
                if (dispatcher.javaClass.methods.none { it.name == "getAllLogins" }) {
                    XLog.i("Chrome 密码导出：getAllLogins 方法不存在")
                    releasePasswords()
                    return@post
                }

                val accounts = googleAccountNames(app)
                pending.clear()
                val jobs = ArrayList<Triple<Int, String, String>>()
                jobs.add(Triple(JOB_BASE, "", "local"))
                var idx = 1
                for (name in accounts) {
                    if (idx >= JOB_MAX) break
                    jobs.add(Triple(JOB_BASE + idx, name, "google#$idx"))
                    idx++
                }
                for ((job, _, label) in jobs) pending[job] = label
                for ((job, account, _) in jobs) {
                    Xp.call(dispatcher, "getAllLogins", job, account)
                }
                XLog.i("Chrome 密码导出：已发出 ${jobs.size} 个 getAllLogins 请求" +
                    "（google 账号 ${accounts.size} 个）")

                Handler(Looper.getMainLooper()).postDelayed({
                    if (passwordSeq.get() == seq && pending.isNotEmpty()) {
                        XLog.i("Chrome 密码导出：超时，剩余 ${pending.size} 个请求未回调")
                        finishPasswords("超时")
                    }
                }, PASSWORD_TIMEOUT_MS)
            } catch (t: Throwable) {
                XLog.e("Chrome 密码导出请求异常", t)
                releasePasswords()
            }
        }
    }

    private fun googleAccountNames(ctx: Context): List<String> {
        val am = ctx.getSystemService(Context.ACCOUNT_SERVICE) as? AccountManager ?: return emptyList()
        return runCatching {
            am.getAccountsByType("com.google").map { it.name }
                .filter { it.isNotBlank() }.distinct()
        }.onFailure { XLog.v { "Chrome 密码导出：读取 Google 账号失败 ${it.javaClass.simpleName}" } }
            .getOrDefault(emptyList())
    }

    /** 挂在混淆监听类 `jvj#onResult(Object)` 之后：按 jobId 认领本轮结果。 */
    private fun onPasswordCallback(call: HookedCall) {
        val jobId = Xp.field(call.thisObject, "W") as? Int ?: return
        if (!pending.containsKey(jobId)) return
        val label = pending.remove(jobId) ?: return
        try {
            when (val arg = call.args.firstOrNull()) {
                is ByteArray -> {
                    val list = runCatching { parsePasswords(arg) }.getOrNull()
                    if (list == null) {
                        XLog.i("Chrome 密码导出：$label 返回 ${arg.size} 字节，解析失败")
                    } else if (list.isEmpty()) {
                        XLog.i("Chrome 密码导出：$label 返回 ${arg.size} 字节、0 条")
                    } else {
                        for (c in list) collected.putIfAbsent(sigOf(c), c)
                        XLog.i("Chrome 密码导出：$label 返回 ${list.size} 条（累计 ${collected.size}）")
                    }
                }
                is Throwable -> XLog.i(
                    "Chrome 密码导出：$label 失败 ${arg.javaClass.simpleName}: ${arg.message}"
                )
                else -> XLog.i("Chrome 密码导出：$label 返回未知类型 ${arg?.javaClass?.name}")
            }
        } finally {
            if (pending.isEmpty()) finishPasswords("回调")
        }
    }

    private fun releasePasswords() {
        passwordBusy.set(false)
        passwordDoneAt.set(SystemClock.elapsedRealtime())
        pending.clear()
        collected.clear()
    }

    private fun finishPasswords(reason: String) {
        if (!passwordBusy.compareAndSet(true, false)) return
        val list = collected.values.toList()
        collected.clear()
        pending.clear()
        passwordDoneAt.set(SystemClock.elapsedRealtime())
        XLog.i("Chrome 密码导出：结束（$reason），共 ${list.size} 条")
        val ctx = appCtx ?: return
        if (list.isEmpty()) return
        val t = Thread {
            runCatching { writePasswordList(ctx, list) }
                .onFailure { XLog.e("Chrome 密码写文件失败", it) }
        }
        t.name = "hb-chrome-passwords-write"
        t.isDaemon = true
        t.start()
    }

    private fun writePasswordList(ctx: Context, list: List<Cred>) {
        val arr = JSONArray()
        var empty = 0
        for (c in list) {
            if (c.pass.isEmpty()) {
                empty++
                continue
            }
            arr.put(JSONObject().apply {
                put("url", c.url)
                put("username", c.user)
                put("password", c.pass)
            })
        }
        if (arr.length() == 0) {
            XLog.i("Chrome 密码导出：列表 ${list.size} 条但无非空密码（空 $empty 条）")
            return
        }
        val text = JSONObject().apply {
            put("exportedAt", System.currentTimeMillis())
            put("items", arr)
        }.toString()
        val out = openBridgeOutput(ctx, SyncContract.FILE_CHROME_PASSWORDS)
        if (out == null) {
            XLog.i("Chrome 密码导出：桥接通道不可写（模块 Provider 不可用？）")
            return
        }
        out.use { it.write(text.toByteArray(Charsets.UTF_8)); it.flush() }
        XLog.i("Chrome 密码已导出：${arr.length()} 条（跳过空密码 $empty 条）")
        notifyReady(ctx)
    }

    private fun sigOf(c: Cred): String =
        SyncContract.sha256(c.url + "\u0000" + c.user + "\u0000" + c.pass)

    // ------------------------------------------------------------------ protobuf 解析

    /**
     * 解析 `ListPasswordsResult`：
     * `password_data(1) -> PasswordWithLocalData.password_specifics_data(1) -> PasswordSpecificsData`。
     * 只取 url(origin=3 / signon_realm=2)、username_value=6、password_value=8 三个字符串字段。
     */
    private fun parsePasswords(bytes: ByteArray): List<Cred> {
        val out = ArrayList<Cred>()
        for (item in lengthDelimited(bytes, 1)) {
            val specifics = lengthDelimited(item, 1).firstOrNull() ?: continue
            val signon = firstString(specifics, 2)
            val origin = firstString(specifics, 3)
            val user = firstString(specifics, 6)
            val pass = firstString(specifics, 8)
            val url = origin.ifBlank { signon }
            if (pass.isNotEmpty() && url.isNotBlank()) out.add(Cred(url, user, pass))
        }
        return out
    }

    private fun lengthDelimited(bytes: ByteArray, fieldNum: Int): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        val r = ProtoReader(bytes)
        while (r.hasMore()) {
            val tag = r.varint()
            val num = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (wire == 2) {
                val v = r.bytes(r.varint())
                if (num == fieldNum) out.add(v)
            } else {
                r.skip(wire)
            }
        }
        return out
    }

    private fun firstString(bytes: ByteArray, fieldNum: Int): String {
        val r = ProtoReader(bytes)
        while (r.hasMore()) {
            val tag = r.varint()
            val num = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            if (wire == 2) {
                val v = r.bytes(r.varint())
                if (num == fieldNum) return String(v, Charsets.UTF_8)
            } else {
                r.skip(wire)
            }
        }
        return ""
    }

    private class ProtoReader(private val b: ByteArray) {
        private var pos = 0

        fun hasMore(): Boolean = pos < b.size

        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                if (pos >= b.size) throw IllegalArgumentException("truncated varint")
                val x = b[pos++].toInt() and 0xFF
                result = result or ((x and 0x7F).toLong() shl shift)
                if (x and 0x80 == 0) return result
                shift += 7
                if (shift > 63) throw IllegalArgumentException("varint too long")
            }
        }

        fun bytes(len: Long): ByteArray {
            val n = len.toInt()
            if (len < 0 || len > Int.MAX_VALUE || n < 0 || pos + n > b.size) {
                throw IllegalArgumentException("bad length $len")
            }
            val r = b.copyOfRange(pos, pos + n)
            pos += n
            return r
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> pos += 8
                2 -> pos += varint().toInt()
                5 -> pos += 4
                else -> throw IllegalArgumentException("unsupported wire $wire")
            }
            if (pos > b.size) throw IllegalArgumentException("truncated field")
        }
    }

    // ------------------------------------------------------------------ 桥接与广播

    /** 告诉小米浏览器「桥接文件更新了」；进程没在跑时广播自然丢弃，由浏览器 onResume 兜底。 */
    private fun notifyReady(ctx: Context) {
        runCatching {
            ctx.sendBroadcast(
                Intent(SyncContract.ACTION_SYNC_READY).setPackage(SyncContract.PKG_BROWSER)
            )
        }.onFailure { XLog.v { "Chrome 发送同步就绪广播失败：${it.javaClass.simpleName}" } }
    }

    /**
     * 打开模块 SyncProvider 的写入流。模块 APK 刚更新时进程可能正在冷启动，
     * 第一次可能抛 FileNotFoundException（No content provider）；这里短暂重试几次。
     */
    private fun openBridgeOutput(ctx: Context, name: String): OutputStream? {
        var last: Throwable? = null
        for (attempt in 0 until 8) {
            try {
                val out = ctx.contentResolver.openOutputStream(SyncContract.uriFor(name))
                if (out != null) return out
            } catch (t: Throwable) {
                last = t
            }
            if (attempt < 7) runCatching { Thread.sleep(1_000L) }
        }
        if (last != null) {
            XLog.i("Chrome 打开桥接通道 $name 失败：${last.javaClass.simpleName}: ${last.message}")
        }
        return null
    }
}
