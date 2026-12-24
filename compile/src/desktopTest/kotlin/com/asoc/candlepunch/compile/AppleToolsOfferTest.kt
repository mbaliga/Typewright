// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When looking for a Python on a Mac would make macOS offer to install developer tools ([isAppleToolsOffer]). */
class AppleToolsOfferTest {
    private fun offer(
        vararg files: String,
        command: String = "python3",
        os: String = "Mac OS X",
        path: String = "/usr/bin:/bin",
    ) = isAppleToolsOffer(command, os, path) { it in files }

    @Test
    fun aMacWithNoPythonOfItsOwnIsNotAsked() {
        assertTrue(offer("/usr/bin/python3"))
        assertTrue(offer("/usr/bin/python3", "/opt/homebrew/bin/python3"), "Homebrew's is not on this PATH")
    }

    @Test
    fun aMacWithAPythonIs() {
        assertFalse(offer("/usr/bin/python3", "/Library/Developer/CommandLineTools/usr/bin/python3"))
        assertFalse(offer("/usr/bin/python3", "/Applications/Xcode.app"))
        assertFalse(offer("/usr/bin/python3", "/opt/homebrew/bin/python3", path = "/opt/homebrew/bin:/usr/bin"))
        assertFalse(offer("/usr/bin/python3", command = "/opt/venv/bin/python"), "a Python the person named is run")
    }

    @Test
    fun otherSystemsAre() {
        assertFalse(offer("/usr/bin/python3", os = "Linux"))
        assertFalse(offer(os = "Windows 11"))
    }
}
