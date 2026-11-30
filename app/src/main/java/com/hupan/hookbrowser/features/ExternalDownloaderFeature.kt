package com.hupan.hookbrowser.features

import android.content.Context
import com.hupan.hookbrowser.Config
import com.hupan.hookbrowser.Hooks
import com.hupan.hookbrowser.XLog
import com.hupan.hookbrowser.download.ExternalDownloaders

/**
 * 外部下载器接管（2.3.0 · 测试版，默认关）。
 *
 * ## 挂在哪
 *
 * `com.android.browser.DownloadHandler#requestDownloadNoStream` —— 普通文件下载的唯一入队出口。
 * 20.32 反汇编实证：4 个 `onDownloadStart` 重载最后都 `invoke-static` 到它，方法体里才真正
 * 组 `DownloadManager$Request`、调 `XlSdkEnqueueHelper#enqueueForSaveFile`（迅雷引擎）/ 系统下载器。
 * 卡在这里等于卡住所有非流式下载，而且它是用户点完弹窗按钮之后才走的路径 ——
 * 弹窗、文件信息、改名、选目录这些宿主 UI 一律照旧，只是最后不落进宿主的下载。
 *
 * ## 形参表（20.32 的 `MethodParameters` 标注原文）
 *
 * ```
 * requestDownloadNoStream(activity, referer, request, userAgent, description,
 *                       addressString, mimetype, cookies, savePath, fileName,
 *                       showDocumentPopup, isCustomApp, shouldToast, url, fragment)
 * ```
 *
 * 取 url(13) / fileName(9) / mimetype(6) / activity(0) 就够发一条外部 Intent。
 * 这串下标按签名位置写死，宿主增删参数就得跟着改 —— 取不到就静默放行，不会把宿主下载搞坏。
 *
 * ## 为什么用 `p.result = null` 阻断是安全的
 *
 * 它是 `void` 方法，返回值无人使用。这与 1.15.3 那次「`onCreateDialog` 返回 null 被宿主
 * 直接调方法 → NPE」是两回事：那次调用方对返回值不判空，这次压根没有返回值。
 * 阻断后调用方仍会执行 `fragment.setDownloadId(...)` 等收尾，弹窗正常关掉。
 *
 * ## 测试版的范围
 *
 * 只接管普通文件下载。APK 走 `DownloadHandler#downloadCustomApk` 那条独立链路，
 * m3u8 / 流媒体仍由宿主的迅雷引擎处理 —— 两者都不受本开关影响。
 */
internal object ExternalDownloaderFeature : Feature(Config.UI_DOWNLOAD_EXT) {

    private const val HANDLER = "com.android.browser.DownloadHandler"
    private const val ENQUEUE = "requestDownloadNoStream"

    /** 形参下标（见类注释的签名原文） */
    private const val I_ACTIVITY = 0
    private const val I_MIMETYPE = 6
    private const val I_FILE_NAME = 9
    private const val I_URL = 13

    override fun install(cl: ClassLoader) {
        Hooks.hook(cl, HANDLER, ENQUEUE) { p ->
            if (!on()) return@hook
            val url = p.args.getOrNull(I_URL) as? String
            if (url.isNullOrBlank()) return@hook
            val ctx = p.args.getOrNull(I_ACTIVITY) as? Context
            val fileName = p.args.getOrNull(I_FILE_NAME) as? String
            val mime = p.args.getOrNull(I_MIMETYPE) as? String
            if (!ExternalDownloaders.dispatch(ctx, Config.externalDownloader(), url, fileName, mime)) {
                return@hook
            }
            // 交出去了：阻断宿主自己的入队（void 方法，返回值无人使用）
            p.result = null
            XLog.v("外部下载器已接管：url=$url")
        }
    }
}