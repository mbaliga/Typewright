// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.crash

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashReportTest {
    @Test
    fun theReportNamesTheBuildTheThreadAndTheKindOfErrorAndNothingTheErrorSaid() {
        val report =
            buildCrashReport(IllegalStateException("glyph 'n' in My Secret Font.ufo"), "main", "0.0.1", "Android 14", "2026-11-03 10:00")
        assertTrue("Version: 0.0.1" in report)
        assertTrue("Platform: Android 14" in report)
        assertTrue("Thread: main" in report)
        assertTrue("IllegalStateException" in report)
        assertFalse(
            "glyph" in report || "Secret" in report,
            "the policy promises no glyphs, file names, paths or project contents: $report",
        )
        assertTrue("Left out" in report, "and the report says that something is left out")
    }

    @Test
    fun aCauseIsNamedByItsKindAndNoneOfItsWordsAreKept() {
        val inner = IllegalArgumentException("Invalid project path fonts/Marigold.ufo\nglyphs/n.glif: no\n  at home")
        val report = buildCrashReport(RuntimeException("outer Marigold", inner), "t", "v", "p", "w")
        assertTrue(
            "RuntimeException" in report && "IllegalArgumentException" in report,
            "the root cause appears, not only the wrapper: $report",
        )
        assertFalse("Marigold" in report || "glif" in report || "outer" in report, report)
    }
}
