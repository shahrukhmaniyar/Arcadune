package com.swordfish.touchinput.skin

import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Where the DS small screen sits when the DS is sideways on Stretch to fill: the main screen fills the whole
 * screen under the buttons, and the small one floats in a corner (or is hidden).
 */
enum class SmallScreenCorner(val key: String) {
    /** Top right, under the shoulder buttons, with touch controls; bottom right with a controller. */
    AUTO("auto"),
    TOP_RIGHT("top_right"),
    BOTTOM_RIGHT("bottom_right"),
    TOP_LEFT("top_left"),
    BOTTOM_LEFT("bottom_left"),
    HIDDEN("hidden"),
    ;

    /** The corner this choice means right now. */
    fun resolve(controlsShown: Boolean): SmallScreenCorner =
        if (this == AUTO) (if (controlsShown) TOP_RIGHT else BOTTOM_RIGHT) else this

    companion object {
        const val PREFERENCE_KEY = "pref_key_ds_small_screen"
        val DEFAULT = AUTO

        fun fromKey(key: String?): SmallScreenCorner = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * Where the player's own move and resize of the floating small screen is kept in [SkinCustomization]: a slot
 * of its own, so it never changes the console layout's screens (0 and 1).
 */
const val DS_OVERLAY_SMALL_SCREEN = SkinCustomization.OVERLAY_SCREEN_INDEX

/** [customization] without the floating small screen's own move. */
fun SkinCustomization.withoutOverlayScreen(): SkinCustomization = resetScreen(DS_OVERLAY_SMALL_SCREEN)

/** [customization] with screens [a] and [b] traded (both above 0), so the editor can move the floating screen. */
fun SkinCustomization.swapScreens(
    a: Int,
    b: Int,
): SkinCustomization {
    fun <T> Map<Int, T>.swapped(): Map<Int, T> {
        val out = this - a - b
        val va = this[a]
        val vb = this[b]
        return out + listOfNotNull(va?.let { b to it }, vb?.let { a to it })
    }
    return copy(screenScales = screenScales.swapped(), screenOffsets = screenOffsets.swapped())
}

/** The editor's view of [base]: its screen 1 is the floating small screen. */
class OverlayEditorState(private val base: MutableState<SkinCustomization>) : MutableState<SkinCustomization> {
    override var value: SkinCustomization
        get() = base.value.swapScreens(1, DS_OVERLAY_SMALL_SCREEN)
        set(v) {
            base.value = v.swapScreens(1, DS_OVERLAY_SMALL_SCREEN)
        }

    override fun component1(): SkinCustomization = value

    override fun component2(): (SkinCustomization) -> Unit = { value = it }
}

/**
 * The DS sideways on Stretch to fill, like the other consoles: the main screen stretched over [full] (the
 * controls drawn on top of it) and the small screen floating in [corner], clear of every control. Returns the
 * main screen and the small screen, in that order; a hidden small screen is an empty rect. When the player
 * moved or resized the small screen in the editor, it goes exactly where they put it.
 */
fun placeDsOverlayScreens(
    layout: SkinLayout,
    customization: SkinCustomization,
    safe: Rect,
    dp: Float,
    corner: SmallScreenCorner,
    rewindAvailable: Boolean = true,
    /** The whole screen: the main screen fills it, behind the camera too (the small one stays in [safe]). */
    full: Rect = safe,
    /** Whether the touch controls are on screen (not with a controller). */
    controlsShown: Boolean = true,
): List<Rect> {
    val main = full
    val small =
        defaultSmallScreen(
            layout,
            customization,
            safe,
            dp,
            corner.resolve(controlsShown),
            rewindAvailable,
            controlsShown,
        )
    if (small.width <= 0f) return listOf(main, Rect.Zero)
    val scale = customization.screenScaleOf(DS_OVERLAY_SMALL_SCREEN)
    val offset = customization.screenOffsetOf(DS_OVERLAY_SMALL_SCREEN)
    if (abs(scale - 1f) <= 0.005f && abs(offset.x) <= 0.001f && abs(offset.y) <= 0.001f) return listOf(main, small)
    // Moved by the player: the same way the editor drew it (offset as a share of the whole screen).
    val w = (small.width * scale).coerceAtMost(full.width)
    val h = (small.height * scale).coerceAtMost(full.height)
    val cx = (small.center.x + offset.x * full.width).coerceIn(full.left + w / 2f, full.right - w / 2f)
    val cy = (small.center.y + offset.y * full.height).coerceIn(full.top + h / 2f, full.bottom - h / 2f)
    return listOf(main, Rect(Offset(cx - w / 2f, cy - h / 2f), androidx.compose.ui.geometry.Size(w, h)))
}

private fun defaultSmallScreen(
    layout: SkinLayout,
    customization: SkinCustomization,
    safe: Rect,
    dp: Float,
    corner: SmallScreenCorner,
    rewindAvailable: Boolean,
    controlsShown: Boolean,
): Rect {
    if (corner == SmallScreenCorner.HIDDEN) return Rect.Zero

    // The controls as they are drawn: inside the camera cutout's inset, 4 dp in from it.
    val x0 = safe.left / dp + 4f
    val y0 = safe.top / dp + 4f
    val controls =
        if (!controlsShown) {
            emptyList()
        } else {
            SkinGeometry(layout, true, safe.width / dp - 8f, safe.height / dp - 8f)
                .frameRects(customization, rewindAvailable)
                .map { (_, r) ->
                    Rect((r.left + x0) * dp, (r.top + y0) * dp, (r.right + x0) * dp, (r.bottom + y0) * dp)
                }
        }

    val margin = SMALL_SCREEN_MARGIN * dp
    val air = SMALL_SCREEN_AIR * dp
    val area = Rect(safe.left + margin, safe.top + margin, safe.right - margin, safe.bottom - margin)
    val right = corner == SmallScreenCorner.BOTTOM_RIGHT || corner == SmallScreenCorner.TOP_RIGHT
    val bottom = corner == SmallScreenCorner.BOTTOM_RIGHT || corner == SmallScreenCorner.BOTTOM_LEFT
    val anchorX = if (right) area.right else area.left
    val anchorY = if (bottom) area.bottom else area.top

    fun clear(win: Rect) =
        controls.none { r ->
            minOf(win.right + air, r.right) - maxOf(win.left - air, r.left) > 0.5f &&
                minOf(win.bottom + air, r.bottom) - maxOf(win.top - air, r.top) > 0.5f
        }

    val step = SMALL_SCREEN_STEP * dp

    // First choice: against its side of the screen, as near its corner as the controls allow (for example
    // right under the shoulder buttons and above the face buttons), staying in its own half; as big as fits.
    var share = SMALL_SCREEN_SHARE
    while (share >= MIN_SMALL_SCREEN_SHARE - 0.001f) {
        val h = safe.height * share
        val w = h * 4f / 3f
        val left = if (right) area.right - w else area.left
        var top = if (bottom) area.bottom - h else area.top
        while (top >= area.top - 0.5f && top + h <= area.bottom + 0.5f) {
            val centerY = top + h / 2f
            if (if (bottom) centerY < area.center.y else centerY > area.center.y) break
            val win = Rect(left, top, left + w, top + h)
            if (clear(win)) return win
            top += if (bottom) -step else step
        }
        share -= 0.02f
    }

    // Otherwise anywhere near its corner, a little smaller when the only clear spot is far away.
    share = SMALL_SCREEN_SHARE
    while (share >= MIN_SMALL_SCREEN_SHARE - 0.001f) {
        val h = safe.height * share
        val w = h * 4f / 3f
        var best: Rect? = null
        var bestDistance = Float.MAX_VALUE
        var top = area.top
        while (top + h <= area.bottom + 0.5f) {
            var left = area.left
            while (left + w <= area.right + 0.5f) {
                val win = Rect(left, top, left + w, top + h)
                if (clear(win)) {
                    val cx = if (right) win.right else win.left
                    val cy = if (bottom) win.bottom else win.top
                    val d = hypot(cx - anchorX, cy - anchorY)
                    if (d < bestDistance) {
                        best = win
                        bestDistance = d
                    }
                }
                left += step
            }
            top += step
        }
        if (best != null && bestDistance <= safe.height * MAX_SMALL_SCREEN_TRAVEL) return best
        share -= 0.02f
    }
    // Nothing clear: right in its corner at the smallest size (the player can hide it or move it).
    val h = safe.height * MIN_SMALL_SCREEN_SHARE
    val w = h * 4f / 3f
    val left = if (right) area.right - w else area.left
    val top = if (bottom) area.bottom - h else area.top
    return Rect(left, top, left + w, top + h)
}

/** The small screen's largest height, as a share of the screen's height. */
private const val SMALL_SCREEN_SHARE = 0.34f

/** The small screen's smallest height, as a share of the screen's height. */
private const val MIN_SMALL_SCREEN_SHARE = 0.2f

/** How far (as a share of the screen's height) the small screen may move from its corner before it shrinks. */
private const val MAX_SMALL_SCREEN_TRAVEL = 0.9f

/** Space between the small screen and the edge of the screen, in dp. */
private const val SMALL_SCREEN_MARGIN = 6f

/** Space kept between the small screen and any control, in dp. */
private const val SMALL_SCREEN_AIR = 8f

/** How finely the small screen's spots are tried, in dp. */
private const val SMALL_SCREEN_STEP = 4f
