// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** From this width a page puts its two parts side by side; under it, one under the other. */
internal const val TWO_PANES_DP = 640

/** The width of the smaller part beside the larger one. */
internal const val SIDE_DP = 280

/**
 * A page in two parts: [main], the thing itself, and [side], what there is to know or do about it. From [TWO_PANES_DP] they
 * stand side by side, [main] taking the room and each scrolling by itself, so a wide screen is not a phone's column stretched.
 * Under it they share one scroll, [side] first where [sideFirst] says so. Each is told whether the page is wide.
 */
@Composable
internal fun TwoPanes(
    main: @Composable (wide: Boolean) -> Unit,
    side: @Composable (wide: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    sideFirst: Boolean = false,
    /** Beside each other too, [side] is read first, and so stands on the left: it says what to do and [main] only shows it. */
    sideLeads: Boolean = false,
    horizontal: Dp = 18.dp,
    spacing: Dp = 18.dp,
) {
    val foot = LocalDeckClearance.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= TWO_PANES_DP.dp) {
            Row(Modifier.fillMaxSize().padding(horizontal = horizontal), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                if (sideLeads) Aside(foot, spacing) { side(true) }
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 6.dp, bottom = foot),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                ) { main(true) }
                if (!sideLeads) Aside(foot, spacing) { side(true) }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(
                            rememberScrollState(),
                        ).padding(horizontal = horizontal)
                        .padding(bottom = foot),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                if (sideFirst) side(false)
                main(false)
                if (!sideFirst) side(false)
            }
        }
    }
}

/** The smaller part beside the larger one, which scrolls by itself. */
@Composable
private fun Aside(
    foot: Dp,
    spacing: Dp,
    content: @Composable () -> Unit,
) = Column(
    modifier =
        Modifier
            .width(SIDE_DP.dp)
            .fillMaxHeight()
            // It ends above the bar and does not run on behind it, which would cover the left half of every line here.
            .padding(bottom = foot)
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp),
    verticalArrangement = Arrangement.spacedBy(spacing),
) { content() }
