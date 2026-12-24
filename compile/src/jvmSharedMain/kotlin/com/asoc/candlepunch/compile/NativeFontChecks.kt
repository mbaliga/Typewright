// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread

/** [FontChecks] over JNI, on the phone and on a computer: the same library [library] compiles with. */
internal class NativeFontChecks(
    private val library: NativeFontcLibrary,
) : FontChecks {
    override suspend fun ready(): String? = withContext(Dispatchers.IO) { library.ready() }

    override suspend fun run(
        fileName: String,
        font: ByteArray,
    ): String =
        suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation {
                try {
                    FontcNative.stopChecking()
                } catch (_: LinkageError) {
                    // A library without the checks has nothing running to stop.
                }
            }
            // A thread of its own, as deep as a program's first one: some checks go a long way down into a font's tables.
            thread(isDaemon = true, name = "candlepunch-checks") { waiting.resumeWith(runCatching { check(fileName, font) }) }
        }

    private fun check(
        fileName: String,
        font: ByteArray,
    ): String {
        val file = Files.createTempFile("candlepunch-check-", ".ttf").toFile()
        return try {
            file.writeBytes(font)
            FontcNative.check(file.absolutePath, File(fileName).name) ?: "\u0000error the checks gave no answer"
        } catch (_: LinkageError) {
            "\u0000error $NO_CHECKS_IN_THIS_APP"
        } finally {
            file.delete()
        }
    }
}
