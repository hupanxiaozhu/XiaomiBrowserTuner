package com.hupan.hookbrowser.sync

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException

/**
 * 模块进程里的中转站：只暴露两份 JSON 文件，按调用方包名白名单放行。
 *
 * 运行在模块 App 进程（`com.hupan.hookbrowser`），由系统按需拉起。
 * Edge / Chrome 进程里的导出端用 `ContentResolver.openOutputStream` 写入；
 * 小米浏览器进程里的导入端用 `ContentResolver.openInputStream` 读取。
 * 这样不用把用户书签 / 密码放在公共存储里，也不需要额外存储权限。
 *
 * 白名单在 [SyncContract.ALLOWED_CALLERS]：模块自己 + 小米浏览器 + Edge + Chrome。
 * `callingPackage` 为 null 只可能是同进程（模块自己）调用，放行；跨进程调用系统会填上包名。
 */
class SyncProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val name = SyncContract.nameOf(uri) ?: return null
        val ctx = context ?: return null
        val f = SyncContract.fileFor(ctx, name)
        val c = MatrixCursor(arrayOf("_display_name", "_size", "last_modified"))
        val row = arrayOf<Any>(
            name,
            if (f.isFile) f.length() else 0L,
            if (f.isFile) f.lastModified() else 0L,
        )
        c.addRow(row)
        return c
    }

    override fun getType(uri: Uri): String = "application/json"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val name = SyncContract.nameOf(uri) ?: throw FileNotFoundException("未知同步文件")
        val ctx = context ?: throw FileNotFoundException("模块上下文不可用")
        checkCaller()
        val file = SyncContract.fileFor(ctx, name)
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        return ParcelFileDescriptor.open(file, parseMode(mode))
    }

    private fun checkCaller() {
        val pkg = callingPackage ?: return
        if (pkg !in SyncContract.ALLOWED_CALLERS) {
            throw SecurityException("不允许的调用方：$pkg")
        }
    }

    private fun parseMode(mode: String): Int = when (mode) {
        "r" -> ParcelFileDescriptor.MODE_READ_ONLY
        "w", "wt" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        "wa" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_APPEND
        "rw", "rwt" -> ParcelFileDescriptor.MODE_READ_WRITE or
            ParcelFileDescriptor.MODE_CREATE or
            (if (mode == "rwt") ParcelFileDescriptor.MODE_TRUNCATE else 0)
        else -> throw FileNotFoundException("不支持的打开方式：$mode")
    }
}
