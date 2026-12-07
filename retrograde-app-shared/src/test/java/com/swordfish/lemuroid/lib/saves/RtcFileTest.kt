package com.swordfish.lemuroid.lib.saves

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The clock file sits next to the battery save, named as RetroArch names it. */
class RtcFileTest {
    @Test
    fun theClockFileIsTheSaveWithRtc() {
        val save = File("/saves/Pokemon - Crystal Version (UE) (V1.1) [C][!].srm")
        assertEquals(
            File("/saves/Pokemon - Crystal Version (UE) (V1.1) [C][!].rtc"),
            SavesManager.rtcFileOf(save),
        )
    }

    @Test
    fun aGameWithItsOwnConsoleFolderKeepsItsClockThere() {
        val save = File("/saves/by-console/gbc/Crystal [12].srm")
        assertEquals(File("/saves/by-console/gbc/Crystal [12].rtc"), SavesManager.rtcFileOf(save))
    }
}
