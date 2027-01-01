// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui

import com.asoc.candlepunch.brief.Door
import com.asoc.candlepunch.ui.deck.DeckPlace
import com.asoc.candlepunch.ui.deck.DeckSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Portable (desktop + wasmJs/browser) unit tests for [CandlepunchApp]'s own minimal entry-point
 * state, [CandlepunchAppNavState]. A plain class holding two Compose `mutableStateOf` fields,
 * exactly like [com.asoc.candlepunch.ui.puck.PuckUiState] and [com.asoc.candlepunch.ui.learn.
 * LearnScreenUiState] -- constructible and readable directly, no Compose test rule or simulated
 * pointer event needed. Asserting on [CandlepunchAppNavState.openLearn]/[CandlepunchAppNavState.
 * closeLearn]/[CandlepunchAppNavState.openWorkbook]/[CandlepunchAppNavState.closeWorkbook] here is a
 * real test of the exact mechanism each entry button and each screen's own back button call, not a
 * stand-in for it.
 */
class CandlepunchAppNavStateTest {
    @Test
    fun startsClosedByDefault() {
        val state = CandlepunchAppNavState()
        assertFalse(state.showLearn)
        assertFalse(state.showWorkbook)
    }

    @Test
    fun canStartOpenWhenAskedTo() {
        assertTrue(CandlepunchAppNavState(initialShowLearn = true).showLearn)
        assertTrue(CandlepunchAppNavState(initialShowWorkbook = true).showWorkbook)
    }

    @Test
    fun openLearnSetsShowLearnTrue() {
        val state = CandlepunchAppNavState()
        state.openLearn()
        assertTrue(state.showLearn)
    }

    @Test
    fun closeLearnSetsShowLearnFalse() {
        val state = CandlepunchAppNavState(initialShowLearn = true)
        state.closeLearn()
        assertFalse(state.showLearn)
    }

    @Test
    fun openThenCloseRoundTrips() {
        val state = CandlepunchAppNavState()
        state.openLearn()
        assertTrue(state.showLearn)
        state.closeLearn()
        assertFalse(state.showLearn)
    }

    @Test
    fun openLearnIsIdempotent() {
        val state = CandlepunchAppNavState(initialShowLearn = true)
        state.openLearn()
        assertTrue(state.showLearn)
    }

    @Test
    fun openWorkbookSetsShowWorkbookTrue() {
        val state = CandlepunchAppNavState()
        state.openWorkbook()
        assertTrue(state.showWorkbook)
    }

    @Test
    fun closeWorkbookSetsShowWorkbookFalse() {
        val state = CandlepunchAppNavState(initialShowWorkbook = true)
        state.closeWorkbook()
        assertFalse(state.showWorkbook)
    }

    @Test
    fun openWorkbookClosesLearnAndOpenLearnClosesWorkbook() {
        val state = CandlepunchAppNavState(initialShowLearn = true)
        state.openWorkbook()
        assertTrue(state.showWorkbook)
        assertFalse(state.showLearn, "opening the workbook must close Learn -- both are full-screen overlays")

        state.openLearn()
        assertTrue(state.showLearn)
        assertFalse(state.showWorkbook, "opening Learn must close the workbook -- both are full-screen overlays")
    }

    @Test
    fun backFromASectionGoesUpToHome() {
        val state = CandlepunchAppNavState(initialShowLearn = true)
        state.closeWorkbook()
        assertEquals(DeckSection.HOME, state.section, "Back goes up one level: a section to Home")
        assertFalse(state.showLearn)
    }

    @Test
    fun theAppStartsOnHome() {
        assertEquals(DeckSection.HOME, CandlepunchAppNavState().section)
    }

    @Test
    fun anySectionIsReachableFromAnyOtherAndLeavesTheBriefAndTheWords() {
        val state = CandlepunchAppNavState()
        state.openBrief()
        state.toggleWords()
        for (target in DeckSection.entries) {
            state.goToSection(target)
            assertEquals(target, state.section)
            assertFalse(state.showBrief)
            assertFalse(state.wordsShown)
        }
    }

    @Test
    fun aPlaceComesBackToTheRoomItWasLeftOnAndPressedAgainGoesToItsFirst() {
        val state = CandlepunchAppNavState()
        state.goToPlace(DeckPlace.FINISH)
        assertEquals(DeckSection.CHECK, state.section)
        state.goToSection(DeckSection.SHIP)
        state.goToPlace(DeckPlace.DRAW)
        state.goToPlace(DeckPlace.FINISH)
        assertEquals(DeckSection.SHIP, state.section, "where the work was")
        state.goToPlace(DeckPlace.FINISH)
        assertEquals(DeckSection.CHECK, state.section, "pressed while open, the place starts over")
    }

    @Test
    fun aPlaceUncoversItsRoomWhenSomethingLiesOverIt() {
        val state = CandlepunchAppNavState(initialSection = DeckSection.SHIP)
        state.toggleWords()
        state.goToPlace(DeckPlace.FINISH)
        assertEquals(DeckSection.SHIP, state.section)
        assertFalse(state.wordsShown)
        state.openSettings()
        state.goToPlace(DeckPlace.FINISH)
        assertEquals(DeckSection.SHIP, state.section)
        assertEquals(null, state.overlay)
    }

    @Test
    fun theWordsAreLeftForThePageTheyWereOpenedOver() {
        val state = CandlepunchAppNavState(initialSection = DeckSection.TRACE)
        state.toggleWords()
        assertTrue(state.wordsShown)
        assertEquals(DeckSection.TRACE, state.section)
        state.toggleWords()
        assertFalse(state.wordsShown)
        assertEquals(DeckSection.TRACE, state.section)
    }

    @Test
    fun theBriefSitsUnderTheSectionItWasOpenedFrom() {
        val state = CandlepunchAppNavState()
        state.openBrief(com.asoc.candlepunch.brief.Door.REFERENCES, DeckSection.WORKBOOK)
        assertEquals(DeckSection.WORKBOOK, state.section)
        assertEquals(DeckSection.WORKBOOK, state.briefFrom)
        assertTrue(state.showBrief)
        state.closeBrief()
        assertEquals(DeckSection.WORKBOOK, state.section, "closing the Brief returns to the section it was opened from")
    }

    @Test
    fun theRouterSurvivesTheProcessBeingRecreated() {
        val state = CandlepunchAppNavState()
        state.openBrief(null, DeckSection.WORKBOOK)
        val restored = CandlepunchAppNavState.restore(state.save())
        assertEquals(DeckSection.WORKBOOK, restored?.section)
        assertTrue(restored?.showBrief == true)
        assertEquals(DeckSection.WORKBOOK, restored?.briefFrom)
    }

    @Test
    fun openBriefClosesTheOtherTwoAndTheyCloseIt() {
        val state = CandlepunchAppNavState(initialShowLearn = true)
        state.openBrief()
        assertTrue(state.showBrief)
        assertFalse(state.showLearn, "opening the brief must close Learn -- all three are full-screen overlays")

        state.openWorkbook()
        assertFalse(state.showBrief, "opening the workbook must close the brief")
        state.openBrief()
        assertFalse(state.showWorkbook, "opening the brief must close the workbook")

        state.closeBrief()
        assertFalse(state.showBrief)
    }

    @Test
    fun canStartOnTheBrief() {
        assertTrue(CandlepunchAppNavState(initialShowBrief = true).showBrief)
        assertFalse(CandlepunchAppNavState().showBrief)
    }

    @Test
    fun openBriefWithNoDoorLeavesNothingPending() {
        val state = CandlepunchAppNavState()
        state.openBrief()
        assertTrue(state.showBrief)
        assertNull(state.pendingBriefDoor)
    }

    @Test
    fun openBriefWithADoorRemembersItUntilConsumed() {
        val state = CandlepunchAppNavState()
        state.openBrief(Door.REFERENCES)
        assertTrue(state.showBrief)
        assertEquals(Door.REFERENCES, state.pendingBriefDoor)
    }

    @Test
    fun projectsIsTheRootAndAnySectionLeavesIt() {
        val state = CandlepunchAppNavState()
        state.openProjects()
        assertTrue(state.showProjects)
        state.goToSection(DeckSection.HOME)
        assertFalse(state.showProjects)
    }

    @Test
    fun settingsAboutAndTheEditorStackAndBackUnwindsThem() {
        val state = CandlepunchAppNavState()
        state.openSettings()
        state.openThemeEditor(com.asoc.candlepunch.ui.theme.Themes.PAPER)
        assertEquals(AppOverlay.THEME_EDITOR, state.overlay)
        state.closeOverlay()
        assertEquals(AppOverlay.SETTINGS, state.overlay)
        state.openAbout()
        state.closeOverlay()
        assertEquals(AppOverlay.SETTINGS, state.overlay)
        state.closeOverlay()
        assertEquals(null, state.overlay)
        assertEquals(DeckSection.HOME, state.section, "the section underneath was never left")
    }

    @Test
    fun leavingForASectionDropsAnyOverlay() {
        val state = CandlepunchAppNavState()
        state.openSettings()
        state.goToSection(DeckSection.LEARN)
        assertEquals(null, state.overlay)
    }

    @Test
    fun aNewFontsPageComesUpFromTheListOfProjectsWhichCoversEverythingUnderIt() {
        val state = CandlepunchAppNavState()
        state.openProjects()
        state.openNewProjectBrief()
        assertFalse(state.showProjects, "the list stayed over the page that asks for the name")
        assertTrue(state.showBrief && state.pendingNewProject)
    }

    @Test
    fun theBriefAlsoComesUpFromUnderTheSettings() {
        val state = CandlepunchAppNavState()
        state.openSettings()
        state.openBrief()
        assertEquals(null, state.overlay)
    }
}
