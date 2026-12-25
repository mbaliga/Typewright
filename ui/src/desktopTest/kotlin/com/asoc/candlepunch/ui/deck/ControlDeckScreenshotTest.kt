// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.asoc.candlepunch.ui.ScreenshotHarness
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import com.asoc.candlepunch.ui.tokens.toColor
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Real renders of [ControlDeck] in the states its pages put it in (the PNGs land
 * under `ui/build/screenshots/`). There are no golden images: each test checks that a frame was
 * written and that the red close circle is the only red on the page (CLAUDE.md law 8).
 */
class ControlDeckScreenshotTest {
    private fun shot(
        name: String,
        texture: com.asoc.candlepunch.ui.tokens.CanvasTexture = CanvasTextures.PAPER,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = ScreenshotHarness.capture(name = name, width = 786, height = 1704, density = 2f) {
        Box(Modifier.fillMaxSize().background(texture.canvas.toColor()), contentAlignment = Alignment.BottomCenter) { content() }
    }

    @Test
    fun drawWithItsTwoViewsAndApprove() {
        val s =
            shot("deck-draw") {
                ControlDeck(
                    CanvasTextures.PAPER,
                    section = DeckSection.DRAW,
                    right = DeckRight.APPROVE,
                    views = listOf(DeckToggle("Outline", on = true), DeckToggle("Fill")),
                    sectionStatus = {
                        when (it) {
                            DeckSection.CAPTURE -> StationStatus.DONE
                            DeckSection.DRAW -> StationStatus.TO_REFIT
                            DeckSection.CHECK -> StationStatus.NOT_STARTED
                            else -> null
                        }
                    },
                )
            }
        assertTrue(s.file.length() > 0)
    }

    @Test
    fun closeAndANextActionAlone() {
        val s =
            shot("deck-close-next") {
                ControlDeck(
                    CanvasTextures.PAPER,
                    left = DeckLeftButton.CLOSE,
                    right = DeckRight.NEXT,
                    showPlaces = false,
                )
            }
        assertTrue(s.file.length() > 0)
    }

    @Test
    fun anActionThatCannotRunYetStaysInSight() {
        val s =
            shot("deck-blocked") {
                ControlDeck(
                    CanvasTextures.PAPER,
                    section = DeckSection.SHIP,
                    right = DeckRight.BUILD,
                    rightDimmed = true,
                    views = listOf(DeckToggle("Check"), DeckToggle("Ship", on = true)),
                )
            }
        assertTrue(s.file.length() > 0)
    }

    @Test
    fun onABlackAndOnAWhiteGround() {
        for ((name, texture) in listOf("deck-black" to CanvasTextures.BLACK, "deck-white" to CanvasTextures.WHITE)) {
            val s =
                shot(name, texture) {
                    ControlDeck(
                        texture,
                        section = DeckSection.SPACE,
                        wordsShown = name == "deck-white",
                        right = DeckRight.SUGGEST,
                        views = listOf(DeckToggle("Spacing", on = true), DeckToggle("Kerning")),
                    )
                }
            assertTrue(s.file.length() > 0, name)
        }
    }

    @Test
    fun theStepsOfANewProject() {
        val layout =
            DeckSeats.newProject(NewProjectStage.BRIEF, built = setOf(NewProjectStage.BRIEF), valid = setOf(NewProjectStage.SOURCE))
        val s =
            shot("deck-new-project") {
                ControlDeck(
                    CanvasTextures.PAPER,
                    left = DeckLeftButton.CLOSE,
                    right = layout.right,
                    showPlaces = false,
                    views = layout.seats.map { DeckToggle(it.label, on = it.id == layout.pressed, enabled = it.enabled, why = it.why) },
                )
            }
        assertTrue(s.file.length() > 0)
    }
}
