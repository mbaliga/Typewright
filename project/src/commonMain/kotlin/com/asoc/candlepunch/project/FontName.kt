// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo

/**
 * What a font is called. A project and the font in it are named together until somebody names one of them on its own: the family name is what a
 * menu shows once the font is installed, and a font called "Untitled" tells nobody anything.
 */
object FontName {
    /** What a new project and its font are called until they get a name. */
    const val STAND_IN: String = "Untitled"

    private val STAND_INS = Regex("$STAND_IN( [0-9]+)?", RegexOption.IGNORE_CASE)

    /** Whether [name] is no name yet: nothing, "Untitled", or "Untitled 2". */
    fun isStandIn(name: String?): Boolean = name.isNullOrBlank() || STAND_INS.matches(name.trim())

    /** [info] with [family] for its family name, and its other names changed where they were made from the old one. */
    fun called(
        info: UfoFontInfo,
        family: String,
    ): UfoFontInfo {
        val old = info.familyName
        val oldInPostScript = old?.let(::inPostScript).orEmpty() + "-"
        val postScript = info.postscriptFontName
        // A full name starts with the family's, and the one an old menu lists it under may be it alone.
        val renamed =
            info.other.map { (key, value) ->
                val said = (value as? PlistValue.PString)?.value
                val held = key in HOLDS_THE_FAMILY && !old.isNullOrEmpty() && said?.startsWith(old) == true
                val rest = if (held) said?.removePrefix(old) else null
                if (rest != null && (rest.isEmpty() || rest.startsWith(" "))) key to PlistValue.PString(family + rest) else key to value
            }
        return info.copy(
            other = renamed,
            familyName = family,
            openTypeNamePreferredFamilyName = info.openTypeNamePreferredFamilyName?.let { if (it == old) family else it },
            postscriptFontName =
                if (postScript != null && old != null && postScript.startsWith(oldInPostScript)) {
                    "${inPostScript(family)}-${postScript.removePrefix(oldInPostScript)}"
                } else {
                    postScript
                },
        )
    }

    private val HOLDS_THE_FAMILY = setOf("postscriptFullName", "styleMapFamilyName", "openTypeNameCompatibleFullName", "macintoshFONDName")

    /** A name as a PostScript name holds it: printable ASCII without spaces and without the brackets, slashes and percent signs it reserves. */
    private fun inPostScript(name: String): String = name.filter { it in '!'..'~' && it !in "[](){}<>/%" }
}

/**
 * Calls the project [name]. The font in it takes the name too while it has none of its own ([FontName.isStandIn]) or has the project's old one;
 * a font that was opened from a file keeps the name it came with.
 */
fun ProjectSession.rename(name: String) {
    val state = state.value
    val manifest = state.meta.manifest
    val font = state.font.defaultMaster
    val family = font?.ufo?.fontInfo?.familyName
    val follows = FontName.isStandIn(family) || (family == manifest.name && manifest.brief.source != BriefSource.FONT)
    if (name != manifest.name) update(MetaChange.Rename(name))
    if (font != null && follows && family != name) execute(UpdateFontInfo(font.id, FontName.called(font.ufo.fontInfo, name)))
}

/** Calls the font [name], and the project too while that has no name of its own. */
fun ProjectSession.nameFont(name: String) {
    val state = state.value
    val font = state.font.defaultMaster ?: return
    execute(UpdateFontInfo(font.id, FontName.called(font.ufo.fontInfo, name)))
    if (FontName.isStandIn(state.meta.manifest.name)) update(MetaChange.Rename(name))
}
