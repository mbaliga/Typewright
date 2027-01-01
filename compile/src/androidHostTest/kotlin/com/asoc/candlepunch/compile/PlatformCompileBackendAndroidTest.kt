// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Which compiler Android gets, and what it says when the app was built without the native library, as this JVM is: it is unavailable, it
 * says so in words and it makes no font. With the library in place it is `app-android`'s `FontcDeviceTest`, on an emulator.
 */
class PlatformCompileBackendAndroidTest {
    @Test
    fun theCompilerOnAPhoneIsFontcOnThisDevice() {
        val backend = assertIs<FontcBackend>(platformCompileBackend())
        assertEquals("Compiled on this device by fontc, built into the app. Nothing leaves the device.", backend.location.description)
    }

    @Test
    fun withoutTheLibraryItSaysSoAndPointsToTheDesktopApp() {
        val unavailable = assertIs<BackendAvailability.Unavailable>(runBlocking { platformCompileBackend().availability() })
        assertEquals(
            "This copy of Candlepunch was built without its font compiler, so it cannot make a font here; build in the desktop app.",
            unavailable.reason,
        )
    }
}
