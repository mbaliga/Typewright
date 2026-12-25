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
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter
import com.asoc.candlepunch.ui.capture.LocalFileExporter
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
    val request = CompileRequest(subject.check.snapshot(), subject.source, CompileOptions(formats = setOf(subject.format)))
    val built =
        when (val result = backend.compile(request)) {
            is CompileResult.NotImplemented -> return "The font was not built. ${result.planned}"
            is CompileResult.Failure -> return "The font was not built. ${result.reason}"
            is CompileResult.Success -> result.binaries.firstOrNull { it.format == subject.format } ?: result.binaries.firstOrNull()
        } ?: return "The compiler finished but wrote no font file."
    val name = built.fileName.ifBlank { subject.check.binaryName }
    val whole = if (subject.weights == null) "" else " It has every weight."
    val inside = subject.oneWeightBecause?.let { " $it" } ?: whole
    return when (val outcome = exporter.export(name, FONT_MIME, built.bytes)) {
        is ExportOutcome.Saved -> "Saved ${outcome.where}.$inside"
        is ExportOutcome.Handed -> outcome.sentence + inside
        ExportOutcome.Cancelled -> null
        is ExportOutcome.Failed -> "The font was built and not saved. ${outcome.message}"
    }
}

/** Saving a font to try, from any page that offers it: whether this device can build one, what is happening, and what came of the last one. */
@Stable
class TrialFont internal constructor(
    private val project: OpenProject?,
    private val backend: CompileBackend,
    private val exporter: FileExporter,
    private val scope: CoroutineScope,
) {
    var available: Boolean by mutableStateOf(false)
        internal set
    var building: Boolean by mutableStateOf(false)
        private set

    /** The line that says what happened to the last one; null before the first and after one the person called off. */
    var said: String? by mutableStateOf(null)
        private set

    fun save() {
        if (building) return
        val subject = project?.let { shipSubjectOf(it) } ?: return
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
    val trial =
        remember(project?.session, project?.state?.font, project?.master?.id, exporter) { TrialFont(project, backend, exporter, scope) }
    LaunchedEffect(trial) { trial.available = project != null && backend.availability() is BackendAvailability.Available }
    return trial
}

private const val FONT_MIME = "font/ttf"
