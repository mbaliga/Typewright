// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.glyphset

/** A set of glyphs Google Fonts names, smallest first: a Latin font has to have [LATIN_CORE] to be taken in. */
enum class GoogleGlyphSet(
    val title: String,
    /** What the set is for, for the page that offers it. */
    val covers: String,
) {
    LATIN_CORE("Latin Core", "What Google Fonts asks of every Latin font: the languages of Europe and the Americas, and the usual signs."),
    LATIN_PLUS("Latin Plus", "Core, and more letters, figures and signs that Google recommends for a text family."),
    LATIN_VIETNAMESE("Vietnamese", "Core and Plus, and the letters with two accents that Vietnamese needs."),
    ;

    /** Every glyph of the set, in Google's order; a larger set begins with the smaller ones it holds. */
    val glyphs: List<GlyphSetEntry> by lazy {
        val own =
            when (this) {
                LATIN_CORE -> CORE_GLYPHS
                LATIN_PLUS -> PLUS_GLYPHS
                LATIN_VIETNAMESE -> VIETNAMESE_GLYPHS
            }
        val smaller = if (ordinal == 0) emptyList() else entries[ordinal - 1].glyphs
        smaller + own.split(';').filter { it.isNotEmpty() }.map(GlyphSetEntry::parse)
    }
}

/** One glyph of a [GoogleGlyphSet]: Google's [name] for it, its [codePoint] (null for one only a feature reaches) and what it can be built from. */
data class GlyphSetEntry(
    val name: String,
    val codePoint: Int?,
    val parts: GlyphParts? = null,
) {
    internal companion object {
        /** Reads `name code-point parts`, as tools/gen_glyph_sets.py writes it. */
        fun parse(text: String): GlyphSetEntry {
            val words = text.split(' ', limit = 3)
            return GlyphSetEntry(words[0], if (words[1] == "-") null else words[1].toInt(HEX), words.getOrNull(2)?.let(::partsOf))
        }

        private fun partsOf(text: String): GlyphParts {
            if ('+' in text) {
                val words = text.split('+')
                return GlyphParts.Accented(words.first().toInt(HEX), words.drop(1).map(::markOf))
            }
            val glyph = text.substringBefore(' ').toInt(HEX)
            return when (val how = text.substringAfter(' ', "")) {
                "" -> GlyphParts.Same(glyph)
                "alone" -> GlyphParts.Alone(glyph)
                "combining" -> GlyphParts.Combining(glyph)
                "turned" -> GlyphParts.Turned(glyph)
                "undotted" -> GlyphParts.Undotted(glyph)
                else -> GlyphParts.Repeated(glyph, how.removePrefix("x").toInt())
            }
        }

        private fun markOf(text: String): GlyphParts.Mark =
            when (text.last()) {
                '\'' -> GlyphParts.Mark(text.dropLast(1).toInt(HEX), GlyphParts.Form.SLIM)
                '^' -> GlyphParts.Mark(text.dropLast(1).toInt(HEX), GlyphParts.Form.TURNED_ABOVE)
                else -> GlyphParts.Mark(text.toInt(HEX), GlyphParts.Form.PLAIN)
            }

        private const val HEX = 16
    }
}

/** What a glyph can be built from, by the code points of the glyphs it uses. */
sealed interface GlyphParts {
    /** The code points of every glyph this uses. */
    val uses: List<Int>

    /** A letter with marks, in the order they are put on. */
    data class Accented(
        val letter: Int,
        val marks: List<Mark>,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(letter) + marks.map { it.codePoint }
    }

    /** One mark of [Accented]. */
    data class Mark(
        val codePoint: Int,
        val form: Form,
    )

    /** How a mark is drawn on its letter: as it is; like an apostrophe beside an ascender (the caron of ď); or turned half round above (ģ). */
    enum class Form { PLAIN, SLIM, TURNED_ABOVE }

    /** The same drawing under another code point: a no-break space is a space. */
    data class Same(
        val glyph: Int,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(glyph)
    }

    /** A combining mark standing by itself, with a width of its own. */
    data class Alone(
        val mark: Int,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(mark)
    }

    /** The accent that stands alone, as a mark that takes no width and sits on the letter before it. */
    data class Combining(
        val accent: Int,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(accent)
    }

    /** The glyph turned half round, sitting at the x-height: ¡ from !. */
    data class Turned(
        val glyph: Int,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(glyph)
    }

    /** The letter without its dot, as a drawing of its own. */
    data class Undotted(
        val letter: Int,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(letter)
    }

    /** The glyph [times] times in a row: … from . */
    data class Repeated(
        val glyph: Int,
        val times: Int,
    ) : GlyphParts {
        override val uses: List<Int> get() = listOf(glyph)
    }
}
