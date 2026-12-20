package com.swordfish.lemuroid.app.mobile.feature.settings.saves

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/**
 * Turns a folder picked with Android's folder picker into a real filesystem path.
 * Only the built-in "Files" provider can be mapped to a path; cloud and Downloads
 * providers have none, which is fine because emulator cores need a plain path.
 */
object SavesTreeUriPath {
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    fun toFile(
        context: Context,
        treeUri: Uri,
    ): File? {
        if (treeUri.authority != EXTERNAL_STORAGE_AUTHORITY) return null
        val documentId =
            runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        return fromDocumentId(documentId)
    }

    fun fromDocumentId(documentId: String): File? {
        val separator = documentId.indexOf(':')
        val volume = if (separator >= 0) documentId.substring(0, separator) else documentId
        val relative = if (separator >= 0) documentId.substring(separator + 1) else ""
        val root =
            when (volume.lowercase()) {
                "primary" -> Environment.getExternalStorageDirectory()
                "home" -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                else -> {
                    // A removable SD card is mounted as /storage/<volume id>.
                    if (volume.isEmpty()) return null else File("/storage", volume)
                }
            }
        return File(root, relative)
    }
}
