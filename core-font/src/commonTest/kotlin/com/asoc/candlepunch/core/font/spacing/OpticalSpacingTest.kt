// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.spacing

import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.polygonContour
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpticalSpacingTest {
    private fun shape(vararg points: Pair<Int, Int>) = polygonContour(points.map { (x, y) -> Point(x, y) }, CurveFormat.CUBIC)

    private fun bar(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ) = shape(x to y, x + width to y, x + width to y + height, x to y + height)

    private fun letter(
        char: Char,
        width: Int,
        vararg contours: Contour,
    ) = Glyph(char.toString(), width, contours.toList(), unicodes = listOf(char.code))

    private val n = letter('n', 400, bar(60, 0, 280, 500))
    private val h = letter('H', 560, bar(60, 0, 440, 700))
    private val o = letter('o', 400, bar(60, 0, 280, 500))
    private val t = letter('T', 500, bar(20, 640, 460, 60), bar(220, 0, 60, 640))
    private val v = letter('V', 500, shape(20 to 700, 220 to 0, 280 to 0, 480 to 700))
    private val a = letter('A', 500, shape(20 to 0, 220 to 700, 280 to 700, 480 to 0))
    private val stop = Glyph("period", 160, listOf(bar(50, 0, 60, 60)), unicodes = listOf(0x2E))

    private fun spacing(
        glyphs: List<Glyph>,
        kerning: UfoKerning = UfoKerning(),
    ) = OpticalSpacing(glyphs, kerning, 1000, 500, 700)

    private fun KerningProposal.between(
        first: String,
        second: String,
    ): Int? {
        fun side(
            prefix: String,
            glyph: String,
        ) = groups.entries.firstOrNull { it.key.startsWith(prefix) && glyph in it.value }?.key ?: glyph
        return pairs.firstOrNull { it.first == side("public.kern1.", first) && it.second == side("public.kern2.", second) }?.suggested
    }

    @Test
    fun theWhiteIsMeasuredOnTheFontsOwnLetters() {
        val spacing = spacing(listOf(n, h))
        assertEquals(120.0, assertNotNull(spacing.lowercaseWhite), 1.0)
        assertEquals(120.0, assertNotNull(spacing.capitalWhite), 1.0)
        assertNull(spacing(listOf(t)).lowercaseWhite)
    }

    @Test
    fun straightLettersNeedNoKerningAndOpenOnesClose() {
        val proposal = spacing(listOf(n, h, o, t, v, a)).kerning()
        assertNull(proposal.between("n", "o"))
        assertNull(proposal.between("H", "H"))
        assertTrue(assertNotNull(proposal.between("A", "V")) < -20)
        assertTrue(assertNotNull(proposal.between("T", "o")) < -20)
        assertTrue(assertNotNull(proposal.between("T", "A")) < -20)
    }

    @Test
    fun twoLettersNeverTouch() {
        val wide = letter('f', 200, bar(20, 0, 60, 500), bar(20, 440, 260, 60))
        val k = assertNotNull(spacing(listOf(n, h, wide)).kerning().between("f", "n"))
        assertTrue(200 - 280 + k + 60 >= 40, "the f's arm keeps clear of the n: $k")
    }

    @Test
    fun aFullStopTucksUnderAnOpenLetterAndNotUnderAStraightOne() {
        val proposal = spacing(listOf(n, h, t, v, stop)).kerning()
        assertTrue(assertNotNull(proposal.between("V", "period")) < -20)
        assertNull(proposal.between("H", "period"))
        assertNull(proposal.between("period", "period"))
    }

    @Test
    fun lettersOfOneShapeShareAGroupAndAccentedOnesFollowTheirBase() {
        val accented =
            Glyph(
                "oacute",
                400,
                o.contours + bar(170, 560, 60, 100),
                unicodes = listOf(0xF3),
                components = listOf(GlyphComponent("o"), GlyphComponent("acutecomb")),
            )
        val overhanging = accented.copy(name = "ocircumflex", contours = o.contours + bar(20, 560, 360, 100), unicodes = listOf(0xF4))
        val groups = spacing(listOf(n, h, o, t, accented, overhanging)).kerning().groups
        assertEquals(listOf("n", "o", "oacute"), groups["public.kern1.n"])
        assertTrue(groups.values.none { "ocircumflex" in it }, "its accent reaches past the o, so it is measured by itself")
    }

    @Test
    fun aGroupAPersonMadeStaysAndItsAccentedLettersJoinIt() {
        val accented =
            Glyph(
                "Aacute",
                500,
                a.contours + bar(220, 760, 60, 80),
                unicodes = listOf(0xC1),
                components = listOf(GlyphComponent("A"), GlyphComponent("acutecomb")),
            )
        val made =
            UfoKerning(
                groups = mapOf("public.kern1.slope" to listOf("A")),
                kerning =
                    mapOf("public.kern1.slope" to mapOf("V" to -70.0)),
            )
        val proposal = spacing(listOf(n, h, a, v, accented), made).kerning()
        assertEquals(listOf("A", "Aacute"), proposal.groups["public.kern1.slope"])
        val pair = proposal.pairs.first { it.first == "public.kern1.slope" && it.second == "V" }
        assertEquals(-70.0, pair.now, "what the font has now is said beside what is suggested")
        assertEquals(-70.0, proposal.appliedTo(made, keepSet = true).kerning["public.kern1.slope"]!!["V"], "a value set by hand stays")
        assertEquals(
            pair.suggested.toDouble(),
            proposal.appliedTo(made, keepSet = false).kerning["public.kern1.slope"]!!["V"],
        )
    }

    @Test
    fun sidesAreEvenedAndNeverPastTheEdge() {
        val loose = letter('l', 300, bar(140, 0, 60, 500))
        val (one) = spacing(listOf(n, h, loose)).bearings(listOf("l"))
        assertTrue(one.suggestedLeft < 140 && one.suggestedRight in 60..100, "$one")
        assertTrue(spacing(listOf(n, h, t)).bearings(listOf("T")).single().let { it.suggestedLeft >= 0 && it.suggestedRight >= 0 })
        assertTrue(spacing(listOf(n, h)).bearings(listOf("n", "H")).none { it.changes })
    }
}
