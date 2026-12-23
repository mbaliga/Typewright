// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread

/**
 * fontc, Google's font compiler in Rust, inside the app: the phone's compiler, and the desktop's where there is no Python.
 *
 * [compile] prepares the same copy of the project's UFO that fontmake gets (quadratic outlines rewritten as cubic, plain ASCII file names),
 * joins overlapping contours in it with Typewright's own geometry ([prepareUfoForFontc]; fontc has no step for that), writes it to a
 * temporary folder, runs fontc on it and gives the font the Google Fonts fix-ups ([SfntFixes]). Nothing of the project is written to and
 * nothing leaves the device.
 *
 * **Cancelling.** Preparing the outlines stops at once. fontc itself cannot be interrupted once it runs (its scheduler has no way to be
 * stopped), so a build that is cancelled or runs past [timeoutMillis] is left behind on its own thread: the caller is free immediately, the
 * font it makes is thrown away, and its folder is removed when it ends. The next build waits for it, since fontc runs one at a time.
 *
 * Fonts it makes are not hinted: ttfautohint is a separate program, which only the fontmake route runs.
 */
class FontcBackend internal constructor(
    private val library: FontcLibrary,
    override val location: CompileLocation,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
) : CompileBackend {
    override val name: String = "fontc (built in)"

    override suspend fun compilerName(): String =
        withContext(Dispatchers.IO) {
            if (library.ready() == null) versionedName() else COMPILER
        }

    override suspend fun availability(): BackendAvailability =
        withContext(Dispatchers.IO) {
            library.ready()?.let { BackendAvailability.Unavailable(it) } ?: BackendAvailability.Available
        }

    override suspend fun compile(
        request: CompileRequest,
        onLog: (CompileLogLine) -> Unit,
    ): CompileResult {
        val log = BuildLog(onLog)
        return try {
            withContext(Dispatchers.IO) { build(request, log) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure(log, "The build could not run: ${e.message ?: e.toString()}")
        }
    }

    private suspend fun build(
        request: CompileRequest,
        log: BuildLog,
    ): CompileResult {
        val unsupported = request.options.formats - OutputFormat.TTF
        if (unsupported.isNotEmpty()) {
            return failure(
                log,
                "Only TTF builds are available in this version; ${unsupported.joinToString { it.name }} cannot be built yet.",
            )
        }
        val source = request.source
        if (source !is CompileSource.Ufo) {
            return failure(log, "Building from a designspace is not available in this version; a project is built from its one UFO.")
        }
        val ufoPath = source.path.trim('/')
        val ufoFiles = readUfo(request.project, ufoPath)
        if (ufoFiles.isEmpty()) return failure(log, "The project has no UFO at \"$ufoPath\", so there is nothing to build.")
        library.ready()?.let { return failure(log, it) }
        val compiler = versionedName()
        log.info("Using $compiler, built into the app.")

        val prepared =
            try {
                prepare(ufoFiles, request.options, log)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return failure(log, "Typewright could not read this project's UFO to prepare it for fontc: ${e.message ?: e}")
            }
        if (request.options.autohint) log.info("not hinted: ttfautohint runs only with fontmake on a computer")

        val files = withAsciiFileNames(prepared)
        log.info("Running fontc…")
        val run =
            withTimeoutOrNull(timeoutMillis) { runFontc(files) }
                ?: return failure(log, "fontc did not finish within ${describeDuration(timeoutMillis)}, so its result will not be used.")
        run.report.warnings.forEach { log.warn("fontc: ${inProjectWords(it, files)}") }
        val outcome = run.report.outcome
        val font = run.font
        if (outcome != FontcReport.Outcome.Written || font == null) {
            val said =
                when (outcome) {
                    is FontcReport.Outcome.Failed -> outcome.message
                    is FontcReport.Outcome.Panicked -> outcome.message
                    FontcReport.Outcome.Written -> "it finished but wrote no font file"
                }
            return failure(log, explainFontcFailure(outcome, inProjectWords(said, files)))
        }
        val finished = if (request.options.googleFontsFixes) googleFontsFixes(font, GoogleFontsFixes.statedBy(prepared), log) else font
        return CompileResult.Success(
            listOf(FontBinary(projectBinaryName(ufoPath), OutputFormat.TTF, finished)),
            log.lines(),
            compiler,
        )
    }

    /** The UFO as fontc is to read it, saying in the log what was rewritten in the copy. */
    private suspend fun prepare(
        ufoFiles: Map<String, ByteArray>,
        options: CompileOptions,
        log: BuildLog,
    ): Map<String, ByteArray> {
        val context = currentCoroutineContext()
        val cubic = prepareUfoForFontmake(ufoFiles)
        if (cubic.elevatedGlyphs.isNotEmpty()) {
            log.info(
                "Rewrote ${cubic.elevatedGlyphs.size} glyphs from quadratic to cubic curves in the copy fontc reads " +
                    "(same curves, coordinates rounded to whole units). Your project is unchanged.",
            )
        }
        if (!options.removeOverlaps) log.info("Overlaps are kept, as the options ask.")
        val ufo = prepareUfoForFontc(cubic, options.removeOverlaps) { context.ensureActive() }
        if (ufo.joined.isNotEmpty()) {
            log.info("Joined overlapping contours in ${glyphCount(ufo.joined.size)} of the copy. Your project is unchanged.")
        }
        for ((glyph, why) in ufo.left) log.warn("Overlaps were not removed from glyph \"$glyph\": $why. It is built as drawn.")
        return ufo.files
    }

    private fun glyphCount(count: Int): String = if (count == 1) "1 glyph" else "$count glyphs"

    /** What fontc answered, and the font it wrote when it wrote one. */
    private class Run(
        val report: FontcReport,
        val font: ByteArray?,
    )

    /**
     * Writes [files] to a temporary folder and runs fontc on them, on a thread of its own. When the caller is cancelled this returns at
     * once
     * and the thread carries on by itself: it removes the folder when fontc ends, and nobody reads what it made.
     */
    private suspend fun runFontc(files: Map<String, ByteArray>): Run =
        suspendCancellableCoroutine { waiting ->
            thread(isDaemon = true, name = "typewright-fontc") {
                val result =
                    runCatching {
                        val work = Files.createTempDirectory("typewright-build-").toFile()
                        try {
                            check(canNameFile(work.path)) { "the file-name encoding here cannot hold the temporary folder ${work.path}" }
                            val ufo = File(work, "source/$BUILD_UFO_NAME")
                            writeFiles(ufo, files)
                            val out = File(work, "out/$BUILD_FONT_NAME").also { it.parentFile.mkdirs() }
                            val report = FontcReport.parse(library.compile(ufo.absolutePath, out.absolutePath))
                            Run(report, if (out.isFile) out.readBytes() else null)
                        } finally {
                            removeBuildFolder(work)
                        }
                    }
                waiting.resumeWith(result)
            }
        }

    /** [font] with the fix-ups, saying what changed; a font that cannot be fixed is used as fontc wrote it, and the log warns. */
    private fun googleFontsFixes(
        font: ByteArray,
        stated: List<String>,
        log: BuildLog,
    ): ByteArray {
        val fixed =
            try {
                SfntFixes.apply(font, stated)
            } catch (e: IllegalArgumentException) {
                log.warn("The Google Fonts fix-ups could not be applied (${e.message}). The font is as fontc wrote it.")
                return font
            }
        if (fixed.changes.isEmpty()) log.info("Google Fonts fix-ups: nothing to change.")
        fixed.changes.forEach { log.info("Google Fonts fix-up: $it") }
        fixed.kept.forEach { log.warn("Google Fonts fix-up not applied: $it.") }
        return fixed.font
    }

    private fun versionedName(): String = listOfNotNull(COMPILER, library.version()).joinToString(" ")

    private fun failure(
        log: BuildLog,
        reason: String,
    ): CompileResult.Failure {
        log.error(reason)
        return CompileResult.Failure(reason, log.lines())
    }

    private companion object {
        const val COMPILER = "fontc"
        const val DEFAULT_TIMEOUT_MILLIS = 20L * 60L * 1000L
    }
}
