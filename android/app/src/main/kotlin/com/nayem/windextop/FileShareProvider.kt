package com.nayem.windextop

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

/**
 * Minimal FileProvider replacement (no AndroidX dependency) so File Explorer
 * can open/share real files with other apps via content:// URIs.
 */
class FileShareProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val path = uri.getQueryParameter("path")
            ?: throw FileNotFoundException("Missing path")
        val file = File(path)
        if (!file.exists()) throw FileNotFoundException(path)
        val m = when {
            mode.contains("w") && mode.contains("+") -> ParcelFileDescriptor.MODE_READ_WRITE
            mode.contains("w") -> ParcelFileDescriptor.MODE_WRITE_ONLY or
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
            else -> ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, m)
    }

    override fun getType(uri: Uri): String {
        val path = uri.getQueryParameter("path") ?: return "*/*"
        return mimeOf(File(path))
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?,
                        selectionArgs: Array<out String>?): Int = 0

    companion object {
        fun uriFor(file: File): Uri =
            Uri.Builder()
                .scheme("content")
                .authority("com.nayem.windextop.files")
                .appendPath("file")
                .appendQueryParameter("path", file.absolutePath)
                .build()

        fun mimeOf(file: File): String {
            val ext = file.extension.lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        }

        /** Open a file in its default app. Returns error text or null. */
        fun open(ctx: Context, file: File): String? {
            return try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uriFor(file), mimeOf(file))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
                null
            } catch (e: Exception) {
                "No app can open ${file.name} (${mimeOf(file)})"
            }
        }

        fun share(ctx: Context, file: File): String? {
            return try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeOf(file)
                    putExtra(Intent.EXTRA_STREAM, uriFor(file))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(intent, "Share ${file.name}")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                null
            } catch (e: Exception) {
                "Share failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }
}
