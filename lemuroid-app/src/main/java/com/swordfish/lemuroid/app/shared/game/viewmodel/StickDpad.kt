package com.swordfish.lemuroid.app.shared.game.viewmodel

import kotlin.math.hypot

/**
 * The PlayStation left stick also presses the D-pad, for games made before the DualShock that only read the D-pad
 * (the first Crash Bandicoot). It does so only near the stick's edge: there the stick already reads almost full, so a
 * game that reads both (a racing game steering with the stick) sees the same full turn either way, while anything short
 * of the edge stays purely analog and keeps its fine control.
 */
object StickDpad {
    /** How far out (0 to 1) the stick has to be pushed before the D-pad is pressed. */
    const val EDGE = 0.8f

    /** sin(22.5°): eight directions, each covering 45°. */
    private const val SECTOR = 0.38268343f

    /** The D-pad direction (-1, 0 or 1 on each axis) for a stick at [x], [y]. */
    fun of(
        x: Float,
        y: Float,
    ): Pair<Float, Float> {
        val magnitude = hypot(x, y)
        if (magnitude < EDGE) return 0f to 0f
        return axis(x / magnitude) to axis(y / magnitude)
    }

    private fun axis(component: Float): Float =
        when {
            component > SECTOR -> 1f
            component < -SECTOR -> -1f
            else -> 0f
        }
}
