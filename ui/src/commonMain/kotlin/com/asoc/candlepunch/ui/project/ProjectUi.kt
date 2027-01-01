// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.project.AppConfigStore
import com.asoc.candlepunch.project.Brief
import com.asoc.candlepunch.project.BriefSource
import com.asoc.candlepunch.project.CreateResult
import com.asoc.candlepunch.project.InMemoryProjectStore
import com.asoc.candlepunch.project.NewMaster
import com.asoc.candlepunch.project.NewProjectSpec
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.ProjectState
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.ProjectZip
import com.asoc.candlepunch.project.SaveStatus
import com.asoc.candlepunch.project.SessionEnvironment
import com.asoc.candlepunch.project.StorageProvider
import com.asoc.candlepunch.project.StoreLookup
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The P11 WP5 stopgap wiring (docs/PROJECT_MODEL.md §13 "The thinnest non-visual wiring"): a
// ProjectWorkspace instance reachable from com.asoc.candlepunch.ui.CandlepunchApp, desktop and web
// only, with no real folder picker or platform storage behind it yet -- WP3's
// DesktopStorageProvider/DesktopFolderPicker/WebFolderPicker are not in this worktree. Every type
// in this file is a plain, honestly in-memory fallback so the real ProjectWorkspace path (create,
// open, save, close) compiles and runs end to end without blocking on WP3; a real picker or store
// replaces these without the command palette entries themselves changing, since they only ever
// call through ProjectWorkspace and ProjectFolderPicker.

/** The open project's session, if any -- provided once, near the root, by [com.asoc.candlepunch.ui.CandlepunchApp]. Null in any composition that never provides it (every existing screenshot test), so nothing downstream needs to change to keep behaving exactly as it did with no project open. */
val LocalProjectWorkspace: ProvidableCompositionLocal<ProjectWorkspace?> = staticCompositionLocalOf { null }

/** Whether the current platform can transfer a project as a `.zip` (web's in-memory mode, docs/PROJECT_MODEL.md §13's palette table); false anywhere that isn't provided. */
val LocalZipTransferSupported: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

/** The in-memory root every [InMemoryProjectFolderPicker] creates new projects inside, since there is no real folder to choose one within yet. */
val IN_MEMORY_WORKSPACE_ROOT: ProjectLocation.InMemory = ProjectLocation.InMemory("workspace")

/**
 * Where "New project…"/"Open project…" get a folder from (docs/PROJECT_MODEL.md §13's palette
 * table). The command palette entries call only through this interface, never a concrete picker,
 * so a real one (WP3) drops in without touching [com.asoc.candlepunch.ui.glass.CommandPalette].
 */
interface ProjectFolderPicker {
    /** A parent folder for a new project, or null if the person cancelled (or no real picker exists to ask). */
    suspend fun pickNewProjectParent(): ProjectLocation?

    /** An existing project's folder to open, or null if the person cancelled (or there is nothing to open). */
    suspend fun pickProjectToOpen(): ProjectLocation?
}

/**
 * The only [ProjectFolderPicker] this worktree has: no real folder browser (WP3's
 * `DesktopFolderPicker`/`AndroidFolderPicker`/`WebFolderPicker` are not landed here yet), so
 * [pickNewProjectParent] always resolves to [IN_MEMORY_WORKSPACE_ROOT] and [pickProjectToOpen]
 * reopens whichever project [workspace] most recently touched -- real [ProjectWorkspace] calls on
 * real (if in-memory) storage, not a faked result, so "New project…"/"Open project…" stay
 * testable end to end rather than being stubbed out as simply unavailable (CLAUDE.md law 4: a
 * stub says so, and every palette result string here does).
 */
class InMemoryProjectFolderPicker(
    private val workspace: ProjectWorkspace,
) : ProjectFolderPicker {
    override suspend fun pickNewProjectParent(): ProjectLocation = IN_MEMORY_WORKSPACE_ROOT

    override suspend fun pickProjectToOpen(): ProjectLocation? =
        workspace.recents.value
            .maxByOrNull { it.lastOpened }
            ?.location
}

/** An [AppConfigStore] held in memory: this worktree's fallback for recents until a real platform config store (WP3) is wired in. */
class InMemoryAppConfigStore : AppConfigStore {
    private val mutex = Mutex()
    private val files = mutableMapOf<String, ByteArray>()

    override suspend fun read(name: String): ByteArray? = mutex.withLock { files[name]?.copyOf() }

    override suspend fun writeAtomic(
        name: String,
        bytes: ByteArray,
    ) {
        mutex.withLock { files[name] = bytes.copyOf() }
    }
}

/**
 * A [StorageProvider] over [InMemoryProjectStore]s, keyed by the child location it minted for
 * them: this worktree's fallback until real platform storage (WP3) is wired in. [createChild]
 * always returns the *same* location for the same (parent, name) pair, so creating "Untitled"
 * twice inside the same parent finds the first attempt's own files still there -- the same
 * "already exists" signal real storage would give, which is what lets a caller retry "Untitled 2".
 */
class InMemoryStorageProvider : StorageProvider {
    private val stores = mutableMapOf<ProjectLocation, InMemoryProjectStore>()

    override suspend fun storeFor(location: ProjectLocation): StoreLookup {
        val store = stores[location] ?: return StoreLookup.Missing
        return StoreLookup.Available(store)
    }

    override suspend fun createChild(
        parent: ProjectLocation,
        name: String,
    ): ProjectLocation {
        val parentName = (parent as? ProjectLocation.InMemory)?.name ?: IN_MEMORY_WORKSPACE_ROOT.name
        val location = ProjectLocation.InMemory("$parentName/$name")
        stores.getOrPut(location) { InMemoryProjectStore(location.name) }
        return location
    }
}

/**
 * A plain, non-`@Composable` [ProjectWorkspace] factory, usable both from a composable's
 * `remember` block ([rememberProjectWorkspace]) and from a platform's own `main()` (app-desktop,
 * app-web) so that entry point can hold the same instance for its own lifecycle hooks (window
 * close, tab visibility) without reaching back into Compose for it.
 */
fun createProjectWorkspace(
    scope: CoroutineScope,
    io: CoroutineDispatcher = Dispatchers.Default,
    storage: StorageProvider = InMemoryStorageProvider(),
    config: AppConfigStore = InMemoryAppConfigStore(),
): ProjectWorkspace = ProjectWorkspace(storage, config, outlierCount = ::outliersIn) { SessionEnvironment(scope = scope, io = io) }

/** How many of [state]'s glyphs are node-economy outliers against the project's style class, or null when that cannot be measured. */
private fun outliersIn(state: ProjectState): Int? {
    val master = state.font.defaultMaster ?: return null
    return projectEconomy(state.meta.manifest, ProjectFont.of(master))?.outliers
}

/** [createProjectWorkspace], remembered for the composition's lifetime -- [com.asoc.candlepunch.ui.CandlepunchApp]'s own default when no platform `main()` supplies one. */
@Composable
fun rememberProjectWorkspace(): ProjectWorkspace {
    val scope = rememberCoroutineScope()
    return remember { createProjectWorkspace(scope) }
}

/** [status] as the header's own mono slot shows it (docs/PROJECT_MODEL.md §13: "`<name> · saved/saving/in this tab only`"). [inBrowser] says that the browser alone keeps it, which goes when its data is cleared. */
fun saveStatusWord(
    status: SaveStatus,
    inBrowser: Boolean = false,
): String =
    when (status) {
        is SaveStatus.Clean, is SaveStatus.Saved -> if (inBrowser) "saved in this browser" else "saved"
        is SaveStatus.Pending, is SaveStatus.Saving -> "saving"
        is SaveStatus.TabOnly -> "in this tab only"
        is SaveStatus.Failed -> "save failed"
        is SaveStatus.Conflict -> "save conflict"
        is SaveStatus.ReadOnly -> "read-only"
    }

/** The lines the printed Latin sheets are drawn between, which a new font starts with, so that a letter drawn on paper and one drawn on screen are one size. A test holds them to the sheets. */
internal const val SHEET_TOP = 700
internal const val SHEET_X_HEIGHT = 500
internal const val SHEET_DESCENDER = -210

/** The room a new font's lines of text take, above and below: 120% of the em, what Google Fonts asks for at the least. It is not where letters are drawn to. */
internal const val LINE_TOP = 950
internal const val LINE_BOTTOM = -250

/** A blank new project's spec: its name, Regular, 1000 units to the em and the heights of the printed sheets, with room between lines; nothing else is filled in (docs/PROJECT_MODEL.md §13's palette table). */
fun blankNewProjectSpec(name: String): NewProjectSpec =
    NewProjectSpec(
        name = name,
        brief = Brief(source = BriefSource.BLANK),
        scripts = listOf(BLANK_PROJECT_SCRIPT),
        masters =
            listOf(
                NewMaster(
                    ufo =
                        UfoProject(
                            fontInfo =
                                UfoFontInfo(
                                    familyName = name,
                                    styleName = "Regular",
                                    unitsPerEm = 1000,
                                    ascender = SHEET_TOP,
                                    capHeight = SHEET_TOP,
                                    xHeight = SHEET_X_HEIGHT,
                                    descender = SHEET_DESCENDER,
                                    openTypeHheaAscender = LINE_TOP,
                                    openTypeHheaDescender = LINE_BOTTOM,
                                    openTypeHheaLineGap = 0,
                                    openTypeOS2TypoAscender = LINE_TOP,
                                    openTypeOS2TypoDescender = LINE_BOTTOM,
                                    openTypeOS2TypoLineGap = 0,
                                    // Windows then reads the same line spacing as everything else.
                                    other = listOf("openTypeOS2Selection" to PlistValue.PArray(listOf(PlistValue.PInteger(7)))),
                                ),
                            glyphs = emptyList(),
                        ),
                ),
            ),
    )

/**
 * "New project…": a folder from [picker], then `Untitled/` inside it -- retried as `Untitled 2`,
 * `Untitled 3`, … on a name clash (S02 semantics, docs/PROJECT_MODEL.md §13's palette table:
 * "creates Untitled/ inside; name clash gives Untitled 2"). Returns the command palette's own
 * result-line text.
 *
 * [onCreated] runs only once a project is actually created, never on a cancelled picker or a
 * refused folder: "New project…" creates the project, then opens the Brief on S02's second step --
 * the Brief's Style and Use doors, laid out as the canvas's `NewProject` board.
 */
suspend fun createUntitledProject(
    workspace: ProjectWorkspace,
    picker: ProjectFolderPicker,
    onCreated: (() -> Unit)? = null,
): String =
    try {
        createUntitledProjectIn(workspace, picker, onCreated)
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        // A storage that cannot make the folder says so here instead of taking the app down.
        "New project…: could not create the project (${error.message ?: error::class.simpleName})."
    }

private suspend fun createUntitledProjectIn(
    workspace: ProjectWorkspace,
    picker: ProjectFolderPicker,
    onCreated: (() -> Unit)?,
): String {
    val parent = picker.pickNewProjectParent() ?: return "New project…: no folder was chosen."
    for (suffix in 1..MAX_UNTITLED_ATTEMPTS) {
        val name = if (suffix == 1) "Untitled" else "Untitled $suffix"
        when (val result = workspace.create(parent, blankNewProjectSpec(name))) {
            is CreateResult.Created -> {
                onCreated?.invoke()
                return "New project…: created \"$name\"."
            }

            // "Untitled" (or "Untitled N") is already taken; loop around to try the next name.
            is CreateResult.NotEmpty -> {
                Unit
            }

            is CreateResult.NotWritable -> {
                return "New project…: ${result.message}"
            }

            is CreateResult.StillUnsaved -> {
                return "New project…: ${stillUnsavedWords(result.name)}"
            }
        }
    }
    return "New project…: too many existing \"Untitled\" projects."
}

/**
 * The platform's own folder for new projects: where the build keeps them (a disk folder on a computer, a
 * folder the person grants on Android, memory in a browser tab), asked for when the platform has to ask.
 * [pickProjectToOpen] asks for the folder of a project the person already has, where the platform has a folder
 * picker ([com.asoc.candlepunch.ui.imports.PlatformImportSupport.chooseProjectFolder]); where it has none it reopens
 * the project touched last, as [InMemoryProjectFolderPicker] does.
 */
class PlatformProjectFolderPicker(
    private val workspace: ProjectWorkspace,
) : ProjectFolderPicker {
    override suspend fun pickNewProjectParent(): ProjectLocation? {
        val destination =
            com.asoc.candlepunch.ui.imports.PlatformImportSupport.destination
        return destination.parentFolder() ?: destination.chooseParentFolder()
    }

    override suspend fun pickProjectToOpen(): ProjectLocation? {
        val choose = com.asoc.candlepunch.ui.imports.PlatformImportSupport.chooseProjectFolder
        return if (choose != null) {
            choose()
        } else {
            workspace.recents.value
                .maxByOrNull { it.lastOpened }
                ?.location
        }
    }
}

/**
 * "Open project…": a location from [picker], then [ProjectWorkspace.open] on it, which closes the project that was open only
 * once the new one has opened, so a folder that holds no project leaves the app as it was. [onOpened] runs when one is open.
 * Returns the command palette's own result-line text.
 */
suspend fun openPickedProject(
    workspace: ProjectWorkspace,
    picker: ProjectFolderPicker,
    onOpened: () -> Unit = {},
): String {
    val location =
        try {
            picker.pickProjectToOpen()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (refused: IllegalArgumentException) {
            return "Open project…: ${refused.message}"
        } catch (error: Exception) {
            return "Open project…: the folder picker could not be shown (${error.message ?: error::class.simpleName})."
        } ?: return "Open project…: nothing to open yet."
    return when (val result = workspace.open(location)) {
        is OpenResult.Opened -> {
            onOpened()
            "Open project…: opened \"${result.session.state.value.meta.manifest.name}\"."
        }

        is OpenResult.NewerFormat -> {
            onOpened()
            "Open project…: opened read-only (saved by a newer Candlepunch)."
        }

        is OpenResult.NotAProject -> {
            "Open project…: that folder has no Candlepunch project in it."
        }

        is OpenResult.Damaged -> {
            "Open project…: ${result.message}"
        }

        is OpenResult.StillUnsaved -> {
            "Open project…: ${stillUnsavedWords(result.name)}"
        }
    }
}

/** "Save now": flushes the open project, if any. Returns the command palette's own result-line text. */
suspend fun saveProjectNow(workspace: ProjectWorkspace): String {
    val session = workspace.current.value ?: return "Save now: no project is open."
    workspace.flush()
    return "Save now: ${saveStatusWord(session.saveStatus.value)}."
}

/** "Close project": closes the open project, if any. Returns the command palette's own result-line text. */
suspend fun closeCurrentProject(workspace: ProjectWorkspace): String {
    val open = workspace.current.value ?: return "Close project: no project is open."
    val name = open.state.value.meta.manifest.name
    return if (workspace.closeCurrent()) "Close project: closed." else "Close project: ${stillUnsavedWords(name)}"
}

/** Why the open project was not left: its last changes could not be saved, and the person chose to stay with them. */
internal fun stillUnsavedWords(name: String): String = "$name has changes that could not be saved, so it stays open."

/** [session]'s own files as a zip ([ProjectSession.buildSnapshot], [ProjectZip.write], uncompressed), handed to [exporter]. */
internal suspend fun exportProjectZip(
    session: ProjectSession,
    exporter: FileExporter,
): ExportOutcome {
    val bytes = ProjectZip.write(session.buildSnapshot(includeBuild = false, withKeptFiles = true), root = "", deflate = null)
    return exporter.export("${session.state.value.meta.manifest.name}.zip", "application/zip", bytes)
}

/** Saves a copy of [session]'s project wherever the platform puts files, and answers with the line that says what came of it. */
internal suspend fun saveACopy(
    session: ProjectSession,
    exporter: FileExporter,
): String =
    when (val outcome = exportProjectZip(session, exporter)) {
        is ExportOutcome.Saved -> "The copy is saved ${outcome.where}."
        is ExportOutcome.Handed -> outcome.sentence
        ExportOutcome.Cancelled -> "No copy was saved."
        is ExportOutcome.Failed -> "No copy was saved. ${outcome.message}"
    }

/**
 * "Download project (.zip)": the open project's own files as a zip ([ProjectSession.buildSnapshot], [ProjectZip.write],
 * uncompressed), handed to [exporter], which in the browser is a download. Nothing is sent anywhere.
 */
suspend fun downloadProjectZip(
    workspace: ProjectWorkspace,
    exporter: FileExporter,
): String {
    val session = workspace.current.value ?: return "Download project (.zip): no project is open."
    return when (val outcome = exportProjectZip(session, exporter)) {
        is ExportOutcome.Saved -> "Download project (.zip): saved ${outcome.where}."
        is ExportOutcome.Handed -> outcome.sentence
        ExportOutcome.Cancelled -> "Download project (.zip): cancelled."
        is ExportOutcome.Failed -> "Download project (.zip): not saved. ${outcome.message}"
    }
}

private const val BLANK_PROJECT_SCRIPT = "Latn"
private const val MAX_UNTITLED_ATTEMPTS = 1_000
