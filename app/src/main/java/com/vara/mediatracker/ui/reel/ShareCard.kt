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

    private fun parseHex(hex: String?): Int? {
        val raw = hex?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val withHash = if (raw.startsWith("#")) raw else "#$raw"
        return runCatching { Color.parseColor(withHash) }.getOrNull()
    }

    private fun contrastOn(color: Int): Int =
        if (ColorUtils.calculateLuminance(color) > 0.48) 0xFF1B1509.toInt() else 0xFFFFF7EC.toInt()

    private fun deriveSecondary(primary: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(primary, hsl)
        hsl[0] = (hsl[0] + 150f) % 360f
        hsl[1] = hsl[1].coerceIn(0.45f, 0.75f)
        hsl[2] = hsl[2].coerceIn(0.55f, 0.78f)
        return ColorUtils.HSLToColor(hsl)
    }

    /** Most vibrant average colour of a poster, used when the Mac palette is missing. */
    private fun colourFromPoster(bitmap: Bitmap?): Int? {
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

object ShareCardRenderer {

    fun render(context: Context, data: ShareCardData, palette: ShareCardPalette, style: ShareCardStyle, poster: Bitmap?): Bitmap =
        when (style) {
            ShareCardStyle.Poster -> renderPoster(context, data, palette, poster)
            ShareCardStyle.Ticket -> renderTicket(context, data, palette, poster)
        }

    // ------------------------------------------------------------------ fonts

    private fun displayTypeface(context: Context, preset: Int, italic: Boolean = false): Typeface {
        val res = when (preset) {
            VELVET_DIRECTION -> if (italic) R.font.dm_serif_display_italic else R.font.dm_serif_display_regular
            FESTIVAL_DIRECTION -> R.font.outfit_bold
            NEON_DIRECTION, PROJECTION_DIRECTION, NOIR_DIRECTION -> R.font.space_grotesk_bold
            else -> if (italic) R.font.instrument_serif_italic else R.font.instrument_serif_regular
        }
        return ResourcesCompat.getFont(context, res) ?: Typeface.SERIF
    }

    private fun sansMedium(context: Context, bold: Boolean = false): Typeface =
        ResourcesCompat.getFont(context, if (bold) R.font.ibm_plex_sans_bold else R.font.ibm_plex_sans_semibold)
            ?: Typeface.SANS_SERIF

    private fun mono(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.ibm_plex_mono_semibold) ?: Typeface.MONOSPACE

    // ------------------------------------------------------------------ A · Sticker poster (4:5, 1080×1350)

    private fun renderPoster(context: Context, data: ShareCardData, p: ShareCardPalette, poster: Bitmap?): Bitmap {
        val w = 1080f
        val h = 1350f
        val s = w / 340f
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(p.pc)

        // Halftone dots.
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(p.posterText, 0.16f) }
        var dy = 14f
        while (dy < h) {
            var dx = 14f
            while (dx < w) {
                canvas.drawCircle(dx, dy, 3.3f, dot)
                dx += 38f
            }
            dy += 38f
        }

        // Decorative blob and star.
        canvas.drawCircle((340 - 70 + 110) * s, (-80 + 110) * s, 110f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.sc })
        val display = displayTypeface(context, p.preset)
        val monoFace = mono(context)
        val sans = sansMedium(context)
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT
            textSize = 42f * s
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        canvas.rotate(12f, 302f * s, 34f * s)
        starPaint.color = p.posterText
        canvas.drawText("★", 304f * s, 40f * s, starPaint)
        starPaint.color = p.pri
        canvas.drawText("★", 300f * s, 34f * s, starPaint)
        canvas.restore()

        // Tilted poster with hard ink shadow.
        val pw = 172f * s
        val ph = 258f * s
        val posterCx = (30f * s) + pw / 2f
        val posterCy = (36f * s) + ph / 2f
        canvas.save()
        canvas.rotate(-5f, posterCx, posterCy)
        val shadowRect = RectF(posterCx - pw / 2f + 9f * s, posterCy - ph / 2f + 9f * s, posterCx + pw / 2f + 9f * s, posterCy + ph / 2f + 9f * s)
        canvas.drawRoundRect(shadowRect, 16f * s, 16f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.posterText })
        val posterRect = RectF(posterCx - pw / 2f, posterCy - ph / 2f, posterCx + pw / 2f, posterCy + ph / 2f)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(posterRect, 14f * s, 14f * s, Path.Direction.CW) })
        if (poster != null) drawCenterCrop(canvas, poster, posterRect)
        else canvas.drawRect(posterRect, Paint().apply { color = p.posterText })
        canvas.restore()
        canvas.drawRoundRect(posterRect, 14f * s, 14f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f * s
            color = p.posterText
        })
        canvas.restore()

        // Stickers.
        drawSticker(
            canvas, stateLabel(data.state).uppercase(Locale.US),
            leftPx = 20f * s, topPx = 18f * s, angle = -7f, scale = s,
            bg = p.pri, fg = p.onPri, border = p.posterText, shadow = p.posterText, typeface = monoFace,
        )
        data.episodeTag?.let { tag ->
            val text = tag
            val paint = stickerPaint(monoFace, 10.5f, s)
            val width = paint.measureText(text) + 22f * s + 4f * s
            drawSticker(
                canvas, text,
                leftPx = (340f - 22f) * s - width, topPx = 214f * s, angle = 6f, scale = s,
                bg = p.posterText, fg = p.pc, border = p.posterText, shadow = p.posterText, typeface = monoFace,
            )
        }
        // Emoji disc.
        val emojiCx = (340f - 26f - 31f) * s
        val emojiCy = (258f + 31f) * s
        canvas.save()
        canvas.rotate(10f, emojiCx, emojiCy)
        val er = 31f * s
        canvas.drawCircle(emojiCx + 4f * s, emojiCy + 4f * s, er, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.posterText })
        canvas.drawCircle(emojiCx, emojiCy, er, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.surface })
        canvas.drawCircle(emojiCx, emojiCy, er, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * s
            color = p.posterText
        })
        val emoji = textPaint(Typeface.DEFAULT, 34f * s, p.posterText, 0f).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(tasteEmoji(data.taste), emojiCx, emojiCy + 12f * s, emoji)
        canvas.restore()

        // Oversized title: one line when it fits, otherwise two lines max.
        val titleMaxW = w - 36f * s
        val titleBottom = h - 80f * s
        val bigTitle = textPaint(display, 66f * s, p.posterText, -0.01f)
        if (bigTitle.measureText(data.title) <= titleMaxW) {
            canvas.drawText(data.title, 20f * s, titleBottom - bigTitle.fontMetrics.descent, bigTitle)
        } else {
            val twoLine = textPaint(display, 56f * s, p.posterText, -0.01f)
            val layout = leftLayout(data.title, twoLine, titleMaxW.toInt(), 2)
            canvas.save()
            canvas.translate(20f * s, titleBottom - layout.height)
            layout.draw(canvas)
            canvas.restore()
        }

        // Sub line.
        val sub = listOfNotNull(
            data.network?.uppercase(Locale.US),
            data.year,
            data.genres.take(2).joinToString(" / ") { it.uppercase(Locale.US) }.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        val subPaint = textPaint(monoFace, 9.5f * s, withAlpha(p.onPc, 0.78f), 0.08f)
        canvas.drawText(sub, 24f * s, h - 44f * s - subPaint.fontMetrics.descent, subPaint)

        // Foot: brand + count.
        val footTile = 22f * s
        val footTop = h - 12f * s - footTile
        val tileRect = RectF(22f * s, footTop, 22f * s + footTile, footTop + footTile)
        canvas.drawRoundRect(tileRect, 7f * s, 7f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.ter })
        drawFilmGlyph(canvas, tileRect, p.onTer)
        val brandPaint = textPaint(monoFace, 10f * s, p.posterText, 0.14f)
        canvas.drawText("MEDIATRACKER", tileRect.right + 7f * s, footTop + footTile * 0.68f, brandPaint)
        val countPaint = textPaint(monoFace, 9.5f * s, withAlpha(p.onPc, 0.8f), 0.1f).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(data.countLabel, w - 20f * s, footTop + footTile * 0.68f, countPaint)

        return bitmap
    }

    // ------------------------------------------------------------------ B · Marquee ticket (9:16, 1080×1920)

    private fun renderTicket(context: Context, data: ShareCardData, p: ShareCardPalette, poster: Bitmap?): Bitmap {
        val w = 1080f
        val h = 1920f
        val s = w / 250f
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgText = p.ticketText

        // Rounded ink card.
        val card = RectF(0f, 0f, w, h)
        canvas.drawRoundRect(card, 22f * s, 22f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.ticketBg })

        val display = displayTypeface(context, p.preset)
        val displayItalic = displayTypeface(context, p.preset, italic = true)
        val monoFace = mono(context)

        // Header row.
        val pad = 16f * s
        val tile = 22f * s
        val tileRect = RectF(pad, pad, pad + tile, pad + tile)
        canvas.drawRoundRect(tileRect, 7f * s, 7f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.ter })
        drawFilmGlyph(canvas, tileRect, p.onTer)
        val brandPaint = textPaint(monoFace, 10f * s, bgText, 0.14f)
        canvas.drawText("MEDIATRACKER", tileRect.right + 7f * s, pad + tile * 0.68f, brandPaint)
        val yearText = data.year ?: ""
        if (yearText.isNotEmpty()) {
            val yearPaint = textPaint(monoFace, 10f * s, withAlpha(bgText, 0.8f), 0.06f)
            val yw = yearPaint.measureText(yearText) + 18f * s
            val chip = RectF(w - pad - yw, pad, w - pad, pad + 26f * s)
            canvas.drawRoundRect(chip, 13f * s, 13f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * s
                color = withAlpha(bgText, 0.55f)
            })
            canvas.drawText(yearText, chip.left + 9f * s, chip.top + 18f * s, yearPaint)
        }

        // Arched poster.
        val archW = 126f * s
        val archH = 158f * s
        val archLeft = (w - archW) / 2f
        val archTop = 50f * s
        val archRect = RectF(archLeft, archTop, archLeft + archW, archTop + archH)
        val radii = floatArrayOf(64f * s, 64f * s, 64f * s, 64f * s, 16f * s, 16f * s, 16f * s, 16f * s)
        val archPath = Path().apply { addRoundRect(archRect, radii, Path.Direction.CW) }
        // Soft ring glow.
        val outer = RectF(archRect).apply { inset(-6f * s, -6f * s) }
        canvas.drawPath(Path().apply {
            addRoundRect(outer, floatArrayOf(70f * s, 70f * s, 70f * s, 70f * s, 22f * s, 22f * s, 22f * s, 22f * s), Path.Direction.CW)
        }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(p.pri, 0.22f) })
        canvas.drawPath(archPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgText })
        canvas.save()
        canvas.clipPath(archPath)
        if (poster != null) drawCenterCrop(canvas, poster, archRect)
        canvas.restore()
        canvas.drawPath(archPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * s
            color = p.pri
        })

        // Title: at most two lines — "Name: Part" puts the part in italic on line two,
        // anything else wraps to two centred lines, shrinking a little if it must.
        var y = archTop + archH + 10f * s
        val titleMaxW = w - 110f * s
        val colonSplit = data.title.split(": ", limit = 2)
        if (colonSplit.size == 2) {
            val line1 = colonSplit[0] + ":"
            val line2 = colonSplit[1]
            var titleSize = 31f * s
            fun tooWide(size: Float): Boolean {
                val probe = textPaint(display, size, bgText, -0.01f)
                return probe.measureText(line1) > titleMaxW || probe.measureText(line2) > titleMaxW
            }
            while (tooWide(titleSize) && titleSize > 20f * s) titleSize -= 1.5f * s
            val titlePaint = textPaint(display, titleSize, bgText, -0.01f).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(line1, w / 2f, y + titlePaint.fontMetrics.ascent * -1f, titlePaint)
            y += titleSize * 0.92f
            val italicPaint = textPaint(displayItalic, titleSize, p.pri, -0.01f).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText(line2, w / 2f, y + italicPaint.fontMetrics.ascent * -1f, italicPaint)
            y += titleSize * 0.92f
        } else {
            var titleSize = 31f * s
            var layout: StaticLayout
            while (true) {
                layout = centredLayout(data.title, textPaint(display, titleSize, bgText, -0.01f), titleMaxW.toInt(), 2)
                val truncated = layout.lineCount > 0 && layout.getEllipsisCount(layout.lineCount - 1) > 0
                if (!truncated || titleSize <= 20f * s) break
                titleSize -= 1.5f * s
            }
            canvas.save()
            canvas.translate((w - titleMaxW) / 2f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height
        }

        // Meta line.
        y += 6f * s
        val metaPaint = textPaint(monoFace, 8.5f * s, withAlpha(bgText, 0.72f), 0.1f).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(data.ticketMeta, w / 2f, y + metaPaint.fontMetrics.ascent * -1f, metaPaint)
        y += 15f * s

        // Created by / Directed by + top cast.
        val credits = data.credits.take(2)
        if (credits.isNotEmpty()) {
            val label = data.creditLabel.uppercase(Locale.US)
            val labelPaint = textPaint(monoFace, 7.5f * s, withAlpha(bgText, 0.92f), 0.08f)
            val namePaint = textPaint(sansMedium(context, bold = true), 9f * s, withAlpha(bgText, 0.95f), 0f)
            val nameText = credits.joinToString(", ")
            val labelW = labelPaint.measureText(label) + 14f * s
            val chipH = 15f * s
            val nameW = minOf(namePaint.measureText(nameText), w - 2f * pad - labelW - 8f * s)
            val total = labelW + 6f * s + nameW
            var cx = (w - total) / 2f
            val chip = RectF(cx, y, cx + labelW, y + chipH)
            canvas.drawRoundRect(chip, chipH / 2f, chipH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(p.pri, 0.2f) })
            canvas.drawRoundRect(chip, chipH / 2f, chipH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.4f * s
                color = withAlpha(p.pri, 0.55f)
            })
            canvas.drawText(label, chip.left + 7f * s, chip.centerY() - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint)
            cx = chip.right + 6f * s
            canvas.save()
            canvas.clipRect(cx, y, cx + nameW + 2f * s, y + chipH)
            canvas.drawText(nameText, cx, y + chipH * 0.72f, namePaint)
            canvas.restore()
            y += chipH + 5f * s
        }
        if (data.castNames.isNotEmpty()) {
            val castPaint = textPaint(sansMedium(context), 8.5f * s, withAlpha(bgText, 0.8f), 0f)
            val layout = centredLayout(data.castNames.take(3).joinToString(", "), castPaint, (w - 96f * s).toInt(), 2)
            canvas.save()
            canvas.translate(48f * s, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 4f * s
        }

        // Sticker row.
        y += 7f * s
        val stickers = buildList {
            add(Triple(stateLabel(data.state).uppercase(Locale.US), p.pri, p.onPri))
            if (data.taste.isNotBlank() && !data.taste.equals("None", ignoreCase = true)) {
                add(Triple("${tasteEmoji(data.taste)} ${data.taste.uppercase(Locale.US)}", p.tc, p.onTc))
            }
            data.genres.firstOrNull()?.let { add(Triple(it.uppercase(Locale.US), Color.TRANSPARENT, withAlpha(bgText, 0.75f))) }
        }
        val stickerPaint = textPaint(monoFace, 8f * s, bgText, 0.08f)
        val widths = stickers.map { stickerPaint.measureText(it.first) + 16f * s }
        val gap = 5f * s
        var sx = (w - (widths.sum() + gap * (stickers.size - 1))) / 2f
        val sh = 20f * s
        stickers.forEachIndexed { i, (text, bg, fg) ->
            val rect = RectF(sx, y, sx + widths[i], y + sh)
            if (bg == Color.TRANSPARENT) {
                canvas.drawRoundRect(rect, sh / 2f, sh / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f * s
                    color = withAlpha(bgText, 0.45f)
                })
            } else {
                canvas.drawRoundRect(rect, sh / 2f, sh / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            }
            val tp = textPaint(monoFace, 8f * s, fg, 0.08f)
            canvas.drawText(text, rect.left + 8f * s, rect.centerY() + 3f * s, tp)
            sx += widths[i] + gap
        }

        // Tear-off: perforation, notches, admit block and barcode.
        val bottomInner = h - 12f * s
        val barcodeH = 34f * s
        val admitBig = textPaint(displayItalic, 22f * s, bgText, -0.01f)
        val smallPaint = textPaint(monoFace, 7f * s, withAlpha(bgText, 0.65f), 0.12f)
        val admitBlockH = 22f * s + 3f * s + 7f * s + 4f * s
        val tearH = maxOf(barcodeH, admitBlockH)
        val tearTop = bottomInner - tearH
        val perfY = tearTop - 10f * s

        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * s
            color = withAlpha(bgText, 0.4f)
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f * s, 4f * s), 0f)
        }
        canvas.drawLine(pad, perfY, w - pad, perfY, dashPaint)
        val notchR = 10f * s
        val notchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.bg }
        canvas.drawCircle(0f, perfY, notchR, notchPaint)
        canvas.drawCircle(w, perfY, notchR, notchPaint)

        // Admit one.
        val centerY = tearTop + tearH / 2f
        val admitTop = centerY - admitBlockH / 2f
        canvas.drawText("Admit one", pad, admitTop + 22f * s * 0.8f, admitBig)
        canvas.drawText(data.admitSmall, pad, admitTop + 22f * s + 3f * s + 7f * s, smallPaint)

        // Barcode.
        val barGap = 2f * s
        val bars = 26
        var bx = w - pad
        val barSpecs = buildList {
            for (i in 1..bars) {
                val wMul = when {
                    i % 5 == 0 -> 1f
                    i % 3 == 0 -> 4f
                    else -> 2f
                }
                val alpha = if (i % 4 == 0) 0.5f else 0.88f
                add(wMul to alpha)
            }
        }.reversed()
        barSpecs.forEach { (wMul, alpha) ->
            val bw = wMul * s
            bx -= bw
            canvas.drawRect(bx, bottomInner - barcodeH, bx + bw, bottomInner, Paint().apply { color = withAlpha(bgText, alpha) })
            bx -= barGap
        }

        return bitmap
    }

    // ------------------------------------------------------------------ drawing helpers

    private fun stickerPaint(typeface: Typeface, sizeSp: Float, scale: Float): TextPaint =
        textPaint(typeface, sizeSp * scale, Color.WHITE, 0.1f)

    /** A chunky rotated pill sticker: ink border, hard offset shadow, mono label. */
    private fun drawSticker(
        canvas: Canvas,
        text: String,
        leftPx: Float,
        topPx: Float,
        angle: Float,
        scale: Float,
        bg: Int,
        fg: Int,
        border: Int,
        shadow: Int,
        typeface: Typeface,
        fontSize: Float = 10.5f,
    ) {
        val paint = textPaint(typeface, fontSize * scale, fg, 0.1f)
        val padX = 11f * scale
        val padY = 6f * scale
        val borderW = 2f * scale
        val textW = paint.measureText(text)
        val fm = paint.fontMetrics
        val textH = fm.descent - fm.ascent
        val w = textW + padX * 2f
        val h = textH + padY * 2f
        val cx = leftPx + w / 2f
        val cy = topPx + h / 2f
        val rect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
        canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.translate(cx, cy)
        canvas.drawRoundRect(RectF(rect).apply { offset(3f * scale, 3f * scale) }, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shadow })
        canvas.drawRoundRect(rect, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
        canvas.drawRoundRect(rect, h / 2f, h / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderW
            color = border
        })
        canvas.drawText(text, -textW / 2f, -(fm.ascent + fm.descent) / 2f, paint)
        canvas.restore()
    }

    private fun centredLayout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()

    private fun leftLayout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()

    private fun textPaint(typeface: Typeface, size: Float, color: Int, letterSpacing: Float): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = size
            this.color = color
            this.letterSpacing = letterSpacing
        }

    private fun drawPill(canvas: Canvas, rect: RectF, fill: Int, stroke: Int) {
        val r = rect.height() / 2f
        canvas.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill })
        canvas.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = stroke
        })
    }

    private fun drawFilmGlyph(canvas: Canvas, tile: RectF, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = tile.width() * 0.075f
            this.color = color
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val cx = tile.centerX()
        val cy = tile.centerY()
        val half = tile.width() * 0.31f
        val rect = RectF(cx - half, cy - half * 0.82f, cx + half, cy + half * 0.82f)
        canvas.drawRoundRect(rect, half * 0.22f, half * 0.22f, p)
        val left = cx - half * 0.38f
        val right = cx + half * 0.38f
        canvas.drawLine(left, rect.top, left, rect.bottom, p)
        canvas.drawLine(right, rect.top, right, rect.bottom, p)
        listOf(rect.top + rect.height() / 3f, rect.top + rect.height() * 2f / 3f).forEach { lineY ->
            canvas.drawLine(rect.left, lineY, left, lineY, p)
            canvas.drawLine(right, lineY, rect.right, lineY, p)
        }
    }

    private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val srcAspect = bw / bh
        val dstAspect = dst.width() / dst.height()
        var sx = 0f; var sy = 0f; var sw = bw; var sh = bh
        if (srcAspect > dstAspect) {
            sw = bh * dstAspect
            sx = (bw - sw) / 2f
        } else {
            sh = bw / dstAspect
            sy = (bh - sh) / 2f
        }
        canvas.drawBitmap(
            bitmap,
            android.graphics.Rect(sx.toInt(), sy.toInt(), (sx + sw).toInt(), (sy + sh).toInt()),
            dst,
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }
}

object ShareCardFiles {

    fun save(context: Context, data: ShareCardData, style: ShareCardStyle, bitmap: Bitmap): Uri {
        val dir = File(context.cacheDir, "share-cards").apply { mkdirs() }
        val file = File(dir, "share_${data.itemId.filter { it.isLetterOrDigit() || it == '_' }}_${style.baseName}.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun shareImageIntent(context: Context, uri: Uri, title: String): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$title · tracked with MediaTracker")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share ${title}")
    }

    fun isInstagramInstalled(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo("com.instagram.android", 0) }.isSuccess

    /**
     * Instagram's "Sharing to Stories" intent (com.instagram.share.ADD_TO_STORY). Works when
     * Instagram is installed; Meta may additionally require the app to be registered with them.
     */
    fun instagramStoryIntent(context: Context, uri: Uri, backgroundHex: String): Intent? {
        if (!isInstagramInstalled(context)) return null
        return Intent("com.instagram.share.ADD_TO_STORY").apply {
            setPackage("com.instagram.android")
            type = "image/png"
            putExtra("com.instagram.sharedSticker.backgroundImage", uri)
            putExtra("com.instagram.sharedSticker.backgroundTopColor", backgroundHex)
            putExtra("com.instagram.sharedSticker.backgroundBottomColor", backgroundHex)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun downloadBitmap(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            URL(url).openConnection().apply {
                connectTimeout = 8000
                readTimeout = 8000
            }.getInputStream().use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    fun hex(color: Int): String = String.format(Locale.US, "#%06X", 0xFFFFFF and color)

    /** File name for Save PNG: the title, the card style and the moment it was saved. */
    fun fileName(data: ShareCardData, style: ShareCardStyle): String {
        val safeTitle = data.title
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(60)
            .ifBlank { "MediaTracker" }
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(java.util.Date())
        return "${safeTitle}_${style.baseName}_$stamp.png"
    }
}

/** Preview + style selector + share / save actions for the title card. */
@Composable
fun ShareCardSheet(
    data: ShareCardData,
    palette: ShareCardPalette,
    themePrimaryHex: String?,
    themeSecondaryHex: String?,
    themeMutedHex: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = Reel.colors
    var style by remember(data.itemId) { mutableStateOf(ShareCardStyle.Poster) }
    var bitmap by remember(data.itemId) { mutableStateOf<Bitmap?>(null) }
    var uri by remember(data.itemId) { mutableStateOf<Uri?>(null) }
    var failed by remember(data.itemId) { mutableStateOf(false) }
    var activePalette by remember(data.itemId) { mutableStateOf(palette) }

    fun renderCard(targetStyle: ShareCardStyle) {
        failed = false
        bitmap = null
        uri = null
    }

    LaunchedEffect(data.itemId, style) {
        renderCard(style)
        val result = runCatching {
            val poster = withContext(Dispatchers.IO) { ShareCardFiles.downloadBitmap(data.posterUrl) }
            val cardPalette = withContext(Dispatchers.Default) {
                ShareCardPalettes.fromPoster(themePrimaryHex, themeSecondaryHex, themeMutedHex, poster, palette)
            }
            val rendered = withContext(Dispatchers.Default) {
                ShareCardRenderer.render(context, data, cardPalette, style, poster)
            }
            val saved = withContext(Dispatchers.IO) { ShareCardFiles.save(context, data, style, rendered) }
            Triple(rendered, saved, cardPalette)
        }
        result.onSuccess { (bm, savedUri, cardPalette) ->
            activePalette = cardPalette
            bitmap = bm
            uri = savedUri
        }.onFailure { failed = true }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { target: Uri? ->
        val bm = bitmap
        if (target != null && bm != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(target)?.use { stream ->
                    bm.compress(Bitmap.CompressFormat.PNG, 100, stream)
                } ?: error("no stream")
            }.isSuccess
            AppToast.show(if (ok) "Saved PNG" else "Couldn't save the PNG")
        }
    }

    ReelSheet(onDismiss = onDismiss, title = "Share card", subtitle = data.title) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ReelSegmented(
                options = ShareCardStyle.entries.map { it.label },
                selected = ShareCardStyle.entries.indexOf(style),
                onSelect = { style = ShareCardStyle.entries[it] },
                modifier = Modifier.fillMaxWidth(),
            )
            val bm = bitmap
            if (bm != null) {
                Image(
                    bitmap = bm.asImageBitmap(),
                    contentDescription = "Share card for ${data.title}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(360.dp)
                        .aspectRatio(style.aspect)
                        .clip(RoundedCornerShape(20.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .height(360.dp)
                        .aspectRatio(style.aspect)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.s2),
                    contentAlignment = Alignment.Center,
                ) {
                    if (failed) {
                        Text("Couldn't build the card", style = ReelType.body(13f), color = c.ink2)
                    } else {
                        ReelSpinner()
                    }
                }
            }
            val savedUri = uri
            if (savedUri != null) {
                val baseHex = ShareCardFiles.hex(if (style == ShareCardStyle.Poster) activePalette.pc else activePalette.ticketBg)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReelButton(
                        "Share",
                        onClick = {
                            runCatching {
                                context.startActivity(ShareCardFiles.shareImageIntent(context, savedUri, data.title))
                            }
                        },
                        icon = Icons.Outlined.Share,
                        modifier = Modifier.weight(1f),
                    )
                    ReelButton(
                        "Save PNG",
                        onClick = {
                            saveLauncher.launch(ShareCardFiles.fileName(data, style))
                        },
                        style = ReelButtonStyle.Soft,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (ShareCardFiles.isInstagramInstalled(context)) {
                    ReelButton(
                        "Instagram Stories",
                        onClick = {
                            val story = ShareCardFiles.instagramStoryIntent(context, savedUri, baseHex)
                            if (story != null) {
                                runCatching { context.startActivity(story) }
                                    .onFailure {
                                        runCatching {
                                            context.startActivity(ShareCardFiles.shareImageIntent(context, savedUri, data.title))
                                        }
                                    }
                            }
                        },
                        style = ReelButtonStyle.Tonal,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    "Save PNG writes the full-resolution card wherever you choose. Instagram Stories only works directly if Instagram is installed and accepts the story intent — otherwise use Share and pick Instagram, or save the PNG first.",
                    style = ReelType.body(11f),
                    color = c.ink2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
