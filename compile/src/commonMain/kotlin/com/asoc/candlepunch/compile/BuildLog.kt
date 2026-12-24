// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

// What every build needs, whichever compiler it runs and wherever: the log and the project's own names.

/** The build's log: every line is kept for the result and handed to the caller's callback as it happens. */
internal class BuildLog(
    private val sink: (CompileLogLine) -> Unit,
) {
    // Held in a flow because a build's lines come from more than one thread, and every platform has this one.
    private val entries = MutableStateFlow(emptyList<CompileLogLine>())

    fun lines(): List<CompileLogLine> = entries.value

    fun lineTexts(): List<String> = lines().map { it.message }

    fun info(message: String) = add(CompileLogLine.Level.INFO, message)

    fun warn(message: String) = add(CompileLogLine.Level.WARNING, message)

    fun error(message: String) = add(CompileLogLine.Level.ERROR, message)

    /** One line of fontmake's own output; Python's logging prefixes (`WARNING:`, `ERROR:`) set the level. */
    fun fromTool(line: String) {
        if (line.isBlank()) return
        val level =
            when {
                line.startsWith("WARNING:") -> CompileLogLine.Level.WARNING

                line.startsWith("ERROR:") || line.startsWith("CRITICAL:") || line.startsWith("Traceback") ||
                    line.startsWith("fontmake: Error") -> CompileLogLine.Level.ERROR

                else -> CompileLogLine.Level.INFO
            }
        add(level, line)
    }

    private fun add(
        level: CompileLogLine.Level,
        message: String,
    ) {
        val line = CompileLogLine(level, message)
        entries.update { it + line }
        sink(line)
    }
}

/** The files of the UFO at [ufoPath] in [project], by path relative to the UFO. */
internal fun readUfo(
    project: ProjectDirectory,
    ufoPath: String,
): Map<String, ByteArray> {
    val prefix = "$ufoPath/"
    return project
        .listFiles()
        .filter { it.startsWith(prefix) }
        .associate { it.removePrefix(prefix) to project.readBytes(it) }
}

/** What the project calls the font a build makes: the name of its UFO folder with `.ttf` in place of `.ufo`. */
internal fun projectBinaryName(ufoPath: String): String = ufoPath.substringAfterLast('/').removeSuffix(".ufo").ifEmpty { "font" } + ".ttf"

/** [millis] in the words a sentence takes: "20 minutes", "5 seconds". */
internal fun describeDuration(millis: Long): String {
    if (millis >= MILLIS_PER_MINUTE) return "${millis / MILLIS_PER_MINUTE} minutes"
    val seconds = (millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    return if (seconds == 1L) "1 second" else "$seconds seconds"
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_SECOND = 1_000L
