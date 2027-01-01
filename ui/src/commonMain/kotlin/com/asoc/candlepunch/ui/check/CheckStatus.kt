// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.check

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.qa.report.buildCheckReport
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.StationStatus
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.shell.nothingDrawn
import com.asoc.candlepunch.ui.ship.ShipMemory
import com.asoc.candlepunch.ui.ship.shipStationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** How long the drawing must stay still before the deck re-reads Check: sixteen checks over every glyph is not work to do on each point of a drag. */
private const val CHECK_SETTLE_MILLIS = 400L

/**
 * The shapes the deck's Check and Ship labels carry, from Candlepunch's own checks (layer two) on the open
 * project: ● while a check fails, ✓ on Check when none does, and on Ship ✓ once this exact drawing has been
 * written. No shape while there is no project or the first report has not been worked out. The work is
 * done on a background thread after the project has been still for a moment.
 */
@OptIn(FlowPreview::class)
@Composable
fun rememberCheckShipStatus(inWorkspace: ProjectWorkspace? = LocalProjectWorkspace.current): (DeckSection) -> StationStatus? {
    val session = inWorkspace?.current?.collectAsState()?.value ?: return NO_CHECK_SHIP_STATUS
    val failCount: State<Int?> =
        produceState<Int?>(null, session) {
            session.state
                .debounce(CHECK_SETTLE_MILLIS)
                .map { state ->
                    if (nothingDrawn(state.font)) return@map null
                    // Every weight counts, as it does for Ship: a fault in the bold is a fault in the font.
                    state.font.masters
                        .mapNotNull { checkSubjectOf(OpenProject(session, state, it.id)) }
                        .filter { it.hasGlyphs }
                        .map { buildCheckReport(it.inputs).counts.fail }
                        .takeIf { it.isNotEmpty() }
                        ?.sum()
                }.flowOn(Dispatchers.Default)
                .collect { value = it }
        }
    val fails = failCount.value
    val state = session.state.collectAsState().value
    val shipped = ShipMemory.shared.resultFor(state.font) != null
    return remember(session, fails, shipped) {
        { section ->
            when (section) {
                DeckSection.CHECK -> fails?.let { if (it > 0) StationStatus.TO_REFIT else StationStatus.DONE }
                DeckSection.SHIP -> shipStationStatus(fails, shipped)
                else -> null
            }
        }
    }
}

private val NO_CHECK_SHIP_STATUS: (DeckSection) -> StationStatus? = { null }
