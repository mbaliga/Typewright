// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.runtime.staticCompositionLocalOf
import com.asoc.candlepunch.ui.deck.DeckPlace
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.StationStatus

/**
 * What the navbar and the header's menu need from the router, handed down once so no screen carries a widened parameter list: which room is
 * open, how to go to another, each room's status where something knows it ([statusOf] is null for a room with no known state, which draws no
 * mark rather than an invented one), the words the left button shows, and the parts of the app that are in no place ([menu]).
 */
class SectionNav(
    val current: DeckSection,
    /** Goes to a room. */
    val goTo: (DeckSection) -> Unit,
    /** Goes to a place: the room of it that was open last, or, when the place is open already, its first. */
    val goToPlace: (DeckPlace) -> Unit = { goTo(it.sections.first()) },
    /** Goes to Capture on its sheets, whatever it showed last. */
    val goToSheets: () -> Unit = { goTo(DeckSection.CAPTURE) },
    /** Goes to Capture on its Cells. */
    val goToCells: () -> Unit = { goTo(DeckSection.CAPTURE) },
    /** Goes to the Font place on its Weights. */
    val goToWeights: () -> Unit = { goTo(DeckSection.HOME) },
    /** Goes to the letters that are still to draw, where one is picked to start on. */
    val goToLetters: () -> Unit = { goTo(DeckSection.HOME) },
    val statusOf: (DeckSection) -> StationStatus? = { null },
    /** Whether the font is showing in words over the room. */
    val wordsShown: Boolean = false,
    /** Shows the font in words, or goes back from them; null when there is no letter to set. */
    val toggleWords: (() -> Unit)? = null,
    /** What the header's menu holds on every page, under the page's own: the projects, Learn, the Workbook and Settings. */
    val menu: List<PageMenuItem> = emptyList(),
)

val LocalSectionNav = staticCompositionLocalOf<SectionNav?> { null }

/** Goes up from Home to Projects (S01), the app's root; null where nothing provided it. */
val LocalOpenProjects = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Which glyph Draw and Space are working on, and how to change it. [current] is null until a glyph
 * is chosen; [open] makes a glyph current and goes to Draw, which is what tapping a glyph on Home does;
 * [select] only changes the glyph, for stepping to the next one without leaving the screen.
 */
class GlyphNav(
    val current: String?,
    val open: (String) -> Unit,
    val select: (String) -> Unit,
)

/** The glyph in hand; null where nothing provided it. */
val LocalGlyphNav = staticCompositionLocalOf<GlyphNav?> { null }
