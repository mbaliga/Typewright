// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/**
 * [GoogleFontsFixes] without a Python: the same changes to a compiled font, made on its bytes, for a font fontc built.
 *
 * - OS/2 `fsType` becomes 0 and `USE_TYPO_METRICS` (`fsSelection` bit 7) is set, each only when the project does not state the value
 * itself;
 * - a font that is not hinted (no `fpgm`) gets the `gasp` table that asks for grid-fitting and smoothing at every size and the `prep`
 * program
 *   that turns on smart dropout control, unless it already has one;
 * - a font with a weight axis gets what [fixVariableFont] lists, whoever it is for: without that it has no style names in menus, and holes
 *   where its strokes cross.
 *
 * Every other table keeps its bytes. The table directory is written in tag order with each table's checksum, and `head.checkSumAdjustment`
 * is worked out again, as the OpenType specification has it.
 */
internal object SfntFixes {
    /**
     * A font after the fix-ups, the [changes] made and the values [kept] because the project states them, in [GoogleFontsFixes]' own
     * words.
     */
    class Fixed(
        val font: ByteArray,
        val changes: List<String>,
        val kept: List<String>,
    )

    /**
     * Applies the fix-ups to [font]; [stated] is [GoogleFontsFixes.statedBy]'s answer. Without [houseRules] only `fsType`, where
     * [freeEmbedding], and what a font with a weight axis needs to work at all are put right. Throws [IllegalArgumentException] when [font] is
     * not a TrueType font.
     */
    fun apply(
        font: ByteArray,
        stated: List<String>,
        houseRules: Boolean = true,
        freeEmbedding: Boolean = true,
    ): Fixed {
        val tables = readTables(font)
        val changes = mutableListOf<String>()
        val kept = mutableListOf<String>()

        val os2 = requireNotNull(tables["OS/2"]) { "the font has no OS/2 table" }.copyOf()
        require(os2.size >= OS2_FS_SELECTION + 2) { "the OS/2 table is cut short" }
        val fsType = os2.u16(OS2_FS_TYPE)
        if (fsType != 0 && freeEmbedding) {
            if (GoogleFontsFixes.STATED_FS_TYPE in stated) {
                kept += "OS/2 fsType stays $fsType: the project states it (openTypeOS2Type); Google Fonts asks for 0"
            } else {
                changes += "OS/2 fsType $fsType -> 0 (installable embedding)"
                os2.putU16(OS2_FS_TYPE, 0)
            }
        }
        val fsSelection = os2.u16(OS2_FS_SELECTION)
        if (houseRules && fsSelection and USE_TYPO_METRICS == 0) {
            if (GoogleFontsFixes.STATED_FS_SELECTION in stated) {
                kept += "OS/2 fsSelection stays without USE_TYPO_METRICS: the project states it (openTypeOS2Selection)"
            } else {
                changes += "OS/2 fsSelection: USE_TYPO_METRICS set"
                os2.putU16(OS2_FS_SELECTION, fsSelection or USE_TYPO_METRICS)
            }
        }
        tables["OS/2"] = os2
        if (houseRules && "fpgm" !in tables) {
            if ("gasp" !in tables) {
                tables["gasp"] = GASP
                changes += "gasp table added (grid-fit and smooth at every size)"
            }
            if ("prep" !in tables) {
                tables["prep"] = PREP
                changes += "prep table added (smart dropout control, as for any unhinted font)"
            }
        }
        changes += fixVariableFont(tables)
        return Fixed(if (changes.isEmpty()) font else writeTables(font.u32(0), tables), changes, kept)
    }

    private fun readTables(font: ByteArray): MutableMap<String, ByteArray> {
        require(font.size >= HEADER_BYTES && font.u32(0) == TRUETYPE) { "this is not a TrueType font" }
        val count = font.u16(4)
        require(font.size >= HEADER_BYTES + count * RECORD_BYTES) { "the font's table directory is cut short" }
        val tables = mutableMapOf<String, ByteArray>()
        for (i in 0 until count) {
            val record = HEADER_BYTES + i * RECORD_BYTES
            val tag = font.decodeToString(record, record + 4)
            val offset = font.u32(record + 8)
            val length = font.u32(record + 12)
            require(offset + length <= font.size) { "the font's $tag table is cut short" }
            tables[tag] = font.copyOfRange(offset.toInt(), (offset + length).toInt())
        }
        return tables
    }

    private fun writeTables(
        version: Long,
        tables: Map<String, ByteArray>,
    ): ByteArray {
        // Tags are ASCII, so the order of the strings is the order of the bytes the specification asks for.
        val ordered = tables.entries.sortedBy { it.key }
        val head = requireNotNull(tables["head"]) { "the font has no head table" }.copyOf()
        head.putU32(HEAD_CHECKSUM_ADJUSTMENT, 0)

        var offset = HEADER_BYTES + ordered.size * RECORD_BYTES
        val out = ByteArray(offset + ordered.sumOf { padded(it.value.size) })
        var power = 1
        var log = 0
        while (power * 2 <= ordered.size) {
            power *= 2
            log++
        }
        out.putU32(0, version)
        out.putU16(4, ordered.size)
        out.putU16(6, power * RECORD_BYTES)
        out.putU16(8, log)
        out.putU16(10, (ordered.size - power) * RECORD_BYTES)
        var headAt = 0
        for ((i, entry) in ordered.withIndex()) {
            val bytes = if (entry.key == "head") head else entry.value
            if (entry.key == "head") headAt = offset
            bytes.copyInto(out, offset)
            val record = HEADER_BYTES + i * RECORD_BYTES
            entry.key.encodeToByteArray().copyInto(out, record)
            out.putU32(record + 4, checksum(out, offset, padded(bytes.size)))
            out.putU32(record + 8, offset.toLong())
            out.putU32(record + 12, bytes.size.toLong())
            offset += padded(bytes.size)
        }
        out.putU32(headAt + HEAD_CHECKSUM_ADJUSTMENT, (CHECKSUM_MAGIC - checksum(out, 0, out.size)) and UINT32)
        return out
    }

    /** The sum of [length] bytes (a multiple of four) from [from], read as unsigned 32-bit numbers. */
    internal fun checksum(
        bytes: ByteArray,
        from: Int,
        length: Int,
    ): Long {
        var sum = 0L
        for (at in from until from + length step 4) sum = (sum + bytes.u32(at)) and UINT32
        return sum
    }

    private fun padded(size: Int): Int = (size + 3) / 4 * 4

    private const val HEADER_BYTES = 12
    private const val RECORD_BYTES = 16
    private const val TRUETYPE = 0x00010000L
    private const val UINT32 = 0xFFFFFFFFL
    private const val CHECKSUM_MAGIC = 0xB1B0AFBAL
    private const val HEAD_CHECKSUM_ADJUSTMENT = 8
    private const val OS2_FS_TYPE = 8
    private const val OS2_FS_SELECTION = 62
    private const val USE_TYPO_METRICS = 1 shl 7

    /** Version 1, one range up to 0xFFFF: grid-fit, grey-scale, symmetric grid-fit, symmetric smoothing. */
    private val GASP = byteArrayOf(0, 1, 0, 1, 0xFF.toByte(), 0xFF.toByte(), 0, 0x0F)

    /** `PUSHW 0x01FF, SCANCTRL, PUSHB 4, SCANTYPE`, the bytes Google Fonts' checker looks for. */
    private val PREP = byteArrayOf(0xB8.toByte(), 0x01, 0xFF.toByte(), 0x85.toByte(), 0xB0.toByte(), 0x04, 0x8D.toByte())
}

internal fun ByteArray.u16(at: Int): Int = ((this[at].toInt() and 0xFF) shl 8) or (this[at + 1].toInt() and 0xFF)

internal fun ByteArray.u32(at: Int): Long = (u16(at).toLong() shl 16) or u16(at + 2).toLong()

internal fun ByteArray.putU16(
    at: Int,
    value: Int,
) {
    this[at] = (value shr 8).toByte()
    this[at + 1] = value.toByte()
}

internal fun ByteArray.putU32(
    at: Int,
    value: Long,
) {
    putU16(at, (value shr 16).toInt() and 0xFFFF)
    putU16(at + 2, value.toInt() and 0xFFFF)
}
