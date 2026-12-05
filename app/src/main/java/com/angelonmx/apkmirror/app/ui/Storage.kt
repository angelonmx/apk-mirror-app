package com.angelonmx.apkmirror.app.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.angelonmx.apkmirror.app.Misc
import java.io.File

/** Saves a finished download into the folder the user picked with Android's folder picker (if any). */
object Storage {
    fun treeUri(c: Context): Uri? = Misc.downloadTree(c)?.let { Uri.parse(it) }

    private fun parentDoc(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    /** Display name of the chosen folder, or null when none is chosen or it is no longer reachable. */
    fun folderName(c: Context): String? {
        val tree = treeUri(c) ?: return null
        return runCatching {
            c.contentResolver.query(parentDoc(tree), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }

    /** Copies [f] into the chosen folder. Returns the folder name, or null when no folder is chosen or the copy failed. */
    fun export(c: Context, f: File): String? {
        val tree = treeUri(c) ?: return null
        return runCatching {
            val mime = if (f.name.endsWith(".apk", true)) "application/vnd.android.package-archive" else "application/octet-stream"
            val doc = DocumentsContract.createDocument(c.contentResolver, parentDoc(tree), mime, f.name) ?: return null
            c.contentResolver.openOutputStream(doc)?.use { out -> f.inputStream().use { it.copyTo(out) } } ?: return null
            folderName(c) ?: "?"
        }.getOrNull()
    }
}
