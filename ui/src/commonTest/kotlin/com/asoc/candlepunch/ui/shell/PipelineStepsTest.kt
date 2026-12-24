// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.StationStatus
import kotlin.test.Test
import kotlin.test.assertEquals

/** Home's pipeline line says where each step stands, from the statuses the deck draws. */
class PipelineStepsTest {
    @Test
    fun aNewProjectHasNothingCapturedOrMeasured() {
        assertEquals(
            listOf("Capture · not started", "Trace · not measured", "Check · not measured"),
            pipelineSteps(economy = null, statusOf = { null }),
        )
    }

    @Test
    fun theStepsFollowTheDecksStatuses() {
        val toCome = pipelineSteps(null) { if (it == DeckSection.CAPTURE || it == DeckSection.CHECK) StationStatus.TO_REFIT else null }
        assertEquals("Capture · sheets to come", toCome.first())
        assertEquals("Check · has fails", toCome.last())
        val done = pipelineSteps(null) { StationStatus.DONE }
        assertEquals("Capture · captured", done.first())
        assertEquals("Check · no fails", done.last())
    }
}
