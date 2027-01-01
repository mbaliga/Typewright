// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.sfnt

/** Where a mark or a letter is attached, in font units. */
data class GposAnchor(
    val x: Int,
    val y: Int,
)

/** One set of attachment points: the [marks] that attach there and the [bases] they attach to, by glyph id. */
data class GposAttachment(
    val marks: Map<Int, GposAnchor>,
    val bases: Map<Int, GposAnchor>,
)

/**
 * What a font's `GPOS` table says of spacing and of accents: [kerning], first glyph to second glyph to the units between them, as a text
 * engine would apply it (only what is not zero), and the [attachments] of its `mark` feature and of the two Indic scripts have for the same.
 *
 * Read for every script in its default language: pair adjustments of both formats and mark-to-base attachments, behind extension lookups
 * too. A pair that two scripts give two values keeps that of the default and Latin ones. Variation deltas, contextual kerning and vertical
 * values are not read; [unread] names what of this kind the font has and this does not hold, by feature tag, `kern` for kerning that depends
 * on the letters around a pair.
 */
class GposTable(
    val kerning: Map<Int, Map<Int, Int>>,
    val attachments: List<GposAttachment>,
    val unread: Set<String> = emptySet(),
)

/** Reads the `GPOS` table that begins at [cursor], for a font of [numGlyphs] glyphs. Throws [IllegalArgumentException] for a damaged one. */
fun readGposTable(
    cursor: ByteCursor,
    numGlyphs: Int,
): GposTable = GposReader(cursor, numGlyphs).read()

private class GposReader(
    cursor: ByteCursor,
    private val numGlyphs: Int,
) {
    private val base = cursor.position
    private val table = cursor.at(base)

    /** The unsigned 16-bit number [at] bytes into the table. */
    private fun u16(at: Int): Int = table.seek(base + at).u16()

    private fun s16(at: Int): Int = u16(at).let { if (it >= 0x8000) it - 0x10000 else it }

    private fun offset32(at: Int): Int {
        val value = (u16(at).toLong() shl 16) or u16(at + 2).toLong()
        require(value <= Int.MAX_VALUE) { "GPOS offset out of range" }
        return value.toInt()
    }

    fun read(): GposTable {
        val scripts = u16(4)
        val features = u16(6)
        val lookups = u16(8)
        val lookupsOf =
            List(u16(features)) { index ->
                val record = features + 2 + index * 6
                val feature = features + u16(record + 4)
                tagAt(record) to List(u16(feature + 2)) { u16(feature + 4 + it * 2) }
            }
        val byScript =
            featuresOfScripts(scripts).map { wanted ->
                val byTag = HashMap<String, LinkedHashSet<Int>>()
                for (index in wanted) {
                    lookupsOf.getOrNull(index)?.let { (tag, lookups) ->
                        byTag.getOrPut(tag) { LinkedHashSet() } += lookups
                    }
                }
                byTag
            }
        // The scripts of a font mostly share their kerning, so each set of lookups is read once.
        val sets = byScript.map { it["kern"].orEmpty().sorted() }.filter { it.isNotEmpty() }.distinct()
        val kerning = HashMap<Int, Map<Int, Int>>()
        for (set in sets) {
            for ((first, seconds) in kerningOf(lookups, set)) {
                val before = kerning[first]
                kerning[first] = if (before == null || before === seconds) seconds else HashMap(seconds).also { it.putAll(before) }
            }
        }
        val tags = byScript.flatMapTo(LinkedHashSet()) { it.keys }
        val attachments =
            byScript
                .flatMap { script -> MARKS.flatMap { script[it].orEmpty() } }
                .distinct()
                .sorted()
                .flatMap { subtablesOf(lookups, it, MARK_TO_BASE) }
                .flatMap(::attachmentsOf)
        val contextual = sets.flatten().any { lookup -> CONTEXTUAL.any { subtablesOf(lookups, lookup, it).isNotEmpty() } }
        return GposTable(
            kerning.mapValues { (_, row) -> row.withoutZeros() }.filterValues { it.isNotEmpty() },
            attachments,
            unread = tags - MARKS - "kern" + (if (contextual) setOf("kern") else emptySet()),
        )
    }

    /** What a text engine adds up for one script: every pair of each lookup of [set], one after the other. */
    private fun kerningOf(
        lookups: Int,
        set: List<Int>,
    ): Map<Int, Map<Int, Int>> {
        val kerning = HashMap<Int, Map<Int, Int>>()
        for (lookup in set) {
            for ((first, seconds) in pairsOf(subtablesOf(lookups, lookup, PAIR))) {
                val before = kerning[first]
                kerning[first] =
                    if (before == null) {
                        seconds
                    } else {
                        HashMap(before).also { row -> for ((second, value) in seconds) row[second] = (row[second] ?: 0) + value }
                    }
            }
        }
        return kerning
    }

    private fun tagAt(at: Int): String =
        listOf(u16(at), u16(at + 2)).flatMap { listOf(it shr 8, it and 0xFF) }.joinToString("") { it.toChar().toString() }

    /** The features of each script in its default language: those of `DFLT` and `latn` first and as one, then every other script's. */
    private fun featuresOfScripts(scripts: Int): List<Set<Int>> {
        val records = (0 until u16(scripts)).map { scripts + 2 + it * 6 }
        val (latin, others) = records.partition { tagAt(it) in LATIN_SCRIPTS }

        fun featuresOf(record: Int): Set<Int> {
            val script = scripts + u16(record + 4)
            val at = script + (u16(script).takeIf { it != 0 } ?: return emptySet())
            return List(u16(at + 4)) { u16(at + 6 + it * 2) }.toSet()
        }
        return listOf(latin.flatMapTo(LinkedHashSet(), ::featuresOf)) + others.map(::featuresOf)
    }

    /** The subtables of lookup [index] that are of [type], behind extension subtables too. */
    private fun subtablesOf(
        lookups: Int,
        index: Int,
        type: Int,
    ): List<Int> {
        if (index >= u16(lookups)) return emptyList()
        val lookup = lookups + u16(lookups + 2 + index * 2)
        val own = u16(lookup)
        return (0 until u16(lookup + 4)).mapNotNull { i ->
            val at = lookup + u16(lookup + 6 + i * 2)
            when {
                own == type -> at
                own == EXTENSION && u16(at + 2) == type -> at + offset32(at + 4)
                else -> null
            }
        }
    }

    /** The same map when there is nothing to leave out, so that glyphs that share a row go on sharing it. */
    private fun Map<Int, Int>.withoutZeros(): Map<Int, Int> = if (values.any { it == 0 }) filterValues { it != 0 } else this

    /**
     * Every pair of one lookup: the first of its subtables that has the pair settles it. The glyphs of one class share one row in memory:
     * a large font kerned by classes has millions of pairs, more than a phone could hold written out.
     */
    private fun pairsOf(subtables: List<Int>): Map<Int, Map<Int, Int>> {
        val settled = HashMap<Int, Map<Int, Int>>()
        // The glyphs a class subtable has covered: whatever comes after it says nothing more of them.
        val closed = HashSet<Int>()
        for (at in subtables) {
            val coverage = coverage(at + u16(at + 2))
            val format1 = u16(at + 4)
            val format2 = u16(at + 6)
            if (format1 and X_ADVANCE == 0 && u16(at) == 1) continue
            val advanceAt = (format1 and (X_ADVANCE - 1)).countOneBits() * 2
            val valueSize = (format1.countOneBits() + format2.countOneBits()) * 2
            if (u16(at) == 1) {
                for ((i, first) in coverage.withIndex()) {
                    if (first in closed) continue
                    val set = at + u16(at + 10 + i * 2)
                    val row = HashMap(settled[first].orEmpty())
                    settled[first] = row
                    for (p in 0 until u16(set)) {
                        val record = set + 2 + p * (2 + valueSize)
                        row.getOrPut(u16(record)) { s16(record + 2 + advanceAt) }
                    }
                }
            } else {
                val firstClasses = classes(at + u16(at + 8))
                val secondClasses = classes(at + u16(at + 10))
                val seconds = u16(at + 14)
                val members = (0 until numGlyphs).groupBy { secondClasses[it] ?: 0 }
                val rows = HashMap<Int, Map<Int, Int>>()

                // Nothing comes after a class subtable for the glyphs it covers, so its zeros need no place.
                fun rowOf(firstClass: Int): Map<Int, Int> =
                    rows.getOrPut(firstClass) {
                        val line = at + 16 + firstClass * seconds * valueSize
                        val row = HashMap<Int, Int>()
                        for (second in 0 until seconds) {
                            val value = s16(line + second * valueSize + advanceAt)
                            if (value != 0) for (glyph in members[second].orEmpty()) row[glyph] = value
                        }
                        row
                    }
                for (first in coverage) {
                    if (!closed.add(first) || format1 and X_ADVANCE == 0) continue
                    val row = rowOf(firstClasses[first] ?: 0)
                    val before = settled[first]
                    settled[first] = if (before == null) row else HashMap(row).also { it.putAll(before) }
                }
            }
        }
        return settled
    }

    private fun attachmentsOf(at: Int): List<GposAttachment> {
        val marks = coverage(at + u16(at + 2))
        val bases = coverage(at + u16(at + 4))
        val classes = u16(at + 6)
        val markArray = at + u16(at + 8)
        val baseArray = at + u16(at + 10)
        val marksBy = List(classes) { HashMap<Int, GposAnchor>() }
        for ((i, mark) in marks.withIndex()) {
            val record = markArray + 2 + i * 4
            marksBy.getOrNull(u16(record))?.put(mark, anchor(markArray + u16(record + 2)))
        }
        val basesBy = List(classes) { HashMap<Int, GposAnchor>() }
        for ((i, base) in bases.withIndex()) {
            for (c in 0 until classes) {
                val offset = u16(baseArray + 2 + (i * classes + c) * 2)
                if (offset != 0) basesBy[c][base] = anchor(baseArray + offset)
            }
        }
        return (0 until classes).map { GposAttachment(marksBy[it], basesBy[it]) }.filter { it.marks.isNotEmpty() && it.bases.isNotEmpty() }
    }

    private fun anchor(at: Int) = GposAnchor(s16(at + 2), s16(at + 4))

    private fun coverage(at: Int): List<Int> =
        if (u16(at) == 1) {
            List(u16(at + 2)) { u16(at + 4 + it * 2) }
        } else {
            (0 until u16(at + 2)).flatMap { i -> (u16(at + 4 + i * 6)..u16(at + 6 + i * 6)).toList() }
        }

    /** Glyph id to class; a glyph that is not in it is in class 0. */
    private fun classes(at: Int): Map<Int, Int> {
        val found = HashMap<Int, Int>()
        if (u16(at) == 1) {
            val start = u16(at + 2)
            for (i in 0 until u16(at + 4)) found[start + i] = u16(at + 6 + i * 2)
        } else {
            for (i in 0 until u16(at + 2)) {
                val range = at + 4 + i * 6
                for (glyph in u16(range)..u16(range + 2)) found[glyph] = u16(range + 4)
            }
        }
        return found
    }

    private companion object {
        const val PAIR = 2
        const val MARK_TO_BASE = 4
        const val EXTENSION = 9
        const val X_ADVANCE = 4
        val LATIN_SCRIPTS = setOf("DFLT", "latn")

        /** Marks on letters, and the same above and below a letter in Indic scripts. */
        val MARKS = setOf("mark", "abvm", "blwm")

        /** Lookups that look at the letters around a pair. */
        val CONTEXTUAL = listOf(7, 8)
    }
}
