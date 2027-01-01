// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.ship

import com.asoc.candlepunch.compile.BackendAvailability
import com.asoc.candlepunch.compile.CompileBackend
import com.asoc.candlepunch.compile.CompileLogLine
import com.asoc.candlepunch.compile.CompileOptions
import com.asoc.candlepunch.compile.CompileRequest
import com.asoc.candlepunch.compile.CompileResult
import com.asoc.candlepunch.compile.ProjectDirectory
import com.asoc.candlepunch.project.InMemoryProjectFiles
import com.asoc.candlepunch.project.TreeReplacement
import com.asoc.candlepunch.project.TreeWriteException
import com.asoc.candlepunch.project.TreeWriter
import com.asoc.candlepunch.project.imports.LicenceKind
import com.asoc.candlepunch.qa.LayerOneAvailability
import com.asoc.candlepunch.qa.LayerOneChecker
import com.asoc.candlepunch.qa.LayerOneInput
import com.asoc.candlepunch.qa.LayerOneReport
import com.asoc.candlepunch.qa.report.CheckReport
import com.asoc.candlepunch.qa.ship.DEFAULT_COMPILER
import com.asoc.candlepunch.qa.ship.GfCategory
import com.asoc.candlepunch.qa.ship.LayerOneSummary
import com.asoc.candlepunch.qa.ship.Omission
import com.asoc.candlepunch.qa.ship.ShipBlocker
import com.asoc.candlepunch.qa.ship.ShipGate
import com.asoc.candlepunch.qa.ship.ShipInputs
import com.asoc.candlepunch.qa.ship.ShipMode
import com.asoc.candlepunch.qa.ship.ShipPlan
import com.asoc.candlepunch.qa.ship.YOURS_TO_WRITE
import com.asoc.candlepunch.qa.ship.binaryGate
import com.asoc.candlepunch.qa.ship.buildShipPlan
import com.asoc.candlepunch.qa.ship.shipFontPath
import com.asoc.candlepunch.qa.ship.shipGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The four steps of a build, in order, with the words the building page lists them in. */
enum class ShipStep(
    val title: String,
    val activity: String,
) {
    UFO("Write the UFO from the project", "taking the project's files"),
    COMPILE("fontmake · UFO to TTF", "compiling the project with fontmake"),
    CHECK("Check the compiled binary", "checking the compiled binary"),
    WRITE("Write the repository folder", "writing the repository folder"),
    ;

    /** [title] with [compiler], the one that runs here, in fontmake's place. */
    fun title(compiler: String): String = title.replace(DEFAULT_COMPILER, compiler)

    /** [activity] with [compiler], the one that runs here, in fontmake's place. */
    fun activity(compiler: String): String = activity.replace(DEFAULT_COMPILER, compiler)
}

/** Where one step is: not yet, running, done, left out on this device (with why), or stopped by an error. */
enum class StepState(
    val shape: String,
) {
    WAITING("○"),
    RUNNING("◐"),
    DONE("✓"),
    SKIPPED("–"),
    FAILED("●"),
}

/** One line of the building page: the [step], where it is, how long it took in milliseconds once it is over, and a [note] when there is one to say. */
data class ShipStepStatus(
    val step: ShipStep,
    val state: StepState,
    val millis: Long? = null,
    val note: String? = null,
)

/** What a finished write comes to, for the page that follows the build. */
data class ShipResult(
    /** Where it went, in words (`~/Fonts/hyle-deco-gf`, or `hyle-deco-gf.zip`). */
    val target: String,
    /** The folder as a person reads it: every file, with the UFO folded into one line. */
    val tree: List<String>,
    val files: Int,
    val bytes: Long,
    /** What the plan left out and why: the unmet facts the person still has to supply. */
    val omissions: List<Omission>,
    /** The request text for Google Fonts, or null in a mode that asks for nothing. */
    val requestText: String?,
    /** Whether a font was compiled and written. */
    val withFont: Boolean,
    val mode: ShipMode,
    val compileMillis: Long?,
    /** The one-line tally of the check on the binary, or null where it did not run. */
    val checkLine: String?,
    /** Why the check on the binary did not run, when it did not. */
    val checkSkipped: String?,
    val totalMillis: Long,
    val steps: List<ShipStepStatus>,
    /** What the write replaced in a place that already held it, folder by folder and file by file; empty for a new place and for a zip. */
    val replaced: List<TreeReplacement> = emptyList(),
    /** The files the place already held that are the person's to write ([YOURS_TO_WRITE]) and say something else than the draft: left as they are. */
    val kept: List<String> = emptyList(),
    /** The files an earlier build put there that this font no longer has, such as one under its former name: still there, and named. */
    val left: List<String> = emptyList(),
    /**
     * Whether the person closed the build while the folder was being written. The writer finishes a move it has begun, so the folder was
     * written whole; the page says so and does not say it was left as it was.
     */
    val closedDuringWrite: Boolean = false,
    /** What compiled the font ("fontmake", "fontc 2.0.1"). */
    val compiler: String = DEFAULT_COMPILER,
)

/** Where a ship stands. */
sealed interface ShipRunState {
    /** Nothing has been started. */
    data object Idle : ShipRunState

    /**
     * A build is running: its [steps], when it [startedAt], and what the compiler has printed so far. [cancelling] is true from the moment
     * the person closes it until the run has stopped and cleaned up after itself, which is when the state becomes [Cancelled].
     */
    data class Building(
        val steps: List<ShipStepStatus>,
        val startedAt: TimeMark,
        val log: List<CompileLogLine>,
        val cancelling: Boolean = false,
    ) : ShipRunState

    /** It finished and the folder is written. */
    data class Done(
        val result: ShipResult,
    ) : ShipRunState

    /** It stopped at [step] for [cause], one plain sentence; nothing was written. [log] is the compiler's output. */
    data class Failed(
        val step: ShipStep,
        val cause: String,
        val steps: List<ShipStepStatus>,
        val log: List<CompileLogLine>,
    ) : ShipRunState

    /** The check on the compiled binary found [blockers], so nothing was written. */
    data class Stopped(
        val blockers: List<ShipBlocker>,
        val steps: List<ShipStepStatus>,
        val log: List<CompileLogLine>,
    ) : ShipRunState

    /** The person cancelled before anything was written. The project and the target are as they were. */
    data object Cancelled : ShipRunState
}

/**
 * Where the repository goes: [label] in words, and the writer that puts the files there. [withoutFontOk] says the place takes a folder with
 * no font in it when there is no compiler: a zip a browser downloads, or a document tree on a phone whose app was built without one. A
 * computer's folder does not: there, a missing compiler is something to fix, not something to write around.
 */
class ShipTarget(
    val label: String,
    val writer: TreeWriter,
    val withoutFontOk: Boolean = false,
)

/** What a ship is asked to do. */
class ShipRequest(
    val subject: ShipSubject,
    val mode: ShipMode,
    val category: GfCategory?,
    val target: ShipTarget,
    /** Layer two's report for [subject], which the block rule reads. Without one Check has not run, and the ship is blocked. */
    val report: CheckReport?,
    /** Layer one's result for this drawing from the Check page, if it has run, which counts toward the block as well. */
    val layerOne: LayerOneReport? = null,
    /** The branch the person stated for `upstream.yaml`; with none stated that file is left out. */
    val branch: String? = null,
    /** The day the person stated Google Fonts added the family; with none stated METADATA.pb has no `date_added`. */
    val dateAdded: String? = null,
    /** Whether the person has looked at what is only an estimate of ours and builds anyway. */
    val judged: Boolean = false,
)

/** The answer to [ShipController.ship]: it began, or it did not and why. */
sealed interface ShipStart {
    data object Started : ShipStart

    /** Check has fails, so nothing was started and the target was not touched. */
    data class Blocked(
        val gate: ShipGate,
    ) : ShipStart

    /** It cannot be done here, for [reason] in the backend's words. */
    data class CannotBuild(
        val reason: String,
    ) : ShipStart
}

/** Remembers which drawing was last written, so the deck's Ship label can show ✓ and the page can say so after coming back. */
class ShipMemory {
    private var last: Pair<Any, ShipResult>? = null

    /** The last result when it was written for [version], else null. */
    fun resultFor(version: Any): ShipResult? = last?.takeIf { it.first === version || it.first == version }?.second

    fun remember(
        version: Any,
        result: ShipResult,
    ) {
        last = version to result
    }

    companion object {
        /** The one the app shares. */
        val shared = ShipMemory()
    }
}

/**
 * Runs Ship: the block rule, then the build (the project's files, the compiler, the check on the compiled binary), then the write. It holds
 * no Compose and no platform code: the compiler, the checker and the writer come in as interfaces, so the same class builds on a computer,
 * where all three are real, on a phone, where the compiler is real and the check on the binary says it needs a computer, and in a browser,
 * where there is no compiler and it writes the folder without a font.
 *
 * **Nothing is written until everything before it has passed.** [ship] refuses while Check has fails and never starts; the build reads a
 * snapshot of the project and writes only to the compiler's temporary directory; the check on the binary stops the ship when it finds a
 * fail; and the writer puts the whole folder in place at once. So cancelling at any point, a failure, or a block leaves the project and the
 * target as they were. [cancel] stops a build in progress.
 */
class ShipController(
    private val scope: CoroutineScope,
    private val compile: CompileBackend,
    private val layerOne: LayerOneChecker,
    private val memory: ShipMemory = ShipMemory.shared,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val mutable = MutableStateFlow<ShipRunState>(ShipRunState.Idle)

    /** What the page draws. */
    val state: StateFlow<ShipRunState> = mutable.asStateFlow()

    private var job: Job? = null
    private var runId = 0L
    private val starting = Mutex()

    private fun gateOf(request: ShipRequest) =
        shipGate(
            request.report,
            request.layerOne,
            forGoogleFonts = request.mode == ShipMode.GOOGLE_FONTS,
            embeddingStated = request.subject.facts.embeddingStated,
            judged = request.judged,
            licence = request.subject.facts.licence,
        )

    /**
     * Starts shipping [request]. Answers [ShipStart.Blocked] without starting while Check has fails or has not run (layer two's, and layer
     * one's when [ShipRequest.layerOne] holds them), and [ShipStart.CannotBuild] where there is no compiler and the target cannot take a
     * folder without a font. Otherwise the page follows [state]. A run still going is stopped and **joined** first: only then does the new run
     * take over the state, so a run that is ending can never write over the one that follows it.
     */
    suspend fun ship(request: ShipRequest): ShipStart {
        val gate = gateOf(request)
        if (gate.blocked) return ShipStart.Blocked(gate)
        val compiler = compile.availability()
        if (compiler is BackendAvailability.Unavailable && !request.target.withoutFontOk) {
            return ShipStart.CannotBuild(compiler.reason)
        }
        starting.withLock {
            job?.cancelAndJoin()
            val id = ++runId
            mutable.value =
                ShipRunState.Building(initialSteps(compiler is BackendAvailability.Available), TimeSource.Monotonic.markNow(), emptyList())
            val started = scope.launch { run(id, request, compiler) }
            // A run cancelled before its first line never gets to say so itself. After any other end this changes nothing.
            started.invokeOnCompletion { finish(id, ShipRunState.Cancelled) }
            job = started
        }
        return ShipStart.Started
    }

    /**
     * Stops a build in progress. The state shows [ShipRunState.Building.cancelling] at once and becomes [ShipRunState.Cancelled] when the
     * run has stopped and cleaned up, which leaves the project and the target as they were; a write that had already begun to move the
     * folder into place is finished, and then the state is [ShipRunState.Done] with [ShipResult.closedDuringWrite].
     */
    fun cancel() {
        val job = job ?: return
        var requested = false
        mutable.update { now ->
            if (now is ShipRunState.Building) {
                requested = true
                now.copy(cancelling = true)
            } else {
                now
            }
        }
        if (requested) job.cancel()
    }

    /** Back to nothing started, from a finished or stopped state. */
    fun reset() {
        mutable.update { if (it is ShipRunState.Building) it else ShipRunState.Idle }
    }

    /** Returns when the run in hand has stopped and cleaned up after itself. A test waits on this instead of on the clock. */
    internal suspend fun settled() {
        job?.join()
    }

    private fun initialSteps(compiles: Boolean): List<ShipStepStatus> =
        ShipStep.entries.map { step ->
            val left = !compiles && (step == ShipStep.COMPILE || step == ShipStep.CHECK)
            ShipStepStatus(step, if (left) StepState.SKIPPED else StepState.WAITING)
        }

    /** Moves the state to [next] when run [id] is still the current one and building. A run that was cancelled ends as [ShipRunState.Cancelled]. */
    private fun finish(
        id: Long,
        next: ShipRunState,
    ) {
        mutable.update { now ->
            when {
                id != runId || now !is ShipRunState.Building -> now
                now.cancelling && next !is ShipRunState.Done -> ShipRunState.Cancelled
                else -> next
            }
        }
    }

    private suspend fun run(
        id: Long,
        request: ShipRequest,
        compiler: BackendAvailability,
    ) {
        val startedAt = TimeSource.Monotonic.markNow()
        val log = MutableStateFlow(emptyList<CompileLogLine>())
        val steps = initialSteps(compiler is BackendAvailability.Available).toMutableList()

        fun publish() {
            mutable.update { now ->
                if (id == runId &&
                    now is ShipRunState.Building
                ) {
                    now.copy(steps = steps.toList(), log = log.value.takeLast(LOG_KEPT))
                } else {
                    now
                }
            }
        }

        fun set(
            step: ShipStep,
            state: StepState,
            millis: Long? = null,
            note: String? = null,
        ) {
            steps[step.ordinal] = ShipStepStatus(step, state, millis, note)
            publish()
        }

        fun fail(
            step: ShipStep,
            cause: String,
        ) {
            steps[step.ordinal] = ShipStepStatus(step, StepState.FAILED, note = cause)
            finish(id, ShipRunState.Failed(step, cause, steps.toList(), log.value))
        }
        try {
            // 1. The project's files, as one consistent snapshot, so an autosave cannot race the build.
            set(ShipStep.UFO, StepState.RUNNING)
            val stepStart = TimeSource.Monotonic.markNow()
            val snapshot = withContext(work) { request.subject.check.snapshot() }
            val prefix = request.subject.masterPath.trim('/') + "/"
            // The folder gets the drawings whole: what a designer keeps in a UFO beside the letters is as much theirs as the letters are.
            val sources = withContext(work) { sourcesOf(snapshot, request.subject.whole()) }
            val ufo = sources.listFiles().filter { it.startsWith(prefix) }.associate { it.removePrefix(prefix) to sources.readBytes(it) }
            if (ufo.isEmpty()) {
                fail(ShipStep.UFO, "The project has no UFO at “${request.subject.masterPath}”, so there is nothing to ship.")
                return
            }
            set(ShipStep.UFO, StepState.DONE, stepStart.elapsedNow().inWholeMilliseconds)

            // 2 and 3. The font, and Google Fonts' own profile run on it, when this device can compile.
            var binary: ByteArray? = null
            var compileMillis: Long? = null
            var compiledWith = DEFAULT_COMPILER
            var checkLine: String? = null
            var checkSkipped: String? = null
            var layerOneReport: LayerOneReport? = null
            if (compiler is BackendAvailability.Available) {
                set(ShipStep.COMPILE, StepState.RUNNING)
                val compileStart = TimeSource.Monotonic.markNow()
                val result =
                    compile.compile(
                        // Google Fonts' house rules are for a font that is going to Google Fonts. Under the person's own licence only what the
                        // font needs to work, and what its licence says of embedding, are put right.
                        CompileRequest(
                            snapshot,
                            request.subject.source,
                            CompileOptions(
                                setOf(request.subject.format),
                                googleFontsFixes = request.mode == ShipMode.GOOGLE_FONTS,
                                freeEmbedding = request.mode == ShipMode.GOOGLE_FONTS || request.subject.facts.licence == LicenceKind.OFL,
                            ),
                        ),
                    ) { line ->
                        log.update { it + line }
                        publish()
                    }
                when (result) {
                    is CompileResult.Failure -> {
                        log.update { result.log }
                        fail(ShipStep.COMPILE, result.reason)
                        return
                    }

                    is CompileResult.NotImplemented -> {
                        log.update { result.log }
                        fail(ShipStep.COMPILE, result.planned)
                        return
                    }

                    is CompileResult.Success -> {
                        val compiled = result.binaries.firstOrNull { it.format == request.subject.format } ?: result.binaries.firstOrNull()
                        if (compiled == null) {
                            fail(ShipStep.COMPILE, "The compiler finished but wrote no font file, so there is nothing to ship.")
                            return
                        }
                        log.update { result.log }
                        compiledWith = result.compiler ?: DEFAULT_COMPILER
                        compileMillis = compileStart.elapsedNow().inWholeMilliseconds
                        set(ShipStep.COMPILE, StepState.DONE, compileMillis)
                        binary = compiled.bytes
                        val checkStart = TimeSource.Monotonic.markNow()
                        val availability = layerOne.availability()
                        if (availability is LayerOneAvailability.Unavailable) {
                            checkSkipped = availability.reason
                            set(ShipStep.CHECK, StepState.SKIPPED, note = availability.reason)
                        } else {
                            set(ShipStep.CHECK, StepState.RUNNING)
                            // Under the name the folder will give it: the profile judges a file by its name, and the UFO it came from
                            // may be called anything.
                            val shippedName =
                                shipFontPath(
                                    request.subject.facts,
                                    request.subject.ufoFolderName,
                                    request.subject.weights != null,
                                ).substringAfterLast('/')
                            val checked = layerOne.check(LayerOneInput(shippedName, compiled.bytes))
                            if (checked.isUnavailable) {
                                checkSkipped = checked.results.single().message
                                set(ShipStep.CHECK, StepState.SKIPPED, note = checkSkipped)
                            } else {
                                layerOneReport = checked
                                // Google Fonts' profile only stops a font that is going to Google Fonts.
                                val binaryGate =
                                    binaryGate(checked, request.subject.facts.embeddingStated).takeIf {
                                        request.mode ==
                                            ShipMode.GOOGLE_FONTS
                                    }
                                checkLine = layerOneLine(checked)
                                if (binaryGate != null && binaryGate.blocked) {
                                    steps[ShipStep.CHECK.ordinal] =
                                        ShipStepStatus(
                                            ShipStep.CHECK,
                                            StepState.FAILED,
                                            checkStart.elapsedNow().inWholeMilliseconds,
                                            checkLine,
                                        )
                                    finish(id, ShipRunState.Stopped(binaryGate.blockers, steps.toList(), log.value))
                                    return
                                }
                                set(ShipStep.CHECK, StepState.DONE, checkStart.elapsedNow().inWholeMilliseconds, checkLine)
                            }
                        }
                    }
                }
            }

            // 4. The folder, all at once.
            set(ShipStep.WRITE, StepState.RUNNING)
            val writeStart = TimeSource.Monotonic.markNow()
            val plan =
                withContext(work) {
                    buildShipPlan(
                        ShipInputs(
                            mode = request.mode,
                            facts = request.subject.facts,
                            font = request.subject.font,
                            brief = request.subject.brief,
                            ufoFolderName = request.subject.ufoFolderName,
                            ufo = ufo,
                            binary = binary,
                            category = request.category,
                            layerOne = layerOneReport?.let(::summaryOf),
                            dateAdded = request.dateAdded,
                            branch = request.branch,
                            compiler = compiledWith,
                            weights = request.subject.weights?.shipped(sources),
                            judged = gateOf(request).toJudge.map { it.title },
                        ),
                    )
                }
            val own = ownUfosIn(plan, request)
            val drafts =
                request.subject
                    .note(DRAFTS_NOTE)
                    .orEmpty()
                    .lines()
                    .filterTo(LinkedHashSet()) { it.isNotBlank() }
            val kept = writtenByHand(plan, request.target.writer, drafts)
            val report =
                try {
                    request.target.writer.write(
                        plan.files.filterKeys { path -> path !in kept && own.none { path.startsWith("$it/") } },
                        plan.ownedDirectories - own,
                    )
                } catch (e: TreeWriteException) {
                    fail(ShipStep.WRITE, e.message ?: "The folder could not be written.")
                    return
                }
            set(ShipStep.WRITE, StepState.DONE, writeStart.elapsedNow().inWholeMilliseconds)
            for (path in YOURS_TO_WRITE - kept.toSet()) plan.files[path]?.let { drafts += draftOf(path, it) }
            // The folder is written now: a Close that came while it was no longer stops what is only the note of it.
            val left =
                withContext(NonCancellable) {
                    request.subject.keepNote(DRAFTS_NOTE, drafts.joinToString("\n"))
                    leftBehind(plan, own, request)
                }
            val result =
                ShipResult(
                    target = request.target.label,
                    tree = plan.tree,
                    files = report.files,
                    bytes = report.bytes,
                    omissions = plan.omissions,
                    requestText = plan.requestText,
                    withFont = binary != null,
                    mode = request.mode,
                    compileMillis = compileMillis,
                    checkLine = checkLine,
                    checkSkipped = checkSkipped,
                    totalMillis = startedAt.elapsedNow().inWholeMilliseconds,
                    steps = steps.toList(),
                    replaced = report.replacements,
                    kept = kept,
                    left = left,
                    closedDuringWrite = (mutable.value as? ShipRunState.Building)?.cancelling == true,
                    compiler = compiledWith,
                )
            // The folder is written whatever became of the person's Close, so this is what the page says.
            memory.remember(request.subject.version, result)
            finish(id, ShipRunState.Done(result))
        } catch (cancelled: CancellationException) {
            finish(id, ShipRunState.Cancelled)
            throw cancelled
        } catch (failure: Throwable) {
            val running = steps.firstOrNull { it.state == StepState.RUNNING }?.step ?: ShipStep.UFO
            val why = failure.message ?: failure::class.simpleName
            fail(running, "The build stopped while ${running.activity}: $why. Nothing was written.")
        }
    }

    private companion object {
        const val LOG_KEPT = 200
    }
}

/**
 * [built], the files the font is built from, with what [whole] has in their UFOs besides: the letters of the font file and of the sources beside
 * it are then the same ones, also when somebody goes on drawing meanwhile.
 */
private fun sourcesOf(
    built: ProjectDirectory,
    whole: ProjectDirectory,
): ProjectDirectory {
    val files = built.listFiles().associateWith(built::readBytes).toMutableMap()
    for (path in whole.listFiles()) if (path !in files || path.endsWith("/layercontents.plist")) files[path] = whole.readBytes(path)
    return InMemoryProjectFiles(built.displayName, files)
}

/**
 * The UFO folders of [plan] that are the project's own, where the repository is written around the project. They are saved already, so they
 * are left as they are: a copy of a moment ago over them would undo what was drawn since.
 */
private suspend fun ownUfosIn(
    plan: ShipPlan,
    request: ShipRequest,
): Set<String> {
    val location = request.subject.location ?: return emptySet()
    val paths = request.subject.weights?.ufoPaths ?: listOf(request.subject.masterPath)
    return paths.mapNotNull { request.target.writer.placeOf(location, it.trim('/')) }.filter { it in plan.ownedDirectories }.toSet()
}

/**
 * The files of [plan] that are the person's to write and that they have written: the place holds them with other words than the draft's, and
 * not those of an earlier draft of ours either ([drafts], as [draftOf] writes them down), which nobody has touched and a new one replaces.
 */
private suspend fun writtenByHand(
    plan: ShipPlan,
    writer: TreeWriter,
    drafts: Set<String>,
): List<String> =
    YOURS_TO_WRITE.filter { path ->
        val draft = plan.files[path]
        val there = if (draft == null) null else writer.read(path)
        there != null && !there.contentEquals(draft) && draftOf(path, there) !in drafts
    }

/** The project's notes of what Ship wrote: the drafts of the files that are the person's to write, and the files of the last build in each place. */
private const val DRAFTS_NOTE = "ship-drafts"
private const val WRITTEN_NOTE = "ship-written"

/** One line that stands for the draft [bytes] of the file at [path]: its name and a checksum (FNV-1a). */
private fun draftOf(
    path: String,
    bytes: ByteArray,
): String {
    val sum = bytes.fold(0xcbf29ce484222325uL) { sum, byte -> (sum xor byte.toUByte().toULong()) * 0x100000001b3uL }
    return "$path ${sum.toString(16)}"
}

/**
 * What an earlier build put into this place and [plan] no longer has: the font under its former name, the licence it no longer goes by. The
 * files are left there, since only the person knows whether they still need them. A UFO, which is written whole, is told by its
 * `metainfo.plist`; one of the project's [own] is no copy. The project's note of what is there is brought up to date.
 */
private suspend fun leftBehind(
    plan: ShipPlan,
    own: Set<String>,
    request: ShipRequest,
): List<String> {
    val label = request.target.label
    val ours = { path: String -> own.any { path.startsWith("$it/") } }
    val inUfo = { path: String -> plan.ownedDirectories.any { path.startsWith("$it/") } }
    val now = plan.files.keys.filter { !ours(it) && (!inUfo(it) || it.endsWith(UFO_MARK)) }
    val notes =
        request.subject
            .note(WRITTEN_NOTE)
            .orEmpty()
            .lines()
            .filter { '\t' in it }
    val (here, elsewhere) = notes.partition { it.substringBefore('\t') == label }
    val left =
        here
            .map { it.substringAfter('\t') }
            .filter { path -> path !in now && !ours(path) && runCatching { request.target.writer.read(path) }.getOrNull() != null }
    request.subject.keepNote(WRITTEN_NOTE, (elsewhere + (now + left).map { "$label\t$it" }).joinToString("\n"))
    return left.map { if (it.endsWith(UFO_MARK)) it.removeSuffix("metainfo.plist") else it }.sorted()
}

private const val UFO_MARK = ".ufo/metainfo.plist"

/** `Fontbakery 0.12.10: 0 fail · 12 warn · 147 pass`: the tally of the check on the binary as one line. */
internal fun layerOneLine(report: LayerOneReport): String {
    val c = report.counts
    val tool = report.tool?.let { listOfNotNull(it.tool, it.version).joinToString(" ") }
    return (if (tool != null) "$tool: " else "") + "${c.fail} fail · ${c.warn} warn · ${c.pass} pass"
}

private fun summaryOf(report: LayerOneReport): LayerOneSummary {
    val tool = report.tool?.let { listOfNotNull(it.tool, it.version).joinToString(" ") } ?: "Google Fonts' tool"
    return LayerOneSummary(tool, report.counts.fail, report.counts.warn, report.counts.pass)
}
