// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.StationStatus
import kotlin.test.Test
import kotlin.test.assertEquals

/** The overview's plain words: where each step stands, from the statuses the navbar draws, and when a task is done. */
class OverviewWordsTest {
    @Test
    fun aNewProjectHasNothingCapturedOrChecked() {
        assertEquals(
            listOf("nothing captured yet", "nothing to go by yet", "not run yet"),
            standing(economy = null, statusOf = { null }).map { it.second },
        )
    }

    @Test
    fun theStepsFollowTheNavbarsStatuses() {
        val toCome = standing(null) { if (it == DeckSection.CAPTURE || it == DeckSection.CHECK) StationStatus.TO_REFIT else null }
        assertEquals(DeckSection.CAPTURE to "more sheets to photograph", toCome.first())
        assertEquals(DeckSection.CHECK to "problems to put right", toCome.last())
        val done = standing(null) { StationStatus.DONE }
        assertEquals("every sheet is in", done.first().second)
        assertEquals("no problems found", done.last().second)
    }

    @Test
    fun aTaskSaysWhenItIsDone() {
        assertEquals("Done when you say it is", doneWhen("yours to judge"))
        assertEquals("What decides it: clean outlines", doneWhen("clean outlines"))
    }

    @Test
    fun oneIsNotMany() {
        assertEquals("1 point", counted(1, "point"))
        assertEquals("68,941 points", counted(68941, "point"))
    }
}
