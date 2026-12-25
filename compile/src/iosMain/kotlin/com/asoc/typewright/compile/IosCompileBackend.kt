// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

/**
 * iOS backend: an honest stub (CLAUDE.md law 4). fontmake and fontTools need a Python runtime and
 * fontc needs to be linked in; an iOS app can spawn no processes (the porting plan, pull request 4, IOS-6).
 * Reports itself unavailable and compiles nothing, so the UI says so rather than faking a build.
 * The real route is fontc as a Rust static library behind a C ABI, gated on decision V1-D5.
 */
class IosUnavailableBackend : CompileBackend {
    override val name: String = "fontc (native library, not linked yet)"

    override val location: CompileLocation =
        CompileLocation.OnThisDevice(runtime = "fontc, linked into the app as a native library")

    override suspend fun availability(): BackendAvailability = BackendAvailability.Unavailable(WHY)

    override suspend fun compile(
        request: CompileRequest,
        onLog: (CompileLogLine) -> Unit,
    ): CompileResult = notImplemented(name, WHY)

    private companion object {
        const val WHY =
            "This iPad cannot compile a font: an iPad app cannot run fontmake (no Python, no child processes). " +
                "Export the project and build it with Typewright on a Linux desktop."
    }
}

actual fun platformCompileBackend(): CompileBackend = IosUnavailableBackend()
