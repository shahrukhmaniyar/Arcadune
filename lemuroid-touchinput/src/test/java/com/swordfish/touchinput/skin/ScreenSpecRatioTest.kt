package com.swordfish.touchinput.skin

import androidx.compose.ui.geometry.Rect
import com.swordfish.touchinput.radial.settings.TouchControllerID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ScreenSpecRatioTest {
    private val area = Rect(10f, 20f, 1010f, 520f)

    private fun ds(landscape: Boolean) = ScreenSpecs.forController(TouchControllerID.MELONDS, emptyMap(), landscape)!!

    @Test
    fun originalLeavesTheDsAlone() {
        val spec = ds(landscape = false)
        assertSame(spec, spec.withPictureRatio(-1f))
    }

    @Test
    fun stretchFillsTheAreaWithBothDsScreens() {
        for (landscape in listOf(false, true)) {
            val windows = ds(landscape).withPictureRatio(0f).fitIn(area)
            assertEquals(2, windows.size)
            assertEquals(area.left, windows.minOf { it.left }, 0.01f)
            assertEquals(area.top, windows.minOf { it.top }, 0.01f)
            assertEquals(area.right, windows.maxOf { it.right }, 0.01f)
            assertEquals(area.bottom, windows.maxOf { it.bottom }, 0.01f)
        }
    }

    @Test
    fun aFixedShapeGivesEachDsScreenThatShape() {
        for (landscape in listOf(false, true)) {
            for (ratio in listOf(16f / 9f, 4f / 3f, 3f / 2f, 1f)) {
                val windows = ds(landscape).withPictureRatio(ratio).fitIn(area)
                assertEquals(2, windows.size)
                windows.forEach { assertEquals(ratio, it.width / it.height, 0.001f) }
            }
        }
    }

    @Test
    fun fourByThreeLooksLikeOriginalOnTheDs() {
        for (landscape in listOf(false, true)) {
            val original = ds(landscape).fitIn(area)
            val fourByThree = ds(landscape).withPictureRatio(4f / 3f).fitIn(area)
            original.zip(fourByThree).forEach { (a, b) ->
                assertEquals(a.left, b.left, 0.5f)
                assertEquals(a.top, b.top, 0.5f)
                assertEquals(a.width, b.width, 0.5f)
                assertEquals(a.height, b.height, 0.5f)
            }
        }
    }

    @Test
    fun theDsScreensStillComeFromTheSamePlaceInTheCorePicture() {
        for (landscape in listOf(false, true)) {
            val spec = ds(landscape)
            for (ratio in listOf(0f, 4f / 3f, 16f / 9f, 1f)) {
                val shaped = spec.withPictureRatio(ratio)
                assertEquals(spec.srcScreens, shaped.srcScreens)
                assertEquals(spec.srcWidth, shaped.srcWidth, 0f)
                assertEquals(spec.srcHeight, shaped.srcHeight, 0f)
                assertEquals(spec.cutsWithoutShell, shaped.cutsWithoutShell)
            }
        }
    }

    @Test
    fun oneScreenConsolesAreUnchanged() {
        val gba = ScreenSpecs.forController(TouchControllerID.GBA, emptyMap(), false)!!
        assertEquals(listOf(area), gba.withPictureRatio(0f).fitIn(area))
        val square = gba.withPictureRatio(1f).fitIn(area).single()
        assertEquals(1f, square.width / square.height, 0.001f)
    }
}
