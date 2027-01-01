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
