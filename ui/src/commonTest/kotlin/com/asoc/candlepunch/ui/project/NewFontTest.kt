// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.scripts.sheets.PaperSize
import com.asoc.candlepunch.scripts.sheets.PrintScript
import com.asoc.candlepunch.scripts.sheets.SheetLayout
import com.asoc.candlepunch.ui.draw.letterOf
import com.asoc.candlepunch.ui.shell.nothingDrawn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a font made from nothing starts with, and when the app stops saying that it has no letters. */
class NewFontTest {
    @Test
    fun aNewFontIsDrawnBetweenTheLinesOfThePrintedSheets() {
        val lines =
            SheetLayout
                .of(PaperSize.A4, PrintScript.LATIN)
                .guides.lines
                .map { it.y }
        val info =
            blankNewProjectSpec("Mine")
                .masters
                .single()
                .ufo.fontInfo
        assertEquals(lines.toSet(), setOf(info.descender, 0, info.xHeight, info.capHeight))
        assertEquals(info.capHeight, info.ascender, "the sheets have one line for both")
        // The room between lines is its own matter: 120% of the em, the same for every program that reads the font.
        assertEquals(1200, checkNotNull(info.openTypeHheaAscender) - checkNotNull(info.openTypeHheaDescender))
        assertEquals(info.openTypeHheaAscender to info.openTypeHheaDescender, info.openTypeOS2TypoAscender to info.openTypeOS2TypoDescender)
    }

    private fun font(vararg glyphs: Glyph): FontState {
        val ufo = blankNewProjectSpec("Mine").masters.single().ufo
        val drawn = ufo.copy(glyphs = glyphs.toList())
        return FontState(listOf(Master("regular", "a.ufo", "Regular", isDefault = true, ufo = drawn)), emptyMap())
    }

    @Test
    fun aLetterThatWasOnlyOpenedIsNotDrawn() {
        val opened = Glyph("a", 600, emptyList(), unicodes = listOf('a'.code))
        assertTrue(nothingDrawn(font()))
        assertTrue(nothingDrawn(font(opened)))
        val made = opened.copy(components = listOf(GlyphComponent("b")))
        assertFalse(nothingDrawn(font(opened, made)))
    }

    @Test
    fun aLetterIsCalledWhatAPersonCallsIt() {
        fun called(
            name: String,
            code: Int?,
        ) = letterOf(Glyph(name, 600, emptyList<Contour>(), unicodes = listOfNotNull(code)))
        assertEquals("7", called("seven", '7'.code))
        assertEquals("space", called("space", ' '.code), "nothing to see, so its name")
        assertEquals("f_i", called("f_i", null))
    }
}
