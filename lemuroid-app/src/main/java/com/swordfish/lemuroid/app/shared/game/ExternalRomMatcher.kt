package com.swordfish.lemuroid.app.shared.game

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Finds the library game for a ROM file another app (a frontend such as Daijisho, ES-DE or ZNeko)
 * asked Arcadune to open. The game is then started from the library's own copy of the file, so its
 * saves, states, settings and achievements are the same as when it is started from Arcadune.
 */
object ExternalRomMatcher {
    suspend fun findGame(
        context: Context,
        database: RetrogradeDatabase,
        uri: Uri,
    ): Game? =
        withContext(Dispatchers.IO) {
            val dao = database.gameDao()
            dao.selectByFileUri(uri.toString())?.let { return@withContext it }

            val fileName = fileNameOf(context, uri) ?: return@withContext null
            val candidates = dao.selectByFileName(fileName)
            pickBest(candidates, uri.toString())
        }

    /** With the same file name in several places, prefer the game whose path ends like the given one. */
    fun pickBest(
        candidates: List<Game>,
        requested: String,
    ): Game? {
        if (candidates.size <= 1) return candidates.firstOrNull()
        val wanted = pathParts(requested)
        return candidates.maxByOrNull { game ->
            val parts = pathParts(game.fileUri)
            var same = 0
            while (same < wanted.size && same < parts.size &&
                wanted[wanted.size - 1 - same].equals(parts[parts.size - 1 - same], ignoreCase = true)
            ) {
                same++
            }
            same
        }
    }

    /** Folder and file names of a path or URI, decoded, so "%2F" and ":" separators count too. */
    fun pathParts(uri: String): List<String> =
        Uri.decode(uri)
            .split('/', ':', '\\')
            .filter { it.isNotBlank() }

    private fun fileNameOf(
        context: Context,
        uri: Uri,
    ): String? {
        val fromProvider =
            runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.onFailure { Timber.w(it, "Could not read the name of $uri") }
                .getOrNull()

        return fromProvider?.takeIf { it.isNotBlank() }
            ?: pathParts(uri.toString()).lastOrNull()
    }
}
