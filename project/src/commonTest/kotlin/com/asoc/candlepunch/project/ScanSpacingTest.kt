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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Letters that arrive one by one from boxes that are all as wide as each other, accepted the way Trace does it. */
class ScanSpacingTest {
    /** [char] in the middle of a box 700 wide, which is all a sheet knows about its spacing. */
    private fun boxed(
        char: Char,
        vararg outline: Pair<Int, Int>,
    ): Glyph {
        val dx = 350 - (outline.minOf { it.first } + outline.maxOf { it.first }) / 2
        val contour = polygonContour(outline.map { (x, y) -> Point(x + dx, y) }, CurveFormat.CUBIC)
        return Glyph(char.toString(), 700, listOf(contour), unicodes = listOf(char.code))
    }

    private val i = boxed('i', 0 to 0, 80 to 0, 80 to 500, 0 to 500)
    private val n = boxed('n', 0 to 0, 80 to 0, 80 to 420, 240 to 420, 240 to 0, 320 to 0, 320 to 500, 0 to 500)
    private val m =
        boxed(
            'm',
            0 to 0,
            80 to 0,
            80 to 420,
            240 to 420,
            240 to 0,
            320 to 0,
            320 to 420,
            480 to 420,
            480 to 0,
            560 to 0,
            560 to 500,
            0 to 500,
        )

    private var font: FontState = Fixtures.fontState(Fixtures.master(ufo = UfoProject(UfoFontInfo(unitsPerEm = 1000), emptyList())))
    private val master: Master get() = font.masters.first()

    private fun glyph(name: String): Glyph = master.ufo.glyphs.first { it.name == name }

    private fun ref(name: String) = GlyphRef(master.id, name)

    private fun does(command: FontCommand) {
        val (result, state) = FontCommandEngine.applyWithState(font, command, Fixtures.EPOCH)
        assertIs<EditResult.Applied>(result)
        font = state
    }

    private fun accept(letter: Glyph) {
        val known = master.ufo.glyphs.any { it.name == letter.name }
        val placed = ScanSpacing.place(master.ufo, letter)
        val others =
            placed.others.map {
                val sides = assertNotNull(ScanSpacing.sidesOf(it))
                SetSidebearings(ref(it.name), sides.left, sides.right)
            }
        val space = SpaceGlyph.keepingUp(master, placed.letter, locked = false, moved = placed.others)
        val add = AddGlyph(master.id, letter.copy(contours = emptyList())).takeIf { !known }
        val trace = AcceptTrace(ref(letter.name), placed.letter.contours, placed.letter.advanceWidth)
        does(Batch("Accept trace", listOfNotNull(add, trace) + others + listOfNotNull(space)))
    }

    @Test
    fun everyLetterGetsTheRoomItsShapeNeeds() {
        for (letter in listOf(i, m, n)) accept(letter)
        assertTrue(glyph("i").advanceWidth < glyph("n").advanceWidth && glyph("n").advanceWidth < glyph("m").advanceWidth)
        // The same stem has the same white beside it in all three.
        assertEquals(1, listOf("i", "n", "m").map { ScanSpacing.sidesOf(glyph(it))?.left }.distinct().size)
        assertTrue(font.locks.values.all { it.state == LockState.LOCKED }, "spacing does not unlock a letter")
    }

    @Test
    fun theLettersBeforeAnNFollowItAndSoDoesTheSpace() {
        accept(i)
        val before = ScanSpacing.sidesOf(glyph("i"))
        accept(n)
        assertNotEquals(before, ScanSpacing.sidesOf(glyph("i")), "an n says more about the font than an i alone")
        assertEquals(SpaceGlyph.suggestedWidth(master.ufo), SpaceGlyph.of(master.ufo)?.advanceWidth)
        accept(m)
        assertEquals(SpaceGlyph.suggestedWidth(master.ufo), SpaceGlyph.of(master.ufo)?.advanceWidth, "the space is still ours to keep up")
    }

    @Test
    fun sidesThePersonHasSetStay() {
        accept(i)
        does(SetSidebearings(ref("i"), 33, 44))
        accept(n)
        assertEquals(33 to 44, ScanSpacing.sidesOf(glyph("i"))?.let { it.left to it.right })
    }

    @Test
    fun aLetterPhotographedAgainGoesWhereTheOldOneStood() {
        accept(n)
        accept(i)
        val ours = glyph("i")
        does(Unlock(ref("i")))
        accept(boxed('i', 0 to 0, 90 to 0, 90 to 500, 0 to 500))
        assertEquals(ours.advanceWidth + 10, glyph("i").advanceWidth, "ours, so it is spaced afresh")

        does(SetSidebearings(ref("i"), 33, 44))
        does(Unlock(ref("i")))
        accept(boxed('i', 0 to 0, 80 to 0, 80 to 500, 0 to 500))
        assertEquals(33, ScanSpacing.sidesOf(glyph("i"))?.left)
        assertEquals(44, ScanSpacing.sidesOf(glyph("i"))?.right, "the white is what the person set, whatever the new letter's width")
    }

    @Test
    fun aGlyphWithNothingDrawnHasNoSides() {
        assertNull(ScanSpacing.sidesOf(Glyph("space", 250, emptyList())))
        assertTrue(ScanSpacing.suggested(UfoProject(UfoFontInfo(unitsPerEm = 1000), listOf(Glyph("space", 250, emptyList())))).isEmpty())
    }
}
