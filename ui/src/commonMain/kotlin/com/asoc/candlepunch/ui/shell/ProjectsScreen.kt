// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.RecentProject
import com.asoc.candlepunch.ui.brief.bodyStyle
import com.asoc.candlepunch.ui.brief.monoStyle
import com.asoc.candlepunch.ui.deck.DeckLeft
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.imports.BundledSampleFont
import com.asoc.candlepunch.ui.imports.FontImportController
import com.asoc.candlepunch.ui.imports.FontImportHost
import com.asoc.candlepunch.ui.imports.LocalFontImport
import com.asoc.candlepunch.ui.imports.PlatformImportSupport
import com.asoc.candlepunch.ui.imports.rememberFontImportController
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.PlatformProjectFolderPicker
import com.asoc.candlepunch.ui.project.createUntitledProject
import com.asoc.candlepunch.ui.project.openPickedProject
import com.asoc.candlepunch.ui.project.stillUnsavedWords
import com.asoc.candlepunch.ui.settings.APP_VERSION
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.accent
import com.asoc.candlepunch.ui.tokens.toColor
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.launch

/** How long ago [then] was, in the mono line's own words: "just now", "5 min ago", "2 h ago", "3 d ago". */
fun agoText(
    now: Instant,
    then: Instant,
): String {
    val d: Duration = now - then
    return when {
        d.inWholeMinutes < 1 -> "just now"
        d.inWholeMinutes < 60 -> "${d.inWholeMinutes} min ago"
        d.inWholeHours < 24 -> "${d.inWholeHours} h ago"
        else -> "${d.inWholeDays} d ago"
    }
}

/** A project's folder as a muted line: the path on a desktop, a note where the platform keeps no path to show. */
fun locationText(location: ProjectLocation): String =
    when (location) {
        is ProjectLocation.FileSystem -> location.path
        is ProjectLocation.SafTree -> "a folder you chose on this device"
        is ProjectLocation.BrowserHandle -> if (location.key.startsWith("browser:")) "kept in this browser" else "a folder you chose"
        is ProjectLocation.InMemory -> "held in memory only"
    }

/** The row's mono line: what the project holds, from the summary S01 caches, and when it was last edited. */
fun summaryLine(
    project: RecentProject,
    now: Instant,
): String =
    listOfNotNull(
        project.summary?.let { summary -> "${summary.glyphs} glyphs" + (summary.outliers?.let { " · ● $it to tidy" } ?: "") }
            ?: "not opened since it was listed",
        project.lastEdited?.let { "edited ${agoText(now, it)}" },
    ).joinToString(" · ")

/**
 * Projects (S01): the app's root, the only screen without a section. Each recent project is a
 * row: its name, a mono line from what S01 caches about it, and its folder, muted. A tap opens it on
 * the section it was left on; a long press shows Remove from list. The deck's left circle is hidden
 * (there is nowhere above), the toggle arc holds Recent · All, the right circle is + (a new
 * project), and the section arc is dimmed and inert until a project is open.
 *
 * The empty state (SCREENS_V1 S01) offers three ink-text choices, and only there: Start from
 * drawings, Open a font and Try the sample. Once there are projects the list stands alone, and the
 * + and the command palette's "Open a font…" are the ways in. A UFO folder is opened from under
 * Open a font, where the platform offers it, and a line says why not where it does not; a project this list has lost
 * (a new phone, a reinstall) is opened by its folder from the same place. Open a font
 * and Try the sample run the import flow, whose audit (S03) draws over this screen: the app's own
 * import flow when the router provides one ([LocalFontImport]), else one this screen hosts itself.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectsScreen(
    texture: CanvasTexture,
    onOpened: (DeckSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val workspace = LocalProjectWorkspace.current
    val scope = rememberCoroutineScope()
    val recents =
        workspace
            ?.recents
            ?.collectAsState()
            ?.value
            .orEmpty()
            .sortedByDescending { it.lastOpened }
    val open = workspace?.current?.collectAsState()?.value
    val openNewProject = com.asoc.candlepunch.ui.brief.LocalOpenNewProjectBrief.current
    val shared = LocalFontImport.current
    val own = if (shared == null) rememberFontImportController { onOpened(DeckSection.HOME) } else null
    val fontImport = shared ?: own
    var all by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<ProjectLocation?>(null) }
    var deleting by remember { mutableStateOf<RecentProject?>(null) }
    // Under "Open a font": the way back to a project this list does not hold, where the platform has a folder picker.
    val openFolder: (() -> Unit)? =
        if (workspace == null || PlatformImportSupport.chooseProjectFolder == null) {
            null
        } else {
            {
                scope.launch {
                    message =
                        openPickedProject(workspace, PlatformProjectFolderPicker(workspace), onOpened = { onOpened(DeckSection.HOME) })
                }
            }
        }
    val now = remember { Clock.System.now() }
    val shown = if (all) recents else recents.take(RECENT_COUNT)
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()

    fun create() {
        val ws = workspace ?: return
        scope.launch { message = createUntitledProject(ws, PlatformProjectFolderPicker(ws), onCreated = { openNewProject?.invoke() }) }
    }

    Box(modifier = modifier) {
        SectionScaffold(
            texture = texture,
            // The projects are above every place: with one open the places lead back into it, and none is the open one.
            section = null,
            title = "Candlepunch",
            subtitle = "Version $APP_VERSION",
            modifier = Modifier.fillMaxSize(),
            views = listOf(DeckToggle("Recent", on = !all), DeckToggle("All", on = all)),
            onView = { all = it == 1 },
            left = DeckLeft.NONE,
            right = DeckRight.PLUS,
            rightLabel = "New project",
            onRight = ::create,
            places = open != null,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(
                            rememberScrollState(),
                        ).padding(start = 18.dp, end = 18.dp, bottom = LocalDeckClearance.current),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (message != null) BasicText(text = message.orEmpty(), style = monoStyle(muted))
                if (shown.isEmpty()) {
                    BasicText(text = "No projects yet.", style = bodyStyle(fg, sizeSp = 15.0, weight = FontWeight.SemiBold))
                    if (workspace != null) ProjectChoices(texture, fontImport, openFolder, onStartFromDrawings = ::create)
                }
                for (project in shown) {
                    val keptHere = workspace?.keepsItself(project.location) == true
                    ProjectRow(
                        project = project,
                        now = now,
                        texture = texture,
                        showRemove = removing == project.location,
                        onOpen = {
                            val ws = workspace
                            if (ws != null) {
                                scope.launch {
                                    message =
                                        when (val result = ws.open(project.location)) {
                                            is OpenResult.Opened, is OpenResult.NewerFormat -> {
                                                onOpened(sectionFor(project))
                                                null
                                            }

                                            is OpenResult.NotAProject -> {
                                                "That folder holds fonts but no Candlepunch project."
                                            }

                                            is OpenResult.Damaged -> {
                                                "Could not open it: ${result.message}"
                                            }

                                            is OpenResult.StillUnsaved -> {
                                                stillUnsavedWords(result.name)
                                            }
                                        }
                                }
                            }
                        },
                        onLongPress = { removing = if (removing == project.location) null else project.location },
                        onRemove = {
                            if (keptHere) {
                                deleting = project
                            } else {
                                workspace?.let { ws -> scope.launch { ws.forget(project.location) } }
                            }
                            removing = null
                        },
                        keptHere = keptHere,
                    )
                }
            }
        }
        if (own != null) FontImportHost(controller = own, texture = texture)
        deleting?.let { project ->
            ConfirmBlock(
                texture = texture,
                message = "Delete ${project.name} from this browser? Its letters and photographs go with it, and it can't be brought back.",
                confirmLabel = "Delete",
                cancelLabel = "Keep it",
                onConfirm = {
                    deleting = null
                    workspace?.let { ws ->
                        scope.launch { message = if (ws.delete(project.location)) null else "${project.name} could not be deleted." }
                    }
                },
                onCancel = { deleting = null },
            )
        }
    }
}

private const val RECENT_COUNT = 5

/** The three ink-text choices S01's empty state offers, in the order it shows them. */
internal enum class StartChoice(
    val title: String,
) {
    DRAWINGS("Start from drawings"),
    FONT("Open a font"),
    SAMPLE("Try the sample (${BundledSampleFont.FAMILY_NAME})"),
}

/**
 * The choices S01 shows: none once there are projects ([hasProjects]), where the list stands alone; on the
 * empty state Start from drawings, and, where the import flow is available ([importAvailable]), Open a
 * font and Try the sample.
 */
internal fun startChoices(
    hasProjects: Boolean,
    importAvailable: Boolean,
): List<StartChoice> =
    when {
        hasProjects -> emptyList()
        importAvailable -> StartChoice.entries
        else -> listOf(StartChoice.DRAWINGS)
    }

/** What sits under Open a font about a UFO folder: a way to open one, or the reason there is none. */
internal sealed interface UfoFolderOption {
    data object Offered : UfoFolderOption

    data class Unavailable(
        val reason: String,
    ) : UfoFolderOption
}

internal fun ufoFolderOption(fontImport: FontImportController): UfoFolderOption =
    if (fontImport.canPickUfoFolder) {
        UfoFolderOption.Offered
    } else {
        UfoFolderOption.Unavailable(fontImport.ufoFolderUnavailableReason ?: "this platform has no folder picker.")
    }

/**
 * The ink-text choices that start a project from something the person has, on the empty state only
 * ([startChoices]): drawings, a font (with a UFO folder under it, or the reason there cannot be one) or the sample.
 */
@Composable
private fun ProjectChoices(
    texture: CanvasTexture,
    fontImport: FontImportController?,
    onOpenProjectFolder: (() -> Unit)?,
    onStartFromDrawings: () -> Unit,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (choice in startChoices(hasProjects = false, importAvailable = fontImport != null)) {
            when (choice) {
                StartChoice.DRAWINGS -> {
                    Choice(choice.title, "A new project; photograph the template sheets or draw on screen.", fg, muted, onStartFromDrawings)
                }

                StartChoice.FONT -> {
                    if (fontImport != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Choice(choice.title, "A .ttf file. Its licence is checked before anything is imported.", fg, muted) {
                                fontImport.openFont(DeckSection.HOME)
                            }
                            when (val ufo = ufoFolderOption(fontImport)) {
                                UfoFolderOption.Offered -> {
                                    BasicText(
                                        text = if (fontImport.ufoIsZipped) "or a UFO, as a .zip ›" else "or a UFO folder ›",
                                        style = bodyStyle(fg, sizeSp = 12.5, weight = FontWeight.SemiBold),
                                        modifier =
                                            Modifier
                                                .clickable {
                                                    fontImport.openUfoFolder(
                                                        DeckSection.HOME,
                                                    )
                                                }.padding(vertical = 2.dp),
                                    )
                                }

                                is UfoFolderOption.Unavailable -> {
                                    BasicText(
                                        text = "A UFO folder can't be opened here: ${ufo.reason}",
                                        style = bodyStyle(muted, sizeSp = 11.0),
                                    )
                                }
                            }
                            if (onOpenProjectFolder != null) {
                                BasicText(
                                    text = "or a Candlepunch project" + if (fontImport.ufoIsZipped) ", as a .zip ›" else "'s folder ›",
                                    style = bodyStyle(fg, sizeSp = 12.5, weight = FontWeight.SemiBold),
                                    modifier = Modifier.clickable(onClick = onOpenProjectFolder).padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                StartChoice.SAMPLE -> {
                    if (fontImport != null) {
                        Choice(choice.title, "The font this app ships with, opened as a project of your own.", fg, muted) {
                            fontImport.trySample(DeckSection.HOME)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(
    title: String,
    hint: String,
    fg: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(text = "$title ›", style = bodyStyle(fg, sizeSp = 15.0, weight = FontWeight.SemiBold))
        BasicText(text = hint, style = bodyStyle(muted, sizeSp = 12.0))
    }
}

/**
 * One project: its name, a mono line from what S01 caches about it, and its folder, muted. A long press offers Remove from list, or, for a project
 * the browser itself keeps ([keptHere]), to delete it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectRow(
    project: RecentProject,
    now: Instant,
    texture: CanvasTexture,
    showRemove: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onRemove: () -> Unit,
    keptHere: Boolean = false,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onLongClickLabel = if (keptHere) "Delete" else "Remove", onClick = onOpen, onLongClick = onLongPress)
                .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        BasicText(text = project.name, style = bodyStyle(fg, sizeSp = 15.0, weight = FontWeight.SemiBold))
        BasicText(text = summaryLine(project, now), style = monoStyle(fg, sizeSp = 9.5))
        BasicText(text = locationText(project.location), style = bodyStyle(muted, sizeSp = 11.0))
        if (showRemove) {
            BasicText(
                text = if (keptHere) "Delete from this browser ›" else "Remove from list ›",
                style = bodyStyle(texture.accent.toColor(), weight = FontWeight.SemiBold),
                modifier = Modifier.combinedClickable(onClick = onRemove).padding(vertical = 6.dp),
            )
        }
    }
}

/** The section a project was left on, or Home when it has no resume point or the name is unknown. */
fun sectionFor(project: RecentProject): DeckSection =
    DeckSection.entries.firstOrNull { it.name.equals(project.resume?.section, ignoreCase = true) } ?: DeckSection.HOME
