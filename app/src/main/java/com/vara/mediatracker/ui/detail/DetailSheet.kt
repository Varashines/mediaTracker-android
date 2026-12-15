package com.vara.mediatracker.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import com.vara.mediatracker.ui.m3e.*

/**
 * The detail, arriving as a sheet from the bottom.
 *
 * The scrim is not decoration: it is what consumes taps. The section is still composed underneath —
 * that is the whole point of a sheet — so without something taking the touch, taps would fall through
 * to the grid behind it.
 *
 * The corners round while the sheet is travelling and flatten as it lands, because a full-height
 * sheet with rounded corners would show the scrim through them at rest. Both are set in the draw
 * phase, so the rise never recomposes the detail it is carrying.
 */
@Composable
internal fun DetailSheet(
    onDismiss: () -> Unit,
    content: @Composable (rise: State<Float>, height: Dp) -> Unit
) {
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { landed = true }
    val rise = animateFloatAsState(
        targetValue = if (landed) 1f else 0f,
        animationSpec = tween(durationMillis = M3E_DETAIL_ARRIVAL_MILLIS),
        label = "sheetRise"
    )
    val density = LocalDensity.current
    // The height the sheet is travelling from. Handed to the detail so the poster can cancel it out:
    // the poster's flight is in screen coordinates, and the sheet's own travel would otherwise be
    // added on top of it — which put the poster a full screen below the tile it came from.
    var height by remember { mutableStateOf(0.dp) }
    // Hoisted out of `graphicsLayer`: its lambda is not composable, and a shape token is.
    val sheetShape = M3EShape.sheet()
    // Hoisted out of `semantics`: its lambda is not composable either.
    val paneTitleText = stringResource(R.string.detail_details)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { height = with(density) { it.height.toDp() } }
            // The sheet is a second window over a screen that still exists. Naming the pane is what
            // lets a screen reader announce where focus went, now that the section underneath is
            // hidden from the tree.
            .semantics { paneTitle = paneTitleText }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
                .graphicsLayer { alpha = 0.45f * rise.value }
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = (1f - rise.value) * size.height
                    if (rise.value < 1f) {
                        shape = sheetShape
                        clip = true
                    }
                }
                .background(M3EColor.page())
                // Consumes taps on blank space. Without it a tap between two buttons falls through
                // to the scrim below, which dismisses the sheet — the detail would close whenever
                // you touched nothing in particular.
                .pointerInput(Unit) { detectTapGestures { } }
        ) { content(rise, height) }
    }
}
