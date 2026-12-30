// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.readGlyphFileNames
import com.asoc.candlepunch.core.font.ufo.sharedCurves
import com.asoc.candlepunch.core.font.ufo.writeGlif
import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.flattened
import com.asoc.candlepunch.project.capture.CaptureManifest
import com.asoc.candlepunch.project.capture.CaptureManifestCodec
import com.asoc.candlepunch.project.scrapbook.ScrapbookManifest
import com.asoc.candlepunch.project.scrapbook.ScrapbookManifestCodec

/**
 * Encoding bookkeeping that survives between saves (docs/PROJECT_MODEL.md §8.5): a glyph or
 * approved-snapshot `.glif`'s previous instance and bytes, keyed by the project path it last used
 * (so an unedited glyph keeps its original bytes — foreign `<lib>`/`<note>` included — rather than
 * losing them to a fresh, lossy [writeGlif]); each master's glyph and lock file-name hints, kept
 * stable across saves; and pinned images' bytes, which live outside [ProjectState] entirely.
 * [ProjectSession] seeds this at load with what is on disk and threads the updated copy through
 * every later encode.
 */
internal data class EncodeCaches(
    val glyphFiles: Map<String, Pair<Glyph, ByteArray>> = emptyMap(),
    val fileNameHints: Map<String, Map<String, String>> = emptyMap(),
    val lockStemHints: Map<String, Map<String, String>> = emptyMap(),
    val images: Map<String, ByteArray> = emptyMap(),
    /** By master, the `layercontents.plist` of a UFO that has layers Candlepunch does not read ([keptLayerContents]). */
    val layerContents: Map<String, String> = emptyMap(),
) {
    companion object {
        val EMPTY: EncodeCaches = EncodeCaches()
    }
}

/** [ProjectEncoder.encode]'s result: every file the project format owns, and the caches for next time. */
internal data class EncodedProject(
    val files: Map<String, ByteArray>,
    val caches: EncodeCaches,
)

/**
 * Turns a [ProjectState] into the exact set of files the project format owns (docs/PROJECT_MODEL.md
 * §3, §8.3–§8.5): a pure, deterministic function of the state and [EncodeCaches], except for pin
 * image bytes, which [caches] supplies since they are not part of [ProjectState]. Optional files
 * (kerning, groups, features, workbook, scrapbook, comparisons) are present only when they would
 * be non-empty, matching §3's "optional files are absent rather than empty" rule.
 */
internal object ProjectEncoder {
    /** `build/.gitignore`'s path (D12: written at creation so compiled output never enters git). */
    const val BUILD_GITIGNORE_PATH: String = "build/.gitignore"
    const val BUILD_GITIGNORE_CONTENT: String = "*\n!.gitignore\n"

    fun encode(
        state: ProjectState,
        caches: EncodeCaches,
    ): EncodedProject {
        val files = LinkedHashMap<String, ByteArray>()
        val newGlyphFiles = LinkedHashMap<String, Pair<Glyph, ByteArray>>()
        val newFileNameHints = LinkedHashMap<String, Map<String, String>>()
        val newLockStemHints = LinkedHashMap<String, Map<String, String>>()
        val lockStemsByRef = LinkedHashMap<GlyphRef, String>()

        val curves = curvesOfEveryWeight(state.font)
        for (master in state.font.masters) {
            encodeMaster(master, state.font.locks, curves, caches, files, newGlyphFiles, newFileNameHints, newLockStemHints, lockStemsByRef)
        }

        files[BUILD_GITIGNORE_PATH] = BUILD_GITIGNORE_CONTENT.encodeToByteArray()

        files[ProjectManifestCodec.PATH] = ProjectManifestCodec.encode(state, lockStemsByRef).encodeToByteArray()

        if (state.meta.scrapbook.pins
                .isNotEmpty()
        ) {
            files[ScrapbookManifest.PATH] = ScrapbookManifestCodec.encode(state.meta.scrapbook).encodeToByteArray()
        }
        val usedImages = LinkedHashMap<String, ByteArray>()
        for (pin in state.meta.scrapbook.pins) {
            val path = pin.imagePath ?: continue
            val bytes = caches.images[path] ?: continue
            files[path] = bytes
            usedImages[path] = bytes
        }

        if (state.meta.captures.records
                .isNotEmpty()
        ) {
            files[CaptureManifest.PATH] = CaptureManifestCodec.encode(state.meta.captures).encodeToByteArray()
        }
        for (record in state.meta.captures.records) {
            val bytes = caches.images[record.imagePath] ?: continue
            files[record.imagePath] = bytes
            usedImages[record.imagePath] = bytes
        }

        for ((key, lessons) in state.meta.lessons) {
            if (lessons.reflections.isEmpty()) continue
            files[WorkbookLessonsCodec.path(key)] = WorkbookLessonsCodec.encode(lessons).encodeToByteArray()
        }

        return EncodedProject(files, EncodeCaches(newGlyphFiles, newFileNameHints, newLockStemHints, usedImages, caches.layerContents))
    }

    private fun encodeMaster(
        master: Master,
        locks: Map<GlyphRef, GlyphLock>,
        curves: Map<String, List<Set<Int>>>,
        caches: EncodeCaches,
        files: MutableMap<String, ByteArray>,
        newGlyphFiles: MutableMap<String, Pair<Glyph, ByteArray>>,
        newFileNameHints: MutableMap<String, Map<String, String>>,
        newLockStemHints: MutableMap<String, Map<String, String>>,
        lockStemsByRef: MutableMap<GlyphRef, String>,
    ) {
        val lineDefault = master.ufo.lib.lineContourFormat
        val hints = caches.fileNameHints[master.id].orEmpty()
        val written = writeUfoProject(master.ufo, hints, curves)
        val ufoFiles = caches.layerContents[master.id]?.let { written + ("layercontents.plist" to it) } ?: written
        val fileNames = readGlyphFileNames(ufoFiles)
        newFileNameHints[master.id] = fileNames
        val glyphNameByFileName = fileNames.entries.associate { (name, fileName) -> fileName to name }
        val glyphsByName = master.ufo.glyphs.associateBy { it.name }

        for ((relativePath, text) in ufoFiles) {
            val path = "${master.path}/$relativePath"
            val glyphFileName = relativePath.removePrefix("glyphs/")
            val glyph = if (relativePath.startsWith("glyphs/")) glyphNameByFileName[glyphFileName]?.let(glyphsByName::get) else null
            if (glyph != null) {
                val bytes = cachedOrEncoded(caches.glyphFiles, path, glyph, curves[glyph.name]?.sumOf { it.size }) { text }
                files[path] = bytes
                newGlyphFiles[path] = glyph to bytes
            } else {
                files[path] = text.encodeToByteArray()
            }
        }

        val glyphOrder = master.ufo.glyphs.map { it.name }
        val stemHints = caches.lockStemHints[master.id].orEmpty()
        val stems = LockPaths.assignStems(master.id, locks, glyphOrder, stemHints)
        newLockStemHints[master.id] = stems.entries.associate { it.key.glyph to it.value }
        lockStemsByRef += stems

        for ((ref, stem) in stems) {
            val lock = locks.getValue(ref)
            val approvedPath = LockPaths.approvedPath(master.id, stem)
            val approvedBytes =
                cachedOrEncoded(caches.glyphFiles, approvedPath, lock.approved) { writeGlif(lock.approved.flattened(), lineDefault) }
            files[approvedPath] = approvedBytes
            newGlyphFiles[approvedPath] = lock.approved to approvedBytes

            val diffPaths = LockPaths.diffPaths(master.id, stem, lock.episodes)
            val currentGlyph = master.ufo.glyphs.find { it.name == ref.glyph }
            for ((episode, diffPath) in lock.episodes.zip(diffPaths)) {
                val diffText =
                    if (episode.relockedAt != null) {
                        episode.frozenDiff.orEmpty()
                    } else if (currentGlyph != null) {
                        UnifiedDiff.diff(
                            writeGlif(lock.approved.flattened(), lineDefault),
                            writeGlif(currentGlyph.flattened(), lineDefault),
                            "approved",
                            "current",
                        )
                    } else {
                        ""
                    }
                if (diffText.isNotEmpty()) files[diffPath] = diffText.encodeToByteArray()
            }
        }
    }

    private inline fun cachedOrEncoded(
        cache: Map<String, Pair<Glyph, ByteArray>>,
        path: String,
        glyph: Glyph,
        curves: Int? = null,
        encode: () -> String,
    ): ByteArray {
        val cached = cache[path]?.takeIf { it.first === glyph }?.second
        return if (cached != null && (curves == null || curvesIn(cached) == curves)) cached else encode().encodeToByteArray()
    }

    /**
     * For a font with several weights, which straight segments of each letter are written as curves because the same segment bends in another
     * weight ([sharedCurves]). Any tool that blends the UFOs needs them alike.
     */
    private fun curvesOfEveryWeight(font: FontState): Map<String, List<Set<Int>>> {
        if (font.masters.size < 2) return emptyMap()
        val drawings = LinkedHashMap<String, MutableList<Glyph>>()
        for (master in font.masters) for (glyph in master.ufo.glyphs) drawings.getOrPut(glyph.name) { ArrayList() } += glyph
        return drawings.mapValues { sharedCurves(it.value) }.filterValues { it.isNotEmpty() }
    }

    /** How many curved segments the `.glif` in [bytes] has. */
    private fun curvesIn(bytes: ByteArray): Int {
        var count = 0
        var matched = 0
        for (byte in bytes) {
            matched =
                when {
                    byte == CURVE_TYPE[matched] -> matched + 1
                    byte == CURVE_TYPE[0] -> 1
                    else -> 0
                }
            if (matched == CURVE_TYPE.size) {
                count++
                matched = 0
            }
        }
        return count
    }

    private val CURVE_TYPE = "type=\"curve\"".encodeToByteArray()
}
