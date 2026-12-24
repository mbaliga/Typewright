// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BuiltInFontspectorCheckerTest {
    private val font = LayerOneInput("Sample-Regular.ttf", byteArrayOf(1))

    private fun checker(
        ready: String? = null,
        answer: String = "",
    ) = BuiltInFontspectorChecker("on this phone", { ready }, { name, _ -> answer.replace("NAME", name) })

    @Test
    fun itsFindingsAreReadAndTheChecksThatBrokeDownAreSaid() {
        val report = runSuspend { checker(answer = "PASS\ta\t\tFirst\t\nFAIL\tb\tcode\tSecond\tNAME is wrong\u0000c\nd").check(font) }
        assertEquals(listOf("a", "b", "c", "d"), report.results.map { it.id })
        assertEquals("Sample-Regular.ttf is wrong", report.results[1].message)
        assertEquals(LayerOneCounts(pass = 1, warn = 0, fail = 1, skip = 2), report.counts)
        assertEquals("Fontspector $BUILT_IN_FONTSPECTOR_VERSION on this phone", report.tool?.description)
    }

    @Test
    fun aLibraryThatIsMissingOrCouldNotRunIsUnavailableWithItsReason() {
        assertIs<LayerOneAvailability.Unavailable>(runSuspend { checker(ready = "no library").availability() })
        assertEquals("no library", runSuspend { checker(ready = "no library").check(font) }.results.single().message)
        val broken = runSuspend { checker(answer = "\u0000error the font could not be read").check(font) }
        assertTrue(broken.isUnavailable)
        assertTrue("the font could not be read" in broken.results.single().message)
    }

    @Test
    fun theFirstCheckerIsUsedWhereItCanRunAndTheAppsOwnElsewhere() {
        val installed = checker(answer = "PASS\tinstalled\t\tT\t\u0000")
        val own = checker(answer = "PASS\town\t\tT\t\u0000")
        val id = { it: LayerOneChecker -> runSuspend { it.check(font) }.results.single().id }
        assertEquals("installed", id(FirstAvailableChecker(installed, own)))
        assertEquals("own", id(FirstAvailableChecker(checker(ready = "not installed"), own)))
    }
}
