// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DrawingCurvesTest {
    /** A circle as a TrueType font holds it: [arcs] quadratic arcs, each on-curve point left out. */
    private fun circle(
        radius: Double,
        arcs: Int,
    ): Contour {
        val step = 2 * PI / arcs
        val reach = radius / cos(step / 2)
        return Contour(
            (0 until arcs).map { i ->
                val angle = (i + 0.5) * step
                ContourPoint(Point(300 + (reach * cos(angle)).roundToInt(), 300 + (reach * sin(angle)).roundToInt()), onCurve = false)
            },
            CurveFormat.QUADRATIC,
        )
    }

    @Test
    fun aRoundOfSixteenArcsIsFourCurvesWithItsExtremesOnNodes() {
        val drawn = circle(250.0, 16).toDrawingCurves()
        val nodes = drawn.points.filter { it.onCurve }
        assertEquals(4, nodes.size)
        assertTrue(nodes.all { it.smooth })
        assertTrue(nodes.all { (abs(it.point.x - 300) <= 1) != (abs(it.point.y - 300) <= 1) }, "$nodes")
        val off =
            drawn.segments().flatMap { s -> (0..20).map { s.pointAt(it / 20.0) } }.maxOf {
                abs((it - Vec2(300.0, 300.0)).length() - 250.0)
            }
        assertTrue(off < 1.8, "off by $off")
    }

    @Test
    fun straightSidesAndCornersStayWhereTheyAre() {
        val box = polygonContour(listOf(Point(0, 0), Point(400, 0), Point(400, 700), Point(0, 700)), CurveFormat.QUADRATIC)
        val drawn = box.toDrawingCurves()
        assertEquals(CurveFormat.CUBIC, drawn.format)
        assertEquals(
            box.points.map { it.point }.toSet(),
            drawn.points
                .filter { it.onCurve }
                .map { it.point }
                .toSet(),
        )
        assertTrue(drawn.points.none { it.smooth })
    }

    @Test
    fun aStemRunsSmoothlyIntoItsRound() {
        val r = 200.0
        val h = r * tan(PI / 8)
        val points =
            listOf(
                Point(0, 0) to true,
                Point(0, 300) to true,
                Point(0, (300 + h).roundToInt()) to false,
                Point((r - r * cos(PI / 4)).roundToInt(), (300 + r * sin(PI / 4)).roundToInt()) to true,
                Point((r - h).roundToInt(), 500) to false,
                Point(200, 500) to true,
                Point(200, 0) to true,
            )
        val drawn = Contour(points.map { (at, on) -> ContourPoint(at, on) }, CurveFormat.QUADRATIC).toDrawingCurves()
        assertEquals(4, drawn.points.count { it.onCurve }, "the node inside the round is gone")
        assertTrue(drawn.points.single { it.onCurve && it.point == Point(0, 300) }.smooth)
        assertTrue(!drawn.points.single { it.onCurve && it.point == Point(200, 500) }.smooth)
    }

    @Test
    fun aCubicOutlineIsLeftAlone() {
        val cubic = polygonContour(listOf(Point(0, 0), Point(10, 0), Point(10, 10)), CurveFormat.CUBIC)
        assertSame(cubic, cubic.toDrawingCurves())
    }

    /** A round of eight arcs, [wide] across and [high] up, its points a little off where a circle has them, as a font file rounds them. */
    private fun round(
        wide: Double,
        high: Double,
        wobble: Double,
    ): Contour {
        val points =
            (0 until 16).map { i ->
                val angle = i * PI / 8
                val out = if (i % 2 == 0) 1.0 else 1.0 / cos(PI / 8)
                val off = if (i % 3 == 0) wobble else 0.0
                val at = Vec2(wide * out * cos(angle) + off, high * out * sin(angle) - off)
                ContourPoint(at.roundToPoint(), onCurve = i % 2 == 0)
            }
        return Contour(points, CurveFormat.QUADRATIC)
    }

    @Test
    fun weightsThatMatchedStillMatchOnceTheyAreTurned() {
        val weights = listOf(round(250.0, 260.0, 0.0), round(301.0, 268.0, 6.0), round(180.0, 330.0, 11.0))
        val turned = weights.toDrawingCurvesTogether()
        assertEquals(1, turned.map { shape -> shape.format to shape.points.map { it.onCurve } }.distinct().size, "point for point")
        assertEquals(
            weights
                .first()
                .toDrawingCurves()
                .points.size,
            listOf(weights.first())
                .toDrawingCurvesTogether()
                .single()
                .points.size,
        )
        val alone = weights.map { it.toDrawingCurves().points.size }
        assertTrue(alone.distinct().size > 1, "each alone comes out with its own points ($alone), or this test shows nothing")
    }
}
