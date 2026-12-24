// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SystemBackTest {
    @Test
    fun theLatestClaimAnswersAndTheOneUnderItAnswersAgainOnceItIsReleased() {
        val back = SystemBack()
        val log = mutableListOf<String>()
        back.claim { log += "capture" }
        val releaseCamera = back.claim { log += "camera" }

        assertTrue(back.dispatch())
        releaseCamera()
        assertTrue(back.dispatch())

        assertEquals(listOf("camera", "capture"), log)
    }

    @Test
    fun aClaimUnderneathCanGoFirst() {
        val back = SystemBack()
        val log = mutableListOf<String>()
        val releaseCapture = back.claim { log += "capture" }
        back.claim { log += "import" }

        releaseCapture()

        assertTrue(back.dispatch())
        assertEquals(listOf("import"), log)
    }

    @Test
    fun nothingClaimedLeavesBackToThePlatform() {
        val back = SystemBack()
        assertFalse(back.isClaimed)
        assertFalse(back.dispatch())
        val release = back.claim {}
        assertTrue(back.isClaimed)
        release()
        release()
        assertFalse(back.isClaimed)
    }
}
