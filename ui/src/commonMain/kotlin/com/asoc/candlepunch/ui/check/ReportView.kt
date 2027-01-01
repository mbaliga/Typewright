// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.check

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.compile.CompileLogLine
import com.asoc.candlepunch.qa.CheckOutcome
import com.asoc.candlepunch.qa.CheckStatus
import com.asoc.candlepunch.qa.LayerOneReport
import com.asoc.candlepunch.qa.report.Basis
import com.asoc.candlepunch.qa.report.CheckItem
import com.asoc.candlepunch.qa.report.CheckReport
import com.asoc.candlepunch.qa.report.CheckRoute
import com.asoc.candlepunch.qa.report.ItemPlot
import com.asoc.candlepunch.qa.report.NotMeasured
import com.asoc.candlepunch.qa.report.Severity
import com.asoc.candlepunch.qa.report.SeverityBar
import com.asoc.candlepunch.qa.report.plain
import com.asoc.candlepunch.qa.report.statText
import com.asoc.candlepunch.qa.report.withThousands
import com.asoc.candlepunch.ui.shell.TwoPanes
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.delay

private const val RAW_PANEL_ALPHA = 0.06f
private const val MESSAGE_LIMIT = 400
private const val OUTCOMES_SHOWN = 40
private const val NOTES_SHOWN = 10
private const val LOG_LINES_SHOWN = 40

/** What a tap on the Report page can ask for. */
internal class ReportActions(
    val onRoute: (CheckRoute) -> Unit,
    val onCancel: () -> Unit,
    val onRunAgain: () -> Unit,
    val onToggleOutput: () -> Unit,
    val onTogglePasses: () -> Unit = {},
)

/** The shape a layer-one status carries: the same ● ◐ ✓ ○ the layer-two items use, so the two layers read alike, and an i for a note. */
internal val CheckStatus.shape: String
    get() =
        when (this) {
            CheckStatus.FAIL -> Severity.FAIL.shape
            CheckStatus.WARN -> Severity.WARN.shape
            CheckStatus.PASS -> Severity.PASS.shape
            CheckStatus.SKIP -> Severity.NOT_MEASURED.shape
            CheckStatus.INFO -> NOTE_SHAPE
        }

/** What a verdict is called on the page: what it asks of the person, not the tool's own word for it. */
internal val Severity.said: String
    get() =
        when (this) {
            Severity.FAIL -> "to fix"
            Severity.WARN -> "to look at"
            Severity.PASS -> "fine"
            Severity.NOT_MEASURED -> "not checked"
        }

/** The word that goes with a layer-one status's shape; a tool's INFO is a note, never a warning. */
internal val CheckStatus.word: String
    get() =
        when (this) {
            CheckStatus.FAIL -> Severity.FAIL.said
            CheckStatus.WARN -> Severity.WARN.said
            CheckStatus.PASS -> Severity.PASS.said
            CheckStatus.SKIP -> "skipped"
            CheckStatus.INFO -> "note"
        }

private const val NOTE_SHAPE = "i"

/**
 * Check, Report (S14): the counts and the severity bar, then the sixteen checks of our own in groups, each with its shape, what is the
 * matter in plain words, what to do about it and a link that goes where the fix is. The name a type designer knows it by, the project's own
 * numbers, what the line rests on and what a reviewer said when it went wrong are under Details. Then Google Fonts' checks, wherever they can
 * run, and last what these checks do not measure. [raw] opens every Details and adds the findings as the tool prints them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportPage(
    texture: CanvasTexture,
    report: CheckReport,
    run: CheckRunState,
    raw: Boolean,
    showOutput: Boolean,
    actions: ReportActions,
    modifier: Modifier = Modifier,
    showPasses: Boolean = false,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val counts = report.counts
    TwoPanes(
        main = {
            for (group in report.groups) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicText(text = group.group.title.uppercase(), style = labelStyle(muted))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (item in group.items) key(item.id) { CheckItemView(texture, item, raw, actions.onRoute) }
                    }
                }
            }
            LayerOneSection(texture, run, raw, showPasses, actions)
            NotMeasuredView(texture)
        },
        side = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerOneNotice(texture, run, showOutput, actions)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CountStat(counts.fail, Severity.FAIL, fg)
                    CountStat(counts.warn, Severity.WARN, fg)
                    CountStat(counts.pass, Severity.PASS, fg)
                    if (counts.notMeasured > 0) CountStat(counts.notMeasured, Severity.NOT_MEASURED, fg)
                    BasicText(
                        text = "${counts.total} checks of our own, the ones a reviewer looks at first on top",
                        style = sentenceStyle(muted, size = 12.0),
                        modifier = Modifier.widthIn(max = 130.dp),
                    )
                }
                SeverityBarView(counts.bar(), texture)
                (run.layerOne as? LayerOneState.Done)?.report?.counts?.let { layerOne ->
                    BasicText(
                        text =
                            "Google Fonts' checks · ${layerOne.fail} to fix · ${layerOne.warn} to look at · ${layerOne.pass} fine"
                                .uppercase(),
                        style = labelStyle(fg, size = 9.5, tracking = 0.06),
                    )
                }
            }
        },
        modifier = modifier.padding(top = 4.dp),
        sideFirst = true,
        horizontal = 22.dp,
        spacing = 26.dp,
    )
}

@Composable
private fun CountStat(
    count: Int,
    severity: Severity,
    color: Color,
) {
    Column {
        BasicText(text = count.withThousands(), style = sentenceStyle(color, size = 17.0, weight = FontWeight.SemiBold))
        BasicText(text = "${severity.shape} ${severity.said}", style = sentenceStyle(color, size = 12.0))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckItemView(
    texture: CanvasTexture,
    item: CheckItem,
    raw: Boolean,
    onRoute: (CheckRoute) -> Unit,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val plain = item.plain
    // A fix answers a verdict; what passed, or could not be judged, has nothing to open.
    val judged = item.severity == Severity.FAIL || item.severity == Severity.WARN
    var open by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(
            text = item.severity.shape,
            style = sentenceStyle(fg, size = 12.0),
            modifier = Modifier.widthIn(min = 12.dp).padding(top = 1.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
            BasicText(
                text = plain.title,
                style =
                    if (judged) {
                        sentenceStyle(fg, size = 14.5, weight = FontWeight.SemiBold)
                    } else {
                        sentenceStyle(muted)
                    },
            )
            plain.advice?.let { BasicText(text = it, style = sentenceStyle(if (judged) fg else muted)) }
            if (judged) {
                val letters = item.letters ?: 0
                FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (letters > 0) {
                        BasicText(
                            text = "${letters.withThousands()} ${if (letters == 1) "letter" else "letters"}",
                            style = sentenceStyle(muted),
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                    item.action?.let { action -> ActionLink(action.label, texture, onClick = { onRoute(action.route) }) }
                    if (!raw) ActionLink(if (open) "Hide details" else "Details", texture, onClick = { open = !open })
                }
            }
            if (raw || (open && judged)) ItemDetails(texture, item, judged)
            if (raw) RawPanel(texture, "basis: ${item.basis.label}\n${item.basisNote}\n\n${item.raw}")
        }
    }
}

/** What stands behind a finding: its name in the trade, the project's own numbers, whose rule it is, the plot, and a reviewer's own words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemDetails(
    texture: CanvasTexture,
    item: CheckItem,
    judged: Boolean,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = item.title,
                style = Typography.mono(sizeSp = 11.5, weight = FontWeight.SemiBold).copy(color = fg, letterSpacing = 0.02.em),
                modifier = Modifier.alignByBaseline(),
            )
            val whose = item.basis.label.takeIf { item.basis == Basis.HEURISTIC }
            for (note in listOfNotNull(item.detail, whose?.let { "· $it" })) {
                BasicText(
                    text = note.uppercase(),
                    style = labelStyle(muted, size = 9.0, tracking = 0.06),
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        BasicText(text = item.summary, style = sentenceStyle(fg))
        // A reviewer's words describe a verdict; a check that could not judge has none.
        if (judged) {
            item.plot?.let { MiniPlot(texture, it) }
            item.reviewerQuote?.let {
                BasicText(text = "Reviewer: “$it”", style = sentenceStyle(muted, size = 12.0).copy(fontStyle = FontStyle.Italic))
            }
        }
    }
}

/** The box a finding is judged by, small, under its sentence: the glyph's count against the middle half and the range of the faces. */
@Composable
private fun MiniPlot(
    texture: CanvasTexture,
    plot: ItemPlot,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
        BoxPlot(
            BoxPlotSpec.of(plot.box, plot.count),
            plot.glyph,
            texture,
            modifier = Modifier.fillMaxWidth(),
            height = MINI_PLOT_HEIGHT_DP.dp,
            boxHeight = MINI_BOX_HEIGHT_DP.dp,
        )
        BasicText(
            text =
                "${plot.glyph} · yours ${plot.count.withThousands()} · " +
                    "middle half ${plot.box.q1.statText()} to ${plot.box.q3.statText()} · log scale",
            style = labelStyle(texture.muted.toColor(), size = 8.5, tracking = 0.06),
        )
    }
}

private const val MINI_PLOT_HEIGHT_DP = 22
private const val MINI_BOX_HEIGHT_DP = 8

/** A block of mono text on a faint ink ground: the Raw view of a finding or a log. */
@Composable
internal fun RawPanel(
    texture: CanvasTexture,
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = Typography.mono(sizeSp = 10.0).copy(color = texture.fg.toColor(), letterSpacing = 0.sp, fontFamily = FontFamily.Monospace),
        modifier = modifier.fillMaxWidth().background(texture.ink.toColor().copy(alpha = RAW_PANEL_ALPHA)).padding(8.dp),
    )
}

@Composable
private fun NotMeasuredView(texture: CanvasTexture) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            text = "What these checks do not measure",
            style = sentenceStyle(texture.fg.toColor(), size = 12.5, weight = FontWeight.SemiBold),
        )
        for (paragraph in NotMeasured.PARAGRAPHS) {
            BasicText(text = paragraph, style = sentenceStyle(texture.muted.toColor(), size = 12.0))
        }
    }
}

// ---- layer one ------------------------------------------------------------------------------------------------

/**
 * The states of layer one that need the person's attention sit above the counts, where they are seen without scrolling: a run
 * in progress (with Cancel), a run that stopped with its cause, and a run that was cancelled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayerOneNotice(
    texture: CanvasTexture,
    run: CheckRunState,
    showOutput: Boolean,
    actions: ReportActions,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    when (val state = run.layerOne) {
        is LayerOneState.Running -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                BasicText(text = "GOOGLE FONTS' CHECKS · RUNNING", style = labelStyle(muted))
                LayerOneRunning(texture, state, showOutput, actions)
            }
        }

        is LayerOneState.Failed -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                BasicText(text = "GOOGLE FONTS' CHECKS · STOPPED", style = labelStyle(muted))
                BasicText(
                    text = "${Severity.FAIL.shape} ${CheckText.failureHeading(state.stage, state.compiler)}",
                    style = sentenceStyle(fg, size = 12.5, weight = FontWeight.SemiBold),
                )
                BasicText(text = state.cause, style = sentenceStyle(fg))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    ActionLink("Run again", texture, onClick = actions.onRunAgain)
                    if (state.log.isNotEmpty()) {
                        ActionLink(if (showOutput) "Hide output" else "Show output", texture, onClick = actions.onToggleOutput)
                    }
                }
                if (showOutput) RawPanel(texture, logText(state.log))
            }
        }

        LayerOneState.Cancelled -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                BasicText(text = "GOOGLE FONTS' CHECKS · CANCELLED", style = labelStyle(muted))
                BasicText(text = "Cancelled. Nothing in your project changed.", style = sentenceStyle(fg))
                ActionLink("Run again", texture, onClick = actions.onRunAgain)
            }
        }

        else -> {
            Unit
        }
    }
}

/** Layer one's own section at the foot of the report: what it found, that it has not run yet, or why it cannot run here. */
@Composable
private fun LayerOneSection(
    texture: CanvasTexture,
    run: CheckRunState,
    raw: Boolean,
    showPasses: Boolean,
    actions: ReportActions,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val state = run.layerOne
    if (state is LayerOneState.Running || state is LayerOneState.Failed || state == LayerOneState.Cancelled) return
    val heading = "Google Fonts' checks" + (run.runtime?.let { " · ${it.description}" } ?: "")
    BasicText(text = heading.uppercase(), style = labelStyle(muted))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
        BasicText(
            text = "Only for a font that goes on Google Fonts. Your own works without them.",
            style = sentenceStyle(muted, size = 12.0),
        )
        when (state) {
            LayerOneState.NotRun -> {
                BasicText(text = "Google Fonts' checks have not run on this drawing yet.", style = sentenceStyle(fg))
                ActionLink("Run it now", texture, onClick = actions.onRunAgain)
            }

            is LayerOneState.Unavailable -> {
                BasicText(
                    text = "${Severity.NOT_MEASURED.shape} Not run here",
                    style = sentenceStyle(fg, size = 12.5, weight = FontWeight.SemiBold),
                )
                BasicText(text = state.reason, style = sentenceStyle(muted))
            }

            is LayerOneState.Done -> {
                LayerOneResults(texture, state.report, raw, showPasses, actions.onTogglePasses)
            }

            else -> {
                Unit
            }
        }
    }
}

@Composable
private fun LayerOneResults(
    texture: CanvasTexture,
    report: LayerOneReport,
    raw: Boolean,
    showPasses: Boolean,
    onTogglePasses: () -> Unit,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val c = report.counts
    BasicText(text = layerOneCountsLine(report), style = labelStyle(fg, size = 9.5, tracking = 0.06))
    for (note in report.notes) BasicText(text = note, style = sentenceStyle(muted, size = 12.0))
    if (raw) {
        RawPanel(
            texture,
            report.results.joinToString("\n\n") { outcome ->
                "${outcome.toolStatus ?: outcome.status.name}  ${outcome.id}\n${outcome.title?.let { "$it\n" } ?: ""}${outcome.message}"
            },
        )
        return
    }
    val findings = report.results.filter { it.status == CheckStatus.FAIL || it.status == CheckStatus.WARN }
    val notes = report.results.filter { it.status == CheckStatus.INFO }
    val shown = findings.sortedBy { if (it.status == CheckStatus.FAIL) 0 else 1 }.take(OUTCOMES_SHOWN)
    val shownNotes = notes.take(NOTES_SHOWN)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
        for (outcome in shown) OutcomeView(texture, outcome)
        if (findings.size > shown.size) {
            BasicText(
                text = "… and ${(findings.size - shown.size).withThousands()} more in Raw.",
                style = sentenceStyle(muted, size = 12.0),
            )
        }
        if (findings.isEmpty()) {
            BasicText(
                text = "Nothing to fix. That means “will not break”, not “is good”.",
                style = sentenceStyle(muted),
            )
        }
        if (shownNotes.isNotEmpty()) {
            BasicText(
                text = "NOTES · NOT PROBLEMS",
                style = labelStyle(muted, size = 9.0, tracking = 0.1),
                modifier = Modifier.padding(top = 4.dp),
            )
            for (outcome in shownNotes) OutcomeView(texture, outcome)
            if (notes.size > shownNotes.size) {
                BasicText(
                    text = "… and ${(notes.size - shownNotes.size).withThousands()} more notes in Raw.",
                    style = sentenceStyle(muted, size = 12.0),
                )
            }
        }
        if (c.pass > 0) {
            val passed = "the ${c.pass.withThousands()} that passed"
            ActionLink(
                label = if (showPasses) "Hide $passed" else "Show $passed",
                texture = texture,
                onClick = onTogglePasses,
            )
            if (showPasses) {
                for (outcome in report.results.filter { it.status == CheckStatus.PASS }) PassedLine(texture, outcome)
            }
        }
    }
}

/** Layer one's tally: `140 checks · 1 to fix · 2 to look at · 130 fine · 3 skipped`, with `· 4 notes` only when the tool made some. */
internal fun layerOneCountsLine(report: LayerOneReport): String {
    val c = report.counts
    val notes = if (c.info > 0) " · ${c.info.withThousands()} ${if (c.info == 1) "note" else "notes"}" else ""
    return "${report.results.size.withThousands()} checks · ${c.fail.withThousands()} to fix · ${c.warn.withThousands()} to look at · " +
        "${c.pass.withThousands()} fine · ${c.skip.withThousands()} skipped$notes"
}

/** One check that passed: its shape, its id in mono, and the tool's own description of it. */
@Composable
private fun PassedLine(
    texture: CanvasTexture,
    outcome: CheckOutcome,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(text = outcome.status.shape, style = sentenceStyle(fg, size = 12.0), modifier = Modifier.widthIn(min = 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(text = outcome.id, style = Typography.mono(sizeSp = 10.5).copy(color = fg, letterSpacing = 0.sp))
            outcome.title?.let { BasicText(text = it, style = sentenceStyle(muted, size = 11.5)) }
        }
    }
}

@Composable
private fun OutcomeView(
    texture: CanvasTexture,
    outcome: CheckOutcome,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(
            text = outcome.status.shape,
            style = sentenceStyle(fg, size = 12.0),
            modifier = Modifier.widthIn(min = 12.dp).padding(top = 1.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            outcome.title?.let { BasicText(text = it, style = sentenceStyle(fg, weight = FontWeight.SemiBold)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = outcome.id,
                    style = Typography.mono(sizeSp = 10.5).copy(color = muted, letterSpacing = 0.02.em),
                    modifier = Modifier.alignByBaseline(),
                )
                BasicText(
                    text = outcome.status.word.uppercase(),
                    style = labelStyle(muted, size = 8.5, tracking = 0.08),
                    modifier = Modifier.alignByBaseline(),
                )
            }
            val message = outcome.message.trim()
            BasicText(
                text = if (message.length > MESSAGE_LIMIT) message.take(MESSAGE_LIMIT) + "…" else message,
                style = sentenceStyle(if (outcome.status == CheckStatus.INFO) muted else fg, size = 12.0),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayerOneRunning(
    texture: CanvasTexture,
    state: LayerOneState.Running,
    showOutput: Boolean,
    actions: ReportActions,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val seconds by produceState(
        initialValue =
            state.startedAt
                .elapsedNow()
                .inWholeSeconds
                .toInt(),
        state.startedAt,
    ) {
        while (true) {
            value =
                state.startedAt
                    .elapsedNow()
                    .inWholeSeconds
                    .toInt()
            delay(ELAPSED_TICK_MILLIS)
        }
    }
    val compileDone = state.stage == LayerOneStage.CHECK
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StageRow(
            texture,
            LayerOneStage.COMPILE.title(state.compiler),
            if (compileDone) "✓" else "◐",
            !compileDone,
            state.compileSeconds?.let(CheckText::duration) ?: "running",
        )
        StageRow(
            texture,
            LayerOneStage.CHECK.title,
            if (compileDone) "◐" else "○",
            compileDone,
            if (compileDone) "running" else "",
            waiting = !compileDone,
        )
    }
    SeverityBarView(
        SeverityBar(solid = if (compileDone) 0.5 else 0.0, hatched = 0.5, plain = 0.5),
        texture,
        height = 3.dp,
        modifier = Modifier.padding(top = 4.dp),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text = "Elapsed ${CheckText.elapsed(seconds)}".uppercase(), style = labelStyle(fg))
        BasicText(text = "Cancel leaves the project untouched".uppercase(), style = labelStyle(muted, size = 8.5, tracking = 0.06))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        ActionLink("Cancel", texture, onClick = actions.onCancel)
        ActionLink((if (showOutput) "Hide " else "Show ") + "${state.compiler} output", texture, onClick = actions.onToggleOutput)
    }
    if (showOutput) RawPanel(texture, logText(state.log))
}

private const val ELAPSED_TICK_MILLIS = 1000L

@Composable
private fun StageRow(
    texture: CanvasTexture,
    title: String,
    shape: String,
    current: Boolean,
    time: String,
    waiting: Boolean = false,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicText(text = shape, style = sentenceStyle(if (waiting) muted else fg, size = 13.0))
        BasicText(
            text = title,
            style =
                sentenceStyle(
                    if (waiting) muted else fg,
                    size = 13.5,
                    weight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                ),
            modifier = Modifier.weight(1f),
        )
        BasicText(text = time, style = Typography.mono(sizeSp = 10.0).copy(color = muted, letterSpacing = 0.sp))
    }
}

/** The compiler's log as plain lines, the last [LOG_LINES_SHOWN] of it, each marked with its level when it is not routine. */
internal fun logText(log: List<CompileLogLine>): String {
    if (log.isEmpty()) return "The compiler has printed nothing yet."
    val lines =
        log.takeLast(LOG_LINES_SHOWN).map { line ->
            when (line.level) {
                CompileLogLine.Level.INFO -> line.message
                CompileLogLine.Level.WARNING -> "warning: ${line.message}"
                CompileLogLine.Level.ERROR -> "error: ${line.message}"
            }
        }
    val earlier = log.size - lines.size
    return (if (earlier > 0) listOf("… $earlier earlier lines not shown") else emptyList<String>()).plus(lines).joinToString("\n")
}
