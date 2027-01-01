// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

/**
 * What one undo or redo did: the [label] of the edit it took back or brought back, and the [letters] that changed with it, in the font's order.
 * An edit that added or removed a whole weight, or changed no letter at all (kerning, the font's names), names none.
 */
data class HistoryStep(
    val label: String,
    val letters: List<GlyphRef>,
) {
    /** `Undone: Nudge in n, Bold`: what happened, for a page that does not show it. [font] is the font after the step. */
    fun said(
        undone: Boolean,
        font: FontState,
    ): String {
        val weights = letters.mapTo(LinkedHashSet()) { it.master }
        val where =
            when {
                letters.isEmpty() -> ""
                letters.size == 1 -> " in ${letters.single().glyph}"
                else -> " in ${letters.size} letters"
            }
        val weight =
            weights
                .singleOrNull()
                ?.takeIf { font.masters.size > 1 }
                ?.let(font::master)
                ?.styleName
        return (if (undone) "Undone: " else "Done again: ") + label + where + (weight?.let { ", $it" } ?: "") + "."
    }

    internal companion object {
        fun between(
            label: String,
            before: FontState,
            after: FontState,
        ): HistoryStep {
            val sameWeights = before.masters.mapTo(HashSet()) { it.id } == after.masters.mapTo(HashSet()) { it.id }
            if (!sameWeights) return HistoryStep(label, emptyList())
            val letters =
                after.masters.flatMap { master ->
                    val old = before.master(master.id)?.ufo?.glyphs
                    val now = master.ufo.glyphs
                    if (old == null || old === now) {
                        emptyList()
                    } else {
                        val were = old.associateBy { it.name }
                        val names = now.mapTo(HashSet()) { it.name }
                        now.filter { glyph -> were[glyph.name].let { it !== glyph && it != glyph } }.map { GlyphRef(master.id, it.name) } +
                            old.filter { it.name !in names }.map { GlyphRef(master.id, it.name) }
                    }
                }
            val approved = (before.locks.keys + after.locks.keys).filter { before.locks[it] != after.locks[it] && it !in letters }
            return HistoryStep(label, letters + approved)
        }
    }
}
