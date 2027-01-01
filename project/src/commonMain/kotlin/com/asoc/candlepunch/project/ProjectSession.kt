// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.keptLayerContents
import com.asoc.candlepunch.core.font.ufo.mixesDrawingAndParts
import com.asoc.candlepunch.core.font.ufo.parseGlif
import com.asoc.candlepunch.core.font.ufo.readDefaultLayerDirectory
import com.asoc.candlepunch.core.font.ufo.readGlyphFileNames
import com.asoc.candlepunch.core.font.ufo.readUfoProject
import com.asoc.candlepunch.core.font.ufo.writeGlif
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.count
import com.asoc.candlepunch.project.capture.CaptureManifest
import com.asoc.candlepunch.project.capture.CaptureManifestCodec
import com.asoc.candlepunch.project.scrapbook.ScrapbookManifest
import com.asoc.candlepunch.project.scrapbook.ScrapbookManifestCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.concurrent.Volatile
import kotlin.time.Instant

/**
 * Owns one open project (docs/PROJECT_MODEL.md §1, §4): holds its state, routes every font edit
 * through one undo/redo history, enforces law 1, autosaves, and reopens the project exactly as it
 * was. No Compose dependency; the UI observes [state], [history], [saveStatus] and [economy]
 * through [kotlinx.coroutines.flow.StateFlow].
 *
 * Every non-`suspend` method runs on one caller thread; it mutates in-memory state synchronously
 * and, when that leaves something to save, schedules autosave on [SessionEnvironment.scope]. Only
 * one save runs at a time ([saveMutex]).
 */
class ProjectSession private constructor(
    val store: ProjectStore,
    private val env: SessionEnvironment,
    initialState: ProjectState,
    initialCaches: EncodeCaches,
    initialLastWritten: Map<String, ByteArray>,
    val readOnly: String?,
    val openReport: OpenReport,
    private val lease: WriteLease?,
) {
    private val sessionScope = CoroutineScope(env.scope.coroutineContext + SupervisorJob(env.scope.coroutineContext[Job]))

    private val stateFlow = MutableStateFlow(initialState)
    val state: StateFlow<ProjectState> = stateFlow.asStateFlow()

    private val openMasterFlow = MutableStateFlow(initialState.font.defaultMaster?.id)

    /**
     * The weight the rooms show and edit, by [Master.id]. It is where the person is, not what the font holds, so it is no part of [state] or of
     * undo; it can name a weight that an undo has just taken away, and a reader then falls back on [FontState.defaultMaster].
     */
    val openMaster: StateFlow<String?> = openMasterFlow.asStateFlow()

    private val historyStack = HistoryStack(env.historyLimit, env.coalesceWindowMillis, env.monotonic)
    private val historyFlow = MutableStateFlow(HistoryState.EMPTY)
    val history: StateFlow<HistoryState> = historyFlow.asStateFlow()

    private val economyCache = EconomyCache()
    private val economyFlow = MutableStateFlow(economyCache.recompute(initialState.font))
    val economy: StateFlow<EconomySnapshot> = economyFlow.asStateFlow()

    private val initialSaveStatus: SaveStatus =
        when {
            readOnly != null -> SaveStatus.ReadOnly(readOnly)
            store.durability == Durability.TAB_ONLY -> SaveStatus.TabOnly(unexportedChanges = false)
            else -> SaveStatus.Clean
        }
    private val saveStatusFlow = MutableStateFlow(initialSaveStatus)
    val saveStatus: StateFlow<SaveStatus> = saveStatusFlow.asStateFlow()

    private val saveMutex = Mutex()
    private var caches = initialCaches

    /** The bytes of every picture the project holds, by path. They are no part of [state], and a save has to find those added since the last one. */
    @Volatile
    private var images = initialCaches.images
    private var lastWritten = initialLastWritten

    /** Files whose last write or delete failed, so what they hold now is not known. They are this session's own to write again. */
    private var uncertain = emptySet<String>()

    /** The font the store holds, by identity: what the last finished save wrote. */
    @Volatile
    private var savedFont = initialState.font

    @Volatile
    private var dirty = false

    /** Counts every change that has to be saved, so that a save can tell whether one was made while it ran. */
    @Volatile
    private var changes = 0L
    private var failures = 0
    private var firstDirtyAt: Instant? = null
    private var debounceJob: Job? = null
    private var capJob: Job? = null
    private var retryJob: Job? = null
    private var openGesture: GestureImpl? = null
    private var closed = false

    /** Whether something in [state] is not in the store yet. Always false for a session that cannot write. */
    val hasUnsavedWork: Boolean get() = readOnly == null && (dirty || stateFlow.value.font !== savedFont)

    /** Applies [command] to the open project, committing any open [Gesture] first. */
    fun execute(command: FontCommand): EditResult {
        check(!closed) { "This ProjectSession is closed" }
        openGesture?.let { commitGesture(it) }
        if (readOnly != null) return EditResult.Refused(Refusal.ReadOnly(readOnly))
        val before = stateFlow.value
        val (result, after) = FontCommandEngine.applyWithState(before.font, command, env.now())
        if (result is EditResult.Applied) {
            historyStack.push(result.label, before.font, after, command.coalesceKey)
            historyFlow.value = historyStack.snapshot()
            stateFlow.value = before.copy(font = after)
            economyFlow.value = economyCache.recompute(after)
            markDirty(immediate = command.requiresImmediateSave())
        }
        return result
    }

    /** Turns to the weight [id]; nothing happens when the font has none of that id. */
    fun openMaster(id: String) {
        if (stateFlow.value.font.master(id) != null) openMasterFlow.value = id
    }

    /**
     * A folder name for a new weight called [styleName] that neither a weight of the font nor anything else in the project's folder has: a
     * folder that held a UFO before it became a project may have the other weights lying beside it, and saving must never write over one.
     */
    suspend fun freeMasterPath(styleName: String): String {
        val taken = withContext(env.io) { store.list() }.mapTo(HashSet()) { it.substringBefore('/').lowercase() }
        stateFlow.value.font.masters
            .mapTo(taken) { it.path.lowercase() }
        val family = stateFlow.value.meta.manifest.name
        val wanted = ufoDirectoryName(family, styleName)
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) wanted else "${wanted.removeSuffix(".ufo")}-$it.ufo" }
            .first { it.lowercase() !in taken }
    }

    /** Runs [command] against a copy of the current state without changing anything (INTERACTION_V1 §5's consequence estimator). */
    fun simulate(command: FontCommand): Simulation {
        val before = stateFlow.value.font
        val (result, after) = FontCommandEngine.applyWithState(before, command, env.now())
        return Simulation(result, countsOf(before), countsOf(after))
    }

    /** Opens a live, coalesced edit (a drag); see [Gesture]. Commits any already-open gesture first. */
    fun beginGesture(label: String): Gesture {
        check(!closed) { "This ProjectSession is closed" }
        openGesture?.let { commitGesture(it) }
        val gesture = GestureImpl(label, stateFlow.value.font)
        openGesture = gesture
        return gesture
    }

    /** Applies [change] to the project's metadata; never enters the font undo/redo history. */
    fun update(change: MetaChange): EditResult {
        check(!closed) { "This ProjectSession is closed" }
        if (readOnly != null) return EditResult.Refused(Refusal.ReadOnly(readOnly))
        val before = stateFlow.value
        val outcome = applyMetaChange(before.meta, change)
        return when (outcome) {
            is MetaOutcome.Refused -> {
                EditResult.Refused(outcome.refusal)
            }

            is MetaOutcome.NoChange -> {
                EditResult.NoChange
            }

            is MetaOutcome.Applied -> {
                val inUse = outcome.meta.picturePaths()
                images = (images + listOfNotNull(outcome.newImage)).filterKeys { it in inUse }
                stateFlow.value = before.copy(meta = outcome.meta)
                markDirty(immediate = false)
                EditResult.Applied(outcome.label, emptySet())
            }
        }
    }

    /** Undoes the last history entry, or cancels an open [Gesture] if one is open. */
    fun undo(): Boolean {
        check(!closed) { "This ProjectSession is closed" }
        openGesture?.let {
            cancelGesture(it)
            return true
        }
        return undoStep() != null
    }

    /** [undo], answering what it took back, for a page that has to say so; null when there was nothing to undo, or only a drag to let go of. */
    fun undoStep(): HistoryStep? {
        check(!closed) { "This ProjectSession is closed" }
        openGesture?.let {
            cancelGesture(it)
            return null
        }
        if (readOnly != null) return null
        val label = historyFlow.value.undoLabels.lastOrNull() ?: return null
        return historyStack.undo()?.let { went(label, it) }
    }

    /** Redoes the last undone history entry. */
    fun redo(): Boolean = redoStep() != null

    /** [redo], answering what it brought back; null when there was nothing to redo. */
    fun redoStep(): HistoryStep? {
        check(!closed) { "This ProjectSession is closed" }
        if (readOnly != null) return null
        val label = historyFlow.value.redoLabels.firstOrNull() ?: return null
        return historyStack.redo()?.let { went(label, it) }
    }

    /** Makes [restored] the font, and answers what the edit called [label] had changed. */
    private fun went(
        label: String,
        restored: FontState,
    ): HistoryStep {
        val from = stateFlow.value.font
        stateFlow.value = stateFlow.value.copy(font = restored)
        economyFlow.value = economyCache.recompute(restored)
        historyFlow.value = historyStack.snapshot()
        markDirty(immediate = false)
        return HistoryStep.between(label, from, restored)
    }

    /** [ref]'s lock, or null if it has never been approved. */
    fun lockOf(ref: GlyphRef): GlyphLock? = stateFlow.value.font.locks[ref]

    /** Writes any pending changes now, awaiting completion, with a drag that is still going on as far as it has got. */
    suspend fun flush(): SaveStatus {
        cancelScheduledSaves()
        if (hasUnsavedWork) dirty = true
        return performSave()
    }

    /** Re-encodes every owned file from scratch, ignoring the encode cache; a repair tool, and the golden-path ⚑ that this gives byte-identical output. */
    suspend fun rewriteAll(): SaveStatus {
        cancelScheduledSaves()
        caches = EncodeCaches(layerContents = caches.layerContents)
        changes++
        dirty = true
        return performSave()
    }

    /**
     * Resolves a [SaveStatus.Conflict]: [keepMine] makes every file of the project what it is here, whatever became of it outside, so that no
     * mixture of two versions is left behind; otherwise the project is read from the store again, without the changes made here since the last
     * save. A store that does not hold a readable project is left alone, and the conflict stands.
     */
    suspend fun resolveConflict(keepMine: Boolean): SaveStatus {
        check(!closed) { "This ProjectSession is closed" }
        return if (keepMine) performSave(skipConflictCheck = true) else reloadFromStore()
    }

    /**
     * An in-memory, consistent snapshot of every project file, for a build to read without racing autosave, with the designspace a font of
     * several weights is built from ([FontWeights.designspaceOf]). A UFO's other layers, pictures and data are left out of it and of its
     * list of layers, as no build needs them, unless [withKeptFiles] asks for them: a copy of the project is not whole without them.
     */
    suspend fun buildSnapshot(
        includeBuild: Boolean,
        withKeptFiles: Boolean = false,
    ): ProjectFiles {
        val state = stateFlow.value
        val layerContents = if (withKeptFiles) caches.layerContents else emptyMap()
        val encoded = ProjectEncoder.encode(state, caches.copy(images = images, layerContents = layerContents))
        val files = encoded.files.toMutableMap()
        if (withKeptFiles) {
            for (path in store.list()) {
                if (path in files || ProjectLayout.isFormatPath(path) ||
                    state.font.masters.none { path.startsWith("${it.path}/") }
                ) {
                    continue
                }
                store.read(path)?.let { files[path] = it }
            }
        }
        FontWeights.designspaceOf(stateFlow.value.font, stateFlow.value.meta.manifest.name)?.let { (path, text) ->
            files[path] = text.encodeToByteArray()
        }
        if (includeBuild) {
            for (path in store.list()) {
                if (path == ProjectEncoder.BUILD_GITIGNORE_PATH || !path.startsWith("build/")) continue
                store.read(path)?.let { files[path] = it }
            }
        }
        return InMemoryProjectFiles(store.displayName, files)
    }

    /**
     * Flushes, releases the write lease and stops autosave. Safe to call more than once. What could not be saved is gone after this:
     * [ProjectWorkspace] asks about it first.
     */
    suspend fun close() {
        if (closed) return
        openGesture?.let { cancelGesture(it) }
        cancelScheduledSaves()
        flush()
        lease?.release()
        closed = true
        sessionScope.cancel()
    }

    // ---- Simulation helper ---------------------------------------------------------------------

    private fun countsOf(font: FontState) =
        font.masters
            .flatMap { m -> m.ufo.glyphs.map { GlyphRef(m.id, it.name) to it.count() } }
            .toMap()

    // ---- Gesture ------------------------------------------------------------------------------

    private inner class GestureImpl(
        val label: String,
        val startFont: FontState,
    ) : Gesture {
        var workingFont = startFont
        var active = true

        override val isOpen: Boolean get() = active

        override fun update(command: FontCommand): EditResult {
            check(active) { "This gesture is no longer open" }
            if (readOnly != null) return EditResult.Refused(Refusal.ReadOnly(readOnly))
            val (result, after) = FontCommandEngine.applyWithState(workingFont, command, env.now())
            if (result is EditResult.Applied) {
                workingFont = after
                stateFlow.value = stateFlow.value.copy(font = after)
                economyFlow.value = economyCache.recompute(after)
            }
            return result
        }

        override fun commit() = commitGesture(this)

        override fun cancel() = cancelGesture(this)
    }

    private fun commitGesture(gesture: GestureImpl) {
        if (!gesture.active) return
        gesture.active = false
        if (openGesture === gesture) openGesture = null
        if (gesture.workingFont != gesture.startFont) {
            historyStack.pushAlways(gesture.label, gesture.startFont, gesture.workingFont)
            historyFlow.value = historyStack.snapshot()
            markDirty(immediate = false)
        }
    }

    private fun cancelGesture(gesture: GestureImpl) {
        if (!gesture.active) return
        gesture.active = false
        if (openGesture === gesture) openGesture = null
        stateFlow.value = stateFlow.value.copy(font = gesture.startFont)
        economyFlow.value = economyCache.recompute(gesture.startFont)
        // A save that ran during the drag has written it, and the store must not keep what was let go of.
        if (!dirty && savedFont !== gesture.startFont) markDirty(immediate = false)
    }

    // ---- Autosave --------------------------------------------------------------------------------

    private fun markDirty(immediate: Boolean) {
        changes++
        dirty = true
        val since = firstDirtyAt ?: env.now().also { firstDirtyAt = it }
        if (readOnly != null) {
            saveStatusFlow.value = SaveStatus.ReadOnly(readOnly)
            return
        }
        saveStatusFlow.value = SaveStatus.Pending(since)
        if (!env.autosave.enabled) return
        if (immediate) {
            cancelScheduledSaves()
            scheduleSave(delayMillis = 0)
            return
        }
        debounceJob?.cancel()
        debounceJob = scheduleSave(delayMillis = env.autosave.debounceMillis)
        if (capJob == null) capJob = scheduleSave(delayMillis = env.autosave.maxDelayMillis)
    }

    private fun scheduleSave(delayMillis: Long): Job =
        sessionScope.launch {
            if (delayMillis > 0) delay(delayMillis)
            performSave()
        }

    private fun cancelScheduledSaves() {
        debounceJob?.cancel()
        debounceJob = null
        capJob?.cancel()
        capJob = null
        retryJob?.cancel()
        retryJob = null
    }

    // ---- Save pipeline (docs/PROJECT_MODEL.md §8.3) ------------------------------------------

    /** What [writeOut] did. */
    private sealed interface SaveIo {
        data object Written : SaveIo

        data class Conflict(
            val paths: List<String>,
            val gone: Boolean = false,
        ) : SaveIo

        data class Failed(
            val path: String,
            val message: String,
        ) : SaveIo
    }

    /**
     * Saves [state], if anything in it is unsaved. Once begun a save runs to its end: a further edit cancels the timer that started it, and stopping
     * half way would leave the store with some files of one version and some of another.
     */
    private suspend fun performSave(skipConflictCheck: Boolean = false): SaveStatus =
        withContext(NonCancellable) {
            saveMutex.withLock {
                val status = if (dirty) save(skipConflictCheck) else saveStatusFlow.value
                if (status !is SaveStatus.Conflict && readOnly == null) writeNotes()
                status
            }
        }

    private suspend fun save(skipConflictCheck: Boolean): SaveStatus {
        if (readOnly != null) return SaveStatus.ReadOnly(readOnly).also { saveStatusFlow.value = it }
        saveStatusFlow.value = SaveStatus.Saving
        // Read before the state, so an edit that lands between the two is saved again rather than missed.
        val changesSaved = changes
        val snapshot = stateFlow.value
        // Encoding is a pure function of an immutable snapshot (docs/PROJECT_MODEL.md §4 "Threading"); it runs inline,
        // on whatever dispatcher this save itself is running on (env.scope for a scheduled autosave, the caller's for
        // flush()), so a virtual-time test dispatcher governs it too. Only I/O is pinned to env.io, below.
        val encoded =
            try {
                ProjectEncoder.encode(snapshot, caches.copy(images = images))
            } catch (failure: Exception) {
                return failed(ProjectManifestCodec.PATH, failure.message ?: "the project could not be written out")
            }
        return when (val outcome = withContext(env.io) { writeOut(encoded.files, skipConflictCheck) }) {
            is SaveIo.Conflict -> SaveStatus.Conflict(outcome.paths, outcome.gone).also { saveStatusFlow.value = it }
            is SaveIo.Failed -> failed(outcome.path, outcome.message)
            is SaveIo.Written -> saved(snapshot, encoded.caches, changesSaved)
        }
    }

    /**
     * Brings the store from [lastWritten] to [target], one file at a time in phase order. [lastWritten] follows every single write, so a failure
     * half way leaves the next save with the right idea of what the store holds, and it goes on from there.
     *
     * Before anything is written, what the save would write over is compared with what was last written there. A store without the project's
     * record is no longer this project's: writing the few files that changed would leave a folder that holds nothing else. With
     * [skipConflictCheck] the store's own files are compared instead, every one, and what differs is written again.
     */
    private suspend fun writeOut(
        target: Map<String, ByteArray>,
        skipConflictCheck: Boolean,
    ): SaveIo {
        var path = ProjectManifestCodec.PATH
        try {
            if (!skipConflictCheck) {
                if (isGone()) return SaveIo.Conflict(listOf(path), gone = true)
                val changed = { candidate: String -> !target[candidate].sameAs(lastWritten[candidate]) }
                if (changedOutside(target, changed).isNotEmpty()) return SaveIo.Conflict(changedOutside(target) { true })
            }
            for (candidate in SavePhases.order(target.keys)) {
                path = candidate
                val bytes = target.getValue(candidate)
                if (candidate !in uncertain) {
                    val there = if (skipConflictCheck) store.read(candidate) else lastWritten[candidate]
                    if (bytes.sameAs(there)) {
                        lastWritten = lastWritten + (candidate to bytes)
                        continue
                    }
                }
                uncertain = uncertain + candidate
                store.writeAtomic(candidate, bytes)
                lastWritten = lastWritten + (candidate to bytes)
                uncertain = uncertain - candidate
            }
            for (candidate in (lastWritten.keys + uncertain) - target.keys) {
                path = candidate
                uncertain = uncertain + candidate
                store.delete(candidate)
                lastWritten = lastWritten - candidate
                uncertain = uncertain - candidate
            }
            return SaveIo.Written
        } catch (failure: Throwable) {
            return SaveIo.Failed(path, failure.message ?: "the file could not be written")
        }
    }

    /** Whether the store no longer holds the project's own record, which this session read or wrote there. */
    private suspend fun isGone(): Boolean =
        ProjectManifestCodec.PATH in lastWritten && ProjectManifestCodec.PATH !in uncertain && store.read(ProjectManifestCodec.PATH) == null

    /** The files among those [asked] about that hold neither what this session last wrote there nor what [target] would write. */
    private suspend fun changedOutside(
        target: Map<String, ByteArray>,
        asked: (String) -> Boolean,
    ): List<String> =
        lastWritten
            .filter { (candidate, previous) ->
                if (candidate in uncertain || !asked(candidate)) return@filter false
                val stored = store.read(candidate)
                !stored.sameAs(previous) && !stored.sameAs(target[candidate])
            }.keys
            .sorted()

    // ---- Notes -----------------------------------------------------------------------------------

    /** The notes kept and not written yet, by name; null for one to take away. */
    private var notes = emptyMap<String, String?>()
    private var notesJob: Job? = null

    /** What [keepNote] last kept under [name], in this session or an earlier one; null when there is nothing. */
    suspend fun note(name: String): String? {
        if (name in notes) return notes[name]
        return try {
            withContext(env.io) { store.read(NOTES + name) }?.decodeToString()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            null
        }
    }

    /**
     * Keeps [text] with the project under [name], or takes it away when it is null: something the app has to remember that is no part of the
     * font, such as feature code that was typed and not saved yet. It is written in a while, and by every [flush] and [close]. It lies in
     * `build/`, which no repository takes along, and is never what keeps a project from being left.
     */
    fun keepNote(
        name: String,
        text: String?,
    ) {
        notes = notes + (name to text)
        if (readOnly != null || closed || !env.autosave.enabled) return
        notesJob?.cancel()
        notesJob =
            sessionScope.launch {
                delay(env.autosave.debounceMillis)
                withContext(NonCancellable) { saveMutex.withLock { writeNotes() } }
            }
    }

    /** Writes the notes that wait, unless the project's folder is gone: one that is, is not made again for them. */
    private suspend fun writeNotes() {
        val waiting = notes
        if (waiting.isEmpty()) return
        try {
            withContext(env.io) {
                if (isGone()) return@withContext
                for ((name, text) in waiting) {
                    val path = NOTES + name
                    when {
                        text != null -> store.writeAtomic(path, text.encodeToByteArray())
                        store.read(path) != null -> store.delete(path)
                    }
                }
                notes = notes.filterNot { (name, text) -> name in waiting && waiting[name] == text }
            }
        } catch (failure: Exception) {
            // They wait for the next save.
        }
    }

    /** The end of a save that wrote everything: clean, unless the project changed while it ran. */
    private fun saved(
        snapshot: ProjectState,
        written: EncodeCaches,
        changesSaved: Long,
    ): SaveStatus {
        caches = written
        savedFont = snapshot.font
        failures = 0
        dirty = false
        cancelScheduledSaves()
        if (changes != changesSaved) {
            dirty = true
            val since = env.now()
            firstDirtyAt = since
            if (env.autosave.enabled) debounceJob = scheduleSave(env.autosave.debounceMillis)
            return SaveStatus.Pending(since).also { saveStatusFlow.value = it }
        }
        firstDirtyAt = null
        val status =
            if (store.durability == Durability.TAB_ONLY) SaveStatus.TabOnly(unexportedChanges = false) else SaveStatus.Saved(env.now())
        return status.also { saveStatusFlow.value = it }
    }

    /** The end of a save that did not work: the project stays dirty, and is tried again in a while. */
    private fun failed(
        path: String,
        message: String,
    ): SaveStatus {
        val wait = env.autosave.retryMillis.getOrNull(failures++)
        if (env.autosave.enabled && wait != null && !closed) {
            retryJob?.cancel()
            retryJob = scheduleSave(wait)
        }
        return SaveStatus.Failed(path, message).also { saveStatusFlow.value = it }
    }

    private suspend fun reloadFromStore(): SaveStatus =
        saveMutex.withLock {
            val opened =
                try {
                    withContext(env.io) { loadProject(store, env) } as? LoadOutcome.Opened
                } catch (failure: Exception) {
                    null
                } ?: return@withLock saveStatusFlow.value
            openGesture?.active = false
            openGesture = null
            cancelScheduledSaves()
            stateFlow.value = opened.state
            caches = opened.caches
            images = opened.caches.images
            lastWritten = opened.lastWritten
            uncertain = emptySet()
            savedFont = opened.state.font
            failures = 0
            dirty = false
            firstDirtyAt = null
            economyFlow.value = economyCache.recompute(opened.state.font)
            historyStack.clear()
            historyFlow.value = HistoryState.EMPTY
            val status: SaveStatus = if (store.durability == Durability.TAB_ONLY) SaveStatus.TabOnly(false) else SaveStatus.Clean
            status.also { saveStatusFlow.value = it }
        }

    /** The same bytes, or both absent. */
    private fun ByteArray?.sameAs(other: ByteArray?): Boolean = if (this == null || other == null) this === other else contentEquals(other)

    private fun ProjectMeta.picturePaths(): Set<String> =
        scrapbook.pins.mapNotNullTo(HashSet()) { it.imagePath }.apply { captures.records.mapTo(this) { it.imagePath } }

    // ---- Meta changes ---------------------------------------------------------------------------

    private sealed interface MetaOutcome {
        data class Applied(
            val meta: ProjectMeta,
            val label: String,
            val newImage: Pair<String, ByteArray>? = null,
        ) : MetaOutcome

        data object NoChange : MetaOutcome

        data class Refused(
            val refusal: Refusal,
        ) : MetaOutcome
    }

    private fun applyMetaChange(
        meta: ProjectMeta,
        change: MetaChange,
    ): MetaOutcome =
        when (change) {
            is MetaChange.AddPin -> {
                addPin(meta, change)
            }

            is MetaChange.UpdatePin -> {
                updatePin(meta, change)
            }

            is MetaChange.RemovePin -> {
                removePin(meta, change)
            }

            is MetaChange.AddCapture -> {
                addCapture(meta, change)
            }

            is MetaChange.UpdateCapture -> {
                if (meta.captures.records.none { it.id == change.record.id }) {
                    MetaOutcome.Refused(Refusal.Invalid("No capture \"${change.record.id}\""))
                } else {
                    val records = meta.captures.records.map { if (it.id == change.record.id) change.record else it }
                    MetaOutcome.Applied(meta.copy(captures = CaptureManifest(records)), "Update capture")
                }
            }

            is MetaChange.RemoveCapture -> {
                if (meta.captures.records.none { it.id == change.id }) {
                    MetaOutcome.NoChange
                } else {
                    val records = meta.captures.records.filterNot { it.id == change.id }
                    MetaOutcome.Applied(meta.copy(captures = CaptureManifest(records)), "Remove capture")
                }
            }

            is MetaChange.AddReflection -> {
                addReflection(meta, change)
            }

            is MetaChange.SetTaskConfirmed -> {
                setTaskConfirmed(meta, change)
            }

            is MetaChange.SetBrief -> {
                MetaOutcome.Applied(meta.copy(manifest = meta.manifest.copy(brief = change.brief)), "Set brief")
            }

            is MetaChange.SetScripts -> {
                MetaOutcome.Applied(meta.copy(manifest = meta.manifest.copy(scripts = change.scripts)), "Set scripts")
            }

            is MetaChange.SetComparisonFonts -> {
                MetaOutcome.Applied(meta.copy(manifest = meta.manifest.copy(comparisonFonts = change.fonts)), "Set comparison fonts")
            }

            is MetaChange.SetPreferences -> {
                MetaOutcome.Applied(meta.copy(manifest = meta.manifest.copy(preferences = change.preferences)), "Set preferences")
            }

            is MetaChange.Rename -> {
                MetaOutcome.Applied(meta.copy(manifest = meta.manifest.copy(name = change.name)), "Rename project")
            }
        }

    private fun addCapture(
        meta: ProjectMeta,
        change: MetaChange.AddCapture,
    ): MetaOutcome {
        val record = change.record
        if (meta.captures.records.any { it.id == record.id }) return MetaOutcome.Refused(Refusal.NameClash(record.id))
        val suffix = CaptureManifest.IMAGE_SUFFIXES.firstOrNull { record.imagePath == "captures/${record.id}$it" }
        if (suffix == null) {
            return MetaOutcome.Refused(
                Refusal.Invalid("A capture is stored as captures/<id> with one of ${CaptureManifest.IMAGE_SUFFIXES}"),
            )
        }
        val captures = CaptureManifest(meta.captures.records + record)
        return MetaOutcome.Applied(meta.copy(captures = captures), "Add capture", record.imagePath to change.image)
    }

    private fun addPin(
        meta: ProjectMeta,
        change: MetaChange.AddPin,
    ): MetaOutcome {
        if (meta.scrapbook.pins.any { it.id == change.pin.id }) return MetaOutcome.Refused(Refusal.NameClash(change.pin.id))
        val scrapbook = meta.scrapbook.copy(pins = meta.scrapbook.pins + change.pin)
        val newImage = if (change.image != null && change.pin.imagePath != null) change.pin.imagePath to change.image else null
        return MetaOutcome.Applied(meta.copy(scrapbook = scrapbook), "Add pin", newImage)
    }

    private fun updatePin(
        meta: ProjectMeta,
        change: MetaChange.UpdatePin,
    ): MetaOutcome {
        if (meta.scrapbook.pins.none { it.id == change.pin.id }) return MetaOutcome.Refused(Refusal.Invalid("No pin \"${change.pin.id}\""))
        val pins = meta.scrapbook.pins.map { if (it.id == change.pin.id) change.pin else it }
        return MetaOutcome.Applied(meta.copy(scrapbook = meta.scrapbook.copy(pins = pins)), "Update pin")
    }

    private fun removePin(
        meta: ProjectMeta,
        change: MetaChange.RemovePin,
    ): MetaOutcome {
        if (meta.scrapbook.pins.none { it.id == change.id }) return MetaOutcome.NoChange
        val pins = meta.scrapbook.pins.filterNot { it.id == change.id }
        return MetaOutcome.Applied(meta.copy(scrapbook = meta.scrapbook.copy(pins = pins)), "Remove pin")
    }

    private fun addReflection(
        meta: ProjectMeta,
        change: MetaChange.AddReflection,
    ): MetaOutcome {
        val existing = meta.lessons[change.workbook] ?: WorkbookLessons.empty(change.workbook)
        val updatedLessons = existing.withReflection(change.task, env.now(), change.text)
        val newLessons = meta.lessons + (change.workbook to updatedLessons)
        val confirmable =
            meta.manifest.workbook[change.workbook]
                ?.confirmedTasks
                .orEmpty() + change.task
        val workbook = meta.manifest.workbook + (change.workbook to WorkbookRecord(confirmable))
        return MetaOutcome.Applied(
            meta.copy(lessons = newLessons, manifest = meta.manifest.copy(workbook = workbook)),
            "Save reflection",
        )
    }

    private fun setTaskConfirmed(
        meta: ProjectMeta,
        change: MetaChange.SetTaskConfirmed,
    ): MetaOutcome {
        val record = meta.manifest.workbook[change.workbook] ?: WorkbookRecord()
        val already = change.task in record.confirmedTasks
        if (already == change.confirmed) return MetaOutcome.NoChange
        val tasks = if (change.confirmed) record.confirmedTasks + change.task else record.confirmedTasks - change.task
        val workbook = meta.manifest.workbook + (change.workbook to record.copy(confirmedTasks = tasks))
        return MetaOutcome.Applied(meta.copy(manifest = meta.manifest.copy(workbook = workbook)), "Confirm task")
    }

    companion object {
        /** Creates a new project inside [store] (which must be empty) from [spec]. */
        suspend fun create(
            store: ProjectStore,
            spec: NewProjectSpec,
            env: SessionEnvironment,
        ): CreateResult {
            val recovery = runCatching { store.recover() }.getOrElse { RecoveryReport.NONE }
            val existing =
                runCatching { store.list() }.getOrElse {
                    return CreateResult.NotWritable(
                        it.message ?: "cannot list the target",
                    )
                }
            if (existing.isNotEmpty()) return CreateResult.NotEmpty(existing)
            val lease = store.acquireWriteLease() ?: return CreateResult.NotWritable("The project is open elsewhere")

            val now = env.now()
            val masters =
                spec.masters.mapIndexed { index, m ->
                    Master(m.id, ufoDirectoryName(spec.name, m.styleName), m.styleName, isDefault = index == 0, ufo = m.ufo)
                }
            var locks = emptyMap<GlyphRef, GlyphLock>()
            if (spec.lockGlyphsAs != null) {
                locks =
                    masters
                        .flatMap { master ->
                            master.ufo.glyphs.map {
                                GlyphRef(master.id, it.name) to
                                    GlyphLock(LockState.LOCKED, spec.lockGlyphsAs, now, it, emptyList())
                            }
                        }.toMap()
            }
            val manifest =
                ProjectManifest(
                    name = spec.name,
                    created = now,
                    brief = spec.brief,
                    scripts = spec.scripts,
                    workbook = emptyMap(),
                    comparisonFonts = emptyList(),
                    preferences = ProjectPreferences(),
                )
            val meta = ProjectMeta(manifest, ScrapbookManifest(), emptyMap(), JsonObject(emptyMap()))
            val state = ProjectState(FontState(masters, locks), meta)

            for (directory in listOf("scrapbook", "lessons", "comparisons")) store.ensureDirectory(directory)

            val session =
                ProjectSession(
                    store,
                    env,
                    state,
                    EncodeCaches.EMPTY,
                    emptyMap(),
                    readOnly = null,
                    OpenReport(recovery, emptyList(), null),
                    lease,
                )
            session.dirty = true
            session.firstDirtyAt = now
            session.performSave()
            return CreateResult.Created(session)
        }

        /** Opens the project in [store]. */
        suspend fun open(
            store: ProjectStore,
            env: SessionEnvironment,
        ): OpenResult {
            val recovery = runCatching { store.recover() }.getOrElse { RecoveryReport.NONE }
            var shut = false
            val lease =
                try {
                    store.acquireWriteLease()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A folder that cannot be written to (a disc, somebody else's share) can still be looked at.
                    shut = true
                    null
                }
            val loaded =
                try {
                    loadProject(store, env, recovery)
                } catch (e: CancellationException) {
                    lease?.release()
                    throw e
                } catch (e: Exception) {
                    // One unreadable project must not take the app down with it, least of all the one it opens by itself at the start.
                    LoadOutcome.Damaged(store.displayName, "a file in it could not be read (${e.message ?: e::class.simpleName}).")
                }
            return when (loaded) {
                is LoadOutcome.NotAProject -> {
                    lease?.release()
                    OpenResult.NotAProject(loaded.ufoPaths)
                }

                is LoadOutcome.Damaged -> {
                    lease?.release()
                    OpenResult.Damaged(loaded.path, loaded.message)
                }

                is LoadOutcome.NewerFormat -> {
                    val session =
                        ProjectSession(
                            store,
                            env,
                            loaded.state,
                            EncodeCaches.EMPTY,
                            emptyMap(),
                            readOnly = "This project was saved by a newer Candlepunch; open it there, or upgrade.",
                            OpenReport(recovery, emptyList(), null),
                            lease,
                        )
                    OpenResult.NewerFormat(loaded.found, session)
                }

                is LoadOutcome.Opened -> {
                    val readOnlyReason =
                        when {
                            lease != null -> null
                            shut -> "This folder can't be written to, so the project is open to look at. Save a copy to change it."
                            else -> "This project is open elsewhere; changes here won't be saved. Close it there, then open it here again."
                        }
                    // Before anything is saved: what could not be read stays beside the file that takes its place.
                    if (lease != null) {
                        for ((path, bytes) in loaded.unreadable) runCatching { store.writeAtomic(path + UNREADABLE_SUFFIX, bytes) }
                    }
                    val session =
                        ProjectSession(
                            store,
                            env,
                            loaded.state,
                            loaded.caches,
                            loaded.lastWritten,
                            readOnlyReason,
                            OpenReport(recovery, loaded.externalEdits, loaded.migratedFrom, loaded.unreadable.keys.toList()),
                            lease,
                        )
                    OpenResult.Opened(session)
                }
            }
        }
    }
}

/** Whether [FontCommand] must autosave immediately rather than debounce (law-1 events, docs/PROJECT_MODEL.md §8.1). */
internal fun FontCommand.requiresImmediateSave(): Boolean =
    when (this) {
        is Approve, is Unlock, is AcceptTrace, is RevertToApproved -> true
        is Batch -> commands.any { it.requiresImmediateSave() }
        else -> false
    }

private fun ufoDirectoryName(
    familyName: String,
    styleName: String,
): String = "${familyName.replace(" ", "")}-${styleName.replace(" ", "")}.ufo"

// ---- Loading ------------------------------------------------------------------------------------

/** What a damaged list beside the font is kept as when the app starts a new one. */
private const val UNREADABLE_SUFFIX = ".damaged"

/** Where [ProjectSession.keepNote] keeps its files. */
private const val NOTES = "build/notes/"

private sealed interface LoadOutcome {
    data class Opened(
        val state: ProjectState,
        val caches: EncodeCaches,
        val lastWritten: Map<String, ByteArray>,
        val externalEdits: List<GlyphRef>,
        val migratedFrom: Int?,
        /** The lists beside the font (photographs, scrapbook, lessons) that could not be read, as they were found. */
        val unreadable: Map<String, ByteArray> = emptyMap(),
    ) : LoadOutcome

    data class NewerFormat(
        val found: Int,
        val state: ProjectState,
    ) : LoadOutcome

    data class NotAProject(
        val ufoPaths: List<String>,
    ) : LoadOutcome

    data class Damaged(
        val path: String,
        val message: String,
    ) : LoadOutcome
}

private suspend fun loadProject(
    store: ProjectStore,
    env: SessionEnvironment,
    recovery: RecoveryReport = RecoveryReport.NONE,
): LoadOutcome {
    val allPaths = runCatching { store.list() }.getOrElse { return LoadOutcome.Damaged("", it.message ?: "cannot list the project") }
    val current = store.read(ProjectManifestCodec.PATH)
    val manifestPath = if (current != null) ProjectManifestCodec.PATH else FormerName.PROJECT_RECORD
    val manifestBytes = current ?: store.read(manifestPath)
    if (manifestBytes == null) {
        val ufoDirs =
            allPaths
                .map { it.substringBefore('/') }
                .filter { it.endsWith(".ufo") }
                .distinct()
                .sorted()
        return LoadOutcome.NotAProject(ufoDirs)
    }
    val manifestText = manifestBytes.decodeToString()
    val decoded =
        try {
            ProjectManifestCodec.decode(manifestText)
        } catch (newer: NewerFormatException) {
            val bareState =
                ProjectState(
                    FontState(emptyList(), emptyMap()),
                    ProjectMeta(
                        ProjectManifest(
                            store.displayName,
                            env.now(),
                            Brief(BriefSource.BLANK),
                            emptyList(),
                            emptyMap(),
                            emptyList(),
                            ProjectPreferences(),
                        ),
                        ScrapbookManifest(),
                        emptyMap(),
                        JsonObject(emptyMap()),
                    ),
                )
            return LoadOutcome.NewerFormat(newer.found, bareState)
        } catch (invalid: IllegalArgumentException) {
            return LoadOutcome.Damaged(manifestPath, invalid.message ?: "invalid $manifestPath")
        }

    // Under its former name, the record is one of the files the next save no longer writes, so it goes once candlepunch.json is there.
    val lastWritten = mutableMapOf<String, ByteArray>(manifestPath to manifestBytes)
    val glyphFiles = mutableMapOf<String, Pair<Glyph, ByteArray>>()
    val fileNameHints = mutableMapOf<String, Map<String, String>>()
    val layerContents = mutableMapOf<String, String>()
    val masters = mutableListOf<Master>()
    for (decodedMaster in decoded.masters) {
        val prefix = "${decodedMaster.path}/"
        val ufoTexts = mutableMapOf<String, String>()
        val listing = store.read("${prefix}layercontents.plist")?.decodeToString()
        val layer = prefix + (runCatching { readDefaultLayerDirectory(listing) }.getOrNull() ?: "glyphs") + "/"
        for (path in allPaths.filter { it.startsWith(prefix) }) {
            val ours = ProjectLayout.isFormatPath(path)
            if (!ours && !path.startsWith(layer)) continue
            val bytes = store.read(path) ?: continue
            ufoTexts[path.removePrefix(prefix)] = bytes.decodeToString()
            // Only what the project writes. A UFO's other layers, its images and its data are someone else's, and a file in here that the
            // next save does not write is deleted.
            if (ours) lastWritten[path] = bytes
        }
        val ufo =
            try {
                readUfoProject(ufoTexts)
            } catch (invalid: IllegalArgumentException) {
                return LoadOutcome.Damaged(decodedMaster.path, invalid.message ?: "invalid UFO")
            }
        val hints = readGlyphFileNames(ufoTexts)
        fileNameHints[decodedMaster.id] = hints
        keptLayerContents(ufoTexts)?.let { layerContents[decodedMaster.id] = it }
        for (glyph in ufo.glyphs) {
            val fileName = hints[glyph.name] ?: continue
            val path = "${prefix}glyphs/$fileName"
            // A letter that mixes its own drawing with parts of others was made a drawing of its own as it was read. Its file still points at
            // those parts, so it is written anew: a part that is renamed or redrawn later must not reach a letter that no longer follows it.
            lastWritten[path]?.takeUnless { mixesDrawingAndParts(it.decodeToString()) }?.let { glyphFiles[path] = glyph to it }
        }
        masters += Master(decodedMaster.id, decodedMaster.path, decodedMaster.styleName, decodedMaster.isDefault, ufo)
    }

    val lockStemHints = mutableMapOf<String, MutableMap<String, String>>()
    val locks = mutableMapOf<GlyphRef, GlyphLock>()
    for ((ref, decodedLock) in decoded.locks) {
        val master =
            masters.find { it.id == ref.master }
                ?: return LoadOutcome.Damaged(manifestPath, "lock master \"${ref.master}\" not found")
        val approvedBytes =
            store.read(decodedLock.approvedPath) ?: return LoadOutcome.Damaged(decodedLock.approvedPath, "missing approved snapshot")
        lastWritten[decodedLock.approvedPath] = approvedBytes
        val approvedGlyph =
            try {
                parseGlif(approvedBytes.decodeToString(), master.ufo.lib.lineContourFormat)
            } catch (invalid: IllegalArgumentException) {
                return LoadOutcome.Damaged(decodedLock.approvedPath, invalid.message ?: "invalid approved snapshot")
            }
        glyphFiles[decodedLock.approvedPath] = approvedGlyph to approvedBytes
        val stem = ProjectPath.name(decodedLock.approvedPath).removeSuffix(".glif")
        lockStemHints.getOrPut(ref.master) { mutableMapOf() }[ref.glyph] = stem
        val bareEpisodes = decodedLock.episodes.map { UnlockEpisode(it.at, it.cause, it.reason, it.relockedAt, null) }
        val diffPaths = LockPaths.diffPaths(ref.master, stem, bareEpisodes)
        val episodes =
            decodedLock.episodes.mapIndexed { index, decodedEpisode ->
                val diffPath = diffPaths[index]
                val diffBytes = store.read(diffPath)
                if (diffBytes != null) lastWritten[diffPath] = diffBytes
                if (decodedEpisode.relockedAt != null) {
                    val text = diffBytes?.decodeToString() ?: return LoadOutcome.Damaged(diffPath, "missing frozen diff")
                    UnlockEpisode(decodedEpisode.at, decodedEpisode.cause, decodedEpisode.reason, decodedEpisode.relockedAt, text)
                } else {
                    UnlockEpisode(decodedEpisode.at, decodedEpisode.cause, decodedEpisode.reason, decodedEpisode.relockedAt, null)
                }
            }
        locks[ref] = GlyphLock(decodedLock.state, decodedLock.origin, decodedLock.approvedAt, approvedGlyph, episodes)
    }

    // §7.4: a locked glyph whose current outline no longer matches its snapshot was edited outside Candlepunch.
    val externalEdits = mutableListOf<GlyphRef>()
    for ((ref, lock) in locks.entries.toList()) {
        if (lock.state != LockState.LOCKED) continue
        val current =
            masters
                .find { it.id == ref.master }
                ?.ufo
                ?.glyphs
                ?.find { it.name == ref.glyph } ?: continue
        val dx = GlyphShape.translationDx(lock.approved, current)
        if (dx == null) {
            val episode = UnlockEpisode(env.now(), UnlockCause.EXTERNAL_EDIT, null, relockedAt = null, frozenDiff = null)
            locks[ref] = lock.copy(state = LockState.UNLOCKED, episodes = lock.episodes + episode)
            externalEdits += ref
        } else if (dx != 0) {
            locks[ref] = lock.copy(approved = GlyphShape.shiftX(lock.approved, dx))
        }
    }

    // The font is in none of these. One that is damaged starts empty, and is kept as it was found.
    val unreadable = LinkedHashMap<String, ByteArray>()

    fun <T> beside(
        path: String,
        bytes: ByteArray?,
        decode: (String) -> T,
    ): T? =
        bytes?.let {
            try {
                decode(it.decodeToString())
            } catch (_: Exception) {
                unreadable[path] = it
                null
            }
        }

    val scrapbookBytes = store.read(ScrapbookManifest.PATH)
    val scrapbook = beside(ScrapbookManifest.PATH, scrapbookBytes, ScrapbookManifestCodec::decode) ?: ScrapbookManifest()
    if (scrapbookBytes != null) lastWritten[ScrapbookManifest.PATH] = scrapbookBytes
    val images = mutableMapOf<String, ByteArray>()
    for (pin in scrapbook.pins) {
        val path = pin.imagePath ?: continue
        val bytes = store.read(path) ?: continue
        images[path] = bytes
        lastWritten[path] = bytes
    }

    val captureBytes = store.read(CaptureManifest.PATH)
    val captures = beside(CaptureManifest.PATH, captureBytes, CaptureManifestCodec::decode) ?: CaptureManifest()
    if (captureBytes != null) lastWritten[CaptureManifest.PATH] = captureBytes
    for (record in captures.records) {
        val bytes = store.read(record.imagePath) ?: continue
        images[record.imagePath] = bytes
        lastWritten[record.imagePath] = bytes
    }

    val lessons = mutableMapOf<String, WorkbookLessons>()
    for (workbookKey in decoded.manifest.workbook.keys) {
        val path = WorkbookLessonsCodec.path(workbookKey)
        val bytes = store.read(path) ?: continue
        lastWritten[path] = bytes
        beside(path, bytes, WorkbookLessonsCodec::decode)?.let { lessons[workbookKey] = it }
    }

    store.read(ProjectEncoder.BUILD_GITIGNORE_PATH)?.let { lastWritten[ProjectEncoder.BUILD_GITIGNORE_PATH] = it }

    val meta = ProjectMeta(decoded.manifest, scrapbook, lessons, decoded.unknownKeys, captures)
    val state = ProjectState(FontState(masters, locks), meta)
    val caches = EncodeCaches(glyphFiles, fileNameHints, lockStemHints, images, layerContents)
    return LoadOutcome.Opened(state, caches, lastWritten, externalEdits, migratedFrom = null, unreadable)
}
