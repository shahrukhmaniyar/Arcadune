package com.swordfish.lemuroid.app.shared.game.viewmodel

import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.libretrodroid.GLRetroView

/**
 * Arcadune's own "Smooth sound", for cores that play their system's raw sound without the console's own filtering.
 *
 * - armGBA plays the GBA's stepped sound and has no filter of its own: always smoothed with a gentle low-pass (the
 *   same strength as mGBA's filter, which mGBA applies itself).
 * - Game Boy and Game Boy Color on Gambatte: the console's output capacitor, which Gambatte leaves out. Without it
 *   every new note makes the sound jump in level, a thump on each beat heard on headphones as crackle and off-beats.
 *   Tuned to match Pizza Boy's sound. On by default, with a "Smooth sound" switch in the game settings.
 */
object AudioSmoothing {
    private val SWITCHABLE_SYSTEMS = setOf("gb", "gbc")

    const val DEFAULT_ON = true

    fun hasSwitch(systemId: String): Boolean = systemId in SWITCHABLE_SYSTEMS

    fun preferenceKey(systemId: String): String = "smooth_sound_$systemId"

    fun filterFor(
        systemId: String,
        coreID: CoreID,
        switchOn: Boolean,
    ): Int =
        when {
            coreID == CoreID.ARMGBA -> GLRetroView.AUDIO_FILTER_SMOOTH
            !switchOn || coreID != CoreID.GAMBATTE -> GLRetroView.AUDIO_FILTER_OFF
            systemId == "gbc" -> GLRetroView.AUDIO_FILTER_GAME_BOY_COLOR
            systemId == "gb" -> GLRetroView.AUDIO_FILTER_GAME_BOY
            else -> GLRetroView.AUDIO_FILTER_OFF
        }
}
