// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

/**
 * The two functions of `libtypewright_fontc.so` (native/fontc-jni), which finds them by this object's name and theirs: do not rename
 * either.
 * Call them only after the library is loaded ([FontcLibrary.ready]).
 */
internal object FontcNative {
    /**
     * Compiles the UFO at [source] and writes the font to [output]; answers what [FontcReport.parse] reads. Blocks until the build is
     * over.
     */
    external fun compile(
        source: String,
        output: String,
    ): String?

    /** fontc's version, "2.0.1". */
    external fun version(): String?
}

/** fontc as the backend sees it, so its tests need no native code. */
internal interface FontcLibrary {
    /** Loads the library if it is not loaded yet. Null when it can be used, else why not, in a sentence for the person. Never throws. */
    fun ready(): String?

    fun version(): String?

    fun compile(
        source: String,
        output: String,
    ): String?
}

/**
 * The real library. [load] loads it, or throws an [UnsatisfiedLinkError]; [missing] is the sentence for a build of the app that has none.
 */
internal class NativeFontcLibrary(
    private val missing: String,
    private val load: () -> Unit,
) : FontcLibrary {
    private val problem: String? by lazy {
        try {
            load()
            // Asked at once, so a library that loads but is not this one is found out here and not in the middle of a build.
            FontcNative.version()
            null
        } catch (_: LinkageError) {
            missing
        } catch (_: SecurityException) {
            missing
        }
    }

    override fun ready(): String? = problem

    override fun version(): String? = FontcNative.version()

    override fun compile(
        source: String,
        output: String,
    ): String? = FontcNative.compile(source, output)
}

/** The library's name as [System.loadLibrary] takes it. */
internal const val FONTC_LIBRARY = "typewright_fontc"
