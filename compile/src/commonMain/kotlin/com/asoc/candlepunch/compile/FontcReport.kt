// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.parsePlistDict

/** What the native library said of one build: how it ended and fontc's warnings, in order (native/fontc-jni's `Report`). */
internal data class FontcReport(
    val outcome: Outcome,
    val warnings: List<String>,
) {
    sealed interface Outcome {
        data object Written : Outcome

        /** fontc refused the source or could not write the font; [message] is its own words. */
        data class Failed(
            val message: String,
        ) : Outcome

        /** fontc itself broke down: a fault in the compiler, not something the person did. */
        data class Panicked(
            val message: String,
        ) : Outcome
    }

    companion object {
        /**
         * Reads the library's text: one record a line, `warn`, `ok`, `error` or `panic`, then its text with `\\`, `\n` and `\r` written
         * out.
         * Anything else is read as a breakdown, so an answer nobody understands is never taken for a font.
         */
        fun parse(wire: String?): FontcReport {
            var outcome: Outcome? = null
            val warnings = mutableListOf<String>()
            for (line in wire.orEmpty().lines()) {
                val text = unescape(line.substringAfter(' ', ""))
                when (line.substringBefore(' ')) {
                    "warn" -> warnings += text
                    "ok" -> outcome = Outcome.Written
                    "error" -> outcome = Outcome.Failed(text)
                    "panic" -> outcome = Outcome.Panicked(text)
                }
            }
            return FontcReport(outcome ?: Outcome.Panicked("it gave no answer"), warnings)
        }

        private fun unescape(text: String): String {
            val out = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                val c = text[i++]
                if (c != '\\' || i == text.length) {
                    out.append(c)
                    continue
                }
                when (val escaped = text[i++]) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    else -> out.append(escaped)
                }
            }
            return out.toString()
        }
    }
}

/**
 * fontc's words with the temporary build copy's paths replaced by what a person knows: the glyph a `.glif` file holds, or the UFO's own
 * file
 * name, and which weight it is in where there are several. [copy] is what fontc read, whose `contents.plist` files say which glyph is in
 * which file.
 */
internal fun inProjectWords(
    message: String,
    copy: BuildCopy,
): String {
    val glyphs = glyphsByPath(copy.files)
    return BUILD_PATH
        .replace(message) { match ->
            val (folder, rest) = match.destructured
            val path = rest.replace(SEPARATORS, "/")
            val what = glyphs["$folder/$path"]?.let { "glyph \"$it\"" } ?: path.ifEmpty { "the UFO" }
            copy.styleNames[folder]?.let { "$what of $it" } ?: what
        }.replace(WHITESPACE, " ")
        .trim()
        .take(MAX_MESSAGE)
}

/** One plain sentence for a build that stopped, from what fontc said ([said], already [inProjectWords]). */
internal fun explainFontcFailure(
    outcome: FontcReport.Outcome,
    said: String,
): String {
    val what =
        when (outcome) {
            is FontcReport.Outcome.Panicked -> "fontc, the compiler, broke down (a fault in it, not in your drawing)"
            else -> "fontc could not build the font"
        }
    return "$what: ${said.trimEnd('.', ' ')}."
}

private fun glyphsByPath(files: Map<String, ByteArray>): Map<String, String> =
    buildMap {
        for ((path, bytes) in files) {
            if (!path.endsWith("/contents.plist")) continue
            val folder = path.substringBeforeLast('/')
            val contents = runCatching { parsePlistDict(bytes.decodeToString()).entries }.getOrDefault(emptyList())
            for ((glyph, file) in contents) (file as? PlistValue.PString)?.let { put("$folder/${it.value}", glyph) }
        }
    }

/** A path into the build copy, quoted or not, up to and into a UFO of it; the groups are that UFO's folder and the file of it that follows. */
private val BUILD_PATH = Regex("""['"]?[^\s'"]*[/\\]((?:source|weight-\d+)\.ufo)[/\\]*([^\s'",:;)]*)['"]?""")

/** A file separator as fontc prints it: one slash, or on Windows a backslash, doubled where a path is quoted. */
private val SEPARATORS = Regex("""[/\\]+""")
private val WHITESPACE = Regex("""\s+""")
private const val MAX_MESSAGE = 400

/** What the UFO is called in a build's temporary folder, whatever the project calls it. */
internal const val BUILD_UFO_NAME = "source.ufo"

/** What the compiled font is called there. */
internal const val BUILD_FONT_NAME = "font.ttf"
