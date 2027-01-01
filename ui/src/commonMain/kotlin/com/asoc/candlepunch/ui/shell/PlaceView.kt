// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import com.asoc.candlepunch.ui.deck.DeckPlace
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.deck.StationStatus

/** The views on the navbar's upper band, each with what a press on it does. */
class PlaceView(
    val toggle: DeckToggle,
    val open: () -> Unit,
)

/**
 * The views of the place [section] is in. A place of one room shows that room's own views, [own], where [onOwn] is told which was pressed.
 * A place of several rooms shows the rooms: Sheets, Boxes and Trace in Capture, Check and Export in Finish. A room in no place shows its own.
 */
fun placeViews(
    section: DeckSection?,
    own: List<DeckToggle>,
    onOwn: (Int) -> Unit,
    nav: SectionNav?,
): List<PlaceView> {
    val mine = own.mapIndexed { index, toggle -> PlaceView(toggle) { onOwn(index) } }

    fun room(target: DeckSection) = PlaceView(DeckToggle(target.label, on = target == section)) { nav?.goTo?.invoke(target) }
    val photographed = nav?.statusOf?.invoke(DeckSection.CAPTURE).let { it != null && it != StationStatus.NOT_STARTED }
    return when (DeckPlace.of(section)) {
        DeckPlace.CAPTURE -> {
            if (section == DeckSection.CAPTURE) {
                mine + room(DeckSection.TRACE)
            } else {
                listOf(
                    PlaceView(DeckToggle("Sheets")) { nav?.goToSheets?.invoke() },
                    PlaceView(DeckToggle("Boxes", enabled = photographed, why = "Add a photo of a sheet first, and its boxes are here.")) {
                        nav?.goToCells?.invoke()
                    },
                    room(DeckSection.TRACE),
                )
            }
        }

        DeckPlace.FINISH -> {
            DeckPlace.FINISH.sections.map(::room)
        }

        else -> {
            mine
        }
    }
}
