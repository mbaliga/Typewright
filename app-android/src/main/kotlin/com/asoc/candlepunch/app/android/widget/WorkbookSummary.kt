// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android.widget

import com.asoc.candlepunch.campaign.GateCheckStatus
import com.asoc.candlepunch.campaign.WorkbookTask
import com.asoc.candlepunch.campaign.WorkbookTaskProgress
import com.asoc.candlepunch.campaign.WorkbookTaskState
import com.asoc.candlepunch.campaign.campaignProgress
import com.asoc.candlepunch.campaign.currentWorkbookTaskIndex
import com.asoc.candlepunch.campaign.runAllWorkbookGates
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.project.ProjectManifest
import com.asoc.candlepunch.qa.corpus.NodeEconomyCorpus
import com.asoc.candlepunch.qa.corpus.StyleAtlas
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.projectStyle

/** One Workbook task's place in the strip (W4): done, the one you're on, or still to do. */
enum class TaskState(
    val code: String,
) {
    DONE("D"),
    CURRENT("C"),
    TODO("T"),
}

/** A gate check's outcome as W4 counts it; [NOT_MEASURED] is campaign's "not implemented". */
enum class CheckState {
    PASS,
    WARN,
    FAIL,
    INFO,
    NOT_MEASURED,
}

/**
 * Where the open project stands in the Latin Workbook (SCREENS_V1 §9.2 W4): every task's state in
 * order, and the current task's title, gate sentence, check counts and scaffold flag.
 */
data class WorkbookSummary(
    val states: List<TaskState>,
    val currentIndex: Int,
    val currentTitle: String,
    val currentGateSummary: String,
    val currentChecks: Map<CheckState, Int>,
    val currentScaffold: Boolean,
) {
    val done: Int get() = states.count { it == TaskState.DONE }
    val total: Int get() = states.size
}

/**
 * Runs the Workbook's real gates on the open project, as S19 describes them: each task's gate on
 * the default master, the confirmed tasks from `candlepunch.json`, tasks done in order.
 */
class WorkbookSummaries(
    private val tasks: () -> List<WorkbookTask>,
    private val corpus: () -> NodeEconomyCorpus,
    private val atlas: () -> StyleAtlas?,
) {
    /** The summary for the project holding [font] and [manifest]; throws when the gates can't run (W4's error state). */
    fun summarise(
        font: FontState,
        manifest: ProjectManifest,
    ): WorkbookSummary {
        val master = font.masters.firstOrNull { it.isDefault } ?: font.masters.first()
        val loadedCorpus = corpus()
        val loadedTasks = tasks()
        val styleKey = styleKeyFor(manifest, master, loadedCorpus.styleKeys, atlas())
        val confirmed = manifest.workbook[LATIN_WORKBOOK]?.confirmedTasks.orEmpty()
        val gates = runAllWorkbookGates(loadedTasks, master.ufo, loadedCorpus, styleKey)
        return summaryOf(campaignProgress(loadedTasks, gates, confirmed))
    }

    companion object {
        /** The Latin workbook's key in `candlepunch.json` and `lessons/` (docs/PROJECT_MODEL.md §3). */
        const val LATIN_WORKBOOK: String = "latn"

        /**
         * The style class task 4 compares against, as the Workbook screen decides it ([projectStyle]): the
         * project's confirmed class, else its declared one, else the one the app reads from its letters.
         * Null when there is none the corpus can judge by, and task 4 then says so.
         */
        fun styleKeyFor(
            manifest: ProjectManifest,
            master: Master,
            corpusKeys: Set<String>,
            atlas: StyleAtlas?,
        ): String? = projectStyle(manifest, ProjectFont.of(master), atlas)?.key?.takeIf { it in corpusKeys }

        /** [progress] (from `campaignProgress`) reduced to what W4 shows. */
        fun summaryOf(progress: List<WorkbookTaskProgress>): WorkbookSummary {
            require(progress.isNotEmpty()) { "the Workbook has no tasks" }
            val ordered = progress.sortedBy { it.task.index }
            val currentIndex = currentWorkbookTaskIndex(ordered)
            val current = ordered.first { it.task.index == currentIndex }
            return WorkbookSummary(
                states = ordered.map { taskStateOf(it.state) },
                currentIndex = currentIndex,
                currentTitle = current.task.title,
                currentGateSummary = current.gate.gateSummary,
                currentChecks =
                    current.gate.checks
                        .groupingBy { checkStateOf(it.status) }
                        .eachCount(),
                currentScaffold = current.task.scaffold,
            )
        }

        private fun taskStateOf(state: WorkbookTaskState): TaskState =
            when (state) {
                WorkbookTaskState.DONE -> TaskState.DONE
                WorkbookTaskState.CURRENT -> TaskState.CURRENT
                WorkbookTaskState.TODO -> TaskState.TODO
            }

        private fun checkStateOf(status: GateCheckStatus): CheckState =
            when (status) {
                GateCheckStatus.PASS -> CheckState.PASS
                GateCheckStatus.WARN -> CheckState.WARN
                GateCheckStatus.FAIL -> CheckState.FAIL
                GateCheckStatus.INFO -> CheckState.INFO
                GateCheckStatus.NOT_IMPLEMENTED -> CheckState.NOT_MEASURED
            }
    }
}
