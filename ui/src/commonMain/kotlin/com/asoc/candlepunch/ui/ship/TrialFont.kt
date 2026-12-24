// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.ship

import com.asoc.candlepunch.compile.CompileBackend
import com.asoc.candlepunch.compile.CompileRequest
import com.asoc.candlepunch.compile.CompileResult
import com.asoc.candlepunch.compile.CompileSource
import com.asoc.candlepunch.compile.OutputFormat
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter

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
    val request = CompileRequest(subject.check.snapshot(), CompileSource.Ufo(subject.masterPath))
    val built =
        when (val result = backend.compile(request)) {
            is CompileResult.NotImplemented -> return "The font was not built. ${result.planned}"
            is CompileResult.Failure -> return "The font was not built. ${result.reason}"
            is CompileResult.Success -> result.binaries.firstOrNull { it.format == OutputFormat.TTF } ?: result.binaries.firstOrNull()
        } ?: return "The compiler finished but wrote no font file."
    val name = built.fileName.ifBlank { subject.check.binaryName }
    return when (val outcome = exporter.export(name, FONT_MIME, built.bytes)) {
        is ExportOutcome.Saved -> "Saved ${outcome.where}."
        is ExportOutcome.Handed -> outcome.sentence
        ExportOutcome.Cancelled -> null
        is ExportOutcome.Failed -> "The font was built and not saved. ${outcome.message}"
    }
}

private const val FONT_MIME = "font/ttf"
