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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.vara.mediatracker.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.Locale

/** Everything the share card draws, gathered by the detail screen. */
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
    val accentColor: Int,
    val secondaryColor: Int,
    val posterUrl: String?,
)

/**
 * The title share card, equivalent of the Mac's `MediaShareCardView`: a 4:7 portrait card
 * tinted by the poster's extracted theme colours, with the brand header, poster, title,
 * creator, cast, genres and the taste reaction. Drawn straight onto a Canvas so the exact
 * image can be saved and shared without a composable render pass.
 */
object ShareCardRenderer {

    private const val W = 1080
    private const val H = 1890

    fun render(context: Context, data: ShareCardData, poster: Bitmap?): Bitmap {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = W.toFloat()
        val h = H.toFloat()
        val accent = data.accentColor
        val secondary = data.secondaryColor

        // Background: deep base, accent washes, soft shape, bottom shade.
        canvas.drawColor(Color.rgb(13, 12, 18))
        val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(withAlpha(accent, 0.46f), withAlpha(accent, 0.0f), withAlpha(secondary, 0.30f)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, wash)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.86f, 0f, w * 1.05f,
                intArrayOf(withAlpha(accent, 0.26f), withAlpha(accent, 0f)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, glow)
        canvas.drawCircle(w * 0.86f, h * 0.40f, w * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(secondary, 0.16f)
        })
        canvas.drawRect(0f, h * 0.62f, w, h, Paint().apply {
            shader = LinearGradient(
                0f, h * 0.62f, 0f, h,
                intArrayOf(0x00000000, 0x45000000.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        })

        // Border.
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(withAlpha(accent, 0.85f), 0x66FFFFFF, withAlpha(secondary, 0.65f), 0x26FFFFFF),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(RectF(5f, 5f, w - 5f, h - 5f), 46f, 46f, border)

        // Fonts.
        val serif = ResourcesCompat.getFont(context, R.font.instrument_serif_regular) ?: Typeface.SERIF
        val sansMedium = ResourcesCompat.getFont(context, R.font.ibm_plex_sans_medium) ?: Typeface.SANS_SERIF
        val sansSemi = ResourcesCompat.getFont(context, R.font.ibm_plex_sans_semibold) ?: Typeface.SANS_SERIF
        val sansBold = ResourcesCompat.getFont(context, R.font.ibm_plex_sans_bold) ?: Typeface.SANS_SERIF
        val mono = ResourcesCompat.getFont(context, R.font.ibm_plex_mono_semibold) ?: Typeface.MONOSPACE

        // Header: brand tile + wordmark on the left, network / year chips on the right.
        val headerTop = 76f
        val tile = RectF(72f, headerTop, 144f, headerTop + 72f)
        canvas.drawRoundRect(tile, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB3261E.toInt() })
        drawFilmGlyph(canvas, tile)
        val brand = textPaint(mono, 27f, Color.WHITE, 0.18f)
        canvas.drawText("MEDIATRACKER", 166f, headerTop + 48f, brand)

        var chipRight = w - 72f
        val chipPaint = textPaint(mono, 22f, 0xF2FFFFFF.toInt(), 0.04f)
        val rightChips = buildList {
            if (data.isTv) data.network?.let { add(it.uppercase(Locale.US)) }
            data.year?.let { add(it) }
        }
        rightChips.asReversed().forEach { label ->
            val width = chipPaint.measureText(label) + 44f
            val rect = RectF(chipRight - width, headerTop + 14f, chipRight, headerTop + 60f)
            drawPill(canvas, rect, withAlpha(accent, 0.35f), withAlpha(accent, 0.7f))
            canvas.drawText(label, rect.left + 22f, rect.top + 31f, chipPaint)
            chipRight = rect.left - 14f
        }

        // Poster with glow and soft border.
        val posterW = 648f
        val posterH = 972f
        val posterLeft = (w - posterW) / 2f
        val posterTop = 204f
        val posterRect = RectF(posterLeft, posterTop, posterLeft + posterW, posterTop + posterH)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, 0.9f)
            setShadowLayer(90f, 0f, 34f, withAlpha(accent, 0.55f))
        }
        canvas.drawRoundRect(posterRect, 52f, 52f, shadow)
        canvas.save()
        val clip = Path().apply { addRoundRect(posterRect, 52f, 52f, Path.Direction.CW) }
        canvas.clipPath(clip)
        if (poster != null) {
            drawCenterCrop(canvas, poster, posterRect)
        } else {
            canvas.drawRect(posterRect, Paint().apply { color = withAlpha(accent, 0.22f) })
        }
        canvas.restore()
        val posterBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                posterLeft, posterTop, posterLeft + posterW, posterTop + posterH,
                intArrayOf(0x66FFFFFF, withAlpha(accent, 0.4f), 0x33FFFFFF),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(posterRect, 52f, 52f, posterBorder)

        // TV side labels, rotated like the Mac card.
        if (data.isTv) {
            val sidePaint = textPaint(mono, 25f, withAlpha(Color.WHITE, 0.75f), 0.12f)
            val midY = posterTop + posterH / 2f
            if (data.seasons > 0) {
                canvas.save()
                canvas.rotate(-90f, 104f, midY)
                val label = "${data.seasons} ${if (data.seasons == 1) "SEASON" else "SEASONS"}"
                canvas.drawText(label, 104f - sidePaint.measureText(label) / 2f, midY + 9f, sidePaint)
                canvas.restore()
            }
            if (data.episodes > 0) {
                canvas.save()
                canvas.rotate(90f, w - 104f, midY)
                val label = "${data.episodes} ${if (data.episodes == 1) "EPISODE" else "EPISODES"}"
                canvas.drawText(label, w - 104f - sidePaint.measureText(label) / 2f, midY + 9f, sidePaint)
                canvas.restore()
            }
        }

        // Title, wrapped and centred.
        var y = posterTop + posterH + 66f
        val titleSize = if (data.title.length > 24) 66f else 82f
        val titlePaint = textPaint(serif, titleSize, Color.WHITE, -0.01f)
        val titleLayout = centredLayout(data.title, titlePaint, (w - 140f).toInt(), 2)
        canvas.save()
        canvas.translate(70f, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 28f

        // Creator / director row.
        val creditNames = data.credits.take(2)
        if (creditNames.isNotEmpty()) {
            val label = data.creditLabel.uppercase(Locale.US)
            val labelPaint = textPaint(mono, 21f, 0xF2FFFFFF.toInt(), 0.1f)
            val namePaint = textPaint(sansSemi, 29f, 0xF2FFFFFF.toInt(), 0f)
            val labelW = labelPaint.measureText(label) + 40f
            val nameText = creditNames.joinToString(", ")
            val nameW = minOf(namePaint.measureText(nameText), w - 300f)
            val total = labelW + 18f + nameW
            var x = (w - total) / 2f
            val pill = RectF(x, y, x + labelW, y + 46f)
            drawPill(canvas, pill, withAlpha(brighten(accent), 0.22f), withAlpha(brighten(accent), 0.6f))
            canvas.drawText(label, pill.left + 20f, pill.top + 31f, labelPaint)
            x = pill.right + 18f
            canvas.save()
            canvas.clipRect(x, y, x + nameW + 4f, y + 60f)
            canvas.drawText(nameText, x, y + 33f, namePaint)
            canvas.restore()
            y += 74f
        }

        // Cast names.
        if (data.castNames.isNotEmpty()) {
            val castPaint = textPaint(sansMedium, 30f, withAlpha(Color.WHITE, 0.8f), 0f)
            val layout = centredLayout(data.castNames.take(3).joinToString(", "), castPaint, (w - 150f).toInt(), 2)
            canvas.save()
            canvas.translate(75f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 30f
        }

        // Genre chips.
        if (data.genres.isNotEmpty()) {
            val genrePaint = textPaint(mono, 21f, withAlpha(Color.WHITE, 0.86f), 0.06f)
            val labels = data.genres.take(3).map { it.uppercase(Locale.US) }
            val widths = labels.map { genrePaint.measureText(it) + 36f }
            val gap = 14f
            var x = (w - (widths.sum() + gap * (labels.size - 1))) / 2f
            labels.forEachIndexed { i, text ->
                val rect = RectF(x, y, x + widths[i], y + 42f)
                drawPill(canvas, rect, 0x14FFFFFF, 0x33FFFFFF)
                canvas.drawText(text, rect.left + 18f, rect.top + 29f, genrePaint)
                x = rect.right + gap
            }
            y += 66f
        }

        // Taste and status pills pinned near the foot.
        val pills = buildList {
            if (data.taste.isNotBlank() && !data.taste.equals("None", ignoreCase = true)) {
                add(Triple("${tasteEmoji(data.taste)} ${data.taste.uppercase(Locale.US)}", 0xFFFFDAD3.toInt(), 0xFF410400.toInt()))
            }
            add(Triple(stateLabel(data.state).uppercase(Locale.US), 0x24FFFFFF, Color.WHITE))
        }
        val footPaint = textPaint(sansBold, 24f, Color.WHITE, 0.08f)
        val footWidths = pills.map { footPaint.measureText(it.first) + 52f }
        val footGap = 18f
        var fx = (w - (footWidths.sum() + footGap * (pills.size - 1))) / 2f
        val footY = h - 148f
        pills.forEachIndexed { i, (text, bg, fg) ->
            val rect = RectF(fx, footY, fx + footWidths[i], footY + 62f)
            drawPill(canvas, rect, bg, withAlpha(fg, 0.35f))
            val paint = textPaint(footPaint.typeface, 24f, fg, 0.08f)
            canvas.drawText(text, rect.left + 26f, rect.top + 40f, paint)
            fx = rect.right + footGap
        }

        // Wordmark foot.
        val footBrand = textPaint(mono, 20f, withAlpha(Color.WHITE, 0.5f), 0.16f)
        val footText = "TRACKED WITH MEDIATRACKER"
        canvas.drawText(footText, (w - footBrand.measureText(footText)) / 2f, h - 70f, footBrand)

        return bitmap
    }

    private fun textPaint(typeface: Typeface, size: Float, color: Int, letterSpacing: Float): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = size
            this.color = color
            this.letterSpacing = letterSpacing
        }

    private fun centredLayout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
        return builder.build()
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

    private fun drawFilmGlyph(canvas: Canvas, tile: RectF) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val cx = tile.centerX()
        val cy = tile.centerY()
        val half = 21f
        val rect = RectF(cx - half, cy - half * 0.82f, cx + half, cy + half * 0.82f)
        canvas.drawRoundRect(rect, 5f, 5f, p)
        val left = cx - 8f
        val right = cx + 8f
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

    private fun brighten(color: Int): Int {
        val r = ((color shr 16 and 0xFF) + 70).coerceAtMost(255)
        val g = ((color shr 8 and 0xFF) + 70).coerceAtMost(255)
        val b = ((color and 0xFF) + 70).coerceAtMost(255)
        return Color.rgb(r, g, b)
    }
}

object ShareCardFiles {

    fun save(context: Context, data: ShareCardData, bitmap: Bitmap): Uri {
        val dir = File(context.cacheDir, "share-cards").apply { mkdirs() }
        val file = File(dir, "share_${data.itemId.filter { it.isLetterOrDigit() || it == '_' }}.png")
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
     * Instagram's "Sharing to Stories" intent (com.instagram.share.ADD_TO_STORY). It works when
     * Instagram is installed; Meta may additionally require the app ID registered with them for
     * production shipping. Falls back to the normal share sheet when Instagram is missing.
     */
    fun instagramStoryIntent(context: Context, uri: Uri): Intent? {
        if (!isInstagramInstalled(context)) return null
        return Intent("com.instagram.share.ADD_TO_STORY").apply {
            setPackage("com.instagram.android")
            type = "image/png"
            putExtra("com.instagram.sharedSticker.backgroundImage", uri)
            putExtra("com.instagram.sharedSticker.backgroundTopColor", "#0D0C12")
            putExtra("com.instagram.sharedSticker.backgroundBottomColor", "#0D0C12")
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
}

/** Preview + share actions for the title card. */
@Composable
fun ShareCardSheet(
    data: ShareCardData,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = Reel.colors
    var bitmap by remember(data.itemId) { mutableStateOf<Bitmap?>(null) }
    var uri by remember(data.itemId) { mutableStateOf<Uri?>(null) }
    var failed by remember(data.itemId) { mutableStateOf(false) }

    LaunchedEffect(data.itemId) {
        val result = runCatching {
            val poster = withContext(Dispatchers.IO) { ShareCardFiles.downloadBitmap(data.posterUrl) }
            val rendered = withContext(Dispatchers.Default) { ShareCardRenderer.render(context, data, poster) }
            val saved = withContext(Dispatchers.IO) { ShareCardFiles.save(context, data, rendered) }
            rendered to saved
        }
        result.onSuccess { (bm, savedUri) ->
            bitmap = bm
            uri = savedUri
        }.onFailure { failed = true }
    }

    ReelSheet(onDismiss = onDismiss, title = "Share card", subtitle = data.title) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val bm = bitmap
            if (bm != null) {
                Image(
                    bitmap = bm.asImageBitmap(),
                    contentDescription = "Share card for ${data.title}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(420.dp)
                        .aspectRatio(4f / 7f)
                        .clip(RoundedCornerShape(22.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .height(420.dp)
                        .aspectRatio(4f / 7f)
                        .clip(RoundedCornerShape(22.dp))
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
                    if (ShareCardFiles.isInstagramInstalled(context)) {
                        ReelButton(
                            "Instagram Stories",
                            onClick = {
                                val story = ShareCardFiles.instagramStoryIntent(context, savedUri)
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
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    if (ShareCardFiles.isInstagramInstalled(context)) {
                        "Instagram Stories opens with the card as a full-screen background. If Instagram declines the direct intent, use Share and pick Instagram."
                    } else {
                        "Saves a 1080 × 1890 PNG to your share sheet."
                    },
                    style = ReelType.body(11f),
                    color = c.ink2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
