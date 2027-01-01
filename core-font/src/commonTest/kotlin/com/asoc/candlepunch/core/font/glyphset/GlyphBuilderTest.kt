// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.glyphset

import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.OutlineBounds
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.outlineBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlyphBuilderTest {
    private val metrics = BuildMetrics(unitsPerEm = 1000, xHeight = 500, capHeight = 700)

    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ) = Contour(
        listOf(Point(x0, y0), Point(x0, y1), Point(x1, y1), Point(x1, y0)).map { ContourPoint(it, onCurve = true) },
        CurveFormat.QUADRATIC,
    )

    private fun letter(
        character: Char,
        width: Int,
        vararg contours: Contour,
        anchors: List<Anchor> = emptyList(),
    ) = Glyph(character.toString(), width, contours.toList(), anchors, unicodes = listOf(character.code))

    private val bigO = letter('O', 600, box(50, 0, 550, 700))
    private val smallO = letter('o', 500, box(50, -10, 450, 510))
    private val smallI = letter('i', 200, box(70, 0, 130, 500), box(70, 600, 130, 660))
    private val acute = Glyph("acutecomb", 0, listOf(box(-200, 580, -140, 700)), unicodes = listOf(0x301))

    private fun entry(name: String): GlyphSetEntry = GoogleGlyphSet.LATIN_VIETNAMESE.glyphs.single { it.name == name }

    private fun build(
        name: String,
        vararg glyphs: Glyph,
    ): Glyph? = GlyphBuilder(glyphs.toList(), metrics).build(entry(name))

    @Test
    fun aMarkIsCentredAndKeepsTheGapItWasDrawnWith() {
        val small = assertNotNull(build("oacute", smallO, acute))
        // Drawn 80 above the x-height, over a letter whose round top overshoots by 10.
        assertEquals(OutlineBounds(50, -10, 450, 700), small.outlineBounds())
        assertEquals(GlyphComponent("acutecomb", 420, 0), small.components[1])
        val large = assertNotNull(build("Oacute", bigO, acute))
        assertEquals(GlyphComponent("acutecomb", 470, 200), large.components[1])
        assertEquals(600, large.advanceWidth)
        assertEquals(listOf(0xD3), large.unicodes)
    }

    @Test
    fun anchorsDecideWhereTheDrawingHasThem() {
        val o = bigO.copy(anchors = listOf(Anchor("top", Point(320, 730))))
        val mark = acute.copy(anchors = listOf(Anchor("_top", Point(-170, 520)), Anchor("top", Point(-170, 720))))
        val built = assertNotNull(build("Oacute", o, mark))
        assertEquals(GlyphComponent("acutecomb", 490, 210), built.components[1])
        assertEquals(listOf(Anchor("top", Point(320, 930))), built.anchors)
    }

    @Test
    fun aStemThatAloneReachesTheTopTakesTheMark() {
        val l = letter('L', 450, box(50, 0, 110, 700), box(110, 0, 420, 60))
        val built = assertNotNull(build("Lacute", l, acute))
        assertEquals(80 + 170, built.components[1].xOffset.toInt())
    }

    @Test
    fun anIWithAMarkUsesTheDotlessDrawingAndWaitsForIt() {
        assertNull(build("iacute", smallI, acute))
        val dotless = assertNotNull(build("idotless", smallI))
        assertEquals(listOf(box(70, 0, 130, 500)), dotless.contours)
        assertEquals(emptyList(), dotless.components)
        assertEquals("idotless", assertNotNull(build("iacute", smallI, dotless, acute)).components[0].base)
    }

    @Test
    fun aMarkWiderThanItsLetterMakesRoom() {
        val dotless = Glyph("idotless", 200, listOf(box(70, 0, 130, 500)), unicodes = listOf(0x131))
        val macron = Glyph("macroncomb", 0, listOf(box(-300, 580, -20, 620)), unicodes = listOf(0x304))
        val built = assertNotNull(build("imacron", dotless, macron))
        val bounds = assertNotNull(built.outlineBounds())
        assertEquals(25, bounds.xMin)
        assertEquals(25, built.advanceWidth - bounds.xMax)
    }

    @Test
    fun aSecondMarkStandsOnTheFirst() {
        val circumflex = Glyph("circumflexcomb", 0, listOf(box(-250, 580, -90, 680)), unicodes = listOf(0x302))
        val built = assertNotNull(build("Ocircumflexacute", bigO, circumflex, acute))
        val first = built.components[1].yOffset.toInt() + 680
        assertTrue(built.components[2].yOffset.toInt() + 580 > first, "above the circumflex")
        assertTrue(built.components[2].yOffset.toInt() + 580 < first + 80, "closer than to a letter")
    }

    @Test
    fun accentsThatOnlyStandAloneBecomeMarksAndTheOtherWayRound() {
        val alone = Glyph("acute", 300, listOf(box(120, 580, 180, 700)), unicodes = listOf(0xB4))
        val mark = assertNotNull(build("acutecomb", alone))
        assertEquals(0, mark.advanceWidth)
        assertEquals("_top", mark.anchors.single().name)
        assertEquals(60 + 2 * 62, assertNotNull(build("acute", acute)).advanceWidth)
        assertNotNull(build("Oacute", bigO, alone), "the accent alone is enough to build a letter")
    }

    @Test
    fun punctuationIsRepeatedAndTurned() {
        val period = letter('.', 200, box(70, 0, 130, 60))
        val dots = assertNotNull(build("ellipsis", period))
        assertEquals(600, dots.advanceWidth)
        assertEquals(3, dots.contours.size)
        val exclam = letter('!', 200, box(70, 0, 130, 60), box(70, 200, 130, 700))
        val turned = assertNotNull(build("exclamdown", exclam))
        assertEquals(OutlineBounds(70, -200, 130, 500), turned.outlineBounds())
    }

    @Test
    fun aBlankIsCopiedWithoutParts() {
        val space = letter(' ', 250)
        val built = assertNotNull(build("nbspace", space))
        assertEquals(250, built.advanceWidth)
        assertEquals(emptyList(), built.components)
    }

    @Test
    fun coverageBuildsInStepsAndSaysWhatToDrawFirst() {
        val coverage = GlyphBuilder(listOf(bigO, smallO, smallI), metrics).coverage(GoogleGlyphSet.LATIN_CORE)
        assertEquals(3, coverage.present.size)
        assertEquals(listOf("idotless", "idotaccent"), coverage.ready.map { it.entry.name })
        assertTrue(coverage.toDraw.none { it.entry.name == "Oacute" }, "it waits for its accent, and is not drawn by hand")
        val acuteWaits = coverage.toDraw.single { it.entry.name == "A" }.waiting
        assertTrue("Aacute" in acuteWaits)
        assertEquals(coverage.toDraw.map { it.waiting.size }.sortedDescending(), coverage.toDraw.map { it.waiting.size })

        val more = GlyphBuilder(listOf(bigO, smallO, smallI, acute), metrics).coverage(GoogleGlyphSet.LATIN_CORE)
        assertTrue(more.ready.map { it.entry.name }.containsAll(listOf("Oacute", "oacute", "iacute", "acute")))
        assertEquals(more.total, GoogleGlyphSet.LATIN_CORE.glyphs.size)
    }

    @Test
    fun theSetsAreGooglesAndHoldEachOther() {
        assertEquals(listOf(324, 465, 572), GoogleGlyphSet.entries.map { it.glyphs.size })
        for (set in GoogleGlyphSet.entries) {
            assertEquals(
                set.glyphs.size,
                set.glyphs
                    .map { it.name }
                    .toSet()
                    .size,
            )
        }
        assertEquals(GlyphParts.Mark(0x30C, GlyphParts.Form.SLIM), (entry("dcaron").parts as GlyphParts.Accented).marks.single())
        assertEquals(
            GlyphParts.Mark(0x326, GlyphParts.Form.TURNED_ABOVE),
            (entry("gcommaaccent").parts as GlyphParts.Accented).marks.single(),
        )
    }
}
