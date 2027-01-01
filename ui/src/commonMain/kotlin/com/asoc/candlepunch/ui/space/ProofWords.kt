// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.space

import com.asoc.candlepunch.ui.project.ProjectFont

/**
 * Words for Space's proof. A control string has no space between words in it, and spacing is judged in reading, so the proof sets a sentence:
 * the pangram once every letter of it is drawn, until then whichever of a list of plain words the drawn letters can spell.
 */
internal object ProofWords {
    const val PANGRAM = "Sphinx of black quartz, judge my vow."

    /** What [font] can be proofed with, or null while it spells fewer than two of the words. */
    fun sentence(font: ProjectFont): String? {
        if (font.draws(PANGRAM)) return PANGRAM
        return WORDS
            .filter { font.draws(it) }
            .take(MOST)
            .takeIf { it.size > 1 }
            ?.joinToString(" ")
    }

    /** Every one of the words [font] can spell, run on as a paragraph, or null while there are too few to fill a couple of lines. */
    fun paragraph(font: ProjectFont): String? =
        WORDS.filter { font.draws(it) && it.first().isLowerCase() }.takeIf { it.size >= PARAGRAPH }?.joinToString(" ")

    private fun ProjectFont.draws(text: String): Boolean = text.all { it == ' ' || glyphFor(it)?.contours?.isNotEmpty() == true }

    /** Words of few letters first, in the order the Workbook has the letters drawn: n and o, then what is built from them. */
    private val WORDS =
        (
            "no on noon hon nun unto hum mud dub bud pub hound mound bound pond hood bond moon upon " +
                "had band hand add dap pan nap bee end men need open then the tone note deep hope home " +
                "in it is this thin mist list till fit fill river over even save wave year very lazy " +
                "HO OHO HOOD THE TO NOT HOT TOE ONE HERE THERE"
        ).split(' ')

    private const val MOST = 14
    private const val PARAGRAPH = 20
}
