// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor

/** The least a thing to press is high and wide, whatever is drawn in it: about a fingertip. */
internal const val FINGER_DP = 44

/** Makes a line of text that is pressed as high as a fingertip, with the text in the middle. It goes after `clickable`, so the whole height is pressed. */
internal fun Modifier.fingerHigh(): Modifier = heightIn(min = FINGER_DP.dp).wrapContentHeight(Alignment.CenterVertically)

/**
 * Keeps a press on a panel from reaching the page under it. Not a `clickable` with nothing to do, which a screen reader takes for one thing to
 * press: it would read the title and all the text under it as a single sentence.
 */
internal fun Modifier.keepsPresses(): Modifier = pointerInput(Unit) { detectTapGestures {} }

/** How high a link among other lines is drawn. A finger reaches it from further off: see [aFingersReach]. */
internal const val LINK_DP = 30

/** Makes a link that stands among other lines high enough to press and no higher, so the lines keep together. It goes after `clickable`. */
internal fun Modifier.linkHigh(): Modifier = heightIn(min = LINK_DP.dp).wrapContentHeight(Alignment.CenterVertically)

/**
 * Lets a touch that lands beside something smaller than a fingertip press it, on every platform; Android does so by itself. What is touched
 * directly always comes first.
 */
@Composable
internal fun aFingersReach(): ViewConfiguration {
    val base = LocalViewConfiguration.current
    return remember(base) {
        object : ViewConfiguration by base {
            override val minimumTouchTargetSize: DpSize
                get() = base.minimumTouchTargetSize.let { DpSize(maxOf(it.width, FINGER_DP.dp), maxOf(it.height, FINGER_DP.dp)) }
        }
    }
}

/** The small cross at the end of a row that takes the row away; [label] says what it does, since the cross itself only hints at it. */
@Composable
internal fun RemoveCross(
    label: String,
    texture: CanvasTexture,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = texture.muted.toColor()
    Box(
        modifier =
            modifier
                .size(FINGER_DP.dp)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(CROSS_DP.dp)) {
            val stroke = 1.5.dp.toPx()
            drawLine(color, Offset.Zero, Offset(size.width, size.height), stroke)
            drawLine(color, Offset(size.width, 0f), Offset(0f, size.height), stroke)
        }
    }
}

private const val CROSS_DP = 10
