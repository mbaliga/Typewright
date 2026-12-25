// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.engine.construct

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.CurveSegment
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.Vec2
import com.asoc.candlepunch.core.geometry.pointAt
import com.asoc.candlepunch.core.geometry.signedArea
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PenStrokeTest {
    private fun v(
        x: Number,
        y: Number,
    ) = Vec2(x.toDouble(), y.toDouble())

    private fun line(
        a: Vec2,
        b: Vec2,
    ) = CurveSegment.Line(a, b)

    private fun curve(
        a: Vec2,
        b: Vec2,
        c: Vec2,
        d: Vec2,
    ) = CurveSegment.Cubic(a, b, c, d)

    private fun drawn(
        line: List<CurveSegment>,
        style: PenStyle,
        closed: Boolean = false,
    ): List<Contour> =
        assertIs<StrokeResult.Done>(
            strokePen(line, style, closed),
            (strokePen(line, style, closed) as? StrokeResult.Refused)?.reason,
        ).contours

    private fun Contour.nodes(): List<Point> = points.filter { it.onCurve }.map { it.point }

    /** How far [this] is from being half a pen's width from [line] everywhere, away from the ends. */
    private fun Contour.unevenness(
        line: List<CurveSegment>,
        half: Double,
    ): Double {
        val spine = line.flatMap { s -> (0..400).map { s.pointAt(it / 400.0) } }
        val ends = listOf(line.first().start, line.last().end)
        return flattenToPolyline(0.1)
            .filter { p -> ends.none { (it - p).length() < half * 1.5 } }
            .maxOf { p -> abs(spine.minOf { (it - p).length() } - half) }
    }

    private val quarter = curve(v(100, 0), v(100, 166), v(234, 300), v(400, 300))

    @Test
    fun aStraightStemIsFourNodes() {
        val stem = drawn(listOf(line(v(100, 0), v(100, 700))), PenStyle(80.0)).single()
        assertEquals(setOf(Point(60, 0), Point(140, 0), Point(140, 700), Point(60, 700)), stem.nodes().toSet())
        assertEquals(4, stem.nodes().size)
    }

    @Test
    fun aCurveCostsOneCurveASideAndKeepsItsWidth() {
        val arc = drawn(listOf(quarter), PenStyle(80.0)).single()
        assertEquals(4, arc.nodes().size)
        assertTrue(arc.unevenness(listOf(quarter), 40.0) < 1.6, "off by ${arc.unevenness(listOf(quarter), 40.0)}")
    }

    @Test
    fun aStemThatRunsIntoACurveHasOneNodeASideAtTheJoin() {
        val hook = listOf(line(v(100, -300), v(100, 0)), quarter)
        val made = drawn(hook, PenStyle(80.0)).single()
        assertEquals(6, made.nodes().size)
        assertEquals(
            setOf(Point(60, 0), Point(140, 0)),
            made.points
                .filter { it.onCurve && it.smooth }
                .map { it.point }
                .toSet(),
        )
    }

    @Test
    fun aCornerIsAMitreOutsideAndACutInside() {
        val made =
            drawn(
                listOf(line(v(0, 0), v(200, 400)), line(v(200, 400), v(400, 0))),
                PenStyle(60.0, start = PenEnd.LEVEL, end = PenEnd.LEVEL),
            ).single()
        assertEquals(6, made.nodes().size)
        assertEquals(4, made.nodes().count { it.y == 0 })
        assertEquals(2, made.nodes().count { it.x == 200 })
    }

    @Test
    fun aCornerBetweenCurvesIsCutWhereTheirSidesCross() {
        val bracket =
            listOf(
                curve(v(0, 0), v(0, 150), v(100, 280), v(260, 300)),
                curve(v(260, 300), v(100, 320), v(0, 450), v(0, 600)),
            )
        val made = drawn(bracket, PenStyle(60.0)).single()
        assertTrue(made.nodes().size <= 9, "${made.nodes().size} nodes")
        assertTrue(made.unevenness(bracket, 30.0) < 70.0)
    }

    @Test
    fun aCurveCutLevelHasNoSliver() {
        for (end in listOf(PenEnd.LEVEL, PenEnd.UPRIGHT)) {
            val slant = curve(v(0, 0), v(60, 120), v(200, 260), v(420, 330))
            val made = drawn(listOf(slant), PenStyle(80.0, start = end, end = end)).single()
            val nodes = made.nodes()
            val shortest = nodes.indices.minOf { i -> (nodes[i] - nodes[(i + 1) % nodes.size]).toVec2().length() }
            assertTrue(shortest >= 5.0, "$end leaves a side of $shortest: $nodes")
            val at = if (end == PenEnd.LEVEL) nodes.map { it.y } else nodes.map { it.x }
            assertEquals(2, at.count { it == 0 }, "$end: $nodes")
        }
    }

    @Test
    fun aRoundEndIsAHalfCircle() {
        val made = drawn(listOf(line(v(0, 0), v(300, 0))), PenStyle(80.0, start = PenEnd.ROUND, end = PenEnd.ROUND)).single()
        assertEquals(-40, made.nodes().minOf { it.x })
        assertEquals(340, made.nodes().maxOf { it.x })
        assertEquals(6, made.nodes().size)
        assertTrue(abs(made.signedArea() - (300 * 80 + 3.14159 * 1600)) < 20.0, "area ${made.signedArea()}")
    }

    @Test
    fun aClosedLineIsARing() {
        val k = 0.5523 * 250
        val o =
            listOf(
                curve(v(500, 250), v(500, 250 + k), v(250 + k, 500), v(250, 500)),
                curve(v(250, 500), v(250 - k, 500), v(0, 250 + k), v(0, 250)),
                curve(v(0, 250), v(0, 250 - k), v(250 - k, 0), v(250, 0)),
                curve(v(250, 0), v(250 + k, 0), v(500, 250 - k), v(500, 250)),
            )
        for (way in listOf(o, o.asReversed().map { curve(it.end, it.control2, it.control1, it.start) })) {
            val (outer, inner) = drawn(way, PenStyle(80.0), closed = true)
            assertEquals(4, outer.nodes().size)
            assertEquals(4, inner.nodes().size)
            assertTrue(outer.signedArea() > 0 && inner.signedArea() < 0)
            assertTrue(outer.points.filter { it.onCurve }.all { it.smooth })
        }
    }

    @Test
    fun aClosedLineWithCornersIsARingWithCorners() {
        val points = listOf(v(0, 0), v(400, 0), v(400, 300), v(0, 300))
        val box = points.indices.map { line(points[it], points[(it + 1) % 4]) }
        val (outer, inner) = drawn(box, PenStyle(40.0), closed = true)
        assertEquals(setOf(Point(-20, -20), Point(420, -20), Point(420, 320), Point(-20, 320)), outer.nodes().toSet())
        assertEquals(setOf(Point(20, 20), Point(380, 20), Point(380, 280), Point(20, 280)), inner.nodes().toSet())
    }

    @Test
    fun theSameLineEitherWayRoundIsTheSameShape() {
        val hook = listOf(line(v(100, -300), v(100, 0)), quarter)
        val back = listOf(curve(quarter.end, quarter.control2, quarter.control1, quarter.start), line(v(100, 0), v(100, -300)))
        assertEquals(
            drawn(hook, PenStyle(80.0)).single().nodes().toSet(),
            drawn(back, PenStyle(80.0)).single().nodes().toSet(),
        )
    }

    @Test
    fun aPenTooWideForTheCurveSaysSo() {
        val tight = curve(v(0, 0), v(0, 40), v(40, 40), v(40, 0))
        assertIs<StrokeResult.Refused>(strokePen(listOf(tight), PenStyle(120.0)))
        assertIs<StrokeResult.Refused>(strokePen(listOf(line(v(0, 0), v(0, 0))), PenStyle(20.0)))
        assertIs<StrokeResult.Refused>(strokePen(listOf(line(v(0, 0), v(0, 10))), PenStyle(0.0)))
    }

    @Test
    fun aLineThatCrossesItselfIsRefusedForThatAndNotForItsWidth() {
        val at = listOf(v(0, 0), v(100, 100), v(100, 0), v(0, 100))
        val open = at.zipWithNext { a, b -> line(a, b) }
        val bow = open + line(at.last(), at.first())
        for ((spine, closed) in listOf(open to false, bow to true)) {
            val refused = assertIs<StrokeResult.Refused>(strokePen(spine, PenStyle(10.0), closed))
            assertTrue("crosses itself" in refused.reason, refused.reason)
        }
        val tight = curve(v(0, 0), v(0, 40), v(40, 40), v(40, 0))
        assertTrue("narrower" in assertIs<StrokeResult.Refused>(strokePen(listOf(tight), PenStyle(120.0))).reason)
    }
}
