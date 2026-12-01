/*
 * GameLibrary.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.common.coroutines.batchWithSizeAndTime
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.metadata.GameMetadata
import com.swordfish.lemuroid.lib.library.metadata.GameMetadataProvider
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.GroupedStorageFiles
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.StorageProvider
import com.swordfish.lemuroid.lib.storage.StorageProviderRegistry
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import timber.log.Timber

class LemuroidLibrary(
    private val retrogradedb: RetrogradeDatabase,
    private val storageProviderRegistry: Lazy<StorageProviderRegistry>,
    private val gameMetadataProvider: Lazy<GameMetadataProvider>,
    private val biosManager: BiosManager,
    private val customCoverManager: CustomCoverManager,
) {
    suspend fun indexLibrary() {
        val startedAtMs = System.currentTimeMillis()
        var completedCleanly = false
        scannedFiles.set(0)

        try {
            indexProviders(startedAtMs)
            completedCleanly = true
        } catch (e: CancellationException) {
            Timber.i("Library indexing cancelled; skipping destructive cleanup")
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Library indexing stopped due to exception; skipping destructive cleanup")
        }

        if (completedCleanly && shouldRunCleanUp(scannedFiles.get(), retrogradedb.gameDao().countGamesNow())) {
            cleanUp(startedAtMs)
        }

        val executionTime = System.currentTimeMillis() - startedAtMs
        Timber.i("Library indexing completed in: $executionTime ms")
    }

    @OptIn(FlowPreview::class)
    private suspend fun indexProviders(startedAtMs: Long) {
        val gameMetadata = gameMetadataProvider.get()
        val enabledProviders = storageProviderRegistry.get().enabledProviders
        enabledProviders.asFlow()
            .flatMapConcat { indexSingleProvider(it, startedAtMs, gameMetadata) }
            .collect()
    }

    @OptIn(FlowPreview::class)
    private fun indexSingleProvider(
        provider: StorageProvider,
        startedAtMs: Long,
        gameMetadata: GameMetadataProvider,
    ): Flow<Unit> {
        return provider.listBaseStorageFiles()
            .flatMapConcat { StorageFilesMerger.mergeDataFiles(provider, it).asFlow() }
            .batchWithSizeAndTime(MAX_BUFFER_SIZE, MAX_TIME)
            .flatMapMerge { processBatch(it, provider, startedAtMs, gameMetadata) }
    }

    private suspend fun processBatch(
        batch: List<GroupedStorageFiles>,
        provider: StorageProvider,
        startedAtMs: Long,
        gameMetadata: GameMetadataProvider,
    ) = flow<Unit> {
        scannedFiles.addAndGet(batch.size)
        val entries = fetchEntriesFromDatabase(batch)

        val existingEntries = entries.filterIsInstance<ScanEntry.GameFile>()
        if (existingEntries.isNotEmpty()) {
            handleExistingEntries(existingEntries, startedAtMs)
        }

        val newEntries =
            entries.filterIsInstance<ScanEntry.File>()
                .map { buildEntryFromMetadata(it.file, provider, gameMetadata, startedAtMs) }

        handleNewEntries(newEntries, startedAtMs, provider)
    }

    private fun fetchEntriesFromDatabase(batch: List<GroupedStorageFiles>): List<ScanEntry> {
        if (batch.isEmpty()) return emptyList()
        val uris = batch.map { it.primaryFile.uri.toString() }
        val gamesByUri =
            uris.chunked(SQLITE_BIND_CHUNK_SIZE)
                .flatMap { chunk -> retrogradedb.gameDao().selectByFileUris(chunk) }
                .associateBy { it.fileUri }
        return batch.map { storageFile ->
            Timber.d("Retrieving scan entry for uri: ${storageFile.primaryFile}")
            // A BIOS that an earlier scan took for a game (a .bin in a console's folder) is a BIOS again: it
            // is imported below and its stray game entry goes away at the end of the scan.
            val isBios = storageFile.dataFiles.isEmpty() && biosManager.isKnownBiosName(storageFile.primaryFile.name)
            val knownGame = gamesByUri[storageFile.primaryFile.uri.toString()]?.takeUnless { isBios }
            buildScanEntry(storageFile, knownGame)
        }
    }

    private fun buildScanEntry(
        storageFile: GroupedStorageFiles,
        game: Game?,
    ): ScanEntry {
        return if (game != null) {
            ScanEntry.GameFile(storageFile, game)
        } else {
            ScanEntry.File(storageFile)
        }
    }

    private fun handleExistingEntries(
        entries: List<ScanEntry.GameFile>,
        startedAtMs: Long,
    ) {
        retrogradedb.runInTransaction {
            updateGames(entries, startedAtMs)
            updateDataFiles(entries, startedAtMs)
        }
    }

    private fun updateGames(
        entries: List<ScanEntry.GameFile>,
        startedAtMs: Long,
    ) {
        entries.forEach { Timber.d("Updating game indexed timestamp: ${it.game.id}") }
        entries.map { it.game.id }
            .chunked(SQLITE_BIND_CHUNK_SIZE)
            .forEach { ids ->
                retrogradedb.gameDao().updateLastIndexedAt(ids, startedAtMs)
            }
    }

    private fun updateDataFiles(
        entries: List<ScanEntry.GameFile>,
        startedAtMs: Long,
    ) {
        val dataFiles =
            entries.flatMap { (storageFile, game) ->
                storageFile.dataFiles.map { convertIntoDataFile(game.id, it, startedAtMs) }
            }

        dataFiles
            .forEach { Timber.d("Updating data file: $it") }

        retrogradedb.dataFileDao().insert(dataFiles)
    }

    private fun convertIntoDataFile(
        gameId: Int,
        baseStorageFile: BaseStorageFile,
        startedAtMs: Long,
    ): DataFile {
        return DataFile(
            gameId = gameId,
            fileUri = baseStorageFile.uri.toString(),
            fileName = baseStorageFile.name,
            lastIndexedAt = startedAtMs,
            path = baseStorageFile.path,
        )
    }

    private fun handleNewEntries(
        entries: List<ScanEntry>,
        startedAtMs: Long,
        provider: StorageProvider,
    ) {
        val gameFiles =
            entries
                .filterIsInstance<ScanEntry.GameFile>()

        val unknownFiles =
            entries
                .filterIsInstance<ScanEntry.File>()
                .flatMap { it.file.allFiles() }

        handleNewGames(gameFiles, startedAtMs)
        handleUnknownFiles(provider, unknownFiles, startedAtMs)
    }

    private fun handleNewGames(
        pairs: List<ScanEntry.GameFile>,
        startedAtMs: Long,
    ) {
        if (pairs.isEmpty()) return
        val games =
            pairs
                .map { it.game }

        games.forEach { Timber.d("Insert: $it") }

        retrogradedb.runInTransaction {
            val gameIds = retrogradedb.gameDao().insert(games)
            val dataFiles =
                pairs
                    .map { it.file.dataFiles }
                    .zip(gameIds)
                    .flatMap { (files, gameId) ->
                        files.map {
                            convertIntoDataFile(gameId.toInt(), it, startedAtMs)
                        }
                    }

            if (dataFiles.isNotEmpty()) {
                retrogradedb.dataFileDao().insert(dataFiles)
            }
        }
    }

    private fun handleUnknownFiles(
        provider: StorageProvider,
        files: List<BaseStorageFile>,
        startedAtMs: Long,
    ) {
        files.forEach { baseStorageFile ->
            val storageFile = safeStorageFile(provider, baseStorageFile)
            val inputStream = storageFile?.uri?.let { provider.getInputStream(it) }

            if (storageFile != null && inputStream != null) {
                inputStream.use { stream ->
                    biosManager.tryAddBiosAfter(storageFile, stream, startedAtMs)
                }
            } else {
                inputStream?.close()
            }
        }
    }

    private suspend fun buildEntryFromMetadata(
        groupedStorageFile: GroupedStorageFiles,
        provider: StorageProvider,
        metadataProvider: GameMetadataProvider,
        startedAtMs: Long,
    ): ScanEntry {
        // BIOS files come first: a known BIOS is never a game, even inside a console's folder. The file read
        // for this check (with its CRC) is the same one the game lookup below uses, so it is read only once.
        val singleFile =
            if (groupedStorageFile.dataFiles.isEmpty()) {
                safeStorageFile(
                    provider,
                    groupedStorageFile.primaryFile,
                )
            } else {
                null
            }
        if (singleFile != null && biosManager.isKnownBios(singleFile)) {
            Timber.i("Found BIOS file in the games folder: ${singleFile.name}")
            return ScanEntry.File(groupedStorageFile)
        }

        val game =
            sortedFilesForScanning(groupedStorageFile).asFlow()
                .mapNotNull {
                    if (singleFile != null && it == groupedStorageFile.primaryFile) {
                        singleFile
                    } else {
                        safeStorageFile(
                            provider,
                            it,
                        )
                    }
                }
                .mapNotNull { storageFile ->
                    val metadata = metadataProvider.retrieveMetadata(storageFile)
                    convertGameMetadataToGame(groupedStorageFile, storageFile, metadata, startedAtMs)
                }
                .firstOrNull()

        return buildScanEntry(groupedStorageFile, game)
    }

    private fun safeStorageFile(
        provider: StorageProvider,
        baseStorageFile: BaseStorageFile,
    ): StorageFile? {
        return runCatching { provider.getStorageFile(baseStorageFile) }
            .getOrNull()
    }

    private fun cleanUp(startedAtMs: Long) {
        kotlin.runCatching {
            removeDeletedBios(startedAtMs)
        }
        kotlin.runCatching {
            removeDeletedGames(startedAtMs)
        }
        kotlin.runCatching {
            removeDeletedDataFiles(startedAtMs)
        }
    }

    private fun removeDeletedBios(startedAtMs: Long) {
        biosManager.deleteBiosBefore(startedAtMs)
    }

    private fun sortedFilesForScanning(groupedStorageFile: GroupedStorageFiles): List<BaseStorageFile> {
        return groupedStorageFile.dataFiles.sortedBy { it.name } + listOf(groupedStorageFile.primaryFile)
    }

    private fun convertGameMetadataToGame(
        groupedStorageFile: GroupedStorageFiles,
        storageFile: StorageFile,
        gameMetadata: GameMetadata?,
        lastIndexedAt: Long,
    ): Game? {
        if (gameMetadata == null) {
            return null
        }

        val systemId = gameMetadata.system ?: return null
        val gameSystem = runCatching { GameSystem.findById(systemId) }.getOrNull() ?: return null

        // If the databased matched a data file (as with bin/cue) we force link the primary filename
        val fileName =
            if (groupedStorageFile.dataFiles.isNotEmpty()) {
                groupedStorageFile.primaryFile.name
            } else {
                storageFile.name
            }

        return Game(
            fileName = fileName,
            fileUri = groupedStorageFile.primaryFile.uri.toString(),
            title = gameMetadata.name ?: groupedStorageFile.primaryFile.name,
            systemId = gameSystem.id.dbname,
            developer = gameMetadata.developer,
            coverFrontUrl = gameMetadata.thumbnail,
            lastIndexedAt = lastIndexedAt,
        )
    }

    private fun removeDeletedDataFiles(startedAtMs: Long) {
        Timber.d("Deleting data files from db before: $startedAtMs")
        val dataFiles = retrogradedb.dataFileDao().selectByLastIndexedAtLessThan(startedAtMs)
        retrogradedb.dataFileDao().delete(dataFiles)
    }

    private fun removeDeletedGames(startedAtMs: Long) {
        Timber.d("Deleting games from db before: $startedAtMs")
        val games = retrogradedb.gameDao().selectByLastIndexedAtLessThan(startedAtMs)

        // Clean up custom cover files before removing the database rows
        customCoverManager.deleteCoversForGames(games)

        retrogradedb.gameDao().delete(games)
    }

    fun getGameFiles(
        game: Game,
        dataFiles: List<DataFile>,
        allowVirtualFiles: Boolean,
    ): RomFiles {
        val provider = storageProviderRegistry.get()
        return provider.getProvider(game).getGameRomFiles(game, dataFiles, allowVirtualFiles)
    }

    private sealed class ScanEntry {
        data class GameFile(val file: GroupedStorageFiles, val game: Game) : ScanEntry()

        data class File(val file: GroupedStorageFiles) : ScanEntry()
    }

    private val scannedFiles = java.util.concurrent.atomic.AtomicInteger(0)

    companion object {
        // We batch database updates to avoid unnecessary UI updates.
        const val MAX_BUFFER_SIZE = 200
        const val MAX_TIME = 5000
        private const val SQLITE_BIND_CHUNK_SIZE = 500

        /**
         * A scan that found no file at all while the library still has games almost always means the
         * folder could not be read (lost permission, SD card not mounted), not that every ROM was
         * deleted. Removing the games then would wipe favourites, play time and custom covers.
         */
        fun shouldRunCleanUp(
            filesSeen: Int,
            gamesInLibrary: Int,
        ): Boolean = filesSeen > 0 || gamesInLibrary == 0
    }
}
