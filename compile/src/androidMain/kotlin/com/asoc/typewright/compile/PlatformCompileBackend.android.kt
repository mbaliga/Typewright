// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

/** What the phone says when the app was built without its compiler (native/fontc-jni/build.sh), which no released app is. */
internal const val NO_FONTC_ON_THIS_PHONE =
    "This copy of Typewright was built without its font compiler, so it cannot make a font here; build in the desktop app."

/** One for the app: the library is loaded once, and the pages that build share it. */
private val fontc =
    FontcBackend(
        NativeFontcLibrary(NO_FONTC_ON_THIS_PHONE) { System.loadLibrary(FONTC_LIBRARY) },
        CompileLocation.OnThisDevice(runtime = "fontc, built into the app"),
    )

/** fontc over JNI: the phone has no Python, and the native parts fontmake needs are not built for Android (docs/DECISIONS.md, D21). */
actual fun platformCompileBackend(): CompileBackend = fontc
