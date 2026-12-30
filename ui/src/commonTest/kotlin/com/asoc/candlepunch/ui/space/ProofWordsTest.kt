// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.space

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The proof is set in words the font can spell, never in ones with letters missing. */
class ProofWordsTest {
    private fun fontOf(
        letters: String,
        drawn: Boolean = true,
    ) = SpaceFixtures.font(letters.map { SpaceFixtures.glyph(it.toString(), it, 500, drawn = drawn) })

    @Test
    fun theWordsAreTheOnesTheDrawnLettersSpell() {
        assertEquals("no on noon", ProofWords.sentence(fontOf("no")))
        assertEquals("no on noon hon", ProofWords.sentence(fontOf("noh")))
        assertNull(ProofWords.sentence(fontOf("n")), "one letter spells nothing")
        assertNull(ProofWords.sentence(fontOf("no", drawn = false)), "a letter that is there and not drawn does not count")
    }

    @Test
    fun aParagraphWaitsForEnoughWords() {
        assertNull(ProofWords.paragraph(fontOf("noh")))
        val words = ProofWords.paragraph(fontOf("nohmudbpaetvrsilfwy"))?.split(' ').orEmpty()
        assertTrue(words.size >= 20 && "river" in words && "zoo" !in words && "HOOD" !in words, "$words")
    }

    @Test
    fun aFontWithEveryLetterIsProofedWithThePangram() {
        val letters =
            ProofWords.PANGRAM
                .filter { it != ' ' }
                .toSet()
                .joinToString("")
        assertEquals(ProofWords.PANGRAM, ProofWords.sentence(fontOf(letters)))
    }
}
