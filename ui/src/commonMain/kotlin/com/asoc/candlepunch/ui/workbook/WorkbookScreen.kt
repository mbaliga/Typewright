// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.workbook

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.brief.Door
import com.asoc.candlepunch.campaign.Demonstration
import com.asoc.candlepunch.campaign.WorkbookTask
import com.asoc.candlepunch.campaign.WorkbookTaskProgress
import com.asoc.candlepunch.campaign.WorkbookTaskState
import com.asoc.candlepunch.project.MetaChange
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.scrapbook.ScrapbookPin
import com.asoc.candlepunch.project.scrapbook.ScrapbookPinKind
import com.asoc.candlepunch.project.scrapbook.stablePinRotationDegrees
import com.asoc.candlepunch.qa.NodeEconomyReport
import com.asoc.candlepunch.qa.corpus.NodeEconomyVerdict
import com.asoc.candlepunch.ui.brief.LocalOpenBrief
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.ProjectText
import com.asoc.candlepunch.ui.shell.LocalDeckClearance
import com.asoc.candlepunch.ui.shell.LocalGlyphNav
import com.asoc.candlepunch.ui.shell.LocalOpenProjects
import com.asoc.candlepunch.ui.shell.LocalSectionNav
import com.asoc.candlepunch.ui.shell.SIDE_DP
import com.asoc.candlepunch.ui.shell.SectionScaffold
import com.asoc.candlepunch.ui.shell.TWO_PANES_DP
import com.asoc.candlepunch.ui.shell.fingerHigh
import com.asoc.candlepunch.ui.shell.linkHigh
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import com.asoc.candlepunch.ui.tokens.MeaningColors
import com.asoc.candlepunch.ui.tokens.SpacingTokens
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor

/**
 * The Workbook screen (`ui/candlepunch-explorer.html`'s `#s-workbook`, CLAUDE.md law 6): a real,
 * standalone station -- like [com.asoc.candlepunch.ui.learn.LearnScreen] before it -- showing
 * exactly one of the twelve real Latin workbook tasks in full ([WorkbookScreenUiState.taskIndex]),
 * wired to the real `:campaign` module ([WorkbookCampaignSnapshot]) rather than any mockup number.
 * Same shell shape as [com.asoc.candlepunch.ui.learn.LearnScreen]: `(modifier, texture, onBack,
 * uiState)`, its own purpose-built header bar (not [com.asoc.candlepunch.ui.glass.Header], for the
 * identical reason that file's own KDoc gives), and a commands button that is visually present and
 * deliberately unwired (the same disclosed, established convention).
 *
 * **What "wired to the real campaign module" means here, concretely.** Every number and word this
 * screen shows besides its own chrome comes from [WorkbookCampaignSnapshot]: the task's own real
 * `why`/`task`/`reflection` prose and [Demonstration] ([WorkbookLatinContent]/`workbook-latin.yaml`),
 * the real `SCAFFOLD` flag ([WorkbookTask.scaffold] -- true for all twelve today, not a hardcoded
 * string), the real 12-dot progress strip ([WorkbookTaskProgress.state], `campaignProgress`), and
 * the real Gate section (`campaign`'s own already-run [com.asoc.candlepunch.campaign.
 * WorkbookGateResult] per task, turned into [WorkbookGateRow]s by [workbookGateRows]) -- including,
 * honestly, a task whose gate `campaign` itself discloses as not implemented (tasks 1, 2, 7, 8, 10,
 * and 11 without a compiled font): [SeverityMark]'s own dashed "not started" ring, never a fake
 * pass.
 *
 * **The "Trace again with Fit" button is task-4-only, not a generic Gate action.** `#s-workbook`'s
 * own markup shows exactly one task (4), and its own Gate section carries exactly one action
 * button, `<button class="btn" data-go="trace">Trace again with Fit ›</button>`. Nothing in the
 * explorer says whether that action is task 4's own (a re-trace makes sense for a node-economy
 * miss specifically) or a generic "Gate" action every task's own section would carry -- and per
 * CLAUDE.md law 6, this file does not guess: the button is reproduced only on task 4's own screen,
 * where the explorer's own content literally is. It opens Trace on the glyph in hand, or
 * on the first outlier the gate counted when none is.
 *
 * **The Reflection section's "+ note"-equivalent text entry (P11 WP5, docs/PROJECT_MODEL.md
 * §10.1).** With a project open ([LocalProjectWorkspace]'s current [ProjectSession], non-null),
 * "Save to scrapbook" calls `session.update(`[MetaChange.AddReflection]`("latn", task.index,
 * text))` -- a real, persisted [com.asoc.candlepunch.project.Reflection], and one
 * [com.asoc.candlepunch.ui.learn.ScrapbookTab] *does* then show (`scrapbookBoard` reads every
 * workbook's own reflections): the two screens share the one real project, not two separate
 * `remember` scopes. Saving a reflection also confirms the task ([ProjectSession]'s own
 * `addReflection`, docs/PROJECT_MODEL.md §10.3's D3 trigger) -- but [WorkbookScreenUiState]'s own
 * `campaignProgress` call (`WorkbookScreenState.kt`, outside this work package's touch list) does
 * not yet pass that confirmation back in, so the progress strip above does not yet move because
 * of it; a follow-up wiring gap, not a bug in this section.
 *
 * **With no project open**, this section behaves exactly as it did before P11: reusing
 * [ScrapbookPin]/[ScrapbookPinKind.NOTE]/[stablePinRotationDegrees] -- the real scrapbook data
 * model and its real stable-rotation function, not a second, parallel note type -- but appending
 * to *this composable's own* `remember`ed list, the same "GESTURE HONESTY" shape
 * [com.asoc.candlepunch.ui.learn.ScrapbookTab] uses for its own sample-data "+ note": real,
 * in-memory-only, lost on recomposition of a fresh instance, neither pretending to be a persisted
 * project file (`docs/OPEN_QUESTIONS.md`).
 */
@Composable
public fun WorkbookScreen(
    modifier: Modifier = Modifier,
    texture: CanvasTexture = CanvasTextures.DEFAULT,
    onBack: () -> Unit = {},
    uiState: WorkbookScreenUiState = rememberWorkbookScreenUiState(),
) {
    BoxWithConstraints(modifier) {
        // With the room for both, the list of tasks stands beside the task, and there is nothing to switch between.
        val both = maxWidth >= TWO_PANES_DP.dp
        SectionScaffold(
            texture = texture,
            section = DeckSection.WORKBOOK,
            title = "Workbook",
            subtitle = "$WORKBOOK_TASK_COUNT steps to a finished font",
            views =
                if (both) {
                    emptyList()
                } else {
                    listOf(DeckToggle("This step", on = !uiState.allTasks), DeckToggle("All steps", on = uiState.allTasks))
                },
            onView = { uiState.allTasks = it == 1 },
            onBack = onBack,
        ) {
            when (val snapshot = uiState.snapshot) {
                is WorkbookCampaignSnapshot.NoProject -> {
                    WorkbookNoProjectBody(texture = texture, modifier = Modifier.fillMaxSize())
                }

                is WorkbookCampaignSnapshot.Loading -> {
                    WorkbookLoadingBody(texture = texture, modifier = Modifier.fillMaxSize())
                }

                is WorkbookCampaignSnapshot.Unavailable -> {
                    WorkbookUnavailableBody(texture = texture, reason = snapshot.reason, modifier = Modifier.fillMaxSize())
                }

                is WorkbookCampaignSnapshot.Loaded -> {
                    val progress = snapshot.progress.firstOrNull { it.task.index == uiState.taskIndex } ?: snapshot.progress.first()
                    val list: @Composable (Modifier) -> Unit = { room ->
                        WorkbookAllTasks(
                            texture = texture,
                            snapshot = snapshot,
                            current = uiState.taskIndex,
                            onPick = {
                                uiState.taskIndex = it
                                uiState.allTasks = false
                            },
                            modifier = room,
                        )
                    }
                    when {
                        both -> {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                list(Modifier.width(SIDE_DP.dp).fillMaxHeight())
                                WorkbookBody(
                                    texture = texture,
                                    snapshot = snapshot,
                                    progress = progress,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }

                        uiState.allTasks -> {
                            list(Modifier.fillMaxSize())
                        }

                        else -> {
                            WorkbookBody(texture = texture, snapshot = snapshot, progress = progress, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

/** The "All tasks" view: the twelve tasks as rows of type, the one you are on an ink block; a tap opens that task. */
@Composable
private fun WorkbookAllTasks(
    texture: CanvasTexture,
    snapshot: WorkbookCampaignSnapshot.Loaded,
    current: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(start = SpacingTokens.GUTTER_DP.dp, end = SpacingTokens.GUTTER_DP.dp, bottom = LocalDeckClearance.current),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (task in snapshot.tasks) {
            val on = task.index == current
            val fg = if (on) texture.canvas.toColor() else texture.fg.toColor()
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .let { if (on) it.background(texture.ink.toColor()) else it }
                        .clickable { onPick(task.index) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText(
                    text = task.index.toString().padStart(2, '0'),
                    style = Typography.mono(sizeSp = 11.0).copy(color = if (on) fg.copy(alpha = 0.72f) else texture.muted.toColor()),
                )
                BasicText(
                    text = task.title,
                    style = Typography.sentence.copy(color = fg, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                )
            }
        }
    }
}

/** The Workbook with no project open: the gates are measurements of a project's letters, so there is nothing to run them on. */
@Composable
private fun WorkbookNoProjectBody(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val openProjects = LocalOpenProjects.current
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = SpacingTokens.GUTTER_DP.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "Open a font, or make one, to work through the steps.",
            style = Typography.sentence.copy(color = texture.fg.toColor(), fontWeight = FontWeight.SemiBold),
        )
        BasicText(
            text = "Each step looks at your own letters, so it needs a font to look at.",
            style = Typography.sentence.copy(color = texture.muted.toColor()),
        )
        if (openProjects != null) {
            BasicText(
                text = "Projects \u203A",
                style =
                    Typography.sentence.copy(
                        color = MeaningColors.VIOLET.forTexture(texture).toColor(),
                        fontWeight = FontWeight.SemiBold,
                    ),
                modifier = Modifier.clickable(role = Role.Button, onClick = openProjects).fingerHigh(),
            )
        }
    }
}

/** The Workbook while the twelve gates run on the open project, which happens off the UI thread: nothing is shown as measured until they have. */
@Composable
private fun WorkbookLoadingBody(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = SpacingTokens.GUTTER_DP.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "Looking at your letters…",
            style = Typography.sentence.copy(color = texture.fg.toColor(), fontWeight = FontWeight.SemiBold),
        )
        BasicText(
            text = "The steps appear as soon as that is done.",
            style = Typography.sentence.copy(color = texture.muted.toColor()),
        )
    }
}

@Composable
private fun WorkbookUnavailableBody(
    texture: CanvasTexture,
    reason: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = SpacingTokens.GUTTER_DP.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "Workbook data is not available on this target.",
            style = Typography.sentence.copy(color = texture.fg.toColor(), fontWeight = FontWeight.SemiBold),
        )
        BasicText(text = reason, style = Typography.sentence.copy(color = texture.muted.toColor()))
    }
}

@Composable
private fun WorkbookBody(
    texture: CanvasTexture,
    snapshot: WorkbookCampaignSnapshot.Loaded,
    progress: WorkbookTaskProgress,
    modifier: Modifier = Modifier,
) {
    val task = progress.task
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val font = snapshot.font

    Box(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = READING_WIDTH_DP.dp)
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.GUTTER_DP.dp, vertical = 4.dp),
        ) {
            BasicText(
                text = "STEP ${task.index} OF $WORKBOOK_TASK_COUNT",
                style = Typography.mono(sizeSp = 10.0).copy(color = muted),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)) {
                BasicText(
                    text = task.title,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.01).em,
                            color = fg,
                        ),
                )
                if (task.scaffold) {
                    BasicText(
                        text = "DRAFT LESSON",
                        style = TextStyle(fontFamily = FontFamily.Default, fontSize = 10.sp, letterSpacing = 0.12.em, color = muted),
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
            WorkbookProgressStrip(progress = snapshot.progress, texture = texture, modifier = Modifier.padding(top = 10.dp, bottom = 18.dp))

            WorkbookProseSection(heading = "Why", body = task.why, texture = texture)
            WorkbookDemonstrationSection(taskIndex = task.index, demonstration = task.demonstration, texture = texture, font = font)
            WorkbookTaskSection(task = task, texture = texture, font = font)
            WorkbookGateSection(progress = progress, task4Report = snapshot.task4Report, texture = texture, font = font)
            WorkbookReflectionSection(task = task, texture = texture)

            Spacer(modifier = Modifier.height(LocalDeckClearance.current))
        }
    }
}

/** `#s-workbook .prog`: 12 equal segments, done=fg, current=violet, todo=ink at 12% -- real per-task [WorkbookTaskState], never the mockup's own fixed "3 done, 1 current, 8 todo" pattern. */
@Composable
private fun WorkbookProgressStrip(
    progress: List<WorkbookTaskProgress>,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val done = texture.fg.toColor()
    val current = MeaningColors.VIOLET.forTexture(texture).toColor()
    val todo = texture.ink.toColor().copy(alpha = 0.12f)

    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (entry in progress.sortedBy { it.task.index }) {
            val color =
                when (entry.state) {
                    WorkbookTaskState.DONE -> done
                    WorkbookTaskState.CURRENT -> current
                    WorkbookTaskState.TODO -> todo
                }
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(2.dp)
                        .background(color = color, shape = RoundedCornerShape(1.dp)),
            )
        }
    }
}

/** `.wsec h5`: mono, uppercase, 10sp, semibold, muted. */
@Composable
private fun WorkbookSectionHeading(
    text: String,
    texture: CanvasTexture,
) {
    BasicText(
        text = text.uppercase(),
        style = Typography.mono(sizeSp = 10.0, weight = FontWeight.SemiBold).copy(color = texture.muted.toColor()),
    )
}

/** One `.wsec`: heading, then [body] split on any embedded newline into separate paragraphs (YAML's own folded-scalar blank-line rule), each `.wsec p` (12.5sp sentence text). */
@Composable
private fun WorkbookProseSection(
    heading: String,
    body: String,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        WorkbookSectionHeading(text = heading, texture = texture)
        Spacer(modifier = Modifier.height(4.dp))
        for (paragraph in body.split("\n").map { it.trim() }.filter { it.isNotEmpty() }) {
            BasicText(
                text = paragraph,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 12.5.sp,
                        lineHeight = 12.5.sp * 1.45,
                        color = texture.fg.toColor(),
                    ),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * `.wsec` "Demonstration": what the lesson shows, kept apart from what the open font measures so no figure of
 * the lesson's sample can pass for the person's. For a task whose demonstration quotes the sample font's
 * measurements ([yourFontDemonstration]) the section opens with **your font, measured now**: the same kind of
 * figures, read off the open project's own letters (`.demo`'s `.dl` hero set in the person's outlines, and its
 * `.dc` lines beside it). Under a rule, in muted type, comes **the lesson's sample**: the figures the lesson
 * quotes for its own sample font or from published sources, said to be not the person's. A lesson scene is
 * shown as before. The sample's hero is never set in the person's letters: only their own measurements are.
 */
@Composable
private fun WorkbookDemonstrationSection(
    taskIndex: Int,
    demonstration: Demonstration,
    texture: CanvasTexture,
    font: ProjectFont,
    modifier: Modifier = Modifier,
) {
    val view = remember(font.master, taskIndex, demonstration) { demonstrationView(taskIndex, demonstration, font) }
    val yours = view.yourFont
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        if (yours != null) {
            WorkbookSectionHeading(text = "See it · your font, measured now", texture = texture)
            Spacer(modifier = Modifier.height(6.dp))
            YourFontBlock(yours = yours, texture = texture, font = font)
            Spacer(modifier = Modifier.height(14.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(texture.ink.toColor().copy(alpha = 0.12f)))
            Spacer(modifier = Modifier.height(14.dp))
        }
        WorkbookSectionHeading(text = view.lessonHeading, texture = texture)
        Spacer(modifier = Modifier.height(6.dp))
        when (demonstration) {
            is Demonstration.StatDemonstration -> {
                LessonSampleBlock(demonstration = demonstration, texture = texture)
            }

            is Demonstration.SceneDemonstration -> {
                // No `#s-workbook` worked example exists for a scene demonstration (CLAUDE.md
                // law 6) -- this reuses the same container rather than a second, invented look,
                // and says plainly that the live scene itself lives elsewhere. Stacked, not a
                // side-by-side row: the note line wraps to several lines at phone width.
                Column {
                    BasicText(
                        text = sceneName(demonstration.sceneId),
                        style = Typography.mono(sizeSp = 15.0, weight = FontWeight.SemiBold).copy(color = texture.ink.toColor()),
                    )
                    BasicText(
                        text = "Open the Learn page to move through it yourself.",
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 11.sp,
                                lineHeight = 11.sp * 1.5,
                                color = texture.muted.toColor(),
                            ),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** What a lesson scene is called to a person: its view on the Learn page, then its own name ("Styles · transitional"). */
internal fun sceneName(sceneId: String): String {
    val strand = sceneId.substringBefore('.').let { if (it == "lineages") "Styles" else it.replaceFirstChar(Char::uppercase) }
    val name = sceneId.substringAfter('.', "").replace(Regex("^c\\d+-"), "").replace('-', ' ')
    return if (name.isEmpty()) strand else "$strand · $name"
}

/** `.demo`: the sample [YourFontDemonstration.heroText] set in the person's own outlines (when the font can set it), and the measured lines beside it. */
@Composable
private fun YourFontBlock(
    yours: YourFontDemonstration,
    texture: CanvasTexture,
    font: ProjectFont,
) {
    val hero = yours.heroText?.takeIf { font.canSet(it) }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (hero != null) ProjectText(font = font, text = hero, sizeSp = 40f, color = texture.ink.toColor())
        Column(modifier = Modifier.weight(1f)) {
            for (line in yours.lines) {
                BasicText(
                    text = line,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 11.sp,
                            lineHeight = 11.sp * 1.5,
                            color = texture.fg.toColor(),
                        ),
                )
            }
        }
    }
}

/** The lesson's own figures, in muted type and without the person's letters: a short label such as `noHO` is spelled, a long one is a caption. */
@Composable
private fun LessonSampleBlock(
    demonstration: Demonstration.StatDemonstration,
    texture: CanvasTexture,
) {
    Column {
        if (isHeroStatLabel(demonstration.label)) {
            BasicText(
                text = demonstration.label,
                style = Typography.mono(sizeSp = 15.0, weight = FontWeight.SemiBold).copy(color = texture.muted.toColor()),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        } else {
            BasicText(
                text = demonstration.label,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 12.5.sp * 1.4,
                        color = texture.muted.toColor(),
                    ),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        for (stat in demonstration.stats) {
            BasicText(
                text = stat,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 11.sp,
                        lineHeight = 11.sp * 1.5,
                        color = texture.muted.toColor(),
                    ),
            )
        }
    }
}

/** `.wsec` "Task": prose, then [WorkbookTask.controlString] (when present) on its own line in the user's own font, the app's own established control-string display convention (`ui/candlepunch-explorer.html`'s `.cstr hy`, the Space room). */
@Composable
private fun WorkbookTaskSection(
    task: WorkbookTask,
    texture: CanvasTexture,
    font: ProjectFont,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        WorkbookSectionHeading(text = "Do this", texture = texture)
        Spacer(modifier = Modifier.height(4.dp))
        for (paragraph in task.task
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }) {
            BasicText(
                text = paragraph,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 12.5.sp,
                        lineHeight = 12.5.sp * 1.45,
                        color = texture.fg.toColor(),
                    ),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        val controlString = task.controlString
        if (controlString != null) {
            ProjectText(
                font = font,
                text = controlString,
                sizeSp = 20f,
                color = texture.ink.toColor(),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (task.index == 1) PickInTheBriefAction(texture = texture)
    }
}

/**
 * Task 1's own action (WP5 "Task 1 meets the References door"): opens the Brief straight onto
 * the References door, rather than the doors generally, since that is the one this task is about
 * ("a font you admire"). Hidden where nothing provided [LocalOpenBrief] (every existing
 * screenshot test, which never does).
 */
@Composable
private fun PickInTheBriefAction(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val openBrief = LocalOpenBrief.current ?: return
    BasicText(
        text = "Pick in the Brief ›",
        style =
            Typography
                .mono(
                    sizeSp = 10.5,
                    weight = FontWeight.SemiBold,
                ).copy(color = MeaningColors.VIOLET.forTexture(texture).toColor()),
        modifier = modifier.clickable(role = Role.Button) { openBrief(Door.REFERENCES, DeckSection.WORKBOOK) }.linkHigh(),
    )
}

/**
 * `.wsec` "Gate · {real gateSummary}": [workbookGateRows] decides grid-vs-list per row (see that
 * function's own KDoc); task 4 alone also gets the unwired "Trace again with Fit ›" action --
 * see this file's own top KDoc for why it is task-4-only.
 */
@Composable
private fun WorkbookGateSection(
    progress: WorkbookTaskProgress,
    task4Report: NodeEconomyReport?,
    texture: CanvasTexture,
    font: ProjectFont,
    modifier: Modifier = Modifier,
) {
    val gate = progress.gate
    val task = progress.task
    val rows = remember(gate) { workbookGateRows(task.index, gate, if (task.index == 4) task4Report else null) }
    val useGrid = rows.isNotEmpty() && rows.all { it.isGlyphHero }
    val judged = !task.gate.isImplemented

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        WorkbookSectionHeading(text = if (judged) "Is it done?" else "Is it done? · ${gate.gateSummary}", texture = texture)
        Spacer(modifier = Modifier.height(8.dp))
        if (judged) {
            BasicText(
                text = "This one is yours to judge. Save a few words below, and it is marked done.",
                style = Typography.sentence.copy(color = texture.fg.toColor()),
            )
        } else if (useGrid) {
            WorkbookGateGrid(rows = rows, texture = texture, font = font)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (row in rows) WorkbookGateListRow(row = row, texture = texture)
            }
        }
        if (task.index == 4) {
            val glyphNav = LocalGlyphNav.current
            val sectionNav = LocalSectionNav.current
            // The glyph in hand if there is one, otherwise the first outlier the gate counted: that is the one to trace again.
            val outlier = task4Report?.glyphs?.firstOrNull { it.onCurveVerdict == NodeEconomyVerdict.OUTLIER }?.glyphName
            BasicText(
                text = "Trace again with Fit ›",
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MeaningColors.VIOLET.forTexture(texture).toColor(),
                    ),
                modifier =
                    Modifier
                        .clickable {
                            (glyphNav?.current ?: outlier)?.let { glyphNav?.select?.invoke(it) }
                            sectionNav?.goTo?.invoke(DeckSection.TRACE)
                        }.padding(top = 10.dp),
            )
        }
    }
}

/** `.gate{grid-template-columns:repeat(4,1fr)}`: [rows] chunked 4-wide, left-aligned on a short last row. */
@Composable
private fun WorkbookGateGrid(
    rows: List<WorkbookGateRow>,
    texture: CanvasTexture,
    font: ProjectFont,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (rowChunk in rows.chunked(4)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                for (cell in rowChunk) {
                    WorkbookGateGridCell(row = cell, texture = texture, font = font, modifier = Modifier.weight(1f))
                }
                repeat(4 - rowChunk.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** One `.gate div`: glyph hero (`.g`, 26sp, user's font), mark + value (`b`, sans 11sp semibold fg), optional box range (task 4 only, sans 11sp muted). */
@Composable
private fun WorkbookGateGridCell(
    row: WorkbookGateRow,
    texture: CanvasTexture,
    font: ProjectFont,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ProjectGlyphHero(font = font, glyphName = row.heroText, sizeSp = 26f, color = texture.ink.toColor())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SeverityMark(status = row.status, color = texture.fg.toColor())
            BasicText(
                text = row.valueText,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = texture.fg.toColor(),
                    ),
            )
        }
        val boxText = row.boxText
        if (boxText != null) {
            BasicText(text = boxText, style = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.sp, color = texture.muted.toColor()))
        }
    }
}

/** A non-glyph gate row (tasks 1, 2, 3's per-glyph-but-INFO-only shape is still glyph-hero, so this only ever renders for 1/2/7/8/10/11/12): mark + mono label + mono status word, then the check's own prose detail -- `UI_SPEC.md`'s own "Report items (Check)" shape (severity + mono title + one sentence), the closest already-established pattern in this codebase for "a check result with no glyph to hero". */
@Composable
private fun WorkbookGateListRow(
    row: WorkbookGateRow,
    texture: CanvasTexture,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SeverityMark(status = row.status, color = texture.fg.toColor(), modifier = Modifier.padding(top = 3.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = row.heroText,
                    style = Typography.mono(sizeSp = 12.0, weight = FontWeight.SemiBold).copy(color = texture.fg.toColor()),
                )
                BasicText(
                    text = "  ${gateCheckStatusWord(row.status)}",
                    style = Typography.mono(sizeSp = 11.0).copy(color = texture.muted.toColor()),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            BasicText(
                text = row.detail,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 12.5.sp,
                        lineHeight = 12.5.sp * 1.4,
                        color = texture.fg.toColor(),
                    ),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * `.wsec` "Reflection · saves to the scrapbook": the task's own real reflection prompt, a real
 * text entry (`.refl`'s own italic-muted "Write three sentences…" resting look, as a real
 * placeholder over a real [BasicTextField] rather than the explorer's static, non-interactive
 * div), and a real "save" affordance that appends a real [ScrapbookPin] -- see this file's own top
 * KDoc for exactly what "reuses the scrapbook's own pin machinery" does and does not mean here.
 */
@Composable
private fun WorkbookReflectionSection(
    task: WorkbookTask,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    val session =
        LocalProjectWorkspace.current
            ?.current
            ?.collectAsState()
            ?.value
    var draft by remember(task.index, session) { mutableStateOf("") }
    var savedNotes by remember(task.index, session) { mutableStateOf(emptyList<ScrapbookPin>()) }
    var nextSeq by remember(task.index, session) { mutableStateOf(1) }
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val violet = MeaningColors.VIOLET.forTexture(texture).toColor()

    // With a project open, the real, persisted reflections for this task replace the local
    // remember-only list above (see this file's own top KDoc, "The Reflection section...").
    val liveReflections =
        session
            ?.state
            ?.collectAsState()
            ?.value
            ?.meta
            ?.lessons
            ?.get(WORKBOOK_SCRIPT_KEY)
            ?.reflectionsFor(task.index)
    val savedCount = liveReflections?.size ?: savedNotes.size
    val savedTexts = liveReflections?.map { it.text } ?: savedNotes.map { it.noteText.orEmpty() }

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        WorkbookSectionHeading(text = "In your own words · kept in the scrapbook", texture = texture)
        Spacer(modifier = Modifier.height(4.dp))
        BasicText(
            text =
                task.reflection
                    .split("\n")
                    .joinToString(" ") { it.trim() }
                    .trim(),
            style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.5.sp, lineHeight = 12.5.sp * 1.45, color = fg),
        )
        Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            if (draft.isEmpty()) {
                BasicText(
                    text = "Two or three sentences…",
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = muted),
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, lineHeight = 12.sp * 1.4, color = fg),
                cursorBrush = SolidColor(fg),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        BasicText(
            text = "Save to scrapbook",
            style = Typography.mono(sizeSp = 10.5, weight = FontWeight.SemiBold).copy(color = violet),
            modifier =
                Modifier
                    .clickable(enabled = draft.isNotBlank(), role = Role.Button) {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty()) {
                            if (session != null) {
                                session.update(MetaChange.AddReflection(WORKBOOK_SCRIPT_KEY, task.index, trimmed))
                            } else {
                                val id = "workbook-reflection-${task.index}-$nextSeq"
                                savedNotes =
                                    savedNotes +
                                    ScrapbookPin(
                                        id = id,
                                        kind = ScrapbookPinKind.NOTE,
                                        captionTitle = "Your note · Step ${task.index}",
                                        captionSource = "note",
                                        noteText = trimmed,
                                        rotationDegrees = stablePinRotationDegrees(id),
                                    )
                                nextSeq += 1
                            }
                            draft = ""
                        }
                    }.fingerHigh(),
        )
        if (savedCount > 0) {
            BasicText(
                text = if (session != null) "$savedCount saved to the project" else "$savedCount saved this session",
                style = Typography.mono(sizeSp = 9.5).copy(color = muted),
                modifier = Modifier.padding(top = 8.dp),
            )
            for (text in savedTexts) {
                BasicText(
                    text = "— $text",
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.5.sp, fontStyle = FontStyle.Italic, color = muted),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        BasicText(
            text = if (session != null) WORKBOOK_REFLECTION_LIVE_DISCLOSURE else WORKBOOK_REFLECTION_DISCLOSURE,
            style = Typography.mono(sizeSp = 9.0).copy(color = muted),
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** The workbook key [MetaChange.AddReflection] and [WorkbookLessons][com.asoc.candlepunch.project.WorkbookLessons] use for the Latin workbook (docs/PROJECT_MODEL.md §12's golden-path fixture: `AddReflection("latn", ...)`). */
private const val WORKBOOK_SCRIPT_KEY = "latn"

/** As wide as a line of a lesson stays easy to read on a computer. */
private const val READING_WIDTH_DP = 720

private const val WORKBOOK_REFLECTION_DISCLOSURE =
    "No project is open, so this is kept only until you close Candlepunch."

private const val WORKBOOK_REFLECTION_LIVE_DISCLOSURE =
    "Kept with the font. Where a step is yours to judge, saving this marks it done."

/** A gate cell's glyph, large, drawn from the project's own outline for the glyph named [glyphName]; the name itself, in the UI's face, where the project has no such glyph. */
@Composable
private fun ProjectGlyphHero(
    font: ProjectFont,
    glyphName: String,
    sizeSp: Float,
    color: androidx.compose.ui.graphics.Color,
) {
    val glyph = font.glyph(glyphName)
    val char =
        glyph
            ?.unicodes
            ?.firstOrNull()
            ?.takeIf { it in 0..0xFFFF }
            ?.toChar()
    if (glyph != null && char != null) {
        ProjectText(font = font, text = char.toString(), sizeSp = sizeSp, color = color)
    } else {
        BasicText(text = glyphName, style = Typography.mono(sizeSp = 11.0).copy(color = color))
    }
}
