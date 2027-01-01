// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.glyphset.BuildMetrics
import com.asoc.candlepunch.core.font.glyphset.BuiltGlyph
import com.asoc.candlepunch.core.font.glyphset.GlyphBuilder
import com.asoc.candlepunch.core.font.glyphset.GlyphSetCoverage
import com.asoc.candlepunch.core.font.glyphset.GlyphSetEntry
import com.asoc.candlepunch.core.font.glyphset.GoogleGlyphSet
import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.outlineBounds

/** Filling a font up to one of Google's glyph sets: where it stands, building what can be built, and starting what has to be drawn. */
object GlyphSetEdits {
    /** Where [ufo] stands with [set], measured on its own letters where its font info does not say. */
    fun coverage(
        ufo: UfoProject,
        set: GoogleGlyphSet,
    ): GlyphSetCoverage = GlyphBuilder(ufo.glyphs, metricsOf(ufo)).coverage(set)

    /** The heights marks are placed by. */
    fun metricsOf(ufo: UfoProject): BuildMetrics {
        val info = ufo.fontInfo
        val em = info.unitsPerEm?.takeIf { it > 0 } ?: DEFAULT_EM

        fun heightOf(vararg names: String): Int? =
            names.firstNotNullOfOrNull { name ->
                ufo.glyphs
                    .firstOrNull { it.name == name }
                    ?.outlineBounds()
                    ?.yMax
            }
        return BuildMetrics(
            unitsPerEm = em,
            xHeight = heightOf("x", "v", "z") ?: info.xHeight ?: (em * X_HEIGHT_SHARE).toInt(),
            capHeight = heightOf("H", "I", "E") ?: info.capHeight ?: (em * CAP_HEIGHT_SHARE).toInt(),
            italicAngle = italicAngleOf(info),
        )
    }

    /** The slant an italic's font info names: the marks of a leaning letter stand over it along that slant, not straight above. */
    private fun italicAngleOf(info: UfoFontInfo): Double =
        when (val said = info.other.firstOrNull { (key, _) -> key == "italicAngle" }?.second) {
            is PlistValue.PReal -> said.value
            is PlistValue.PInteger -> said.value.toDouble()
            else -> 0.0
        }

    /** Puts all of [built] into [master] as one step. One that was started and left empty is filled in where it stands. Null for none. */
    fun build(
        master: Master,
        built: List<BuiltGlyph>,
    ): FontCommand? {
        if (built.isEmpty()) return null
        val there = master.ufo.glyphs.mapTo(HashSet()) { it.name }
        val commands =
            built.map { (_, glyph) ->
                if (glyph.name in there) {
                    SetComponents(GlyphRef(master.id, glyph.name), glyph.components, glyph.advanceWidth, glyph.anchors)
                } else {
                    AddGlyph(master.id, glyph)
                }
            }
        return Batch(if (built.size == 1) "Build ${built.single().glyph.name}" else "Build ${built.size} glyphs", commands)
    }

    /**
     * An empty glyph for [entry], as wide as the font's n, to be drawn in; null when the font has a glyph of that name already. A space has
     * nothing to draw, so it is made the width a space suits, and the no-break space the width of the font's own space. It comes along with the
     * first letter of a font that has none, since nobody thinks to ask for it and words run together without it, and brings its no-break twin.
     */
    fun start(
        master: Master,
        entry: GlyphSetEntry,
    ): FontCommand? {
        if (master.ufo.glyphs.any { it.name == entry.name }) return null
        val model = MODELS.firstNotNullOfOrNull { name -> master.ufo.glyphs.firstOrNull { it.name == name && it.contours.isNotEmpty() } }
        val em = master.ufo.fontInfo.unitsPerEm ?: DEFAULT_EM
        val width =
            when (entry.codePoint) {
                SpaceGlyph.CODE -> SpaceGlyph.suggestedWidth(master.ufo)
                NO_BREAK_SPACE -> SpaceGlyph.of(master.ufo)?.advanceWidth ?: SpaceGlyph.suggestedWidth(master.ufo)
                else -> model?.advanceWidth ?: (em * WIDTH_SHARE).toInt()
            }
        val letter = AddGlyph(master.id, Glyph(entry.name, width, emptyList(), unicodes = listOfNotNull(entry.codePoint)))
        if (entry.codePoint == SpaceGlyph.CODE || SpaceGlyph.of(master.ufo) != null) return letter
        val space = Glyph(SpaceGlyph.NAME, SpaceGlyph.suggestedWidth(master.ufo), emptyList(), unicodes = listOf(SpaceGlyph.CODE))
        val twin = Glyph(NO_BREAK_SPACE_NAME, space.advanceWidth, emptyList(), unicodes = listOf(NO_BREAK_SPACE))
        val there = master.ufo.glyphs.any { it.name == twin.name || NO_BREAK_SPACE in it.unicodes } || entry.codePoint == NO_BREAK_SPACE
        return Batch(letter.label, listOfNotNull(letter, AddGlyph(master.id, space), AddGlyph(master.id, twin).takeIf { !there }))
    }

    private val MODELS = listOf("n", "o", "H")
    private const val NO_BREAK_SPACE = 0xA0
    private const val NO_BREAK_SPACE_NAME = "nbspace"
    private const val DEFAULT_EM = 1000
    private const val X_HEIGHT_SHARE = 0.5
    private const val CAP_HEIGHT_SHARE = 0.7
    private const val WIDTH_SHARE = 0.6
}
