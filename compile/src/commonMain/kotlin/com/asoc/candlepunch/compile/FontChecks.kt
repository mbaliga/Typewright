// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/**
 * Google Fonts' own checks (Fontspector's profile, native/gf-check), which the app's own library carries beside fontc, so that a phone, a
 * tablet or a computer with nothing installed can run them. It is here because the library is; what the answer means is read in `:qa`.
 */
interface FontChecks {
    /** Loads the library if it is not loaded yet. Null when the checks can run, else why not, in a sentence for the person. Never throws. */
    suspend fun ready(): String?

    /**
     * Every finding on [font], which the checks know by [fileName] (the profile reads the style from it): one line for each, then `\u0000`,
     * then the ids of the checks that broke down. `\u0000error ` and a sentence when they could not run. Cancelling stops them after the
     * check they are on. Nothing leaves the device: the checks that would ask a server are skipped.
     */
    suspend fun run(
        fileName: String,
        font: ByteArray,
    ): String
}

/** The checks of the library this app was built with; null where the platform has another way to run them (the browser). */
expect fun platformFontChecks(): FontChecks?

/** What a copy of the app says whose library has the compiler and not the checks. */
internal const val NO_CHECKS_IN_THIS_APP = "This copy of Candlepunch was built without Google's checks."
