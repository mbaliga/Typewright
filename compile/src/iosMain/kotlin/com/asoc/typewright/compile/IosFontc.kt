// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSThread
import platform.Foundation.NSUUID
import platform.Foundation.dataWithContentsOfFile
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.memcpy
import kotlin.concurrent.Volatile

/**
 * fontc on an iPhone or iPad. It is a static library with three C functions (native/fontc-jni, `include/typewright_fontc.h`) that Xcode
 * links into the app, not into this framework, so the app's Swift shell hands its two calls over with [connect] before the first screen.
 */
object IosFontc {
    private class Calls(
        val version: () -> String?,
        val compile: (source: String, output: String) -> String?,
    )

    @Volatile
    private var calls: Calls? = null

    /** [version] answers fontc's own version; [compile] builds the UFO at `source` into `output` and answers what [FontcReport.parse] reads. */
    fun connect(
        version: () -> String?,
        compile: (source: String, output: String) -> String?,
    ) {
        calls = Calls(version, compile)
    }

    internal val library: FontcLibrary =
        object : FontcLibrary {
            override fun ready(): String? = if (calls == null) NO_FONTC_IN_THIS_APP else null

            override fun version(): String? = calls?.version?.invoke()

            override fun compile(
                source: String,
                output: String,
            ): String? = calls?.compile?.invoke(source, output)
        }
}

private val fontc =
    FontcBackend(
        IosFontc.library,
        CompileLocation.OnThisDevice(runtime = "fontc, built into the app"),
        IosFontcRunner,
        Dispatchers.Default,
    )

/** fontc, linked into the app: an iPhone or iPad has no Python and starts no other program. */
actual fun platformCompileBackend(): CompileBackend = fontc

/** [FontcRunner] over the app's own temporary folder and a thread of its own. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal object IosFontcRunner : FontcRunner {
    override suspend fun run(
        library: FontcLibrary,
        files: Map<String, ByteArray>,
    ): FontcRun =
        suspendCancellableCoroutine { waiting ->
            val thread = NSThread { waiting.resumeWith(runCatching { build(library, files) }) }
            thread.name = "typewright-fontc"
            thread.stackSize = STACK_BYTES
            thread.start()
        }

    private fun build(
        library: FontcLibrary,
        files: Map<String, ByteArray>,
    ): FontcRun {
        val manager = NSFileManager.defaultManager
        val work = "${NSTemporaryDirectory().trimEnd('/')}/typewright-build-${NSUUID().UUIDString}"
        try {
            val ufo = "$work/source/$BUILD_UFO_NAME"
            for ((path, bytes) in files) {
                require(path.split('/').none { it.isEmpty() || it == "." || it == ".." }) { "\"$path\" is outside the UFO" }
                makeFolder(manager, "$ufo/$path".substringBeforeLast('/'))
                write("$ufo/$path", bytes)
            }
            makeFolder(manager, "$work/out")
            val out = "$work/out/$BUILD_FONT_NAME"
            val report = FontcReport.parse(library.compile(ufo, out))
            return FontcRun(report, read(out))
        } finally {
            manager.removeItemAtPath(work, error = null)
        }
    }

    private fun makeFolder(
        manager: NSFileManager,
        path: String,
    ) {
        check(manager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)) {
            "the build's temporary folder could not be made"
        }
    }

    private fun write(
        path: String,
        bytes: ByteArray,
    ) {
        val file = checkNotNull(fopen(path, "wb")) { "a file of the build's copy could not be written" }
        val written =
            if (bytes.isEmpty()) 0UL else bytes.usePinned { fwrite(it.addressOf(0), 1UL, bytes.size.toULong(), file) }
        check(fclose(file) == 0 && written == bytes.size.toULong()) { "a file of the build's copy could not be written" }
    }

    private fun read(path: String): ByteArray? {
        val data = NSData.dataWithContentsOfFile(path) ?: return null
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return bytes
    }

    /** What Rust gives a program's main thread; a thread started by the system gets half a megabyte. */
    private const val STACK_BYTES = 8UL * 1024UL * 1024UL
}
