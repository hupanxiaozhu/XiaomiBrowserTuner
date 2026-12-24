package com.hupan.hookbrowser.sync

import android.content.Context
import android.content.Intent
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.Xp

/**
 * 把「Edge / Chrome 书签与密码同步」入口塞进小米浏览器设置页的「通用」分组（2.5.0，2.7.0 扩到 Chrome）。
 *
 * 参考增强版的做法：hook `MainPreferenceFragment#initGeneralCategory()`，
 * 用 `findPreference("pref_header_key_general")` 拿到分组容器，再反射新建
 * `androidx.preference.Preference` 并 `addPreference`。点击后启动模块自己的
 * [com.hupan.hookbrowser.ui.MainActivity]（Action `ACTION_OPEN_SYNC`），直接进入同步页。
 *
 * 只依赖小米浏览器 20.34 已核实的类名；宿主改版找不到类时 Hooks 会跳过、只记日志。
 */
internal object SyncEntry {

    private const val KEY = "hupan_sync_entry"
    private const val TITLE = "Edge / Chrome 书签与密码同步"
    private const val SUMMARY = "打开 Edge 或 Chrome 导出，切回小米浏览器自动导入；点此查看开关与状态"
    private const val GROUP_KEY = "pref_header_key_general"
    private const val CLS_PREF = "androidx.preference.Preference"

    @Volatile
    private var logged = false

    fun install(cl: ClassLoader) {
        runCatching {
            Hooks.hookAfter(
                cl,
                "com.android.browser.preferences.fragment.MainPreferenceFragment",
                "initGeneralCategory",
            ) { call ->
                runCatching { inject(call.thisObject, cl) }
                    .onFailure { XLog.v { "同步入口注入失败：${it.javaClass.simpleName}" } }
            }
        }.onFailure { XLog.e("同步入口钩子安装失败", it) }
    }

    private fun inject(fragment: Any?, cl: ClassLoader) {
        if (fragment == null) return
        if (Xp.call(fragment, "findPreference", KEY) != null) return

        val group = Xp.call(fragment, "findPreference", GROUP_KEY) ?: return
        val prefCls = Xp.findClass(CLS_PREF, cl)
            ?: Xp.findClass(CLS_PREF, fragment.javaClass.classLoader)
            ?: return
        val context = Xp.call(group, "getContext") as? Context
            ?: Xp.call(fragment, "getContext") as? Context
            ?: return
        val pref = Xp.newInstance(prefCls, context) ?: return

        Xp.call(pref, "setKey", KEY)
        Xp.call(pref, "setTitle", TITLE)
        Xp.call(pref, "setSummary", SUMMARY)
        val intent = Intent(SyncContract.ACTION_OPEN_SYNC)
            .setClassName(SyncContract.PKG_MODULE, "com.hupan.hookbrowser.ui.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Xp.call(pref, "setIntent", intent)
        Xp.call(group, "addPreference", pref)
        if (!logged && Xp.call(fragment, "findPreference", KEY) != null) {
            logged = true
            XLog.i("设置页已注入「$TITLE」入口")
        }
    }
}
