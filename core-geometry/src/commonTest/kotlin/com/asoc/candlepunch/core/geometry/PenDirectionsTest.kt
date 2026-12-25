// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PenDirectionsTest {
    private fun slanted(
        degrees: Double,
        across: Int,
    ): Glyph {
        val up = (across * tan(degrees * PI / 180)).roundToInt()
        val points = listOf(Point(0, 0), Point(across, up), Point(across, up + 60), Point(0, 60))
        return Glyph("g$degrees$across", 600, listOf(polygonContour(points, CurveFormat.CUBIC)))
    }

    @Test
    fun theSlopeAFontKeepsComingBackToIsFoundAndStrayOnesAreNot() {
        val font = listOf(slanted(22.0, 400), slanted(22.0, 300), slanted(22.0, 510), slanted(61.0, 90))
        assertEquals(listOf(22.0), houseSlopes(font))
        assertEquals(emptyList(), houseSlopes(listOf(slanted(0.0, 400))), "level sides are nobody's slope")
    }

    @Test
    fun aLineNearlyLevelIsMadeLevelAndOneNearTheHouseSlopeTakesIt() {
        val from = Vec2(100.0, 100.0)
        val level = assertNotNull(snapDirection(from, Vec2(400.0, 106.0), listOf(22.0), 10.0))
        assertEquals(100.0, level.point.y, 1e-9)
        assertEquals(0.0, level.degrees)
        val slope = assertNotNull(snapDirection(from, Vec2(400.0, 100.0 - 300 * tan(22 * PI / 180) + 5), listOf(22.0), 10.0))
        assertEquals(22.0, slope.degrees)
        assertTrue(abs(degreesFromLevel(slope.point - from) - 22.0) < 1e-9)
        assertTrue(slope.point.y < 100.0, "it leans the way it was drawn")
    }

    @Test
    fun aLineThatIsNearNoneOfThemIsLeftAlone() {
        assertNull(snapDirection(Vec2(0.0, 0.0), Vec2(300.0, 200.0), listOf(22.0), 10.0))
        assertNull(snapDirection(Vec2(0.0, 0.0), Vec2(0.2, 0.1), listOf(22.0), 10.0))
    }
}
