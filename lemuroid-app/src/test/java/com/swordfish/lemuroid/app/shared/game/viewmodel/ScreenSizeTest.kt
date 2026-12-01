package com.swordfish.lemuroid.app.shared.game.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenSizeTest {
    @Test
    fun originalKeepsTheGamesShapeAndStretchFillsTheScreen() {
        assertEquals(-1f, ScreenSize.ratioOf("original"), 0f)
        assertEquals(0f, ScreenSize.ratioOf("stretch"), 0f)
    }

    @Test
    fun fixedShapesAreWidthOverHeight() {
        assertEquals(4f / 3f, ScreenSize.ratioOf("4_3"), 0.0001f)
        assertEquals(16f / 9f, ScreenSize.ratioOf("16_9"), 0.0001f)
        assertEquals(1.5f, ScreenSize.ratioOf("3_2"), 0.0001f)
        assertEquals(1f, ScreenSize.ratioOf("1_1"), 0f)
    }

    @Test
    fun anUnknownValueFallsBackToTheGamesShape() {
        assertEquals(-1f, ScreenSize.ratioOf(""), 0f)
        assertEquals(-1f, ScreenSize.ratioOf("21_9"), 0f)
    }
}
