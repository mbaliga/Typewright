// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.spacing

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.polygonContour
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FirstSpacingTest {
    private fun shape(vararg points: Pair<Int, Int>) = polygonContour(points.map { (x, y) -> Point(x, y) }, CurveFormat.CUBIC)

    /** A letter as a sheet gives it: in the middle of a box 700 wide, like every other. */
    private fun boxed(
        char: Char,
        vararg contours: Contour,
    ): Glyph {
        val drawn = contours.flatMap { it.points }.map { it.point.x }
        val dx = 350 - (drawn.min() + drawn.max()) / 2
        val moved =
            contours.map { contour ->
                contour.copy(points = contour.points.map { it.copy(point = Point(it.point.x + dx, it.point.y)) })
            }
        return Glyph(char.toString(), 700, moved, unicodes = listOf(char.code))
    }

    private val n = boxed('n', shape(0 to 0, 80 to 0, 80 to 420, 240 to 420, 240 to 0, 320 to 0, 320 to 500, 0 to 500))
    private val l = boxed('l', shape(0 to 0, 80 to 0, 80 to 700, 0 to 700))
    private val v = boxed('v', shape(170 to 0, 230 to 0, 400 to 500, 310 to 500, 200 to 120, 90 to 500, 0 to 500))
    private val h =
        boxed(
            'H',
            shape(
                0 to 0,
                90 to 0,
                90 to 310,
                410 to 310,
                410 to 0,
                500 to 0,
                500 to 700,
                410 to 700,
                410 to 390,
                90 to 390,
                90 to 700,
                0 to 700,
            ),
        )
    private val t = boxed('T', shape(200 to 0, 290 to 0, 290 to 620, 490 to 620, 490 to 700, 0 to 700, 0 to 620, 200 to 620))

    private fun spacing(vararg glyphs: Glyph) = FirstSpacing(glyphs.toList(), 1000, 500, 700)

    @Test
    fun aStemStandsAsFarAwayInEveryLetterWhateverItsBox() {
        val spacing = spacing(n, l, v, h, t)
        val beside = assertNotNull(spacing.sides("n"))
        assertTrue(beside.left in 50..90, "$beside: an n this narrow is not spaced like a wide one, nor pushed against its neighbour")
        assertTrue(abs(beside.left - beside.right) <= 2, "$beside")
        val stem = assertNotNull(spacing.sides("l"))
        assertTrue(abs(stem.left - beside.left) <= 2 && abs(stem.right - beside.right) <= 2, "l $stem, n $beside")
    }

    @Test
    fun aSlantedOrOpenSideStandsCloserThanAStem() {
        val spacing = spacing(n, l, v, h, t)
        val stem = assertNotNull(spacing.sides("n")).left
        assertTrue(assertNotNull(spacing.sides("v")).left < stem / 2)
        val capital = assertNotNull(spacing.sides("H")).left
        assertTrue(capital > stem, "a capital stands freer than a small letter")
        val arm = assertNotNull(spacing.sides("T"))
        assertTrue(arm.left in 1 until capital / 2, "$arm")
    }

    @Test
    fun aWiderInsideAsksForMoreWhite() {
        val wide = boxed('n', shape(0 to 0, 80 to 0, 80 to 420, 440 to 420, 440 to 0, 520 to 0, 520 to 500, 0 to 500))
        assertTrue(assertNotNull(spacing(wide).sides("n")).left > assertNotNull(spacing(n).sides("n")).left)
    }

    @Test
    fun lettersAreSpacedBeforeThereIsAnNToMeasure() {
        val alone = assertNotNull(spacing(l).sides("l"))
        assertTrue(alone.left in 60..110, "$alone")
        assertEquals(alone.left, alone.right)
        assertNull(spacing(l).sides("n"))
        assertNull(spacing(Glyph("space", 250, emptyList(), unicodes = listOf(0x20))).sides("space"))
    }
}
