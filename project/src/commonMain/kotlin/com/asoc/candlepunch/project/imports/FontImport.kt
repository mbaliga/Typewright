// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.imports

import com.asoc.candlepunch.core.font.sfnt.SFNT_VERSION_TRUETYPE
import com.asoc.candlepunch.core.font.sfnt.SFNT_VERSION_TRUE_TAG
import com.asoc.candlepunch.core.font.sfnt.SfntFont
import com.asoc.candlepunch.core.font.sfnt.readSfntFont
import com.asoc.candlepunch.core.font.sfnt.readSfntFontInfo
import com.asoc.candlepunch.core.font.sfnt.toUfoProject
import com.asoc.candlepunch.core.font.ufo.FORMER_LINE_CONTOUR_FORMAT_LIB_KEY
import com.asoc.candlepunch.core.font.ufo.LINE_CONTOUR_FORMAT_LIB_KEY
import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.ufo.mixesDrawingAndParts
import com.asoc.candlepunch.core.font.ufo.parsePlist
import com.asoc.candlepunch.core.font.ufo.readUfoFontInfo
import com.asoc.candlepunch.core.font.ufo.readUfoProject
import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.core.geometry.Glyph

/**
 * A font that has been read and audited and is ready to become a project, or to be adopted as one.
 * [ufo] is the font as the project will hold it, [audit] the licence verdict (never
 * [ImportVerdict.REFUSED] here: a refused font is an [ImportReview.Refused]), [report] what was
 * found, and [ufoFolder] the name of the `.ufo` folder when the font is a UFO that already exists
 * on disk and would be adopted where it lies.
 */
data class ImportCandidate(
    val fileName: String,
    val ufo: UfoProject,
    val audit: ImportAudit,
    val report: ImportReport,
    val ufoFolder: String? = null,
    val siblings: UfoSiblings? = null,
    /** Every file of a UFO that came out of a zip, by path inside it: the new project's folder gets them as they are, read or not. */
    val whole: Map<String, ByteArray>? = null,
    /** Reads every file of a UFO on a disk, by path inside it, for a copy of it in a new project; null where there is nothing on a disk. */
    val readWhole: (() -> Map<String, ByteArray>)? = null,
)

/**
 * What lies beside a UFO that is to be adopted in place: the folder it sits in, the other `.ufo`
 * folders there and the licence files. Adopting writes `candlepunch.json` and a few folders into
 * [parentPath] and nothing else, so the audit says exactly that.
 */
data class UfoSiblings(
    val parentPath: String,
    val otherUfos: List<String>,
    /** Whether the folder is a Candlepunch project already, so that the UFO can only be brought into one of its own. */
    val holdsProject: Boolean = false,
)

/** The outcome of reading and auditing one font; it never throws. */
sealed interface ImportReview {
    val fileName: String

    /** The font can be imported (with the audit's warnings, if any). */
    data class Ready(
        val candidate: ImportCandidate,
    ) : ImportReview {
        override val fileName: String get() = candidate.fileName
    }

    /** The font's licence withholds modification; nothing was read beyond the audit (no outline was decoded, no glyph parsed). */
    data class Refused(
        val audit: ImportAudit,
    ) : ImportReview {
        override val fileName: String get() = audit.fileName
    }

    /** The file cannot be opened: not a font, an unsupported kind, damaged. [message] says why in plain words. */
    data class Unreadable(
        override val fileName: String,
        val message: String,
    ) : ImportReview
}

/**
 * Reads [bytes] as the font file [fileName] and audits it. A TrueType-outline font (`.ttf`, or an
 * `.otf` with `glyf` outlines) becomes a [UfoProject] with its quadratic curves kept exactly as
 * drawn; CFF outlines, web fonts and collections are refused with a plain message, because core-font
 * does not read them yet; a licence that withholds modification is [ImportReview.Refused]. Anything
 * the reader throws on a damaged or hostile font (a composite glyph that includes itself, a table
 * that overruns the file) comes back as [ImportReview.Unreadable], never as an exception.
 */
fun reviewFontFile(
    fileName: String,
    bytes: ByteArray,
    /** Whether the person said that the font is theirs, or theirs to change with leave ([auditLicence]). */
    own: Boolean = false,
): ImportReview {
    unreadableKind(fileName, bytes)?.let { return it }
    return try {
        // The audit comes first and reads only the name table, `OS/2` and the other small tables: a font whose
        // licence withholds modification is refused without a single outline having been decoded.
        val audit = auditLicence(fileName, readSfntFontInfo(bytes), AuditSource.FONT_FILE, own = own)
        if (!audit.canImport) return ImportReview.Refused(audit)
        val font = readSfntFont(bytes)
        val converted = font.toUfoProject()
        val project = nameGlyphs(converted, font)
        val notes = fontFileNotes(font, project.renamed)
        // The project must be writable as UFO files; finding out now keeps a bad font from half-creating a project.
        writeUfoProject(project.ufo)
        reviewed(fileName, project.ufo, audit, reportFor(ImportFormat.FONT_FILE, project.ufo, notes), null, null)
    } catch (e: Exception) {
        ImportReview.Unreadable(fileName, damagedMessage(e))
    }
}

/**
 * Reads the UFO folder [folderName] (its text files by path relative to the folder, [files]) and
 * audits it. [otherEntries] are the paths of everything else in it (images, data), [siblings]
 * what lies beside it, and [licenceFiles] the texts of any `OFL.txt` or `LICENSE` there. A UFO that
 * is not UFO 3, or that cannot be read, is [ImportReview.Unreadable].
 */
fun reviewUfoFolder(
    folderName: String,
    files: Map<String, String>,
    otherEntries: List<String> = emptyList(),
    siblings: UfoSiblings? = null,
    licenceFiles: List<String> = emptyList(),
    /** Every file of a UFO that lies in no folder of its own (one unpacked from a zip), which can only be brought into a new project. */
    whole: Map<String, ByteArray>? = null,
    /** As for [reviewFontFile]. */
    own: Boolean = false,
    /** As [ImportCandidate.readWhole]. */
    readWhole: (() -> Map<String, ByteArray>)? = null,
): ImportReview =
    try {
        // As for a font file, the audit is made from the font info alone and a refused UFO's glyphs are never parsed.
        val audit = auditLicence(folderName, readUfoFontInfo(files), AuditSource.UFO, licenceFiles, own)
        if (!audit.canImport) {
            ImportReview.Refused(audit)
        } else {
            val ufo = readUfoProject(files)
            writeUfoProject(ufo)
            reviewed(
                folderName,
                ufo,
                audit,
                reportFor(ImportFormat.UFO, ufo, ufoNotes(files, otherEntries) + listOfNotNull(sharedCharacters(ufo))),
                folderName.takeIf { whole == null },
                siblings,
                whole,
                readWhole,
            )
        }
    } catch (e: Exception) {
        ImportReview.Unreadable(folderName, damagedMessage(e))
    }

private fun reviewed(
    fileName: String,
    ufo: UfoProject,
    audit: ImportAudit,
    report: ImportReport,
    ufoFolder: String?,
    siblings: UfoSiblings?,
    whole: Map<String, ByteArray>? = null,
    readWhole: (() -> Map<String, ByteArray>)? = null,
): ImportReview =
    if (!audit.canImport) {
        ImportReview.Refused(audit)
    } else {
        ImportReview.Ready(ImportCandidate(fileName, ufo, audit, report, ufoFolder, siblings, whole, readWhole))
    }

private fun damagedMessage(e: Exception): String {
    val why = e.message?.takeIf { it.isNotBlank() } ?: e::class.simpleName ?: "unknown error"
    return "Candlepunch couldn't read this file: $why. Nothing was imported."
}

/** A refusal for a file that is not a TrueType-outline font Candlepunch can read, or null when it might be one. */
private fun unreadableKind(
    fileName: String,
    bytes: ByteArray,
): ImportReview.Unreadable? {
    if (bytes.size < SFNT_HEADER_BYTES) {
        return ImportReview.Unreadable(fileName, "This file is too small to be a font. Nothing was imported.")
    }
    val tag = bytes.copyOfRange(0, 4).decodeToString()
    return when (tag) {
        "wOFF", "wOF2" -> {
            ImportReview.Unreadable(
                fileName,
                "This is a web font (WOFF). Candlepunch reads .ttf files, so open the .ttf it was made from. Nothing was imported.",
            )
        }

        "ttcf" -> {
            ImportReview.Unreadable(
                fileName,
                "This is a font collection (.ttc) holding several fonts. Candlepunch reads one font per file, " +
                    "so split it into .ttf files first. Nothing was imported.",
            )
        }

        "OTTO" -> {
            ImportReview.Unreadable(
                fileName,
                "This font has PostScript (CFF) outlines, and reading those is not built yet, so Candlepunch can't open it. " +
                    "A TrueType (.ttf) version of the same font would open. Nothing was imported.",
            )
        }

        else -> {
            val version =
                ((bytes[0].toLong() and 0xFF) shl 24) or ((bytes[1].toLong() and 0xFF) shl 16) or
                    ((bytes[2].toLong() and 0xFF) shl 8) or (bytes[3].toLong() and 0xFF)
            if (version == SFNT_VERSION_TRUETYPE || version == SFNT_VERSION_TRUE_TAG) {
                null
            } else {
                ImportReview.Unreadable(fileName, "This isn't a TrueType font file, so Candlepunch can't open it. Nothing was imported.")
            }
        }
    }
}

private const val SFNT_HEADER_BYTES = 12

/** What naming the glyphs did: [ufo] with every glyph named, and how many had to be renamed ([renamed]). */
private class NamedGlyphs(
    val ufo: UfoProject,
    val renamed: Int,
)

/**
 * Gives every glyph of [project] a usable, unique name. A font whose `post` table carries no names
 * (version 3) has only the placeholders `glyphN`; those become the production names a compiler and
 * the node-economy corpus both use: the letter itself for A-Z and a-z, `uniXXXX` for any other
 * mapped character, `.notdef` for glyph 0. A name that two glyphs share (the UFO file keys glyphs by
 * name) gets a numeric suffix on the second.
 */
private fun nameGlyphs(
    project: UfoProject,
    font: SfntFont,
): NamedGlyphs {
    val synthesized = font.post?.glyphNames == null
    val used = HashSet<String>()
    var renamed = 0
    val glyphs =
        project.glyphs.mapIndexed { index, glyph ->
            var name = glyph.name
            if (synthesized) {
                val production = productionName(index, glyph)
                if (production != null && production != name) name = production
            }
            if (!used.add(name)) {
                var n = 1
                while (!used.add("$name.$n")) n++
                name = "$name.$n"
            }
            if (name != glyph.name) renamed++
            if (name == glyph.name) glyph else glyph.copy(name = name)
        }
    // A glyph's parts are named after their glyphs, so they take the new names too. Only a name one glyph has is ever a part's.
    val newNames = project.glyphs.zip(glyphs).associate { (before, after) -> before.name to after.name }
    val named = glyphs.map { glyph -> glyph.copy(components = glyph.components.map { it.copy(base = newNames.getValue(it.base)) }) }
    return NamedGlyphs(project.copy(glyphs = named), renamed)
}

private fun productionName(
    index: Int,
    glyph: Glyph,
): String? {
    if (index == 0) return ".notdef"
    val cp = glyph.unicodes.firstOrNull() ?: return null
    return when {
        cp in 0x41..0x5A || cp in 0x61..0x7A -> cp.toChar().toString()
        cp == 0x20 -> "space"
        cp <= 0xFFFF -> "uni" + cp.toString(16).uppercase().padStart(4, '0')
        else -> "u" + cp.toString(16).uppercase()
    }
}

private fun fontFileNotes(
    font: SfntFont,
    renamedGlyphs: Int,
): List<String> =
    buildList {
        if ("fvar" in font.tableTags) add("This is a variable font: only its default instance is imported.")
        val flattened = (0 until font.numGlyphs).count { font.isComposite(it) && font.glyphComponents(it).isEmpty() }
        if (flattened > 0) add("$flattened glyphs that the file builds from other glyphs are imported as plain outlines.")
        if (font.tableTags.any { it in HINTING_TABLES }) add("Hinting instructions are not carried over; a compiler can rebuild them.")
        if ("GSUB" in
            font.tableTags
        ) {
            add("Ligatures, alternates and other features (GSUB) are not read yet, so the project starts with none.")
        }
        if (font.gpos == null &&
            font.tableTags.any { it in KERNING_TABLES }
        ) {
            add("The font's kerning could not be read, so the project starts with none.")
        }
        if ("kern" in font.tableTags && font.gpos?.kerning?.isEmpty() == true) {
            add("The font keeps its kerning in an old table (kern) that is not read, so the project starts with none.")
        }
        font.gpos
            ?.unread
            ?.let(::positioningNote)
            ?.let(::add)
        if (font.tableTags.any { it in PICTURE_TABLES }) add("Colour, SVG and bitmap glyphs are not read.")
        if (renamedGlyphs > 0) add("$renamedGlyphs glyphs were renamed: the font had no names for them, or gave two glyphs one name.")
    }

/** What of a font's positioning the project does not get, in words, or null when it gets it all. [unread] holds feature tags. */
private fun positioningNote(unread: Set<String>): String? {
    if (unread.isEmpty()) return null
    val said =
        listOfNotNull(
            "accents stacked on accents".takeIf { "mkmk" in unread },
            "kerning that depends on the letters around a pair".takeIf { "kern" in unread },
            "the distances its script needs between letters".takeIf { "dist" in unread },
            "letters joined at their ends".takeIf { "curs" in unread },
        )
    val rest = (unread - setOf("mkmk", "kern", "dist", "curs")).sorted()
    val all = said + listOfNotNull(rest.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "the positioning features "))
    return "Not read, so not in the project or in a font you build from it: ${all.joinToString("; ")}."
}

/** The glyph lib keys that are this app's own, which a saved glyph keeps. */
private val OWN_GLYPH_LIB_KEYS = listOf(LINE_CONTOUR_FORMAT_LIB_KEY, FORMER_LINE_CONTOUR_FORMAT_LIB_KEY)

/** What to say where two letters of [ufo] are both given to one character, which no font can hold; null where none are. */
private fun sharedCharacters(ufo: UfoProject): String? {
    val twice =
        ufo.glyphs
            .flatMap { glyph -> glyph.unicodes.distinct().map { it to glyph.name } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
    val (code, names) = twice.entries.minByOrNull { it.key } ?: return null
    val more = if (twice.size > 1) ", and ${twice.size - 1} more like it" else ""
    val character = "U+" + code.toString(16).uppercase().padStart(4, '0')
    return "One character is given to two letters: $character to ${names.joinToString(" and ")}$more. " +
        "A font can only bring up one of them, so no build works until one is renamed or deleted, in Draw."
}

private val FEATURE_INCLUDE = Regex("""(?m)^\s*include\s*\(""")

private val POINT_NAME = Regex("""<point\s[^>]*\bname=""")

private val DOWNWARD_ADVANCE = Regex("""<advance\s[^>]*\bheight="(?!0")""")

private val HINTING_TABLES = setOf("fpgm", "prep", "cvt ", "gasp")
private val KERNING_TABLES = setOf("GPOS", "kern")
private val PICTURE_TABLES = setOf("COLR", "CPAL", "SVG ", "CBDT", "CBLC", "sbix", "EBDT", "EBLC")

/**
 * What adopting a UFO leaves out or changes: the default layer is the only one read; a glyph
 * edited in Candlepunch is rewritten without the point names, notes, images and lib data the
 * original file held, while glyphs left alone keep their file exactly as it is.
 */
private fun ufoNotes(
    files: Map<String, String>,
    otherEntries: List<String>,
): List<String> =
    buildList {
        val layerNames = otherLayerNames(files["layercontents.plist"])
        if (layerNames.isNotEmpty()) {
            add("Only the default layer is read. Other layers (${layerNames.joinToString(", ")}) are kept in the UFO, untouched.")
        }
        val glifs = files.filterKeys { it.endsWith(".glif") && it.startsWith("glyphs/") }.values
        val carrying =
            glifs.count {
                it.contains("<note") || it.contains("<image") || POINT_NAME.containsMatchIn(it) || DOWNWARD_ADVANCE.containsMatchIn(it)
            }
        val withLib = glifs.count { it.contains("<lib>") && OWN_GLYPH_LIB_KEYS.none(it::contains) }
        val rewritten = carrying + withLib
        if (rewritten > 0) {
            add(
                "A glyph you edit is saved without its point names, notes, images, height for vertical setting and lib data " +
                    "(${if (carrying > 0) "$carrying glyphs carry some" else "$withLib glyphs carry lib data"}). Glyphs you leave alone are not rewritten.",
            )
        }
        val mixed = glifs.count(::mixesDrawingAndParts)
        if (mixed > 0) {
            add(
                (
                    if (mixed ==
                        1
                    ) {
                        "1 glyph mixes a drawing of its own with parts of other glyphs. It is"
                    } else {
                        "$mixed glyphs mix a drawing of their own with parts of other glyphs. They are"
                    }
                ) +
                    " opened and saved as drawings, with the same outline, and no longer follow those parts.",
            )
        }
        if (glifs.any(FRACTION::containsMatchIn)) {
            add("Positions between whole units are read as the nearest whole unit, and saved so in the glyphs you edit.")
        }
        if (FEATURE_INCLUDE.containsMatchIn(files["features.fea"].orEmpty())) {
            add(
                "Its feature code takes in another file with include(). Candlepunch reads features.fea alone, so a build here stops at that line " +
                    "until you put the other file's text in its place, in Space.",
            )
        }
        if (otherEntries.any { it.startsWith("images/") || it.startsWith("data/") }) {
            add("The images and data folders are kept in the UFO and not read.")
        }
    }

private val FRACTION = Regex("""<(?:point|anchor|advance|component)\b[^>]*\b(?:x|y|width|xOffset|yOffset)\s*=\s*["']-?\d+\.\d*[1-9]""")

private fun otherLayerNames(layerContents: String?): List<String> {
    if (layerContents == null) return emptyList()
    val root = runCatching { parsePlist(layerContents) }.getOrNull() as? PlistValue.PArray ?: return emptyList()
    return root.items
        .mapNotNull { entry -> ((entry as? PlistValue.PArray)?.items?.firstOrNull() as? PlistValue.PString)?.value }
        .filter { it != "public.default" }
}
