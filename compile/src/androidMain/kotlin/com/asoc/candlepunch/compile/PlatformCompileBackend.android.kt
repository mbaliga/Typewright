// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/** One for the app: the library is loaded once, and the pages that build and check share it. */
private val library = NativeFontcLibrary(NO_FONTC_IN_THIS_APP) { System.loadLibrary(FONTC_LIBRARY) }

private val fontc =
    FontcBackend(
        library,
        CompileLocation.OnThisDevice(runtime = "fontc, built into the app"),
    )

/** fontc over JNI: the phone has no Python, and the native parts fontmake needs are not built for Android (docs/DECISIONS.md, D21). */
actual fun platformCompileBackend(): CompileBackend = fontc

actual fun platformFontChecks(): FontChecks? = NativeFontChecks(library)
