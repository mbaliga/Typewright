// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext

/**
 * fontc, Google's font compiler in Rust, inside the app: the phone's and the tablet's compiler, and the desktop's where there is no Python.
 *
 * [compile] prepares the same copy of the project's UFO that fontmake gets (quadratic outlines rewritten as cubic, plain ASCII file names),
 * joins overlapping contours in it with Candlepunch's own geometry ([prepareUfoForFontc]; fontc has no step for that), writes it to a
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
    private val runner: FontcRunner,
    private val background: CoroutineContext,
    private val timeoutMillis: Long = FONTC_TIMEOUT_MILLIS,
) : CompileBackend {
    override val name: String = "fontc (built in)"

    override suspend fun compilerName(format: OutputFormat): String =
        withContext(background) {
            if (library.ready() == null) versionedName() else COMPILER
        }

    override suspend fun availability(): BackendAvailability =
        withContext(background) {
            library.ready()?.let { BackendAvailability.Unavailable(it) } ?: BackendAvailability.Available
        }

    override suspend fun compile(
        request: CompileRequest,
        onLog: (CompileLogLine) -> Unit,
    ): CompileResult {
        val log = BuildLog(onLog)
        return try {
            withContext(background) { build(request, log) }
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
        val source = request.source
        // One UFO makes a font of one weight; a designspace makes one font with every weight between its drawings.
        val format = if (source is CompileSource.Designspace) OutputFormat.VARIABLE_TTF else OutputFormat.TTF
        val unsupported = request.options.formats - format
        if (unsupported.isNotEmpty()) {
            return failure(
                log,
                "Only ${format.name} builds are available from ${source.path}; ${unsupported.joinToString {
                    it.name
                }} cannot be built yet.",
            )
        }
        val path = source.path.trim('/')
        val drawn =
            when (source) {
                is CompileSource.Ufo -> {
                    val files = readUfo(request.project, path)
                    if (files.isEmpty()) return failure(log, "The project has no UFO at \"$path\", so there is nothing to build.")
                    FamilySources.one(files)
                }

                is CompileSource.Designspace -> {
                    try {
                        FamilySources.read(request.project, path)
                    } catch (e: IllegalArgumentException) {
                        return failure(log, e.message ?: "The designspace at \"$path\" could not be read.")
                    }
                }
            }
        library.ready()?.let { return failure(log, it) }
        val compiler = versionedName()
        log.info("Using $compiler, built into the app.")
        if (drawn.space != null) {
            log.info(
                "One font from ${drawn.weights.size} weights (${drawn.weights.joinToString {
                    it.styleName
                }}). Overlapping contours are kept, " +
                    "as fonts with a weight axis need: joining them would leave the weights with different points.",
            )
        }

        val prepared =
            try {
                // Joined contours would differ from one weight to the next, and a font with an axis draws overlaps right by itself.
                val options = if (drawn.space == null) request.options else request.options.copy(removeOverlaps = false)
                drawn.weights.map { prepare(it.files, options, log, quiet = drawn.space != null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return failure(log, "Candlepunch could not read this project's UFO to prepare it for fontc: ${e.message ?: e}")
            }
        if (request.options.autohint) log.info("not hinted: ttfautohint runs only with fontmake on a computer")

        val copy = drawn.buildCopy(prepared.map(::withAsciiFileNames))
        log.info("Running fontc…")
        val run =
            withTimeoutOrNull(timeoutMillis) { runner.run(library, copy) }
                ?: return failure(log, "fontc did not finish within ${describeDuration(timeoutMillis)}, so its result will not be used.")
        run.report.warnings.forEach { log.warn("fontc: ${inProjectWords(it, copy)}") }
        val outcome = run.report.outcome
        val font = run.font
        if (outcome != FontcReport.Outcome.Written || font == null) {
            val said =
                when (outcome) {
                    is FontcReport.Outcome.Failed -> outcome.message
                    is FontcReport.Outcome.Panicked -> outcome.message
                    FontcReport.Outcome.Written -> "it finished but wrote no font file"
                }
            return failure(log, explainFontcFailure(outcome, inProjectWords(said, copy)))
        }
        val finished = fixed(font, GoogleFontsFixes.statedBy(prepared[drawn.default]), request.options, variable = drawn.space != null, log)
        return CompileResult.Success(
            listOf(FontBinary(drawn.binaryName(path), format, finished)),
            log.lines(),
            compiler,
        )
    }

    /** The UFO as fontc is to read it, saying in the log what was rewritten in the copy. */
    private suspend fun prepare(
        ufoFiles: Map<String, ByteArray>,
        options: CompileOptions,
        log: BuildLog,
        quiet: Boolean = false,
    ): Map<String, ByteArray> {
        val context = currentCoroutineContext()
        val cubic = prepareUfoForFontmake(ufoFiles)
        if (cubic.elevatedGlyphs.isNotEmpty()) {
            log.info(
                "Rewrote ${cubic.elevatedGlyphs.size} glyphs from quadratic to cubic curves in the copy fontc reads " +
                    "(same curves, coordinates rounded to whole units). Your project is unchanged.",
            )
        }
        if (!options.removeOverlaps && !quiet) log.info("Overlaps are kept, as the options ask.")
        val ufo = prepareUfoForFontc(cubic, options.removeOverlaps) { context.ensureActive() }
        if (ufo.joined.isNotEmpty()) {
            log.info("Joined overlapping contours in ${glyphCount(ufo.joined.size)} of the copy. Your project is unchanged.")
        }
        for ((glyph, why) in ufo.left) log.warn("Overlaps were not removed from glyph \"$glyph\": $why. It is built as drawn.")
        return ufo.files
    }

    private fun glyphCount(count: Int): String = if (count == 1) "1 glyph" else "$count glyphs"

    /**
     * [font] with the fix-ups [options] ask for and, for a [variable] one, those no font with a weight axis works without, saying what
     * changed; a font that cannot be fixed is used as fontc wrote it, and the log warns.
     */
    private fun fixed(
        font: ByteArray,
        stated: List<String>,
        options: CompileOptions,
        variable: Boolean,
        log: BuildLog,
    ): ByteArray {
        if (!options.googleFontsFixes && !options.freeEmbedding && !variable) return font
        val name = if (options.googleFontsFixes) "Google Fonts fix-up" else "Fix-up"
        val fixed =
            try {
                SfntFixes.apply(font, stated, options.googleFontsFixes, options.freeEmbedding)
            } catch (e: IllegalArgumentException) {
                log.warn("The ${name}s could not be applied (${e.message}). The font is as fontc wrote it.")
                return font
            }
        if (fixed.changes.isEmpty()) log.info("${name}s: nothing to change.")
        fixed.changes.forEach { log.info("$name: $it") }
        fixed.kept.forEach { log.warn("$name not applied: $it.") }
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
    }
}

/** How long fontc is waited for before a build is given up. */
internal const val FONTC_TIMEOUT_MILLIS = 20L * 60L * 1000L

/** fontc as the backend sees it, so its tests need no native code. */
internal interface FontcLibrary {
    /** Loads the library if it is not loaded yet. Null when it can be used, else why not, in a sentence for the person. Never throws. */
    fun ready(): String?

    fun version(): String?

    fun compile(
        source: String,
        output: String,
    ): String?
}

/** What fontc answered, and the font it wrote when it wrote one. */
internal class FontcRun(
    val report: FontcReport,
    val font: ByteArray?,
)

/**
 * Writes a [BuildCopy] to a temporary folder and runs fontc on it, on a thread of its own. When the caller is cancelled this returns
 * at once and the thread carries on by itself: it removes the folder when fontc ends, and nobody reads what it made.
 */
internal fun interface FontcRunner {
    suspend fun run(
        library: FontcLibrary,
        copy: BuildCopy,
    ): FontcRun
}

/** What a phone or tablet says when the app was built without its compiler (native/fontc-jni/build.sh), which no released app is. */
internal const val NO_FONTC_IN_THIS_APP =
    "This copy of Candlepunch was built without its font compiler, so it cannot make a font here; build in the desktop app."
