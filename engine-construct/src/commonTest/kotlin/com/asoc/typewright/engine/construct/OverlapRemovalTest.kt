// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.engine.construct

import com.asoc.typewright.core.geometry.Contour
import com.asoc.typewright.core.geometry.ContourPoint
import com.asoc.typewright.core.geometry.CurveFormat
import com.asoc.typewright.core.geometry.Point
import com.asoc.typewright.core.geometry.reverse
import com.asoc.typewright.core.geometry.signedArea
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** [removeOverlaps] on shapes whose ink can be worked out by hand. */
class OverlapRemovalTest {
    private fun cleaned(vararg contours: Contour): List<Contour> =
        assertIs<OverlapRemoval.Cleaned>(removeOverlaps(contours.toList())).contours

    private fun List<Contour>.ink(): Double = sumOf { it.signedArea() }

    /** A box as core-font reads one from a `.glif`: each side's controls on its own two ends. */
    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): Contour {
        val corners = listOf(Point(x0, y0), Point(x1, y0), Point(x1, y1), Point(x0, y1))
        return Contour(
            corners.indices.flatMap { i ->
                val next = corners[(i + 1) % corners.size]
                listOf(ContourPoint(corners[i], true), ContourPoint(corners[i], false), ContourPoint(next, false))
            },
            CurveFormat.CUBIC,
        )
    }

    @Test
    fun contoursThatDoNotMeetAreLeftAlone() {
        assertEquals(OverlapRemoval.Clean, removeOverlaps(emptyList()))
        assertEquals(OverlapRemoval.Clean, removeOverlaps(listOf(box(0, 0, 100, 700))))
        assertEquals(OverlapRemoval.Clean, removeOverlaps(listOf(box(0, 0, 100, 700), box(200, 0, 300, 700))))
        assertEquals(OverlapRemoval.Clean, removeOverlaps(listOf(circleContour(300.0, 300.0, 250.0))))
    }

    @Test
    fun aCounterStaysAHole() {
        val outer = circleContour(300.0, 300.0, 250.0)
        val counter = circleContour(300.0, 300.0, 150.0).reverse()
        assertEquals(OverlapRemoval.Clean, removeOverlaps(listOf(outer, counter)))

        // And still does when a stem crosses the bowl, as in a b drawn from two shapes.
        val result = cleaned(outer, counter, box(20, 0, 120, 700))
        assertEquals(2, result.size, "one outer contour and the counter")
        assertTrue(result.any { it.signedArea() < 0 }, "the counter runs the other way")
        val ring = PI * (250.0 * 250.0 - 150.0 * 150.0)
        assertTrue(result.ink() > ring && result.ink() < ring + 100.0 * 700.0, "the ink is the ring and the part of the stem outside it")
    }

    @Test
    fun aCrossMadeOfTwoBarsIsOneTwelveSidedOutline() {
        val result = cleaned(box(0, 300, 700, 400), box(300, 0, 400, 700))
        assertEquals(1, result.size)
        assertEquals(12, result.single().points.count { it.onCurve })
        assertEquals(700.0 * 100.0 * 2 - 100.0 * 100.0, result.ink(), 1e-6)
        // Every side is still a straight side: its controls sit on its ends, which a .glif keeps as a line.
        val points = result.single().points
        for (i in points.indices step 3) {
            assertEquals(points[i].point, points[i + 1].point)
            assertEquals(points[(i + 3) % points.size].point, points[i + 2].point)
        }
    }

    @Test
    fun aContourInsideAnotherThatRunsTheSameWayIsInkAlready() {
        assertEquals(500.0 * 500.0, cleaned(box(0, 0, 500, 500), box(100, 100, 200, 200)).ink(), 1e-6)
    }

    @Test
    fun boxesThatShareASideBecomeOne() {
        val result = cleaned(box(0, 0, 100, 700), box(100, 0, 300, 100))
        assertEquals(1, result.size)
        assertEquals(100.0 * 700.0 + 200.0 * 100.0, result.ink(), 1e-6)
    }

    @Test
    fun aContourThatCrossesItselfIsResolved() {
        // A bow tie: two triangles that meet where its two long sides cross, one wound each way.
        val corners = listOf(Point(0, 0), Point(400, 400), Point(400, 0), Point(0, 400))
        val bowTie =
            Contour(
                corners.indices.flatMap { i ->
                    val next = corners[(i + 1) % corners.size]
                    listOf(ContourPoint(corners[i], true), ContourPoint(corners[i], false), ContourPoint(next, false))
                },
                CurveFormat.CUBIC,
            )
        val result = cleaned(bowTie)
        assertTrue(result.all { it.signedArea() > 0 }, "both halves are ink")
        assertEquals(2 * 0.5 * 400.0 * 200.0, result.ink(), 1.0)
    }

    @Test
    fun aContourWoundTheWrongWayIsTurned() {
        val result = cleaned(box(0, 0, 100, 700).reverse())
        assertEquals(100.0 * 700.0, result.ink(), 1e-6)
    }

    @Test
    fun twoCirclesKeepTheirCurves() {
        val radius = 200.0
        val result = cleaned(circleContour(300.0, 300.0, radius), circleContour(500.0, 300.0, radius))
        assertEquals(1, result.size)
        // Two circles whose centres are a radius apart: the lens they share is r² (2π/3 − √3/2).
        val lens = radius * radius * (2 * PI / 3 - kotlin.math.sqrt(3.0) / 2)
        val expected = 2 * PI * radius * radius - lens
        assertTrue(abs(result.ink() - expected) / expected < 0.005, "ink ${result.ink()}, expected $expected")
    }

    @Test
    fun aQuadraticOutlineIsRefusedInWords() {
        val quadratic = Contour(listOf(Point(0, 0), Point(100, 0), Point(100, 100)).map { ContourPoint(it, true) }, CurveFormat.QUADRATIC)
        assertTrue("quadratic" in assertIs<OverlapRemoval.Refused>(removeOverlaps(listOf(quadratic))).reason)
    }
}
