// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

import com.asoc.typewright.compile.native.typewright_fontc_check
import com.asoc.typewright.compile.native.typewright_fontc_compile
import com.asoc.typewright.compile.native.typewright_fontc_free
import com.asoc.typewright.compile.native.typewright_fontc_stop_checking
import com.asoc.typewright.compile.native.typewright_fontc_version
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import kotlin.test.BeforeTest

/**
 * The compiler the iPhone and iPad app uses, on an iOS simulator. The app itself hands the same functions over from Swift. Needs
 * `TYPEWRIGHT_FONTC_IOS` (build.gradle.kts).
 */
@OptIn(ExperimentalForeignApi::class)
class FontcOnIosTest : RealFontcContract() {
    override val backend: CompileBackend get() = platformCompileBackend()

    @BeforeTest
    fun connect() {
        IosFontc.connect(
            version = { taken(typewright_fontc_version()) },
            compile = { source, output -> taken(typewright_fontc_compile(source, output)) },
            check = { font, name -> taken(typewright_fontc_check(font, name)) },
            stopChecking = { typewright_fontc_stop_checking() },
        )
    }

    private fun taken(text: CPointer<ByteVar>?): String? = text?.toKString().also { typewright_fontc_free(text) }

    override fun leftBehind(): List<String> =
        NSFileManager.defaultManager
            .contentsOfDirectoryAtPath(NSTemporaryDirectory(), error = null)
            .orEmpty()
            .mapNotNull { it as? String }
            .filter { it.startsWith("typewright-build-") }
}
