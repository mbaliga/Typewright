// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.polygonContour
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The space a scanned font is given: there from the first letter, following the letters while nobody has set it, and the person's once they have. */
class SpaceGlyphTest {
    private fun letter(
        character: Char,
        width: Int,
    ) = Glyph(
        character.toString(),
        width,
        listOf(polygonContour(listOf(Point(50, 0), Point(150, 0), Point(150, 480), Point(50, 480)), CurveFormat.CUBIC)),
        unicodes = listOf(character.code),
    )

    private fun blank() =
        Fixtures.fontState(Fixtures.master(ufo = UfoProject(fontInfo = UfoFontInfo(unitsPerEm = 1000), glyphs = emptyList())))

    private var font: FontState = blank()
    private val master: Master get() = font.masters.first()
    private val space get() = SpaceGlyph.of(master.ufo)

    private fun does(command: FontCommand) {
        val (result, state) = FontCommandEngine.applyWithState(font, command, Fixtures.EPOCH)
        assertIs<EditResult.Applied>(result)
        font = state
    }

    /** Puts [glyph] in the font the way Trace does, with whatever the space needs then. */
    private fun arrives(
        glyph: Glyph,
        locked: Boolean = false,
    ) {
        val follows = SpaceGlyph.keepingUp(master, glyph, locked)
        does(Batch("Accept trace", listOfNotNull(AddGlyph(master.id, glyph), follows)))
    }

    @Test
    fun theFirstLetterBringsASpaceAndItFollowsTheOnesThatSayMore() {
        arrives(letter('T', 580))
        assertEquals(listOf(0x20), assertNotNull(space).unicodes)
        assertEquals(250, space?.advanceWidth, "a T says nothing about it, so a quarter of the em")
        arrives(letter('H', 700))
        assertEquals(231, space?.advanceWidth)
        arrives(letter('o', 540))
        assertEquals(227, space?.advanceWidth)
        arrives(letter('n', 560))
        assertEquals(235, space?.advanceWidth)
        arrives(letter('x', 500))
        assertEquals(235, space?.advanceWidth, "an x changes nothing")
        assertEquals(1, master.ufo.glyphs.count { SpaceGlyph.CODE in it.unicodes })
    }

    @Test
    fun aSpaceThePersonHasSetStaysAsItIs() {
        arrives(letter('H', 700))
        does(SetAdvance(GlyphRef(master.id, "space"), 300))
        arrives(letter('n', 560))
        assertEquals(300, space?.advanceWidth)
    }

    @Test
    fun aLockedSpaceIsNotTouchedWhateverItsWidth() {
        arrives(letter('H', 700))
        assertNull(SpaceGlyph.keepingUp(master, letter('n', 560), locked = true))
        arrives(letter('n', 560), locked = true)
        assertEquals(231, space?.advanceWidth)
    }

    @Test
    fun aSpaceUnderAnotherNameCountsAndASpaceDrawnBringsNoSecond() {
        does(AddGlyph(master.id, Glyph("spacer", 333, emptyList(), unicodes = listOf(0x20))))
        arrives(letter('n', 560))
        assertEquals(listOf("spacer", "n"), master.ufo.glyphs.map { it.name })
        font = blank()
        assertNull(SpaceGlyph.keepingUp(master, Glyph("space", 250, emptyList(), unicodes = listOf(0x20)), locked = false))
    }
}
