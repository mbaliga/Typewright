// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.sfnt

import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Point

/**
 * This table's kerning as a UFO holds it. The groups are found again from what the pairs do: glyphs that kern alike with everything after
 * them share a first-side group, glyphs that everything kerns alike with share a second-side one, and each pair of groups has one value.
 * Nothing is lost and nothing is rounded: every pair reads back the units the font had. [names] gives a glyph's name by its id.
 */
internal fun GposTable.toUfoKerning(names: (Int) -> String): UfoKerning {
    if (kerning.isEmpty()) return UfoKerning()
    val firsts = kerning.keys.sorted().groupBy { kerning.getValue(it) }
    val columns = HashMap<Int, HashMap<Int, Int>>()
    for ((row, members) in firsts) {
        for ((second, value) in row) columns.getOrPut(second) { HashMap() }[members.first()] = value
    }
    val seconds = columns.keys.sorted().groupBy { columns.getValue(it) }
    val groups = LinkedHashMap<String, List<String>>()

    fun named(
        prefix: String,
        members: List<Int>,
    ): String {
        val glyphs = members.map(names)
        // Named for the plainest of its letters: the shortest name, and the first of those in the font.
        val leader = glyphs.minBy { it.length }
        return if (glyphs.size == 1) leader else (prefix + leader).also { groups[it] = glyphs }
    }
    val secondNames = seconds.values.associate { members -> members.first() to named("public.kern2.", members) }
    val pairs = LinkedHashMap<String, Map<String, Double>>()
    for ((row, members) in firsts) {
        val values = LinkedHashMap<String, Double>()
        for ((second, name) in secondNames) row[second]?.let { values[name] = it.toDouble() }
        pairs[named("public.kern1.", members)] = values
    }
    return UfoKerning(groups = groups, kerning = pairs)
}

/**
 * The anchors of every glyph, by glyph id: `top` on a letter and `_top` on the marks that go there. A font keeps the places and not their
 * names, so each set is named for the marks in it: the acute's is `top`, the cedilla's or the dot below's `bottom`, the ogonek's `ogonek`,
 * and any other by a number.
 */
internal fun GposTable.toAnchors(codePoints: (Int) -> List<Int>): Map<Int, List<Anchor>> {
    val anchors = HashMap<Int, LinkedHashMap<String, Anchor>>()

    fun put(
        glyph: Int,
        name: String,
        at: GposAnchor,
    ) {
        anchors.getOrPut(glyph) { LinkedHashMap() }.getOrPut(name) { Anchor(name, Point(at.x, at.y)) }
    }
    // One set can be split over several lookups; the same marks at the same places are the same set.
    val named = ArrayList<Pair<Map<Int, GposAnchor>, String>>()
    for (set in attachments) {
        val known = named.firstOrNull { (marks, _) -> marks == set.marks }?.second
        val name = known ?: nameFor(set, codePoints, named.map { it.second }).also { named += set.marks to it }
        for ((mark, at) in set.marks) put(mark, "_$name", at)
        for ((base, at) in set.bases) put(base, name, at)
    }
    return anchors.mapValues { (_, byName) -> byName.values.toList() }
}

private fun nameFor(
    set: GposAttachment,
    codePoints: (Int) -> List<Int>,
    taken: List<String>,
): String {
    val codes = set.marks.keys.flatMapTo(HashSet(), codePoints)
    val own =
        when {
            codes.any { it in ABOVE } -> "top"
            codes.any { it in BELOW } -> "bottom"
            codes.any { it in OGONEK } -> "ogonek"
            codes.any { it in HORN } -> "horn"
            else -> null
        }
    return own?.takeIf { it !in taken } ?: generateSequence(1) { it + 1 }.map { "anchor$it" }.first { it !in taken }
}

private val ABOVE = setOf(0x300, 0x301, 0x302, 0x303, 0x308)
private val BELOW = setOf(0x323, 0x326, 0x327, 0x331)
private val OGONEK = setOf(0x328)
private val HORN = setOf(0x31B)
