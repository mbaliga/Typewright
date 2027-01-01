// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.RecentProject
import com.asoc.candlepunch.project.letterCount
import com.asoc.candlepunch.ui.brief.bodyStyle
import com.asoc.candlepunch.ui.brief.monoStyle
import com.asoc.candlepunch.ui.capture.LocalFileExporter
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
import com.asoc.candlepunch.ui.project.saveACopy
import com.asoc.candlepunch.ui.project.stillUnsavedWords
import com.asoc.candlepunch.ui.settings.APP_VERSION
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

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
        is ProjectLocation.BrowserHandle -> if (location.key.startsWith("browser:")) ONLY_HERE else "a folder you chose"
        is ProjectLocation.InMemory -> "held in memory only"
    }

/** Said of a project that is nowhere but in the browser, which can be told to forget it. */
private const val ONLY_HERE = "only in this browser; save a copy to keep it safe"

/** The row's mono line: what the project holds, from the summary S01 caches, and when it was last edited. */
fun summaryLine(
    project: RecentProject,
    now: Instant,
): String =
    listOfNotNull(
        project.summary?.let { summary -> counted(summary.glyphs, "letter") + (summary.outliers?.let { " · ● $it to tidy" } ?: "") }
            ?: "not opened since it was listed",
        project.lastEdited?.let { "edited ${agoText(now, it)}" },
    ).joinToString(" · ")

/**
 * Projects (S01): the app's root, the only screen without a section. Each recent project is a row: its name, a mono line from what S01 caches
 * about it, and its folder, muted. A tap opens it on the section it was left on; the cross at its end takes it off the list, or deletes it
 * where the app itself keeps it, after a question. The deck's left circle is hidden (there is nowhere above), the toggle arc holds
 * Recent · All, the right circle is + (a new project), and the section arc is dimmed and inert until a project is open.
 *
 * Under the list, and alone when it is empty, are the ways to start from something the person has: drawings, a font, a UFO, a project this
 * list has lost (a new phone, a reinstall, a copy) and the sample, with a copy of the open project to save beside them. They are what a person
 * looks for here, whether it is the first project or the tenth. Where a platform cannot open a UFO folder, a line says why. Opening a font and
 * the sample run the import flow, whose audit (S03) draws over this screen: the app's own import flow when the router provides one
 * ([LocalFontImport]), else one this screen hosts itself.
 */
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
    // The list keeps what it last counted; the open font is counted as it is now, as its own pages count it.
    val openLetters =
        open
            ?.state
            ?.collectAsState()
            ?.value
            ?.font
            ?.letterCount()
    val openNewProject = com.asoc.candlepunch.ui.brief.LocalOpenNewProjectBrief.current
    val shared = LocalFontImport.current
    val own = if (shared == null) rememberFontImportController { onOpened(DeckSection.HOME) } else null
    val fontImport = shared ?: own
    val exporter = LocalFileExporter.current
    var all by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<RecentProject?>(null) }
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
            views = if (recents.size > RECENT_COUNT) listOf(DeckToggle("Recent", on = !all), DeckToggle("All", on = all)) else emptyList(),
            onView = { all = it == 1 },
            left = DeckLeft.NONE,
            right = DeckRight.PLUS,
            rightLabel = "New font",
            onRight = ::create,
            places = open != null,
        ) {
            FirstOrList(first = shown.isEmpty()) {
                if (message != null) BasicText(text = message.orEmpty(), style = monoStyle(muted))
                if (shown.isEmpty()) {
                    BasicText(text = "No fonts yet.", style = bodyStyle(fg, sizeSp = 15.0, weight = FontWeight.SemiBold))
                }
                for (project in shown) {
                    val keptHere = workspace?.keepsItself(project.location) == true
                    val isOpen = project.location == open?.store?.location
                    val summary = project.summary?.let { if (isOpen && openLetters != null) it.copy(glyphs = openLetters) else it }
                    ProjectRow(
                        project = project.copy(summary = summary),
                        now = now,
                        texture = texture,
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
                        onRemove = { removing = project },
                        keptHere = keptHere,
                    )
                }
                if (workspace != null) {
                    ProjectChoices(
                        texture,
                        fontImport,
                        openFolder,
                        onStartFromDrawings = ::create,
                        copyOf =
                            open
                                ?.state
                                ?.collectAsState()
                                ?.value
                                ?.meta
                                ?.manifest
                                ?.name,
                        onSaveCopy = { open?.let { session -> scope.launch { message = saveACopy(session, exporter) } } },
                    )
                }
            }
        }
        if (own != null) FontImportHost(controller = own, texture = texture)
        removing?.let { project ->
            val keptHere = workspace?.keepsItself(project.location) == true
            ConfirmBlock(
                texture = texture,
                message =
                    if (keptHere) {
                        "Delete ${project.name} from this browser? Its letters and photographs go with it, and it can't be brought back."
                    } else {
                        "Take ${project.name} off this list? Its files stay where they are, and you can open it again from there."
                    },
                confirmLabel = if (keptHere) "Delete" else "Take it off",
                cancelLabel = "Keep it",
                onConfirm = {
                    removing = null
                    workspace?.let { ws ->
                        scope.launch {
                            if (keptHere) {
                                message =
                                    when (ws.delete(project.location)) {
                                        ProjectWorkspace.Deletion.DONE -> {
                                            null
                                        }

                                        ProjectWorkspace.Deletion.OPEN_ELSEWHERE -> {
                                            "${project.name} is open in another window. Close it there first."
                                        }

                                        ProjectWorkspace.Deletion.FAILED -> {
                                            "${project.name} could not be deleted."
                                        }
                                    }
                            } else {
                                ws.forget(project.location)
                            }
                        }
                    }
                },
                onCancel = { removing = null },
            )
        }
    }
}

/** The list at the top left, where a list belongs; before there is one, a wide page has what to begin with in its middle. */
@Composable
private fun FirstOrList(
    first: Boolean,
    content: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val middle = first && maxWidth >= MIDDLE_FROM_DP.dp
    val above = ((maxHeight - LocalDeckClearance.current) / 6).coerceAtLeast(0.dp)
    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalDeckClearance.current),
        contentAlignment = if (middle) Alignment.TopCenter else Alignment.TopStart,
    ) {
        Column(
            modifier =
                Modifier
                    .padding(horizontal = 18.dp)
                    .padding(top = if (middle) above else 0.dp)
                    .then(if (middle) Modifier.widthIn(max = 420.dp) else Modifier.fillMaxWidth()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

private const val RECENT_COUNT = 5
private const val FROM_AN_EDITOR = "Open a font from another editor"

/** The ways S01 offers to start from something the person has, in the order it shows them. */
internal enum class StartChoice(
    val title: String,
) {
    DRAWINGS("Make a new font"),
    FONT("Open a font"),
    SAMPLE("Try the sample (${BundledSampleFont.FAMILY_NAME})"),
}

/** The choices S01 shows: always Start from drawings, and, where the import flow is available ([importAvailable]), Open a font and the sample. */
internal fun startChoices(importAvailable: Boolean): List<StartChoice> =
    if (importAvailable) StartChoice.entries else listOf(StartChoice.DRAWINGS)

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
 * The ink-text choices that start a project from something the person has ([startChoices]): drawings, a font (with a UFO under it, or the reason
 * there cannot be one, and a project from somewhere else) or the sample; and, with [copyOf] open, a copy of it to keep. Each says in a line
 * what it is for, for a person who sees it for the first time.
 */
@Composable
private fun ProjectChoices(
    texture: CanvasTexture,
    fontImport: FontImportController?,
    onOpenProjectFolder: (() -> Unit)?,
    onStartFromDrawings: () -> Unit,
    copyOf: String?,
    onSaveCopy: () -> Unit,
) {
    val muted = texture.muted.toColor()

    @Composable
    fun choice(
        title: String,
        hint: String,
        onClick: () -> Unit,
    ) = Choice(title, hint, texture, onClick)

    Column {
        for (start in startChoices(importAvailable = fontImport != null)) {
            when (start) {
                StartChoice.DRAWINGS -> {
                    choice(start.title, "Draw the letters here, or on paper and photograph them.", onStartFromDrawings)
                }

                StartChoice.FONT -> {
                    if (fontImport != null) {
                        choice(start.title, "A .ttf file. Its licence is checked before anything is imported.") {
                            fontImport.openFont(DeckSection.HOME)
                        }
                        when (val ufo = ufoFolderOption(fontImport)) {
                            UfoFolderOption.Offered -> {
                                val zipped = fontImport.ufoIsZipped
                                val title = if (zipped) "$FROM_AN_EDITOR (UFO, as a .zip)" else "$FROM_AN_EDITOR (UFO folder)"
                                val how = "Glyphs, RoboFont and FontForge can save these." + if (zipped) " Zip the folder first." else ""
                                choice(title, how) {
                                    fontImport.openUfoFolder(DeckSection.HOME)
                                }
                            }

                            is UfoFolderOption.Unavailable -> {
                                BasicText(
                                    text = "A UFO folder can't be opened here: ${ufo.reason}",
                                    style = bodyStyle(muted, sizeSp = 11.0),
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                        if (onOpenProjectFolder != null) {
                            val zipped = if (fontImport.ufoIsZipped) ", as a .zip" else ""
                            choice(
                                "Open a Candlepunch project$zipped",
                                "One that isn't on this list, or a copy you saved.",
                                onOpenProjectFolder,
                            )
                        }
                    }
                }

                StartChoice.SAMPLE -> {
                    if (fontImport != null) {
                        choice(start.title, "The font this app ships with, opened as a project of your own.") {
                            fontImport.trySample(DeckSection.HOME)
                        }
                    }
                }
            }
        }
        if (copyOf != null) choice("Save a copy of $copyOf", "The whole project in one .zip.", onSaveCopy)
    }
}

@Composable
private fun Choice(
    title: String,
    hint: String,
    texture: CanvasTexture,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .fingerHigh()
                .padding(vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(text = "$title ›", style = bodyStyle(texture.fg.toColor(), sizeSp = 15.0, weight = FontWeight.SemiBold))
        BasicText(text = hint, style = bodyStyle(texture.muted.toColor(), sizeSp = 12.0))
    }
}

/**
 * One project: its name, a mono line from what S01 caches about it, and its folder, muted. The cross at its end takes it off the list, or
 * deletes a project the browser itself keeps ([keptHere]); a long press does the same.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectRow(
    project: RecentProject,
    now: Instant,
    texture: CanvasTexture,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    keptHere: Boolean = false,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val removeLabel = if (keptHere) "Delete ${project.name}" else "Take ${project.name} off the list"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .combinedClickable(onLongClickLabel = removeLabel, onClick = onOpen, onLongClick = onRemove)
                    .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            BasicText(text = project.name, style = bodyStyle(fg, sizeSp = 15.0, weight = FontWeight.SemiBold))
            BasicText(text = summaryLine(project, now), style = monoStyle(fg, sizeSp = 9.5))
            BasicText(text = locationText(project.location), style = bodyStyle(muted, sizeSp = 11.0))
        }
        RemoveCross(removeLabel, texture, onRemove)
    }
}

/** The section a project was left on, or Home when it has no resume point or the name is unknown. */
fun sectionFor(project: RecentProject): DeckSection =
    DeckSection.entries.firstOrNull { it.name.equals(project.resume?.section, ignoreCase = true) } ?: DeckSection.HOME
