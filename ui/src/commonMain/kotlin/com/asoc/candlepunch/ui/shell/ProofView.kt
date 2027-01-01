// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.ui.check.ActionLink
import com.asoc.candlepunch.ui.deck.ownsDeckKeys
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.ProjectText
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor

/**
 * What the Proof view keeps while the app runs: the words a person typed, and the font as it stood when the project was opened, to see
 * the same words in. One for the app, because the view is left and come back to between every change of a letter.
 */
internal class ProofMemory {
    var text: String by mutableStateOf(START)

    /** The Before of each weight by its id, and the project they belong to: another project starts with Befores of its own. */
    private var of: Any? = null
    private var befores: Map<String, Before> by mutableStateOf(emptyMap())

    /** Takes each of [weights] as its own Before the first time it is seen in [project]. */
    fun seen(
        project: Any,
        weights: List<Master>,
    ) {
        if (of !== project) befores = emptyMap()
        of = project
        val new = weights.filter { it.id !in befores }
        if (new.isNotEmpty()) befores = befores + new.associate { it.id to Before(it, OPENED) }
    }

    /** What the weight [now] is compared with, or null for one never seen. */
    fun before(now: Master?): Master? = befores[now?.id]?.master

    /** When that was, in words. */
    fun since(now: Master?): String = befores[now?.id]?.since ?: OPENED

    /** Whether [now] differs from its Before. */
    fun changed(now: Master?): Boolean = before(now)?.let { it.ufo != now?.ufo } == true

    fun makeBefore(master: Master) {
        befores = befores + (master.id to Before(master, "you last kept it"))
    }

    private class Before(
        val master: Master,
        val since: String,
    )

    /** The view that was open last, shown again when the words are opened from a page with no letter in hand. */
    internal var view: WordsView by mutableStateOf(WordsView.WORDS)

    companion object {
        val shared = ProofMemory()
        const val OPENED = "you opened it"
        const val START = "Sphinx of black quartz, judge my vow. HAMBURGEFONSTIV 0123456789 «How? Now!»"
    }
}

/** The characters of [text] that [font] has no glyph for, once each, in the order they come. */
internal fun notDrawn(
    font: ProjectFont,
    text: String,
): List<Char> = text.filterNot { it.isWhitespace() || font.canSet(it.toString()) }.toList().distinct()

/**
 * Words in the open font: large, then down to the sizes text is read at, dark on light and light on dark, as the drawing stands. [own] is
 * the words the view sets, or null for the person's own, which they type here. With [asBefore] the same words are in the font as it stood at
 * the Before, in the same place, so that a change shows as a movement. A character the font has not got is left out and named.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProofView(
    texture: CanvasTexture,
    project: OpenProject,
    font: ProjectFont,
    memory: ProofMemory = ProofMemory.shared,
    own: String? = null,
    asBefore: Boolean = false,
    /** What came of the last font saved to try, said at the top of the page. */
    said: String? = null,
    onKept: () -> Unit = {},
) {
    val fg = texture.fg.toColor()
    val ink = texture.ink.toColor()
    val muted = texture.muted.toColor()
    val before = memory.before(project.master)
    val beforeFont = remember(before) { before?.let { ProjectFont(it) } }
    val changed = memory.changed(project.master)
    val since = memory.since(project.master)
    val shown = if (asBefore && changed && beforeFont != null) beforeFont else font
    val text = own ?: memory.text.ifBlank { ProofMemory.START }
    val missing = remember(shown, text) { notDrawn(shown, text) }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(
                    rememberScrollState(),
                ).padding(start = 18.dp, end = 18.dp, bottom = LocalDeckClearance.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        said?.let {
            BasicText(
                text = it,
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.5.sp, lineHeight = 17.sp, color = fg),
            )
        }
        if (own == null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicTextField(
                    value = memory.text,
                    onValueChange = { memory.text = it.take(MOST_CHARACTERS) },
                    textStyle = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 20.sp, color = fg),
                    cursorBrush = SolidColor(ink),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                vertical = 6.dp,
                            ).ownsDeckKeys()
                            .semantics { contentDescription = "Your words" },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(ink))
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (changed) {
                project.master?.let { master ->
                    ActionLink("Compare from here on", texture, onClick = {
                        memory.makeBefore(master)
                        onKept()
                    })
                }
            }
            BasicText(
                text = if (changed) "Before is the font when $since." else "Nothing has changed since $since.",
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.5.sp, lineHeight = 16.sp, color = muted),
            )
        }
        if (missing.isNotEmpty()) {
            BasicText(
                text = "Not drawn yet, and left out: " + missing.joinToString(" "),
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.5.sp, lineHeight = 16.sp, color = muted),
            )
        }
        for (size in SIZES) SizedLine(texture, shown, text, size, ink, muted)
        Column(
            modifier = Modifier.fillMaxWidth().background(ink).padding(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val paper = texture.canvas.toColor()
            for (size in REVERSED_SIZES) SizedLine(texture, shown, text, size, paper, paper)
        }
    }
}

@Composable
private fun SizedLine(
    texture: CanvasTexture,
    font: ProjectFont,
    text: String,
    size: Int,
    color: Color,
    label: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicText(text = "$size", style = Typography.mono(sizeSp = 9.0).copy(color = label))
        ProjectText(
            font = font,
            text = text,
            sizeSp = size.toFloat(),
            color = color,
            wrap = true,
            lineHeight =
                if (size >
                    30
                ) {
                    1.1f
                } else {
                    1.35f
                },
        )
    }
}

private val SIZES = listOf(64, 36, 24, 18, 14, 11)
private val REVERSED_SIZES = listOf(36, 18, 14)

/** Enough for a page of text, and few enough that every size of it is set at once on a phone. */
private const val MOST_CHARACTERS = 600
