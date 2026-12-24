// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.learn

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

/** The page fetches the lesson fonts beside the app (app-web's page-files.js) and Compose draws from their bytes, so they are real here too. */
public actual fun learnFaceFontsAreReal(): Boolean = true

/**
 * The identical call desktop makes (`LearnFaceFonts.desktop.kt`'s own KDoc has the full
 * citation) — `androidx.compose.ui.text.platform.Font(identity, data, weight, style)` is part of
 * Compose Multiplatform's shared Skiko source set (`PlatformFont.skiko.kt`), compiled separately
 * into `ui-text-desktop-1.12.1.jar` *and* `ui-text-wasm-js-1.12.1.klib` — confirmed present in
 * the wasm klib too by inspecting its `package_androidx.compose.ui.text.platform` linkdata
 * directly (the `LoadedFont`/`PlatformFont` symbols, `identity`/`getData` fields, are there) —
 * before writing this file, not assumed from the desktop actual compiling. This function is
 * exercised for real (not just compiled) by
 * `ui/src/wasmJsTest/kotlin/com/asoc/candlepunch/ui/learn/LearnFaceFontsWasmJsBrowserTest.kt`
 * under headless Chrome via `:ui:wasmJsBrowserTest`.
 */
internal actual fun platformLearnFaceFontFamily(
    identity: String,
    bytes: ByteArray,
    weight: FontWeight,
    style: FontStyle,
): FontFamily = FontFamily(Font(identity, bytes, weight, style))
