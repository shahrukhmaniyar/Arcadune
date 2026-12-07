package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.view.KeyEvent
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.TurboKeys
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleButtonsTest {
    private val all =
        listOf(
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_MODE,
        ).map { RetroKey(it) } + TurboKeys.RETRO_KEYS

    @Test
    fun theNesListsOnlyItsOwnButtons() {
        val keys = ConsoleButtons.keysFor(SystemID.NES.dbname, all).map { it.first.keyCode }.toSet()
        assertTrue(KeyEvent.KEYCODE_BUTTON_A in keys)
        assertTrue(KeyEvent.KEYCODE_BUTTON_START in keys)
        assertTrue(KeyEvent.KEYCODE_BUTTON_MODE in keys)
        assertFalse(KeyEvent.KEYCODE_BUTTON_L2 in keys)
        assertFalse(TurboKeys.toTurbo(KeyEvent.KEYCODE_BUTTON_L1) in keys)
    }

    @Test
    fun everyConsoleKeepsOptionsAndHasNamedButtons() {
        for (system in GameSystem.all()) {
            val keys = ConsoleButtons.keysFor(system.id.dbname, all)
            assertTrue(system.id.dbname, keys.any { it.first.keyCode == KeyEvent.KEYCODE_BUTTON_MODE })
            assertTrue(system.id.dbname, keys.size >= 2)
            keys.forEach { (key, name) ->
                if (key.keyCode != KeyEvent.KEYCODE_BUTTON_MODE && ConsoleButtons.of(system.id.dbname) != null) {
                    assertTrue("${system.id.dbname} ${key.keyCode}", !name.isNullOrBlank())
                }
            }
        }
    }

    @Test
    fun turboTakesTheConsoleName() {
        val names = ConsoleButtons.of(SystemID.NES.dbname)!!
        val turboA =
            ConsoleButtons.keysFor(SystemID.NES.dbname, all)
                .first { it.first.keyCode == TurboKeys.toTurbo(KeyEvent.KEYCODE_BUTTON_A) }
        assertEquals("${names.getValue(KeyEvent.KEYCODE_BUTTON_A)} Turbo", turboA.second)
    }
}
