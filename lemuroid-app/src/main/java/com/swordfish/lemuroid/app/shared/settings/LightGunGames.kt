package com.swordfish.lemuroid.app.shared.settings

import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game

/**
 * Games that are played with a light gun, so their gun port starts on the gun without the player picking it.
 * Only games made for the gun are here; games where the gun is optional keep the pad until the player picks it.
 * Matched on the game's title (from the database, or the file name), ignoring case and punctuation.
 */
object LightGunGames {
    // NES and SNES take the gun on port 2, so a compilation that also holds pad games (Super Mario Bros. +
    // Duck Hunt) is safe: player 1 keeps the pad. These match anywhere in the title.
    private val NES_ZAPPER =
        listOf(
            "duck hunt",
            "hogan s alley",
            "wild gunman",
            "gumshoe",
            "freedom force",
            "mechanized attack",
            "shooting range",
            "laser invasion",
            "barker bill s trick shooting",
            "to the earth",
            "chiller",
            "baby boomer",
        )

    private val SNES_SUPER_SCOPE =
        listOf(
            "super scope 6",
            "battle clash",
            "metal combat",
            "yoshi s safari",
            "x zone",
            "bazooka blitzkrieg",
        )

    // The Master System takes the gun on port 1, where the pad is: "Hang-On & Safari Hunt" must keep the pad
    // for Hang-On. So these only match at the start of the title.
    private val SMS_LIGHT_PHASER =
        listOf(
            "safari hunt",
            "marksman shooting",
            "shooting gallery",
            "gangster town",
            "rambo iii",
            "rescue mission",
            "wanted",
            "missile defense 3 d",
        )

    fun isGunGame(game: Game): Boolean {
        val names = listOfNotNull(game.title, game.fileName.substringBeforeLast('.')).map(::normalize)
        return when (game.systemId) {
            SystemID.NES.dbname -> names.any { name -> NES_ZAPPER.any { name.containsWords(it) } }
            SystemID.SNES.dbname -> names.any { name -> SNES_SUPER_SCOPE.any { name.containsWords(it) } }
            SystemID.SMS.dbname -> names.any { name -> SMS_LIGHT_PHASER.any { name.startsWith("$it ") || name == it } }
            else -> false
        }
    }

    private fun String.containsWords(words: String): Boolean = " $this ".contains(" $words ")

    private fun normalize(text: String): String =
        text.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
}
