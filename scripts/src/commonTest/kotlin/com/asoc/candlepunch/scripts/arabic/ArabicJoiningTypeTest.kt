// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.scripts.arabic

import kotlin.test.Test
import kotlin.test.assertEquals

class ArabicJoiningTypeTest {
    @Test
    fun hasExactlyTheThreeRealJoiningTypesThisScriptsLettersUse() {
        assertEquals(
            listOf(ArabicJoiningType.DUAL_JOINING, ArabicJoiningType.RIGHT_JOINING, ArabicJoiningType.NON_JOINING),
            ArabicJoiningType.entries,
        )
    }
}
