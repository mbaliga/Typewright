// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.web

import kotlin.test.Test
import kotlin.test.assertEquals

class MainTest {
    @Test
    fun mountsIntoTheElementIndexHtmlDeclares() {
        assertEquals("candlepunch", ROOT_ELEMENT_ID)
    }
}
