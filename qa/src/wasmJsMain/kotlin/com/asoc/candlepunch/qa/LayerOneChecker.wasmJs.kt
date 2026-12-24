// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)

package com.asoc.candlepunch.qa

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toJsString

/**
 * Layer one in the browser: Fontspector's Google Fonts profile, built as WebAssembly (native/web-engine) and run in a worker of
 * the page (app-web's `engine/engine-client.js`). The checks that would ask a server are skipped, so the font never leaves the
 * browser. A check that breaks down is reported as skipped, and the others still run.
 */
internal class BrowserFontspectorChecker : LayerOneChecker {
    override val name: String = "Fontspector (in this browser)"

    override suspend fun availability(): LayerOneAvailability =
        if (engineIsHere() && engineHas("check".toJsString()).await<JsBoolean>().toBoolean()) {
            LayerOneAvailability.Available
        } else {
            LayerOneAvailability.Unavailable(REASON)
        }

    override suspend fun runtime(): LayerOneRuntime? =
        if (availability() is LayerOneAvailability.Available) builtInFontspector("in this browser") else null

    override suspend fun check(input: LayerOneInput): LayerOneReport {
        if (availability() !is LayerOneAvailability.Available) return unavailableReport(REASON)
        val answer =
            try {
                engineCheck((input.fileName + "\u0000" + Base64.encode(input.bytes)).toJsString()).await<JsString>().toString()
            } catch (e: CancellationException) {
                engineStop()
                throw e
            } catch (e: Throwable) {
                return unavailableReport("Google's checks could not run on this font: ${e.message ?: e.toString()}")
            }
        val results = GfCheckReport.parse(answer.substringBeforeLast('\u0000'), answer.substringAfterLast('\u0000').lines())
        return if (results.isEmpty()) {
            unavailableReport("Google's checks said nothing about this font.")
        } else {
            LayerOneReport(results, tool = builtInFontspector("in this browser"))
        }
    }

    private companion object {
        const val REASON =
            "This copy of the web app was put online without Google's checks (Fontspector), so layer one cannot run here. " +
                "Layer two, Candlepunch's own checks, runs here."
    }
}

/** False outside the app's own page, as in this module's tests under Node. */
private fun engineIsHere(): Boolean = js("!!globalThis.candlepunchEngine")

private fun engineHas(name: JsString): Promise<JsBoolean> = js("globalThis.candlepunchEngine.has(name)")

private fun engineCheck(packed: JsString): Promise<JsString> = js("globalThis.candlepunchEngine.check(packed)")

private fun engineStop(): Unit = js("{ globalThis.candlepunchEngine.stop('stopped'); }")

private val checker = BrowserFontspectorChecker()

actual fun platformLayerOneChecker(): LayerOneChecker = checker
