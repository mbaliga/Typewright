// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.space

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.core.font.spacing.BearingSuggestion
import com.asoc.candlepunch.core.font.spacing.KernSuggestion
import com.asoc.candlepunch.core.font.spacing.KerningProposal
import com.asoc.candlepunch.core.font.spacing.OpticalSpacing
import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.project.KerningGroups
import com.asoc.candlepunch.project.ScanSpacing
import com.asoc.candlepunch.qa.report.oneWidthForAll
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.ProjectText
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** What the font's own letters suggest, measured once for the drawings as they stand. */
internal class SpacingSuggestions(
    val kerning: KerningProposal,
    val bearings: List<BearingSuggestion>,
    val measured: Boolean,
) {
    companion object {
        fun of(font: ProjectFont): SpacingSuggestions {
            val info = font.ufo.fontInfo
            val spacing = OpticalSpacing(font.glyphs, font.ufo.kerningInfo, font.unitsPerEm, info.xHeight, info.capHeight)
            val drawn = font.glyphs.filter { it.components.isEmpty() && it.contours.isNotEmpty() }
            val letters = drawn.filter { glyph -> glyph.unicodes.any { it in 'a'.code..'z'.code || it in 'A'.code..'Z'.code } }
            return SpacingSuggestions(
                spacing.kerning(),
                spacing.bearings(letters.map { it.name }).filter { it.changes },
                spacing.lowercaseWhite != null || spacing.capitalWhite != null,
            )
        }
    }
}

/**
 * Spacing and kerning suggested from the white between the font's own letters: the words that show it, set as the font is and as it would
 * be, what would change in numbers, and one press to have it. Nothing changes until then, and it is one undo step.
 */
@Composable
internal fun SpaceSuggestPanel(
    font: ProjectFont,
    texture: CanvasTexture,
    editable: Boolean,
    onKerning: (UfoKerning) -> Unit,
    onBearings: (List<BearingSuggestion>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var keepSet by remember { mutableStateOf(true) }
    val suggested by produceState<SpacingSuggestions?>(null, font) {
        value =
            withContext(Dispatchers.Default) { SpacingSuggestions.of(font) }
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val found = suggested
        if (found == null) {
            SpaceSentence("Measuring the letters…", texture, muted = true)
            return@Column
        }
        if (!found.measured) {
            SpaceSentence(
                "Draw an n or an H first. The white between two of them is what everything else is measured against.",
                texture,
                bold = true,
            )
            return@Column
        }
        val boxed = remember(font) { oneWidthForAll(font.ufo) != null }
        val fresh = remember(font) { fromTheShapes(font) }
        if (boxed) {
            SpaceLabel("Not spaced yet", texture)
            SpaceSentence(
                "Every letter still has the width of its box. Give each one the room its shape needs first; the rest is measured from that.",
                texture,
            )
            SpaceAction("Space the letters by their shapes", texture, enabled = editable && fresh.isNotEmpty()) { onBearings(fresh) }
        }
        val now = font.ufo.kerningInfo
        val next = remember(found, now, keepSet) { found.kerning.appliedTo(now, keepSet) }
        val changed =
            remember(found, now, keepSet) { found.kerning.pairs.filter { !keepSet || now.kerning[it.first]?.get(it.second) == null } }
        val kerned = remember(font, next) { ProjectFont(font.master.copy(ufo = font.ufo.copy(kerningInfo = next))) }
        val sample = remember(font) { SAMPLE_WORDS.filter(font::canSet).take(SAMPLE_COUNT).joinToString(" ") }

        SpaceLabel("Kerning", texture)
        if (sample.isNotEmpty()) {
            SpaceLabel("Now", texture, modifier = Modifier.padding(top = 6.dp))
            ProjectText(font, sample, sizeSp = SAMPLE_SP, color = texture.muted.toColor(), wrap = true)
            SpaceLabel("Suggested", texture, modifier = Modifier.padding(top = 6.dp))
            ProjectText(kerned, sample, sizeSp = SAMPLE_SP, color = texture.ink.toColor(), wrap = true)
        }
        SpaceSentence(kerningSentence(changed, next), texture, muted = true)
        if (now.kerning.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpaceChip("Keep my values", on = keepSet, texture = texture) { keepSet = true }
                SpaceChip("Replace them", on = !keepSet, texture = texture) { keepSet = false }
            }
        }
        SpaceAction("Use this kerning", texture, enabled = editable && (changed.isNotEmpty() || next != now)) { onKerning(next) }

        SpaceLabel("Side bearings", texture, modifier = Modifier.padding(top = 16.dp))
        SpaceSentence(bearingSentence(found.bearings), texture, muted = true)
        SpaceAction("Even the side bearings", texture, enabled = editable && found.bearings.isNotEmpty()) { onBearings(found.bearings) }
        if (!boxed) {
            SpaceAction("Start again from the shapes", texture, enabled = editable && fresh.isNotEmpty()) { onBearings(fresh) }
            SpaceSentence("Gives every letter new sides from its drawing alone. Undo brings yours back.", texture, muted = true)
        }
    }
}

/** The sides every letter would get from its shape alone ([ScanSpacing]), where they are not the ones it has. */
internal fun fromTheShapes(font: ProjectFont): List<BearingSuggestion> {
    val suggested = ScanSpacing.suggested(font.ufo)
    return font.glyphs
        .mapNotNull { glyph ->
            val now = ScanSpacing.sidesOf(glyph) ?: return@mapNotNull null
            val sides = suggested[glyph.name] ?: return@mapNotNull null
            BearingSuggestion(glyph.name, now.left, now.right, sides.left, sides.right)
        }.filter { it.changes }
}

/** What using the kerning would do, in numbers, with the pairs it moves most. */
internal fun kerningSentence(
    changed: List<KernSuggestion>,
    next: UfoKerning,
): String {
    if (changed.isEmpty()) return "Every pair is as the letters ask. Nothing to change."
    val groups = next.groups.keys.count { KerningGroups.sideOf(it) != null }
    val most =
        changed
            .sortedByDescending { abs(it.suggested - it.now) }
            .distinctBy { it.first }
            .take(MOST_SHOWN)
            .joinToString(
                " · ",
            ) { "${KerningGroups.displayName(it.first)} ${KerningGroups.displayName(it.second)} ${signed(it.suggested)}" }
    val pairs = if (changed.size == 1) "1 pair" else "${changed.size} pairs"
    return "$pairs, in $groups groups. The most: $most. Accented letters share their letter's values, and no two letters touch."
}

/** Which letters would get other sides, and by how much. */
internal fun bearingSentence(bearings: List<BearingSuggestion>): String {
    if (bearings.isEmpty()) return "The sides are as even as the white between two n's. Nothing to change."
    val shown =
        bearings.take(BEARINGS_SHOWN).joinToString(" · ") {
            "${it.glyph} ${signed(it.suggestedLeft - it.left)} ${signed(it.suggestedRight - it.right)}"
        }
    val more = if (bearings.size > BEARINGS_SHOWN) " and ${bearings.size - BEARINGS_SHOWN} more" else ""
    return "Left and right, in units: $shown$more. Do this before the kerning."
}

private fun signed(units: Int): String =
    when {
        units > 0 -> "+$units"
        units < 0 -> "−${-units}"
        else -> "0"
    }

private val SAMPLE_WORDS =
    listOf("AVATAR", "Type", "Water", "Yolk", "flows", "Loft", "Tokyo", "LAVA", "very", "away", "ragged", "nonna", "HOOT", "no")
private const val SAMPLE_COUNT = 6
private const val SAMPLE_SP = 30f
private const val MOST_SHOWN = 4
private const val BEARINGS_SHOWN = 8
