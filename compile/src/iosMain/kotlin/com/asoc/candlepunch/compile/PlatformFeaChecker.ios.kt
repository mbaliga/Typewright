// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/** An iPhone or iPad app has no feature-file parser to run (no Python, no child processes), so nothing here is checked. */
actual fun platformFeaChecker(): FeaChecker =
    UnavailableFeaChecker(
        "This device has no feature-file parser yet, so nothing here is checked. " +
            "The desktop app reads the text with the build's own parser.",
    )
