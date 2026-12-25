// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread

/** [FontcBackend] on a Java file system: the phone and a computer. */
internal fun FontcBackend(
    library: FontcLibrary,
    location: CompileLocation,
    timeoutMillis: Long = FONTC_TIMEOUT_MILLIS,
): FontcBackend = FontcBackend(library, location, JvmFontcRunner, Dispatchers.IO, timeoutMillis)

/** [FontcRunner] over `java.io` and a Java thread. */
internal object JvmFontcRunner : FontcRunner {
    override suspend fun run(
        library: FontcLibrary,
        copy: BuildCopy,
    ): FontcRun =
        suspendCancellableCoroutine { waiting ->
            thread(isDaemon = true, name = "candlepunch-fontc") {
                val result =
                    runCatching {
                        val work = Files.createTempDirectory("candlepunch-build-").toFile()
                        try {
                            check(canNameFile(work.path)) { "the file-name encoding here cannot hold the temporary folder ${work.path}" }
                            val folder = File(work, "source")
                            writeFiles(folder, copy.files)
                            val source = File(folder, copy.entry)
                            val out = File(work, "out/$BUILD_FONT_NAME").also { it.parentFile.mkdirs() }
                            val report = FontcReport.parse(library.compile(source.absolutePath, out.absolutePath))
                            FontcRun(report, if (out.isFile) out.readBytes() else null)
                        } finally {
                            removeBuildFolder(work)
                        }
                    }
                waiting.resumeWith(result)
            }
        }
}
