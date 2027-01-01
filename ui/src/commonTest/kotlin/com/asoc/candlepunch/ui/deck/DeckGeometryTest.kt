// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** [DeckGeometry]: on every screen there is, all of the navbar is on it, nothing touches anything else, and everything can be pressed. */
class DeckGeometryTest {
    /** Phones small and large, upright and on their side, a folding phone open, an iPad both ways and in half, and a computer. */
    private val screens =
        listOf(
            320.0 to 568.0,
            360.0 to 640.0,
            393.0 to 852.0,
            430.0 to 932.0,
            667.0 to 375.0,
            852.0 to 393.0,
            673.0 to 841.0,
            744.0 to 1133.0,
            1024.0 to 1366.0,
            1180.0 to 820.0,
            507.0 to 1366.0,
            1440.0 to 900.0,
        )

    private fun forEachFrame(check: (String, DeckFrame, Double) -> Unit) {
        for ((width, height) in screens) check("$width by $height", DeckGeometry.frame(width, height), height)
    }

    @Test
    fun everythingIsOnTheScreen() =
        forEachFrame { name, frame, _ ->
            for (band in listOf(frame.places, frame.views)) {
                for (angle in listOf(band.from, 0.0, band.to)) {
                    val (x, y) = frame.point(band.radius, angle)
                    val half = band.thickness / 2
                    assertTrue(x - half >= 0 && x + half <= frame.width, "$name: a band is off the side")
                    assertTrue(frame.oneRing || (y - half >= 0 && y + half <= frame.height), "$name: a band is off the foot or the head")
                }
            }
            for (angle in listOf(frame.leftAngle, frame.rightAngle)) {
                val (x, y) = frame.point(frame.buttonRing, angle)
                assertTrue(x - frame.buttonRadius >= 0 && x + frame.buttonRadius <= frame.width, "$name: a button is off the side")
                assertTrue(y - frame.buttonRadius >= 0 && y + frame.buttonRadius <= frame.height, "$name: a button is off the foot")
            }
        }

    @Test
    fun theBandsAndTheButtonsDoNotTouch() =
        forEachFrame { name, frame, _ ->
            if (!frame.oneRing) {
                val between = (frame.views.radius - frame.views.thickness / 2) - (frame.places.radius + frame.places.thickness / 2)
                assertTrue(between >= 4, "$name: the two bands are $between apart")
            }
            val leftGap = (frame.views.from - frame.leftAngle) * frame.buttonRing - frame.views.thickness / 2 - frame.buttonRadius
            assertTrue(leftGap >= 4, "$name: the left button is $leftGap from the views")
        }

    @Test
    fun everyPartIsAtLeast44DpToPress() =
        forEachFrame { name, frame, _ ->
            assertTrue(frame.places.thickness >= DeckGeometry.MIN_TOUCH && frame.views.thickness >= DeckGeometry.MIN_TOUCH, name)
            assertTrue(2 * frame.buttonRadius >= DeckGeometry.MIN_TOUCH, name)
            val seats = DeckGeometry.placeSeats(frame.places)
            assertEquals(DeckPlace.entries.size, seats.size)
            val apart = (seats[1].centre - seats[0].centre) * frame.places.radius
            assertTrue(apart >= DeckGeometry.MIN_TOUCH, "$name: the places are $apart apart")
        }

    @Test
    fun itTakesNoMoreOfTheScreenThanAFifthUprightAndOnItsSide() =
        forEachFrame { name, frame, height -> assertTrue(frame.height <= height * 0.26, "$name: ${frame.height}") }

    @Test
    fun aPhoneOnItsSideHasOneRingAndEveryOtherScreenTwo() {
        assertTrue(DeckGeometry.frame(852.0, 393.0).oneRing)
        assertTrue(!DeckGeometry.frame(393.0, 852.0).oneRing)
        assertTrue(!DeckGeometry.frame(1180.0, 820.0).oneRing)
        assertTrue(!DeckGeometry.frame(393.0, 430.0).oneRing, "a phone with its keyboard up is still upright")
    }

    @Test
    fun aPointOnABandIsFoundOnIt() =
        forEachFrame { name, frame, _ ->
            val (px, py) = frame.point(frame.places.radius, (frame.places.from + frame.places.to) / 2)
            assertSame(frame.places, frame.bandAt(px, py), name)
            val (vx, vy) = frame.point(frame.views.radius, (frame.views.from + frame.views.to) / 2)
            assertSame(frame.views, frame.bandAt(vx, vy), name)
            assertNull(frame.bandAt(0.0, 0.0), name)
        }

    @Test
    fun theViewsShareTheBandAndLongLabelsAreMadeToFit() {
        val band = DeckGeometry.frame(393.0, 852.0).views
        val (seats, fit) = DeckGeometry.viewSeats(band, listOf(60.0, 40.0, 30.0))
        assertEquals(1.0, fit)
        assertEquals(3, seats.size)
        assertTrue(seats.zipWithNext().all { (a, b) -> a.centre < b.centre })
        val end = seats.last().centre + seats.last().half
        assertTrue(
            abs(
                end * band.radius + band.thickness / 2 - DeckGeometry.VIEW_INSET -
                    (band.to * band.radius + band.thickness / 2 - DeckGeometry.VIEW_INSET),
            ) <
                0.5,
            "the last pill ends where the band does",
        )
        val (_, tight) = DeckGeometry.viewSeats(band, listOf(90.0, 90.0, 90.0, 90.0))
        assertTrue(tight < 1.0 && tight >= 0.6)
        assertEquals(1, DeckGeometry.nearest(seats, seats[1].centre + 0.001))
    }

    @Test
    fun theWordsOverTheButtonsStayOnTheScreenAndOffTheButtons() {
        for (width in listOf(320.0, 360.0, 393.0, 507.0, 820.0, 1440.0)) {
            val frame = DeckGeometry.frame(width, 800.0)
            for (angle in listOf(frame.leftAngle, frame.rightAngle)) {
                for (words in listOf(20.0, 48.0, 84.0)) {
                    val (x, y) = frame.caption(angle, words)
                    assertTrue(x - words / 2 >= 0 && x + words / 2 <= width, "$words wide at $x on $width")
                    val (_, button) = frame.point(frame.buttonRing, angle)
                    assertTrue(y + 6 < button - frame.buttonRadius, "the words touch the button on $width")
                    assertTrue(y - 6 >= -1, "the words stand above the navbar's own room on $width: $y")
                }
            }
        }
    }
}
