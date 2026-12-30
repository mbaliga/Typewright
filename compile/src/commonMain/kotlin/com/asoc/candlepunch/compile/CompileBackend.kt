// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/**
 * Turns a Candlepunch project (UFO 3 masters, optionally a designspace) into font binaries.
 *
 * The backends are fontmake + fontTools in the computer's own Python (the desktop's default), fontc as
 * a native library (the phone, and a computer with no Python) and a hosted build endpoint on the web.
 * Nothing outside a backend may assume Python exists: callers see only this interface, ask
 * [availability] first, and show [location] and [compilerName] to the user.
 */
interface CompileBackend {
    /** Short name for the UI and logs, for example "fontmake (system Python)". */
    val name: String

    /** Where the compilation runs. The UI names it every time it is used (CLAUDE.md law 3). */
    val location: CompileLocation

    /**
     * The compiler a build started now would run, in the words a sentence can carry: "fontmake", "fontc 2.0.1". A finished
     * build says which one made its font in [CompileResult.Success.compiler]. A place with two compilers can use another one for another
     * [format].
     */
    suspend fun compilerName(format: OutputFormat = OutputFormat.TTF): String = name

    /** Whether this backend can compile here, now. Never throws and never installs anything. */
    suspend fun availability(): BackendAvailability

    /**
     * Compiles [request]. A stub returns [CompileResult.NotImplemented]; no backend fakes output.
     *
     * [onLog] is called with each log line as the build produces it, so a screen can show progress
     * while the build runs; the same lines are also in the returned [CompileResult.log]. It may be
     * called from any thread. Cancelling the calling coroutine stops the build, removes everything
     * it wrote and leaves the project exactly as it was.
     */
    suspend fun compile(
        request: CompileRequest,
        onLog: (CompileLogLine) -> Unit = {},
    ): CompileResult
}

/** Where a [CompileBackend] does its work, in words the UI can show as they are. */
sealed interface CompileLocation {
    /** One plain sentence for the UI. */
    val description: String

    /** On the phone or tablet itself, with no network use. */
    data class OnThisDevice(
        val runtime: String,
    ) : CompileLocation {
        override val description: String
            get() = "Compiled on this device by $runtime. Nothing leaves the device."
    }

    /** On the user's own computer, with no network use. */
    data class OnThisComputer(
        val runtime: String,
    ) : CompileLocation {
        override val description: String
            get() = "Compiled on this computer by $runtime. Nothing leaves the computer."
    }

    /**
     * On a hosted build endpoint. The project is sent to [endpoint] only when the user starts a
     * build. [endpoint] is null while the endpoint's home is undecided (docs/DECISIONS.md).
     */
    data class HostedEndpoint(
        val endpoint: String?,
    ) : CompileLocation {
        override val description: String
            get() =
                if (endpoint == null) {
                    "Compiled by a hosted build endpoint that has not been chosen yet. Nothing is sent."
                } else {
                    "Compiled by the hosted build endpoint at $endpoint. Your project is sent there when you build."
                }
    }
}

/** Whether a backend can run here. */
sealed interface BackendAvailability {
    data object Available : BackendAvailability

    data class Unavailable(
        val reason: String,
    ) : BackendAvailability
}
