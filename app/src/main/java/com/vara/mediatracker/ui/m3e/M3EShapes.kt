package com.vara.mediatracker.ui.m3e

import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/**
 * A [Shape] that draws a [Morph] at the current animation progress.
 *
 * Material's own `RoundedPolygon.toShape()` scales the normalised polygon to the
 * layout size and centres it; this does the same for the interpolated path, so the
 * morph fills the same box the static shape would.
 */
private class MorphShape(
    private val morph: Morph,
    private val progress: State<Float>,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress.value)
        path.transform(Matrix().apply { scale(x = size.width, y = size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/** Morphs between two Material shapes as [progress] moves from 0 to 1. */
@Composable
fun rememberMorphShape(
    from: RoundedPolygon,
    to: RoundedPolygon,
    progress: State<Float>,
): Shape {
    val morph = remember(from, to) { Morph(from, to) }
    return remember(morph, progress) { MorphShape(morph, progress) }
}
