package com.swordfish.lemuroid.app.shared.game.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class StickDpadTest {
    @Test
    fun `short of the edge the stick presses no D-pad, so analog games keep their range`() {
        assertEquals(0f to 0f, StickDpad.of(0f, 0f))
        assertEquals(0f to 0f, StickDpad.of(0.3f, 0f))
        assertEquals(0f to 0f, StickDpad.of(0.6f, 0f))
        assertEquals(0f to 0f, StickDpad.of(0.5f, -0.5f))
    }

    @Test
    fun `at the edge the stick presses the D-pad in eight directions`() {
        assertEquals(1f to 0f, StickDpad.of(1f, 0f))
        assertEquals(-1f to 0f, StickDpad.of(-0.85f, 0f))
        assertEquals(0f to -1f, StickDpad.of(0f, -1f))
        assertEquals(0f to 1f, StickDpad.of(0.1f, 0.95f))
        assertEquals(1f to 1f, StickDpad.of(0.7f, 0.7f))
        assertEquals(-1f to -1f, StickDpad.of(-0.6f, -0.6f))
        assertEquals(1f to -1f, StickDpad.of(0.8f, -0.45f))
    }
}
