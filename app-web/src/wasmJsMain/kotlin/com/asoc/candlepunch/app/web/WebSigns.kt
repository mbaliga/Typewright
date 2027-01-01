// SPDX-License-Identifier: FSL-1.1-ALv2

@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)

package com.asoc.candlepunch.app.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString
import kotlin.js.Promise

/**
 * Shows [content] once the signs the interface is drawn with (✓ ◐ ● → and the like) can be drawn. In a browser Compose draws text itself and
 * has only its own Roboto, which lacks them, so without this they are empty boxes; `fonts/symbols.ttf` (tools/gen_symbols_font.py) has them.
 * If it cannot be fetched the app opens all the same.
 */
@Composable
internal fun WithSigns(content: @Composable () -> Unit) {
    val resolver = LocalFontFamilyResolver.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(resolver) {
        try {
            val bytes = Base64.decode(fetchBase64("fonts/symbols.ttf").await<JsString>().toString())
            resolver.preload(FontFamily(Font("Candlepunch Signs", bytes)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("The interface's signs could not be loaded: ${e.message}")
        }
        ready = true
        fetchDataAhead()
    }
    if (ready) content()
}

/** The measured faces and the workbook, asked for before a page needs them (page-files.js). */
private fun fetchDataAhead(): Unit =
    js(
        """{
            if (globalThis.candlepunchFiles) globalThis.candlepunchFiles.ahead([
                'candlepunch/corpus/node-economy-latin.json',
                'candlepunch/corpus/style-atlas-latin.json',
                'campaign/workbook-latin.yaml',
            ]);
        }""",
    )

private fun fetchBase64(url: String): Promise<JsString> =
    js(
        """
        fetch(url).then(function (response) {
            if (!response.ok) throw new Error(url + ' answered ' + response.status);
            return response.arrayBuffer();
        }).then(function (buffer) {
            var bytes = new Uint8Array(buffer), text = '';
            for (var i = 0; i < bytes.length; i += 32768) text += String.fromCharCode.apply(null, bytes.subarray(i, i + 32768));
            return btoa(text);
        })
        """,
    )
