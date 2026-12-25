// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.trace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * What Trace does, in one picture instead of a paragraph: an o as a pen leaves it, and beside it the same o as an outline with
 * its few points. It stands on the page until there is a drawing of the person's own to show.
 */
@Composable
internal fun TraceIdea(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val ink = texture.ink.toColor()
    BoxWithConstraints(modifier) {
        val tall = (maxWidth * TALL).coerceAtMost(MAX_TALL_DP.dp)
        Canvas(
            Modifier.fillMaxWidth().height(tall).semantics {
                contentDescription = "A pen drawing of the letter o, and the same letter as an outline with eight points"
            },
        ) {
            val radius = min(size.height * REACH, size.width * SIDE_REACH)
            // The two letters stand from the left with one letter's room between them, so a wide page does not pull them apart.
            val first = Offset(radius * WIDTH, size.height / 2f)
            val second = Offset(first.x + radius * APART, size.height / 2f)
            drawPath(penRing(first, radius), ink)
            for (inner in listOf(false, true)) {
                val r = Size(radius * WIDTH * (if (inner) INNER_X else 1f), radius * (if (inner) INNER_Y else 1f))
                drawOval(
                    ink,
                    Offset(second.x - r.width, second.y - r.height),
                    Size(r.width * 2, r.height * 2),
                    style = Stroke(1.2.dp.toPx()),
                )
                points(second, r, inner, ink)
            }
        }
    }
}

/** The four points of one ring with their handles: a square on the curve, a circle at each handle's end, as Draw shows them. */
private fun DrawScope.points(
    centre: Offset,
    r: Size,
    inner: Boolean,
    ink: androidx.compose.ui.graphics.Color,
) {
    val square = 7.dp.toPx()
    val dot = 2.6.dp.toPx()
    for ((x, y) in listOf(1f to 0f, 0f to 1f, -1f to 0f, 0f to -1f)) {
        val at = Offset(centre.x + x * r.width, centre.y + y * r.height)
        if (!inner) {
            for (side in listOf(-1f, 1f)) {
                val end = Offset(at.x + y * side * r.width * HANDLE, at.y + x * side * r.height * HANDLE)
                drawLine(ink.copy(alpha = HANDLE_ALPHA), at, end, 1.dp.toPx())
                drawCircle(ink, dot, end)
            }
        }
        drawRect(ink, Offset(at.x - square / 2f, at.y - square / 2f), Size(square, square))
    }
}

/** A ring drawn by hand: its edges wander a little and its two sides are not the same weight. */
private fun penRing(
    centre: Offset,
    radius: Float,
): Path =
    Path().apply {
        fillType = PathFillType.EvenOdd
        for (inner in listOf(false, true)) {
            for (i in 0..STEPS) {
                val t = i * 2.0 * PI / STEPS
                val wander = 1.0 + WANDER * (sin(3 * t + (if (inner) 2.1 else 0.4)) + 0.6 * sin(7 * t + 1.3) + 0.3 * sin(17 * t))
                val x =
                    centre.x + (radius * WIDTH * (if (inner) INNER_X else 1f) * wander * cos(t)).toFloat() +
                        if (inner) radius * LEAN else 0f
                val y = centre.y + (radius * (if (inner) INNER_Y else 1f) * wander * sin(t)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

private const val TALL = 0.5f
private const val MAX_TALL_DP = 360
private const val REACH = 0.42f
private const val SIDE_REACH = 0.22f
private const val WIDTH = 0.86f
private const val APART = 2.5f
private const val INNER_X = 0.6f
private const val INNER_Y = 0.78f
private const val HANDLE = 0.55f
private const val HANDLE_ALPHA = 0.5f
private const val WANDER = 0.018
private const val LEAN = 0.03f
private const val STEPS = 180
