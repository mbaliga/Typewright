// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.weights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.project.CopiedLetters
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.FontWeights
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.project.UnmatchedGlyph
import com.asoc.candlepunch.project.WeightMatch
import com.asoc.candlepunch.ui.check.ActionLink
import com.asoc.candlepunch.ui.check.GlyphMark
import com.asoc.candlepunch.ui.check.sentenceStyle
import com.asoc.candlepunch.ui.project.GlyphPathCache
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.ProjectText
import com.asoc.candlepunch.ui.shell.TwoPanes
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor
import kotlin.math.roundToInt

/** The drawn weights and the slider between them on one side, what does not match yet on the other. */
@Composable
internal fun WeightsView(
    texture: CanvasTexture,
    font: FontState,
    open: Master,
    actions: WeightsActions,
    onAdd: () -> Unit,
    onOpenGlyph: (String) -> Unit,
) {
    val partner = FontWeights.partnerOf(font, open)
    val word = remember(font) { font.defaultMaster?.let { ProjectFont.of(it).showWord(WORD) } }
    val match = remember(partner?.ufo?.glyphs, open.ufo.glyphs) { partner?.let { matchOf(font, open, it) } }
    val copied = remember(match) { match?.let { FontWeights.stillCopied(font, it.other) } }
    TwoPanes(
        main = { wide ->
            if (!wide) Said(texture, actions)
            for (master in font.masters.sortedBy { it.weight }) {
                WeightRow(texture, font, master, open = master.id == open.id, word = word, wide = wide, actions = actions)
            }
            if (partner != null && word != null) Between(texture, font, word, wide)
        },
        side = { wide ->
            if (wide) Said(texture, actions)
            if (match == null) OneWeight(texture, onAdd) else Matching(texture, match, copied, open, actions, onOpenGlyph)
        },
        spacing = 22.dp,
    )
}

/** [open] and [partner] matched with the weight the font opens on as the one that is right, whichever of the two is being looked at. */
private fun matchOf(
    font: FontState,
    open: Master,
    partner: Master,
): WeightMatch = if (open.id == font.defaultMaster?.id) FontWeights.match(open, partner) else FontWeights.match(partner, open)

@Composable
private fun Said(
    texture: CanvasTexture,
    actions: WeightsActions,
) {
    val said = actions.said ?: return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicText(said, style = sentenceStyle(texture.fg.toColor()))
        if (actions.canUndo) ActionLink("Undo", texture, onClick = actions::undo)
    }
}

/** One drawn weight: the word in it, large, over its name. A press opens it: every page then shows it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightRow(
    texture: CanvasTexture,
    font: FontState,
    master: Master,
    open: Boolean,
    word: String?,
    wide: Boolean,
    actions: WeightsActions,
) {
    val alone = font.masters.size == 1
    val said = if (alone || open) "${master.styleName}, open" else "${master.styleName}. Press to open it"
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = said
                }.clickable(enabled = !open) { actions.open(master) },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (word != null) {
            ProjectText(
                font = remember(master) { ProjectFont.of(master) },
                text = word,
                sizeSp = if (wide) 104f else 50f,
                color = texture.ink.toColor(),
                shrinkToFit = true,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            val name: @Composable (Boolean) -> Unit =
                { ink ->
                    BasicText(
                        text = "${master.styleName} ${master.weight}",
                        style =
                            sentenceStyle(
                                if (ink) texture.canvas.toColor() else texture.fg.toColor(),
                                size = 12.5,
                                weight = FontWeight(master.shownWeight()),
                            ),
                        modifier =
                            if (ink) {
                                Modifier.background(texture.ink.toColor()).padding(horizontal = 7.dp, vertical = 4.dp)
                            } else {
                                Modifier.padding(vertical = 4.dp)
                            },
                    )
                }
            name(open && !alone)
            if (!alone && master.id == font.defaultMaster?.id) {
                BasicText("The font opens on this one", style = sentenceStyle(texture.muted.toColor(), size = 11.5))
            } else if (open && !alone) {
                ActionLink("Open the font on this one", texture, onClick = { actions.openOn(master) })
                ActionLink("Remove", texture, onClick = { actions.remove(master) })
            }
        }
    }
}

/** A word at any weight between the lightest and the heaviest, as the finished font will draw it, and the slider that sets it. */
@Composable
private fun Between(
    texture: CanvasTexture,
    font: FontState,
    word: String,
    wide: Boolean,
) {
    val lightest = font.masters.minOf { it.weight }
    val heaviest = font.masters.maxOf { it.weight }
    var chosen by rememberSaveable(lightest, heaviest) { mutableStateOf(((lightest + heaviest) / 2.0).roundToInt()) }
    val few =
        remember(font) {
            val codes = word.mapTo(HashSet()) { it.code }
            val names =
                font.masters.flatMapTo(HashSet()) { m ->
                    m.ufo.glyphs
                        .filter { g -> g.unicodes.any { it in codes } }
                        .map { it.name }
                }
            FontWeights.only(font, names)
        }
    val blend = remember(few, chosen) { FontWeights.at(few, chosen.toDouble()) } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ProjectText(
            font = remember(blend) { ProjectFont(blend.master) },
            text = word,
            sizeSp = if (wide) 104f else 50f,
            color = texture.ink.toColor(),
            shrinkToFit = true,
        )
        BasicText(sliderWords(chosen), style = sentenceStyle(texture.fg.toColor(), weight = FontWeight.SemiBold))
        WeightSlider(texture, font.masters.map { it.weight }.sorted(), chosen, onChoose = { chosen = it })
        if (blend.held.isNotEmpty()) {
            val one = blend.held.size == 1
            BasicText(
                text = "${blend.held.joinToString(
                    " ",
                )} ${if (one) "jumps" else "jump"} from one weight to the other until ${if (one) "it matches" else "they match"}.",
                style = sentenceStyle(texture.muted.toColor(), size = 11.5),
            )
        }
    }
}

/** What a font of one weight could have, and the way to it. */
@Composable
private fun OneWeight(
    texture: CanvasTexture,
    onAdd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            text = "Draw a second weight and the font has every weight between the two.",
            style = sentenceStyle(texture.fg.toColor(), size = 14.0),
        )
        ActionLink("Add a weight", texture, onClick = onAdd)
    }
}

/** How the open weight stands against its partner, and each letter that does not match, with why. */
@Composable
private fun Matching(
    texture: CanvasTexture,
    match: WeightMatch,
    copied: CopiedLetters?,
    open: Master,
    actions: WeightsActions,
    onOpenGlyph: (String) -> Unit,
) {
    val fg = texture.fg.toColor()
    var all by remember { mutableStateOf(false) }
    val outOfStep = match.unmatched.count { it.linesUp }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(matchWords(match, copied), style = sentenceStyle(fg, size = 14.0, weight = FontWeight.SemiBold))
        if (match.unmatched.isNotEmpty()) {
            BasicText(
                text = "A letter matches when both weights draw it with the same points in the same order. Press one to open it in Draw.",
                style = sentenceStyle(texture.muted.toColor(), size = 11.5),
            )
        }
        if (outOfStep > 0) {
            ActionLink(
                if (outOfStep ==
                    1
                ) {
                    "Line up 1 letter"
                } else {
                    "Line up $outOfStep letters"
                },
                texture,
                onClick = { actions.lineUp(match) },
            )
        }
        Missing(texture, "Only in ${match.reference.styleName}", match.onlyInReference)
        Missing(texture, "Only in ${match.other.styleName}", match.onlyInOther)
        // The letters that need a hand first: the others go with one press.
        val letters = remember(match) { match.unmatched.sortedBy { it.linesUp } }
        val shown = if (all) letters else letters.take(FIRST_LETTERS)
        Column {
            for (letter in shown) UnmatchedRow(texture, match, letter, open, onOpenGlyph)
        }
        if (shown.size < letters.size) ActionLink("Show all ${letters.size}", texture, onClick = { all = true })
    }
}

@Composable
private fun Missing(
    texture: CanvasTexture,
    label: String,
    names: List<String>,
) {
    if (names.isEmpty()) return
    val more = names.size - MOST_NAMES
    BasicText(
        text = "$label: ${names.take(MOST_NAMES).joinToString(" ")}${if (more > 0) " and $more more" else ""}",
        style = sentenceStyle(texture.fg.toColor(), size = 11.5),
    )
}

/** One letter in both weights, side by side, and why the two do not blend. A press opens it in Draw. */
@Composable
private fun UnmatchedRow(
    texture: CanvasTexture,
    match: WeightMatch,
    letter: UnmatchedGlyph,
    open: Master,
    onOpenGlyph: (String) -> Unit,
) {
    val ink = texture.ink.toColor()
    val reason = problemLine(letter.problems, match.reference.styleName)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "${letter.glyph}: $reason. Opens it in ${open.styleName}"
                }.clickable { onOpenGlyph(letter.glyph) }
                .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (master in listOf(match.reference, match.other)) {
            GlyphMark(
                glyph = remember(master, letter) { master.ufo.glyphs.firstOrNull { it.name == letter.glyph } },
                unitsPerEm = master.ufo.fontInfo.unitsPerEm ?: 1000,
                paths = remember(master, letter) { GlyphPathCache() },
                color = ink,
                sizeDp = 30.dp,
                boxWidth = 34.dp,
                boxHeight = 38.dp,
            )
        }
        Box(Modifier.weight(1f)) {
            Column {
                BasicText(letter.glyph, style = Typography.mono(sizeSp = 11.0).copy(color = texture.fg.toColor(), letterSpacing = 0.sp))
                BasicText(reason, style = sentenceStyle(texture.muted.toColor(), size = 11.5))
            }
        }
    }
}

private const val WORD = "Hamburgefonstiv"
private const val FIRST_LETTERS = 24
private const val MOST_NAMES = 20
