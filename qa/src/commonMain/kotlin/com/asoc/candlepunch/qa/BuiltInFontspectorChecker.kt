// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa

import kotlin.coroutines.cancellation.CancellationException

/**
 * Layer one by the checks the app itself carries: Fontspector's Google Fonts profile, linked into the app's own library
 * (native/gf-check). [ready] and [run] are that library's (`FontChecks` in `:compile`, whose words for the answer this reads), handed
 * over because this module knows no native code. [where] names the device in words.
 */
class BuiltInFontspectorChecker(
    private val where: String,
    private val ready: suspend () -> String?,
    private val run: suspend (fileName: String, font: ByteArray) -> String,
) : LayerOneChecker {
    override val name: String = "Fontspector (built in)"

    override suspend fun availability(): LayerOneAvailability =
        ready()?.let { LayerOneAvailability.Unavailable(it) } ?: LayerOneAvailability.Available

    override suspend fun runtime(): LayerOneRuntime? = if (ready() == null) builtInFontspector(where) else null

    override suspend fun check(input: LayerOneInput): LayerOneReport {
        ready()?.let { return unavailableReport(it) }
        val answer =
            try {
                run(input.fileName, input.bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return unavailableReport("Google's checks could not run on this font: ${e.message ?: e.toString()}")
            }
        val after = answer.substringAfter(END, "")
        if (after.startsWith(PROBLEM)) {
            return unavailableReport("Google's checks could not run on this font: ${after.removePrefix(PROBLEM)}")
        }
        val results = GfCheckReport.parse(answer.substringBefore(END), after.lines())
        return if (results.isEmpty()) {
            unavailableReport("Google's checks said nothing about this font.")
        } else {
            LayerOneReport(results, tool = builtInFontspector(where))
        }
    }

    private companion object {
        const val END = '\u0000'
        const val PROBLEM = "error "
    }
}

/** [first] where it can run, else [second]: a computer with Google's own tools uses them, and any other device what the app carries. */
class FirstAvailableChecker(
    private val first: LayerOneChecker,
    private val second: LayerOneChecker,
) : LayerOneChecker {
    override val name: String get() = first.name

    override suspend fun availability(): LayerOneAvailability =
        first.availability().takeIf { it is LayerOneAvailability.Available } ?: second.availability()

    override suspend fun runtime(): LayerOneRuntime? = chosen().runtime()

    override suspend fun check(input: LayerOneInput): LayerOneReport = chosen().check(input)

    private suspend fun chosen(): LayerOneChecker = if (first.availability() is LayerOneAvailability.Available) first else second
}
