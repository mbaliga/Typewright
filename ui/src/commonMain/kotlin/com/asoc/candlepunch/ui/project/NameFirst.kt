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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.project.FontName
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.nameFont
import com.asoc.candlepunch.ui.deck.ownsDeckKeys
import com.asoc.candlepunch.ui.shell.fingerHigh
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor

/**
 * Asks for the font's name before a file of it leaves the app, when it is still called Untitled: that name is what every menu would show, and
 * a second font made the same way would take the first one's place.
 */
@Stable
internal class NameFirst {
    internal class Question(
        val session: ProjectSession,
        val standIn: String,
        val then: () -> Unit,
    )

    var question: Question? by mutableStateOf(null)
        private set

    /** Runs [then], after the question if the font in [session] has no name yet. */
    fun before(
        session: ProjectSession,
        then: () -> Unit,
    ) {
        val family =
            session.state.value.font.defaultMaster
                ?.ufo
                ?.fontInfo
                ?.familyName
        if (FontName.isStandIn(family)) question = Question(session, family?.ifBlank { null } ?: FontName.STAND_IN, then) else then()
    }

    /** Gives the font [name] and goes on. */
    fun answer(name: String) {
        val asked = question ?: return
        val trimmed = name.trim()
        if (FontName.isStandIn(trimmed)) return
        question = null
        asked.session.nameFont(trimmed)
        asked.then()
    }

    /** Goes on with the name as it is. */
    fun goOn() {
        val asked = question ?: return
        question = null
        asked.then()
    }

    fun cancel() {
        question = null
    }
}

/** The app's one [NameFirst]; null where a page is shown on its own, and then nothing is asked. */
internal val LocalNameFirst = staticCompositionLocalOf<NameFirst?> { null }

/** The question [NameFirst] asks, over the page until it is answered. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NameFirstPanel(
    nameFirst: NameFirst,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val question = nameFirst.question ?: return
    val onInk = texture.canvas.toColor()
    var name by remember(question) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(question) { runCatching { focus.requestFocus() } }

    fun style(
        size: Double,
        weight: FontWeight = FontWeight.Normal,
    ) = TextStyle(fontFamily = FontFamily.Default, fontSize = size.sp, lineHeight = (size * 1.4).sp, fontWeight = weight, color = onInk)

    @Composable
    fun answer(
        label: String,
        weight: FontWeight,
        ready: Boolean = true,
        onClick: () -> Unit,
    ) = BasicText(
        label,
        style = style(13.0, weight).let { if (ready) it else it.copy(color = onInk.copy(alpha = 0.5f)) },
        modifier = Modifier.clickable(enabled = ready, role = Role.Button, onClick = onClick).fingerHigh(),
    )

    Box(
        modifier
            .fillMaxSize()
            .background(texture.canvas.toColor().copy(alpha = 0.72f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .padding(start = 10.dp, end = 10.dp, top = 52.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .background(texture.ink.toColor())
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText("What is your font called?", style = style(15.0, FontWeight.SemiBold), modifier = Modifier.semantics { heading() })
            BasicText("Other apps list a font by its name, and this one is still called ${question.standIn}.", style = style(13.0))
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                textStyle = style(20.0, FontWeight.Medium),
                singleLine = true,
                cursorBrush = SolidColor(onInk),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { nameFirst.answer(name) }),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .focusRequester(focus)
                        .ownsDeckKeys()
                        .semantics { contentDescription = "Font name" },
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(onInk.copy(alpha = 0.5f)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                answer("Save it under this name", FontWeight.Bold, ready = !FontName.isStandIn(name)) { nameFirst.answer(name) }
                answer("Keep ${question.standIn}", FontWeight.Medium, onClick = nameFirst::goOn)
                answer("Not now", FontWeight.Medium, onClick = nameFirst::cancel)
            }
        }
    }
}
