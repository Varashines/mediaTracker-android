package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vara.mediatracker.R
import com.vara.mediatracker.data.badge.SmartBadge

/** The three visual directions from the redesign study. */
const val REEL_DIRECTION = 0
const val NEON_DIRECTION = 1
const val MATINEE_DIRECTION = 2

@Immutable
data class ReelColors(
    val preset: Int,
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val s2: Color,
    val s3: Color,
    val ink: Color,
    val ink2: Color,
    val outline: Color,
    val line: Color,
    val pri: Color,
    val onPri: Color,
    val pc: Color,
    val onPc: Color,
    val sec: Color,
    val onSec: Color,
    val sc: Color,
    val onSc: Color,
    val ter: Color,
    val onTer: Color,
    val tc: Color,
    val onTc: Color,
    val err: Color,
    val onErr: Color,
    val ec: Color,
    val onEc: Color,
    val good: Color,
    val gc: Color,
    val onGc: Color,
    val scrim: Color,
    val dock: Color,
    val bezel: Color,
    val onBadge: Color,
    val bPremiere: Color,
    val bFinale: Color,
    val bDrop: Color,
    val bNew: Color,
    val bSoon: Color,
    val bHooked: Color,
    val bBehind: Color,
    val bBinge: Color,
    val seq1: Color,
    val seq2: Color,
    val seq3: Color,
    val seq4: Color,
    val seq5: Color,
) {
    fun badgeColor(badge: SmartBadge): Color = when (badge) {
        SmartBadge.PREMIERE -> bPremiere
        SmartBadge.FINALE -> bFinale
        SmartBadge.BINGE_DROP -> bDrop
        SmartBadge.NEW -> bNew
        SmartBadge.SOON -> bSoon
        SmartBadge.HOOKED -> bHooked
        SmartBadge.BEHIND -> bBehind
        SmartBadge.BINGE -> bBinge
    }
}

private fun css(hex: Long, alpha: Float = 1f) = Color(hex).copy(alpha = alpha)

/** Reel — warm paper, ink, marquee gold and projector teal. */
val ReelLight = ReelColors(
    preset = REEL_DIRECTION, isDark = false,
    bg = Color(0xFFF3EFE4), surface = Color(0xFFFDFAF2), s2 = Color(0xFFE9E3D4), s3 = Color(0xFFDCD4C2),
    ink = Color(0xFF1B1812), ink2 = Color(0xFF5A5346), outline = Color(0xFF8A8272), line = css(0x1B1812, 0.12f),
    pri = Color(0xFF8A5A00), onPri = Color.White, pc = Color(0xFFFFE0A0), onPc = Color(0xFF2C1F00),
    sec = Color(0xFF00695E), onSec = Color.White, sc = Color(0xFFB4F1E6), onSc = Color(0xFF00201C),
    ter = Color(0xFFB3261E), onTer = Color.White, tc = Color(0xFFFFDAD3), onTc = Color(0xFF410400),
    err = Color(0xFFBA1A1A), onErr = Color.White, ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = css(0x141008, 0.52f), dock = css(0xFDFAF2, 0.97f), bezel = Color(0xFF15130E), onBadge = Color.White,
    bPremiere = Color(0xFFA21CAF), bFinale = Color(0xFFBE123C), bDrop = Color(0xFF0E7490), bNew = Color(0xFF047857),
    bSoon = Color(0xFFB45309), bHooked = Color(0xFFD14A3E), bBehind = Color(0xFF4338CA), bBinge = Color(0xFF6D28D9),
    seq1 = Color(0xFFF1E3BF), seq2 = Color(0xFFE4CA86), seq3 = Color(0xFFD4AC4C), seq4 = Color(0xFFB9852A), seq5 = Color(0xFF8A5A00),
)

val ReelDark = ReelColors(
    preset = REEL_DIRECTION, isDark = true,
    bg = Color(0xFF0B0C10), surface = Color(0xFF15161C), s2 = Color(0xFF1E2028), s3 = Color(0xFF2B2D38),
    ink = Color(0xFFF5F0E4), ink2 = Color(0xFFB5AF9F), outline = Color(0xFF827D70), line = css(0xF5F0E4, 0.11f),
    pri = Color(0xFFF2C14E), onPri = Color(0xFF2C1F00), pc = Color(0xFF4A3908), onPc = Color(0xFFFFE3A6),
    sec = Color(0xFF74D9C6), onSec = Color(0xFF00382F), sc = Color(0xFF0E4B41), onSc = Color(0xFFA9F2E3),
    ter = Color(0xFFFF7A6B), onTer = Color(0xFF4A0B05), tc = Color(0xFF7E2A20), onTc = Color(0xFFFFDAD3),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = css(0x040508, 0.66f), dock = css(0x181A21, 0.97f), bezel = Color(0xFF050608), onBadge = Color(0xFF111217),
    bPremiere = Color(0xFFE879F9), bFinale = Color(0xFFFB7185), bDrop = Color(0xFF38BDF8), bNew = Color(0xFF34D399),
    bSoon = Color(0xFFFBBF24), bHooked = Color(0xFFFD8A7A), bBehind = Color(0xFF818CF8), bBinge = Color(0xFFA78BFA),
    seq1 = Color(0xFF2A2517), seq2 = Color(0xFF4A3E1C), seq3 = Color(0xFF7A5F20), seq4 = Color(0xFFB08A36), seq5 = Color(0xFFF2C14E),
)

/** Neon — electric pink, cyan and lime, geometric grotesk display. */
val NeonLight = ReelColors(
    preset = NEON_DIRECTION, isDark = false,
    bg = Color(0xFFF4F3FF), surface = Color(0xFFFFFFFF), s2 = Color(0xFFECEBFA), s3 = Color(0xFFDFDDF2),
    ink = Color(0xFF12132B), ink2 = Color(0xFF4E4D6E), outline = Color(0xFF8583A6), line = css(0x12132B, 0.11f),
    pri = Color(0xFFD61F7A), onPri = Color.White, pc = Color(0xFFFFD7E8), onPc = Color(0xFF4B0025),
    sec = Color(0xFF007A8F), onSec = Color.White, sc = Color(0xFFBDF3FF), onSc = Color(0xFF00343D),
    ter = Color(0xFF4F7A00), onTer = Color.White, tc = Color(0xFFE4FFAB), onTc = Color(0xFF233300),
    err = Color(0xFFBA1A1A), onErr = Color.White, ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = css(0x0A0A1E, 0.55f), dock = css(0xFFFFFF, 0.97f), bezel = Color(0xFF0B0C1C), onBadge = Color.White,
    bPremiere = Color(0xFFB026C4), bFinale = Color(0xFFD11D4C), bDrop = Color(0xFF0B7F9C), bNew = Color(0xFF0B8F62),
    bSoon = Color(0xFFC25E00), bHooked = Color(0xFFE24E4A), bBehind = Color(0xFF4F46E5), bBinge = Color(0xFF7C3AED),
    seq1 = Color(0xFFFBE0EE), seq2 = Color(0xFFF7BFDD), seq3 = Color(0xFFEF8CC1), seq4 = Color(0xFFE2529F), seq5 = Color(0xFFD61F7A),
)

val NeonDark = ReelColors(
    preset = NEON_DIRECTION, isDark = true,
    bg = Color(0xFF0A0B16), surface = Color(0xFF141630), s2 = Color(0xFF1D2040), s3 = Color(0xFF2A2E57),
    ink = Color(0xFFF1F0FF), ink2 = Color(0xFFB4B3D6), outline = Color(0xFF8B89B5), line = css(0xF1F0FF, 0.12f),
    pri = Color(0xFFFF5CA6), onPri = Color(0xFF3B0020), pc = Color(0xFF5E1040), onPc = Color(0xFFFFD7E8),
    sec = Color(0xFF53E0FF), onSec = Color(0xFF00343D), sc = Color(0xFF0B4652), onSc = Color(0xFFBDF3FF),
    ter = Color(0xFFC8FF4D), onTer = Color(0xFF233300), tc = Color(0xFF364D0C), onTc = Color(0xFFE4FFAB),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = css(0x02020C, 0.66f), dock = css(0x161832, 0.97f), bezel = Color(0xFF04040D), onBadge = Color(0xFF0E0F22),
    bPremiere = Color(0xFFF07CFF), bFinale = Color(0xFFFF7D9C), bDrop = Color(0xFF5CD6F5), bNew = Color(0xFF4CE0A5),
    bSoon = Color(0xFFFFB84D), bHooked = Color(0xFFFF8C84), bBehind = Color(0xFF9BA0FF), bBinge = Color(0xFFB79CFF),
    seq1 = Color(0xFF2C1540), seq2 = Color(0xFF4A1E5E), seq3 = Color(0xFF7A2680), seq4 = Color(0xFFC2368F), seq5 = Color(0xFFFF5CA6),
)

/** Matinee — tomato red, olive and paper, like a vintage playbill. */
val MatineeLight = ReelColors(
    preset = MATINEE_DIRECTION, isDark = false,
    bg = Color(0xFFF5F0E6), surface = Color(0xFFFFFDF8), s2 = Color(0xFFECE6D8), s3 = Color(0xFFE0D8C6),
    ink = Color(0xFF1D1A15), ink2 = Color(0xFF5C5548), outline = Color(0xFF8D8575), line = css(0x1D1A15, 0.13f),
    pri = Color(0xFFC8402F), onPri = Color.White, pc = Color(0xFFFFDAD4), onPc = Color(0xFF400E07),
    sec = Color(0xFF3E5F3B), onSec = Color.White, sc = Color(0xFFCBE8C5), onSc = Color(0xFF0D260B),
    ter = Color(0xFF8A6400), onTer = Color.White, tc = Color(0xFFFFE29A), onTc = Color(0xFF2B1E00),
    err = Color(0xFFBA1A1A), onErr = Color.White, ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = css(0x1D160C, 0.5f), dock = css(0xFFFDF8, 0.97f), bezel = Color(0xFF1C1812), onBadge = Color.White,
    bPremiere = Color(0xFF9B2C8F), bFinale = Color(0xFFB3261E), bDrop = Color(0xFF0B6E7A), bNew = Color(0xFF2F6B3A),
    bSoon = Color(0xFFA05A00), bHooked = Color(0xFFC0442E), bBehind = Color(0xFF3F4B8F), bBinge = Color(0xFF6A4B9C),
    seq1 = Color(0xFFF3E4D8), seq2 = Color(0xFFE9C5B4), seq3 = Color(0xFFDB9E88), seq4 = Color(0xFFC76E5B), seq5 = Color(0xFFC8402F),
)

val MatineeDark = ReelColors(
    preset = MATINEE_DIRECTION, isDark = true,
    bg = Color(0xFF16130F), surface = Color(0xFF201C16), s2 = Color(0xFF2B261E), s3 = Color(0xFF383227),
    ink = Color(0xFFF2EADB), ink2 = Color(0xFFC4B9A5), outline = Color(0xFF938875), line = css(0xF2EADB, 0.12f),
    pri = Color(0xFFFFB4A6), onPri = Color(0xFF5A1208), pc = Color(0xFF7C2A1E), onPc = Color(0xFFFFDAD4),
    sec = Color(0xFFA9D3A4), onSec = Color(0xFF0D330B), sc = Color(0xFF284A26), onSc = Color(0xFFCBE8C5),
    ter = Color(0xFFEBC45A), onTer = Color(0xFF3D2E00), tc = Color(0xFF584300), onTc = Color(0xFFFFE29A),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = css(0x080604, 0.66f), dock = css(0x221D16, 0.97f), bezel = Color(0xFF0A0806), onBadge = Color(0xFF14110D),
    bPremiere = Color(0xFFE58CDB), bFinale = Color(0xFFFF8A80), bDrop = Color(0xFF6BD3DE), bNew = Color(0xFF8FD69F),
    bSoon = Color(0xFFF2B65A), bHooked = Color(0xFFFF9A82), bBehind = Color(0xFF98A4E8), bBinge = Color(0xFFC2A6EC),
    seq1 = Color(0xFF3A2A20), seq2 = Color(0xFF5C3A2A), seq3 = Color(0xFF8A5038), seq4 = Color(0xFFC26E55), seq5 = Color(0xFFFFB4A6),
)

fun reelColorsFor(direction: Int, dark: Boolean): ReelColors = when (direction) {
    NEON_DIRECTION -> if (dark) NeonDark else NeonLight
    MATINEE_DIRECTION -> if (dark) MatineeDark else MatineeLight
    else -> if (dark) ReelDark else ReelLight
}

val LocalReelColors = staticCompositionLocalOf { ReelLight }

object Reel {
    val colors: ReelColors
        @Composable get() = LocalReelColors.current
}

// ---------------------------------------------------------------------------
// Shapes — radii change with the direction
// ---------------------------------------------------------------------------

@Immutable
data class ReelShapeSet(
    val card: RoundedCornerShape,
    val tile: RoundedCornerShape,
    val poster: RoundedCornerShape,
    val button: RoundedCornerShape,
    val buttonSmall: RoundedCornerShape,
    val chip: RoundedCornerShape,
    val field: RoundedCornerShape,
    val badge: RoundedCornerShape,
    val sheet: RoundedCornerShape,
    val small: RoundedCornerShape,
)

private val ReelShapeSetReel = ReelShapeSet(
    card = RoundedCornerShape(24.dp), tile = RoundedCornerShape(16.dp), poster = RoundedCornerShape(16.dp),
    button = RoundedCornerShape(22.dp), buttonSmall = RoundedCornerShape(16.dp), chip = RoundedCornerShape(12.dp),
    field = RoundedCornerShape(14.dp), badge = RoundedCornerShape(6.dp),
    sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), small = RoundedCornerShape(12.dp),
)

private val ReelShapeSetNeon = ReelShapeSet(
    card = RoundedCornerShape(28.dp), tile = RoundedCornerShape(20.dp), poster = RoundedCornerShape(20.dp),
    button = RoundedCornerShape(26.dp), buttonSmall = RoundedCornerShape(20.dp), chip = RoundedCornerShape(12.dp),
    field = RoundedCornerShape(14.dp), badge = RoundedCornerShape(6.dp),
    sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), small = RoundedCornerShape(12.dp),
)

private val ReelShapeSetMatinee = ReelShapeSet(
    card = RoundedCornerShape(18.dp), tile = RoundedCornerShape(12.dp), poster = RoundedCornerShape(10.dp),
    button = RoundedCornerShape(14.dp), buttonSmall = RoundedCornerShape(8.dp), chip = RoundedCornerShape(12.dp),
    field = RoundedCornerShape(14.dp), badge = RoundedCornerShape(6.dp),
    sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), small = RoundedCornerShape(12.dp),
)

private fun reelShapeSetFor(direction: Int): ReelShapeSet = when (direction) {
    NEON_DIRECTION -> ReelShapeSetNeon
    MATINEE_DIRECTION -> ReelShapeSetMatinee
    else -> ReelShapeSetReel
}

val LocalReelShapes = staticCompositionLocalOf { ReelShapeSetReel }

object ReelShapes {
    val card: RoundedCornerShape @Composable get() = LocalReelShapes.current.card
    val tile: RoundedCornerShape @Composable get() = LocalReelShapes.current.tile
    val poster: RoundedCornerShape @Composable get() = LocalReelShapes.current.poster
    val button: RoundedCornerShape @Composable get() = LocalReelShapes.current.button
    val buttonSmall: RoundedCornerShape @Composable get() = LocalReelShapes.current.buttonSmall
    val chip: RoundedCornerShape @Composable get() = LocalReelShapes.current.chip
    val field: RoundedCornerShape @Composable get() = LocalReelShapes.current.field
    val badge: RoundedCornerShape @Composable get() = LocalReelShapes.current.badge
    val sheet: RoundedCornerShape @Composable get() = LocalReelShapes.current.sheet
    val small: RoundedCornerShape @Composable get() = LocalReelShapes.current.small
}

// ---------------------------------------------------------------------------
// Type
// ---------------------------------------------------------------------------

val InstrumentSerifFamily = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.W500),
    Font(R.font.space_grotesk_semibold, FontWeight.W600),
    Font(R.font.space_grotesk_bold, FontWeight.W700),
)

val PlexSansFamily = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.W400),
    Font(R.font.ibm_plex_sans_medium, FontWeight.W500),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.W600),
    Font(R.font.ibm_plex_sans_bold, FontWeight.W700),
)

val PlexMonoFamily = FontFamily(
    Font(R.font.ibm_plex_mono_medium, FontWeight.W500),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.W600),
)

private val tightLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** The display face for a direction, usable outside the composition (e.g. previews). */
fun reelDisplayStyle(direction: Int, size: Float, italic: Boolean = false): TextStyle = when (direction) {
    NEON_DIRECTION -> TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.02f).sp,
        letterSpacing = (-0.035f * size).sp,
        lineHeightStyle = tightLine,
    )
    MATINEE_DIRECTION -> TextStyle(
        fontFamily = InstrumentSerifFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.0f).sp,
        letterSpacing = (-0.005f * size).sp,
        lineHeightStyle = tightLine,
    )
    else -> TextStyle(
        fontFamily = InstrumentSerifFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.0f).sp,
        letterSpacing = (-0.01f * size).sp,
        lineHeightStyle = tightLine,
    )
}

object ReelType {
    /** Big editorial serif — page titles, detail names, hero figures. Matinee and Reel use the serif; Neon uses its geometric grotesk. */
    @Composable
    fun display(size: Float = 32f, italic: Boolean = false): TextStyle =
        reelDisplayStyle(Reel.colors.preset, size, italic)

    fun body(size: Float = 14f, weight: FontWeight = FontWeight.Normal): TextStyle = TextStyle(
        fontFamily = PlexSansFamily,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * 1.4f).sp,
    )

    fun mono(size: Float = 10.5f, weight: FontWeight = FontWeight.W500): TextStyle = TextStyle(
        fontFamily = PlexMonoFamily,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * 1.35f).sp,
        letterSpacing = (size * 0.05f).sp,
    )
}

private fun ReelColors.toScheme() = if (isDark) {
    darkColorScheme(
        primary = pri, onPrimary = onPri, primaryContainer = pc, onPrimaryContainer = onPc,
        secondary = sec, onSecondary = onSec, secondaryContainer = sc, onSecondaryContainer = onSc,
        tertiary = ter, onTertiary = onTer, tertiaryContainer = tc, onTertiaryContainer = onTc,
        error = err, onError = onErr, errorContainer = ec, onErrorContainer = onEc,
        background = bg, onBackground = ink, surface = surface, onSurface = ink,
        surfaceVariant = s2, onSurfaceVariant = ink2, outline = outline, outlineVariant = line,
        surfaceContainer = surface,
    )
} else {
    lightColorScheme(
        primary = pri, onPrimary = onPri, primaryContainer = pc, onPrimaryContainer = onPc,
        secondary = sec, onSecondary = onSec, secondaryContainer = sc, onSecondaryContainer = onSc,
        tertiary = ter, onTertiary = onTer, tertiaryContainer = tc, onTertiaryContainer = onTc,
        error = err, onError = onErr, errorContainer = ec, onErrorContainer = onEc,
        background = bg, onBackground = ink, surface = surface, onSurface = ink,
        surfaceVariant = s2, onSurfaceVariant = ink2, outline = outline, outlineVariant = line,
        surfaceContainer = surface,
    )
}

/**
 * @param themeMode 0 = follow system, 1 = dark, 2 = light (the app's stored preference).
 * @param directionIndex 0 = Reel, 1 = Neon, 2 = Matinee.
 */
@Composable
fun ReelTheme(themeMode: Int, directionIndex: Int = REEL_DIRECTION, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        1 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }
    val direction = directionIndex.coerceIn(REEL_DIRECTION, MATINEE_DIRECTION)
    val colors = reelColorsFor(direction, dark)
    val shapes = reelShapeSetFor(direction)
    val scheme = colors.toScheme()
    CompositionLocalProvider(
        LocalReelColors provides colors,
        LocalReelShapes provides shapes,
    ) {
        val typography = Typography(
            bodyLarge = ReelType.body(15f),
            bodyMedium = ReelType.body(14f),
            bodySmall = ReelType.body(12f),
            titleLarge = ReelType.display(26f),
            titleMedium = ReelType.body(15f, FontWeight.W600),
            labelLarge = ReelType.body(14f, FontWeight.W700),
            labelMedium = ReelType.mono(11f, FontWeight.W600),
            labelSmall = ReelType.mono(9.5f, FontWeight.W600),
        )
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
