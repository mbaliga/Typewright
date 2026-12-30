// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)

package com.asoc.candlepunch.compile

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.await
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toJsString

/**
 * fontc in the browser: the same compiler the phone has, built as WebAssembly (native/web-engine) and run in a worker of the
 * page (app-web's `engine/engine-client.js`), so drawing never waits for it and the project never leaves the browser.
 * Everything around it, the prepared outlines and the Google Fonts fix-ups included, is [FontcBackend]'s.
 *
 * A build that is cancelled ends the worker, which stops fontc at once.
 */
internal class BrowserFontcBackend : CompileBackend {
    private var here: Boolean? = null

    private val library =
        object : FontcLibrary {
            override fun ready(): String? = if (here == true) null else NO_FONTC_IN_THIS_PAGE

            override fun version(): String = BROWSER_FONTC_VERSION

            override fun compile(
                source: String,
                output: String,
            ): String? = null
        }

    private val fontc =
        FontcBackend(
            library,
            CompileLocation.OnThisDevice(runtime = "fontc, in this browser"),
            runner = FontcRunner { _, copy -> runInWorker(copy.files) },
            background = Dispatchers.Default,
        )

    override val name: String get() = fontc.name

    override val location: CompileLocation get() = fontc.location

    override suspend fun compilerName(format: OutputFormat): String {
        look()
        return fontc.compilerName()
    }

    override suspend fun availability(): BackendAvailability {
        look()
        return fontc.availability()
    }

    override suspend fun compile(
        request: CompileRequest,
        onLog: (CompileLogLine) -> Unit,
    ): CompileResult {
        look()
        return fontc.compile(request, onLog)
    }

    private suspend fun look() {
        if (here != true) here = engineIsHere() && engineHas("compile".toJsString()).await<JsBoolean>().toBoolean()
    }
}

private suspend fun runInWorker(files: Map<String, ByteArray>): FontcRun {
    val packed = files.entries.joinToString("\u0000") { (path, bytes) -> path + "\u0000" + Base64.encode(bytes) }
    val answer =
        try {
            engineCompile(packed.toJsString()).await<JsString>().toString()
        } catch (e: CancellationException) {
            engineStop()
            throw e
        }
    val font = answer.substringAfterLast('\u0000')
    return FontcRun(
        FontcReport.parse(answer.substringBeforeLast('\u0000')),
        if (font.isEmpty()) null else Base64.decode(font),
    )
}

/** False outside the app's own page, as in this module's tests under Node. */
private fun engineIsHere(): Boolean = js("!!globalThis.candlepunchEngine")

private fun engineHas(name: JsString): Promise<JsBoolean> = js("globalThis.candlepunchEngine.has(name)")

private fun engineCompile(packed: JsString): Promise<JsString> = js("globalThis.candlepunchEngine.compile(packed)")

private fun engineStop(): Unit = js("{ globalThis.candlepunchEngine.stop('stopped'); }")

/** The version native/fontc-jni pins; tools/web_engine_test.mjs checks that the module agrees. */
internal const val BROWSER_FONTC_VERSION = "2.0.1"

/** What the browser says when the site was put up without its compiler (native/web-engine/build.sh). */
internal const val NO_FONTC_IN_THIS_PAGE =
    "This copy of the web app was put online without its font compiler, so it cannot make a font here."

private val fontc = BrowserFontcBackend()

actual fun platformCompileBackend(): CompileBackend = fontc
