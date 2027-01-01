// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

/** [SfntFixes] on a font small enough to read by hand. That it does what the Python script does is `FontcParityTest`'s to show. */
class SfntFixesTest {
    private fun u32(
        bytes: ByteArray,
        at: Int,
    ): Long = (0..3).fold(0L) { sum, i -> (sum shl 8) or (bytes[at + i].toLong() and 0xFF) }

    private fun tables(font: ByteArray): Map<String, ByteArray> {
        val count = (font[4].toInt() shl 8) or font[5].toInt()
        return (0 until count).associate { i ->
            val record = 12 + 16 * i
            val offset = u32(font, record + 8).toInt()
            val length = u32(font, record + 12).toInt()
            assertEquals(0, offset % 4, "tables start on four-byte boundaries")
            val padded = (length + 3) / 4 * 4
            val tag = font.decodeToString(record, record + 4)
            if (tag != "head") assertEquals(SfntFixes.checksum(font, offset, padded), u32(font, record + 4), "checksum of $tag")
            tag to font.copyOfRange(offset, offset + length)
        }
    }

    @Test
    fun anUnhintedFontGetsEveryFixAndStaysAValidFile() {
        val before = tinyFont("glyf" to byteArrayOf(1, 2, 3, 4, 5))
        val fixed = SfntFixes.apply(before, stated = emptyList())
        assertEquals(
            listOf(
                "OS/2 fsType 4 -> 0 (installable embedding)",
                "OS/2 fsSelection: USE_TYPO_METRICS set",
                "gasp table added (grid-fit and smooth at every size)",
                "prep table added (smart dropout control, as for any unhinted font)",
            ),
            fixed.changes,
        )
        assertEquals(emptyList(), fixed.kept)
        val after = tables(fixed.font)
        assertEquals(listOf("OS/2", "gasp", "glyf", "head", "prep"), after.keys.toList(), "in tag order")
        assertEquals(0, after.getValue("OS/2")[9].toInt())
        assertEquals(0xC0, after.getValue("OS/2")[63].toInt() and 0xFF)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5), after.getValue("glyf"))
        assertContentEquals(byteArrayOf(0, 1, 0, 1, -1, -1, 0, 15), after.getValue("gasp"))
        assertContentEquals(byteArrayOf(0xB8.toByte(), 1, -1, 0x85.toByte(), 0xB0.toByte(), 4, 0x8D.toByte()), after.getValue("prep"))
        // The whole file sums to the specification's constant once head.checkSumAdjustment is in place.
        assertEquals(0xB1B0AFBAL, SfntFixes.checksum(fixed.font, 0, fixed.font.size))
        // 5 tables: the largest power of two not above it is 4.
        assertContentEquals(byteArrayOf(0, 64, 0, 2, 0, 16), fixed.font.copyOfRange(6, 12))
    }

    @Test
    fun aFontThatIsNotForGoogleFontsGetsOnlyWhatItsLicenceSaysOfEmbedding() {
        val open = SfntFixes.apply(tinyFont(), stated = emptyList(), houseRules = false, freeEmbedding = true)
        assertEquals(listOf("OS/2 fsType 4 -> 0 (installable embedding)"), open.changes)
        val own = tinyFont()
        assertSame(own, SfntFixes.apply(own, stated = emptyList(), houseRules = false, freeEmbedding = false).font)
    }

    @Test
    fun whatTheProjectStatesIsKeptAndSaid() {
        val fixed = SfntFixes.apply(tinyFont(), stated = listOf("fsType", "fsSelection"))
        assertEquals(
            listOf(
                "OS/2 fsType stays 4: the project states it (openTypeOS2Type); Google Fonts asks for 0",
                "OS/2 fsSelection stays without USE_TYPO_METRICS: the project states it (openTypeOS2Selection)",
            ),
            fixed.kept,
        )
        assertEquals(4, tables(fixed.font).getValue("OS/2")[9].toInt())
    }

    @Test
    fun aHintedFontKeepsItsOwnGaspAndPrepAndAFixedFontIsLeftAlone() {
        val hinted = SfntFixes.apply(tinyFont("fpgm" to byteArrayOf(0)), stated = emptyList())
        assertEquals(setOf("OS/2", "fpgm", "head"), tables(hinted.font).keys)
        val again = SfntFixes.apply(hinted.font, stated = emptyList())
        assertEquals(emptyList(), again.changes)
        assertSame(hinted.font, again.font)
    }

    private fun numbers(vararg values: Int): ByteArray = values.flatMap { listOf((it shr 8).toByte(), it.toByte()) }.toByteArray()

    @Test
    fun aFontWithAWeightAxisNamesItsWeightsAndMarksItsOverlaps() {
        val wght = "wght".encodeToByteArray()
        // One axis from 400 to 700 named 256, and two instances, 400 named 257 and 700 named 258.
        val fvar =
            numbers(1, 0, 16, 2, 1, 20, 2, 8) + wght + numbers(400, 0, 400, 0, 700, 0, 0, 256) +
                numbers(257, 0, 400, 0) + numbers(258, 0, 700, 0)
        // A letter of one contour with a one-byte program and two points, then one built of others.
        val drawn = numbers(1, 0, 0, 0, 0, 1, 1) + byteArrayOf(7, 1, 1) + byteArrayOf(0)
        val built = numbers(0xFFFF, 0, 0, 0, 0, 0)
        val fixed = SfntFixes.apply(tinyFont("fvar" to fvar, "glyf" to drawn + built, "loca" to numbers(0, 9, 15)), emptyList())
        val after = tables(fixed.font)
        assertContentEquals(
            numbers(1, 1, 8, 1, 0, 20, 2, 0, 28, 2) + wght + numbers(256, 0) +
                numbers(4, 20, 3, 0, 2, 257, 400, 0, 700, 0, 1, 0, 0, 258, 700, 0),
            after.getValue("STAT"),
        )
        val glyf = after.getValue("glyf")
        assertEquals(0x41, glyf[15].toInt(), "the first point's flag, after the program")
        assertEquals(1, glyf[16].toInt(), "and no other")
        assertContentEquals(built, glyf.copyOfRange(18, 30))
        assertEquals(2, fixed.changes.count { "weight" in it })
        assertEquals(emptyList(), SfntFixes.apply(fixed.font, emptyList()).changes, "a second pass finds nothing to do")
    }

    @Test
    fun somethingThatIsNotAFontIsRefused() {
        assertFailsWith<IllegalArgumentException> { SfntFixes.apply(ByteArray(0), emptyList()) }
        assertFailsWith<IllegalArgumentException> { SfntFixes.apply("OTTO and more".encodeToByteArray(), emptyList()) }
        assertFailsWith<IllegalArgumentException> { SfntFixes.apply(tinyFont().copyOf(80), emptyList()) }
    }
}
