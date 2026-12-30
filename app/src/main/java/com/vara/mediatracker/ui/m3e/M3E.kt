package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vara.mediatracker.ui.theme.LocalSemanticColors

/**
 * The one design vocabulary for this app.
 *
 * ## The rule
 *
 * Screens are built from Material 3 Expressive components plus the Material theme subsystems
 * (colour scheme, shape scale, type scale, motion scheme) — nothing else. In particular:
 *
 *  * no Material 2 widgets;
 *  * no raw colour, shape, type or spacing literals outside this package. If a screen needs a
 *    value, it belongs here, not inline;
 *  * composition is expected — a poster grid, calendar or spotlight has no Material component and
 *    is built *from* Material primitives. Composing is fine; inventing a parallel style is not.
 *
 * ## Selective expression
 *
 * Material's own guidance is that expressive shape, colour, motion and type are for the moments
 * that matter, used sparingly — "not using too many expressive tactics at the same time" — with
 * one or two hero moments in a product, not one per screen. So a screen should read as calm
 * Material with a deliberate accent, never as everything turned up.
 *
 * ## The logic boundary
 *
 * A UI rebuild may not touch `data/`, `util/`, `di/`, `MediaTrackerApp`, `SyncScheduler` or the
 * workers. Behaviour is preserved by construction that way, and the unit tests keep guarding it.
 *
 * ## Sanctioned exceptions
 *
 * These have no Material component and stay as composition, built from Material primitives:
 * poster cards and the library grid, the Home spotlight pager, the month calendar grid, the live
 * countdown, the wordmark, the skeleton shimmer, the two-action swipe row (Material's
 * `SwipeToDismissBox` only dismisses), the floating nav's haptic behaviour, the toast host, and
 * the monospace metadata style plus the asymmetric "tension" shapes — both deliberate accents
 * that Material's shape tactic explicitly endorses.
 */

/**
 * The page rhythm.
 *
 * One scale, used everywhere, so "spacious" is a property of the app rather than of whoever wrote
 * the screen last. `page` is the horizontal margin; the reference density is one short card per
 * row with generous air around it.
 */
object M3ESpacing {
    /** The smallest step: a gap inside a line of text or between an icon and its edge. */
    val micro = 4.dp

    /**
     * Horizontal margin from the screen edge.
     *
     * Resolved from the window size class: 16dp on compact windows, 24dp from medium up, as the
     * Material layout guidance prescribes. Read through [LocalPageMargin], which the shell
     * provides from the real window width.
     */
    val page: Dp
        @Composable
        @ReadOnlyComposable
        get() = LocalPageMargin.current

    /** Vertical space above the first element and below the last. */
    val pageVertical = 24.dp

    /** Space between the panes of a two-pane layout. */
    val paneGap = 24.dp

    /**
     * Maximum width of a single-column reading surface (settings, history, search, rows).
     *
     * Material asks for a readable measure on large windows; 640dp keeps a body-text line well
     * inside the 40–60 character range instead of stretching rows across the whole window.
     */
    val readableWidth = 640.dp

    /**
     * Maximum width for a single pane of mixed content — rails, home feed, calendar — where a
     * reading-column cap would waste the room a grid can use.
     */
    val contentMaxWidth = 1000.dp

    /**
     * Fallback trailing space at the end of a scroll, for the frame before the shell has measured
     * the real one — see [LocalNavClearance].
     *
     * The bar sits above the system bar, so the room a list must leave depends on that bar's height,
     * which is not knowable from here. This is a gesture-navigation estimate and nothing should rely
     * on it.
     */
    val bottomInset = 112.dp

    /** Space between two cards in a list. */
    val cardGap = 16.dp

    /** Space between two labelled sections. */
    val sectionGap = 32.dp

    /** Space between rows inside one card. */
    val rowGap = 12.dp

    /** Space between a leading icon and its text. */
    val inlineGap = 12.dp

    /** Space between small adjacent things: chips, badges, icon buttons. */
    val tightGap = 8.dp

    /** Minimum height of a tappable row. */
    val rowMinHeight = 56.dp

    /** The air the floating bar keeps above the system bar. Part of [LocalNavClearance]. */
    val navGap = 24.dp
}

/**
 * The room a scrolling list must leave at its foot, so the floating navigation bar does not sit on
 * the last row.
 *
 * A `CompositionLocal` rather than a constant, because the answer is not constant. The bar is
 * `navigationBarsPadding()` plus its own height plus a gap, and the inset underneath is what varies:
 * roughly 24dp under gesture navigation, roughly 48dp with three buttons. A fixed number is right on
 * one of them and leaves the last row under the bar on the other — which is the bug this replaced.
 *
 * The shell measures the bar and provides the result. [M3ESpacing.bottomInset] stands in for the
 * first frame, before there is anything to measure.
 */
val LocalNavClearance = compositionLocalOf { M3ESpacing.bottomInset }

/**
 * Where the poster that opened the current detail was, so the detail's poster can start there and
 * grow into place.
 *
 * Carries the title's id as well as its rectangle, because the rectangle is only meaningful for the
 * title it came from. Details are also opened from places with no poster — a related title, a search
 * result — and without the id those would animate in from wherever the last poster happened to be,
 * which is worse than not animating at all.
 *
 * The alternative is a shared-element transition, which does this properly and needs the outgoing
 * screen to stay composed through the animation. The shell composes one screen at a time on purpose,
 * so this carries the geometry across the gap instead of the view itself.
 */
class HeroOrigin {
    var itemId: String? = null
    var rect: Rect? = null

    fun record(id: String, bounds: Rect) {
        itemId = id
        rect = bounds
    }
}

val LocalHeroOrigin = compositionLocalOf { HeroOrigin() }

/**
 * How long a detail takes to arrive: the sheet rising, and the poster travelling into it.
 *
 * One number for both, because they are one motion. Tuned apart they read as two things happening at
 * once — which is exactly what a 1000ms poster against a 180ms screen fade looked like.
 */
const val M3E_DETAIL_ARRIVAL_MILLIS = 200

/**
 * Type roles, read through the theme so a single change to `AppTypography` moves the whole app.
 *
 * Exposed as functions because a `@Composable` getter cannot be a plain `val` here.
 */
object M3EType {
    /** A screen's own title: the editorial heading at the top of a tab. */
    @Composable
    fun screenTitle(): TextStyle = MaterialTheme.typography.displayLarge

    /**
     * A root title for a screen that opens with controls rather than a hero.
     *
     * Library, Calendar and Settings lead with a control panel, so a display-size
     * heading pushed the thing the screen exists for below the fold. Home and the
     * other browse-first surfaces keep the editorial [screenTitle].
     */
    @Composable
    fun denseScreenTitle(): TextStyle = MaterialTheme.typography.headlineMedium

    /** A section heading inside a screen: "In Progress", "Up Next For You". */
    @Composable
    fun sectionTitle(): TextStyle = MaterialTheme.typography.headlineSmall

    /** The primary line of a row or card. */
    @Composable
    fun rowTitle(): TextStyle = MaterialTheme.typography.bodyLarge

    /**
     * A row title that has to hold its own — over artwork, or against a supporting line that shares
     * its size. The weight lives here rather than at twenty call sites, where it was re-stated (and
     * sometimes contradicted) instead of asked for.
     */
    @Composable
    fun rowTitleStrong(): TextStyle =
        MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)

    /** The supporting line of a row or card. */
    @Composable
    fun rowSupporting(): TextStyle = MaterialTheme.typography.bodyMedium


    /** Larger, bolder primary title for list rows (name first, metadata second). */
    @Composable
    fun listTitle(): TextStyle =
        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)

    /** Smaller metadata line under a [listTitle] in list views. */
    @Composable
    fun listSupporting(): TextStyle = MaterialTheme.typography.bodySmall

    /**
     * The label above a grouped list: "Appearance", "Notifications".
     *
     * Sentence case rather than the mono eyebrow used on a screen header — a group label names a
     * region of the page, and the accent colour is already doing the separating. It is deliberately
     * the smallest thing on the screen: a section heading that competes with the rows it heads
     * gets read before the choice it is supposed to introduce.
     */
    @Composable
    fun groupLabel(): TextStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp
    )

    /** A large number: a stat, a count, a runtime. */
    @Composable
    fun metric(): TextStyle = MaterialTheme.typography.headlineMedium

    /** Button and chip labels. */
    @Composable
    fun action(): TextStyle = MaterialTheme.typography.labelLarge
}

/**
 * Shape roles.
 *
 * Cards and containers take the theme's scale rather than a literal, so the shape token that
 * Material derives its component shapes from is the same one the screens use.
 */
object M3EShape {
    /** A standard card or list container. */
    @Composable
    fun card() = MaterialTheme.shapes.large

    /** A hero or feature container. */
    @Composable
    fun hero() = MaterialTheme.shapes.extraLarge

    /** A chip, pill or small badge. */
    @Composable
    fun chip() = MaterialTheme.shapes.small

    /**
     * A grouped list: several rows stacked inside one container.
     *
     * Smaller than [card] on purpose. A card is one object on a page; a group is a section of a
     * longer page, and at the card radius the corners read as four separate cards that happen to
     * touch. Medium is the scale's "container of rows" step.
     */
    @Composable
    fun group() = MaterialTheme.shapes.medium

    /** A sheet or edge-attached surface — round on top. */
    @Composable
    fun sheet() = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
}

/**
 * Colour roles.
 *
 * Named for the job rather than the palette slot, so emphasis is a decision the design system
 * makes once and screens inherit. Accent and surface tones come from the theme; the semantic
 * tones come from the app's semantic palette.
 */
object M3EColor {
    /** The page behind everything. */
    @Composable
    fun page() = MaterialTheme.colorScheme.background

    /** A card sitting on the page — tonal, not outlined. */
    @Composable
    fun card() = MaterialTheme.colorScheme.surfaceContainerHigh

    /** The emphasised container: the one thing on a screen that should be noticed. */
    @Composable
    fun emphasis() = MaterialTheme.colorScheme.primaryContainer

    /** Content on the emphasised container. */
    @Composable
    fun onEmphasis() = MaterialTheme.colorScheme.onPrimaryContainer

    /** Primary text. */
    @Composable
    fun text() = MaterialTheme.colorScheme.onSurface

    /** Supporting text and inactive icons. */
    @Composable
    fun textMuted() = MaterialTheme.colorScheme.onSurfaceVariant

    /** The app's accent, for fills, borders and icons — never for body text. */
    @Composable
    fun accent() = MaterialTheme.colorScheme.primary

    /**
     * The accent as *text*, which is a different colour from the accent as a fill.
     *
     * `primary` is the raw accent the palette chose, and several of those palettes are bright
     * enough that the value fails WCAG AA as text: the blue accent on a light page measures about
     * 3.3:1, where 4.5:1 is required below 18sp. Fills and borders are fine with it, because the
     * contrast rule is about reading.
     *
     * Darkened here rather than in every palette: the palettes are the user's choice, and a
     * hand-picked text variant per palette is one more thing to keep in step. On a dark page the
     * accent already clears AA, so it is returned untouched.
     */
    @Composable
    fun accentText(background: Color = MaterialTheme.colorScheme.background): Color = readableTextColor(
        color = MaterialTheme.colorScheme.primary,
        background = background
    )

    /** Attention without alarm. */
    @Composable
    fun warning() = LocalSemanticColors.current.warning

    /** A completed or positive value. */
    @Composable
    fun positive() = LocalSemanticColors.current.success

    /** Text and icons drawn on artwork, where the theme's surface roles mean nothing. */
    val onArtwork: Color get() = Color.White

    /** The shadow that makes [onArtwork] legible on a poster of any brightness. */
    val artworkScrim: Color get() = Color.Black

    /** Fixed dark ink for a brand mark on a white plate, independent of light/dark theme. */
    val logoInk: Color get() = Color(0xFF15171C)
}

/** WCAG relative-luminance contrast ratio for two opaque colours. */
internal fun contrastRatio(foreground: Color, background: Color): Float {
    val first = foreground.luminance().toDouble()
    val second = background.luminance().toDouble()
    val lighter = maxOf(first, second)
    val darker = minOf(first, second)
    return ((lighter + 0.05) / (darker + 0.05)).toFloat()
}

/**
 * Keeps a semantic colour while moving it just far enough toward the page's contrasting pole to
 * clear AA for normal text. A fixed blend cannot work for every user-selected palette.
 */
internal fun readableTextColor(
    color: Color,
    background: Color,
    minimumContrast: Float = 4.5f
): Color {
    if (contrastRatio(color, background) >= minimumContrast) return color
    val pole = if (background.luminance() > 0.5f) Color.Black else Color.White
    repeat(20) { step ->
        val amount = (step + 1) / 20f
        val candidate = lerp(color, pole, amount)
        if (contrastRatio(candidate, background) >= minimumContrast) return candidate
    }
    return pole
}

/**
 * Black or white for a filled component, chosen from the *composited* fill rather than the raw
 * accent. Heatmap fills are translucent, so their own luminance alone describes a colour that is
 * never actually drawn.
 */
internal fun contentColorForFill(fill: Color, backdrop: Color): Color {
    val composited = compositeColorOver(fill, backdrop)
    return if (contrastRatio(Color.Black, composited) >= contrastRatio(Color.White, composited)) {
        Color.Black
    } else {
        Color.White
    }
}

/** Source-over alpha compositing in sRGB, matching how the translucent fill is painted. */
internal fun compositeColorOver(foreground: Color, backdrop: Color): Color = Color(
    red = foreground.red * foreground.alpha + backdrop.red * (1f - foreground.alpha),
    green = foreground.green * foreground.alpha + backdrop.green * (1f - foreground.alpha),
    blue = foreground.blue * foreground.alpha + backdrop.blue * (1f - foreground.alpha),
    alpha = 1f
)
