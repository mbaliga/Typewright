// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.report

import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.project.ApprovalOrigin
import com.asoc.candlepunch.project.Brief
import com.asoc.candlepunch.project.BriefSource
import com.asoc.candlepunch.project.GlyphLock
import com.asoc.candlepunch.project.GlyphRef
import com.asoc.candlepunch.project.Master

/**
 * What the project records of where [master]'s outlines began, for the Source-is-a-fossil check, or null
 * when it records nothing that bears on it.
 *
 * Three things bear on it: that the project began from a font the person brought ([Brief.source] is [BriefSource.FONT]); that it was a compiled
 * file and not a UFO ([Brief.compiled]); and, per glyph, who approved the outline ([ApprovalOrigin.IMPORT] for the import itself). A project
 * made before the second was recorded still shows it by the one trace a TrueType file leaves in the outlines it was imported with, quadratic
 * curves, until they are turned into others: there [ImportProvenance.fromCompiledFont] is our own estimate, and the check that uses it says so.
 *
 * A glyph is "still as imported" when its approval came from the import and its outline is the one that was approved, turned into other curves
 * or not. So is one of a weight that began as a copy of another of the [masters], while it has the outline of such a glyph.
 */
fun importProvenanceOf(
    master: Master,
    locks: Map<GlyphRef, GlyphLock>,
    brief: Brief,
    masters: List<Master> = listOf(master),
    sourceFileName: String? = null,
): ImportProvenance? {
    if (brief.source != BriefSource.FONT) return null

    fun imported(
        glyph: Glyph,
        of: Master,
    ): GlyphLock? = locks[GlyphRef(of.id, glyph.name)]?.takeIf { it.origin == ApprovalOrigin.IMPORT }
    val outlined = master.ufo.glyphs.filter { it.contours.isNotEmpty() }
    val copiedFrom =
        masters.filter { it.id != master.id }.flatMap { other ->
            other.ufo.glyphs.filter { glyph -> imported(glyph, other)?.approved?.contours == glyph.contours }
        }
    val theirs = copiedFrom.filter { it.contours.isNotEmpty() }.groupBy({ it.name }, { it.contours })
    val untouched =
        outlined.count { glyph ->
            val lock = locks[GlyphRef(master.id, glyph.name)]
            if (lock == null || lock.origin != ApprovalOrigin.IMPORT) {
                lock == null && theirs[glyph.name].orEmpty().any { it == glyph.contours }
            } else {
                glyph.contours == lock.approved.contours
            }
        }
    val quadratic =
        outlined.any { glyph ->
            imported(glyph, master)
                ?.approved
                ?.contours
                .orEmpty()
                .any { it.format == CurveFormat.QUADRATIC }
        }
    return ImportProvenance(
        fromCompiledFont = brief.compiled || quadratic,
        untouchedGlyphs = untouched,
        outlineGlyphs = outlined.size,
        sourceFileName = sourceFileName,
    )
}

/** The family and style names of every master but [defaultMaster], for the Names check's uniqueness test. */
fun otherMasterNames(
    masters: List<Master>,
    defaultMaster: Master,
): List<MasterNames> =
    masters
        .filter { it.id != defaultMaster.id }
        .map { MasterNames(it.ufo.fontInfo.familyName, it.ufo.fontInfo.styleName) }
