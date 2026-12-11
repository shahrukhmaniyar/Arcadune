package com.swordfish.touchinput.skin

import androidx.compose.ui.geometry.Rect
import com.swordfish.touchinput.radial.settings.TouchControllerID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The DS sideways on Stretch to fill: the main screen fills the screen under the controls, and the small screen
 * floats in the corner the player picked, never on a control, always on the screen and on its own side.
 */
class DsOverlayScreensTest {
    private val sideways =
        listOf(
            640f to 360f, 720f to 360f, 780f to 360f, 800f to 360f, 851f to 393f, 891f to 411f,
            915f to 412f, 960f to 380f, 840f to 700f, 600f to 450f, 1024f to 768f, 1280f to 800f,
        )

    // The owner's own saved DS layout (controls moved, extras shown), as well as the plain one.
    private val saved =
        "1.0;ss=1.1421564;so=0.0592041:0.0;ss1=0.71829206;so1=0.095214844:-0.42615378;" +
            "3:-67.27749:-26.906977;2:9.388709:-14.879306;5:-62.27748:51.502384;7:-52.120354:69.70162;" +
            "4:-52.120354:37.322453;6:-36.842728:51.502384;1:-10.268363:1.8190217E-6;" +
            "s3=1.15;s2=1.2;s7=1.6;s6=1.6;s5=1.6;s4=1.6;v=11,13,14"

    private fun Rect.overlaps(other: Rect): Boolean =
        minOf(right, other.right) - maxOf(left, other.left) > 0.5f &&
            minOf(bottom, other.bottom) - maxOf(top, other.top) > 0.5f

    @Test
    fun smallScreenKeepsClearInEveryCorner() {
        val found = mutableListOf<String>()
        for (variant in SkinVariant.entries) {
            val layout = ArcaduneSkins.forController(TouchControllerID.MELONDS, variant)!!.landscape
            val customizations =
                listOf("plain" to layout.defaultCustomization, "saved" to SkinCustomization.decode(saved))
            for ((name, c) in customizations) {
                for (cut in listOf(0f, 32f)) for ((w, h) in sideways) {
                    val dp = 3f
                    val safe = Rect(cut * dp, 0f, w * dp, h * dp)
                    val controls =
                        SkinGeometry(layout, true, w - cut - 8f, h - 8f).frameRects(c, rewindAvailable = true)
                            .map { (_, r) -> r.translate(cut + 4f, 4f) }
                    for (corner in SmallScreenCorner.entries.filter { it != SmallScreenCorner.HIDDEN }) {
                        val tag = "$variant $name ${w.toInt()}x${h.toInt()} cutout=${cut.toInt()} $corner"
                        val (main, small) = placeDsOverlayScreens(layout, c, safe, dp, corner)
                        if (main != safe) found += "$tag: the main screen does not fill the screen"
                        val s = Rect(small.left / dp, small.top / dp, small.right / dp, small.bottom / dp)
                        if (s.left < cut - 0.5f || s.top < -0.5f || s.right > w + 0.5f || s.bottom > h + 0.5f) {
                            found += "$tag: the small screen leaves the screen"
                        }
                        if (controls.any { it.overlaps(s) }) found += "$tag: the small screen sits on a control"
                        val placed = corner.resolve(true)
                        val rightSide =
                            placed == SmallScreenCorner.BOTTOM_RIGHT || placed == SmallScreenCorner.TOP_RIGHT
                        val middle = (cut + w) / 2f
                        if (rightSide != (s.center.x > middle)) found += "$tag: the small screen is on the wrong side"
                        if (s.height < 0.19f * h) found += "$tag: the small screen is tiny (${s.height.toInt()} dp)"
                    }
                }
            }
        }
        assertTrue("${found.size} problems:\n" + found.take(60).joinToString("\n"), found.isEmpty())
    }

    @Test
    fun hiddenSmallScreenTakesNoSpace() {
        val layout = ArcaduneSkins.forController(TouchControllerID.MELONDS)!!.landscape
        val safe = Rect(0f, 0f, 2340f, 1080f)
        val (main, small) =
            placeDsOverlayScreens(layout, layout.defaultCustomization, safe, 2.625f, SmallScreenCorner.HIDDEN)
        assertEquals(safe, main)
        assertEquals(0f, small.width * small.height)
    }

    // Auto on the owner's phone: against the right edge, under SWAP and R, above the face buttons.
    @Test
    fun autoSitsRightUnderTheShoulderButtons() {
        val layout = ArcaduneSkins.forController(TouchControllerID.MELONDS)!!.landscape
        val c = SkinCustomization.decode(saved)
        val dp = 2.625f
        val safe = Rect(83f, 0f, 2340f, 1080f)
        val (_, small) =
            placeDsOverlayScreens(
                layout,
                c,
                safe,
                dp,
                SmallScreenCorner.AUTO,
                full = Rect(0f, 0f, 2340f, 1080f),
            )
        assertEquals(safe.right - 6f * dp, small.right, 1f)
        assertTrue("in the top half: $small", small.center.y < 540f)
    }

    // With a controller there are no buttons: the small screen goes right in the bottom right corner.
    @Test
    fun withAControllerAutoIsBottomRight() {
        val layout = ArcaduneSkins.forController(TouchControllerID.MELONDS)!!.landscape
        val dp = 2.625f
        val safe = Rect(83f, 0f, 2340f, 1080f)
        val (_, small) =
            placeDsOverlayScreens(
                layout,
                layout.defaultCustomization,
                safe,
                dp,
                SmallScreenCorner.AUTO,
                controlsShown = false,
            )
        assertEquals(safe.right - 6f * dp, small.right, 1f)
        assertEquals(safe.bottom - 6f * dp, small.bottom, 1f)
    }

    // Where the player drags it is kept, and it never counts as moving the console layout's screens.
    @Test
    fun aDraggedSmallScreenStaysPutAndApart() {
        val layout = ArcaduneSkins.forController(TouchControllerID.MELONDS)!!.landscape
        val full = Rect(0f, 0f, 2340f, 1080f)
        val base = layout.defaultCustomization
        val (_, before) = placeDsOverlayScreens(layout, base, full, 2.625f, SmallScreenCorner.AUTO)
        val moved = OverlayEditorState(androidx.compose.runtime.mutableStateOf(base))
        moved.value = moved.value.withScreenTransform(1, offset = androidx.compose.ui.geometry.Offset(-0.2f, 0.1f))
        val stored = moved.value.swapScreens(1, DS_OVERLAY_SMALL_SCREEN)
        val (_, after) = placeDsOverlayScreens(layout, stored, full, 2.625f, SmallScreenCorner.AUTO)
        assertEquals(before.center.x - 0.2f * full.width, after.center.x, 1f)
        assertEquals(before.center.y + 0.1f * full.height, after.center.y, 1f)
        assertEquals(base.hasScreenChanges, stored.hasScreenChanges)
        assertEquals(base.screenOffsetOf(1), stored.screenOffsetOf(1))
        assertEquals(
            SkinCustomization.decode(stored.encode()).screenOffsetOf(DS_OVERLAY_SMALL_SCREEN),
            stored.screenOffsetOf(DS_OVERLAY_SMALL_SCREEN),
        )
    }
}
