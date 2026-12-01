package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.lib.storage.local.RomFolders
import org.junit.Assert.assertEquals
import org.junit.Test

class RomFoldersTest {
    @Test
    fun foldersSurviveTheRoundTripInOrder() {
        val folders = listOf("content://a/tree/primary%3AGames", "content://a/tree/1234-5678%3ARoms")
        assertEquals(folders, RomFolders.decode(RomFolders.encode(folders)))
    }

    @Test
    fun emptyAndBlankEntriesAndRepeatsAreDropped() {
        assertEquals(emptyList<String>(), RomFolders.decode(null))
        assertEquals(emptyList<String>(), RomFolders.decode(""))
        assertEquals(listOf("x", "y"), RomFolders.decode("x\n\n  \ny\nx"))
    }
}
