// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Instant

/** J5's resume point: which room, master and glyph to reopen on (docs/PROJECT_MODEL.md §5.4). */
data class ResumePoint(
    val section: String,
    val master: String?,
    val glyph: String?,
)

/**
 * S01's row cache for one recent project; the project itself stays the source of truth. [outliers]
 * is null when nothing measured it: the workspace has no node-economy corpus of its own, so the app
 * hands it a counter (the `outlierCount` of [ProjectWorkspace]) and a build without one shows no
 * count rather than a zero.
 */
data class ProjectSummary(
    val glyphs: Int,
    val outliers: Int?,
    val styleClass: String?,
)

/** How many letters the font has, each counted once however many weights it is drawn in. A space is none: it came by itself. */
fun FontState.letterCount(): Int =
    masters
        .flatMapTo(HashSet()) { master ->
            master.ufo.glyphs
                .filter { glyph -> glyph.unicodes.none { it == SPACE || it == NO_BREAK_SPACE } }
                .map { it.name }
        }.size

private const val SPACE = 0x20
private const val NO_BREAK_SPACE = 0xA0

/** One entry of `recent-projects.json`. */
data class RecentProject(
    val location: ProjectLocation,
    val name: String,
    val lastOpened: Instant,
    val lastEdited: Instant?,
    val resume: ResumePoint?,
    val summary: ProjectSummary?,
)

/**
 * The current session plus the app's recent projects (docs/PROJECT_MODEL.md §4 "Workspace",
 * §5.4). Owns at most one open [ProjectSession] at a time; opening or creating another first
 * leaves the previous one for the caller to have closed (this class does not close it for you,
 * so a caller that wants a clean handoff calls [closeCurrent] first).
 */
class ProjectWorkspace(
    private val storage: StorageProvider,
    private val config: AppConfigStore,
    private val outlierCount: (ProjectState) -> Int? = { null },
    private val env: () -> SessionEnvironment,
) {
    /** The app's own small config files (recent projects, settings, themes), outside any project. */
    val appConfig: AppConfigStore get() = config

    private val currentFlow = MutableStateFlow<ProjectSession?>(null)
    val current: StateFlow<ProjectSession?> = currentFlow.asStateFlow()

    private val recentsFlow = MutableStateFlow<List<RecentProject>>(emptyList())
    val recents: StateFlow<List<RecentProject>> = recentsFlow.asStateFlow()

    private val recentsMutex = Mutex()

    /**
     * Asked before a project is left whose last changes cannot be saved: true lets them go. The app sets it to a question on screen. With nobody
     * to ask, the project stays open.
     */
    var mayLeaveUnsaved: suspend (ProjectSession) -> Boolean = { false }

    /** Opens the project remembered as last opened, or null if there is none or it fails to look up. */
    suspend fun reopenLast(): OpenResult? {
        val list = loadRecents()
        val index = list.lastOpen ?: return null
        val entry = list.projects.getOrNull(index) ?: return null
        return open(entry.location)
    }

    /**
     * Opens the project at [location]; on success it becomes [current], its recents entry is updated, and the project it
     * replaces is saved and closed. A project that is open already is answered as it is, undo history and all: opening it
     * a second time would find its own write lease and come back read-only. One that is open only to look at is opened again, since what kept
     * it from being changed (another window, a disc that was not in) may be gone.
     */
    suspend fun open(location: ProjectLocation): OpenResult {
        currentFlow.value?.takeIf { it.store.location == location && it.readOnly == null }?.let { return OpenResult.Opened(it) }
        if (!readyToLeave()) return OpenResult.StillUnsaved(currentName())
        val store =
            when (val lookup = storage.storeFor(location)) {
                is StoreLookup.Available -> lookup.store

                is StoreLookup.Missing -> return OpenResult.Damaged(displayNameOf(location), "The project's folder was moved or deleted.")

                is StoreLookup.PermissionNeeded -> return OpenResult.Damaged(
                    displayNameOf(location),
                    "Access to this project needs to be granted again.",
                )
            }
        val result = ProjectSession.open(store, env())
        sessionOf(result)?.let { session ->
            replaceCurrent(session)
            rememberOpened(location, session)
        }
        return result
    }

    /**
     * Runs [prepare] on the store at [location], then opens that folder as a project: how a folder
     * that holds a UFO but no `candlepunch.json` is adopted in place (the import writes the project
     * files, then this opens it). A [location] with no store, or one that needs permission again, answers
     * [OpenResult.Damaged] without running [prepare]. Whatever [prepare] throws is passed on to the caller.
     */
    suspend fun openAfterPreparing(
        location: ProjectLocation,
        prepare: suspend (ProjectStore) -> Unit,
    ): OpenResult {
        if (!readyToLeave()) return OpenResult.StillUnsaved(currentName())
        when (val lookup = storage.storeFor(location)) {
            is StoreLookup.Available -> {
                prepare(lookup.store)
            }

            is StoreLookup.Missing -> {
                return OpenResult.Damaged(displayNameOf(location), "The folder was moved or deleted.")
            }

            is StoreLookup.PermissionNeeded -> {
                return OpenResult.Damaged(displayNameOf(location), "Access to this folder needs to be granted again.")
            }
        }
        return open(location)
    }

    /**
     * Makes `<name>/` inside [parent], lets [prepare] write a project into it, and opens it, for a project that begins as files somebody already
     * has. Null when a folder of that name already holds something, and then nothing is written. A [prepare] that throws leaves the folder empty.
     */
    suspend fun createAfterPreparing(
        parent: ProjectLocation,
        name: String,
        prepare: suspend (ProjectStore) -> Unit,
    ): OpenResult? {
        if (!readyToLeave()) return OpenResult.StillUnsaved(currentName())
        val location = storage.createChild(parent, name)
        val store =
            (storage.storeFor(location) as? StoreLookup.Available)?.store
                ?: return OpenResult.Damaged(name, "Could not open the new project's folder.")
        if (store.list().isNotEmpty()) return null
        try {
            prepare(store)
        } catch (e: Throwable) {
            withContext(NonCancellable) {
                for (path in runCatching { store.list() }.getOrDefault(emptyList())) runCatching { store.delete(path) }
            }
            throw e
        }
        return open(location)
    }

    /** Creates `<spec.name>/` inside [parent] and opens it; on success it becomes [current], is added to recents, and the project it replaces is saved and closed. */
    suspend fun create(
        parent: ProjectLocation,
        spec: NewProjectSpec,
    ): CreateResult {
        if (!readyToLeave()) return CreateResult.StillUnsaved(currentName())
        val childLocation = storage.createChild(parent, spec.name)
        val store =
            when (val lookup = storage.storeFor(childLocation)) {
                is StoreLookup.Available -> lookup.store
                else -> return CreateResult.NotWritable("Could not open the new project's folder.")
            }
        val result = ProjectSession.create(store, spec, env())
        if (result is CreateResult.Created) {
            replaceCurrent(result.session)
            rememberOpened(childLocation, result.session)
        }
        return result
    }

    /** Opens [files] (a web `.zip` unpacked in memory) as an in-memory, tab-only project. Never added to recents. */
    suspend fun openInMemory(
        files: Map<String, ByteArray>,
        name: String,
    ): OpenResult {
        if (!readyToLeave()) return OpenResult.StillUnsaved(currentName())
        val store = InMemoryProjectStore(name, files)
        val result = ProjectSession.open(store, env())
        sessionOf(result)?.let { replaceCurrent(it) }
        return result
    }

    /** Flushes the current session, if any. */
    suspend fun flush() {
        currentFlow.value?.flush()
    }

    /**
     * Saves the open project and answers whether it can be left: yes when nothing in it is unsaved, and otherwise what [mayLeaveUnsaved] says.
     * Every way out of a project passes here first, the window's close button included.
     */
    suspend fun readyToLeave(): Boolean {
        val session = currentFlow.value ?: return true
        // Twice, because an edit can land while the first save runs.
        repeat(2) { if (session.hasUnsavedWork) session.flush() }
        return !session.hasUnsavedWork || mayLeaveUnsaved(session)
    }

    /** Closes the current session (saving first) and clears [current]; false, with nothing closed, when [readyToLeave] says no. */
    suspend fun closeCurrent(): Boolean {
        val session = currentFlow.value ?: return true
        if (!readyToLeave()) return false
        rememberEdited(session)
        closeAsItIs()
        return true
    }

    /** Closes the open project without asking about anything unsaved, for a project that was only half made. */
    internal suspend fun closeAsItIs() {
        currentFlow.value?.close()
        currentFlow.value = null
    }

    /** Records [resume] against the current session's recents entry, so a copy of the project reopens on Home (D4) but this one resumes where it was. */
    suspend fun rememberResume(resume: ResumePoint) {
        val session = currentFlow.value ?: return
        updateRecents { list -> withResume(list, session.store.location, resume) }
    }

    /**
     * Reads recents from the app config without opening anything, and publishes them on [recents].
     * For readers outside the UI (home-screen widgets) that need the list in a process where no
     * project has been opened yet. Serialised with the writers, so a read never overwrites a newer list.
     */
    suspend fun loadRecentProjects(): List<RecentProject> = recentsMutex.withLock { loadRecents().projects }

    /** Removes [location] from recents (a SAF grant, if any, is released by the storage layer). */
    suspend fun forget(location: ProjectLocation) {
        updateRecents { list -> withoutLocation(list, location) }
    }

    /** Whether the project at [location] lives only in the app's own storage, so that the list offers to delete it ([StorageProvider.keepsItself]). */
    fun keepsItself(location: ProjectLocation): Boolean = storage.keepsItself(location)

    /**
     * Deletes the project at [location] for good and takes it off the list; one that is open here is closed first. One that is open in another
     * window stays: that window would go on drawing on a font that is no longer there.
     */
    suspend fun delete(location: ProjectLocation): Deletion {
        if (!storage.keepsItself(location)) return Deletion.FAILED
        if (currentFlow.value?.store?.location == location) closeAsItIs()
        val store = (storage.storeFor(location) as? StoreLookup.Available)?.store
        if (store != null) store.acquireWriteLease()?.release() ?: return Deletion.OPEN_ELSEWHERE
        if (!storage.remove(location)) return Deletion.FAILED
        forget(location)
        return Deletion.DONE
    }

    /** What came of [delete]. */
    enum class Deletion { DONE, OPEN_ELSEWHERE, FAILED }

    // ---- internals -------------------------------------------------------------------------------

    /** Makes [session] the current one, then saves and closes the one it replaces, so its last edits reach the disk and its write lease is free. */
    private suspend fun replaceCurrent(session: ProjectSession) {
        val previous = currentFlow.value
        currentFlow.value = session
        if (previous == null || previous === session) return
        if (recentsFlow.value.any { it.location == previous.store.location }) rememberEdited(previous)
        previous.close()
    }

    private fun currentName(): String =
        currentFlow.value
            ?.state
            ?.value
            ?.meta
            ?.manifest
            ?.name
            .orEmpty()

    private fun sessionOf(result: OpenResult): ProjectSession? =
        when (result) {
            is OpenResult.Opened -> result.session
            is OpenResult.NewerFormat -> result.session
            else -> null
        }

    private suspend fun rememberOpened(
        location: ProjectLocation,
        session: ProjectSession,
    ) {
        updateRecents { list -> withOpened(list, location, session) }
    }

    private suspend fun rememberEdited(session: ProjectSession) {
        updateRecents { list -> withOpened(list, session.store.location, session) }
    }

    private fun summaryOf(session: ProjectSession): ProjectSummary {
        val state = session.state.value
        val styleClass = state.meta.manifest.brief.styleClass.confirmed ?: state.meta.manifest.brief.styleClass.declared
        return ProjectSummary(state.font.letterCount(), outliers = runCatching { outlierCount(state) }.getOrNull(), styleClass = styleClass)
    }

    private fun withOpened(
        list: RecentProjectsFile,
        location: ProjectLocation,
        session: ProjectSession,
    ): RecentProjectsFile {
        val now = env().now()
        val existingIndex = list.projects.indexOfFirst { it.location == location }
        val entry =
            RecentProject(
                location = location,
                name = session.state.value.meta.manifest.name,
                lastOpened = now,
                lastEdited = now,
                resume = if (existingIndex >= 0) list.projects[existingIndex].resume else null,
                summary = summaryOf(session),
            )
        val projects = list.projects.toMutableList()
        val index = if (existingIndex >= 0) existingIndex.also { projects[it] = entry } else projects.size.also { projects.add(entry) }
        return RecentProjectsFile(projects, index)
    }

    private fun withResume(
        list: RecentProjectsFile,
        location: ProjectLocation,
        resume: ResumePoint,
    ): RecentProjectsFile {
        val index = list.projects.indexOfFirst { it.location == location }
        if (index < 0) return list
        val projects = list.projects.toMutableList()
        projects[index] = projects[index].copy(resume = resume)
        return RecentProjectsFile(projects, list.lastOpen)
    }

    private fun withoutLocation(
        list: RecentProjectsFile,
        location: ProjectLocation,
    ): RecentProjectsFile {
        val index = list.projects.indexOfFirst { it.location == location }
        if (index < 0) return list
        val projects = list.projects.toMutableList()
        projects.removeAt(index)
        val lastOpen =
            when {
                list.lastOpen == null -> null
                list.lastOpen == index -> null
                list.lastOpen > index -> list.lastOpen - 1
                else -> list.lastOpen
            }
        return RecentProjectsFile(projects, lastOpen)
    }

    private suspend fun loadRecents(): RecentProjectsFile {
        val bytes = config.read(RecentProjectsCodec.FILE_NAME) ?: return RecentProjectsFile(emptyList(), null)
        val list = runCatching { RecentProjectsCodec.decode(bytes.decodeToString()) }.getOrElse { RecentProjectsFile(emptyList(), null) }
        recentsFlow.value = list.projects
        return list
    }

    // The list is a convenience: when it cannot be written (a full disk, a read-only home folder) the project still opens and
    // the list holds for this run.
    private suspend fun updateRecents(transform: (RecentProjectsFile) -> RecentProjectsFile) {
        recentsMutex.withLock {
            val updated = transform(loadRecents())
            recentsFlow.value = updated.projects
            try {
                config.writeAtomic(RecentProjectsCodec.FILE_NAME, RecentProjectsCodec.encode(updated).encodeToByteArray())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return
            }
        }
    }

    private fun displayNameOf(location: ProjectLocation): String =
        when (location) {
            is ProjectLocation.FileSystem -> location.path
            is ProjectLocation.SafTree -> location.documentId
            is ProjectLocation.BrowserHandle -> location.key
            is ProjectLocation.InMemory -> location.name
        }
}

/** `recent-projects.json`'s content (docs/PROJECT_MODEL.md §5.4). */
internal data class RecentProjectsFile(
    val projects: List<RecentProject>,
    val lastOpen: Int?,
)
