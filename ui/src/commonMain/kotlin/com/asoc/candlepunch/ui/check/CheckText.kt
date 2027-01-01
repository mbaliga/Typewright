// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.check

import com.asoc.candlepunch.qa.report.EconomySort
import com.asoc.candlepunch.qa.ship.DEFAULT_COMPILER
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckToggle

/**
 * The sentences the Check pages print that depend on the state of a run, kept apart from the screens so
 * what a person is told can be tested without drawing anything.
 */
object CheckText {
    /** The Economy page's title (the board's `Points · how many each letter has`). */
    const val ECONOMY_TITLE = "Points · how many each letter has"

    /** What the page says before Google Fonts' checks (layer one, in the code's words) have been looked for. */
    private const val LAYER_TWO_ONLY = "Candlepunch's own checks"

    /** The Report page's title: `Check · Hyle Deco Regular`. */
    fun title(name: String): String = "Check · $name"

    /**
     * The line under the Report page's title: whose checks these are. Candlepunch's own (layer two in the code) always run; Google Fonts'
     * (layer one) run with the tool named, or the line says why they do not.
     */
    fun runtimeLine(state: CheckRunState): String {
        if (!state.probed) return LAYER_TWO_ONLY
        val layerOne = state.layerOne
        // The tool that made a finished report is the one named, which is not the one looked for first when that one's report could not be read.
        val tool = (layerOne as? LayerOneState.Done)?.report?.tool ?: state.runtime
        return when {
            layerOne is LayerOneState.Unavailable && layerOne.reason.startsWith(NEEDS_DESKTOP) -> "$LAYER_TWO_ONLY · $NEEDS_DESKTOP"
            layerOne is LayerOneState.Unavailable -> "$LAYER_TWO_ONLY · Google Fonts' checks are not available on this computer"
            tool != null -> "$LAYER_TWO_ONLY, and Google Fonts' with ${tool.description}"
            else -> "$LAYER_TWO_ONLY, and Google Fonts' on this computer"
        }
    }

    /** The heading of a layer-one run that stopped: `Google Fonts' checks stopped while compiling the project with fontmake`. */
    fun failureHeading(
        stage: LayerOneStage,
        compiler: String = DEFAULT_COMPILER,
    ): String = "Google Fonts' checks stopped while ${stage.activity(compiler)}"

    /** What Check says when one of Candlepunch's own checks threw: `Check stopped: <cause>.` */
    fun layerTwoStopped(cause: String): String = "Check stopped: ${cause.trim().trimEnd('.')}."

    /** What the person can do about a layer-two stop. */
    const val LAYER_TWO_STOPPED_ADVICE: String =
        "One of Candlepunch's own checks failed on this project. Nothing in your project was changed. " +
            "Try again; if it stops again, the cause above is what to report."

    /** The Economy page's subtitle: `Your letters against 30 fonts · worst first`, and where the class came from when it is only our reading. */
    fun economySubtitle(
        faces: Int,
        sort: EconomySort,
        classIsHeuristic: Boolean,
    ): String {
        val base = "Your letters against $faces fonts · ${sort.label.lowercase()}"
        return if (classIsHeuristic) "$base · style read from your letters, our own estimate" else base
    }

    /** `00:08`: whole seconds as minutes and seconds, as the build page prints elapsed time. */
    fun elapsed(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    }

    /** `6 s` for a stage that took [seconds] whole seconds, `under 1 s` for less than one. */
    fun duration(seconds: Int): String = if (seconds < 1) "under 1 s" else "$seconds s"

    /** The words the platform checkers begin with when Google Fonts' checks cannot run on a phone or in a browser. */
    const val NEEDS_DESKTOP = "Google Fonts' checks need the desktop app"
}

/** What the Economy page's subtitle needs to know: how many faces the chosen class has, and whether the class is only our reading. */
internal data class EconomyHeader(
    val faces: Int,
    val classIsHeuristic: Boolean,
)

/**
 * What the page puts on the glass: its title and subtitle, the deck's toggle arc and what the right circle is. With no
 * project, or a project with no glyphs, there are no toggles and no right circle (a circle with no job is hidden); Plain and Raw
 * show only in the Report; the right circle is dimmed while a run is going.
 */
internal data class CheckChrome(
    val title: String,
    val subtitle: String,
    val toggles: List<DeckToggle>,
    val right: DeckRight,
    val rightDimmed: Boolean,
)

internal fun checkChrome(
    name: String?,
    hasGlyphs: Boolean,
    run: CheckRunState,
    view: CheckView,
    raw: Boolean,
    sort: EconomySort,
    economy: EconomyHeader?,
): CheckChrome {
    val economyView = view == CheckView.ECONOMY
    val live = name != null && hasGlyphs
    return CheckChrome(
        title =
            when {
                name == null -> "Check"
                economyView -> CheckText.ECONOMY_TITLE
                else -> CheckText.title(name)
            },
        subtitle =
            when {
                name == null -> {
                    ""
                }

                economyView -> {
                    economy?.let { CheckText.economySubtitle(it.faces, sort, it.classIsHeuristic) }
                        ?: "No style to compare with yet"
                }

                else -> {
                    CheckText.runtimeLine(run)
                }
            },
        toggles =
            when {
                !live -> {
                    emptyList()
                }

                economyView -> {
                    listOf(DeckToggle("Report", on = false), DeckToggle("Points", on = true))
                }

                else -> {
                    listOf(
                        DeckToggle("Report", on = true),
                        DeckToggle("Points", on = false),
                        DeckToggle("Plain", on = !raw, groupStart = true),
                        DeckToggle("Raw", on = raw),
                    )
                }
            },
        right = if (live) DeckRight.REFRESH else DeckRight.NONE,
        rightDimmed = run.isRunning,
    )
}
