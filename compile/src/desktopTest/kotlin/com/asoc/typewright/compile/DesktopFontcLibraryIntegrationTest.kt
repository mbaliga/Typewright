// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

import java.io.File

/**
 * The compiler the desktop app brings itself, on this computer, from the library `TYPEWRIGHT_FONTC_LIBRARY` names. Its own task,
 * `fontcIntegrationTest` (build.gradle.kts), because `desktopTest` runs where nothing has built the library.
 */
class DesktopFontcLibraryIntegrationTest : RealFontcContract() {
    override val backend: CompileBackend = desktopFontcBackend()

    override fun leftBehind(): List<String> =
        File(System.getProperty("java.io.tmpdir")).list().orEmpty().filter { it.startsWith("typewright-build-") }
}
