// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.engine.trace

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineTraceModuleTest {
    @Test
    fun placeholderNamesItsModule() {
        assertEquals("engine-trace", EngineTraceModule.NAME)
    }
}
