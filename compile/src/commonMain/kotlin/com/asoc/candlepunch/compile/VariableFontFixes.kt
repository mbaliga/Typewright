// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/**
 * What Google Fonts asks of a font with a weight axis and fontc (2.0.1) leaves out, put into [tables] in place; the answer says what was done,
 * and is empty for a font with no axis.
 *
 * - `STAT` names each weight the font offers (`fvar`'s own instances and their names), says that Regular goes unsaid, and that Bold is its
 *   bold. Programs build their style menus from it.
 * - `glyf` says of every letter that its shapes may overlap, which they may in a font whose weights keep their contours apart: without it some
 *   programs draw the overlap as a hole.
 */
internal fun fixVariableFont(tables: MutableMap<String, ByteArray>): List<String> {
    val fvar = tables["fvar"] ?: return emptyList()
    val changes = mutableListOf<String>()
    val axes = fvar.u16(AXIS_COUNT)
    val start = fvar.u16(AXES_OFFSET)
    val axisSize = fvar.u16(AXIS_SIZE)
    val stat = tables["STAT"]
    if (axes == 1 && fvar.decodeToString(start, start + 4) == "wght" && (stat == null || stat.u16(STAT_VALUE_COUNT) == 0)) {
        val instances = start + axisSize
        val size = fvar.u16(INSTANCE_SIZE)
        val weights = (0 until fvar.u16(INSTANCE_COUNT)).map { i -> fvar.u32(instances + i * size + 4) to fvar.u16(instances + i * size) }
        if (weights.isNotEmpty()) {
            tables["STAT"] = weightStat(axisName = fvar.u16(start + AXIS_NAME), weights)
            changes += "STAT: the font's ${weights.size} weights named, for style menus"
        }
    }
    val marked = markOverlaps(tables)
    if (marked > 0) changes += "glyf: $marked letters marked as shapes that may overlap, as a font with a weight axis needs"
    return changes
}

/** A `STAT` table (version 1.1) with the weight axis and [weights], each its value (16.16) and the number of its name. */
private fun weightStat(
    axisName: Int,
    weights: List<Pair<Long, Int>>,
): ByteArray {
    val bold = weights.any { it.first == BOLD }
    val sizes = weights.map { (weight, _) -> if (weight == REGULAR && bold) LINKED_BYTES else PLAIN_BYTES }
    val offsets = STAT_HEADER + STAT_AXIS
    val out = ByteArray(offsets + weights.size * 2 + sizes.sum())
    out.putU16(0, 1)
    out.putU16(2, 1)
    out.putU16(4, STAT_AXIS)
    out.putU16(6, 1)
    out.putU32(8, STAT_HEADER.toLong())
    out.putU16(STAT_VALUE_COUNT, weights.size)
    out.putU32(14, offsets.toLong())
    out.putU16(18, SUBFAMILY_NAME)
    "wght".encodeToByteArray().copyInto(out, STAT_HEADER)
    out.putU16(STAT_HEADER + 4, axisName)
    var at = weights.size * 2
    for ((i, entry) in weights.withIndex()) {
        val (weight, name) = entry
        val linked = sizes[i] == LINKED_BYTES
        out.putU16(offsets + i * 2, at)
        val value = offsets + at
        out.putU16(value, if (linked) 3 else 1)
        out.putU16(value + 4, if (weight == REGULAR) ELIDABLE else 0)
        out.putU16(value + 6, name)
        out.putU32(value + 8, weight)
        if (linked) out.putU32(value + 12, BOLD)
        at += sizes[i]
    }
    return out
}

/** Sets the overlap flag on the first point of every letter that has a contour, and says how many did not have it. */
private fun markOverlaps(tables: MutableMap<String, ByteArray>): Int {
    val glyf = tables["glyf"]?.copyOf() ?: return 0
    val loca = tables["loca"] ?: return 0
    val head = tables["head"] ?: return 0
    val long = head.u16(LOCA_FORMAT) == 1
    val count = loca.size / (if (long) 4 else 2)

    fun offset(i: Int): Int = if (long) loca.u32(i * 4).toInt() else loca.u16(i * 2) * 2
    var marked = 0
    for (i in 0 until count - 1) {
        val at = offset(i)
        if (offset(i + 1) <= at) continue
        // More than half of the range is a minus one: a letter built of others, whose parts carry the flag themselves.
        val contours = glyf.u16(at).takeIf { it in 1 until 0x8000 } ?: continue
        val instructions = at + GLYPH_HEADER + contours * 2
        val flag = instructions + 2 + glyf.u16(instructions)
        if (glyf[flag].toInt() and OVERLAP != 0) continue
        glyf[flag] = (glyf[flag].toInt() or OVERLAP).toByte()
        marked++
    }
    if (marked > 0) tables["glyf"] = glyf
    return marked
}

private const val AXES_OFFSET = 4
private const val AXIS_COUNT = 8
private const val AXIS_SIZE = 10
private const val INSTANCE_COUNT = 12
private const val INSTANCE_SIZE = 14
private const val AXIS_NAME = 18
private const val STAT_HEADER = 20
private const val STAT_AXIS = 8
private const val STAT_VALUE_COUNT = 12
private const val PLAIN_BYTES = 12
private const val LINKED_BYTES = 16
private const val ELIDABLE = 2
private const val SUBFAMILY_NAME = 2
private const val REGULAR = 400L shl 16
private const val BOLD = 700L shl 16
private const val LOCA_FORMAT = 50
private const val GLYPH_HEADER = 10
private const val OVERLAP = 0x40
