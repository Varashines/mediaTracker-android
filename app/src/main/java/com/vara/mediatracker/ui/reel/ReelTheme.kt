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

/**
 * The "Reel" design language from the Android redesign study: warm paper, ink, marquee
 * gold and projector teal; Instrument Serif display over IBM Plex Sans and Plex Mono.
 */
@Immutable
data class ReelColors(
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

val ReelLight = ReelColors(
    isDark = false,
    bg = Color(0xFFF3EFE4),
    surface = Color(0xFFFDFAF2),
    s2 = Color(0xFFE9E3D4),
    s3 = Color(0xFFDCD4C2),
    ink = Color(0xFF1B1812),
    ink2 = Color(0xFF5A5346),
    outline = Color(0xFF8A8272),
    line = css(0x1B1812, 0.12f),
    pri = Color(0xFF8A5A00),
    onPri = Color.White,
    pc = Color(0xFFFFE0A0),
    onPc = Color(0xFF2C1F00),
    sec = Color(0xFF00695E),
    onSec = Color.White,
    sc = Color(0xFFB4F1E6),
    onSc = Color(0xFF00201C),
    ter = Color(0xFFB3261E),
    onTer = Color.White,
    tc = Color(0xFFFFDAD3),
    onTc = Color(0xFF410400),
    err = Color(0xFFBA1A1A),
    onErr = Color.White,
    ec = Color(0xFFFFDAD6),
    onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A),
    gc = Color(0xFFCDEFD6),
    onGc = Color(0xFF052B13),
    scrim = css(0x141008, 0.52f),
    dock = css(0xFDFAF2, 0.97f),
    bezel = Color(0xFF15130E),
    onBadge = Color.White,
    bPremiere = Color(0xFFA21CAF),
    bFinale = Color(0xFFBE123C),
    bDrop = Color(0xFF0E7490),
    bNew = Color(0xFF047857),
    bSoon = Color(0xFFB45309),
    bHooked = Color(0xFFD14A3E),
    bBehind = Color(0xFF4338CA),
    bBinge = Color(0xFF6D28D9),
    seq1 = Color(0xFFF1E3BF),
    seq2 = Color(0xFFE4CA86),
    seq3 = Color(0xFFD4AC4C),
    seq4 = Color(0xFFB9852A),
    seq5 = Color(0xFF8A5A00),
)

val ReelDark = ReelColors(
    isDark = true,
    bg = Color(0xFF0B0C10),
    surface = Color(0xFF15161C),
    s2 = Color(0xFF1E2028),
    s3 = Color(0xFF2B2D38),
    ink = Color(0xFFF5F0E4),
    ink2 = Color(0xFFB5AF9F),
    outline = Color(0xFF827D70),
    line = css(0xF5F0E4, 0.11f),
    pri = Color(0xFFF2C14E),
    onPri = Color(0xFF2C1F00),
    pc = Color(0xFF4A3908),
    onPc = Color(0xFFFFE3A6),
    sec = Color(0xFF74D9C6),
    onSec = Color(0xFF00382F),
    sc = Color(0xFF0E4B41),
    onSc = Color(0xFFA9F2E3),
    ter = Color(0xFFFF7A6B),
    onTer = Color(0xFF4A0B05),
    tc = Color(0xFF7E2A20),
    onTc = Color(0xFFFFDAD3),
    err = Color(0xFFFFB4AB),
    onErr = Color(0xFF690005),
    ec = Color(0xFF93000A),
    onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E),
    gc = Color(0xFF0F3D22),
    onGc = Color(0xFFA6F0BC),
    scrim = css(0x040508, 0.66f),
    dock = css(0x181A21, 0.97f),
    bezel = Color(0xFF050608),
    onBadge = Color(0xFF111217),
    bPremiere = Color(0xFFE879F9),
    bFinale = Color(0xFFFB7185),
    bDrop = Color(0xFF38BDF8),
    bNew = Color(0xFF34D399),
    bSoon = Color(0xFFFBBF24),
    bHooked = Color(0xFFFD8A7A),
    bBehind = Color(0xFF818CF8),
    bBinge = Color(0xFFA78BFA),
    seq1 = Color(0xFF2A2517),
    seq2 = Color(0xFF4A3E1C),
    seq3 = Color(0xFF7A5F20),
    seq4 = Color(0xFFB08A36),
    seq5 = Color(0xFFF2C14E),
)

val LocalReelColors = staticCompositionLocalOf { ReelLight }

object Reel {
    val colors: ReelColors
        @Composable get() = LocalReelColors.current
}

// ---------------------------------------------------------------------------
// Type
// ---------------------------------------------------------------------------

val InstrumentSerifFamily = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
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

object ReelType {
    /** Big editorial serif — page titles, detail names, hero figures. */
    fun display(size: Float = 32f, italic: Boolean = false): TextStyle = TextStyle(
        fontFamily = InstrumentSerifFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.0f).sp,
        letterSpacing = (-0.01f * size).sp,
        lineHeightStyle = tightLine,
    )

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

object ReelShapes {
    val card = RoundedCornerShape(24.dp)
    val tile = RoundedCornerShape(16.dp)
    val poster = RoundedCornerShape(16.dp)
    val button = RoundedCornerShape(22.dp)
    val buttonSmall = RoundedCornerShape(16.dp)
    val chip = RoundedCornerShape(12.dp)
    val field = RoundedCornerShape(14.dp)
    val badge = RoundedCornerShape(6.dp)
    val sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    val small = RoundedCornerShape(12.dp)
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
 */
@Composable
fun ReelTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        1 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }
    val colors = if (dark) ReelDark else ReelLight
    val scheme = colors.toScheme()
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
    CompositionLocalProvider(LocalReelColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
