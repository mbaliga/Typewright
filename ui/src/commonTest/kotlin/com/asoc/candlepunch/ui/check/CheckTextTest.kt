// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.check

import com.asoc.candlepunch.qa.CheckOutcome
import com.asoc.candlepunch.qa.CheckStatus
import com.asoc.candlepunch.qa.LayerOneReport
import com.asoc.candlepunch.qa.LayerOneRuntime
import com.asoc.candlepunch.qa.report.EconomySort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CheckTextTest {
    private val fontbakery = LayerOneRuntime("Fontbakery", "0.12.10", "on this computer")

    @Test
    fun theTitleNamesTheFont() {
        assertEquals("Check · Hyle Deco Regular", CheckText.title("Hyle Deco Regular"))
    }

    @Test
    fun beforeAnythingIsKnownOnlyLayerTwoIsPromised() {
        assertEquals("Candlepunch's own checks", CheckText.runtimeLine(CheckRunState()))
    }

    @Test
    fun aComputerNamesTheToolAndItsVersion() {
        val state = CheckRunState(layerOne = LayerOneState.NotRun, runtime = fontbakery, probed = true)
        assertEquals("Candlepunch's own checks, and Google Fonts' with Fontbakery 0.12.10 on this computer", CheckText.runtimeLine(state))
    }

    @Test
    fun aPhoneOrABrowserSaysLayerOneNeedsTheDesktopApp() {
        val reason = "Google Fonts' checks need the desktop app: Fontbakery and Fontspector run on a computer."
        val state = CheckRunState(layerOne = LayerOneState.Unavailable(reason), probed = true)
        assertEquals("Candlepunch's own checks · Google Fonts' checks need the desktop app", CheckText.runtimeLine(state))
    }

    @Test
    fun aComputerWithoutTheToolsSaysSoWithoutClaimingTheyAreThere() {
        val reason = "Google Fonts' checks did not run: Fontbakery is not installed."
        val state = CheckRunState(layerOne = LayerOneState.Unavailable(reason), probed = true)
        assertEquals("Candlepunch's own checks · Google Fonts' checks are not available on this computer", CheckText.runtimeLine(state))
    }

    @Test
    fun theEconomySubtitleSaysHowManyFacesAndTheOrder() {
        assertEquals("Your letters against 30 fonts · worst first", CheckText.economySubtitle(30, EconomySort.WORST_FIRST, false))
        assertEquals("Your letters against 8 fonts · a–z", CheckText.economySubtitle(8, EconomySort.ALPHABETICAL, false))
        assertEquals(
            "Your letters against 30 fonts · worst first · style read from your letters, our own estimate",
            CheckText.economySubtitle(30, EconomySort.WORST_FIRST, true),
        )
    }

    @Test
    fun elapsedTimeIsMinutesAndSeconds() {
        assertEquals("00:08", CheckText.elapsed(8))
        assertEquals("01:05", CheckText.elapsed(65))
        assertEquals("00:00", CheckText.elapsed(-3))
        assertEquals("under 1 s", CheckText.duration(0))
        assertEquals("6 s", CheckText.duration(6))
    }

    @Test
    fun aFailureHeadingReadsAsASentenceForEachStage() {
        val compiling = CheckText.failureHeading(LayerOneStage.COMPILE)
        assertEquals("Google Fonts' checks stopped while compiling the project with fontmake", compiling)
        assertEquals("Google Fonts' checks stopped while checking the compiled binary", CheckText.failureHeading(LayerOneStage.CHECK))
        // The old heading put a command after "was": "while it was compile the project with fontmake".
        for (stage in LayerOneStage.entries) assertFalse("while it was" in CheckText.failureHeading(stage))
    }

    @Test
    fun aLayerTwoStopNamesTheCauseAndEndsInOnePeriod() {
        assertEquals("Check stopped: the contour of T has no points.", CheckText.layerTwoStopped("the contour of T has no points"))
        assertEquals("Check stopped: boom.", CheckText.layerTwoStopped("boom."))
        assertTrue("Nothing in your project was changed" in CheckText.LAYER_TWO_STOPPED_ADVICE)
    }

    @Test
    fun theRuntimeLineNamesTheToolThatMadeTheReportNotTheOneLookedForFirst() {
        val spector = LayerOneRuntime("Fontspector", "1.0.0", "on this computer")
        val report = LayerOneReport(listOf(CheckOutcome("a", CheckStatus.PASS, "ok")), tool = fontbakery)
        // Fontspector was found first, its report could not be read, and Fontbakery's was used: the page says Fontbakery.
        val state = CheckRunState(layerOne = LayerOneState.Done(report, Any()), runtime = spector, probed = true)
        assertEquals("Candlepunch's own checks, and Google Fonts' with Fontbakery 0.12.10 on this computer", CheckText.runtimeLine(state))
    }
}
