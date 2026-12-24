// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CurveReuseTest {
    private fun cubic(vararg xy: Int) = CurveSegment.Cubic(v(xy, 0), v(xy, 1), v(xy, 2), v(xy, 3))

    private fun v(
        xy: IntArray,
        i: Int,
    ) = Vec2(xy[2 * i].toDouble(), xy[2 * i + 1].toDouble())

    private fun assertNear(
        expected: CurveSegment.Cubic,
        actual: CurveSegment.Cubic,
    ) {
        val far =
            listOf(expected, actual)
                .map { listOf(it.start, it.control1, it.control2, it.end) }
                .let { (a, b) -> a.zip(b) { p, q -> maxOf(abs(p.x - q.x), abs(p.y - q.y)) } }
                .max()
        assertTrue(far < 0.01, "expected $expected, got $actual")
    }

    /** A quarter that leaves (0, 0) upright and arrives at (100, 200) level: 70 percent full up, 40 across. */
    private val quarter = cubic(0, 0, 0, 140, 60, 200, 100, 200)

    @Test
    fun aQuarterStretchesToItsNewEndsAcrossAndUpOnTheirOwn() {
        assertNear(cubic(10, 0, 10, 70, 130, 100, 210, 100), reshapedLike(cubic(10, 0, 10, 50, 110, 100, 210, 100), quarter))
    }

    @Test
    fun theSameQuarterSuitsTheOtherThreeCornersOfABowl() {
        // Leaves level and arrives upright: the curve has to be read from its other end.
        assertNear(cubic(100, 200, 140, 200, 200, 140, 200, 0), reshapedLike(cubic(100, 200, 150, 200, 200, 100, 200, 0), quarter))
        // Down the right side and level at the bottom.
        assertNear(cubic(200, 0, 200, -140, 140, -200, 100, -200), reshapedLike(cubic(200, 0, 200, -100, 150, -200, 100, -200), quarter))
    }

    @Test
    fun aCurveBetweenLevelEndsKeepsTheSideTheTargetBulgesTo() {
        val arch = cubic(0, 0, 0, 100, 100, 100, 100, 0)
        assertNear(cubic(0, 0, 0, -200, 200, -200, 200, 0), reshapedLike(cubic(0, 0, 0, -50, 200, -50, 200, 0), arch))
    }

    private val bowl =
        Contour(
            listOf(
                ContourPoint(Point(200, 0), true),
                ContourPoint(Point(200, 100), false),
                ContourPoint(Point(150, 200), false),
                ContourPoint(Point(100, 200), true, smooth = true),
                ContourPoint(Point(50, 200), false),
                ContourPoint(Point(0, 100), false),
                ContourPoint(Point(0, 0), true),
                ContourPoint(Point(0, 0), false),
                ContourPoint(Point(200, 0), false),
            ),
            CurveFormat.CUBIC,
        )

    @Test
    fun aRunOfTwoTakesTwoCurvesAndItsNodesStay() {
        val fuller = listOf(cubic(400, 0, 400, 280, 320, 400, 200, 400), cubic(200, 400, 80, 400, 0, 280, 0, 0))
        val shaped = assertNotNull(bowl.withSegmentsLike(listOf(0, 1), fuller))
        assertEquals(bowl.points.filter { it.onCurve }, shaped.points.filter { it.onCurve })
        assertEquals(listOf(Point(200, 140), Point(160, 200)), shaped.points.subList(1, 3).map { it.point })
        assertEquals(listOf(Point(40, 200), Point(0, 140)), shaped.points.subList(4, 6).map { it.point })
        assertEquals(shaped, bowl.withSegmentsLike(listOf(0, 1), fuller.reversed()), "the order they were picked in does not matter")
        assertNull(bowl.withSegmentsLike(listOf(0), fuller), "two curves do not fit one")
    }

    @Test
    fun aSmoothNodeThatTheCurveBendsBecomesACorner() {
        val slanted = cubic(100, 0, 90, 60, 50, 80, 0, 100)
        val shaped = assertNotNull(bowl.withSegmentsLike(listOf(0), listOf(slanted)))
        assertFalse(shaped.points[3].smooth)
        assertTrue(
            shaped.points.indices
                .filter { shaped.points[it].smooth }
                .all { shaped.smoothHolds(it) },
        )
    }
}
