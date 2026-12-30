// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.glyphset

/** What a glyph is called and which character brings it up, from what a person types for it. */
object GlyphNames {
    private val all by lazy { GoogleGlyphSet.entries.last().glyphs }
    private val byName by lazy { all.associateBy { it.name } }
    private val byCode by lazy { all.filter { it.codePoint != null }.associateBy { it.codePoint } }

    /**
     * The glyph [typed] stands for: the character itself (`é`), Google's name for one (`eacute`) or its number (`uni00E9`, `u1F600`). A name that
     * is none of these is kept as it is, with no code point: nothing a reader types brings such a glyph up.
     */
    fun of(typed: String): GlyphSetEntry {
        val text = typed.trim()
        val code = singleCharacter(text)
        return when {
            code != null -> byCode[code] ?: GlyphSetEntry(nameOf(code), code)
            else -> byName[text] ?: GlyphSetEntry(text, numbered(text))
        }
    }

    /** The character the glyph called [name] is for, or null when the name does not say. */
    fun codePointOf(name: String): Int? = singleCharacter(name) ?: byName[name]?.codePoint ?: numbered(name)

    /** [text] as one character, whichever plane it is in, or null when it is none or more than one. */
    private fun singleCharacter(text: String): Int? =
        when {
            text.length == 1 && !text[0].isSurrogate() -> {
                text[0].code
            }

            text.length == 2 && text[0].isHighSurrogate() && text[1].isLowSurrogate() -> {
                FIRST_BEYOND + ((text[0].code - HIGH) shl SURROGATE_BITS) + (text[1].code - LOW)
            }

            else -> {
                null
            }
        }

    private fun nameOf(code: Int): String {
        if (code in 'A'.code..'Z'.code || code in 'a'.code..'z'.code) return code.toChar().toString()
        val hex = code.toString(HEX).uppercase()
        return if (code < FIRST_BEYOND) "uni" + hex.padStart(4, '0') else "u$hex"
    }

    /** The number in `uni00E9` or `u1F600`, the two forms the font formats define. */
    private fun numbered(name: String): Int? {
        val hex =
            Regex("uni([0-9A-F]{4})").matchEntire(name)?.groupValues?.get(1)
                ?: Regex("u([0-9A-F]{4,6})").matchEntire(name)?.groupValues?.get(1)
                ?: return null
        return hex.toInt(HEX).takeIf { it <= LAST_CHARACTER && it !in SURROGATES }
    }

    private const val HEX = 16
    private const val HIGH = 0xD800
    private const val LOW = 0xDC00
    private const val SURROGATE_BITS = 10
    private const val FIRST_BEYOND = 0x10000
    private const val LAST_CHARACTER = 0x10FFFF
    private val SURROGATES = 0xD800..0xDFFF
}
