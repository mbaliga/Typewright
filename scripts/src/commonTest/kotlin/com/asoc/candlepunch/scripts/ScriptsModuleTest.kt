// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.scripts

import kotlin.test.Test
import kotlin.test.assertEquals

class ScriptsModuleTest {
    @Test
    fun placeholderNamesItsModule() {
        assertEquals("scripts", ScriptsModule.NAME)
    }
}
