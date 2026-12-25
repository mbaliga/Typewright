// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.weights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.core.font.weights.NAMED_WEIGHTS
import com.asoc.candlepunch.ui.deck.ownsDeckKeys
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor
import kotlin.math.roundToInt

/**
 * The weights from the lightest drawn one to the heaviest, on a line that thickens as they do. A ring stands at each drawn weight and a notch at
 * each named one between; the block is the hand's. Drag it, press anywhere, or use the arrow keys, which go in steps of ten.
 */
@Composable
internal fun WeightSlider(
    texture: CanvasTexture,
    /** The drawn weights, lightest first; two at least. */
    drawn: List<Int>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lightest = drawn.first()
    val heaviest = drawn.last()
    val ink = texture.ink.toColor()
    val ground = texture.canvas.toColor()
    val choose by rememberUpdatedState(onChoose)
    var focused by remember { mutableStateOf(false) }

    fun step(by: Int): Boolean {
        choose((chosen + by).coerceIn(lightest, heaviest))
        return true
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = "Weight between the drawn ones"
                stateDescription = sliderWords(chosen)
                progressBarRangeInfo = ProgressBarRangeInfo(chosen.toFloat(), lightest.toFloat()..heaviest.toFloat())
                setProgress { to ->
                    choose(to.roundToInt().coerceIn(lightest, heaviest))
                    true
                }
            }.onFocusChanged { focused = it.isFocused }
            .ownsDeckKeys()
            .onKeyEvent { event ->
                when {
                    event.type != KeyEventType.KeyDown -> false
                    event.key == Key.DirectionLeft -> step(-KEY_STEP)
                    event.key == Key.DirectionRight -> step(KEY_STEP)
                    else -> false
                }
            }.focusable()
            .pointerInput(lightest, heaviest) {
                detectTapGestures { choose(weightUnder(it.x, lightest, heaviest)) }
            }.pointerInput(lightest, heaviest) {
                detectHorizontalDragGestures(onDragStart = { choose(weightUnder(it.x, lightest, heaviest)) }) { change, _ ->
                    change.consume()
                    choose(weightUnder(change.position.x, lightest, heaviest))
                }
            },
    ) {
        val margin = END_DP.dp.toPx()
        val room = size.width - 2 * margin
        val middle = size.height / 2

        fun at(weight: Int): Float = margin + room * (weight - lightest) / (heaviest - lightest).coerceAtLeast(1)

        // The line itself says light to heavy.
        val thin = 0.6.dp.toPx()
        val thick = 3.5.dp.toPx()
        val line =
            Path().apply {
                moveTo(margin, middle - thin)
                lineTo(margin + room, middle - thick)
                lineTo(margin + room, middle + thick)
                lineTo(margin, middle + thin)
                close()
            }
        drawPath(line, ink.copy(alpha = 0.3f))
        for (weight in NAMED_WEIGHTS.keys.filter { it in lightest..heaviest && it !in drawn }) {
            drawRect(ink, Offset(at(weight) - 0.75.dp.toPx(), middle - 7.dp.toPx()), Size(1.5.dp.toPx(), 14.dp.toPx()))
        }
        for (weight in drawn) {
            drawCircle(ground, 7.dp.toPx(), Offset(at(weight), middle))
            drawCircle(ink, 6.dp.toPx(), Offset(at(weight), middle), style = Stroke(2.dp.toPx()))
        }
        val block = Size(16.dp.toPx(), 26.dp.toPx())
        val corner = Offset(at(chosen) - block.width / 2, middle - block.height / 2)
        drawRoundRect(
            ground,
            corner - Offset(3.dp.toPx(), 3.dp.toPx()),
            Size(block.width + 6.dp.toPx(), block.height + 6.dp.toPx()),
            CornerRadius(3.dp.toPx()),
        )
        drawRect(ink, corner, block)
        if (focused) {
            val out = 5.dp.toPx()
            drawRect(
                ink,
                corner - Offset(out, out),
                Size(block.width + 2 * out, block.height + 2 * out),
                style = Stroke(1.5.dp.toPx()),
            )
        }
    }
}

/** The weight a finger [x] pixels in stands on. */
private fun PointerInputScope.weightUnder(
    x: Float,
    lightest: Int,
    heaviest: Int,
): Int {
    val margin = END_DP.dp.toPx()
    return weightAt(((x - margin) / (size.width - 2 * margin)).toDouble(), lightest, heaviest)
}

private const val END_DP = 13
private const val KEY_STEP = 10
