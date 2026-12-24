// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.ufo

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ComponentsInUfoTest {
    private fun triangle(at: Int) =
        Contour(
            listOf(Point(at, 0), Point(at + 60, 0), Point(at, 90)).map { ContourPoint(it, onCurve = true) },
            CurveFormat.QUADRATIC,
        )

    private val lib = UfoLib(lineContourFormat = CurveFormat.QUADRATIC)
    private val letter = Glyph("E", 500, listOf(triangle(0)))
    private val mark = Glyph("acutecomb", 0, listOf(triangle(700)))
    private val parts = listOf(GlyphComponent("E"), GlyphComponent("acutecomb", -650, 200))
    private val built =
        Glyph("Eacute", 500, listOf(triangle(0), parts[1].place(triangle(700))), unicodes = listOf(0xC9), components = parts)

    @Test
    fun aGlyphBuiltFromOthersIsWrittenAsItsPartsAndReadBackDrawn() {
        val project = UfoProject(UfoFontInfo(), listOf(built, letter, mark), lib = lib)
        val files = writeUfoProject(project)
        val glif = files.entries.single { it.value.contains("name=\"Eacute\"") && it.key.endsWith(".glif") }.value
        assertTrue("<component base=\"E\"/>" in glif, glif)
        assertTrue("<component base=\"acutecomb\" xOffset=\"-650\" yOffset=\"200\"/>" in glif, glif)
        assertTrue("<contour>" !in glif, glif)
        assertEquals(project, readUfoProject(files))
    }

    @Test
    fun everyNumberOfAPartIsRead() {
        val glyph =
            parseGlif(
                """<glyph name="x" format="2"><outline><component base="a" xScale="-1" xyScale="0.5" yxScale=".25" yScale="2" xOffset="10.5" yOffset="-3"/></outline></glyph>""",
            )
        assertEquals(listOf(GlyphComponent("a", -1.0, 0.5, 0.25, 2.0, 10.5, -3.0)), glyph.components)
    }

    @Test
    fun partsOfPartsAreDrawnWhateverOrderTheyComeIn() {
        val twice = Glyph("twice", 0, emptyList(), components = listOf(GlyphComponent("Eacute", 1000, 0)))
        val drawn = drawComponents(listOf(twice, built.copy(contours = emptyList()), mark, letter))
        assertEquals(built.contours.map { GlyphComponent("", 1000, 0).place(it) }, drawn[0].contours)
        assertEquals(built, drawn[1])
    }

    @Test
    fun aGlyphWithContoursOfItsOwnBesideItsPartsBecomesADrawing() {
        val mixed = Glyph("Eth", 500, listOf(triangle(5)), components = listOf(GlyphComponent("E")))
        val drawn = drawComponents(listOf(letter, mixed)).last()
        assertEquals(emptyList(), drawn.components)
        assertEquals(listOf(triangle(5), triangle(0)), drawn.contours)
    }

    @Test
    fun aMissingPartAndACircleAreNamed() {
        val missing = assertFailsWith<IllegalArgumentException> { drawComponents(listOf(built)) }
        assertTrue("'Eacute' is built from 'E'" in missing.message.orEmpty(), missing.message)
        val a = Glyph("a", 0, emptyList(), components = listOf(GlyphComponent("b")))
        val b = Glyph("b", 0, emptyList(), components = listOf(GlyphComponent("a")))
        val circle = assertFailsWith<IllegalArgumentException> { drawComponents(listOf(a, b)) }
        assertTrue("a → b → a" in circle.message.orEmpty(), circle.message)
    }
}
