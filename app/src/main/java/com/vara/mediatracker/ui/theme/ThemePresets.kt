package com.vara.mediatracker.ui.theme

import androidx.compose.ui.graphics.Color

data class ThemePreset(
    val name: String,
    val accentHex: String,
    val darkBGHex: String,
    val darkSurfaceHex: String,
    val primaryColor: Color,
    val onPrimaryColor: Color,
    val primaryContainerColor: Color,
    val onPrimaryContainerColor: Color,
    val backgroundColor: Color,
    val surfaceColor: Color,
    val surfaceContainerHighColor: Color,
    val surfaceContainerHighestColor: Color,
    // M3E tonal additions (prototype token set).
    val secondaryContainerColor: Color,
    val onSecondaryContainerColor: Color,
    val surfaceContainerColor: Color,
    val outlineColor: Color,
    val onSurfaceColor: Color,
    val onSurfaceVariantColor: Color
) {
    /** The vivid identity colour, for swatches/previews (not the tonal primary). */
    val accentColor: Color
        get() = runCatching { Color(android.graphics.Color.parseColor(accentHex)) }
            .getOrDefault(primaryColor)
}

object ThemePresets {
    val presets = listOf(
        // 0: Mac (Native Azure) — remapped to the prototype's "electric blue" tonal set.
        ThemePreset(
            name = "Mac",
            accentHex = "#0A84FF",
            darkBGHex = "#111418",
            darkSurfaceHex = "#16191E",
            primaryColor = Color(0xFFA1C9FF),
            onPrimaryColor = Color(0xFF00325B),
            primaryContainerColor = Color(0xFF004880),
            onPrimaryContainerColor = Color(0xFFD2E4FF),
            backgroundColor = Color(0xFF111418),
            surfaceColor = Color(0xFF16191E),
            surfaceContainerHighColor = Color(0xFF24272C),
            surfaceContainerHighestColor = Color(0xFF2F3237),
            secondaryContainerColor = Color(0xFF39465A),
            onSecondaryContainerColor = Color(0xFFD8E3F8),
            surfaceContainerColor = Color(0xFF191C21),
            outlineColor = Color(0xFF8C9199),
            onSurfaceColor = Color(0xFFE2E2E7),
            onSurfaceVariantColor = Color(0xFFC2C7CF)
        ),
        // 1: Trippy (Cyan / Teal)
        ThemePreset(
            name = "Trippy",
            accentHex = "#3E9DB0",
            darkBGHex = "#0E1416",
            darkSurfaceHex = "#131A1C",
            primaryColor = Color(0xFF8EDBE8),
            onPrimaryColor = Color(0xFF00363F),
            primaryContainerColor = Color(0xFF004E5C),
            onPrimaryContainerColor = Color(0xFFB0ECF5),
            backgroundColor = Color(0xFF0E1416),
            surfaceColor = Color(0xFF131A1C),
            surfaceContainerHighColor = Color(0xFF20282B),
            surfaceContainerHighestColor = Color(0xFF2A3336),
            secondaryContainerColor = Color(0xFF2F4A50),
            onSecondaryContainerColor = Color(0xFFCFE9EE),
            surfaceContainerColor = Color(0xFF161D1F),
            outlineColor = Color(0xFF869396),
            onSurfaceColor = Color(0xFFDEE4E6),
            onSurfaceVariantColor = Color(0xFFBCC7CA)
        ),
        // 2: Chill (Nordic Emerald) — the prototype's "emerald" set.
        ThemePreset(
            name = "Chill",
            accentHex = "#67A06B",
            darkBGHex = "#101513",
            darkSurfaceHex = "#151B18",
            primaryColor = Color(0xFF6DDFB8),
            onPrimaryColor = Color(0xFF003828),
            primaryContainerColor = Color(0xFF00513B),
            onPrimaryContainerColor = Color(0xFF8BFCD4),
            backgroundColor = Color(0xFF101513),
            surfaceColor = Color(0xFF151B18),
            surfaceContainerHighColor = Color(0xFF262D29),
            surfaceContainerHighestColor = Color(0xFF313833),
            secondaryContainerColor = Color(0xFF334B41),
            onSecondaryContainerColor = Color(0xFFBDECD8),
            surfaceContainerColor = Color(0xFF1C221E),
            outlineColor = Color(0xFF89938D),
            onSurfaceColor = Color(0xFFE0E3DF),
            onSurfaceVariantColor = Color(0xFFBFC9C2)
        ),
        // 3: Epic (Violet / Royal Purple)
        ThemePreset(
            name = "Epic",
            accentHex = "#8C66A8",
            darkBGHex = "#141217",
            darkSurfaceHex = "#1A171D",
            primaryColor = Color(0xFFDCB8F4),
            onPrimaryColor = Color(0xFF3D1E4E),
            primaryContainerColor = Color(0xFF553567),
            onPrimaryContainerColor = Color(0xFFF0D7FF),
            backgroundColor = Color(0xFF141217),
            surfaceColor = Color(0xFF1A171D),
            surfaceContainerHighColor = Color(0xFF2A252D),
            surfaceContainerHighestColor = Color(0xFF352F38),
            secondaryContainerColor = Color(0xFF46324D),
            onSecondaryContainerColor = Color(0xFFEED7F3),
            surfaceContainerColor = Color(0xFF1F1B22),
            outlineColor = Color(0xFF948E9B),
            onSurfaceColor = Color(0xFFE6DFE8),
            onSurfaceVariantColor = Color(0xFFCBC2CD)
        ),
        // 4: Emotional (Rose) — the prototype's "plum" set.
        ThemePreset(
            name = "Emotional",
            accentHex = "#D06A93",
            darkBGHex = "#161217",
            darkSurfaceHex = "#1C171B",
            primaryColor = Color(0xFFF4B8D4),
            onPrimaryColor = Color(0xFF4E1E38),
            primaryContainerColor = Color(0xFF67355A),
            onPrimaryContainerColor = Color(0xFFFFD7EE),
            backgroundColor = Color(0xFF161217),
            surfaceColor = Color(0xFF1C171B),
            surfaceContainerHighColor = Color(0xFF2C252B),
            surfaceContainerHighestColor = Color(0xFF372F36),
            secondaryContainerColor = Color(0xFF4B3245),
            onSecondaryContainerColor = Color(0xFFFFD7EE),
            surfaceContainerColor = Color(0xFF211B20),
            outlineColor = Color(0xFF9B8E97),
            onSurfaceColor = Color(0xFFEBDFE7),
            onSurfaceVariantColor = Color(0xFFCFC2CA)
        ),
        // 5: Sunset (Amber) — the prototype's "amber sunset" set.
        ThemePreset(
            name = "Sunset",
            accentHex = "#E07A48",
            darkBGHex = "#17120E",
            darkSurfaceHex = "#1D1713",
            primaryColor = Color(0xFFFFB77C),
            onPrimaryColor = Color(0xFF4C2700),
            primaryContainerColor = Color(0xFF6C3A00),
            onPrimaryContainerColor = Color(0xFFFFDDBA),
            backgroundColor = Color(0xFF17120E),
            surfaceColor = Color(0xFF1D1713),
            surfaceContainerHighColor = Color(0xFF2E2620),
            surfaceContainerHighestColor = Color(0xFF39302B),
            secondaryContainerColor = Color(0xFF564233),
            onSecondaryContainerColor = Color(0xFFFBDECD),
            surfaceContainerColor = Color(0xFF231C17),
            outlineColor = Color(0xFF9F8D83),
            onSurfaceColor = Color(0xFFEDE0D9),
            onSurfaceVariantColor = Color(0xFFD4C3B9)
        )
    )

    fun getPreset(index: Int): ThemePreset = presets.getOrElse(index) { presets[0] }
}
