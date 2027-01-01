// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import com.asoc.candlepunch.core.font.ufo.readGlyphFileNames
import com.asoc.candlepunch.core.font.ufo.readUfoProject
import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.engine.construct.OverlapRemoval
import com.asoc.candlepunch.engine.construct.removeOverlaps

/**
 * One UFO as fontc is to read it: [files] by path relative to the `.ufo` folder, the glyphs whose overlapping contours were [joined] into
 * one
 * outline in this copy, and the glyphs whose overlaps were [left], each with why.
 */
internal class FontcUfo(
    val files: Map<String, ByteArray>,
    val joined: List<String>,
    val left: Map<String, String>,
)

/**
 * The copy of a project's UFO that is handed to fontc: [prepareUfoForFontmake]'s, so both compilers start from the same outlines, with the
 * overlaps removed as well when [overlaps] asks for it, which fontc (2.0.1) has no step for and fontmake gives to skia-pathops.
 *
 * Only a glyph whose contours cross, cover one another or run the wrong way is rewritten ([removeOverlaps]); every other glyph goes in
 * exactly as it is, and so does one built of other glyphs, as fontmake leaves it. One that cannot be cleaned is left as it is and named in [FontcUfo.left]: a static font with overlaps still draws
 * correctly wherever the non-zero rule is used, which is what TrueType asks for. [beforeGlyph] is called before each glyph is looked at,
 * so a cancelled build stops here.
 *
 * Throws [IllegalArgumentException] when core-font cannot read the UFO.
 */
internal fun prepareUfoForFontc(
    prepared: FontmakeUfo,
    overlaps: Boolean,
    beforeGlyph: () -> Unit = {},
): FontcUfo {
    if (!overlaps) return FontcUfo(prepared.files, emptyList(), emptyMap())
    val texts = ufoTexts(prepared.files)
    val project = readUfoProject(texts)
    val joined = mutableListOf<String>()
    val left = LinkedHashMap<String, String>()
    val glyphs =
        project.glyphs.map { glyph ->
            beforeGlyph()
            // A glyph built of others stays built: its parts are cleaned where they are drawn, and an accent may touch its letter.
            if (glyph.components.isNotEmpty()) return@map glyph
            when (val result = removeOverlaps(glyph.contours)) {
                OverlapRemoval.Clean -> {
                    glyph
                }

                is OverlapRemoval.Cleaned -> {
                    joined += glyph.name
                    glyph.copy(contours = result.contours)
                }

                is OverlapRemoval.Refused -> {
                    left[glyph.name] = result.reason
                    glyph
                }
            }
        }
    if (joined.isEmpty()) return FontcUfo(prepared.files, joined, left)
    // The default layer's folder is "glyphs" in every UFO 3, and each glyph keeps its own file name.
    val names = readGlyphFileNames(texts)
    val rewritten = writeUfoProject(project.copy(glyphs = glyphs), fileNameHints = names)
    val files = LinkedHashMap(prepared.files)
    for (name in joined) {
        val path = "glyphs/${names.getValue(name)}"
        files[path] = rewritten.getValue(path).encodeToByteArray()
    }
    return FontcUfo(files, joined, left)
}
