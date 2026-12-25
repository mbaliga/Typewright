// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GfCheckReportTest {
    @Test
    fun aCheckWithSeveralFindingsIsOneOutcomeWithTheWorstStatus() {
        val outcomes =
            GfCheckReport.parse(
                "PASS\tuniversal/a\t\tA is there\t\n" +
                    "WARN\tgooglefonts/b\tlow\tB is right\tA little off\n" +
                    "FAIL\tgooglefonts/b\tbad\tB is right\tWrong\\nin two lines\n" +
                    "SKIP\tgooglefonts/c\tnetwork\tC\tNo network\n",
            )
        assertEquals(listOf("universal/a", "googlefonts/b", "googlefonts/c"), outcomes.map { it.id })
        assertEquals(listOf(CheckStatus.PASS, CheckStatus.FAIL, CheckStatus.SKIP), outcomes.map { it.status })
        assertEquals("Wrong\nin two lines\n\nA little off", outcomes[1].message)
        assertEquals("A is there", outcomes[0].message)
        assertNull(outcomes[1].toolStatus)
    }

    @Test
    fun aFatalFindingIsAFailThatKeepsItsOwnWord() {
        val outcome = GfCheckReport.parse("FATAL\tx\t\tX\tIt cannot be used").single()
        assertEquals(CheckStatus.FAIL, outcome.status)
        assertEquals("FATAL", outcome.toolStatus)
    }

    @Test
    fun manyFindingsAreCutShortAndCounted() {
        val lines = (1..20).joinToString("\n") { "FAIL\tcase\tmissing\tCase\tU+$it has no partner" }
        val message = GfCheckReport.parse(lines).single().message
        assertEquals(true, message.endsWith("And 8 more like these."))
    }

    @Test
    fun aCheckThatBrokeDownIsSkippedAndSaysSo() {
        val outcome = GfCheckReport.parse("", listOf("x/y", "")).single()
        assertEquals(CheckStatus.SKIP, outcome.status)
        assertEquals("ERROR", outcome.toolStatus)
    }

    @Test
    fun aLineThatIsNotARecordIsLeftOut() {
        assertEquals(emptyList(), GfCheckReport.parse("nonsense\n\nPASS\tonly three\tfields"))
    }

    @Test
    fun escapesAreReadBack() {
        assertEquals("C:\\x\tand\ny", GfCheckReport.parse("FAIL\ta\t\tT\tC:\\\\x\\tand\\ny").single().message)
    }
}
