// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.glyphset.GlyphSetEntry
import com.asoc.candlepunch.core.font.glyphset.GoogleGlyphSet
import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.polygonContour
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlyphSetEditsTest {
    private fun box(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ) = polygonContour(listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h)), CurveFormat.CUBIC)

    private val e = Glyph("e", 500, listOf(box(50, 0, 400, 480)), unicodes = listOf('e'.code))
    private val acute = Glyph("acute", 300, listOf(box(100, 560, 100, 120)), unicodes = listOf(0xB4))

    private fun font(vararg glyphs: Glyph): FontState =
        Fixtures.fontState(Fixtures.master(ufo = UfoProject(fontInfo = UfoFontInfo(unitsPerEm = 1000), glyphs = glyphs.toList())))

    private val FontState.master get() = masters.first()

    private fun FontState.after(command: FontCommand?): FontState {
        val (result, state) = FontCommandEngine.applyWithState(this, assertNotNull(command), Fixtures.EPOCH)
        assertIs<EditResult.Applied>(result)
        return state
    }

    @Test
    fun whatCanBeBuiltGoesInAsOneStepAndIsCountedAfter() {
        val font = font(e, acute)
        val before = GlyphSetEdits.coverage(font.master.ufo, GoogleGlyphSet.LATIN_CORE)
        val filled = font.after(GlyphSetEdits.build(font.master, before.ready))
        assertEquals(
            2,
            filled.master.ufo.glyphs
                .first { it.name == "eacute" }
                .components.size,
        )
        val after = GlyphSetEdits.coverage(filled.master.ufo, GoogleGlyphSet.LATIN_CORE)
        assertEquals(before.present.size + before.ready.size, after.present.size)
        assertTrue(after.ready.isEmpty())
        assertNull(GlyphSetEdits.build(font.master, emptyList()))
    }

    @Test
    fun inAnItalicTheMarkStandsAlongTheSlant() {
        val tan = 0.25 // about 14 degrees

        fun leaning(
            x: Int,
            y: Int,
            w: Int,
            h: Int,
        ): Contour {
            fun at(
                px: Int,
                py: Int,
            ) = Point(px + (py * tan).roundToInt(), py)
            return polygonContour(listOf(at(x, y), at(x + w, y), at(x + w, y + h), at(x, y + h)), CurveFormat.CUBIC)
        }
        val glyphs =
            listOf(
                Glyph("e", 500, listOf(leaning(50, 0, 400, 500)), unicodes = listOf('e'.code)),
                Glyph("E", 500, listOf(leaning(50, 0, 400, 700)), unicodes = listOf('E'.code)),
                Glyph("acute", 300, listOf(leaning(200, 560, 100, 120)), unicodes = listOf(0xB4)),
            )
        val angle = "italicAngle" to PlistValue.PReal(-atan(tan) * 180 / PI)
        val ufo = UfoProject(fontInfo = UfoFontInfo(unitsPerEm = 1000, other = listOf(angle)), glyphs = glyphs)
        val ready = GlyphSetEdits.coverage(ufo, GoogleGlyphSet.LATIN_CORE).ready
        for (name in listOf("eacute", "Eacute")) {
            val built = ready.first { it.entry.name == name }.glyph
            // Stood upright again, the mark's middle is over the letter's, in the capital and in the small letter alike.
            val (letter, mark) =
                built.contours.map { contour ->
                    val upright = contour.points.map { it.point.x - it.point.y * tan }
                    (upright.min() + upright.max()) / 2
                }
            assertEquals(letter, mark, 2.0, name)
        }
    }

    @Test
    fun aStartedGlyphIsEmptyAsWideAsTheFontsOwnAndStillToDraw() {
        val entry = GlyphSetEntry("thorn", 0xFE)
        val font = font(e.copy(name = "n", unicodes = listOf('n'.code)))
        val started = font.after(GlyphSetEdits.start(font.master, entry))
        val thorn =
            started.master.ufo.glyphs
                .first { it.name == "thorn" }
        assertEquals(500, thorn.advanceWidth)
        assertEquals(listOf(0xFE), thorn.unicodes)
        val coverage = GlyphSetEdits.coverage(started.master.ufo, GoogleGlyphSet.LATIN_CORE)
        assertTrue(coverage.toDraw.any { it.entry.name == "thorn" }, "nothing is in it yet")
        assertNull(GlyphSetEdits.start(started.master, entry), "it is there already, to be opened")
        assertEquals(210, SpaceGlyph.of(started.master.ufo)?.advanceWidth, "the space that nobody asks for came along")
        assertTrue(coverage.ready.none { it.entry.name == "nbspace" }, "and its twin, so that no empty box waits to be built")
        assertEquals(2, started.letterCount(), "neither is a letter the person made")
        val next = started.after(GlyphSetEdits.start(started.master, GlyphSetEntry("eth", 0xF0)))
        assertEquals(
            listOf("n", "thorn", "space", "nbspace", "eth"),
            next.master.ufo.glyphs
                .map { it.name },
            "and only once",
        )
    }

    @Test
    fun aStartedSpaceIsNotAsWideAsALetterAndTheNoBreakSpaceIsItsTwin() {
        val font = font(e.copy(name = "n", unicodes = listOf('n'.code)))
        val spaced = font.after(GlyphSetEdits.start(font.master, GlyphSetEntry("space", 0x20)))
        val both = spaced.after(GlyphSetEdits.start(spaced.master, GlyphSetEntry("uni00A0", 0xA0)))
        val widths =
            both.master.ufo.glyphs
                .associate { it.name to it.advanceWidth }
        assertEquals(mapOf("n" to 500, "space" to 210, "uni00A0" to 210), widths)
    }

    @Test
    fun aStartedGlyphThatCanBeBuiltIsFilledInWhereItStands() {
        val font = font(e, acute, Glyph("eacute", 700, emptyList(), unicodes = listOf(0xE9)))
        val ready =
            GlyphSetEdits.coverage(font.master.ufo, GoogleGlyphSet.LATIN_CORE).ready.filter {
                it.entry.name in
                    setOf("acutecomb", "eacute")
            }
        val eacute =
            font
                .after(GlyphSetEdits.build(font.master, ready))
                .master.ufo.glyphs
                .single { it.name == "eacute" }
        assertEquals(500, eacute.advanceWidth)
        assertTrue(eacute.contours.isNotEmpty())
    }

    @Test
    fun aTrueTypeFontIsRedrawnInOneStepAndItsBuiltGlyphsFollow() {
        val quadratic = { contours: List<Contour> ->
            contours.map { c ->
                polygonContour(c.points.filter { it.onCurve }.map { it.point }, CurveFormat.QUADRATIC)
            }
        }
        val drawn =
            font(e, acute).let {
                it.after(GlyphSetEdits.build(it.master, GlyphSetEdits.coverage(it.master.ufo, GoogleGlyphSet.LATIN_CORE).ready))
            }
        val glyphs =
            drawn.master.ufo.glyphs
                .map { it.copy(contours = quadratic(it.contours)) }
        val opened =
            glyphs.fold(font(*glyphs.toTypedArray())) { state, glyph ->
                state.after(Approve(GlyphRef(state.master.id, glyph.name), ApprovalOrigin.IMPORT))
            }
        val redrawn = opened.after(UseDrawingCurves)
        assertTrue(
            redrawn.master.ufo.glyphs
                .flatMap { it.contours }
                .all { it.format == CurveFormat.CUBIC },
        )
        assertEquals(
            drawn.master.ufo.glyphs
                .map { it.name to it.components },
            redrawn.master.ufo.glyphs
                .map { it.name to it.components },
        )
        assertTrue(
            redrawn.locks.all { (ref, lock) -> lock.state == LockState.LOCKED && lock.approved == redrawn.glyph(ref) },
            "approved then, and now",
        )
        val (again, _) = FontCommandEngine.applyWithState(redrawn, UseDrawingCurves, Fixtures.EPOCH)
        assertIs<EditResult.NoChange>(again)
    }
}
