// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.ship

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.asoc.candlepunch.compile.BackendAvailability
import com.asoc.candlepunch.compile.CompileBackend
import com.asoc.candlepunch.compile.CompileOptions
import com.asoc.candlepunch.compile.CompileRequest
import com.asoc.candlepunch.compile.CompileResult
import com.asoc.candlepunch.compile.OutputFormat
import com.asoc.candlepunch.compile.platformCompileBackend
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.imports.LicenceKind
import com.asoc.candlepunch.qa.report.oneWidthForAll
import com.asoc.candlepunch.qa.ship.shipFontPath
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter
import com.asoc.candlepunch.ui.capture.LocalFileExporter
import com.asoc.candlepunch.ui.project.LocalNameFirst
import com.asoc.candlepunch.ui.project.NameFirst
import com.asoc.candlepunch.ui.project.OpenProject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The font as it stands, saved as one file to install and type with (docs/SHIP.md, "A font to try"). The block rule does not hold it back:
 * trying a font is how a designer finds what is wrong with it, and what this writes is not the release. No repository, no fix-ups and no
 * check come with it. Answers the line that says what happened, or null when the person changed their mind.
 */
internal suspend fun saveTrialFont(
    subject: ShipSubject,
    backend: CompileBackend,
    exporter: FileExporter,
): String? {
    // The font is the person's, so what it says about being embedded stays as they wrote it, unless its licence is the open one.
    val options = CompileOptions(formats = setOf(subject.format), freeEmbedding = subject.facts.licence == LicenceKind.OFL)
    val request = CompileRequest(subject.check.snapshot(), subject.source, options)
    val built =
        when (val result = backend.compile(request)) {
            is CompileResult.NotImplemented -> return "The font was not built. ${result.planned}"
            is CompileResult.Failure -> return "The font was not built. ${result.reason}"
            is CompileResult.Success -> result.binaries.firstOrNull { it.format == subject.format } ?: result.binaries.firstOrNull()
        } ?: return "The compiler finished but wrote no font file."
    val name = trialFileName(subject)
    val whole = if (subject.weights == null) "" else " It has every weight."
    val unspaced = if (oneWidthForAll(subject.check.inputs.project) == null) "" else NOT_SPACED
    val copies =
        subject.undrawn().joinToString("") {
            if (it.all) {
                " ${it.weight} is not drawn yet and looks like ${it.of}."
            } else {
                " In ${it.weight}, ${it.letters} letters are still ${it.of}'s."
            }
        }
    val inside = (subject.oneWeightBecause?.let { " $it" } ?: whole) + copies + unspaced
    return when (val outcome = exporter.export(name, FONT_MIME, built.bytes)) {
        is ExportOutcome.Saved -> "Saved ${outcome.where}.$inside ${ShipText.TRIAL_NEXT}"
        is ExportOutcome.Handed -> "${outcome.sentence}$inside ${ShipText.TRIAL_NEXT}"
        ExportOutcome.Cancelled -> null
        is ExportOutcome.Failed -> "The font was built and not saved. ${outcome.message}"
    }
}

/**
 * What the saved file is called: the name the font has now, not the one its folder was made with. `HyleDeco-Regular.ttf`, and
 * `HyleDeco-Variable.ttf` for every weight in one, since the brackets that Google's repositories ask for read as a broken name anywhere else.
 */
internal fun trialFileName(subject: ShipSubject): String =
    shipFontPath(subject.facts, subject.ufoFolderName, weights = subject.weights != null)
        .substringAfterLast('/')
        .replace("[wght]", "-Variable")

/** Saving a font to try, from any page that offers it: whether this device can build one, what is happening, and what came of the last one. */
@Stable
class TrialFont internal constructor(
    private val session: ProjectSession?,
    private val backend: CompileBackend,
    private val exporter: FileExporter,
    private val scope: CoroutineScope,
    private val nameFirst: NameFirst?,
) {
    var available: Boolean by mutableStateOf(false)
        internal set
    var building: Boolean by mutableStateOf(false)
        private set

    /** The line that says what happened to the last one; null before the first and after one the person called off. */
    var said: String? by mutableStateOf(null)
        private set

    /** Forgets what was said, once the font it was said of has changed. */
    internal fun forget() {
        said = null
    }

    /** Saves the font as it stands, after asking for its name if it has none yet. */
    fun save() {
        val open = session ?: return
        if (nameFirst == null) build(open) else nameFirst.before(open) { build(open) }
    }

    private fun build(open: ProjectSession) {
        if (building) return
        // Read now and not when the page was drawn: the name may have been given a moment ago.
        val subject = shipSubjectOf(OpenProject(open, open.state.value, open.openMaster.value)) ?: return
        building = true
        said = null
        scope.launch {
            try {
                said = saveTrialFont(subject, backend, exporter)
            } finally {
                building = false
            }
        }
    }
}

@Composable
fun rememberTrialFont(project: OpenProject?): TrialFont {
    val backend = remember { platformCompileBackend() }
    val exporter = LocalFileExporter.current
    val scope = rememberCoroutineScope()
    val nameFirst = LocalNameFirst.current
    val trial = remember(project?.session, exporter, nameFirst) { TrialFont(project?.session, backend, exporter, scope, nameFirst) }
    LaunchedEffect(trial, project?.state?.font, project?.master?.id) { trial.forget() }
    LaunchedEffect(trial) { trial.available = project != null && backend.availability() is BackendAvailability.Available }
    return trial
}

/** Said with a font whose letters all have one width: it is what the person will see first when they type with it. */
private const val NOT_SPACED = " Every letter in it takes the same room; Space, under Suggest, gives each the room its shape needs."

private const val FONT_MIME = "font/ttf"
