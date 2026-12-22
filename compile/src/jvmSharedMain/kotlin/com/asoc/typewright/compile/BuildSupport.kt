// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

import java.io.File
import java.nio.charset.Charset

// What every build on a real file system needs, whichever compiler it runs: the log, the temporary folder, and the project's own names.

/** The build's log: every line is kept for the result and handed to the caller's callback as it happens. */
internal class BuildLog(
    private val sink: (CompileLogLine) -> Unit,
) {
    private val entries = mutableListOf<CompileLogLine>()

    fun lines(): List<CompileLogLine> = synchronized(entries) { entries.toList() }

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
        synchronized(entries) { entries += line }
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

/** Writes [files] under [root], refusing any path that would land outside it. */
internal fun writeFiles(
    root: File,
    files: Map<String, ByteArray>,
) {
    root.mkdirs()
    val base = root.canonicalFile
    for ((path, bytes) in files) {
        val target = File(base, path).canonicalFile
        require(target.path.startsWith(base.path + File.separator)) { "\"$path\" is outside the UFO" }
        target.parentFile.mkdirs()
        target.writeBytes(bytes)
    }
}

/** What the project calls the font a build makes: the name of its UFO folder with `.ttf` in place of `.ufo`. */
internal fun projectBinaryName(ufoPath: String): String = ufoPath.substringAfterLast('/').removeSuffix(".ufo").ifEmpty { "font" } + ".ttf"

/** Whether this Java's file-name encoding can write [path], which it cannot when it is ASCII and the path is not. */
internal fun canNameFile(path: String): Boolean {
    val encoding = System.getProperty("sun.jnu.encoding") ?: return isPlainAscii(path)
    return runCatching { Charset.forName(encoding).newEncoder().canEncode(path) }.getOrDefault(isPlainAscii(path))
}

/** Removes the build folder, trying again briefly: a compiler that was just stopped may still be closing a file inside it. */
internal fun removeBuildFolder(work: File) {
    repeat(REMOVE_ATTEMPTS) {
        if (work.deleteRecursively() || !work.exists()) return
        Thread.sleep(REMOVE_RETRY_MILLIS)
    }
}

/** [millis] in the words a sentence takes: "20 minutes", "5 seconds". */
internal fun describeDuration(millis: Long): String {
    if (millis >= MILLIS_PER_MINUTE) return "${millis / MILLIS_PER_MINUTE} minutes"
    val seconds = (millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    return if (seconds == 1L) "1 second" else "$seconds seconds"
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_SECOND = 1_000L
private const val REMOVE_ATTEMPTS = 10
private const val REMOVE_RETRY_MILLIS = 100L
