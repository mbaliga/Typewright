// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import java.io.File

/**
 * The desktop's compiler: [fontmake] in the computer's own Python when it is there with every package it needs, which is what Google Fonts'
 * own pipeline runs, and otherwise [fontc], which the app brings itself, so a computer with no Python still makes a font. A font of several
 * weights always goes to fontc, because the app runs fontmake on one UFO only.
 *
 * `CANDLEPUNCH_COMPILER` set to `fontmake` or `fontc` fixes the choice. With neither to be had, the answer is fontmake's own: what to
 * install.
 */
internal class DesktopCompileBackend(
    private val fontmake: CompileBackend = SystemPythonFontmakeBackend(),
    private val fontc: CompileBackend = desktopFontcBackend(),
    private val choice: String? = System.getenv("CANDLEPUNCH_COMPILER"),
) : CompileBackend {
    override val name: String = "fontmake (system Python), or fontc (built in) where there is no Python"

    override val location: CompileLocation =
        CompileLocation.OnThisComputer(
            runtime = "fontmake in this computer's Python 3, or by the app's own fontc for several weights and where there is no Python",
        )

    override suspend fun compilerName(format: OutputFormat): String = chosen(format).compilerName(format)

    override suspend fun availability(): BackendAvailability = chosen(OutputFormat.TTF).availability()

    override suspend fun compile(
        request: CompileRequest,
        onLog: (CompileLogLine) -> Unit,
    ): CompileResult = chosen(request.options.formats.firstOrNull { it != OutputFormat.TTF } ?: OutputFormat.TTF).compile(request, onLog)

    private suspend fun chosen(format: OutputFormat): CompileBackend =
        when {
            choice.equals("fontc", ignoreCase = true) -> fontc
            choice.equals("fontmake", ignoreCase = true) -> fontmake
            format != OutputFormat.TTF && fontc.availability() is BackendAvailability.Available -> fontc
            fontmake.availability() is BackendAvailability.Available -> fontmake
            fontc.availability() is BackendAvailability.Available -> fontc
            else -> fontmake
        }
}

private val library = NativeFontcLibrary("This copy of Candlepunch was built without its own font compiler (fontc).", ::loadDesktopFontc)

/** The app's own checks, for a computer that has neither Fontspector nor Fontbakery. */
actual fun platformFontChecks(): FontChecks? = NativeFontChecks(library)

/** fontc on a computer, whatever Python it has: the app's own library, found by [loadDesktopFontc]. */
fun desktopFontcBackend(): FontcBackend =
    FontcBackend(
        library,
        CompileLocation.OnThisComputer(runtime = "fontc, built into the app"),
    )

/**
 * Loads `libcandlepunch_fontc.so` from `CANDLEPUNCH_FONTC_LIBRARY` when that names a file, else from the installed app's own resources folder
 * (Compose sets `compose.application.resources.dir`), else from Java's library path.
 */
private fun loadDesktopFontc() {
    val file = System.mapLibraryName(FONTC_LIBRARY)
    val candidates =
        listOfNotNull(
            System.getenv("CANDLEPUNCH_FONTC_LIBRARY")?.let(::File),
            System.getProperty("compose.application.resources.dir")?.let { File(it, file) },
        )
    val found = candidates.firstOrNull { it.isFile }
    if (found != null) System.load(found.absolutePath) else System.loadLibrary(FONTC_LIBRARY)
}
