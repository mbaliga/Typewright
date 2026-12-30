// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.SaveStatus
import com.asoc.candlepunch.ui.capture.FileExporter
import com.asoc.candlepunch.ui.capture.LocalFileExporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What can be done about work that is not saved. */
internal enum class SaveChoice(
    val label: String,
) {
    /** Tries the save once more. */
    TRY_AGAIN("Try again"),

    /** Writes this project's files over the ones another app changed. */
    KEEP_MINE("Keep mine"),

    /** Reads the project again as the other app left it. */
    LOAD_THE_OTHER("Load the other"),

    /** The whole project as a zip, wherever the platform puts files. */
    SAVE_A_COPY("Save a copy"),

    /** Writes the whole project again where it was. */
    WRITE_IT_AGAIN("Write it here again"),

    /** Puts the question away; the page's menu brings it back. */
    LATER("Later"),

    /** Leaves the project as the last save left it. */
    LEAVE("Leave without saving"),

    /** Goes on in the project that is open. */
    STAY("Stay"),
}

/** The question on screen: what is wrong, in two lines, and the ways out. */
internal data class SaveQuestion(
    val title: String,
    val text: String,
    val choices: List<SaveChoice>,
)

/** The question for [status], or for leaving [name] while it stands; null when nothing is wrong. */
internal fun saveQuestion(
    status: SaveStatus?,
    name: String,
    leaving: Boolean,
): SaveQuestion? {
    val (what, waysOut) =
        when (status) {
            is SaveStatus.Failed -> {
                "${savedThing(status.path)} could not be saved: ${status.message.trimEnd('.')}." to listOf(SaveChoice.TRY_AGAIN)
            }

            is SaveStatus.Conflict if status.gone -> {
                "Its folder is not where it was. It may have been moved, renamed or deleted, or its drive is not connected." to
                    listOf(SaveChoice.TRY_AGAIN, SaveChoice.WRITE_IT_AGAIN)
            }

            is SaveStatus.Conflict -> {
                "Another app has changed ${filesInWords(status.paths)} since the last save here." to
                    listOf(SaveChoice.KEEP_MINE, SaveChoice.LOAD_THE_OTHER)
            }

            else -> {
                if (!leaving) return null
                "The last changes could not be saved." to listOf(SaveChoice.TRY_AGAIN)
            }
        }
    if (leaving) {
        return SaveQuestion(
            title = "$name is not saved",
            text = "$what What you did since the last save is lost if you leave now.",
            choices = waysOut - SaveChoice.LOAD_THE_OTHER + listOf(SaveChoice.SAVE_A_COPY, SaveChoice.LEAVE, SaveChoice.STAY),
        )
    }
    return if (status is SaveStatus.Conflict && status.gone) {
        SaveQuestion(
            title = "The project's folder is gone",
            text = "$what Everything you see is still in the app, but nothing is saved until you choose.",
            choices = waysOut + listOf(SaveChoice.SAVE_A_COPY, SaveChoice.LATER),
        )
    } else if (status is SaveStatus.Conflict) {
        SaveQuestion(
            title = "Which version do you want?",
            text = "$what Nothing is saved until you choose. Loading the other version drops what you did here since that save.",
            choices = waysOut + listOf(SaveChoice.SAVE_A_COPY, SaveChoice.LATER),
        )
    } else {
        SaveQuestion(
            title = "Not saved yet",
            text = "$what Your last changes are in the app but not in the project's files yet.",
            choices = waysOut + listOf(SaveChoice.SAVE_A_COPY, SaveChoice.LATER),
        )
    }
}

/** What the file at [path] holds, for a sentence to start with: the letter for a drawing (`A_.glif` is A), otherwise the file by its name. */
internal fun savedThing(path: String): String {
    val file = path.substringAfterLast('/')
    if (!file.endsWith(DRAWING)) return file
    return "The letter ${file.removeSuffix(DRAWING).replace(CAPITAL_MARK, "$1")}"
}

private const val DRAWING = ".glif"

/** A UFO marks each capital in a drawing's file name with an underscore, for disks that do not tell a from A. */
private val CAPITAL_MARK = Regex("([A-Z])_")

private fun filesInWords(paths: List<String>): String {
    val first = paths.firstOrNull()?.substringAfterLast('/') ?: return "this project"
    return when (paths.size) {
        1 -> first
        2 -> "$first and 1 other file"
        else -> "$first and ${paths.size - 1} other files"
    }
}

/**
 * Follows the open project's saving and holds what is wrong with it until it is put right, so that the question does not flicker while a save
 * is tried again. It is also who [ProjectWorkspace] asks before a project with unsaved work is left.
 */
@Stable
internal class SaveTrouble(
    private val scope: CoroutineScope,
    private val exporter: () -> FileExporter,
) {
    private var session: ProjectSession? by mutableStateOf(null)
    private var status: SaveStatus? by mutableStateOf(null)
    private var leaving: CompletableDeferred<Boolean>? by mutableStateOf(null)
    private var putAway by mutableStateOf(false)

    /** What came of saving a copy, in a sentence. */
    var said: String? by mutableStateOf(null)
        private set

    /** Whether leaving the project waits for an answer. */
    val isLeaving: Boolean get() = leaving != null

    /** Whether something is wrong and its question has been put away. */
    val isPutAway: Boolean get() = putAway && !isLeaving && status != null

    val question: SaveQuestion?
        get() {
            val name =
                session
                    ?.state
                    ?.value
                    ?.meta
                    ?.manifest
                    ?.name ?: return null
            return if (putAway && !isLeaving) null else saveQuestion(status, name, isLeaving)
        }

    /** Follows [open] until the caller is cancelled. */
    suspend fun follow(open: ProjectSession?) {
        session = open
        settled()
        open?.saveStatus?.collect {
            when (it) {
                is SaveStatus.Failed, is SaveStatus.Conflict -> status = it
                is SaveStatus.Pending, is SaveStatus.Saving -> Unit
                else -> settled()
            }
        }
    }

    private fun settled() {
        status = null
        putAway = false
        said = null
        leaving?.complete(true)
    }

    /** Puts the question for [open] on screen and waits for the answer: true to leave it. */
    suspend fun mayLeave(open: ProjectSession): Boolean {
        leaving?.complete(false)
        val answer = CompletableDeferred<Boolean>()
        session = open
        status = open.saveStatus.value.takeIf { it is SaveStatus.Failed || it is SaveStatus.Conflict } ?: status
        leaving = answer
        try {
            return answer.await()
        } finally {
            if (leaving === answer) leaving = null
        }
    }

    /** Shows a question that was put away. */
    fun bringBack() {
        putAway = false
    }

    /** Nobody is left to answer. */
    fun dispose() {
        leaving?.complete(false)
    }

    fun choose(choice: SaveChoice) {
        val open = session ?: return
        when (choice) {
            SaveChoice.TRY_AGAIN -> scope.launch { open.flush() }
            SaveChoice.KEEP_MINE, SaveChoice.WRITE_IT_AGAIN -> scope.launch { open.resolveConflict(keepMine = true) }
            SaveChoice.LOAD_THE_OTHER -> scope.launch { loadTheOther(open) }
            SaveChoice.SAVE_A_COPY -> scope.launch { copy(open) }
            SaveChoice.LATER -> putAway = true
            SaveChoice.LEAVE -> leaving?.complete(true)
            SaveChoice.STAY -> leaving?.complete(false)
        }
    }

    private suspend fun loadTheOther(open: ProjectSession) {
        if (open.resolveConflict(keepMine = false) is SaveStatus.Conflict) {
            said = "The other version could not be read, so yours is still here."
        }
    }

    private suspend fun copy(open: ProjectSession) {
        said = saveACopy(open, exporter())
    }
}

/** The [SaveTrouble] of [workspace], following whichever project is open, and answering when it asks whether one may be left. */
@Composable
internal fun rememberSaveTrouble(workspace: ProjectWorkspace): SaveTrouble {
    val scope = rememberCoroutineScope()
    val exporter = LocalFileExporter.current
    val trouble = remember(workspace) { SaveTrouble(scope) { exporter } }
    val open by workspace.current.collectAsState()
    LaunchedEffect(trouble, open) { trouble.follow(open) }
    DisposableEffect(trouble) {
        val before = workspace.mayLeaveUnsaved
        val ask: suspend (ProjectSession) -> Boolean = trouble::mayLeave
        workspace.mayLeaveUnsaved = ask
        onDispose {
            // An activity can be made again before the old one is gone; the newer one's answer stays.
            if (workspace.mayLeaveUnsaved === ask) workspace.mayLeaveUnsaved = before
            trouble.dispose()
        }
    }
    return trouble
}
