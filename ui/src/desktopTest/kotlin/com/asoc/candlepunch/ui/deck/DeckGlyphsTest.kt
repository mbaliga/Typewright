// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The navbar's icons: each is there, is about its own middle and is of the size the others are, so that a row of them stands even. */
class DeckGlyphsTest {
    private val icons =
        DeckPlace.entries.map { it.name to DeckGlyphs.of(it) } +
            DeckRight.entries.mapNotNull { right -> DeckGlyphs.of(right)?.let { right.name to it } } +
            ("CLOSE" to DeckGlyphs.CLOSE)

    @Test
    fun everyPlaceAndEveryActionButTheShutterHasAnIcon() {
        val without = DeckRight.entries.filter { DeckGlyphs.of(it) == null }
        assertEquals(listOf(DeckRight.MENU, DeckRight.SHUTTER, DeckRight.NONE), without)
        for (place in DeckPlace.entries) assertNotNull(DeckGlyphs.of(place))
        assertEquals(
            DeckPlace.entries.size,
            DeckPlace.entries
                .map { DeckGlyphs.of(it).line }
                .toSet()
                .size,
            "no two places look the same",
        )
    }

    @Test
    fun everyIconIsAboutTheOriginAndOfOneSize() {
        for ((name, icon) in icons) {
            val line = icon.linePath.getBounds()
            val all = icon.solidPath?.getBounds()?.let { solid -> listOf(line, solid) } ?: listOf(line)
            val left = all.minOf { it.left }
            val right = all.maxOf { it.right }
            val top = all.minOf { it.top }
            val bottom = all.maxOf { it.bottom }
            assertTrue(abs(left + right) / 2 <= 1.6f, "$name sits ${(left + right) / 2} to one side")
            assertTrue(abs(top + bottom) / 2 <= 1.6f, "$name sits ${(top + bottom) / 2} up or down")
            assertTrue(maxOf(right - left, bottom - top) in 12f..23f, "$name is ${right - left} by ${bottom - top}")
        }
    }

    @Test
    fun buildRisesFromItsBaseAndDownloadFallsToTheSameOne() {
        val build = checkNotNull(DeckGlyphs.of(DeckRight.BUILD)).linePath.getBounds()
        val download = checkNotNull(DeckGlyphs.of(DeckRight.DOWNLOAD)).linePath.getBounds()
        assertEquals(build.bottom, download.bottom, "the same base")
        assertEquals(build.top, download.top)
        assertTrue(checkNotNull(DeckGlyphs.of(DeckRight.BUILD)).line != checkNotNull(DeckGlyphs.of(DeckRight.DOWNLOAD)).line)
    }
}
