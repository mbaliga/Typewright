// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.report

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.geometry.Glyph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpacingCheckTest {
    private val fx = ReportFixtures

    private fun stem(
        char: Char,
        ink: Int,
        width: Int,
    ): Glyph {
        val drawn = fx.polygon(50 to 0, 50 to 500, 50 + ink to 500, 50 + ink to 0)
        return fx.glyph(char.toString(), drawn, unicodes = listOf(char.code)).copy(advanceWidth = width)
    }

    private fun item(
        glyphs: List<Glyph>,
        monospaced: Boolean = false,
    ): CheckItem {
        val other = if (monospaced) listOf("postscriptIsFixedPitch" to PlistValue.PBoolean(true)) else emptyList()
        return fx.report(glyphs, fx.cleanInfo.copy(other = fx.cleanInfo.other + other)).items.first { it.id == ReviewOrder.SPACING }
    }

    private val fromBoxes = listOf(stem('i', 80, 700), stem('l', 80, 700), stem('n', 320, 700), stem('m', 560, 700))

    @Test
    fun lettersStraightOutOfTheirBoxesAreCaughtAndLeadToSpace() {
        val found = item(fromBoxes)
        assertEquals(Severity.WARN, found.severity)
        assertEquals(CheckRoute.OpenSpace, found.action?.route)
        assertTrue("700 units wide" in found.summary, found.summary)
    }

    @Test
    fun aMonospacedFontASpacedOneAndAFewLettersAreLeftAlone() {
        assertEquals(Severity.PASS, item(fromBoxes, monospaced = true).severity)
        assertEquals(Severity.PASS, item(fromBoxes.map { it.copy(advanceWidth = it.advanceWidth - it.name[0].code) }).severity)
        assertNull(oneWidthForAll(fx.project(fromBoxes.take(3))))
        val alike = "oedc".map { stem(it, 300, 400) }
        assertEquals(Severity.PASS, item(alike).severity, "letters drawn as wide as one another may well have one width")
    }

    @Test
    fun aFontOfOneWidthThatDoesNotSaySoIsAskedAboutIt() {
        val code = ('a'..'z').map { stem(it, 400 + (it - 'a'), 600) }
        val unsaid = item(code)
        assertEquals(Severity.WARN, unsaid.severity, unsaid.summary)
        assertTrue("does not say that it is monospaced" in unsaid.summary, unsaid.summary)
        assertEquals(CheckRoute.OpenFontInfo(FontInfoTarget.METRICS), unsaid.action?.route)
        assertEquals(Severity.PASS, item(code, monospaced = true).severity)
        assertEquals(600, widthOfNearlyAll(fx.project(code)))
        assertNull(widthOfNearlyAll(fx.project(code.map { it.copy(advanceWidth = it.advanceWidth + it.name[0].code) })))
    }
}
