package com.vara.mediatracker.ui.reel

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

/** The four visual themes: Ultraviolet (default), Daylight, Peony, Evergreen. */
const val ULTRAVIOLET_DIRECTION = 0
const val DAYLIGHT_DIRECTION = 1
const val PEONY_DIRECTION = 2
const val EVERGREEN_DIRECTION = 3
const val LAST_REEL_DIRECTION = EVERGREEN_DIRECTION

/** Shared layout metrics so every Reel screen aligns to the same page gutters. */
object ReelSpacing {
    val page = 16.dp
}

/** Shared motion durations so transitions across screens feel like one system. */
object ReelMotion {
    const val FAST = 160
    const val QUICK = 180
    const val SHORT = 200
    const val EXIT = 220
    const val STANDARD = 240
    const val PANEL = 260
    const val MEDIUM = 280
    const val ENTER = 300
    const val SLOW = 320
    const val LONG = 520
}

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

/** Ultraviolet — aubergine & electric violet with mint and solar amber; Space Grotesk, soft-plush corners. */
val UltravioletLight = ReelColors(
    preset = ULTRAVIOLET_DIRECTION, isDark = false,
    bg = Color(0xFFF5F1FF), surface = Color(0xFFFFFFFF), s2 = Color(0xFFECE5FC), s3 = Color(0xFFDDD2F6),
    ink = Color(0xFF1B1035), ink2 = Color(0xFF574A78), outline = Color(0xFF8678A8), line = css(0x1B1035, 0.12f),
    pri = Color(0xFF6D28D9), onPri = Color.White, pc = Color(0xFFE9DCFF), onPc = Color(0xFF2A0A6B),
    sec = Color(0xFF0E8F7E), onSec = Color.White, sc = Color(0xFFC2F3EA), onSc = Color(0xFF003A32),
    ter = Color(0xFFFFB020), onTer = Color(0xFF3A1E00), tc = Color(0xFFFFE4B0), onTc = Color(0xFF3A1E00),
    err = Color(0xFFBA1A1A), onErr = Color.White, ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = css(0x120A26, 0.55f), dock = css(0xFFFFFF, 0.97f), bezel = Color(0xFF120A24), onBadge = Color.White,
    bPremiere = Color(0xFF7C3AED), bFinale = Color(0xFFDB2777), bDrop = Color(0xFF0E7490), bNew = Color(0xFF059669),
    bSoon = Color(0xFFD97706), bHooked = Color(0xFFE24E3E), bBehind = Color(0xFF4F46E5), bBinge = Color(0xFF9333EA),
    seq1 = Color(0xFFEDE4FF), seq2 = Color(0xFFD6C4FF), seq3 = Color(0xFFB69CFF), seq4 = Color(0xFF8B5CF6), seq5 = Color(0xFF6D28D9),
)
val UltravioletDark = ReelColors(
    preset = ULTRAVIOLET_DIRECTION, isDark = true,
    bg = Color(0xFF0B0718), surface = Color(0xFF15102B), s2 = Color(0xFF1E173C), s3 = Color(0xFF2A2152),
    ink = Color(0xFFF3EEFF), ink2 = Color(0xFFB9AEDB), outline = Color(0xFF8C80B0), line = css(0xF3EEFF, 0.12f),
    pri = Color(0xFFC4A1FF), onPri = Color(0xFF2A0A6B), pc = Color(0xFF3A1C7A), onPc = Color(0xFFEADDFF),
    sec = Color(0xFF5EEAD4), onSec = Color(0xFF00382F), sc = Color(0xFF0E4B44), onSc = Color(0xFFB5F2E8),
    ter = Color(0xFFFFC857), onTer = Color(0xFF3A2800), tc = Color(0xFF4A3A10), onTc = Color(0xFFFFE7AD),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = css(0x04020C, 0.68f), dock = css(0x15102B, 0.97f), bezel = Color(0xFF04020C), onBadge = Color(0xFF0C0820),
    bPremiere = Color(0xFFD8B4FE), bFinale = Color(0xFFFF8FB3), bDrop = Color(0xFF5CD6F5), bNew = Color(0xFF4CE0A5),
    bSoon = Color(0xFFFFD166), bHooked = Color(0xFFFF9F8A), bBehind = Color(0xFFA5B4FF), bBinge = Color(0xFFCFA8FF),
    seq1 = Color(0xFF241A44), seq2 = Color(0xFF35256A), seq3 = Color(0xFF4D3396), seq4 = Color(0xFF7A54E0), seq5 = Color(0xFFC4A1FF),
)

/** Daylight — cobalt blue, teal and amber on cool white; Sora Bold, rounded 26px corners. */
val DaylightLight = ReelColors(
    preset = DAYLIGHT_DIRECTION, isDark = false,
    bg = Color(0xFFF6F7F9), surface = Color(0xFFFFFFFF), s2 = Color(0xFFEDF0F4), s3 = Color(0xFFDEE3EA),
    ink = Color(0xFF0F172A), ink2 = Color(0xFF475569), outline = Color(0xFF7C899C), line = Color(0x1E0F172A),
    pri = Color(0xFF2563EB), onPri = Color(0xFFFFFFFF), pc = Color(0xFFDBEAFE), onPc = Color(0xFF0B2A6B),
    sec = Color(0xFF0D9488), onSec = Color(0xFFFFFFFF), sc = Color(0xFFCCFBF1), onSc = Color(0xFF003D38),
    ter = Color(0xFFD97706), onTer = Color(0xFF2E1A00), tc = Color(0xFFFEF3C7), onTc = Color(0xFF2E1A00),
    err = Color(0xFFBA1A1A), onErr = Color(0xFFFFFFFF), ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = Color(0x840F172A), dock = Color(0xF7FFFFFF), bezel = Color(0xFF0B1220), onBadge = Color(0xFFFFFFFF),
    bPremiere = Color(0xFF7C3AED), bFinale = Color(0xFFDC2626), bDrop = Color(0xFF0284C7), bNew = Color(0xFF059669),
    bSoon = Color(0xFFD97706), bHooked = Color(0xFFEA580C), bBehind = Color(0xFF4F46E5), bBinge = Color(0xFF9333EA),
    seq1 = Color(0xFFDBEAFE), seq2 = Color(0xFFBFDBFE), seq3 = Color(0xFF93C5FD), seq4 = Color(0xFF60A5FA), seq5 = Color(0xFF2563EB),
)
val DaylightDark = ReelColors(
    preset = DAYLIGHT_DIRECTION, isDark = true,
    bg = Color(0xFF0B1220), surface = Color(0xFF111A2C), s2 = Color(0xFF18233A), s3 = Color(0xFF22304D),
    ink = Color(0xFFF1F5FB), ink2 = Color(0xFFA9B7CC), outline = Color(0xFF7486A0), line = Color(0x1EF1F5FB),
    pri = Color(0xFF7BA7FF), onPri = Color(0xFF08214F), pc = Color(0xFF15346B), onPc = Color(0xFFDBEAFE),
    sec = Color(0xFF5EEAD4), onSec = Color(0xFF00382F), sc = Color(0xFF0F4B45), onSc = Color(0xFFCCFBF1),
    ter = Color(0xFFFBBF24), onTer = Color(0xFF3A2800), tc = Color(0xFF4A3608), onTc = Color(0xFFFEF3C7),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = Color(0xAD04070E), dock = Color(0xF7111A2C), bezel = Color(0xFF04070E), onBadge = Color(0xFF0B1220),
    bPremiere = Color(0xFFC4B5FD), bFinale = Color(0xFFFF8A80), bDrop = Color(0xFF5CD6F5), bNew = Color(0xFF4CE0A5),
    bSoon = Color(0xFFFBBF24), bHooked = Color(0xFFFF9F8A), bBehind = Color(0xFF9BB4FF), bBinge = Color(0xFFC4B5FD),
    seq1 = Color(0xFF12305F), seq2 = Color(0xFF17427F), seq3 = Color(0xFF1E5AA8), seq4 = Color(0xFF3B82F6), seq5 = Color(0xFF7BA7FF),
)
/** Peony — raspberry rose, teal and amber on blush white; Bricolage Grotesque Bold, rounded 28px corners. */
val PeonyLight = ReelColors(
    preset = PEONY_DIRECTION, isDark = false,
    bg = Color(0xFFFFF5F7), surface = Color(0xFFFFFFFF), s2 = Color(0xFFFCE7EC), s3 = Color(0xFFF6D2DC),
    ink = Color(0xFF2B1520), ink2 = Color(0xFF6E4A58), outline = Color(0xFF9C7683), line = Color(0x1E2B1520),
    pri = Color(0xFFD6336C), onPri = Color(0xFFFFFFFF), pc = Color(0xFFFFD9E4), onPc = Color(0xFF4A0720),
    sec = Color(0xFF0E7490), onSec = Color(0xFFFFFFFF), sc = Color(0xFFCFF5FA), onSc = Color(0xFF00323E),
    ter = Color(0xFFB45309), onTer = Color(0xFFFFFFFF), tc = Color(0xFFFFE8C2), onTc = Color(0xFF3A1E00),
    err = Color(0xFFBA1A1A), onErr = Color(0xFFFFFFFF), ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = Color(0x841E0A12), dock = Color(0xF7FFFFFF), bezel = Color(0xFF221019), onBadge = Color(0xFFFFFFFF),
    bPremiere = Color(0xFF7C3AED), bFinale = Color(0xFFD6336C), bDrop = Color(0xFF0E7490), bNew = Color(0xFF059669),
    bSoon = Color(0xFFC25E00), bHooked = Color(0xFFE2462F), bBehind = Color(0xFF4F46E5), bBinge = Color(0xFF9333EA),
    seq1 = Color(0xFFFFE3EB), seq2 = Color(0xFFFFC4D5), seq3 = Color(0xFFFF9FBB), seq4 = Color(0xFFF06994), seq5 = Color(0xFFD6336C),
)
val PeonyDark = ReelColors(
    preset = PEONY_DIRECTION, isDark = true,
    bg = Color(0xFF160D12), surface = Color(0xFF21151C), s2 = Color(0xFF2E1D27), s3 = Color(0xFF3F2936),
    ink = Color(0xFFFCEFF3), ink2 = Color(0xFFD3B7C2), outline = Color(0xFFA38592), line = Color(0x1EFCEFF3),
    pri = Color(0xFFFF7DA8), onPri = Color(0xFF4A0720), pc = Color(0xFF5E1834), onPc = Color(0xFFFFD9E4),
    sec = Color(0xFF5ED9E8), onSec = Color(0xFF00323E), sc = Color(0xFF0E4650), onSc = Color(0xFFCFF5FA),
    ter = Color(0xFFFFC857), onTer = Color(0xFF3A2800), tc = Color(0xFF4A3608), onTc = Color(0xFFFFE7AD),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = Color(0xB2070205), dock = Color(0xF721151C), bezel = Color(0xFF0A0508), onBadge = Color(0xFF160D12),
    bPremiere = Color(0xFFD8B4FE), bFinale = Color(0xFFFF8FA8), bDrop = Color(0xFF5CD6F5), bNew = Color(0xFF4CE0A5),
    bSoon = Color(0xFFFFD166), bHooked = Color(0xFFFF9F8A), bBehind = Color(0xFFA5B4FF), bBinge = Color(0xFFE0A8FF),
    seq1 = Color(0xFF3A1828), seq2 = Color(0xFF5A203A), seq3 = Color(0xFF8A2A4E), seq4 = Color(0xFFC43A6C), seq5 = Color(0xFFFF7DA8),
)
/** Evergreen — forest green, coral and deep teal on soft white; Plus Jakarta Sans ExtraBold, rounded 28px corners. */
val EvergreenLight = ReelColors(
    preset = EVERGREEN_DIRECTION, isDark = false,
    bg = Color(0xFFF3F7F2), surface = Color(0xFFFFFFFF), s2 = Color(0xFFE4EEE5), s3 = Color(0xFFCFDFD1),
    ink = Color(0xFF0F2318), ink2 = Color(0xFF43584C), outline = Color(0xFF72887A), line = Color(0x1E0F2318),
    pri = Color(0xFF166534), onPri = Color(0xFFFFFFFF), pc = Color(0xFFC9F0D4), onPc = Color(0xFF042B12),
    sec = Color(0xFFD9480F), onSec = Color(0xFFFFFFFF), sc = Color(0xFFFFDBCB), onSc = Color(0xFF3E1200),
    ter = Color(0xFF0F766E), onTer = Color(0xFFFFFFFF), tc = Color(0xFFC8F3EE), onTc = Color(0xFF00332E),
    err = Color(0xFFBA1A1A), onErr = Color(0xFFFFFFFF), ec = Color(0xFFFFDAD6), onEc = Color(0xFF410002),
    good = Color(0xFF1B6B3A), gc = Color(0xFFCDEFD6), onGc = Color(0xFF052B13),
    scrim = Color(0x8408160E), dock = Color(0xF7FFFFFF), bezel = Color(0xFF0A1B12), onBadge = Color(0xFFFFFFFF),
    bPremiere = Color(0xFF7C3AED), bFinale = Color(0xFFBE123C), bDrop = Color(0xFF0E7490), bNew = Color(0xFF166534),
    bSoon = Color(0xFFB45309), bHooked = Color(0xFFD9480F), bBehind = Color(0xFF4338CA), bBinge = Color(0xFF6D28D9),
    seq1 = Color(0xFFD7F2E0), seq2 = Color(0xFFAEE5C4), seq3 = Color(0xFF7DD5A6), seq4 = Color(0xFF3FAF78), seq5 = Color(0xFF166534),
)
val EvergreenDark = ReelColors(
    preset = EVERGREEN_DIRECTION, isDark = true,
    bg = Color(0xFF08130D), surface = Color(0xFF0E1D14), s2 = Color(0xFF152A1D), s3 = Color(0xFF1F3A29),
    ink = Color(0xFFEEF8F0), ink2 = Color(0xFFAFC8B8), outline = Color(0xFF7B9786), line = Color(0x1EEEF8F0),
    pri = Color(0xFF5FD08A), onPri = Color(0xFF00351A), pc = Color(0xFF0F4A2A), onPc = Color(0xFFC9F0D4),
    sec = Color(0xFFFF8F6B), onSec = Color(0xFF3E1200), sc = Color(0xFF5A2110), onSc = Color(0xFFFFDBCB),
    ter = Color(0xFF5EEAD4), onTer = Color(0xFF00332E), tc = Color(0xFF0F4A44), onTc = Color(0xFFC8F3EE),
    err = Color(0xFFFFB4AB), onErr = Color(0xFF690005), ec = Color(0xFF93000A), onEc = Color(0xFFFFDAD6),
    good = Color(0xFF7FD99E), gc = Color(0xFF0F3D22), onGc = Color(0xFFA6F0BC),
    scrim = Color(0xB2020704), dock = Color(0xF70E1D14), bezel = Color(0xFF020704), onBadge = Color(0xFF08130D),
    bPremiere = Color(0xFFC4B5FD), bFinale = Color(0xFFFF8A90), bDrop = Color(0xFF5CD6F5), bNew = Color(0xFF4CE0A5),
    bSoon = Color(0xFFFFD166), bHooked = Color(0xFFFF9F8A), bBehind = Color(0xFF9BB4FF), bBinge = Color(0xFFC4B5FD),
    seq1 = Color(0xFF123021), seq2 = Color(0xFF1A4A31), seq3 = Color(0xFF256844), seq4 = Color(0xFF3A9F6B), seq5 = Color(0xFF5FD08A),
)
fun reelColorsFor(direction: Int, dark: Boolean): ReelColors = when (direction) {
    DAYLIGHT_DIRECTION -> if (dark) DaylightDark else DaylightLight
    PEONY_DIRECTION -> if (dark) PeonyDark else PeonyLight
    EVERGREEN_DIRECTION -> if (dark) EvergreenDark else EvergreenLight
    else -> if (dark) UltravioletDark else UltravioletLight
}

/** Resolve the active Reel palette outside composition (widgets, notifications). */
fun reelColorsForContext(context: Context, directionIndex: Int, themeMode: Int): ReelColors {
    val dark = when (themeMode) {
        1 -> true
        2 -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
    return reelColorsFor(directionIndex.coerceIn(ULTRAVIOLET_DIRECTION, LAST_REEL_DIRECTION), dark)
}

/** False when the system "Remove animations" / animator scale is off. */
val LocalReelMotionEnabled = staticCompositionLocalOf { true }

@Composable
fun rememberReelMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
}
val LocalReelColors = staticCompositionLocalOf { UltravioletLight }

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

private val ReelShapeSetUltraviolet = ReelShapeSet(
    card = RoundedCornerShape(28.dp), tile = RoundedCornerShape(20.dp), poster = RoundedCornerShape(20.dp),
    button = RoundedCornerShape(24.dp), buttonSmall = RoundedCornerShape(18.dp), chip = RoundedCornerShape(14.dp),
    field = RoundedCornerShape(16.dp), badge = RoundedCornerShape(8.dp),
    sheet = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), small = RoundedCornerShape(14.dp),
)
private val ReelShapeSetDaylight = ReelShapeSet(
    card = RoundedCornerShape(26.dp), tile = RoundedCornerShape(18.dp), poster = RoundedCornerShape(18.dp),
    button = RoundedCornerShape(22.dp), buttonSmall = RoundedCornerShape(16.dp), chip = RoundedCornerShape(12.dp),
    field = RoundedCornerShape(14.dp), badge = RoundedCornerShape(7.dp),
    sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), small = RoundedCornerShape(12.dp),
)
private val ReelShapeSetPeony = ReelShapeSet(
    card = RoundedCornerShape(28.dp), tile = RoundedCornerShape(20.dp), poster = RoundedCornerShape(20.dp),
    button = RoundedCornerShape(24.dp), buttonSmall = RoundedCornerShape(18.dp), chip = RoundedCornerShape(14.dp),
    field = RoundedCornerShape(16.dp), badge = RoundedCornerShape(8.dp),
    sheet = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), small = RoundedCornerShape(14.dp),
)
private val ReelShapeSetEvergreen = ReelShapeSet(
    card = RoundedCornerShape(28.dp), tile = RoundedCornerShape(20.dp), poster = RoundedCornerShape(20.dp),
    button = RoundedCornerShape(24.dp), buttonSmall = RoundedCornerShape(18.dp), chip = RoundedCornerShape(14.dp),
    field = RoundedCornerShape(16.dp), badge = RoundedCornerShape(8.dp),
    sheet = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), small = RoundedCornerShape(14.dp),
)

private fun reelShapeSetFor(direction: Int): ReelShapeSet = when (direction) {
    DAYLIGHT_DIRECTION -> ReelShapeSetDaylight
    PEONY_DIRECTION -> ReelShapeSetPeony
    EVERGREEN_DIRECTION -> ReelShapeSetEvergreen
    else -> ReelShapeSetUltraviolet
}

val LocalReelShapes = staticCompositionLocalOf { ReelShapeSetUltraviolet }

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

val DmSerifFamily = FontFamily(
    Font(R.font.dm_serif_display_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.dm_serif_display_italic, FontWeight.Normal, FontStyle.Italic),
)

val OutfitFamily = FontFamily(
    Font(R.font.outfit_semibold, FontWeight.W600),
    Font(R.font.outfit_bold, FontWeight.W700),
)

val PlexMonoFamily = FontFamily(
    Font(R.font.ibm_plex_mono_medium, FontWeight.W500),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.W600),
)

val ArchivoFamily = FontFamily(
    Font(R.font.archivo_extrabold, FontWeight.ExtraBold),
)

val BigShouldersFamily = FontFamily(
    Font(R.font.big_shoulders_display_extrabold, FontWeight.ExtraBold),
)

val SoraFamily = FontFamily(
    Font(R.font.sora_semibold, FontWeight.SemiBold),
    Font(R.font.sora_bold, FontWeight.Bold),
)

val BricolageFamily = FontFamily(
    Font(R.font.bricolage_grotesque_semibold, FontWeight.SemiBold),
    Font(R.font.bricolage_grotesque_bold, FontWeight.Bold),
)

val PlusJakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

private val tightLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** The display face for a direction, usable outside the composition (e.g. previews). */
fun reelDisplayStyle(direction: Int, size: Float, italic: Boolean = false): TextStyle = when (direction) {
    DAYLIGHT_DIRECTION -> TextStyle(
        fontFamily = SoraFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.04f).sp,
        letterSpacing = (-0.03f * size).sp,
        lineHeightStyle = tightLine,
    )
    PEONY_DIRECTION -> TextStyle(
        fontFamily = BricolageFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.02f).sp,
        letterSpacing = (-0.03f * size).sp,
        lineHeightStyle = tightLine,
    )
    EVERGREEN_DIRECTION -> TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.ExtraBold,
        fontStyle = FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.04f).sp,
        letterSpacing = (-0.03f * size).sp,
        lineHeightStyle = tightLine,
    )
    else -> TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Normal,
        fontSize = size.sp,
        lineHeight = (size * 1.02f).sp,
        letterSpacing = (-0.035f * size).sp,
        lineHeightStyle = tightLine,
    )
}

object ReelType {
    /** Big display face — page titles, detail names, hero figures: Space Grotesk on Ultraviolet, Sora on Daylight, Bricolage on Peony, Plus Jakarta on Evergreen. */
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

    /** Standard metadata line (counts, chips, captions) — minimum 10sp for legibility. */
    fun meta(weight: FontWeight = FontWeight.W600): TextStyle = mono(10f, weight)

    /** Smallest allowed label (badges, dense counters) — never below 9.5sp. */
    fun micro(weight: FontWeight = FontWeight.W500): TextStyle = mono(9.5f, weight)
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
 * @param directionIndex 0 = Ultraviolet, 1 = Daylight, 2 = Peony, 3 = Evergreen.
 */
@Composable
fun ReelTheme(themeMode: Int, directionIndex: Int = ULTRAVIOLET_DIRECTION, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        1 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }
    val direction = directionIndex.coerceIn(ULTRAVIOLET_DIRECTION, LAST_REEL_DIRECTION)
    val colors = reelColorsFor(direction, dark)
    val shapes = reelShapeSetFor(direction)
    val scheme = colors.toScheme()
    val motionEnabled = rememberReelMotionEnabled()
    CompositionLocalProvider(
        LocalReelColors provides colors,
        LocalReelShapes provides shapes,
        LocalReelMotionEnabled provides motionEnabled,
    ) {
        val typography = Typography(
            bodyLarge = ReelType.body(15f),
            bodyMedium = ReelType.body(14f),
            bodySmall = ReelType.body(12f),
            titleLarge = ReelType.display(26f),
            titleMedium = ReelType.body(15f, FontWeight.W600),
            labelLarge = ReelType.body(14f, FontWeight.W700),
            labelMedium = ReelType.mono(11f, FontWeight.W600),
            labelSmall = ReelType.meta(),
        )
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
