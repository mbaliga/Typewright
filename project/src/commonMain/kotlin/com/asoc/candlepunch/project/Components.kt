// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.flattened
import com.asoc.candlepunch.core.geometry.placedContours

/**
 * Keeps glyphs that are built from other glyphs true to them: change E, and É, Ê and Ë follow in the same step.
 *
 * What follows a changed part:
 * - the outline, always;
 * - where the other parts sit: a mark stays on its letter's anchor when the anchor moves, and moves sideways with a letter whose whole
 *   drawing moved (a changed side bearing);
 * - the advance width, where the glyph had the width of its first part, unmoved: É is as wide as E for as long as nobody says otherwise;
 * - the anchors, by the same amounts, so a second mark still lands on the first.
 *
 * A glyph whose part is removed keeps its drawing and becomes a drawing of its own.
 */
internal object Components {
    /**
     * [after], one master's glyphs, with every built glyph brought up to date with what changed since [before], and the names of those that
     * changed for it. [renamed] says which old name is which new one.
     */
    fun follow(
        before: List<Glyph>,
        after: List<Glyph>,
        renamed: Map<String, String> = emptyMap(),
    ): Pair<List<Glyph>, Set<String>> {
        if (before === after || after.none { it.components.isNotEmpty() }) return after to emptySet()
        val old = before.associateBy { renamed[it.name] ?: it.name }
        val now = after.associateByTo(LinkedHashMap()) { it.name }
        val changed = HashSet<String>()
        for (glyph in after) if (old[glyph.name] !== glyph) changed += glyph.name
        for (name in old.keys) if (name !in now) changed += name
        if (changed.isEmpty()) return after to emptySet()

        val followed = LinkedHashSet<String>()
        val settled = HashSet<String>()

        fun settle(name: String): Glyph? {
            val glyph = now[name] ?: return null
            if (glyph.components.isEmpty() || !settled.add(name)) return glyph
            val named = glyph.copy(components = glyph.components.map { it.copy(base = renamed[it.base] ?: it.base) })
            named.components.forEach { settle(it.base) }
            val updated =
                when {
                    named.components.any { it.base !in now } -> named.flattened()
                    named.components.any { it.base in changed } || name in changed -> rebuilt(named, old, now)
                    else -> glyph
                }
            if (updated != glyph) {
                now[name] = updated
                changed += name
                followed += name
            }
            return updated
        }
        after.forEach { settle(it.name) }
        return if (followed.isEmpty()) after to emptySet() else after.map { now.getValue(it.name) } to followed
    }

    private fun rebuilt(
        glyph: Glyph,
        old: Map<String, Glyph>,
        now: Map<String, Glyph>,
    ): Glyph {
        val first = glyph.components.first()
        val letterBefore = old[first.base]
        val letter = now.getValue(first.base)
        // How far the letter's whole drawing moved sideways, when that is all that happened to it.
        val slid = letterBefore?.let { GlyphShape.translationDx(it, letter) } ?: 0
        val marks =
            glyph.components.drop(1).map { mark ->
                val markBefore = old[mark.base] ?: return@map mark
                attachedMove(letterBefore, letter, markBefore, now.getValue(mark.base), first, mark) ?: mark.moved(slid, 0)
            }
        val components = listOf(first) + marks
        val contours = placedContours(components, now::get) ?: return glyph.flattened()
        val keepsWidth = letterBefore != null && glyph.advanceWidth == letterBefore.advanceWidth && first.xOffset == 0.0 && first.movesOnly
        val lifted = marks.lastOrNull()?.let { new -> glyph.components.last().let { was -> (new.yOffset - was.yOffset).toInt() } } ?: 0
        return glyph.copy(
            components = components,
            contours = contours,
            advanceWidth = if (keepsWidth) letter.advanceWidth else glyph.advanceWidth,
            anchors =
                glyph.anchors.map {
                    it.copy(
                        point =
                            it.point.copy(
                                x = it.point.x + slid,
                                y =
                                    it.point.y + if (it.name == "top") lifted else 0,
                            ),
                    )
                },
        )
    }

    /**
     * [mark] moved so that it still sits on the letter's anchor the way it did before, or null when the two share no anchor (the letter's
     * `top` with the mark's `_top`) or one of them is new.
     */
    private fun attachedMove(
        letterBefore: Glyph?,
        letter: Glyph,
        markBefore: Glyph,
        mark: Glyph,
        placedLetter: GlyphComponent,
        placedMark: GlyphComponent,
    ): GlyphComponent? {
        if (letterBefore == null || !placedMark.movesOnly || !placedLetter.movesOnly) return null
        for (own in mark.anchors) {
            if (!own.name.startsWith("_")) continue
            val name = own.name.drop(1)
            val from = letterBefore.anchors.find { it.name == name } ?: continue
            val to = letter.anchors.find { it.name == name } ?: continue
            val ownBefore = markBefore.anchors.find { it.name == own.name } ?: continue
            return placedMark.moved(
                (to.point.x - from.point.x) - (own.point.x - ownBefore.point.x),
                (to.point.y - from.point.y) - (own.point.y - ownBefore.point.y),
            )
        }
        return null
    }
}
