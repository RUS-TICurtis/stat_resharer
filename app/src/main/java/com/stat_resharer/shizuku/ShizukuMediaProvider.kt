package com.stat_resharer.shizuku

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.stat_resharer.data.StatusMediaUtils
import java.io.FileNotFoundException

class ShizukuMediaProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val path = uri.getQueryParameter("path")
            ?: throw FileNotFoundException("Missing file path")
        if (!path.startsWith(ALLOWED_PREFIX) || path.contains("..")) {
            throw SecurityException("Path outside allowed Telegram directory")
        }
        return ShizukuBridge.openFileReadOnlySync(path)
            ?: throw FileNotFoundException("Unable to open $path via Shizuku")
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val path = uri.getQueryParameter("path") ?: return null
        val displayName = path.substringAfterLast('/')
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols, 1)
        val row = Array<Any?>(cols.size) { idx ->
            when (cols[idx]) {
                OpenableColumns.DISPLAY_NAME -> displayName
                OpenableColumns.SIZE -> {
                    runCatching {
                        ShizukuBridge.openFileReadOnlySync(path)?.use { it.statSize } ?: 0L
                    }.getOrDefault(0L)
                }
                else -> null
            }
        }
        cursor.addRow(row)
        return cursor
    }

    override fun getType(uri: Uri): String {
        val path = uri.getQueryParameter("path") ?: return "*/*"
        val name = path.substringAfterLast('/')
        return StatusMediaUtils.inferMimeType(name, null)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        private const val ALLOWED_PREFIX = "/storage/emulated/0/Android/data/org.telegram.messenger/"
    }
}
