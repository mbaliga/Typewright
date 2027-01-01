// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.core.font.glyphset.GlyphSetCoverage
import com.asoc.candlepunch.core.font.glyphset.GoogleGlyphSet
import com.asoc.candlepunch.core.font.glyphset.ToDraw
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.project.EditResult
import com.asoc.candlepunch.project.FontCommand
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.GlyphSetEdits
import com.asoc.candlepunch.project.UseDrawingCurves
import com.asoc.candlepunch.ui.capture.LinkText
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.project.ProjectGlyphInBox
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The font against one of Google's glyph sets: how many of its characters it has, the ones that can be built now from what is drawn (all
 * of them in one press, as one undo step), and the ones only a hand can draw, the alphabet first. A tap on one of those starts it and
 * opens it in Draw.
 */
@Composable
internal fun CharacterSetScreen(
    texture: CanvasTexture,
    project: OpenProject,
    onBack: () -> Unit,
    onOpenGlyph: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var set by remember { mutableStateOf(GoogleGlyphSet.LATIN_CORE) }
    var note by remember { mutableStateOf<String?>(null) }

    // The font right after a build: for as long as it is the font there is, one press takes the build out again.
    var built by remember { mutableStateOf<FontState?>(null) }
    val master = project.master
    val font = project.font
    val coverage = rememberCoverage(project, set)
    SectionScaffold(
        texture = texture,
        section = DeckSection.HOME,
        title = "Add letters",
        subtitle = "Press one to draw it",
        modifier = modifier,
        onBack = onBack,
    ) {
        if (master == null || font == null || coverage == null) {
            Words(texture, "Counting the characters…", Modifier.padding(horizontal = GUTTER.dp), quiet = true)
            return@SectionScaffold
        }

        fun run(command: FontCommand?): Boolean =
            when (val result = command?.let(project.session::execute)) {
                null, is EditResult.NoChange -> {
                    false
                }

                is EditResult.Applied -> {
                    true
                }

                is EditResult.Refused -> {
                    note = result.refusal.message
                    false
                }
            }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CELL_DP.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = GUTTER.dp, end = GUTTER.dp, bottom = LocalDeckClearance.current),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            whole { Heading(texture, set, coverage) { set = it } }
            note?.let { text ->
                whole {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Words(texture, text, bold = true)
                        if (built === project.state.font) {
                            LinkText("Undo", texture, {
                                project.session.undo()
                                note = null
                            })
                        }
                    }
                }
            }
            if (coverage.ready.isNotEmpty()) {
                whole {
                    Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Words(texture, "${coverage.ready.size} can be built from what you have drawn", bold = true)
                        Words(
                            texture,
                            "Accents sit where your letters and marks say, and follow them when you change either.",
                            quiet = true,
                        )
                        Press(texture, if (coverage.ready.size == 1) "Build it" else "Build all ${coverage.ready.size}") {
                            val count = coverage.ready.size
                            if (run(GlyphSetEdits.build(master, coverage.ready))) {
                                note = "$count built."
                                built = project.session.state.value.font
                            }
                        }
                    }
                }
                items(coverage.ready, key = { "ready ${it.entry.name}" }) { built ->
                    ProjectGlyphInBox(font, built.glyph, GLYPH_SP, texture.ink.toColor(), Modifier.fillMaxWidth().height(CELL_DP.dp))
                }
            }
            if (coverage.toDraw.isNotEmpty()) {
                whole {
                    Column(modifier = Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Words(texture, "${coverage.toDraw.size} to draw", bold = true)
                        Words(texture, "Under some stands how many others can be built from it once it is drawn.", quiet = true)
                    }
                }
                for ((title, letters) in inGroups(coverage.toDraw)) {
                    whole { Words(texture, title, Modifier.padding(top = 14.dp), bold = true) }
                    items(letters, key = { "draw ${it.entry.name}" }) { missing ->
                        MissingCell(texture, missing, named = title == REST) {
                            val there = master.ufo.glyphs.any { it.name == missing.entry.name }
                            if (there || run(GlyphSetEdits.start(master, missing.entry))) onOpenGlyph(missing.entry.name)
                        }
                    }
                }
            }
            if (coverage.ready.isEmpty() && coverage.toDraw.isEmpty()) {
                whole { Words(texture, "Every character of ${set.title} is in the font.", Modifier.padding(top = 16.dp), bold = true) }
            }
        }
    }
}

private const val REST = "Signs, accents and the rest"

/**
 * What is left to draw in the order a person looks for it: the alphabet, the capitals, the figures, and then the rest, where the ones that
 * most others are built from come first. A group with nothing left in it is not there.
 */
internal fun inGroups(toDraw: List<ToDraw>): List<Pair<String, List<ToDraw>>> {
    val groups = listOf("a to z" to 'a'.code..'z'.code, "A to Z" to 'A'.code..'Z'.code, "0 to 9" to '0'.code..'9'.code)
    val known =
        groups.map { (title, codes) ->
            title to toDraw.filter { it.entry.codePoint in codes }.sortedBy { it.entry.codePoint }
        }
    val rest = toDraw.filter { missing -> groups.none { (_, codes) -> missing.entry.codePoint in codes } }
    return (known + (REST to rest)).filter { (_, letters) -> letters.isNotEmpty() }
}

/** One line on Home that says how far the font is with the set Google asks for first, and opens [CharacterSetScreen]. */
@Composable
internal fun CharacterSetLine(
    texture: CanvasTexture,
    project: OpenProject,
    onOpen: () -> Unit,
) {
    val coverage = rememberCoverage(project, GoogleGlyphSet.LATIN_CORE) ?: return
    Column(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(vertical = 6.dp)) {
        Words(texture, characterSetSummary(coverage), bold = true)
        Bar(texture, coverage, Modifier.padding(vertical = 6.dp))
        if (coverage.toDraw.isNotEmpty()) {
            Words(texture, "Google Fonts asks for all ${coverage.total}. $OWN_USE", quiet = true)
        }
    }
}

/**
 * On Home of a font opened from a TrueType file: a press turns all its outlines into curves to draw with. The line goes once they are;
 * undo brings both back.
 */
@Composable
internal fun DrawingCurvesLine(
    texture: CanvasTexture,
    project: OpenProject,
) {
    val masters = project.state.font.masters
    val drawings = masters.map { it.ufo.glyphs }
    val trueType =
        remember(drawings) {
            drawings.any { all ->
                all.any { glyph -> glyph.contours.any { it.format == CurveFormat.QUADRATIC } }
            }
        }
    if (!trueType) return
    var refused by remember(drawings) { mutableStateOf<String?>(null) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    refused = (project.session.execute(UseDrawingCurves) as? EditResult.Refused)?.refusal?.message
                }.padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Words(texture, "Turn its curves into ones to draw with ›", bold = true)
        Words(
            texture,
            refused ?: "It has TrueType curves, many short arcs. This makes each round one curve, from extreme to extreme" +
                if (masters.size > 1) ", in every weight alike." else ".",
            quiet = true,
        )
    }
}

/** "a to z: 3 of 26 · 5 of 324 characters ›", and once the alphabet is whole "164 of 324 characters · 142 can be built now ›". */
internal fun characterSetSummary(coverage: GlyphSetCoverage): String =
    listOfNotNull(
        alphabetLeft(coverage)?.let { (title, there) -> "$title: $there of $ALPHABET" },
        "${coverage.present.size} of ${coverage.total} characters",
        coverage.ready.size
            .takeIf { it > 0 }
            ?.let { "$it can be built now" },
    ).joinToString(" · ") + " ›"

/** The coverage of the font as it stands, worked out off the frame that asks for it; null until it is known. */
@Composable
private fun rememberCoverage(
    project: OpenProject,
    set: GoogleGlyphSet,
): GlyphSetCoverage? {
    val ufo = project.master?.ufo ?: return null
    val coverage by produceState<GlyphSetCoverage?>(null, ufo.glyphs, ufo.fontInfo, set) {
        value = withContext(Dispatchers.Default) { GlyphSetEdits.coverage(ufo, set) }
    }
    return coverage
}

private fun LazyGridScope.whole(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Heading(
    texture: CanvasTexture,
    set: GoogleGlyphSet,
    coverage: GlyphSetCoverage,
    onPick: (GoogleGlyphSet) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (choice in GoogleGlyphSet.entries) {
                val on = choice == set
                Box(
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .background(if (on) texture.ink.toColor() else texture.ink.toColor().copy(alpha = QUIET_FILL))
                            .clickable(role = Role.Tab) { onPick(choice) }
                            .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = choice.title,
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 13.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                color = (if (on) texture.canvas else texture.fg).toColor(),
                            ),
                    )
                }
            }
        }
        // The alphabet first, which is what someone who wants a font to write with is after; the whole set once that is there.
        val next = alphabetLeft(coverage)
        BasicText(
            text = next?.let { (_, drawn) -> "$drawn of $ALPHABET" } ?: "${coverage.present.size} of ${coverage.total}",
            style =
                TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = texture.ink.toColor(),
                ),
        )
        if (next != null) Words(texture, "${next.first}. ${ofTheSet(coverage)}", bold = true)
        Bar(texture, coverage)
        Words(texture, set.covers, quiet = true)
        if (coverage.toDraw.isNotEmpty()) Words(texture, OWN_USE, quiet = true)
    }
}

private const val ALPHABET = 26
private const val OWN_USE = "A font for your own use can have fewer."

/** The alphabet that is not whole yet, small letters before capitals, and how many of its letters are there; null once both are. */
internal fun alphabetLeft(coverage: GlyphSetCoverage): Pair<String, Int>? =
    listOf("a to z" to 'a'.code..'z'.code, "A to Z" to 'A'.code..'Z'.code)
        .map { (title, codes) -> title to coverage.present.count { it.codePoint in codes } }
        .firstOrNull { (_, there) -> there < ALPHABET }

private fun ofTheSet(coverage: GlyphSetCoverage): String =
    "${coverage.present.size} of the ${coverage.total} characters of ${coverage.set.title}"

/** What the font has in solid ink, what can be built in half of it, and the rest open: told by how full it is, not by a colour. */
@Composable
private fun Bar(
    texture: CanvasTexture,
    coverage: GlyphSetCoverage,
    modifier: Modifier = Modifier,
) {
    val ink = texture.ink.toColor()
    Box(modifier.fillMaxWidth().height(6.dp).background(ink.copy(alpha = QUIET_FILL))) {
        val have = coverage.present.size.toFloat() / coverage.total
        val could = (coverage.present.size + coverage.ready.size).toFloat() / coverage.total
        Box(Modifier.fillMaxWidth(could).height(6.dp).background(ink.copy(alpha = HALF_FILL)))
        Box(Modifier.fillMaxWidth(have).height(6.dp).background(ink))
    }
}

@Composable
private fun MissingCell(
    texture: CanvasTexture,
    missing: ToDraw,
    /** Whether its name is written under it, which helps where the character alone does not say what it is. */
    named: Boolean,
    onDraw: () -> Unit,
) {
    val code = missing.entry.codePoint
    val waiting = missing.waiting.size
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    contentDescription = "Draw ${missing.entry.name}" + if (waiting > 0) ", which $waiting more wait for" else ""
                }.clickable(role = Role.Button, onClick = onDraw)
                .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
            // The device's own letter, faint, says which character it is: it is no drawing of yours.
            BasicText(
                text = code?.let(::shown) ?: "·",
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 26.sp, color = texture.muted.toColor()),
            )
        }
        if (named) {
            BasicText(
                text = missing.entry.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = Typography.mono(sizeSp = 9.0).copy(color = texture.fg.toColor(), letterSpacing = 0.sp),
            )
        }
        if (waiting > 0) {
            BasicText(
                text = "+$waiting",
                style =
                    Typography
                        .mono(
                            sizeSp = 9.0,
                            weight = FontWeight.SemiBold,
                        ).copy(color = texture.fg.toColor(), letterSpacing = 0.sp),
            )
        }
    }
}

/** [code] as text to show: a combining mark on a dotted circle, so it has something to sit on. */
internal fun shown(code: Int): String {
    val text = if (code < SUPPLEMENTARY) code.toChar().toString() else "·"
    return if (code in COMBINING) "◌$text" else text
}

@Composable
private fun Words(
    texture: CanvasTexture,
    text: String,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    quiet: Boolean = false,
) {
    BasicText(
        text = text,
        style =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                color = (if (quiet) texture.muted else texture.fg).toColor(),
            ),
        modifier = modifier,
    )
}

@Composable
private fun Press(
    texture: CanvasTexture,
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .padding(vertical = 8.dp)
                .defaultMinSize(minHeight = 44.dp)
                .background(texture.ink.toColor())
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style =
                TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = texture.canvas.toColor(),
                ),
        )
    }
}

private const val GUTTER = 18
private const val CELL_DP = 58
private const val GLYPH_SP = 34f
private const val QUIET_FILL = 0.1f
private const val HALF_FILL = 0.4f
private const val SUPPLEMENTARY = 0x10000
private val COMBINING = 0x300..0x36F
