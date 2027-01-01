// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoKerning

/**
 * The kerning of [info] written with other [groups], every pair of [glyphs] keeping the value it had. The weights of a font share one set of
 * groups, and a weight that comes from a file has its own, or groups worked out from its pairs that no other weight has: with only the names
 * swapped, every pair of a group the font does not know would be gone.
 *
 * Two groups get the value most of their pairs have, a glyph whose own row differs gets one of its own, and what is left over is an exception,
 * a zero included, since a glyph the old groups left alone must not take a new group's value.
 */
internal fun regrouped(
    info: UfoKerning,
    groups: Map<String, List<String>>,
    glyphs: Collection<String>,
): Map<String, Map<String, Double>> {
    if (info.kerning.isEmpty()) return emptyMap()
    val old = KerningTable(info)
    val new = KerningTable(info.copy(groups = groups, kerning = emptyMap()))
    val firsts = sidesOf(info, groups, glyphs, new, KernSide.FIRST, info.kerning.keys)
    val seconds = sidesOf(info, groups, glyphs, new, KernSide.SECOND, info.kerning.values.flatMapTo(HashSet()) { it.keys })
    val pairs = LinkedHashMap<String, MutableMap<String, Double>>()

    fun put(
        first: String,
        second: String,
        value: Double,
    ) {
        pairs.getOrPut(first) { LinkedHashMap() }[second] = value
    }
    for (first in firsts) {
        for (second in seconds) {
            val rows = first.glyphs.map { a -> second.glyphs.map { b -> old.resolve(a, b).value } }
            val usual = mostOf(rows.flatten())
            if (usual != 0.0) put(first.name, second.name, usual)
            for ((i, a) in first.glyphs.withIndex()) {
                val own = if (first.isGroup && second.isGroup) mostOf(rows[i]) else usual
                if (own != usual) put(a, second.name, own)
                for ((j, b) in second.glyphs.withIndex()) if (rows[i][j] != own) put(a, b, rows[i][j])
            }
        }
    }
    return pairs
}

/** One name a pair can have on one side: a group and the glyphs of it that are in the font, or a glyph by itself. */
private class Side(
    val name: String,
    val glyphs: List<String>,
    val isGroup: Boolean,
)

/** What stands on [side] once the font has [groups]: every group and every glyph in none that any pair of [info] ([named]) reaches. */
private fun sidesOf(
    info: UfoKerning,
    groups: Map<String, List<String>>,
    glyphs: Collection<String>,
    new: KerningTable,
    side: KernSide,
    named: Set<String>,
): List<Side> {
    val present = glyphs.toHashSet()
    val kerned = named.flatMapTo(HashSet()) { if (KerningGroups.sideOf(it) == side) info.groups[it].orEmpty() else listOf(it) }
    val inGroups = groups.keys.filter { KerningGroups.sideOf(it) == side }.sorted()
    val grouped =
        inGroups
            .map { group ->
                Side(group, groups.getValue(group).filter { it in present && new.groupOf(it, side) == group }.distinct(), true)
            }.filter { group -> group.glyphs.any { it in kerned } }
    val alone = kerned.filter { it in present && new.groupOf(it, side) == null }.sorted().map { Side(it, listOf(it), false) }
    return grouped + alone
}

/** The value there is most of, the first one met where two are as many. */
private fun mostOf(values: List<Double>): Double {
    val counts = LinkedHashMap<Double, Int>()
    for (value in values) counts[value] = (counts[value] ?: 0) + 1
    return counts.maxByOrNull { it.value }?.key ?: 0.0
}
