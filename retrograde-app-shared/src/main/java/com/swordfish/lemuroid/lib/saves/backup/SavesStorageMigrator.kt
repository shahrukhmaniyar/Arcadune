package com.swordfish.lemuroid.lib.saves.backup

import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Moves the saves folder between storage locations without losing data: the content is copied
 * beside the destination first, an existing destination is kept as a timestamped backup, and the
 * source is deleted only after the copy replaced the destination.
 */
object SavesStorageMigrator {
    data class Result(
        val movedFiles: Int,
        val movedBytes: Long,
        val backupDirectory: File?,
    )

    fun move(
        source: File,
        target: File,
        timestamp: String = defaultTimestamp(),
    ): Result {
        if (source.absolutePath == target.absolutePath) return Result(0, 0L, null)
        target.parentFile?.mkdirs()
        val staging = File(target.parentFile, "${target.name}.migrating")
        staging.deleteRecursively()
        if (!staging.mkdirs() && !staging.isDirectory) {
            throw IOException("Cannot create ${staging.absolutePath}")
        }

        var files = 0
        var bytes = 0L
        try {
            if (source.isDirectory) {
                source.walkTopDown().forEach { file ->
                    val destination = File(staging, file.relativeTo(source).path)
                    if (file.isDirectory) {
                        destination.mkdirs()
                    } else {
                        destination.parentFile?.mkdirs()
                        file.copyTo(destination, overwrite = true)
                        if (destination.length() != file.length()) {
                            throw IOException("Copy of ${file.name} was incomplete")
                        }
                        files++
                        bytes += file.length()
                    }
                }
            }

            val backup =
                if (target.isDirectory && target.listFiles()?.isNotEmpty() == true) {
                    var candidate = File(target.parentFile, "${target.name}.old-$timestamp")
                    var index = 1
                    while (candidate.exists()) {
                        candidate = File(target.parentFile, "${candidate.name}-$index")
                        index++
                    }
                    if (!target.renameTo(candidate)) throw IOException("Cannot move the previous saves aside")
                    candidate
                } else {
                    target.deleteRecursively()
                    null
                }

            if (!staging.renameTo(target)) throw IOException("Cannot move saves into place")
            source.deleteRecursively()
            return Result(files, bytes, backup)
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        }
    }

    fun defaultTimestamp(): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
}
