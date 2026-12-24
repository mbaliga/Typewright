// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class GlyphComponentTest {
    private fun square(at: Int) =
        Contour(
            listOf(Point(at, 0), Point(at + 10, 0), Point(at + 10, 10), Point(at, 10)).map { ContourPoint(it, onCurve = true) },
            CurveFormat.QUADRATIC,
        )

    @Test
    fun aPartIsMovedScaledAndTurnedAsUfoSays() {
        assertEquals(Point(15, -3), GlyphComponent("a", 5, -3).place(Point(10, 0)))
        assertEquals(Point(90, 40), GlyphComponent("a", xScale = -1.0, yScale = -1.0, xOffset = 100.0, yOffset = 50.0).place(Point(10, 10)))
        // x' = xScale·x + yxScale·y + xOffset, y' = xyScale·x + yScale·y + yOffset
        assertEquals(Point(2 + 30, 40 + 5), GlyphComponent("a", 1.0, 20.0, 10.0, 1.0, 0.0, 2.0).place(Point(2, 3)))
    }

    @Test
    fun movedAddsToThePlaceAndMovesOnlySaysWhenNothingElseHappens() {
        assertEquals(GlyphComponent("a", 7, 9), GlyphComponent("a", 5, 5).moved(2, 4))
        assertEquals(true, GlyphComponent("a", 5, 5).movesOnly)
        assertEquals(false, GlyphComponent("a", xScale = 2.0).movesOnly)
    }

    @Test
    fun placedContoursDrawsEveryPartInOrderAndNothingWhenOneIsMissing() {
        val glyphs = mapOf("a" to Glyph("a", 10, listOf(square(0))), "b" to Glyph("b", 10, listOf(square(3))))
        val parts = listOf(GlyphComponent("a"), GlyphComponent("b", 100, 0))
        assertEquals(listOf(square(0), square(103)), placedContours(parts, glyphs::get))
        assertNull(placedContours(parts + GlyphComponent("c"), glyphs::get))
    }

    @Test
    fun flattenedKeepsTheOutlineAndDropsTheParts() {
        val built = Glyph("aa", 20, listOf(square(0)), components = listOf(GlyphComponent("a")))
        assertEquals(built.contours, built.flattened().contours)
        assertEquals(emptyList(), built.flattened().components)
        val drawn = Glyph("a", 10, listOf(square(0)))
        assertSame(drawn, drawn.flattened())
    }
}
