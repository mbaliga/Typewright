// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.Glyph
import kotlin.math.roundToInt

/**
 * The space between words, which nobody draws and every font needs: a sheet has no box for it, so a font made from scans had none, and
 * text set in it ran together or fell back to another font's space.
 *
 * Its width is a rule of our own, not a standard (docs/OPEN_QUESTIONS.md 261): a share of the font's own n, else of its o, else of its H,
 * else of the em. The shares are the middle ones over the published fonts we measured. It is a place to start, and Space is where it is set.
 */
object SpaceGlyph {
    const val NAME = "space"
    const val CODE = 0x20

    /** The space of [ufo] under whichever name it goes by, or null when the font has none. */
    fun of(ufo: UfoProject): Glyph? = ufo.glyphs.firstOrNull { it.name == NAME } ?: ufo.glyphs.firstOrNull { CODE in it.unicodes }

    /** How wide a space suits the letters [ufo] has. */
    fun suggestedWidth(ufo: UfoProject): Int {
        for ((letter, share) in SHARES) {
            val drawn = ufo.glyphs.firstOrNull { it.name == letter && (it.contours.isNotEmpty() || it.components.isNotEmpty()) } ?: continue
            if (drawn.advanceWidth > 0) return (drawn.advanceWidth * share).roundToInt()
        }
        return ((ufo.fontInfo.unitsPerEm?.takeIf { it > 0 } ?: DEFAULT_EM) * SHARE_OF_EM).roundToInt()
    }

    /**
     * What the space needs once [letter] is in [master], or null for nothing. A font with none gets one. One that is still as wide as we
     * suggested follows the letters as they arrive, since a font's first letter may be a T; one the person has set, or locked, is theirs.
     * [moved] are the letters whose widths change in the same step.
     */
    fun keepingUp(
        master: Master,
        letter: Glyph,
        locked: Boolean,
        moved: List<Glyph> = emptyList(),
    ): FontCommand? {
        if (letter.name == NAME || CODE in letter.unicodes) return null
        val ufo = master.ufo
        val arrived = moved + letter
        val others = ufo.glyphs.filterNot { glyph -> arrived.any { it.name == glyph.name } }
        val suggested = suggestedWidth(ufo.copy(glyphs = others + arrived))
        val space = of(ufo) ?: return AddGlyph(master.id, Glyph(NAME, suggested, emptyList(), unicodes = listOf(CODE)))
        if (locked || space.advanceWidth == suggested || space.advanceWidth != suggestedWidth(ufo)) return null
        return SetAdvance(GlyphRef(master.id, space.name), suggested)
    }

    /** Letters in the order they are asked, with the share of each one's width that a space takes. */
    private val SHARES = listOf("n" to 0.42, "o" to 0.42, "H" to 0.33)
    private const val SHARE_OF_EM = 0.25
    private const val DEFAULT_EM = 1000
}
