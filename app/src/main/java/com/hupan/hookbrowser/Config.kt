package com.hupan.hookbrowser

import android.content.SharedPreferences
import com.hupan.hookbrowser.download.ExternalDownloaders
import com.hupan.hookbrowser.features.QuickLinkRows
import com.hupan.hookbrowser.sync.SyncContract
import io.github.libxposed.api.XposedInterface
import java.util.concurrent.ConcurrentHashMap

/**
 * 模块开关的宿主侧读取入口。
 *
 * - 写在模块进程：`getSharedPreferences("settings", MODE_PRIVATE)`（见 ui/SettingsPrefs）
 * - 读在宿主进程：**`XposedInterface#getRemotePreferences("settings")`**（1.10.0 起）
 * - 宿主进程读不到界面的默认值声明，所以这里必须维护一份与设置页（ui/FeatureCatalog.kt）一致的默认值表
 *
 * ## 1.10.0：跨进程开关终于走官方通道
 *
 * 这条路走过三段弯路，值得记一笔，避免以后再往回退：
 *
 * | 版本 | 通道 | 结果 |
 * |---|---|---|
 * | ≤1.6.5 | `XSharedPreferences` | 异步加载 + 权限 0660 → 宿主进程**读出来是空表**，默认 false 的开关永远开不起来 |
 * | 1.6.6 / 1.6.7 | 自己扫路径 + 直读 XML | 同步可靠；但靠**文件权限**（0660 → o+r）硬撑 |
 * | 1.9.8 | 删 `XSharedPreferences` 消除废弃警告 | LSPosed 不再重定向 → SP 落进 `/data/user_de/0/<pkg>/shared_prefs/`（uid 私有，宿主连父目录都进不去）→ **功能全失效** |
 * | 1.9.9 | 试图镜像到 `/data/local/tmp` | **前提不成立**：`fix()` 跑在模块进程（普通 app uid），根本写不了该目录 |
 * | **1.10.0** | **`getRemotePreferences`（API 102）** | 存框架数据库，跨进程直读，**不需要任何权限 hack** |
 *
 * 所以 1.10.0 把 `candidateFiles()` / `parsePrefsXml` / `describe` / `fileMode` / `PrefsFileAccess`
 * 这一整套文件机制**全部删除** —— 它们存在的唯一理由就是绕开旧 API 的读写鸿沟。
 *
 * 默认值的取舍原则：**默认值必须等于「装了模块但什么都不改」的保守行为**。
 * 凡是会削弱宿主功能、暴露隐藏项、降低安全性的开关，一律默认 false。
 * **唯一例外**是 `ui_search_engine`（1.7.0 起默认 true）：这是用户明确要求的「常用引擎内置、
 * 装上即用」，且只注入引擎数据 + 改默认搜索引擎，不削弱宿主任何能力。
 */
internal object Config {

    const val MODULE_PKG = "com.hupan.hookbrowser"

    /** remote preferences 组名，与模块设置页写入时用的名字必须一致 */
    const val PREFS_NAME = "settings"

    // ---- 开关 key，必须与 ui/FeatureCatalog.kt 的功能目录完全一致 ----
    /** 总开关：关掉后所有 hook 直接变成 no-op，等于临时卸下模块 */
    const val MASTER = "master_enabled"
    const val AD_SPLASH = "ad_splash"
    const val AD_HOME_PROMO = "ad_home_promo"
    const val AD_SEARCH_SUG = "ad_search_sug"

    /** 1.9.7：错误页（「无法访问」）底部的「热搜榜」推广榜单 */
    const val AD_ERROR_PAGE_HOT = "ad_error_page_hot"
    const val UI_DOWNLOAD = "ui_download"
    const val UA_PATCH = "ua_patch"
    const val UA_MODE = "ua_mode"

    /** 2.3.1：自定义 UA 模式下用户输入的那一整串（空 = 自动按 Chrome 移动版走） */
    const val UA_CUSTOM = "ua_custom"
    const val MISC_UNLOCK_PREF = "misc_unlock_pref"
    const val MISC_DEBUG = "misc_debug"
    const val MISC_SECURITY = "misc_security"
    const val MISC_HOST_AD = "misc_host_ad"
    const val UI_SEARCH_ENGINE = "ui_search_engine"
    const val SEARCH_ENGINE_TARGET = "ui_search_engine_target"

    /**
     * 2.3.2：是否由模块接管宿主的「当前默认引擎」与切换栏高亮。
     *
     * 关掉只影响两处写入：SearchModuleSettings#setSearchEngineName 与 mEngineSet.defaultSearchEngine；
     * 引擎注入、顺序、标题、全屏搜索兜底照常 —— 也就是「只往栏里加引擎，不替你选」。
     */
    const val UI_SEARCH_ENGINE_TAKEOVER = "ui_search_engine_takeover"

    /** 1.15.0：简洁版主页「快捷方式」最多几行（主开关，默认关 = 完全不干预宿主的排布） */
    const val UI_QUICKLINK_ROWS = "ui_quicklink_rows"

    /** 1.15.0：上面那个开关的行数取值（"3" / "4" / "5" / "10"，见 features/QuickLinkRows） */
    const val UI_QUICKLINK_ROWS_VALUE = "ui_quicklink_rows_value"

    /** 1.15.7：简洁版主页滚到边界时的回弹，以及由回弹带出来的「强制显示搜索栏」 */
    const val UI_HOME_BOUNCE = "ui_home_bounce"

    /**
     * 2.3.0：把下载交给第三方下载器（ADM / 1DM）。
     *
     * 打开后，下载弹窗里点「下载」不再由宿主入队，而是发一条 Intent 交给外部下载器。
     * **默认关**：下载会离开宿主（浏览器下载列表里没有这条记录），属于明显改变行为的接管。
     */
    const val UI_DOWNLOAD_EXT = "ui_download_ext"

    /** 2.3.0：上面那个开关的目标下载器（取值见 [ExternalDownloaders] 的 TARGET_* 常量） */
    const val EXT_DL_TARGET = "ext_dl_target"

    /**
     * 2.4.0 / 2.7.0：同步桥接（默认关）。
     *
     * `SYNC_EDGE_BOOKMARKS`：打开 Edge 后把它的 Bookmarks 快照交给模块，
     * 小米浏览器启动时镜像到「Edge 书签」文件夹。
     * `SYNC_EDGE_PASSWORDS`：打开 Edge 后导出已保存密码，小米浏览器启动时写进自带密码管理。
     * `SYNC_CHROME_BOOKMARKS` / `SYNC_CHROME_PASSWORDS`：Chrome 159 的同款导出
     * （书签取 `Bookmarks` / `AccountBookmarks`；密码走 GMS 密码库桥接回调），
     * 小米浏览器端分别镜像到「Chrome 书签」/ 合并进同一条原生迁移通道。
     * 四项都只在模块作用域包含对应来源包（`com.microsoft.emmx` / `com.android.chrome`）时才可能生效。
     */
    const val SYNC_EDGE_BOOKMARKS = "sync_edge_bookmarks"
    const val SYNC_EDGE_PASSWORDS = "sync_edge_passwords"
    const val SYNC_CHROME_BOOKMARKS = "sync_chrome_bookmarks"
    const val SYNC_CHROME_PASSWORDS = "sync_chrome_passwords"

    /** 2.7.1：书签导入方式（覆盖 / 合并，见 [SyncContract.BOOKMARK_MODE_*]）。 */
    const val SYNC_BOOKMARK_MODE = "sync_bookmark_mode"

    /** 2.7.1：书签栏位置（子文件夹 / 主文件夹，见 [SyncContract.BOOKMARK_BAR_*]）。 */
    const val SYNC_BOOKMARK_BAR_MODE = "sync_bookmark_bar_mode"

    /** 默认值表：与 ui/FeatureCatalog.kt 的 `Toggle.default` 同源（界面读 [defaultOf]） */
    private val DEFAULTS = linkedMapOf(
        MASTER to true,
        AD_SPLASH to true,
        AD_HOME_PROMO to true,
        AD_SEARCH_SUG to true,
        // 1.9.7：错误页热搜榜。默认开 —— 拦的是一条纯推广榜单（跳大米搜索，不是用户原本要访问的
        // 站点），关掉不影响错误提示、重试 / 回首页 / 网络检查 / 网页诊断等按钮，也不影响
        // 「搜索发现」「猜你想搜」两条真正的搜索建议。
        AD_ERROR_PAGE_HOT to true,
        // 1.15.4：下载推广（补 APK 场景）。在 1.15.3 基础上多收两处 ——
        // 弹窗里的商店区（tvStoreTitle / rlStore，两份布局 download_dialog*.xml 都带）
        // 与 guidecard.GuideCardManager 的「下载引导卡」（不预取、不弹卡）。
        // 1.15.3：只拦弹窗**内的推广**（不请求小游戏推荐 + 把推荐卡置 GONE）与 APK 下载的
        // 「跳应用市场」；**不拦弹窗本身**：宿主对 onCreateDialog 的返回值不判空，
        // 置 null 会让普通文件下载直接闪退，而且弹窗是下载的确认入口。
        UI_DOWNLOAD to true,
        UA_PATCH to true,
        MISC_HOST_AD to true,
        // 1.7.0：用户明确要求「常用引擎内置、无需在模块里手动开」→ 装上即生效（默认引擎 bing）
        UI_SEARCH_ENGINE to true,
        // 2.3.2：接管默认引擎。默认开 = 沿用 1.7.0 以来的行为（装上即把当前引擎设成模块默认引擎）；
        // 只想要「往切换栏多加几个引擎」的用户自己关掉即可。
        UI_SEARCH_ENGINE_TAKEOVER to true,
        // 1.15.0：主页快捷方式行数。默认关 —— 关着时一个 hook 都不生效，宿主怎么排就怎么排，
        // 只有用户主动开（并选了行数）才接管。
        UI_QUICKLINK_ROWS to false,
        // 1.15.7：主页滚动回弹。**默认 false**：关回弹等于拿掉宿主的边界手感反馈，
        // 保守起步 —— 用户明确不想要这个动效时才开。
        UI_HOME_BOUNCE to false,
        // 2.3.0：外部下载器。默认关 —— 打开后下载会离开宿主（浏览器下载列表里没有这条记录），
        // 属于明显改变行为的接管，只能由用户主动开。
        UI_DOWNLOAD_EXT to false,
        // 2.4.0：同步桥接。默认关 —— 要用户明确打开才从 Edge 搬书签 / 密码。
        SYNC_EDGE_BOOKMARKS to false,
        SYNC_EDGE_PASSWORDS to false,
        // 2.7.0：Chrome 来源，同样默认关。
        SYNC_CHROME_BOOKMARKS to false,
        SYNC_CHROME_PASSWORDS to false,
        MISC_UNLOCK_PREF to false,
        MISC_DEBUG to false,
        MISC_SECURITY to false
    )

    private const val UA_MODE_DEFAULT = "chrome"

    /** 默认搜索引擎 key；与 arrays.xml 的 search_engine_values 一致 */
    private const val SEARCH_ENGINE_DEFAULT = "bing"

    /** 框架接口；由 [MainHook] 注入 */
    @Volatile
    private var iface: XposedInterface? = null

    /**
     * 按组名取框架的 remote preferences。
     *
     * 返回的就是 `android.content.SharedPreferences` —— 框架把模块数据库包装成标准接口，
     * 所以直接用 `getBoolean` / `getString` / `all`，不需要任何私有类型。
     *
     * [on] 走默认组 [PREFS_NAME]；规则库（`adblock.AdRuleStore`）用另一个组 [AdRuleChannel.PREFS]。
     * 句柄按组名缓存 —— 每次 `getRemotePreferences` 都是一次跨进程往返。
     *
     * ⚠ 嵌入式框架（embedded framework）下此方法会抛 `UnsupportedOperationException`；
     * 这里统一吞成 null，功能退化为「全部开关用默认值」，宿主照常可用。
     */
    private val handles = ConcurrentHashMap<String, SharedPreferences>()

    fun remotePrefs(group: String): SharedPreferences? {
        handles[group]?.let { return it }
        val x = iface ?: return null
        return try {
            val h = x.getRemotePreferences(group)
            handles[group] = h
            h
        } catch (t: Throwable) {
            XLog.e("getRemotePreferences($group) 失败（嵌入式框架不支持远程首选项？）", t)
            null
        }
    }

    /**
     * 框架的开关句柄（组 [PREFS_NAME]）。
     *
     * 惰性建立并**只建一次** —— `getRemotePreferences` 每次调用都是一次跨进程往返，
     * 而 [on] 会被 hook 回调高频调用（宿主启动阶段尤其密集）。建立失败也不再重试，
     * 免得每次回调都去吃一次异常。
     */
    @Volatile
    private var remote: SharedPreferences? = null

    private var remoteFailed = false

    /**
     * 开关快照（2.0.1 改成**整体替换**）。
     *
     * 原实现是「`ConcurrentHashMap.clear()` 后逐条 put」：CHM 本身线程安全，
     * 但 **clear 到重建完成之间是「一个值都没有」**，而不是「旧值」。
     * 宿主里读开关的不止一个线程 —— UI 线程（布局 / 绘制回调）、WebView 的后台线程
     * （`shouldInterceptRequest`）、binder 线程都会进 `on()` / `onCached()`。
     * 落在那个窗口里的线程会拿到 null，`Feature.onCached()` 因此返回 false，
     * 那一帧的布局修正就被跳过（多行主页偶发「回退成 2 行」、下一帧又恢复）。
     *
     * 现在是一次性构造两张不可变 Map 再整个替换引用：读的一侧永远看到
     * 「某一份完整快照」，不存在中间态，也不需要任何读锁。
     * 框架给的 `SharedPreferences` 每次读都是一次跨进程往返，这层短 TTL 缓存照旧保留。
     */
    private class Snap(
        val bools: Map<String, Boolean>,
        val strings: Map<String, String>,
    )

    @Volatile
    private var snap = Snap(emptyMap(), emptyMap())

    @Volatile
    private var lastRefresh = 0L
    private const val CACHE_TTL_MS = 1000L

    /** 只放一个线程去拉全量；其余线程直接看旧快照，不会叠加跨进程往返 */
    private val refreshLock = Any()

    private val readFailureLogged = java.util.concurrent.atomic.AtomicBoolean(false)
    private val failureTicks = java.util.concurrent.atomic.AtomicInteger(0)

    /** 由 [MainHook] 在 `onModuleLoaded` / `onPackageLoaded` 里调用；重复调用无副作用 */
    fun attach(x: XposedInterface) {
        iface = x
    }

    /**
     * 预热快照（2.0.1）。
     *
     * 热路径（`onLayout` / `shouldInterceptRequest`）只读 [onCached]，不发起跨进程刷新 ——
     * 但快照要是空的，它们就会一直读到 null 而按「保守不动手」处理。所以在功能安装之前
     * 主动拉一次，让这批回调从第一帧起就有值可用。
     */
    fun warmUp() {
        refreshIfStale()
    }

    private fun handle(): SharedPreferences? {
        remote?.let { return it }
        if (remoteFailed) return null
        val x = iface ?: return null
        synchronized(this) {
            remote?.let { return it }
            if (remoteFailed) return null
            return try {
                x.getRemotePreferences(PREFS_NAME).also {
                    remote = it
                    XLog.v(
                        "【诊断】remote preferences 已就绪（组=$PREFS_NAME），" +
                            "初始 ${it.all.size} 个开关：${it.all.keys.sorted()}"
                    )
                }
            } catch (t: Throwable) {
                remoteFailed = true
                XLog.e("getRemotePreferences($PREFS_NAME) 失败，全部开关回退默认值", t)
                null
            }
        }
    }

    /** 当前读到的全部开关（诊断用） */
    private fun snapshot(): Map<String, *>? =
        runCatching { handle()?.all }.getOrNull()

    private fun refreshIfStale() {
        if (System.currentTimeMillis() - lastRefresh < CACHE_TTL_MS) return
        synchronized(refreshLock) {
            val now = System.currentTimeMillis()
            if (now - lastRefresh < CACHE_TTL_MS) return
            lastRefresh = now
            val all = snapshot()
            if (all == null) {
                noteFailure(null)
                return
            }
            failureTicks.set(0)
            val bools = HashMap<String, Boolean>(all.size * 2)
            val strings = HashMap<String, String>(all.size)
            for ((k, v) in all) {
                when (v) {
                    is Boolean -> bools[k] = v
                    is String -> {
                        strings[k] = v
                        // 宿主读不到 XML 的 app:defaultValue，字符串形式的真假值也认一下
                        v.toBooleanStrictOrNull()?.let { bools[k] = it }
                    }
                }
            }
            snap = Snap(bools, strings)
        }
    }

    /** 读不到配置时的降噪计数：连续几次才打一行，避免热路径刷屏 */
    private fun noteFailure(key: String?) {
        if (readFailureLogged.get()) return
        if (failureTicks.incrementAndGet() < 3) return
        readFailureLogged.set(true)
        XLog.i(
            "读取开关失败，回退到默认值" +
                (key?.let { "（$it=${DEFAULTS[it] ?: false}）" } ?: "（remote preferences 不可用）")
        )
    }

    private fun raw(key: String): Any? {
        refreshIfStale()
        val s = snap
        s.bools[key]?.let { return it }
        s.strings[key]?.let { return it }
        return null
    }

    /** 把快照里的原始值折成布尔；null / 不可解析走默认值（默认值一律保守） */
    private fun decode(r: Any?, key: String): Boolean {
        val def = DEFAULTS[key] ?: false
        return when (r) {
            is Boolean -> r
            is String -> r.toBooleanStrictOrNull() ?: def
            else -> def
        }
    }

    /**
     * 读开关；未写入过的 key 用 [DEFAULTS] 的默认值。
     *
     * 注意：这里**不会**因为读不到配置就放宽行为 —— 读不到就按默认值走，
     * 而默认值一律是保守值，绝不允许出现「读不到配置 = 全功能打开」。
     */
    fun on(key: String): Boolean {
        val r = raw(key)
        if (r == null) noteFailure(key)
        return decode(r, key)
    }

    /**
     * 总开关 + 单项开关，**同一份快照**一次判完（2.0.1）。
     *
     * 原来 [Feature.on] 写的是 `masterOn() && on(key)` —— 两次 TTL 判断、两次 map 查找，
     * 而 13 组功能的每个回调都在这条路上。总闸关掉时这里直接短路，第二个 key 都不查。
     */
    fun onWithMaster(key: String): Boolean {
        refreshIfStale()
        val s = snap
        val masterValue: Any? = s.bools[MASTER] ?: s.strings[MASTER]
        if (!decode(masterValue, MASTER)) return false
        val r: Any? = s.bools[key] ?: s.strings[key]
        return decode(r, key)
    }

    /**
     * 只读本地快照的开关值，**绝不发起跨进程刷新**（1.15.5）。
     *
     * 给布局 / 绘制这类同步热路径用：[on] 在快照过期时会走 [refreshIfStale] →
     * `handle().all`，那是一次跨进程往返 —— 它落在帧内就是实打实的掉帧。
     * 热路径只认上一次快照，快照的新鲜度交给低频调用点（如 `getShowSiteCount`）去刷新。
     *
     * 返回 `null` 表示「本地快照里还没有这个 key」，由调用方决定兜底策略 ——
     * 通常是保守跳过，不会因此放宽行为。
     */
    fun onCached(key: String): Boolean? = snap.bools[key]

    /** 总开关单独走一条：任何单功能开关都不能绕开它 */
    fun masterOn(): Boolean = on(MASTER)

    fun uaMode(): String =
        (raw(UA_MODE) as? String)?.takeIf { it.isNotBlank() } ?: UA_MODE_DEFAULT

    /** 自定义 UA 串（2.3.1）；没写过就是空串，[com.hupan.hookbrowser.features.UaBuilder] 会退回 Chrome 移动版 */
    fun uaCustom(): String = (raw(UA_CUSTOM) as? String).orEmpty()

    /** 目标搜索引擎 key（bing/google/yandex/baidu）；没写入或值非法时回退默认 */
    fun searchEngineTarget(): String =
        (raw(SEARCH_ENGINE_TARGET) as? String)?.takeIf { it.isNotBlank() } ?: SEARCH_ENGINE_DEFAULT

    /**
     * 目标外部下载器 key（2.3.0）。
     *
     * 值非法 / 没写入时回退 [ExternalDownloaders.DEFAULT_TARGET] —— 配置被改坏时回落到
     * 自己认识的那个，而不是猜一个：猜错等于把下载悄悄吞掉。
     */
    fun externalDownloader(): String {
        val v = raw(EXT_DL_TARGET) as? String
        return if (v != null && ExternalDownloaders.isKnown(v)) v else ExternalDownloaders.DEFAULT_TARGET
    }

    /**
     * 书签导入方式（2.7.1）：[SyncContract.BOOKMARK_MODE_MERGE] 合并；其余一律回退
     * [SyncContract.BOOKMARK_MODE_OVERWRITE]（旧行为）。
     */
    fun syncBookmarkMode(): String {
        val v = raw(SYNC_BOOKMARK_MODE) as? String
        return if (v == SyncContract.BOOKMARK_MODE_MERGE) v else SyncContract.BOOKMARK_MODE_OVERWRITE
    }

    /**
     * 书签栏位置（2.7.1）：[SyncContract.BOOKMARK_BAR_MAIN] 来源文件夹本身作为书签栏；
     * 其余一律回退 [SyncContract.BOOKMARK_BAR_SUB]（旧行为，来源文件夹下再建「收藏夹栏」）。
     */
    fun syncBookmarkBarMode(): String {
        val v = raw(SYNC_BOOKMARK_BAR_MODE) as? String
        return if (v == SyncContract.BOOKMARK_BAR_MAIN) v else SyncContract.BOOKMARK_BAR_SUB
    }

    /**
     * 主页快捷方式的行数上限（1.15.0）。
     *
     * 返回 0 表示「不限制」：开关关着、或值读不出来时都是 0，宿主维持自己的排布。
     * 读不到配置不会放宽行为 —— 这里宁可不管，也不猜一个行数去截断。
     */
    fun quickLinkRows(): Int {
        if (!on(UI_QUICKLINK_ROWS)) return 0
        val v = (raw(UI_QUICKLINK_ROWS_VALUE) as? String)?.trim().orEmpty()
        return v.toIntOrNull()?.takeIf { it > 0 } ?: QuickLinkRows.DEFAULT.toIntOrNull() ?: 0
    }

    /** 供设置页首次运行时铺默认值，保证模块进程与宿主进程看到同一套值 */
    fun defaultEntries(): Map<String, Boolean> = DEFAULTS

    /**
     * 某个开关的默认值（设置页展示用）。
     *
     * 1.11.0 起界面不再读 `prefs.xml` 的 `app:defaultValue`（那份 XML 随界面重建删除），
     * 默认值只能有一个真源 —— 就是这里。未登记的 key 按保守值 false 处理。
     */
    fun defaultOf(key: String): Boolean = DEFAULTS[key] ?: false
}
