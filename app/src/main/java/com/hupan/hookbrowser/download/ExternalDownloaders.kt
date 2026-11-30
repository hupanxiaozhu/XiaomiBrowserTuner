package com.hupan.hookbrowser.download

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.hupan.hookbrowser.XLog

/**
 * 第三方下载器的 Intent 适配层（2.3.0，跑在<b>宿主进程</b>里）。
 *
 * ## 为什么要这一层
 *
 * 各家「接收一条下载任务」的接口都不是 Android 标准：ADM 用 `ACTION_MAIN` + 私有组件名 +
 * `EXTRA_TEXT`；1DM（原 IDM）用 `ACTION_VIEW` + data + `extra_filename`；系统选择器什么都能接。
 * 把差异收在这里，feature 只决定「什么时候交出去」，这里负责「怎么交」。
 *
 * ## 包名 / 组件名的依据
 *
 * - ADM：四种签名（`com.dv.adm` 免费、`com.dv.adm.pay` 付费、`com.dv.get` 极速、
 *   `com.dv.get.pro` 极速付费），接收 Activity 一律 `com.dv.adm.AEditor`；
 *   URL 走 `Intent.EXTRA_TEXT`，文件名走私有 extra `com.android.extra.filename`。
 * - 1DM：`idm.internet.download.manager[.plus|.adm.lite]`，接收 Activity 是
 *   `idm.internet.download.manager.Downloader`；URL 走 data，文件名走 `extra_filename`。
 * - 系统选择器：`ACTION_VIEW` + `createChooser`，由用户当场挑，零适配、零包名维护。
 *
 * 这些是下载器自己的公开集成方式，与宿主版本无关 —— 换宿主不会失效，换下载器版本才可能要改。
 *
 * ## 失败一律回落
 *
 * 没装（ActivityNotFoundException）、被系统拦（SecurityException）、目标不合法，全部返回 false，
 * 调用方继续走宿主自己的下载。这里绝不把异常抛出去：**下载丢了比不接管严重得多**。
 *
 * ## 为什么用显式组件而不是隐式 Intent
 *
 * 显式 `ComponentName` 不受 Android 11+ 包可见性（queries）限制，模块不需要为此在 manifest 里
 * 声明下载器包名；同时也避免「装了别的能接 http 的 App，结果把下载抢走」。
 */
internal object ExternalDownloaders {

    /** ADM（Advanced Download Manager） */
    const val TARGET_ADM = "adm"

    /** 1DM（原 IDM） */
    const val TARGET_1DM = "1dm"

    /** 每次弹系统选择器，由用户当场挑 */
    const val TARGET_CHOOSER = "chooser"

    /** 没配置过时的目标：ADM 是安卓上最常见的一个 */
    const val DEFAULT_TARGET = TARGET_ADM

    /** ADM 的四种签名，按「付费 → 免费 → 极速付费 → 极速免费」试，都装时优先付费版 */
    private val ADM_PACKAGES = listOf("com.dv.adm.pay", "com.dv.adm", "com.dv.get.pro", "com.dv.get")

    /** ADM 接收下载任务的 Activity（四个签名的类名相同） */
    private const val ADM_ACTIVITY = "com.dv.adm.AEditor"

    /** 1DM 的三种签名 */
    private val ONEDM_PACKAGES = listOf(
        "idm.internet.download.manager.plus",
        "idm.internet.download.manager",
        "idm.internet.download.manager.adm.lite",
    )

    /** 1DM 接收下载任务的 Activity */
    private const val ONEDM_ACTIVITY = "idm.internet.download.manager.Downloader"

    /** 开关里写进来的值是否是我们认识的目标（配置被改坏时用默认值，不猜） */
    fun isKnown(target: String): Boolean =
        target == TARGET_ADM || target == TARGET_1DM || target == TARGET_CHOOSER

    /**
     * 把一条下载交给外部下载器。
     *
     * @param ctx 宿主里的 Activity / Application（会补 `NEW_TASK`）
     * @param target [TARGET_ADM] / [TARGET_1DM] / [TARGET_CHOOSER]
     * @param url 直链；非 http(s) 一律不接（blob / data / m3u8 交给宿主自己）
     * @param fileName 宿主算出来的文件名，可空（下载器自己从 URL 猜）
     * @param mime 宿主给的 MIME，可空
     * @return true = 已经交出去，调用方应阻断宿主自己的入队；false = 没交成，原样放行
     */
    fun dispatch(
        ctx: Context?,
        target: String,
        url: String?,
        fileName: String?,
        mime: String?,
    ): Boolean {
        val goodUrl = url?.trim().orEmpty()
        if (ctx == null || !goodUrl.startsWith("http")) return false
        if (!isKnown(target)) return false
        val name = fileName?.trim()?.takeIf { it.isNotEmpty() } ?: guessName(goodUrl)
        val ok = when (target) {
            TARGET_ADM -> startFirst(ctx, ADM_PACKAGES) { adm(goodUrl, name, it) }
            TARGET_1DM -> startFirst(ctx, ONEDM_PACKAGES) { onedm(goodUrl, name, mime, it) }
            else -> start(ctx, chooser(goodUrl, mime))
        }
        XLog.i(
            if (ok) "已把下载交给外部下载器（$target）：$name"
            else "外部下载器不可用（$target），回落到宿主下载：$name"
        )
        return ok
    }

    // ------------------------------------------------------------------ Intent 构造

    /** ADM：`ACTION_MAIN` + 显式组件；URL 走 EXTRA_TEXT，文件名走私有 extra */
    private fun adm(url: String, fileName: String, pkg: String): Intent =
        Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, ADM_ACTIVITY)
            putExtra(Intent.EXTRA_TEXT, url)
            putExtra("com.android.extra.filename", fileName)
        }

    /** 1DM：`ACTION_VIEW` + data；文件名走 `extra_filename` */
    private fun onedm(url: String, fileName: String, mime: String?, pkg: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), mime?.takeIf { it.isNotBlank() } ?: "*/*")
            component = ComponentName(pkg, ONEDM_ACTIVITY)
            putExtra("extra_filename", fileName)
        }

    /** 系统选择器：把 URL 交给所有声明能处理它的 App，由用户挑 */
    private fun chooser(url: String, mime: String?): Intent {
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), mime?.takeIf { it.isNotBlank() } ?: "*/*")
        }
        return Intent.createChooser(view, "选择下载器")
    }

    // ------------------------------------------------------------------ 启动

    /**
     * 按顺序试每个包名，第一个能拉起的就用。
     *
     * 同一个 App 的免费 / 付费签名是不同包名、可共存，所以逐个试；
     * 没装的包名会抛 `ActivityNotFoundException`，由 [start] 吃掉。
     */
    private fun startFirst(
        ctx: Context,
        packages: List<String>,
        build: (String) -> Intent,
    ): Boolean {
        for (pkg in packages) if (start(ctx, build(pkg))) return true
        return false
    }

    /** 真正发 Intent；任何失败都吞掉并返回 false（绝不把异常抛回 hook 回调） */
    private fun start(ctx: Context, intent: Intent): Boolean = try {
        // hook 拿到的可能是 Activity，也可能是 Application Context；后者必须 NEW_TASK
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        true
    } catch (t: Throwable) {
        XLog.v("外部下载器启动失败：${t.javaClass.simpleName} ${t.message}")
        false
    }

    /** 宿主没给文件名时从 URL 末段猜一个（去查询串、URL 解码；猜不出就用时间戳） */
    private fun guessName(url: String): String {
        val path = url.substringBefore('#').substringBefore('?')
        val last = path.substringAfterLast('/', "")
        val decoded = try {
            java.net.URLDecoder.decode(last, "UTF-8")
        } catch (t: Throwable) {
            last
        }
        return decoded.takeIf { it.isNotBlank() && it.contains('.') }
            ?: "download_${System.currentTimeMillis()}"
    }
}