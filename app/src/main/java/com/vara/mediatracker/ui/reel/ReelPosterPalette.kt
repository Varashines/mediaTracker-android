package com.vara.mediatracker.ui.reel

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.Color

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

private const val DEEP = 0xFF16110B.toInt()
private const val PAPER = 0xFFFFF8EF.toInt()
private const val NIGHT = 0xFF09070F.toInt()

private fun blend(a: Int, b: Int, ratio: Float) = ColorUtils.blendARGB(a, b, ratio)
private fun alpha(color: Int, a: Float) = ColorUtils.setAlphaComponent(color, (a.coerceIn(0f, 1f) * 255f).toFloat().toInt())

/** Darken a poster colour enough to carry white/dark text on a light page. */
private fun accentOnLight(color: Int): Int =
    if (ColorUtils.calculateLuminance(color) > 0.42f) blend(color, DEEP, 0.5f) else color

/** Lift a poster colour enough to read on a dark page. */
private fun accentOnDark(color: Int): Int =
    if (ColorUtils.calculateLuminance(color) < 0.34f) blend(color, 0xFFFFFFFF.toInt(), 0.42f) else color

private fun inkOn(color: Int): Int = ShareCardPalettes.contrastOn(color)

private fun lightFrom(primary: Int, secondary: Int, muted: Int, base: ReelColors): ReelColors {
    val bg = blend(primary, PAPER, 0.90f)
    val surface = blend(primary, 0xFFFFFDF8.toInt(), 0.95f)
    val s2 = blend(primary, 0xFFF3EEE4.toInt(), 0.80f)
    val s3 = blend(primary, 0xFFE9E1D2.toInt(), 0.62f)
    val ink = blend(primary, DEEP, 0.86f)
    val ink2 = blend(ink, bg, 0.42f)
    val outline = blend(ink, bg, 0.66f)
    val pri = accentOnLight(primary)
    val sec = accentOnLight(secondary)
    val ter = accentOnLight(muted)
    val pc = blend(primary, surface, 0.78f)
    val sc = blend(secondary, surface, 0.78f)
    val tc = blend(muted, surface, 0.78f)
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
        pc = Color(pc), onPc = Color(blend(primary, DEEP, 0.85f)),
        sec = Color(sec), onSec = Color(inkOn(sec)),
        sc = Color(sc), onSc = Color(blend(secondary, DEEP, 0.85f)),
        ter = Color(ter), onTer = Color(inkOn(ter)),
        tc = Color(tc), onTc = Color(blend(muted, DEEP, 0.85f)),
        scrim = Color(alpha(ink, 0.55f)),
        dock = Color(alpha(surface, 0.97f)),
        bezel = Color(blend(primary, DEEP, 0.92f)),
        seq1 = Color(blend(primary, surface, 0.82f)),
        seq2 = Color(blend(primary, surface, 0.64f)),
        seq3 = Color(blend(primary, surface, 0.44f)),
        seq4 = Color(blend(primary, surface, 0.22f)),
        seq5 = Color(pri),
    )
}

private fun darkFrom(primary: Int, secondary: Int, muted: Int, base: ReelColors): ReelColors {
    val bg = blend(primary, NIGHT, 0.88f)
    val surface = blend(primary, 0xFF12101A.toInt(), 0.80f)
    val s2 = blend(primary, 0xFF1A1724.toInt(), 0.70f)
    val s3 = blend(primary, 0xFF232030.toInt(), 0.58f)
    val ink = blend(primary, PAPER, 0.92f)
    val ink2 = blend(ink, bg, 0.42f)
    val outline = blend(ink, bg, 0.62f)
    val pri = accentOnDark(primary)
    val sec = accentOnDark(secondary)
    val ter = accentOnDark(muted)
    val pc = blend(primary, bg, 0.48f)
    val sc = blend(secondary, bg, 0.48f)
    val tc = blend(muted, bg, 0.48f)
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
        pc = Color(pc), onPc = Color(blend(primary, PAPER, 0.86f)),
        sec = Color(sec), onSec = Color(inkOn(sec)),
        sc = Color(sc), onSc = Color(blend(secondary, PAPER, 0.86f)),
        ter = Color(ter), onTer = Color(inkOn(ter)),
        tc = Color(tc), onTc = Color(blend(muted, PAPER, 0.86f)),
        scrim = Color(alpha(0xFF000000.toInt(), 0.68f)),
        dock = Color(alpha(surface, 0.97f)),
        bezel = Color(blend(primary, 0xFF000000.toInt(), 0.94f)),
        seq1 = Color(blend(primary, bg, 0.78f)),
        seq2 = Color(blend(primary, bg, 0.58f)),
        seq3 = Color(blend(primary, bg, 0.38f)),
        seq4 = Color(blend(primary, bg, 0.18f)),
        seq5 = Color(pri),
    )
}
