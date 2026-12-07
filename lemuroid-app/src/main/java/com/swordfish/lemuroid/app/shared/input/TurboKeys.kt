package com.swordfish.lemuroid.app.shared.input

import android.view.KeyEvent

/**
 * Turbo buttons: a gamepad button bound to one of these presses the button it stands for over and over while it is
 * held. They are stored in the bindings like any other RetroPad button, with a code far above every Android key code,
 * so they never clash with a real key.
 */
object TurboKeys {
    private const val OFFSET = 0x10000

    /** Presses per second: the button is held down for half of each press, at least one frame at 60 Hz. */
    const val PRESS_MILLIS = 50L

    private val BASE_KEY_CODES =
        listOf(
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
        )

    val RETRO_KEYS: List<RetroKey> = BASE_KEY_CODES.map { RetroKey(toTurbo(it)) }

    fun isTurbo(keyCode: Int): Boolean = keyCode >= OFFSET

    fun toTurbo(baseKeyCode: Int): Int = OFFSET + baseKeyCode

    fun baseOf(turboKeyCode: Int): Int = turboKeyCode - OFFSET
}
