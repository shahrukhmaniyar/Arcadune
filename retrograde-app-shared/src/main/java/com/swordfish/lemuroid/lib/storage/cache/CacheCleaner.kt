package com.swordfish.lemuroid.lib.storage.cache

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.system.Os
import android.text.format.Formatter
import com.swordfish.lemuroid.common.kotlin.gigaBytes
import com.swordfish.lemuroid.common.kotlin.megaBytes
import com.swordfish.lemuroid.lib.storage.local.LocalStorageProvider
import com.swordfish.lemuroid.lib.storage.local.StorageAccessFrameworkProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToLong

object CacheCleaner {
    private val MIN_CACHE_LIMIT = 64L.megaBytes()
    private val MAX_CACHE_LIMIT = 10L.gigaBytes()

    fun getSupportedCacheLimits(): List<Long> {
        return generateSequence(MIN_CACHE_LIMIT) { it * 2L }
            .takeWhile { it <= MAX_CACHE_LIMIT }
            .toList()
    }

    /**
     * 3% of the phone's storage, rounded to a supported size. A Dreamcast game is a copy of over 1 GB: with a
     * smaller limit the copy was thrown away after every game and made again, about 13 seconds each time.
     */
    fun getDefaultCacheLimit(): Long {
        val defaultCacheSize = (getInternalMemorySize() * 0.03f).roundToLong()
        return getClosestCacheLimit(defaultCacheSize)
    }

    private fun getClosestCacheLimit(size: Long): Long {
        return getSupportedCacheLimits()
            .minByOrNull { abs(it - size) } ?: 0
    }

    private fun getInternalMemorySize(): Long {
        val path: File = Environment.getDataDirectory()
        val stat = StatFs(path.absolutePath)
        return stat.blockSizeLong * stat.blockCountLong
    }

    suspend fun cleanAll(appContext: Context): Unit =
        withContext(Dispatchers.IO) {
            Timber.i("Running cache cleanup everything task")
            appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }

    suspend fun clean(
        appContext: Context,
        requestedLimit: Long,
    ): Unit =
        withContext(Dispatchers.IO) {
            Timber.i("Running cache cleanup lru task")
            val cacheLimit = getClosestCacheLimit(requestedLimit)

            val cacheFoldersSequence =
                sequenceOf(
                    File(appContext.cacheDir, StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER).walkBottomUp(),
                    File(appContext.cacheDir, LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER).walkBottomUp(),
                )

            val cacheFiles =
                cacheFoldersSequence.flatten()
                    .filter { it.isFile }
                    .map { CacheEntry(it, it.length(), retrieveLastUse(it), it.parentFile?.absolutePath.orEmpty()) }
                    .toList()

            val cacheSize = cacheFiles.sumOf { it.size }
            Timber.i("Space used by cache: ${printSize(appContext, cacheSize)} / ${printSize(appContext, cacheLimit)}")

            selectFilesToDelete(cacheFiles, cacheLimit).forEach { entry ->
                if (entry.file.delete()) {
                    Timber.i("Cache file deleted ${entry.file.name}, size: ${printSize(appContext, entry.size)}")
                }
            }
        }

    /** One file of the cache: [group] is the game it belongs to (its folder), [lastUse] when it was last played. */
    data class CacheEntry(
        val file: File,
        val size: Long,
        val lastUse: Long,
        val group: String,
    )

    /**
     * The files to delete to get under [limit], oldest first. The game played last is never touched, even when it
     * alone is over the limit: its copy is what the next launch of it uses, and making it again takes seconds.
     */
    fun selectFilesToDelete(
        entries: List<CacheEntry>,
        limit: Long,
    ): List<CacheEntry> {
        var toFree = entries.sumOf { it.size } - limit
        if (toFree <= 0) return emptyList()
        val lastPlayed = entries.maxByOrNull { it.lastUse }?.group
        val deleted = mutableListOf<CacheEntry>()
        for (entry in entries.filter { it.group != lastPlayed }.sortedBy { it.lastUse }) {
            if (toFree <= 0) break
            deleted += entry
            toFree -= entry.size
        }
        return deleted
    }

    private fun printSize(
        appContext: Context,
        size: Long,
    ): String {
        return Formatter.formatFileSize(appContext, size)
    }

    /** The later of when the file was last read and when it was made or marked as used (see [markUsed]). */
    private fun retrieveLastUse(file: File): Long {
        val read = runCatching { Os.lstat(file.absolutePath).st_atime * 1000L }.getOrDefault(0L)
        return maxOf(read, file.lastModified())
    }

    /** Marks a cached game file as used now, so the cleaner keeps it longest. */
    fun markUsed(file: File) {
        runCatching { file.setLastModified(System.currentTimeMillis()) }
    }
}
