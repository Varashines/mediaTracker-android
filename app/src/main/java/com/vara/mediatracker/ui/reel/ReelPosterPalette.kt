package com.vara.mediatracker.ui.reel

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Rebuilds the Reel colour set for a detail screen from the title's own poster palette
 * (themeColorHex / themeSecondaryColorHex / themeMutedColorHex, or a colour sampled from
 * the poster bitmap). Backgrounds get a tint of the poster hue, buttons and accents wear
 * the poster colours, and the base theme is returned untouched when no poster colour exists.
 */
internal fun posterReelColors(
    base: ReelColors,
    primaryHex: String?,
    secondaryHex: String?,
    mutedHex: String?,
    poster: Bitmap?,
): ReelColors {
    val primary = ShareCardPalettes.parseHex(primaryHex)
        ?: ShareCardPalettes.colourFromPoster(poster)
        ?: return base
    val secondary = ShareCardPalettes.parseHex(secondaryHex)
        ?: ShareCardPalettes.parseHex(mutedHex)
        ?: ShareCardPalettes.deriveSecondary(primary)
    val muted = ShareCardPalettes.parseHex(mutedHex)
        ?: ColorUtils.blendARGB(secondary, primary, 0.45f)
    return if (base.isDark) darkFrom(primary, secondary, muted, base) else lightFrom(primary, secondary, muted, base)
}

private const val DEEP = 0xFF141017.toInt()
private const val PAPER = 0xFFFFF8EF.toInt()
private const val NIGHT = 0xFF08060F.toInt()

private fun blend(a: Int, b: Int, ratio: Float) = ColorUtils.blendARGB(a, b, ratio)
private fun alpha(color: Int, a: Float) = ColorUtils.setAlphaComponent(color, (a.coerceIn(0f, 1f) * 255f).toFloat().toInt())

private fun saturation(color: Int): Float {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color, hsl)
    return hsl[1]
}

private fun lightness(color: Int): Float {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color, hsl)
    return hsl[2]
}

/** Lifts a poster colour into a vivid version of its own hue. */
private fun vivid(color: Int, minSat: Float, minLight: Float, maxLight: Float): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color, hsl)
    hsl[1] = maxOf(hsl[1], minSat)
    hsl[2] = hsl[2].coerceIn(minLight, maxLight)
    return ColorUtils.HSLToColor(hsl)
}

/** The poster colour with the most usable hue, so a dusty primary does not make a beige page. */
private fun tintSeed(primary: Int, secondary: Int, muted: Int, fallback: Int): Int =
    listOf(primary, secondary, muted).firstOrNull { saturation(it) >= 0.18f } ?: fallback

private fun inkOn(color: Int): Int = ShareCardPalettes.contrastOn(color)

private fun lightFrom(primary: Int, secondary: Int, muted: Int, base: ReelColors): ReelColors {
    val seed = tintSeed(primary, secondary, muted, base.pri.toArgb())
    val tint = vivid(seed, 0.62f, 0.34f, 0.58f)
    val white = 0xFFFFFFFF.toInt()
    val bg = blend(tint, white, 0.86f)
    val surface = blend(tint, 0xFFFFFDFB.toInt(), 0.95f)
    val s2 = blend(tint, white, 0.76f)
    val s3 = blend(tint, white, 0.60f)
    val ink = blend(tint, DEEP, 0.86f)
    val ink2 = blend(ink, bg, 0.40f)
    val outline = blend(ink, bg, 0.64f)
    val pri = vivid(primary, 0.66f, 0.32f, 0.44f)
    val sec = vivid(secondary, 0.62f, 0.32f, 0.44f)
    val ter = vivid(muted, 0.46f, 0.32f, 0.46f)
    val pc = blend(tint, white, 0.72f)
    val sc = blend(sec, white, 0.72f)
    val tc = blend(ter, white, 0.74f)
    return base.copy(
        bg = Color(bg),
        surface = Color(surface),
        s2 = Color(s2),
        s3 = Color(s3),
        ink = Color(ink),
        ink2 = Color(ink2),
        outline = Color(outline),
        line = Color(ink).copy(alpha = 0.12f),
        pri = Color(pri), onPri = Color(inkOn(pri)),
        pc = Color(pc), onPc = Color(blend(tint, DEEP, 0.82f)),
        sec = Color(sec), onSec = Color(inkOn(sec)),
        sc = Color(sc), onSc = Color(blend(sec, DEEP, 0.82f)),
        ter = Color(ter), onTer = Color(inkOn(ter)),
        tc = Color(tc), onTc = Color(blend(ter, DEEP, 0.82f)),
        scrim = Color(alpha(ink, 0.55f)),
        dock = Color(alpha(surface, 0.97f)),
        bezel = Color(blend(tint, DEEP, 0.92f)),
        seq1 = Color(blend(tint, white, 0.78f)),
        seq2 = Color(blend(tint, white, 0.62f)),
        seq3 = Color(blend(tint, white, 0.44f)),
        seq4 = Color(blend(tint, white, 0.24f)),
        seq5 = Color(pri),
    )
}

private fun darkFrom(primary: Int, secondary: Int, muted: Int, base: ReelColors): ReelColors {
    val seed = tintSeed(primary, secondary, muted, base.pri.toArgb())
    val tint = vivid(seed, 0.68f, 0.36f, 0.60f)
    val bg = blend(tint, NIGHT, 0.80f)
    val surface = blend(tint, 0xFF100D1A.toInt(), 0.72f)
    val s2 = blend(tint, 0xFF191524.toInt(), 0.60f)
    val s3 = blend(tint, 0xFF252034.toInt(), 0.48f)
    val ink = blend(tint, PAPER, 0.92f)
    val ink2 = blend(ink, bg, 0.40f)
    val outline = blend(ink, bg, 0.62f)
    val pri = vivid(primary, 0.68f, 0.58f, 0.74f)
    val sec = vivid(secondary, 0.64f, 0.58f, 0.74f)
    val ter = vivid(muted, 0.48f, 0.58f, 0.76f)
    val pc = blend(tint, bg, 0.52f)
    val sc = blend(sec, bg, 0.50f)
    val tc = blend(ter, bg, 0.50f)
    return base.copy(
        bg = Color(bg),
        surface = Color(surface),
        s2 = Color(s2),
        s3 = Color(s3),
        ink = Color(ink),
        ink2 = Color(ink2),
        outline = Color(outline),
        line = Color(ink).copy(alpha = 0.12f),
        pri = Color(pri), onPri = Color(inkOn(pri)),
        pc = Color(pc), onPc = Color(blend(tint, PAPER, 0.86f)),
        sec = Color(sec), onSec = Color(inkOn(sec)),
        sc = Color(sc), onSc = Color(blend(sec, PAPER, 0.86f)),
        ter = Color(ter), onTer = Color(inkOn(ter)),
        tc = Color(tc), onTc = Color(blend(ter, PAPER, 0.86f)),
        scrim = Color(alpha(0xFF000000.toInt(), 0.68f)),
        dock = Color(alpha(surface, 0.97f)),
        bezel = Color(blend(tint, 0xFF000000.toInt(), 0.94f)),
        seq1 = Color(blend(tint, bg, 0.76f)),
        seq2 = Color(blend(tint, bg, 0.56f)),
        seq3 = Color(blend(tint, bg, 0.36f)),
        seq4 = Color(blend(tint, bg, 0.16f)),
        seq5 = Color(pri),
    )
}
