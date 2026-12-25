// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.weights

import com.asoc.candlepunch.core.font.ufo.parseGlif
import com.asoc.candlepunch.core.font.ufo.sharedCurves
import com.asoc.candlepunch.core.font.ufo.writeGlif
import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.reverse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GlyphMatchTest {
    @Test
    fun theSameLetterInTwoWeightsMatches() {
        assertEquals(emptyList(), matchProblems(regular, bold))
        assertSame(bold, linedUp(regular, bold))
    }

    @Test
    fun aShapeStartedElsewhereIsOutOfStepAndIsMendedWithoutMovingAPoint() {
        for (turn in 1..3) {
            val turned = bold.copy(contours = listOf(bold.contours[0].startingAt(turn), bold.contours[1]))
            assertEquals(listOf<MatchProblem>(MatchProblem.OutOfStep), matchProblems(regular, turned))
            assertEquals(bold, linedUp(regular, turned))
        }
    }

    @Test
    fun aShapeRunTheOtherWayIsTurnedRound() {
        val backwards = bold.copy(contours = bold.contours.map { it.reverse().startingAt(2) })
        assertEquals(bold, linedUp(regular, backwards))
    }

    @Test
    fun shapesInAnotherOrderArePutInOrder() {
        val swapped = bold.copy(contours = bold.contours.reversed())
        assertEquals(bold, linedUp(regular, swapped))
    }

    @Test
    fun twoDotsSideBySideStayWhereTheyAre() {
        val dots = glyph(box(0, 0, 100, 100), box(200, 0, 300, 100))
        val heavy = glyph(box(0, 0, 160, 160), box(180, 0, 340, 160))
        assertSame(heavy, linedUp(dots, heavy))
    }

    @Test
    fun whatNoOrderingMendsIsNamed() {
        val triangle = Contour(line(0, 0, 100, 0) + line(100, 0, 50, 90) + line(50, 90, 0, 0), CurveFormat.CUBIC)
        assertEquals(listOf<MatchProblem>(MatchProblem.ShapeCount(2, 1)), matchProblems(regular, glyph(box(0, 0, 9, 9))))
        assertEquals(
            listOf<MatchProblem>(MatchProblem.PointCount(1, 4, 3)),
            matchProblems(regular, bold.copy(contours = listOf(bold.contours[0], triangle))),
        )
        val quadratic = Contour(listOf(ContourPoint(Point(0, 0), true), ContourPoint(Point(9, 9), true)), CurveFormat.QUADRATIC)
        val offCurve = Contour(listOf(ContourPoint(Point(0, 0), true), ContourPoint(Point(9, 9), false)), CurveFormat.QUADRATIC)
        assertEquals(listOf<MatchProblem>(MatchProblem.PointCount(0, 2, 1)), matchProblems(glyph(quadratic), glyph(offCurve)))
        assertTrue(matchProblems(glyph(quadratic), glyph(box(0, 0, 9, 9))).single() is MatchProblem.PointKinds)
    }

    @Test
    fun anAnchorInOneWeightOnlyIsNamed() {
        val top = Anchor("top", Point(50, 100))
        assertEquals(
            listOf<MatchProblem>(MatchProblem.AnchorMissing("top", inFirst = true)),
            matchProblems(regular.copy(anchors = listOf(top)), bold),
        )
        assertEquals(
            listOf<MatchProblem>(MatchProblem.AnchorMissing("top", inFirst = false)),
            matchProblems(regular, bold.copy(anchors = listOf(top))),
        )
    }

    @Test
    fun theBlendIsBetweenTheTwoDrawings() {
        val half = assertNotNull(blended(regular, bold, 0.5))
        assertEquals(550, half.advanceWidth)
        assertEquals(Point(20, 0), half.contours[0].points[0].point)
        assertEquals(regular, blended(regular, bold, 0.0))
        assertEquals(bold, blended(regular, bold, 1.0))
        assertNull(blended(regular, glyph(box(0, 0, 9, 9)), 0.5))
    }

    @Test
    fun theBlendMovesThePartsOfABuiltLetter() {
        val first = regular.copy(components = listOf(GlyphComponent("o"), GlyphComponent("acute", 100, 200)))
        val second = bold.copy(components = listOf(GlyphComponent("o"), GlyphComponent("acute", 140, 220)))
        assertEquals(
            listOf(GlyphComponent("o"), GlyphComponent("acute", 120, 210)),
            blended(first, second, 0.5)?.components,
        )
        val other = second.copy(components = listOf(GlyphComponent("o"), GlyphComponent("grave", 140, 220)))
        assertEquals(emptyList(), blended(first, other, 0.5)?.components)
    }

    @Test
    fun aSegmentThatBendsInOneWeightIsWrittenAsACurveInBoth() {
        val straight = glyph(box(0, 0, 100, 100))
        val points = straight.contours[0].points.toMutableList()
        points[1] = points[1].copy(point = Point(40, -9))
        val bent = straight.copy(contours = listOf(straight.contours[0].copy(points = points)))
        val curves = sharedCurves(listOf(straight, bent))
        assertEquals(listOf(setOf(0)), curves)
        val written = writeGlif(straight, curves = curves)
        assertEquals(1, Regex("type=\"curve\"").findAll(written).count())
        assertEquals(3, Regex("type=\"line\"").findAll(written).count())
        assertEquals(typesOf(written), typesOf(writeGlif(bent, curves = curves)))
        assertEquals(straight, parseGlif(written))
        assertEquals(emptyList(), sharedCurves(listOf(straight, regular)))
    }

    private fun typesOf(glif: String) = Regex("""<point[^>]*?( type="\w+")?/>""").findAll(glif).map { it.groupValues[1] }.toList()

    private val regular = glyph(box(0, 0, 400, 500), box(80, 80, 320, 420).reverse()).copy(advanceWidth = 500)
    private val bold = glyph(box(40, 0, 560, 500), box(180, 120, 420, 380).reverse()).copy(advanceWidth = 600)

    private fun glyph(vararg contours: Contour) = Glyph("o", 500, contours.toList())

    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ) = Contour(line(x0, y0, x1, y0) + line(x1, y0, x1, y1) + line(x1, y1, x0, y1) + line(x0, y1, x0, y0), CurveFormat.CUBIC)

    private fun line(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ) = listOf(ContourPoint(Point(x0, y0), true), ContourPoint(Point(x0, y0), false), ContourPoint(Point(x1, y1), false))

    private fun Contour.startingAt(node: Int) = copy(points = points.drop(node * 3) + points.take(node * 3))
}
