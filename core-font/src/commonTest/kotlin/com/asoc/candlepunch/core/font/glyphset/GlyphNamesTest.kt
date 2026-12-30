// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.glyphset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GlyphNamesTest {
    private fun named(typed: String): Pair<String, Int?> = GlyphNames.of(typed).let { it.name to it.codePoint }

    @Test
    fun aCharacterItsNameAndItsNumberAreTheSameGlyph() {
        assertEquals("eacute" to 0xE9, named("é"))
        assertEquals("eacute" to 0xE9, named("eacute"))
        assertEquals("ampersand" to 0x26, named("&"))
        assertEquals("a" to 0x61, named(" a "))
        assertEquals("one" to 0x31, named("1"))
        assertEquals("uni0416" to 0x416, named("Ж"))
        assertEquals("uni0416" to 0x416, named("uni0416"))
        assertEquals("u1F600" to 0x1F600, named("\uD83D\uDE00"))
        assertEquals("u1F600" to 0x1F600, named("u1F600"))
    }

    @Test
    fun aNameOfNoCharacterIsKeptAndSaysSo() {
        assertEquals("a.alt" to null, named("a.alt"))
        assertEquals("mine" to null, named("mine"))
        assertNull(GlyphNames.codePointOf("uniD800"), "half a character is none")
    }
}
