package com.swordfish.lemuroid.lib.saves.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SavesStorageMigratorTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun File.write(
        relative: String,
        content: String,
    ): File {
        val file = File(this, relative)
        file.parentFile.mkdirs()
        file.writeBytes(content.toByteArray())
        return file
    }

    @Test
    fun `moves every file and removes the source`() {
        val source = temp.newFolder("source")
        val target = temp.newFolder("target")
        source.write("Wario Land 4.srm", "save data")
        source.write("PSP/SAVEDATA/ULUS/SAVE.BIN", "psp")

        val result = SavesStorageMigrator.move(source, target, timestamp = "test")

        assertEquals(2, result.movedFiles)
        assertEquals("save data", File(target, "Wario Land 4.srm").readText())
        assertEquals("psp", File(target, "PSP/SAVEDATA/ULUS/SAVE.BIN").readText())
        assertFalse(source.exists())
        assertEquals(null, result.backupDirectory)
    }

    @Test
    fun `keeps a previous destination as a timestamped backup instead of merging`() {
        val source = temp.newFolder("source")
        val target = temp.newFolder("target")
        source.write("new.srm", "new")
        target.write("stale.srm", "stale")

        val result = SavesStorageMigrator.move(source, target, timestamp = "20261220-120000")

        assertEquals(1, result.movedFiles)
        assertEquals("new", File(target, "new.srm").readText())
        assertFalse(File(target, "stale.srm").exists())
        val backup = result.backupDirectory
        assertNotNull(backup)
        assertEquals("stale", File(backup, "stale.srm").readText())
    }

    @Test
    fun `does not touch the backup name when it already exists`() {
        val source = temp.newFolder("source")
        val target = temp.newFolder("target")
        target.write("old.srm", "old")
        temp.newFolder("target.old-test")
        source.write("a.srm", "a")

        val result = SavesStorageMigrator.move(source, target, timestamp = "test")

        assertEquals("target.old-test-1", result.backupDirectory?.name)
        assertEquals("old", File(result.backupDirectory, "old.srm").readText())
    }

    @Test
    fun `same path is a no-op`() {
        val folder = temp.newFolder("saves")
        folder.write("a.srm", "a")

        val result = SavesStorageMigrator.move(folder, folder)

        assertEquals(0, result.movedFiles)
        assertTrue(File(folder, "a.srm").exists())
    }

    @Test
    fun `empty source still prepares the destination`() {
        val source = temp.newFolder("source")
        val target = File(temp.root, "target/saves")

        val result = SavesStorageMigrator.move(source, target)

        assertEquals(0, result.movedFiles)
        assertTrue(target.isDirectory)
        assertFalse(source.exists())
    }
}
