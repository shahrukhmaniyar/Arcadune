package com.swordfish.touchinput.skin

import androidx.compose.ui.graphics.luminance
import com.swordfish.touchinput.radial.settings.TouchControllerID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Console, Minimal and Dark: every console with colours has all three, dark ones get a light Console look. */
class SkinLooksTest {
    private fun body(
        id: TouchControllerID,
        variant: SkinVariant,
    ) = ArcaduneSkins.forController(id, variant)!!.basePalette()!!.body.luminance()

    @Test
    fun everyConsoleWithColoursOffersDark() {
        for (id in TouchControllerID.entries) {
            val skin = ArcaduneSkins.forController(id, SkinVariant.CONSOLE) ?: continue
            assertEquals(id.name, skin.basePalette() != null, ArcaduneSkins.offersDark(id))
        }
    }

    @Test
    fun darkIsDarkAndConsoleIsLightForEveryConsole() {
        for (id in TouchControllerID.entries) {
            if (!ArcaduneSkins.offersDark(id)) continue
            assertTrue(id.name, body(id, SkinVariant.DARK) < 0.2f)
            assertTrue(id.name, body(id, SkinVariant.CONSOLE) > body(id, SkinVariant.DARK))
        }
    }

    @Test
    fun aDarkConsoleKeepsItsOwnLookAsDark() {
        for (id in listOf(TouchControllerID.NINTENDO_3DS, TouchControllerID.PSP, TouchControllerID.GENESIS_3)) {
            assertTrue(id.name, ArcaduneSkins.isDarkNative(id))
            val own = ArcaduneSkins.forController(id, SkinVariant.DARK)!!.basePalette()
            val light = ArcaduneSkins.forController(id, SkinVariant.CONSOLE)!!.basePalette()
            assertNotNull(own)
            assertTrue(id.name, light!!.body.luminance() > 0.5f)
        }
        assertFalse(ArcaduneSkins.isDarkNative(TouchControllerID.NES))
        assertFalse(ArcaduneSkins.isDarkNative(TouchControllerID.SNES))
    }

    @Test
    fun theNesDeckUprightTurnsDark() {
        val nes = ArcaduneSkins.forController(TouchControllerID.NES, SkinVariant.DARK)!!
        assertTrue(nes.portrait.isDarkNes())
        val console = ArcaduneSkins.forController(TouchControllerID.NES, SkinVariant.CONSOLE)!!
        assertFalse(console.portrait.isDarkNes())
    }

    @Test
    fun allLooksShareOneLayout() {
        for (id in TouchControllerID.entries) {
            val console = ArcaduneSkins.forController(id, SkinVariant.CONSOLE) ?: continue
            val dark = ArcaduneSkins.forController(id, SkinVariant.DARK)!!
            assertEquals(id.name, console.portrait.signature(), dark.portrait.signature())
            assertEquals(id.name, console.landscape.signature(), dark.landscape.signature())
        }
    }
}
