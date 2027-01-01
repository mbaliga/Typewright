// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.ui.capture.LinkText
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor

/** Whether no letter of any weight has anything in it yet. */
internal fun nothingDrawn(font: FontState): Boolean =
    font.masters.all { master -> master.ufo.glyphs.none { it.contours.isNotEmpty() || it.components.isNotEmpty() } }

/**
 * What every page of a font with no letters yet says, in place of an empty page: one sentence about what it will hold, and the two ways to
 * begin, which go there. [more] is for what a page has besides.
 */
@Composable
internal fun StartDrawing(
    texture: CanvasTexture,
    headline: String,
    detail: String,
    modifier: Modifier = Modifier,
    more: @Composable () -> Unit = {},
) {
    val nav = LocalSectionNav.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = headline,
            style =
                TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = texture.fg.toColor(),
                ),
            modifier = Modifier.semantics { heading() },
        )
        BasicText(
            text = detail,
            style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 19.sp, color = texture.muted.toColor()),
        )
        if (nav != null) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinkText("Pick a letter and draw it here", texture, nav.goToLetters, Modifier.fingerHigh())
                LinkText("Draw on paper, then add photos", texture, nav.goToSheets, Modifier.fingerHigh())
            }
        }
        more()
    }
}

/** [StartDrawing] as a whole page: at the top of a phone's, and in the middle of a wider one, where a corner would be missed. */
@Composable
internal fun StartDrawingPage(
    texture: CanvasTexture,
    headline: String,
    detail: String,
    more: @Composable () -> Unit = {},
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= MIDDLE_FROM_DP.dp
    val above = ((maxHeight - LocalDeckClearance.current) / 4).coerceAtLeast(8.dp)
    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalDeckClearance.current),
        contentAlignment = if (wide) Alignment.TopCenter else Alignment.TopStart,
    ) {
        StartDrawing(
            texture,
            headline,
            detail,
            Modifier.padding(horizontal = 18.dp).padding(top = if (wide) above else 8.dp).widthIn(max = 420.dp),
            more,
        )
    }
}

internal const val MIDDLE_FROM_DP = 600
