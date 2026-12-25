// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class MainTest {
    @Test
    fun windowIsTitledCandlepunch() {
        assertEquals("Candlepunch", APP_TITLE)
    }
}
