// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.sfnt

import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Point
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** `GPOS` read from tables laid out here by hand. The same reader was compared pair by pair with HarfBuzz on six real fonts (24 Dec 2026). */
class GposTableTest {
    private fun words(vararg values: Int): List<Int> = values.toList()

    private fun tag(text: String): List<Int> = listOf(text[0].code * 256 + text[1].code, text[2].code * 256 + text[3].code)

    private fun bytes(words: List<Int>): ByteArray =
        ByteArray(words.size * 2) { i ->
            (
                words[i / 2] shr (
                    if (i % 2 ==
                        0
                    ) {
                        8
                    } else {
                        0
                    }
                )
            ).toByte()
        }

    /** A table with one feature [name] whose one lookup of [type] has [subtables]. */
    private fun table(
        name: String,
        type: Int,
        vararg subtables: List<Int>,
    ): ByteArray {
        val scripts = words(1) + tag("DFLT") + words(8) + words(4, 0) + words(0, 0xFFFF, 1, 0)
        val features = words(1) + tag(name) + words(8) + words(0, 1, 0)
        val header = 6 + 2 * subtables.size
        val offsets = subtables.runningFold(header) { at, subtable -> at + subtable.size * 2 }.dropLast(1)
        val lookups = words(1, 4) + words(type, 0, subtables.size) + offsets + subtables.flatMap { it }
        val scriptsAt = 10
        val featuresAt = scriptsAt + scripts.size * 2
        return bytes(words(1, 0, scriptsAt, featuresAt, featuresAt + features.size * 2) + scripts + features + lookups)
    }

    private fun read(table: ByteArray) = readGposTable(ByteCursor(table), 10)

    private val names = listOf(".notdef", "A", "Agrave", "V", "W", "o", "e", "acutecomb", "x", "y")

    /** Glyph 1 before glyph 3 by −50, and before glyph 5 by −20. */
    private val single = words(1, 22, 4, 0, 1, 12) + words(2) + words(3, -50 and 0xFFFF, 5, -20 and 0xFFFF) + words(1, 1, 1)

    /** Glyphs 1 and 2 before glyphs 3 and 4 by −70. */
    private val classes =
        words(2, 24, 4, 0, 32, 42, 1, 2) + words(0, -70 and 0xFFFF) + words(0, 0) +
            words(1, 2, 1, 2) + words(1, 1, 2, 0, 0) + words(1, 3, 2, 1, 1)

    @Test
    fun aPairOnItsOwnComesBeforeItsClass() {
        val gpos = read(table("kern", 2, single, classes))
        assertEquals(mapOf(3 to -50, 5 to -20, 4 to -70), gpos.kerning[1])
        assertEquals(mapOf(3 to -70, 4 to -70), gpos.kerning[2])
    }

    @Test
    fun glyphsThatKernAlikeBecomeGroupsAgain() {
        val ufo = read(table("kern", 2, classes)).toUfoKerning(names::get)
        assertEquals(mapOf("public.kern2.V" to listOf("V", "W"), "public.kern1.A" to listOf("A", "Agrave")), ufo.groups)
        assertEquals(mapOf("public.kern1.A" to mapOf("public.kern2.V" to -70.0)), ufo.kerning)
    }

    @Test
    fun aPairInAnExtensionLookupIsReadToo() {
        val extension = words(1, 2, 0, 8) + classes
        assertEquals(mapOf(3 to -70, 4 to -70), read(table("kern", 9, extension)).kerning[1])
    }

    @Test
    fun anAccentsPlacesAreNamedForItsMarks() {
        val marks = words(1, 12, 18, 1, 24, 36) + words(1, 1, 7) + words(1, 1, 5) + words(1, 0, 6, 1, 0, 700) + words(1, 4, 1, 250, 500)
        val anchors = read(table("mark", 4, marks)).toAnchors { if (it == 7) listOf(0x301) else emptyList() }
        assertEquals(mapOf(7 to listOf(Anchor("_top", Point(0, 700))), 5 to listOf(Anchor("top", Point(250, 500)))), anchors)
    }

    /** Two scripts, `latn` with `kern` lookup 0 and `cyrl` with `kern` lookups 1 and an `mkmk` nobody reads. */
    @Test
    fun everyScriptsKerningIsReadAndLatinsIsKeptWhereTwoDisagree() {
        val scripts =
            words(2) + tag("cyrl") + words(14) + tag("latn") + words(28) +
                words(4, 0) + words(0, 0xFFFF, 2, 1, 2) + words(4, 0) + words(0, 0xFFFF, 1, 0)
        val features =
            words(3) + tag("kern") + words(20) + tag("kern") + words(26) + tag("mkmk") + words(32) + words(0, 1, 0) + words(0, 1, 1) +
                words(0, 0)
        val cyrillic = words(1, 22, 4, 0, 1, 12) + words(2) + words(3, -5 and 0xFFFF, 8, -30 and 0xFFFF) + words(1, 1, 1)
        val first = words(2, 0, 1) + words(8) + single
        val second = words(2, 0, 1) + words(8) + cyrillic
        val lookups = words(2, 6, 6 + first.size * 2) + first + second
        val featuresAt = 10 + scripts.size * 2
        val gpos = read(bytes(words(1, 0, 10, featuresAt, featuresAt + features.size * 2) + scripts + features + lookups))
        assertEquals(mapOf(3 to -50, 5 to -20, 8 to -30), gpos.kerning[1])
        assertEquals(setOf("mkmk"), gpos.unread)
    }

    @Test
    fun aTableCutShortIsRefusedAndNotReadPastItsEnd() {
        val whole = table("kern", 2, classes)
        assertFailsWith<IllegalArgumentException> { read(whole.copyOf(whole.size - 6)) }
    }
}
