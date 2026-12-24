package com.hupan.hookbrowser.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.hupan.hookbrowser.Config
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.Xp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * 运行在 Edge / Chrome 进程里的导出端。
 *
 * ## 书签：直接读本地 Bookmarks 文件
 * Chromium 系浏览器的书签会持续落盘到自己的私有目录 `app_chrome/<profile>/Bookmarks`（JSON）。
 * 模块运行在目标 App 进程内，与浏览器同 uid，直接用浏览器自己的 Context 就能读；
 * 比反射 `BookmarkModel` 稳得多，也不受 Chromium 内部类改名的牵连。云端同步由 Edge
 * 自己完成 —— 只要 Edge 登录着账号并同步过，本地文件就是最新的。
 *
 * ## 密码：借 Edge 设置页自己的读取通道
 * Edge Android 的密码存在 `Login Data` 里，password_value 是应用内密钥加密的，直接拷库拿不到明文。
 * Edge 159 的设置页通过 `org.chromium.chrome.browser.password_manager.settings.edge.PasswordUiView`
 * （由混淆类 `nto` 懒创建）从原生层取回 `EdgePasswordItem` 列表，字段 a/b/c 依次是
 * url / username / password。我们只在这个进程内反射同一条链路，拿到的就是已解密的列表。
 *
 * 2.5.0 起取数不是只等一次回调：先 `e()` 刷新，再同时用异步回调与 `d()/c(i)` 枚举两条路，
 * 哪个拿到非空列表就用哪个（回调可能是空列表、也可能多次回调）。这套类名随 Edge 版本变动；
 * 找不到时只记日志，不抛异常、不影响 Edge 本身。
 */
internal object EdgeExporter {

    private const val CLS_PROFILE_MANAGER = "org.chromium.chrome.browser.profiles.ProfileManager"
    private const val CLS_NTO = "nto"
    private const val CLS_PSO = "pso"
    private const val CLS_PASSWORD_VIEW =
        "org.chromium.chrome.browser.password_manager.settings.edge.PasswordUiView"
    private const val CLS_GET_PASSWORDS_CALLBACK = CLS_PASSWORD_VIEW + "\$GetPasswordsCallback"

    private const val PASSWORD_BUSY_TIMEOUT = 15_000L

    @Volatile
    private var installed = false

    @Volatile
    private var loader: ClassLoader? = null

    private val bookmarkBusy = AtomicBoolean(false)
    private val bookmarkAt = AtomicLong(0L)
    private val passwordBusy = AtomicBoolean(false)
    private val passwordDoneAt = AtomicLong(0L)
    private val exportReceiverRegistered = AtomicBoolean(false)

    fun install(cl: ClassLoader, pkg: String) {
        if (installed) return
        installed = true
        loader = cl
        runCatching {
            Hooks.hookAfter(cl, "android.app.Application", "onCreate") { call ->
                val ctx = call.thisObject as? Context ?: return@hookAfter
                registerExportReceiver(ctx.applicationContext)
                schedule(ctx.applicationContext, 1200L)
            }
            Hooks.hookAfter(cl, "android.app.Activity", "onPause") { call ->
                (call.thisObject as? Context)?.let { schedule(it.applicationContext, 120L) }
            }
            // 打开 Edge 的前台页就顺手导一次 —— 不必等用户切走
            Hooks.hookAfter(cl, "android.app.Activity", "onResume") { call ->
                (call.thisObject as? Context)?.let { schedule(it.applicationContext, 1200L) }
            }
        }.onFailure { XLog.e("同步导出钩子安装失败", it) }
        XLog.i("书签/密码导出钩子已安装（${pkg}）")
    }

    /** 模块同步页的「立即同步」会广播 [SyncContract.ACTION_REQUEST_EXPORT]，在这里响应。 */
    private fun registerExportReceiver(ctx: Context) {
        if (!exportReceiverRegistered.compareAndSet(false, true)) return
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
        }.onFailure { XLog.v { "注册立即导出接收器失败：${it.javaClass.simpleName}" } }
    }

    /** 只在目标浏览器的主进程执行（跳过 WebView 沙箱 / 特权子进程）。 */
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
                runCatching { exportAll(ctx) }.onFailure { XLog.e("同步导出调度失败", it) }
            }, delayMs)
        }
    }

    private fun exportAll(ctx: Context) {
        val bookmarksOn = runCatching { Config.onWithMaster(Config.SYNC_EDGE_BOOKMARKS) }
            .getOrDefault(false)
        val passwordsOn = runCatching { Config.onWithMaster(Config.SYNC_EDGE_PASSWORDS) }
            .getOrDefault(false)
        if (bookmarksOn) exportBookmarksAsync(ctx)
        if (passwordsOn) exportPasswords(ctx)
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
                XLog.e("Edge 书签导出异常", e)
            } finally {
                bookmarkBusy.set(false)
            }
        }
        t.name = "hb-edge-bookmarks"
        t.isDaemon = true
        t.start()
    }

    private fun exportBookmarks(ctx: Context) {
        val file = findBookmarksFile(ctx)
        if (file == null) {
            XLog.i("书签导出：未找到 Bookmarks 文件")
            return
        }
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return
        if (!text.contains("\"roots\"")) {
            XLog.i("书签导出：Bookmarks 内容不含 roots，跳过")
            return
        }
        val out = openBridgeOutput(ctx, SyncContract.FILE_BOOKMARKS)
        if (out == null) {
            XLog.i("书签导出：桥接通道不可写（模块 Provider 不可用？）")
            return
        }
        out.use { it.write(text.toByteArray(Charsets.UTF_8)); it.flush() }
        XLog.i("书签已导出：${text.length} 字符（profile=${file.parentFile?.name}）")
        notifyReady(ctx)
    }

    private fun findBookmarksFile(ctx: Context): File? {
        val base = File(ctx.applicationInfo.dataDir, "app_chrome")
        val candidates = ArrayList<File>()
        File(base, "Default/Bookmarks").takeIf { it.isFile }?.let { candidates.add(it) }
        base.listFiles()?.forEach { dir ->
            File(dir, "Bookmarks").takeIf { it.isFile }?.let { candidates.add(it) }
        }
        return candidates.maxByOrNull { it.lastModified() }
    }

    // ------------------------------------------------------------------ 密码

    private fun exportPasswords(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - passwordDoneAt.get() < 5_000L) return
        if (!passwordBusy.compareAndSet(false, true)) return

        val cl = loader ?: ctx.classLoader
        val main = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)
        val best = AtomicReference<List<*>>(emptyList<Any?>())
        val bestSize = AtomicInteger(0)

        fun keep(list: List<*>?) {
            if (list == null || list.isEmpty()) return
            if (list.size > bestSize.get()) {
                bestSize.set(list.size)
                best.set(list)
            }
        }

        fun finish(reason: String) {
            if (!finished.compareAndSet(false, true)) return
            passwordBusy.set(false)
            passwordDoneAt.set(SystemClock.elapsedRealtime())
            val chosen = best.get()
            XLog.i("密码导出：结束（$reason，拿到 ${chosen.size} 条）")
            if (chosen.isEmpty()) return
            val t = Thread {
                runCatching { writePasswordList(ctx, chosen) }
                    .onFailure { XLog.e("Edge 密码写文件失败", it) }
            }
            t.name = "hb-edge-passwords-write"
            t.isDaemon = true
            t.start()
        }

        fun abort(msg: String) {
            if (!finished.compareAndSet(false, true)) return
            XLog.i(msg)
            passwordBusy.set(false)
            passwordDoneAt.set(SystemClock.elapsedRealtime())
        }

        try {
            val profile = findProfile(cl)
            if (profile == null) {
                abort("密码导出：Profile 尚未就绪，稍后重试")
                return
            }
            val ntoCls = Xp.findClass(CLS_NTO, cl)
            if (ntoCls == null) {
                abort("密码导出：未找到适配类 $CLS_NTO（Edge 版本可能不匹配）")
                return
            }
            val holder = Xp.callStatic(ntoCls, "b", profile)
            if (holder == null) {
                abort("密码导出：nto.b(Profile) 调用失败")
                return
            }
            var view = Xp.field(holder, "b")
            if (view == null) {
                val psoCls = Xp.findClass(CLS_PSO, cl)
                if (psoCls != null && psoCls.isInterface) {
                    val observer = Proxy.newProxyInstance(
                        cl, arrayOf(psoCls)
                    ) { _, method, _ -> defaultOf(method.returnType) }
                    Xp.call(holder, "a", observer)
                }
                view = Xp.field(holder, "b")
            }
            if (view == null) {
                abort("密码导出：PasswordUiView 未建立")
                return
            }

            // 先请求刷新（PasswordUiView.e()），再读一次计数打日志
            runCatching { Xp.call(view, "e") }
            val initialCount = runCatching { Xp.call(view, "d") as? Int }.getOrNull()
            XLog.i("密码导出：view.d()=$initialCount")

            val cbCls = Xp.findClass(CLS_GET_PASSWORDS_CALLBACK, cl)
            if (cbCls == null || !cbCls.isInterface) {
                abort("密码导出：未找到 GetPasswordsCallback 接口")
                return
            }
            val callback = Proxy.newProxyInstance(
                cl, arrayOf(cbCls),
                InvocationHandler { _, method, args ->
                    val list = args?.firstOrNull() as? List<*>
                    if (list != null) {
                        val n = list.size
                        XLog.i("密码导出：回调返回 $n 条（method=${method.name}）")
                        keep(list)
                        if (n > 0) {
                            main.postDelayed({ finish("回调") }, 300L)
                        }
                    }
                    defaultOf(method.returnType)
                }
            )
            val target = view.javaClass.methods.firstOrNull { m ->
                m.name == "b" && m.parameterCount == 1 &&
                    m.parameterTypes[0].isAssignableFrom(cbCls)
            }
            if (target == null) {
                abort("密码导出：PasswordUiView.b(callback) 签名不匹配")
                return
            }
            target.isAccessible = true
            target.invoke(view, callback)

            // 兜底扫描：直接按 d() 的条数用 c(i) 取项（第二项为 EdgePasswordItem）
            val harvest = object : Runnable {
                var passes = 0
                override fun run() {
                    if (finished.get()) return
                    passes++
                    val finalPass = passes >= 3
                    val count = runCatching { Xp.call(view, "d") as? Int }.getOrNull() ?: -1
                    val items = ArrayList<Any?>()
                    if (count > 0) {
                        for (i in 0 until minOf(count, 5000)) {
                            val raw = runCatching { Xp.call(view, "c", i) }.getOrNull() ?: continue
                            val item = when (raw) {
                                is android.util.Pair<*, *> -> raw.second
                                is Pair<*, *> -> raw.second
                                else -> raw
                            }
                            if (item != null) items.add(item)
                        }
                    }
                    XLog.i("密码导出：扫描#$passes d()=$count，枚举 ${items.size} 条")
                    keep(items)
                    if (items.isNotEmpty() || finalPass) {
                        finish(if (items.isNotEmpty()) "枚举" else "无结果")
                    } else {
                        main.postDelayed(this, 1500L)
                    }
                }
            }
            main.postDelayed(harvest, 1500L)

            // 总超时：无论回调还是扫描都没拿到，也释放 busy，避免卡死后续触发
            main.postDelayed({
                if (!finished.get()) finish("超时（未拿到密码）")
            }, PASSWORD_BUSY_TIMEOUT)
        } catch (e: Throwable) {
            XLog.e("Edge 密码导出异常", e)
            if (!finished.compareAndSet(false, true)) return
            passwordBusy.set(false)
            passwordDoneAt.set(SystemClock.elapsedRealtime())
        }
    }

    private fun findProfile(cl: ClassLoader): Any? {
        val pm = Xp.findClass(CLS_PROFILE_MANAGER, cl) ?: return null
        for (name in listOf("b", "getLastUsedRegularProfile")) {
            val m = runCatching { pm.getMethod(name) }.getOrNull() ?: continue
            runCatching { m.isAccessible = true }
            val v = runCatching { m.invoke(null) }.getOrNull()
            if (v != null && v.javaClass.name.contains("Profile")) return v
        }
        for (m in pm.declaredMethods) {
            if (!Modifier.isStatic(m.modifiers) || m.parameterCount != 0) continue
            if (!m.returnType.name.contains("Profile")) continue
            runCatching { m.isAccessible = true }
            val v = runCatching { m.invoke(null) }.getOrNull()
            if (v != null) return v
        }
        return null
    }

    private fun writePasswordList(ctx: Context, list: List<*>) {
        val arr = JSONArray()
        var emptyPassword = 0
        for (item in list) {
            if (item == null) continue
            val url = itemField(item, "a")
            val username = itemField(item, "b")
            val password = itemField(item, "c")
            if (password.isEmpty()) {
                emptyPassword++
                continue
            }
            arr.put(JSONObject().apply {
                put("url", url)
                put("username", username)
                put("password", password)
            })
        }
        if (arr.length() == 0) {
            XLog.i("密码导出：列表共 ${list.size} 条但无非空密码（空密码 ${emptyPassword} 条；可能需在 Edge 里验证设备锁后再试）")
            return
        }
        val text = JSONObject().apply {
            put("exportedAt", System.currentTimeMillis())
            put("items", arr)
        }.toString()
        val out = openBridgeOutput(ctx, SyncContract.FILE_PASSWORDS)
        if (out == null) {
            XLog.i("密码导出：桥接通道不可写（模块 Provider 不可用？）")
            return
        }
        out.use { it.write(text.toByteArray(Charsets.UTF_8)); it.flush() }
        XLog.i("密码已导出：${arr.length()} 条（跳过空密码 ${emptyPassword} 条）")
        notifyReady(ctx)
    }

    /** EdgePasswordItem 混淆字段：a=url、b=username、c=password；若条目被换成别的包装类则退化为反射字段。 */
    private fun itemField(item: Any, name: String): String {
        val v = Xp.field(item, name)
        if (v is String) return v
        if (v != null) return v.toString()
        return ""
    }

    /** 告诉小米浏览器「桥接文件更新了」；进程没在跑时广播自然丢弃，由浏览器 onResume 兜底。 */
    private fun notifyReady(ctx: Context) {
        runCatching {
            ctx.sendBroadcast(
                Intent(SyncContract.ACTION_SYNC_READY).setPackage(SyncContract.PKG_BROWSER)
            )
        }.onFailure { XLog.v { "发送同步就绪广播失败：${it.javaClass.simpleName}" } }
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
            XLog.i("打开桥接通道 $name 失败：${last.javaClass.simpleName}: ${last.message}")
        }
        return null
    }

    private fun defaultOf(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }
}
