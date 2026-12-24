// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.ui.deck.ControlDeck
import com.asoc.candlepunch.ui.deck.DeckLeft
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor

/** Opens Settings (S21) over the current section; null where nothing provided it. */
val LocalOpenSettings = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * The Map (S24): every section as an ink block, a tap flies there. The deck shows only the left
 * Close, which leaves without going anywhere.
 */
@Composable
fun MapScreen(
    texture: CanvasTexture,
    current: DeckSection,
    onGo: (DeckSection) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(texture.canvas.toColor())) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenHeader(title = "Map", subtitle = "Tap a section to go there", texture = texture)
            Column(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (row in DeckSection.entries.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (section in row) {
                            val on = section == current
                            BasicText(
                                text = section.label.uppercase(),
                                style =
                                    Typography.mono(sizeSp = 12.0).copy(
                                        color = if (on) texture.canvas.toColor() else texture.ink.toColor(),
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .background(if (on) texture.ink.toColor() else texture.ink.toColor().copy(alpha = 0.12f))
                                        .clickable { onGo(section) }
                                        .padding(horizontal = 10.dp, vertical = 28.dp),
                            )
                        }
                    }
                }
            }
        }
        ControlDeck(
            texture = texture,
            modifier = Modifier.align(Alignment.BottomCenter),
            section = current,
            left = DeckLeft.CLOSE,
            right = DeckRight.NONE,
            dimSections = true,
            onLeft = onClose,
        )
    }
}
