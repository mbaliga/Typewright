// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.glyphset.GlyphNames

/** What asking for a letter to be deleted or renamed comes to. */
sealed interface LetterEdit {
    /** [command] does it, as one step to undo; [then] is the letter to look at afterwards, and [said] what happened. */
    data class Run(
        val command: FontCommand,
        val then: GlyphRef,
        val said: String,
    ) : LetterEdit

    /** It cannot be done, for [reason] in plain words. */
    data class Refused(
        val reason: String,
    ) : LetterEdit
}

/** Taking a letter out of the font and calling it something else: both in every weight, since the weights have the same letters. */
object LetterEdits {
    /**
     * Deletes [letter] with its kerning. Refused for one that is approved in some weight, as every change to an approved letter is, and for the
     * only letter there is. Letters built from it keep their shape and become drawings of their own ([Components]).
     */
    fun delete(
        font: FontState,
        letter: GlyphRef,
    ): LetterEdit {
        val glyphs =
            font
                .master(letter.master)
                ?.ufo
                ?.glyphs
                .orEmpty()
        val at = glyphs.indexOfFirst { it.name == letter.glyph }
        if (at < 0) return LetterEdit.Refused(Refusal.NoSuchGlyph(letter).message)
        if (glyphs.size == 1) return LetterEdit.Refused("It is the only letter in the font. Clear it to start it again.")
        approvedIn(font, letter.glyph)?.let { return LetterEdit.Refused("It is marked as done$it. Unlock it first.") }
        val next = glyphs.getOrNull(at + 1) ?: glyphs[at - 1]
        val built = glyphs.count { glyph -> glyph.components.any { it.base == letter.glyph } }
        val alone =
            when (built) {
                0 -> ""
                1 -> " The letter built from it keeps its shape."
                else -> " The $built letters built from it keep their shapes."
            }
        val where = if (font.masters.size > 1) ", in every weight" else ""
        return LetterEdit.Run(
            RemoveGlyph(letter),
            GlyphRef(letter.master, next.name),
            "${letter.glyph} is out of the font$where.$alone Undo brings it back.${stillInFeatures(font, letter)}",
        )
    }

    /**
     * Calls [letter] what was [typed]: a character (`é`), or a name (`eacute`, `a.alt`). A character, or a name that stands for one, also says
     * what a reader types to get it. A name with a suffix is of another form of a letter, which nobody types; any other name leaves the
     * characters as they are.
     */
    fun rename(
        font: FontState,
        letter: GlyphRef,
        typed: String,
    ): LetterEdit {
        val glyph = font.glyph(letter) ?: return LetterEdit.Refused(Refusal.NoSuchGlyph(letter).message)
        val meant = GlyphNames.of(typed)
        val name =
            when (val checked = KerningGroupEdits.checkGlyphName(meant.name)) {
                is KerningGroupEdits.GlyphNameCheck.Bad -> {
                    return LetterEdit.Refused(if (typed.isBlank()) "Type a character or a name." else checked.reason)
                }

                is KerningGroupEdits.GlyphNameCheck.Ok -> {
                    checked.name
                }
            }
        val code = meant.codePoint
        val unicodes =
            when {
                code != null -> if (code in glyph.unicodes) glyph.unicodes else listOf(code)
                '.' in name.drop(1) -> emptyList()
                else -> glyph.unicodes
            }
        val others =
            font
                .master(letter.master)
                ?.ufo
                ?.glyphs
                .orEmpty()
                .filter { it.name != letter.glyph }
        others.firstOrNull { it.name == name }?.let { return LetterEdit.Refused("The font has a $name already.") }
        others.firstOrNull { it.unicodes.any(unicodes::contains) }?.let {
            return LetterEdit.Refused("${it.name} is what a reader gets for that character already. Rename or delete that one first.")
        }
        if (name == letter.glyph && unicodes == glyph.unicodes) return LetterEdit.Refused("That is what it is called now.")
        val to = GlyphRef(letter.master, name)
        val commands =
            listOfNotNull(
                RenameGlyph(letter, name).takeIf { name != letter.glyph },
                SetUnicodes(to, unicodes).takeIf { unicodes != glyph.unicodes },
            )
        val gets =
            when {
                unicodes == glyph.unicodes -> ""
                unicodes.isEmpty() -> " No character brings it up now, only a feature can."
                else -> " A reader gets it by typing ${unicodes.joinToString(", ") { characterOf(it) }}."
            }
        val left = if (name != letter.glyph) stillInFeatures(font, letter) else ""
        return LetterEdit.Run(commands.singleOrNull() ?: Batch("Rename a letter", commands), to, "${letter.glyph} is $name now.$gets$left")
    }

    /** What is left to do where the font's feature code names [letter], which a build would stop at; "" where it does not. */
    private fun stillInFeatures(
        font: FontState,
        letter: GlyphRef,
    ): String {
        val name = Regex("""(?<![\w.])${Regex.escape(letter.glyph)}(?![\w.])""")
        val named =
            font.masters.any {
                name.containsMatchIn(
                    it.ufo.kerningInfo.features
                        .orEmpty(),
                )
            }
        return if (named) " The font's features still say ${letter.glyph}: change it there too, in Space." else ""
    }

    /** " in Bold" for the first weight in which [name] is approved, "" where the font has one weight only, null where it is approved in none. */
    private fun approvedIn(
        font: FontState,
        name: String,
    ): String? {
        val weight = font.masters.firstOrNull { font.locks[GlyphRef(it.id, name)]?.state == LockState.LOCKED } ?: return null
        return if (font.masters.size == 1) "" else " in ${weight.styleName}"
    }

    private fun characterOf(code: Int): String {
        val number = "U+" + code.toString(HEX).uppercase().padStart(4, '0')
        if (code <= SPACE || code in CONTROLS) return number
        return if (code < BEYOND) code.toChar().toString() else number
    }

    private const val HEX = 16
    private const val SPACE = 0x20
    private const val BEYOND = 0x10000
    private val CONTROLS = 0x7F..0xA0
}
