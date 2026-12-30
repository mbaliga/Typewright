// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo

/**
 * Which of a font's facts belong to the whole family. Its name, its people, its licence, its version, its em and its line heights are the same
 * in every weight, or a menu would show two families and a line of text would jump as it turned bold. The style's own name, its weight, its
 * letter heights and its hints are each weight's own.
 */
internal object FamilyInfo {
    /** [info], one weight's font info, with everything that changed for the family between [before] and [after], another weight's, changed in it too. */
    fun carried(
        info: UfoFontInfo,
        before: UfoFontInfo,
        after: UfoFontInfo,
    ): UfoFontInfo {
        fun <T> field(of: (UfoFontInfo) -> T): T = if (of(before) == of(after)) of(info) else of(after)
        val otherBefore = before.other.toMap()
        val otherAfter = after.other.toMap()
        val changed = (otherBefore.keys + otherAfter.keys).filter { it !in WEIGHTS_OWN && otherBefore[it] != otherAfter[it] }.toSet()
        val family = after.familyName
        val named = if (family == null || before.familyName == family) info else FontName.called(info, family)
        return named.copy(
            familyName = field { it.familyName },
            unitsPerEm = field { it.unitsPerEm },
            ascender = field { it.ascender },
            descender = field { it.descender },
            versionMajor = field { it.versionMajor },
            versionMinor = field { it.versionMinor },
            copyright = field { it.copyright },
            trademark = field { it.trademark },
            openTypeNameDesigner = field { it.openTypeNameDesigner },
            openTypeNameDesignerURL = field { it.openTypeNameDesignerURL },
            openTypeNameManufacturer = field { it.openTypeNameManufacturer },
            openTypeNameManufacturerURL = field { it.openTypeNameManufacturerURL },
            openTypeNameLicense = field { it.openTypeNameLicense },
            openTypeNameLicenseURL = field { it.openTypeNameLicenseURL },
            openTypeNamePreferredFamilyName = field { it.openTypeNamePreferredFamilyName },
            postscriptFontName = postScriptName(named, before, after),
            openTypeOS2VendorID = field { it.openTypeOS2VendorID },
            openTypeHheaAscender = field { it.openTypeHheaAscender },
            openTypeHheaDescender = field { it.openTypeHheaDescender },
            openTypeHheaLineGap = field { it.openTypeHheaLineGap },
            openTypeOS2TypoAscender = field { it.openTypeOS2TypoAscender },
            openTypeOS2TypoDescender = field { it.openTypeOS2TypoDescender },
            openTypeOS2TypoLineGap = field { it.openTypeOS2TypoLineGap },
            openTypeOS2WinAscent = field { it.openTypeOS2WinAscent },
            openTypeOS2WinDescent = field { it.openTypeOS2WinDescent },
            other =
                (named.other.filterNot { it.first in changed } + otherAfter.filterKeys { it in changed }.toList()).sortedBy { it.first },
        )
    }

    /** `Tide-Bold` when the family `Tide`, whose Regular was `Tide-Regular`, becomes `Tide`'s new name: the part before the hyphen is the family's. */
    private fun postScriptName(
        info: UfoFontInfo,
        before: UfoFontInfo,
        after: UfoFontInfo,
    ): String? {
        val own = info.postscriptFontName ?: return null
        val old = before.postscriptFontName?.substringBefore('-') ?: return own
        val new = after.postscriptFontName?.substringBefore('-') ?: return own
        return if (old != new && own.substringBefore('-') == old) new + own.removePrefix(old) else own
    }

    /** The keys of `fontinfo.plist` outside [UfoFontInfo]'s own properties that each weight states for itself. */
    private val WEIGHTS_OWN =
        setOf(
            "openTypeOS2WeightClass",
            "openTypeOS2Selection",
            "openTypeOS2Panose",
            "openTypeNameUniqueID",
            "openTypeNameCompatibleFullName",
            "styleMapFamilyName",
            "styleMapStyleName",
            "macintoshFONDName",
            "postscriptFullName",
            "postscriptWeightName",
            "postscriptUniqueID",
            "postscriptBlueValues",
            "postscriptOtherBlues",
            "postscriptFamilyBlues",
            "postscriptFamilyOtherBlues",
            "postscriptStemSnapH",
            "postscriptStemSnapV",
            "postscriptForceBold",
            "postscriptDefaultWidthX",
            "postscriptNominalWidthX",
        )
}
