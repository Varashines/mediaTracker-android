package com.vara.mediatracker.ui.reel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.core.content.res.ResourcesCompat
import com.vara.mediatracker.R
import com.vara.mediatracker.ui.common.AppToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.Locale

/** Everything the share cards draw, gathered by the detail screen. */
data class ShareCardData(
    val itemId: String,
    val title: String,
    val isTv: Boolean,
    val network: String?,
    val year: String?,
    val seasons: Int,
    val episodes: Int,
    val creditLabel: String,
    val credits: List<String>,
    val castNames: List<String>,
    val genres: List<String>,
    val taste: String,
    val state: String,
    val episodeTag: String?,
    val countLabel: String,
    val ticketMeta: String,
    val admitSmall: String,
    val accentColor: Int,
    val secondaryColor: Int,
    val posterUrl: String?,
)

enum class ShareCardStyle(val label: String, val aspect: Float, val baseName: String) {
    Poster("Sticker poster", 4f / 5f, "poster"),
    Ticket("Ticket · 9:16", 9f / 16f, "ticket"),
}

/** The active Reel direction's colours, as Android ints, for the canvas card renderer. */
data class ShareCardPalette(
    val preset: Int,
    val bg: Int,
    val surface: Int,
    val s2: Int,
    val s3: Int,
    val ink: Int,
    val ink2: Int,
    val pri: Int,
    val onPri: Int,
    val pc: Int,
    val onPc: Int,
    val sc: Int,
    val onSc: Int,
    val ter: Int,
    val onTer: Int,
    val tc: Int,
    val onTc: Int,
    val posterText: Int,
    val ticketBg: Int,
    val ticketText: Int,
)

fun ReelColors.toSharePalette(): ShareCardPalette = ShareCardPalette(
    preset = preset,
    bg = bg.toArgb(),
    surface = surface.toArgb(),
    s2 = s2.toArgb(),
    s3 = s3.toArgb(),
    ink = ink.toArgb(),
    ink2 = ink2.toArgb(),
    pri = pri.toArgb(),
    onPri = onPri.toArgb(),
    pc = pc.toArgb(),
    onPc = onPc.toArgb(),
    sc = sc.toArgb(),
    onSc = onSc.toArgb(),
    ter = ter.toArgb(),
    onTer = onTer.toArgb(),
    tc = tc.toArgb(),
    onTc = onTc.toArgb(),
    posterText = ink.toArgb(),
    ticketBg = ink.toArgb(),
    ticketText = bg.toArgb(),
)


/**
 * Poster-driven palette: the share cards take their colours from the title's extracted poster
 * palette (themeColorHex / themeSecondaryColorHex / themeMutedColorHex, synced from the Mac) and
 * fall back to a vibrant colour sampled from the poster image, then to the app theme only when
 * neither exists.
 */
object ShareCardPalettes {

    fun fromPoster(
        primaryHex: String?,
        secondaryHex: String?,
        mutedHex: String?,
        poster: Bitmap?,
        fallback: ShareCardPalette,
    ): ShareCardPalette {
        val primary = parseHex(primaryHex) ?: colourFromPoster(poster) ?: return fallback
        val secondary = parseHex(secondaryHex) ?: parseHex(mutedHex) ?: deriveSecondary(primary)
        val muted = parseHex(mutedHex) ?: ColorUtils.blendARGB(secondary, primary, 0.45f)
        return build(primary, secondary, muted, fallback.preset)
    }

    private fun build(primary: Int, secondary: Int, muted: Int, preset: Int): ShareCardPalette {
        val deep = ColorUtils.blendARGB(primary, 0xFF100D16.toInt(), 0.74f)
            .let { if (ColorUtils.calculateLuminance(it) > 0.16f) it else 0xFF100D16.toInt() }
        val lightText = ColorUtils.blendARGB(primary, 0xFFFFF8EC.toInt(), 0.86f)
        val paper = 0xFFFFFBF2.toInt()
        val posterText = contrastOn(primary)
        val secondarySoft = ColorUtils.blendARGB(secondary, 0xFFFFFFFF.toInt(), 0.18f)
        return ShareCardPalette(
            preset = preset,
            bg = lightText,
            surface = paper,
            s2 = ColorUtils.blendARGB(primary, paper, 0.72f),
            s3 = ColorUtils.blendARGB(primary, paper, 0.5f),
            ink = deep,
            ink2 = ColorUtils.blendARGB(deep, lightText, 0.65f),
            pri = secondary,
            onPri = contrastOn(secondary),
            pc = primary,
            onPc = posterText,
            sc = secondarySoft,
            onSc = contrastOn(secondarySoft),
            ter = muted,
            onTer = contrastOn(muted),
            tc = secondary,
            onTc = contrastOn(secondary),
            posterText = posterText,
            ticketBg = deep,
            ticketText = lightText,
        )
    }

    internal fun parseHex(hex: String?): Int? {
        val raw = hex?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val withHash = if (raw.startsWith("#")) raw else "#$raw"
        return runCatching { Color.parseColor(withHash) }.getOrNull()
    }

    internal fun contrastOn(color: Int): Int =
        if (ColorUtils.calculateLuminance(color) > 0.48) 0xFF1B1509.toInt() else 0xFFFFF7EC.toInt()

    internal fun deriveSecondary(primary: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(primary, hsl)
        hsl[0] = (hsl[0] + 150f) % 360f
        hsl[1] = hsl[1].coerceIn(0.45f, 0.75f)
        hsl[2] = hsl[2].coerceIn(0.55f, 0.78f)
        return ColorUtils.HSLToColor(hsl)
    }

    /** Most vibrant average colour of a poster, used when the Mac palette is missing. */
    internal fun colourFromPoster(bitmap: Bitmap?): Int? {
        if (bitmap == null) return null
        val stepX = (bitmap.width / 28).coerceAtLeast(1)
        val stepY = (bitmap.height / 40).coerceAtLeast(1)
        val hsl = FloatArray(3)
        var weightSum = 0f
        var hueX = 0f
        var hueY = 0f
        var satSum = 0f
        var lightSum = 0f
        var count = 0
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val color = bitmap.getPixel(x, y)
                ColorUtils.colorToHSL(color, hsl)
                val lightness = hsl[2]
                val saturation = hsl[1]
                if (lightness in 0.14f..0.9f && saturation > 0.2f) {
                    val w = saturation
                    val rad = Math.toRadians(hsl[0].toDouble())
                    hueX += (Math.cos(rad) * w).toFloat()
                    hueY += (Math.sin(rad) * w).toFloat()
                    satSum += saturation * w
                    lightSum += lightness * w
                    weightSum += w
                    count++
                }
                x += stepX
            }
            y += stepY
        }
        if (count == 0 || weightSum <= 0f) return null
        val hue = ((Math.toDegrees(Math.atan2(hueY.toDouble(), hueX.toDouble())) + 360.0) % 360.0).toFloat()
        val out = floatArrayOf(
            hue,
            (satSum / weightSum).coerceIn(0.55f, 0.9f),
            (lightSum / weightSum).coerceIn(0.38f, 0.62f),
        )
        return ColorUtils.HSLToColor(out)
    }
}
