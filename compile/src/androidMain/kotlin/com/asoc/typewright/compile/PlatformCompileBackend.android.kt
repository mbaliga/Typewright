// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

/** One for the app: the library is loaded once, and the pages that build share it. */
private val fontc =
    FontcBackend(
        NativeFontcLibrary(NO_FONTC_IN_THIS_APP) { System.loadLibrary(FONTC_LIBRARY) },
        CompileLocation.OnThisDevice(runtime = "fontc, built into the app"),
    )

/** fontc over JNI: the phone has no Python, and the native parts fontmake needs are not built for Android (docs/DECISIONS.md, D21). */
actual fun platformCompileBackend(): CompileBackend = fontc
