// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.report

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Every finding can be read without knowing how fonts are made: the plain words exist for each check and verdict, and hold no term of the trade. */
class PlainWordsTest {
    private val clean = ReportFixtures.report()

    @Test
    fun everyCheckHasPlainWordsForTroubleAndForNone() {
        assertEquals(ReviewOrder.ALL.toSet(), clean.items.map { it.id }.toSet())
        for (item in clean.items) {
            for (severity in listOf(Severity.FAIL, Severity.WARN)) {
                val words = item.copy(severity = severity).plain
                assertNotEquals(item.title, words.title, "${item.id} has no plain words for $severity")
                assertNotNull(words.advice, "${item.id} does not say what to do")
            }
            val fine = item.copy(severity = Severity.PASS).plain
            assertNotEquals(item.title, fine.title, "${item.id} has no plain words for a pass")
            assertNull(fine.advice, "what is fine needs no advice")
        }
    }

    @Test
    fun thePlainWordsHoldNoTermOfTheTrade() {
        for (item in clean.items) {
            for (severity in listOf(Severity.FAIL, Severity.WARN, Severity.PASS)) {
                val words = item.copy(severity = severity).plain
                val text = "${words.title} ${words.advice.orEmpty()}".lowercase()
                for (term in TERMS) assertFalse(term in text, "\"$term\" in the plain words of ${item.id}: $text")
            }
        }
    }

    @Test
    fun whatCouldNotBeCheckedSaysWhy() {
        val item = assertNotNull(ReportFixtures.report(corpus = null).items.firstOrNull { it.severity == Severity.NOT_MEASURED })
        assertEquals(item.summary, item.plain.advice)
        assertEquals("The number of points: could not be checked yet", item.plain.title)
    }

    private companion object {
        val TERMS =
            listOf(
                "node",
                "anchor",
                "extrema",
                "extreme",
                "collinear",
                "segment",
                "polygon",
                "overshoot",
                "glyph",
                "metric",
                "hhea",
                "typo ",
                "fsselection",
                "ufo",
                "heuristic",
                "outlier",
                "quadratic",
                "cubic",
                "off-curve",
                "on-curve",
                "binary",
                "master",
                "radian",
                "contour",
                "composite",
            )
    }
}
