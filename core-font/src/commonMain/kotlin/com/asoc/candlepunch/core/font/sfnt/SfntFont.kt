// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.sfnt

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.placedContours

/**
 * A parsed TrueType-outline (`glyf`) sfnt font: every table [readSfntFont] knows how to read, plus
 * [glyph] and [allGlyphs] to get `core-geometry` [Glyph]s with composite glyphs already decomposed
 * (see [decomposeGlyf]). CFF-outline fonts are out of `core-font`'s v1 scope
 * (docs/ARCHITECTURE_REVIEW.md section 3 `:core-font`: "No CFF in v1: google/fonts ships only
 * TTF."); [readSfntFont] rejects one with a clear message rather than silently returning an
 * outline-free font.
 */
class SfntFont internal constructor(
    val head: HeadTable,
    val hhea: HheaTable,
    val maxp: MaxpTable,
    val hmtx: HmtxTable,
    val cmap: CmapTable,
    val name: NameTable,
    val os2: Os2Table?,
    val post: PostTable?,
    private val glyphOrder: List<String>,
    private val rawGlyphs: List<RawGlyfRecord>,
    /** The four-character tag of every table in the font's directory, e.g. `fvar` for a variable font or `GPOS` for kerning. */
    val tableTags: Set<String> = emptySet(),
    /** The `xMin` of each glyph's `glyf` header (null for a glyph with no outline), by glyph id; empty where unknown, which leaves every outline where `glyf` put it. */
    private val glyphXMin: List<Int?> = emptyList(),
    /** Kerning and accents' attachment points, where the font has a `GPOS` table that can be read. */
    val gpos: GposTable? = null,
) {
    /** Number of glyphs in the font, i.e. `maxp.numGlyphs`. */
    val numGlyphs: Int get() = maxp.numGlyphs

    /** How many glyphs the file builds out of other glyphs (accented letters, usually); [glyph] and [allGlyphs] return every one of them already flattened, and [glyphComponents] says what of. */
    val compositeGlyphCount: Int get() = rawGlyphs.count { it is RawGlyfRecord.Composite }

    /** Whether glyph [gid] is built out of other glyphs in the file. */
    fun isComposite(gid: Int): Boolean = rawGlyphs[gid] is RawGlyfRecord.Composite

    /** The resolved name of glyph [gid]: from `post` when it has names, else `"glyphNNNNN"`. */
    fun glyphName(gid: Int): String = glyphOrder[gid]

    /** The glyph id for Unicode code point [codePoint], via `cmap`'s best subtable, or `null` if unmapped. */
    fun glyphIdForCodePoint(codePoint: Int): Int? = cmap.bestMapping[codePoint]

    /**
     * Glyph [gid] as a `core-geometry` [Glyph], with any composite components already decomposed and
     * transformed, and drawn where a rasteriser draws it: the outline's left edge (the `xMin` of its
     * `glyf` header) sits on the glyph's `hmtx` left side bearing, so a font whose `glyf` coordinates
     * and `hmtx` disagree (the sample font's `n` is stored at x = 61 with a left side bearing of 46)
     * gives the outline every other tool shows. A font that keeps the two equal is untouched.
     */
    fun glyph(gid: Int): Glyph {
        val contours = decomposeGlyf(rawGlyphs, gid)
        val shift = glyphXMin.getOrNull(gid)?.let { hmtx[gid].leftSideBearing - it } ?: 0
        return Glyph(glyphOrder[gid], hmtx[gid].advanceWidth, if (shift == 0) contours else contours.map { it.shiftedRight(shift) })
    }

    /**
     * What glyph [gid] is built from, by glyph name, or an empty list for one that is drawn on its own. Also empty when naming the parts
     * would not say the same thing as the file: two glyphs share a part's name, or a part sits elsewhere once it is drawn by itself (its
     * `glyf` coordinates and its `hmtx` side bearing disagree, see [glyph]).
     */
    fun glyphComponents(gid: Int): List<GlyphComponent> {
        val record = rawGlyphs[gid] as? RawGlyfRecord.Composite ?: return emptyList()
        val components =
            record.components.map {
                GlyphComponent(glyphOrder[it.glyphIndex], it.xScale, it.scale01, it.scale10, it.yScale, it.dx, it.dy)
            }
        val byName = record.components.associate { glyphOrder[it.glyphIndex] to it.glyphIndex }
        if (byName.keys.any { name -> glyphOrder.count { it == name } != 1 }) return emptyList()
        return if (placedContours(components) { glyph(byName.getValue(it)) } == glyph(gid).contours) components else emptyList()
    }

    /** The glyph named [name], or `null` if no glyph has that resolved name (see [glyphName]). */
    fun glyph(name: String): Glyph? {
        val gid = glyphOrder.indexOf(name)
        return if (gid < 0) null else glyph(gid)
    }

    /** The glyph mapped from Unicode code point [codePoint] via `cmap`, or `null` if unmapped. */
    fun glyphForCodePoint(codePoint: Int): Glyph? = glyphIdForCodePoint(codePoint)?.let { glyph(it) }

    /** Every glyph in the font, in glyph-id (font) order. */
    fun allGlyphs(): List<Glyph> = List(numGlyphs) { glyph(it) }
}

/**
 * Reads [fontBytes] as a TrueType-outline sfnt font: the table directory, then `head`, `hhea`,
 * `maxp`, `loca`, `glyf` (simple and composite, decoded to `core-geometry` contours), `cmap`
 * (formats 4/12), `hmtx`, `name`, and `OS/2`/`post` when present. `glyf`, `loca`, `cmap` and `hmtx`
 * are required; a font missing any of them cannot have its glyphs or metrics read and is rejected
 * with a clear message, as is one whose `sfntVersion` marks it CFF-outline (`"OTTO"`) rather than
 * TrueType.
 */
fun readSfntFont(fontBytes: ByteArray): SfntFont {
    val directory = readSfntTableDirectory(fontBytes)
    require(directory.sfntVersion != SFNT_VERSION_CFF) {
        "font has CFF outlines (sfntVersion 'OTTO'); core-font reads only TrueType glyf-outline fonts in v1"
    }
    require(directory.sfntVersion == SFNT_VERSION_TRUETYPE || directory.sfntVersion == SFNT_VERSION_TRUE_TAG) {
        "unrecognised sfntVersion 0x${directory.sfntVersion.toString(16)}"
    }

    fun requiredCursor(tag: String): ByteCursor =
        directory.cursor(fontBytes, tag) ?: throw IllegalArgumentException("font has no '$tag' table")

    val head = readHeadTable(requiredCursor("head"))
    val hhea = readHheaTable(requiredCursor("hhea"))
    val maxp = readMaxpTable(requiredCursor("maxp"))

    val loca = readLocaTable(requiredCursor("loca"), maxp.numGlyphs, head.locaFormat)

    val glyfRecord = directory["glyf"] ?: throw IllegalArgumentException("font has no 'glyf' table")
    val rawGlyphs = List(maxp.numGlyphs) { gid -> readGlyfRecord(fontBytes, glyfRecord.offset, loca, gid) }
    val glyphXMin = List(maxp.numGlyphs) { gid -> readGlyfHeaderXMin(fontBytes, glyfRecord.offset, loca, gid) }

    val cmap = readCmapTable(requiredCursor("cmap"))
    val hmtx = readHmtxTable(requiredCursor("hmtx"), hhea.numberOfHMetrics, maxp.numGlyphs)
    val name = readNameTable(requiredCursor("name"))
    val os2 = directory.cursor(fontBytes, "OS/2")?.let { readOs2Table(it) }
    val post = directory.cursor(fontBytes, "post")?.let { readPostTable(it, maxp.numGlyphs) }

    // Kerning is worth having and never worth refusing a font for: a table that cannot be read is as if it were not there.
    val gpos =
        directory.cursor(fontBytes, "GPOS")?.let { cursor ->
            try {
                readGposTable(cursor, maxp.numGlyphs)
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IndexOutOfBoundsException) {
                null
            }
        }

    val postNames = post?.glyphNames
    val glyphOrder =
        List(maxp.numGlyphs) { gid ->
            postNames?.getOrNull(gid) ?: "glyph$gid"
        }

    return SfntFont(
        head = head,
        hhea = hhea,
        maxp = maxp,
        hmtx = hmtx,
        cmap = cmap,
        name = name,
        os2 = os2,
        post = post,
        glyphOrder = glyphOrder,
        rawGlyphs = rawGlyphs,
        tableTags = directory.tables.keys.toSet(),
        glyphXMin = glyphXMin,
        gpos = gpos,
    )
}

/** This contour moved [dx] font units to the right. */
private fun Contour.shiftedRight(dx: Int): Contour =
    Contour(points.map { ContourPoint(Point(it.point.x + dx, it.point.y), it.onCurve) }, format)
