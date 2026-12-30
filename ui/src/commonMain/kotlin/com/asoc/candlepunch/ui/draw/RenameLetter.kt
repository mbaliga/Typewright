// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.asoc.candlepunch.ui.project.WrittenAnswerPanel
import com.asoc.candlepunch.ui.tokens.CanvasTexture

/** Asks what the open letter is to be called: a character or a name. One that will not do is answered with why, and the field keeps it. */
@Composable
internal fun RenameLetterPanel(
    controller: DrawController,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    var problem by remember(controller) { mutableStateOf<String?>(null) }
    WrittenAnswerPanel(
        controller,
        texture,
        title = "What should ${controller.editor.ref.glyph} be called?",
        words = "Type the character it is, like é, or a name, like a.alt. Its kerning and the letters built from it follow.",
        field = "Character or name",
        confirm = "Rename it",
        ready = String::isNotBlank,
        onAnswer = { problem = controller.renameLetter(it) },
        others = listOf("Not now" to { controller.renaming = false }),
        modifier = modifier,
        problem = problem,
    )
}
