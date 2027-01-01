// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import java.io.File
import java.nio.charset.Charset

// What a build on a Java file system needs, whichever compiler it runs: the temporary folder and its file names.

/** Writes [files] under [root], refusing any path that would land outside it. */
internal fun writeFiles(
    root: File,
    files: Map<String, ByteArray>,
) {
    root.mkdirs()
    val base = root.canonicalFile
    for ((path, bytes) in files) {
        val target = File(base, path).canonicalFile
        require(target.path.startsWith(base.path + File.separator)) { "\"$path\" is outside the UFO" }
        target.parentFile.mkdirs()
        target.writeBytes(bytes)
    }
}

/** Whether this Java's file-name encoding can write [path], which it cannot when it is ASCII and the path is not. */
internal fun canNameFile(path: String): Boolean {
    val encoding = System.getProperty("sun.jnu.encoding") ?: return isPlainAscii(path)
    return runCatching { Charset.forName(encoding).newEncoder().canEncode(path) }.getOrDefault(isPlainAscii(path))
}

/** Removes the build folder, trying again briefly: a compiler that was just stopped may still be closing a file inside it. */
internal fun removeBuildFolder(work: File) {
    repeat(REMOVE_ATTEMPTS) {
        if (work.deleteRecursively() || !work.exists()) return
        Thread.sleep(REMOVE_RETRY_MILLIS)
    }
}

private const val REMOVE_ATTEMPTS = 10
private const val REMOVE_RETRY_MILLIS = 100L
