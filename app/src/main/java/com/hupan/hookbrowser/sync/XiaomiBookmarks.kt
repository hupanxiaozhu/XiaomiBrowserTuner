package com.hupan.hookbrowser.sync

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import com.hupan.hookbrowser.XLog

/**
 * 把 Edge / Chrome 的 `Bookmarks` / `AccountBookmarks` JSON 单向镜像进小米浏览器书签。
 *
 * 走宿主自己的 `content://com.miui.browser/bookmarks`（BrowserProvider2）。这段代码运行在
 * 小米浏览器进程内（模块 hook），与 Provider 同 uid，写入会通过 `checkWritePerson()` 的
 * 同进程校验；从 adb shell 或别的 App 写会被它拦下来，这是预期行为。
 *
 * 每个来源（Edge / Chrome）维护自己的顶层文件夹（`sync3 = edge_bookmarks` / `chrome_bookmarks`）。
 * 2.7.1 起支持两种布局与两种写入方式：
 *
 *  - 书签栏位置 `barMode`：
 *      - [SyncContract.BOOKMARK_BAR_SUB]（子文件夹，默认）：顶层文件夹下建「收藏夹栏」子文件夹；
 *      - [SyncContract.BOOKMARK_BAR_MAIN]（主文件夹）：顶层文件夹本身作为书签栏，
 *        `bookmark_bar` 的条目直接挂在该文件夹下，不再多一层「收藏夹栏」。
 *  - 导入方式 `mode`：
 *      - [SyncContract.BOOKMARK_MODE_OVERWRITE]（覆盖，默认）：先清空来源文件夹再重建；
 *      - [SyncContract.BOOKMARK_MODE_MERGE]（合并）：保留已有内容，按 URL 去重追加，
 *        同名文件夹复用。
 *
 * 小米原有书签不受影响；单向，不写回来源浏览器。
 */
internal object XiaomiBookmarks {

    private const val URI_STR = "content://com.miui.browser/bookmarks"

    /** 2.7.0：来源对应的同步标识与文件夹名。 */
    const val SYNC_EDGE = "edge_bookmarks"
    const val SYNC_CHROME = "chrome_bookmarks"
    const val TITLE_EDGE = "Edge 书签"
    const val TITLE_CHROME = "Chrome 书签"

    fun import(
        context: Context,
        text: String,
        syncKey: String,
        rootTitle: String,
        barMode: String,
        mode: String,
    ): Boolean {
        val parsed = BookmarkJson.parse(text) ?: run {
            XLog.i("书签导入（$rootTitle）：Bookmarks JSON 解析失败")
            return false
        }
        val cr = context.contentResolver
        val uri = Uri.parse(URI_STR)
        val rootId = ensureRoot(cr, uri, syncKey, rootTitle) ?: return false

        val overwrite = mode != SyncContract.BOOKMARK_MODE_MERGE
        val mainBar = barMode == SyncContract.BOOKMARK_BAR_MAIN
        val knownUrls: MutableSet<String>? = if (overwrite) null else HashSet()
        if (overwrite) {
            childIds(cr, uri, rootId).forEach { deleteTree(cr, uri, it) }
        } else {
            collectUrls(cr, uri, rootId, knownUrls!!)
        }

        var total = 0
        var pos = if (overwrite) 0L else nextPosition(cr, uri, rootId)
        for ((key, node) in parsed) {
            if (key == "bookmark_bar" && mainBar) {
                val r = writeNodes(cr, uri, rootId, node.children, knownUrls, pos)
                total += r.first
                pos = r.second
                continue
            }
            val name = when (key) {
                "bookmark_bar" -> node.title.ifBlank { "收藏夹栏" }
                "other" -> node.title.ifBlank { "其他收藏夹" }
                "synced" -> node.title.ifBlank { "移动收藏夹" }
                else -> node.title
            }
            val folderId = if (overwrite) {
                insertFolder(cr, uri, name, rootId, pos)
            } else {
                ensureFolder(cr, uri, rootId, name, pos)
            } ?: continue
            val childStart = if (overwrite) 0L else nextPosition(cr, uri, folderId)
            val r = writeNodes(cr, uri, folderId, node.children, knownUrls, childStart)
            total += r.first
            pos++
        }
        runCatching { cr.notifyChange(uri, null) }
        XLog.i(
            "书签导入：已写入 $total 条到「$rootTitle」" +
                "（书签栏=${if (mainBar) "主文件夹" else "子文件夹"}，" +
                "方式=${if (overwrite) "覆盖" else "合并"}）"
        )
        return true
    }

    private fun ensureRoot(
        cr: android.content.ContentResolver,
        uri: Uri,
        syncKey: String,
        rootTitle: String,
    ): Long? {
        runCatching {
            cr.query(
                uri, arrayOf("_id"),
                "folder=1 AND sync3=? AND deleted=0", arrayOf(syncKey), "_id ASC"
            )?.use { c ->
                if (c.moveToFirst()) return c.getLong(0)
            }
        }
        val parent = findTopFolder(cr, uri)
        val values = ContentValues().apply {
            put("title", rootTitle)
            put("folder", 1)
            put("position", 1000L)
            put("sync3", syncKey)
            put("deleted", 0)
            if (parent != null) put("parent", parent)
        }
        val inserted = runCatching { cr.insert(uri, values) }.getOrNull()
        val id = inserted?.let { runCatching { ContentUris.parseId(it) }.getOrNull() } ?: -1L
        if (id <= 0L) {
            XLog.i("书签导入：无法创建「$rootTitle」文件夹（provider 拒绝或返回空）")
            return null
        }
        return id
    }

    private fun findTopFolder(cr: android.content.ContentResolver, uri: Uri): Long? =
        runCatching {
            cr.query(
                uri, arrayOf("_id"),
                "parent IS NULL AND folder=1 AND deleted=0", null, "_id ASC"
            )?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            }
        }.getOrNull()

    private fun childIds(cr: android.content.ContentResolver, uri: Uri, parentId: Long): List<Long> {
        val ids = ArrayList<Long>()
        runCatching {
            cr.query(
                uri, arrayOf("_id"),
                "parent=? AND deleted=0", arrayOf(parentId.toString()), null
            )?.use { c ->
                while (c.moveToNext()) ids.add(c.getLong(0))
            }
        }
        return ids
    }

    /** 深度优先删除：先删子项再删自己，避免留下孤儿节点。 */
    private fun deleteTree(cr: android.content.ContentResolver, uri: Uri, id: Long) {
        childIds(cr, uri, id).forEach { deleteTree(cr, uri, it) }
        runCatching { cr.delete(uri, "_id=?", arrayOf(id.toString())) }
    }

    private fun insertFolder(
        cr: android.content.ContentResolver,
        uri: Uri,
        title: String,
        parentId: Long,
        position: Long,
    ): Long? {
        val values = ContentValues().apply {
            put("title", title)
            put("folder", 1)
            put("parent", parentId)
            put("position", position)
            put("deleted", 0)
        }
        val inserted = runCatching { cr.insert(uri, values) }.getOrNull() ?: return null
        val id = runCatching { ContentUris.parseId(inserted) }.getOrNull() ?: return null
        return id.takeIf { it > 0L }
    }

    /** 合并模式：父文件夹下已有同名文件夹就复用，没有才新建。 */
    private fun ensureFolder(
        cr: android.content.ContentResolver,
        uri: Uri,
        parentId: Long,
        title: String,
        position: Long,
    ): Long? {
        runCatching {
            cr.query(
                uri, arrayOf("_id"),
                "parent=? AND folder=1 AND title=? AND deleted=0",
                arrayOf(parentId.toString(), title), "_id ASC"
            )?.use { c ->
                if (c.moveToFirst()) return c.getLong(0)
            }
        }
        return insertFolder(cr, uri, title, parentId, position)
    }

    private fun nextPosition(
        cr: android.content.ContentResolver,
        uri: Uri,
        parentId: Long,
    ): Long {
        var max = -1L
        runCatching {
            cr.query(
                uri, arrayOf("position"),
                "parent=? AND deleted=0", arrayOf(parentId.toString()), null
            )?.use { c ->
                while (c.moveToNext()) {
                    if (!c.isNull(0)) max = maxOf(max, c.getLong(0))
                }
            }
        }
        return max + 1
    }

    /** 合并模式：先把来源文件夹下已有的书签 URL 全收进来，用于去重。 */
    private fun collectUrls(
        cr: android.content.ContentResolver,
        uri: Uri,
        parentId: Long,
        out: MutableSet<String>,
    ) {
        runCatching {
            cr.query(
                uri, arrayOf("folder", "url"),
                "parent=? AND deleted=0", arrayOf(parentId.toString()), null
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(0) != 1) {
                        val url = if (c.isNull(1)) null else c.getString(1)
                        if (!url.isNullOrEmpty()) out.add(url)
                    }
                }
            }
        }
        childIds(cr, uri, parentId).forEach { collectUrls(cr, uri, it, out) }
    }

    /** 写入一批节点；[knownUrls] 为 null 表示覆盖（不去重），非 null 表示合并（按 URL 去重）。 */
    private fun writeNodes(
        cr: android.content.ContentResolver,
        uri: Uri,
        parentId: Long,
        nodes: List<BookmarkNode>,
        knownUrls: MutableSet<String>?,
        startPos: Long,
    ): Pair<Int, Long> {
        var count = 0
        var pos = startPos
        for (node in nodes) {
            val url = node.url
            if (url != null) {
                if (knownUrls != null && !knownUrls.add(url)) continue
                insertLeaf(cr, uri, node.title, url, parentId, pos)
                count++
                pos++
            } else {
                val title = node.title.ifBlank { "未命名文件夹" }
                val folderId = if (knownUrls == null) {
                    insertFolder(cr, uri, title, parentId, pos)
                } else {
                    ensureFolder(cr, uri, parentId, title, pos)
                }
                if (folderId != null) {
                    val childStart = if (knownUrls == null) 0L else nextPosition(cr, uri, folderId)
                    val r = writeNodes(cr, uri, folderId, node.children, knownUrls, childStart)
                    count += r.first
                }
                pos++
            }
        }
        return count to pos
    }

    private fun insertLeaf(
        cr: android.content.ContentResolver,
        uri: Uri,
        title: String,
        url: String,
        parentId: Long,
        position: Long,
    ) {
        val values = ContentValues().apply {
            put("title", title.ifBlank { url })
            put("url", url)
            put("folder", 0)
            put("parent", parentId)
            put("position", position)
            put("deleted", 0)
        }
        runCatching { cr.insert(uri, values) }
    }
}
