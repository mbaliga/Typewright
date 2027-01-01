// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import com.asoc.candlepunch.core.font.glyphset.GlyphSetEntry
import com.asoc.candlepunch.core.font.glyphset.GoogleGlyphSet
import com.asoc.candlepunch.core.font.glyphset.ToDraw
import com.asoc.candlepunch.project.GlyphSetEdits
import com.asoc.candlepunch.ui.project.blankNewProjectSpec
import kotlin.test.Test
import kotlin.test.assertEquals

/** The order in which Add letters offers what is left to draw. */
class LettersToDrawTest {
    @Test
    fun aNewFontIsOfferedItsAlphabetFirstAndAllThatIsLeftOnce() {
        val ufo = blankNewProjectSpec("Mine").masters.single().ufo
        val toDraw = GlyphSetEdits.coverage(ufo, GoogleGlyphSet.LATIN_CORE).toDraw
        val groups = inGroups(toDraw)
        assertEquals(listOf("a to z", "A to Z", "0 to 9"), groups.map { it.first }.take(3))
        assertEquals(('a'..'z').joinToString(""), groups.first().second.joinToString("") { it.entry.name })
        assertEquals(toDraw.map { it.entry.name }.sorted(), groups.flatMap { it.second }.map { it.entry.name }.sorted())
    }

    @Test
    fun aGroupThatIsDrawnIsNotThere() {
        val left = listOf(ToDraw(GlyphSetEntry("acutecomb", 0x301), listOf("aacute")), ToDraw(GlyphSetEntry("B", 'B'.code), emptyList()))
        assertEquals(listOf("A to Z", "Signs, accents and the rest"), inGroups(left).map { it.first })
    }
}
