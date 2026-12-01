package com.swordfish.lemuroid.lib.storage.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CacheCleanerTest {
    private fun entry(
        game: String,
        sizeMb: Long,
        lastUse: Long,
        name: String = "$game.bin",
    ) = CacheCleaner.CacheEntry(File("/cache/$game/$name"), sizeMb * MB, lastUse, "/cache/$game")

    @Test
    fun nothingIsDeletedWhileUnderTheLimit() {
        val entries = listOf(entry("a", 300, 1), entry("b", 300, 2))
        assertTrue(CacheCleaner.selectFilesToDelete(entries, 1000 * MB).isEmpty())
    }

    @Test
    fun theOldestGamesGoFirstUntilItFits() {
        val entries = listOf(entry("old", 400, 1), entry("mid", 400, 2), entry("new", 400, 3))
        val deleted = CacheCleaner.selectFilesToDelete(entries, 900 * MB)
        assertEquals(listOf("old"), deleted.map { it.group.substringAfterLast('/') })
    }

    @Test
    fun theGamePlayedLastIsKeptEvenWhenItAloneIsOverTheLimit() {
        val dreamcast = listOf(entry("dc", 1200, 5, "t1.bin"), entry("dc", 100, 5, "t2.bin"))
        val entries = dreamcast + entry("nes", 1, 4)
        val deleted = CacheCleaner.selectFilesToDelete(entries, 1000 * MB)
        assertEquals(listOf("nes"), deleted.map { it.group.substringAfterLast('/') })
        assertTrue(deleted.none { it.group.endsWith("/dc") })
    }

    @Test
    fun aLoneBigGameIsNotDeletedAndNothingFailsWhenThereIsNothingElse() {
        assertTrue(CacheCleaner.selectFilesToDelete(listOf(entry("dc", 1200, 5)), 1000 * MB).isEmpty())
    }

    private companion object {
        const val MB = 1024L * 1024L
    }
}
