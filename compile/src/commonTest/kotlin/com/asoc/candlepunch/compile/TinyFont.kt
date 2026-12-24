// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/**
 * The smallest thing [SfntFixes] takes for a TrueType font: a table directory, a `head` and an `OS/2` whose `fsType` is 4 and whose
 * `fsSelection` is REGULAR. It has no glyphs; nothing here draws it.
 */
internal fun tinyFont(vararg extra: Pair<String, ByteArray>): ByteArray {
    val head = ByteArray(54) { it.toByte() }
    val os2 = ByteArray(96)
    os2[9] = 4
    os2[63] = 0x40
    val tables = (listOf("OS/2" to os2, "head" to head) + extra).sortedBy { it.first }
    val out = ArrayList<Byte>()

    fun u16(value: Int) {
        out += (value shr 8).toByte()
        out += value.toByte()
    }

    fun u32(value: Int) {
        u16(value ushr 16)
        u16(value and 0xFFFF)
    }
    u32(0x00010000)
    u16(tables.size)
    repeat(3) { u16(0) }
    var offset = 12 + 16 * tables.size
    for ((tag, bytes) in tables) {
        tag.encodeToByteArray().forEach { out += it }
        u32(0)
        u32(offset)
        u32(bytes.size)
        offset += (bytes.size + 3) / 4 * 4
    }
    for ((_, bytes) in tables) {
        bytes.forEach { out += it }
        while (out.size % 4 != 0) out += 0
    }
    return out.toByteArray()
}
