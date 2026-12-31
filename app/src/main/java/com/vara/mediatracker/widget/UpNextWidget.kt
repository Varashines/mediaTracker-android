package com.vara.mediatracker.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.vara.mediatracker.EXTRA_OPEN_MEDIA
import com.vara.mediatracker.MainActivity

/**
 * The one widget: what is up next, with a poster.
 *
 * The poster is a local file written by [UpNextWidgetUpdater]. Glance cannot load a remote URL
 * itself, and decoding a small file here is the only work this composition does. Text and
 * fallback colours come from the Glance theme, so a light home screen stays legible without a
 * second palette.
 */
class UpNextWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT, EXPANDED)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            UpNextWidgetContent()
        }
    }

    companion object {
        val COMPACT = DpSize(180.dp, 80.dp)
        val EXPANDED = DpSize(280.dp, 140.dp)
    }
}

@Composable
@GlanceComposable
fun UpNextWidgetContent() {
    val context = LocalContext.current
    val size = LocalSize.current
    val prefs = currentState<Preferences>()

    val mediaId = prefs[UpNextWidgetState.mediaId]
    val hasData = prefs[UpNextWidgetState.hasData] ?: false
    val title = prefs[UpNextWidgetState.title] ?: "Nothing up next"
    val subtitle = prefs[UpNextWidgetState.subtitle].orEmpty()
    val dateLabel = prefs[UpNextWidgetState.dateLabel].orEmpty()
    val posterPath = prefs[UpNextWidgetState.posterPath]
    val accentHex = prefs[UpNextWidgetState.accent] ?: "#B3261E"
    val compact = size.width < 220.dp

    // The Reel palette, chosen by the launcher's night mode.
    val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val bg = Color(if (night) 0xFF15161C.toInt() else 0xFFFDFAF2.toInt())
    val ink = Color(if (night) 0xFFF5F0E4.toInt() else 0xFF1B1812.toInt())
    val ink2 = Color(if (night) 0xFFB5AF9F.toInt() else 0xFF5A5346.toInt())
    val accent = Color(if (night) 0xFFF2C14E.toInt() else 0xFF8A5A00.toInt())
    val badgeBg = Color(if (night) 0xFF4A3908.toInt() else 0xFFFFE0A0.toInt())
    val badgeFg = Color(if (night) 0xFFFFE3A6.toInt() else 0xFF2C1F00.toInt())

    val openIntent = Intent(context, MainActivity::class.java).apply {
        mediaId?.let { putExtra(EXTRA_OPEN_MEDIA, it) }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    Box(
        modifier = GlanceModifier
            .appWidgetBackground()
            .cornerRadius(26.dp)
            .background(ColorProvider(bg))
            .fillMaxSize()
            .clickable(actionStartActivity(openIntent)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosterView(
                posterPath = posterPath,
                accentHex = accentHex,
                width = if (compact) 50.dp else 64.dp,
                height = if (compact) 75.dp else 96.dp
            )
            Spacer(GlanceModifier.width(if (compact) 9.dp else 12.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                if (hasData) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(6.dp)
                            .background(ColorProvider(badgeBg))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "UP NEXT",
                            style = TextStyle(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = ColorProvider(badgeFg)
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(GlanceModifier.height(4.dp))
                }
                Text(
                    text = title,
                    style = TextStyle(
                        fontSize = if (compact) 14.sp else 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ColorProvider(ink)
                    ),
                    maxLines = 2
                )
                if (hasData && subtitle.isNotBlank()) {
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = TextStyle(
                            fontSize = if (compact) 10.sp else 11.5.sp,
                            color = ColorProvider(ink2)
                        ),
                        maxLines = 1
                    )
                }
                val trailing = if (hasData) dateLabel.ifBlank { "MediaTracker" } else "Open MediaTracker"
                if (trailing.isNotBlank()) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = trailing,
                        style = TextStyle(
                            fontSize = if (compact) 10.sp else 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ColorProvider(if (hasData) accent else ink2)
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
@GlanceComposable
private fun PosterView(
    posterPath: String?,
    accentHex: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp
) {
    val bitmap = posterPath
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    if (bitmap != null) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = GlanceModifier
                .width(width)
                .height(height)
                .cornerRadius(14.dp)
        )
    } else {
        val accent = runCatching {
            Color(android.graphics.Color.parseColor(accentHex))
        }.getOrDefault(Color(0xFFB3261E.toInt()))
        Box(
            modifier = GlanceModifier
                .width(width)
                .height(height)
                .cornerRadius(14.dp)
                .background(ColorProvider(accent)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "▶",
                style = TextStyle(
                    fontSize = 22.sp,
                    color = ColorProvider(Color.White)
                )
            )
        }
    }
}
