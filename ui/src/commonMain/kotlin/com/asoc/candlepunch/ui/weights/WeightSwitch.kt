// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.weights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor

/**
 * Which weight of the font the page shows, in its header: the weight's name beside one bar for each weight, as thick as the weight is heavy,
 * the open one in full ink. A press goes to the next weight, on the same letter. A font of one weight has nothing to choose, and shows nothing.
 */
@Composable
internal fun WeightSwitch(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val session =
        LocalProjectWorkspace.current
            ?.current
            ?.collectAsState()
            ?.value ?: return
    val font =
        session.state
            .collectAsState()
            .value.font
    val open = font.masterOrDefault(session.openMaster.collectAsState().value) ?: return
    val next = nextWeight(font, open) ?: return
    val order = font.masters.sortedBy { it.weight }
    val ink = texture.ink.toColor()
    Row(
        modifier =
            modifier
                .heightIn(min = 44.dp)
                .clickable { session.openMaster(next.id) }
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = "Weight: ${open.styleName}. Press for ${next.styleName}"
                    onClick {
                        session.openMaster(next.id)
                        true
                    }
                }.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = open.styleName,
            maxLines = 1,
            style =
                TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight(open.shownWeight()),
                    color = ink,
                ),
        )
        Canvas(Modifier.size((order.sumOf { it.barDp() } + BAR_GAP_DP * (order.size - 1)).dp, BAR_HEIGHT_DP.dp)) {
            var x = 0f
            for (weight in order) {
                val width = weight.barDp().dp.toPx()
                drawRect(ink.copy(alpha = if (weight.id == open.id) 1f else 0.28f), Offset(x, 0f), Size(width, size.height))
                x += width + BAR_GAP_DP.dp.toPx()
            }
        }
    }
}

/** The system font's nearest weight, to write a weight's name in. */
internal fun Master.shownWeight(): Int = weight.coerceIn(100, 900)

private fun Master.barDp(): Double = 1.5 + (weight.coerceIn(100, 900) - 100) / 800.0 * 5.0

private const val BAR_GAP_DP = 3.0
private const val BAR_HEIGHT_DP = 13
