// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor

/**
 * The question about unsaved work, as an ink block under the header. While drawing goes on it leaves the page alone; when a project is about to
 * be left it covers the page, because the answer comes first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SaveTroublePanel(
    trouble: SaveTrouble,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val question = trouble.question ?: return
    val onInk = texture.canvas.toColor()
    val press = remember { MutableInteractionSource() }
    val cover =
        if (trouble.isLeaving) {
            Modifier.background(texture.canvas.toColor().copy(alpha = 0.72f)).clickable(interactionSource = press, indication = null) {}
        } else {
            Modifier
        }
    Box(modifier.fillMaxSize().then(cover).windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier
                    .padding(start = 10.dp, end = 10.dp, top = TOP_DP.dp, bottom = 10.dp)
                    .widthIn(max = MAX_WIDTH_DP.dp)
                    .fillMaxWidth()
                    .background(texture.ink.toColor())
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                text = question.title,
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = onInk),
                modifier = Modifier.semantics { heading() },
            )
            BasicText(
                text = question.text,
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp, color = onInk),
            )
            trouble.said?.let {
                BasicText(
                    text = it,
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp, color = onInk),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                question.choices.forEachIndexed { index, choice ->
                    BasicText(
                        text = choice.label,
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Medium,
                                color = onInk,
                            ),
                        modifier =
                            Modifier
                                .clickable(role = Role.Button) { trouble.choose(choice) }
                                .heightIn(min = 44.dp)
                                .wrapContentHeight(Alignment.CenterVertically),
                    )
                }
            }
        }
    }
}

private const val TOP_DP = 52
private const val MAX_WIDTH_DP = 460
