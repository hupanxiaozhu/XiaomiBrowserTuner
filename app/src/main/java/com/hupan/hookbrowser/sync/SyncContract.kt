package com.hupan.hookbrowser.sync

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 模块自带的同步桥接通道：Edge/Chrome 进程把读到的数据写进来，小米浏览器进程再读出去。
 *
 * 为什么不直接把文件写到公共目录：
 *  - Android 10+ 的分区存储下，别的应用的私有目录互不可见，公共目录又要额外权限；
 *  - 模块 App 自己的 `filesDir` 只有模块进程能写，Edge / 小米浏览器都得通过本模块的
 *    ContentProvider 才能碰到文件。Provider 用调用方包名白名单挡住其它应用，
 *    比把文件撒到 `/sdcard` 干净。
 *
 * 文件四份，名字固定，`openFile` 不接受任意路径（杜绝路径穿越）：
 *  - `edge_bookmarks.json` / `edge_passwords.json`：Edge 的书签原文副本 / 密码导出；
 *  - `chrome_bookmarks.json` / `chrome_passwords.json`：Chrome 的书签原文副本 / 密码导出（2.7.0）。
 */
internal object SyncContract {
    const val AUTHORITY = "com.hupan.hookbrowser.sync"
    const val BASE_URI = "content://$AUTHORITY/"

    /**
     * 2.4.1：Edge 导出完成后的就绪广播（显式指定包名 com.android.browser，只发给浏览器进程里
     * 动态注册的接收器）。接收器只做一件事 —— 触发一次导入检查。广播收不到时，浏览器
     * onResume 的兜底检查照常工作，不依赖它。
     */
    const val ACTION_SYNC_READY = "com.hupan.hookbrowser.action.SYNC_READY"

    /** 2.5.0：模块界面「立即同步」通知 Edge 立即导出一次（显式发给 Edge 包名）。 */
    const val ACTION_REQUEST_EXPORT = "com.hupan.hookbrowser.action.REQUEST_EXPORT"

    /** 2.5.0：模块界面「立即同步」通知小米浏览器清掉已导入哈希并立即检查。 */
    const val ACTION_FORCE_SYNC = "com.hupan.hookbrowser.action.FORCE_SYNC"

    /** 2.5.0：宿主设置页的同步入口（由 SyncEntry 注入的 Preference 启动模块界面）。 */
    const val ACTION_OPEN_SYNC = "com.hupan.hookbrowser.action.OPEN_SYNC"

    const val FILE_BOOKMARKS = "edge_bookmarks.json"
    const val FILE_PASSWORDS = "edge_passwords.json"
    const val FILE_CHROME_BOOKMARKS = "chrome_bookmarks.json"
    const val FILE_CHROME_PASSWORDS = "chrome_passwords.json"
    val FILES = setOf(FILE_BOOKMARKS, FILE_PASSWORDS, FILE_CHROME_BOOKMARKS, FILE_CHROME_PASSWORDS)

    /** 2.7.1：书签导入方式（覆盖 / 合并）。 */
    const val BOOKMARK_MODE_OVERWRITE = "overwrite"
    const val BOOKMARK_MODE_MERGE = "merge"

    /** 2.7.1：书签栏位置（来源文件夹下再建子文件夹 / 来源文件夹本身作为书签栏）。 */
    const val BOOKMARK_BAR_SUB = "sub"
    const val BOOKMARK_BAR_MAIN = "main"

    const val PKG_BROWSER = "com.android.browser"
    const val PKG_EDGE = "com.microsoft.emmx"
    const val PKG_CHROME = "com.android.chrome"
    const val PKG_PASSWORDS = "com.miui.passwords"
    const val PKG_MODULE = "com.hupan.hookbrowser"

    /** 允许读写桥接文件的调用方：模块自己、小米浏览器、Edge（以及给以后装 Chrome 留的位置）。 */
    val ALLOWED_CALLERS = setOf(PKG_MODULE, PKG_BROWSER, PKG_EDGE, PKG_CHROME)

    /** 在书签源应用进程里跑的包名。 */
    val SOURCE_PACKAGES = setOf(PKG_EDGE, PKG_CHROME)

    fun uriFor(name: String): Uri = Uri.parse(BASE_URI + name)

    /** 只认两份固定文件；其余 Uri 一律当不存在处理。 */
    fun nameOf(uri: Uri): String? = uri.lastPathSegment?.takeIf { it in FILES }

    fun fileFor(context: Context, name: String): File = File(File(context.filesDir, "sync"), name)

    fun sha256(bytes: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append(String.format("%02x", b.toInt() and 0xff))
        return sb.toString()
    }

    fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))
}

/** 一条书签节点：文件夹 `url == null` 且带 [children]；书签项 `url != null`。 */
internal class BookmarkNode(
    val title: String,
    val url: String?,
    val children: List<BookmarkNode>,
)

/**
 * Chromium 系（Chrome / Edge）的 `Bookmarks` JSON 解析。
 *
 * 结构（节选）：
 * ```
 * { "roots": {
 *     "bookmark_bar": { "type": "folder", "name": "收藏夹栏", "children": [ ... ] },
 *     "other": { ... },
 *     "synced": { ... } } }
 * ```
 * 子项里 `type == "url"` 的带 `url`；文件夹带 `children`。我们只取这三类根，其它字段一律忽略。
 */
internal object BookmarkJson {
    val ROOT_KEYS = listOf("bookmark_bar", "other", "synced")

    fun parse(text: String): List<Pair<String, BookmarkNode>>? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val roots = root.optJSONObject("roots") ?: return null
        val out = ArrayList<Pair<String, BookmarkNode>>()
        for (key in ROOT_KEYS) {
            val node = roots.optJSONObject(key) ?: continue
            out.add(key to parseNode(node))
        }
        return out
    }

    private fun parseNode(o: JSONObject): BookmarkNode {
        val children = ArrayList<BookmarkNode>()
        val arr = o.optJSONArray("children")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val child = arr.optJSONObject(i) ?: continue
                children.add(parseNode(child))
            }
        }
        val rawUrl = o.optString("url")
        val url = if (o.optString("type") == "url" || rawUrl.isNotBlank()) {
            rawUrl.takeIf { it.isNotBlank() }
        } else {
            null
        }
        return BookmarkNode(o.optString("name"), url, children)
    }
}
