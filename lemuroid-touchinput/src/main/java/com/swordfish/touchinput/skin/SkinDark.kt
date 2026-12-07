package com.swordfish.touchinput.skin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * The Dark look of a light console (the NES, SNES, N64, Game Boy, DS, PlayStation...): its own controller in
 * black plastic. Dark consoles have their own look as Dark and a light one as Console (see [SkinLight]). Only the colours change: the layout and the artwork stay the
 * console's own (the artwork paints shading and the wordmark over the body colour, and its buttons keep their
 * colours).
 */
object SkinDark {
    /** A body lighter than this (relative luminance) gets a Dark look; darker consoles already are. */
    private const val LIGHT_BODY = 0.2f

    private val Plastic = Color(0xFF151518)
    private val PlasticShade = Color(0xFF0D0D0F)

    fun hasDarkLook(palette: SkinPalette?): Boolean = palette != null && palette.body.luminance() > LIGHT_BODY

    fun darkened(palette: SkinPalette): SkinPalette =
        palette.copy(
            // The body keeps a hint of its colour (the GB's warm grey, the SNES's lilac).
            body = lerp(palette.body, Plastic, 0.8f),
            bodyShade = lerp(palette.bodyShade, PlasticShade, 0.86f),
            dpad = liftedIfBlack(palette.dpad),
            stickBase = liftedIfBlack(palette.stickBase),
            small = liftedIfBlack(palette.small),
            caption = readableOnDark(palette.caption),
            shoulderLabel =
                palette.shoulderLabel.let {
                    if (palette.shoulder.luminance() < 0.2f) {
                        readableOnDark(
                            it,
                        )
                    } else {
                        it
                    }
                },
        )

    /** Controls as dark as the new body would vanish into it: they get a little lighter. */
    private fun liftedIfBlack(color: Color): Color =
        if (color.luminance() < 0.03f) lerp(color, Color.White, 0.14f) else color

    /** Writing in a dark grey or navy would be lost on black: it turns light, keeping its hue. Red stays red. */
    private fun readableOnDark(color: Color): Color {
        val spread = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
        return if (color.luminance() < 0.25f && spread < 0.45f) lerp(color, Color.White, 0.65f) else color
    }
}

/** This skin with the [SkinDark] colours, or itself when its body is not light. */
fun ArcaduneSkin.dark(): ArcaduneSkin {
    if (!SkinDark.hasDarkLook(landscape.palette ?: portrait.palette)) return this
    return ArcaduneSkin(
        // The NES deck upright has no palette of its own (its colours are fixed): it takes the sideways one.
        portrait =
            portrait.copy(
                palette =
                    (portrait.palette ?: landscape.palette.takeIf { portrait.style == SkinStyle.NES_CLASSIC })
                        ?.let(SkinDark::darkened),
            ),
        landscape = landscape.copy(palette = landscape.palette?.let(SkinDark::darkened)),
    )
}

/**
 * The light look of a console that is dark itself (the 3DS, PSP, Genesis, Saturn...), shown as its Console
 * skin while its own look becomes the Dark one. Only the colours change, as with [SkinDark]: the body turns
 * light grey with a hint of its colour, and writing that was light turns dark so it stays readable.
 */
object SkinLight {
    private val Plastic = Color(0xFFE6E6EA)
    private val PlasticShade = Color(0xFFCDCDD3)

    fun lightened(palette: SkinPalette): SkinPalette =
        palette.copy(
            body = lerp(palette.body, Plastic, 0.85f),
            bodyShade = lerp(palette.bodyShade, PlasticShade, 0.85f),
            caption = readableOnLight(palette.caption),
        )

    /** Light writing would be lost on the light body: it turns dark, keeping a little of its hue. */
    private fun readableOnLight(color: Color): Color =
        if (color.luminance() > 0.35f) lerp(color, Color(0xFF2E2E34), 0.75f) else color
}

/** The colours this skin is painted in: the sideways ones, or the upright ones when it has none. */
internal fun ArcaduneSkin.basePalette(): SkinPalette? =
    (landscape.palette ?: portrait.palette)?.takeIf { it != SkinPalettes.OUTLINE }

/** A console whose own look is dark: its Dark skin is that look, its Console skin the [SkinLight] one. */
internal fun ArcaduneSkin.isDarkNative(): Boolean = basePalette()?.let { !SkinDark.hasDarkLook(it) } == true

/** This skin with the [SkinLight] colours. */
fun ArcaduneSkin.light(): ArcaduneSkin =
    ArcaduneSkin(
        portrait = portrait.copy(palette = portrait.palette?.let(SkinLight::lightened)),
        landscape = landscape.copy(palette = landscape.palette?.let(SkinLight::lightened)),
    )
