// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.ship

import com.asoc.candlepunch.brief.genreByKey
import com.asoc.candlepunch.brief.useById
import com.asoc.candlepunch.compile.CompileSource
import com.asoc.candlepunch.compile.OutputFormat
import com.asoc.candlepunch.compile.ProjectDirectory
import com.asoc.candlepunch.project.FontWeights
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.qa.corpus.NodeEconomyCorpus
import com.asoc.candlepunch.qa.corpus.StyleAtlas
import com.asoc.candlepunch.qa.report.CheckInputs
import com.asoc.candlepunch.qa.report.CheckReport
import com.asoc.candlepunch.qa.report.ReviewOrder
import com.asoc.candlepunch.qa.report.UndrawnWeight
import com.asoc.candlepunch.qa.report.WeightReport
import com.asoc.candlepunch.qa.report.buildCheckReport
import com.asoc.candlepunch.qa.report.familyNamesCompared
import com.asoc.candlepunch.qa.ship.GfCategory
import com.asoc.candlepunch.qa.ship.ShipBrief
import com.asoc.candlepunch.qa.ship.ShipFacts
import com.asoc.candlepunch.qa.ship.ShipFont
import com.asoc.candlepunch.qa.ship.ShipNames
import com.asoc.candlepunch.qa.ship.ShipWeights
import com.asoc.candlepunch.qa.ship.firstSentence
import com.asoc.candlepunch.ui.check.CheckSubject
import com.asoc.candlepunch.ui.check.checkSubjectOf
import com.asoc.candlepunch.ui.deck.StationStatus
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.project.ProjectDataPacks
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.StyleOrigin
import com.asoc.candlepunch.ui.project.projectStyle

/**
 * The open project as Ship reads it: the [check] subject (the UFO layer two measures, a consistent snapshot of the project's files, and a
 * version that changes whenever the font does), the [facts] its font info states, what the font covers, what the brief says in words, and the
 * category Candlepunch reads out of a class the person gave. Everything is the project's own; nothing is a stand-in.
 */
class ShipSubject(
    val check: CheckSubject,
    val facts: ShipFacts,
    val font: ShipFont,
    val brief: ShipBrief,
    /** The category the person's declared or confirmed style class reads as, or null (no class, or a class only our own estimate read). */
    val categoryReading: GfCategory?,
    /** The class that reading came from, in words (`art deco display`), for the line that says so. */
    val categoryFromClass: String?,
    /** The folder name of the master's UFO in the project (`HyleDeco-Regular.ufo`). */
    val ufoFolderName: String,
    /** Every weight, for a font of several that all match and so goes out as one file; null otherwise. */
    val weights: SubjectWeights? = null,
    /** Why a font of several weights is still built from one, in a sentence, or null. */
    val oneWeightBecause: String? = null,
    /** What Check reads of every other weight that goes into the same font file, by its name (measured when asked for), and [weightName], this one's. */
    val otherWeights: () -> List<Pair<String, CheckInputs>> = { emptyList() },
    val weightName: String? = null,
    /** The weights in the font file that still hold letters of the weight they were copied from (compared when asked for). */
    val undrawn: () -> List<UndrawnWeight> = { emptyList() },
    /** Where the project is, for a person who writes the repository around it. */
    val location: ProjectLocation? = null,
    /** The project's files with everything its UFOs hold that no build needs: other layers, pictures and data. Saved before they are read. */
    val whole: suspend () -> ProjectDirectory = check.snapshot,
    /** What Ship remembers with the project between builds, by name, and how it keeps it. */
    val note: suspend (String) -> String? = { null },
    val keepNote: (String, String?) -> Unit = { _, _ -> },
) {
    /** What the font file is built from: every weight as one font where they match, else the open weight alone. */
    val source: CompileSource get() = weights?.let { CompileSource.Designspace(it.designspacePath) } ?: CompileSource.Ufo(masterPath)

    /** The kind of font file that makes. */
    val format: OutputFormat get() = if (weights != null) OutputFormat.VARIABLE_TTF else OutputFormat.TTF

    /** The path of the master's UFO in the project's files. */
    val masterPath: String get() = check.masterPath

    /** Changes whenever the font does. */
    val version: Any get() = check.version

    /** The name the page is titled with: the family, else the project's name. */
    val title: String get() = facts.family ?: check.name
}

/** The weights of a font that goes out as one file: where the project's snapshot has the designspace and the UFOs, and the two ends of the axis. */
class SubjectWeights(
    val designspacePath: String,
    val ufoPaths: List<String>,
    val lightest: Pair<String, Int>,
    val heaviest: Pair<String, Int>,
) {
    /** The same with nothing in the files yet, for the names a page shows before anything is built. */
    fun preview(): ShipWeights =
        ShipWeights(designspacePath, ByteArray(0), ufoPaths.associateWith { mapOf("metainfo.plist" to ByteArray(0)) }, lightest, heaviest)

    /** What the folder is made of, out of [files], the project as it was built. */
    fun shipped(files: ProjectDirectory): ShipWeights {
        val all = files.listFiles()
        return ShipWeights(
            designspaceName = designspacePath,
            designspace = files.readBytes(designspacePath),
            ufos =
                ufoPaths.associateWith { path ->
                    all.filter { it.startsWith("$path/") }.associate { it.removePrefix("$path/") to files.readBytes(it) }
                },
            lightest = lightest,
            heaviest = heaviest,
        )
    }
}

private fun weightsOf(project: OpenProject): SubjectWeights? {
    val font = project.state.font
    val (path, _) = FontWeights.designspaceOf(font, project.manifest.name) ?: return null
    val order = font.masters.sortedBy { it.weight }
    val (first, last) = order.first() to order.last()
    return SubjectWeights(path, order.map { it.path }, first.styleName to first.weight, last.styleName to last.weight)
}

/** [project] as Ship reads it, or null when the project has no master font. */
fun shipSubjectOf(
    project: OpenProject,
    corpus: NodeEconomyCorpus? = ProjectDataPacks.corpus,
    atlas: StyleAtlas? = ProjectDataPacks.atlas,
): ShipSubject? {
    val check = checkSubjectOf(project, corpus, atlas) ?: return null
    val master = project.master ?: return null
    val font = ProjectFont.of(master)
    val ufo = master.ufo
    val ethos = project.manifest.brief.ethos
    val genre = genreByKey(project.manifest.brief.styleClass.confirmed ?: project.manifest.brief.styleClass.declared ?: ethos?.genre)
    val uses = ethos?.uses.orEmpty().mapNotNull { useById(it)?.name }
    val style = projectStyle(project.manifest, font, atlas)
    val fromClass = style?.takeIf { it.origin != StyleOrigin.DETECTED }
    val unmatched = FontWeights.firstUnmatched(project.state.font)
    return ShipSubject(
        check = check,
        facts = ShipFacts.of(ufo.fontInfo),
        font =
            ShipFont(
                glyphCount = ufo.glyphs.size,
                codepoints = ufo.glyphs.flatMapTo(HashSet()) { it.unicodes },
                scripts = project.manifest.scripts,
                capHeight = ufo.fontInfo.capHeight,
                xHeight = ufo.fontInfo.xHeight,
            ),
        brief = ShipBrief(genre = genre?.name, uses = uses),
        categoryReading = fromClass?.let { GfCategory.fromStyleKey(it.key) },
        categoryFromClass = fromClass?.name?.lowercase(),
        ufoFolderName = master.path.substringAfterLast('/'),
        weights = if (unmatched == null) weightsOf(project) else null,
        oneWeightBecause =
            unmatched?.let {
                "Only ${master.styleName} is in it: ${it.other.styleName} does not match ${it.reference.styleName} in every letter yet."
            },
        otherWeights = {
            // Weights that don't match go out one by one, so only this one is in the file.
            val others =
                if (unmatched == null) {
                    project.state.font.masters
                        .filter { it.id != master.id }
                } else {
                    emptyList()
                }
            others.mapNotNull { other ->
                checkSubjectOf(OpenProject(project.session, project.state, other.id), corpus, atlas)?.let { other.styleName to it.inputs }
            }
        },
        weightName = master.styleName,
        undrawn = {
            val weights = if (unmatched == null) project.state.font.masters else listOf(master)
            weights.mapNotNull { weight ->
                FontWeights.stillCopied(project.state.font, weight)?.let {
                    UndrawnWeight(weight.styleName, it.of.styleName, it.letters.size, it.all)
                }
            }
        },
        location = project.session.store.location,
        whole = {
            project.session.flush()
            project.session.buildSnapshot(includeBuild = false, withKeptFiles = true)
        },
        note = project.session::note,
        keepNote = project.session::keepNote,
    )
}

/** What Candlepunch's own checks say of the font as it will go out: this weight, and with it every other one in the same file. */
fun shipReportOf(subject: ShipSubject): CheckReport =
    buildCheckReport(subject.check.inputs).copy(
        weight = subject.weightName,
        otherWeights = subject.otherWeights().map { (weight, inputs) -> WeightReport(weight, buildCheckReport(inputs)) },
        undrawn = subject.undrawn(),
    )

/**
 * The shape the deck's Ship label carries: ● while Check has fails (the same mark Check's label gets), ✓ once this exact drawing has been
 * written, otherwise ○, nothing started. [failCount] is null while there is no report to read.
 */
fun shipStationStatus(
    failCount: Int?,
    shippedThisDrawing: Boolean,
): StationStatus? =
    when {
        shippedThisDrawing -> StationStatus.DONE
        failCount == null -> null
        failCount > 0 -> StationStatus.TO_REFIT
        else -> StationStatus.NOT_STARTED
    }

/**
 * What the Names check found in [report]: its severity, its first sentence, and how many family names it compared this one with (from
 * [inputs]), or null when there is no report or Check has no Names item.
 */
internal fun namesFound(
    report: CheckReport?,
    inputs: CheckInputs,
): ShipNames? {
    val item = report?.item(ReviewOrder.NAMES) ?: return null
    return ShipNames(item.severity, firstSentence(item.summary), familyNamesCompared(inputs).takeIf { it > 0 })
}
