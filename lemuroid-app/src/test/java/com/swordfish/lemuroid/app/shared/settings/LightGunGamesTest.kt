package com.swordfish.lemuroid.app.shared.settings

import com.swordfish.lemuroid.lib.library.db.entity.Game
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightGunGamesTest {
    private fun game(
        title: String,
        system: String,
        file: String = "$title.rom",
    ) = Game(
        fileName = file,
        fileUri = "",
        title = title,
        systemId = system,
        developer = null,
        coverFrontUrl = null,
        lastIndexedAt = 0,
    )

    @Test
    fun gunGamesAreFound() {
        assertTrue(LightGunGames.isGunGame(game("Duck Hunt (World)", "nes")))
        assertTrue(LightGunGames.isGunGame(game("Hogan's Alley (World)", "nes")))
        assertTrue(LightGunGames.isGunGame(game("Super Mario Bros. + Duck Hunt (USA)", "nes")))
        assertTrue(LightGunGames.isGunGame(game("Super Scope 6 (USA)", "snes")))
        assertTrue(LightGunGames.isGunGame(game("Yoshi's Safari (USA)", "snes")))
        assertTrue(LightGunGames.isGunGame(game("Gangster Town (USA, Europe, Brazil) (En)", "sms")))
        assertTrue(LightGunGames.isGunGame(game("Marksman Shooting & Trap Shooting (USA)", "sms")))
    }

    @Test
    fun padGamesAreNot() {
        assertFalse(LightGunGames.isGunGame(game("Contra (USA)", "nes")))
        assertFalse(LightGunGames.isGunGame(game("Super Mario Bros. (World)", "nes")))
        assertFalse(LightGunGames.isGunGame(game("Aladdin (USA)", "snes")))
        // The gun goes on port 1 on the Master System, where Hang-On needs the pad.
        assertFalse(LightGunGames.isGunGame(game("Hang-On & Safari Hunt (USA)", "sms")))
        // Same name on another console.
        assertFalse(LightGunGames.isGunGame(game("Duck Hunt (World)", "snes")))
    }

    @Test
    fun theFileNameCountsWhenTheTitleIsUnknown() {
        assertTrue(LightGunGames.isGunGame(game("Unknown", "nes", file = "duck_hunt.nes")))
    }
}
