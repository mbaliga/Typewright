// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.spacing.FirstSpacing
import com.asoc.candlepunch.core.font.spacing.LetterSides
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.outlineBounds

/**
 * The spacing of letters that come from a sheet. Every box of a sheet is as wide as the next, so an i arrived as wide as an m and the words it
 * made were full of holes. A letter now gets the sides its shape asks for ([FirstSpacing]) as it is accepted, and the ones before it follow,
 * since the n that the others are measured by may be the last to arrive. A letter whose sides the person has set is theirs and stays.
 */
object ScanSpacing {
    /** The sides that suit each drawn letter of [ufo] by its shape, by name; none for a glyph with nothing drawn or built from others. */
    fun suggested(ufo: UfoProject): Map<String, LetterSides> {
        val info = ufo.fontInfo
        val spacing = FirstSpacing(ufo.glyphs, info.unitsPerEm?.takeIf { it > 0 } ?: DEFAULT_EM, info.xHeight, info.capHeight)
        return ufo.glyphs
            .filter { it.components.isEmpty() }
            .mapNotNull { glyph ->
                spacing.sides(glyph.name)?.let { glyph.name to it }
            }.toMap()
    }

    /** [glyph] moved and widened so that it has [sides]. */
    fun withSides(
        glyph: Glyph,
        sides: LetterSides,
    ): Glyph {
        val bounds = glyph.outlineBounds() ?: return glyph
        return GlyphShape.shiftX(glyph, sides.left - bounds.xMin).copy(advanceWidth = sides.left + bounds.xMax - bounds.xMin + sides.right)
    }

    /** What accepting a letter does to the spacing: the [letter] with its sides, and the [others] that follow it with their new ones. */
    data class Placed(
        val letter: Glyph,
        val others: List<Glyph> = emptyList(),
    )

    /**
     * Places [letter], fresh from its box, among the letters of [ufo]. One that has an outline there already keeps the sides the person gave
     * it: the new outline goes where the old one stood, in the same width.
     */
    fun place(
        ufo: UfoProject,
        letter: Glyph,
    ): Placed {
        val before = suggested(ufo)
        val old = ufo.glyphs.firstOrNull { it.name == letter.name }
        val standing = old?.outlineBounds()
        if (old != null && standing != null && sidesOf(old) != before[old.name]) {
            val drawn = letter.outlineBounds() ?: return Placed(letter)
            return Placed(GlyphShape.shiftX(letter, standing.xMin - drawn.xMin).copy(advanceWidth = old.advanceWidth))
        }
        val after = suggested(ufo.copy(glyphs = ufo.glyphs.filterNot { it.name == letter.name } + letter))
        val sides = after[letter.name] ?: return Placed(letter)
        val following =
            ufo.glyphs
                .filter {
                    it.name != letter.name && before[it.name] != null && sidesOf(it) == before[it.name] &&
                        after[it.name] != before[it.name]
                }.mapNotNull { glyph -> after[glyph.name]?.let { withSides(glyph, it) } }
        return Placed(withSides(letter, sides), following)
    }

    /** The two sides [glyph] has, or null when nothing is drawn on it. */
    fun sidesOf(glyph: Glyph): LetterSides? = glyph.outlineBounds()?.let { LetterSides(it.xMin, glyph.advanceWidth - it.xMax) }

    private const val DEFAULT_EM = 1000
}
