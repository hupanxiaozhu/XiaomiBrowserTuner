package com.hupan.hookbrowser.features

import android.os.Build
import com.hupan.hookbrowser.Config
import com.hupan.hookbrowser.Hooks
import java.util.Locale

/**
 * UA 伪装：抹掉 UA 里的 `XiaoMi/MiuiBrowser/x.y.z` 标识。
 *
 * 还原自 base.apk：hook `WebViewSettingConfig` 的三个方法，返回自行拼接的 UA。
 * 原版把 UA 串硬编码在 dex 里（Chrome/135、Chrome/116），浏览器或系统升级后就会失真，
 * 这里改为可选模式，真机信息从 Build / Locale 实时取。
 */
internal object UaFeature : Feature(Config.UA_PATCH) {

    private const val CLS = "com.android.browser.util.WebViewSettingConfig"

    override fun install(cl: ClassLoader) {
        // 2.3.1 补的第一条：`getUserAgentString(Context, int)` 才是**给 WebView 用的主出口**
        // （20.32 实证，带 Context + 类型两个参数）。2.3.0 之前只挂了 getDefaultUserAgent，
        // 于是「有的请求换了、有的没换」—— 这就是「UA 不太成功」的根因。
        Hooks.hook(cl, CLS, "getUserAgentString") { p ->
            if (on()) p.result = ua()
        }
        // 2.3.1 补的第二条：宿主设置里自己存的那份自定义 UA —— 不盖掉它，它在部分链路上会盖掉我们。
        Hooks.hook(cl, CLS, "getCustomUserAgent") { p ->
            if (on()) p.result = ua()
        }
        Hooks.hook(cl, CLS, "getDefaultUserAgent") { p ->
            if (on()) p.result = ua()
        }
        // 不带「天鹅」（SearchCraft）标识的那份 UA，同样一起换掉
        Hooks.hook(cl, CLS, "getUserAgentStringWithoutSwan") { p ->
            if (on()) p.result = ua()
        }
        // 后缀 getter：置空等于彻底不追加 XiaoMi/MiuiBrowser 段
        Hooks.hook(cl, CLS, "getMiuiBrowserUseragentSuffix") { p ->
            if (on()) p.result = ""
        }
        // 20.6（平板）同一个方法叫 getMiuiBrowserUserAgentSuffix —— **大写 A**。
        // 名字只差一个字母，挂不上就是「手机上 UA 换了、平板没换」，所以两条都挂。
        Hooks.hook(cl, CLS, "getMiuiBrowserUserAgentSuffix") { p ->
            if (on()) p.result = ""
        }
    }

    /** 该用的 UA 串（模式 + 自定义串一起交给 [UaBuilder.build]） */
    private fun ua(): String = UaBuilder.build(Config.uaMode(), Config.uaCustom())
}

internal object UaBuilder {

    const val MODE_CHROME = "chrome"
    const val MODE_MULTI = "multi"
    const val MODE_DESKTOP = "desktop"

    /** 2.3.1：用户自己输入一整串 UA（串存在 [com.hupan.hookbrowser.Config.UA_CUSTOM]） */
    const val MODE_CUSTOM = "custom"

    /** Chrome 移动版：真机信息 + 固定 Chrome 版本，不含任何小米浏览器标识 */
    private fun chromeMobile(): String {
        val lang = Locale.getDefault().language
        val country = Locale.getDefault().country
        return "Mozilla/5.0 (Linux; U; Android " + Build.VERSION.RELEASE +
            "; " + lang + "-" + country +
            " Build/" + Build.MODEL +
            ") AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/135.0.7049.79 Mobile Safari/537.36"
    }

    /** 多 App 伪装：与 base.apk 中的硬编码串一致 */
    private fun multiApp(): String =
        "Mozilla/5.0 (Linux; U; Android " + Build.VERSION.RELEASE +
            ") AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/135.0.7049.79 Mobile Safari/537.36 " +
            "SearchCraft/2.8.2 baiduboxapp/3.2.5.10 BingWeb/9.1 ALiSearchApp/2.4 WeChat/arm64"

    /** 桌面版：强制站点返回 PC 页面 */
    private fun desktop(): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/116.0.0.0 Safari/537.36"

    /**
     * 拼出最终 UA 串。
     *
     * @param mode 见 MODE_* 常量
     * @param custom 用户自己输入的那串（仅 [MODE_CUSTOM] 用）。**空串 / 全空白时退回 Chrome 移动版**：
     *               空 UA 会让一批站点直接拒绝服务，比伪装失败严重得多。
     */
    fun build(mode: String?, custom: String = ""): String = when (mode) {
        MODE_MULTI -> multiApp()
        MODE_DESKTOP -> desktop()
        MODE_CUSTOM -> custom.trim().takeIf { it.isNotEmpty() } ?: chromeMobile()
        else -> chromeMobile()
    }
}
