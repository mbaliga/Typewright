// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.ship

import com.asoc.candlepunch.project.imports.LicenceKind
import com.asoc.candlepunch.qa.CheckStatus
import com.asoc.candlepunch.qa.LayerOneReport
import com.asoc.candlepunch.qa.report.CheckReport
import com.asoc.candlepunch.qa.report.CheckRoute
import com.asoc.candlepunch.qa.report.ReviewOrder
import com.asoc.candlepunch.qa.report.Severity
import com.asoc.candlepunch.qa.report.UndrawnWeight
import com.asoc.candlepunch.qa.report.WeightReport
import com.asoc.candlepunch.qa.report.plain

/** Which of the two layers of Check a [ShipBlocker] comes from. */
enum class BlockerSource(
    val label: String,
) {
    /** Candlepunch's own sixteen checks over the project's UFO. */
    LAYER_TWO("Check"),

    /** Google Fonts' own profile, run by Fontbakery or Fontspector on a compiled binary. */
    LAYER_ONE("Google Fonts' checks"),
}

/**
 * One fail that stops the build: where it comes from, its title, one sentence of what it found, and where a person goes to put it right
 * ([route]: the Font info value it is about, or the Check page).
 */
data class ShipBlocker(
    val source: BlockerSource,
    val id: String,
    val title: String,
    val sentence: String,
    val route: ShipRoute = ShipRoute.Check,
)

/**
 * The block rule (brief §12: "the Ship room is a checklist that produces a repository, blocked while Check has fails"): Ship stops while
 * Check has any fail, and Check's fails are layer two's, and layer one's when it has run on a compiled binary. A warn, a note or a check
 * that could not measure never stops it; a layer one that did not run (a phone, a browser, no Python) contributes nothing, because there is
 * nothing to count, and the screen says so rather than calling it a pass. **Ship also stops while Check has not run at all** ([checkRun]):
 * a report that does not exist is not a clean one.
 *
 * Much of what layer two finds is an estimate of ours, which a designer can disagree with: a rough or an inline face has many points because it
 * is one. For Google Fonts such a find stops the build until the person has [judged][canBeJudged] it. A font that goes out under the person's own
 * licence is stopped only by what makes a file nobody can use or may pass on: no name of its own, no licence, a weight nobody has drawn.
 */
class ShipGate(
    val blockers: List<ShipBlocker>,
    /** False when there was no report to read: Check has not looked at the project yet. */
    val checkRun: Boolean = true,
    /** Fails that do not stop this build, for the person to judge. */
    val toJudge: List<ShipBlocker> = emptyList(),
    /** Whether every blocker is an estimate of ours, so that the person can look at them and build anyway. */
    val canBeJudged: Boolean = false,
) {
    /** Whether the build is stopped. */
    val blocked: Boolean get() = !checkRun || blockers.isNotEmpty()

    /** How many fails there are. */
    val failCount: Int get() = blockers.size

    /** How many of them Check found: the font's licence is Ship's own to ask about, since Check does not know where the font is going. */
    val checkFails: Int get() = blockers.count { it.id != NOT_OFL }

    /** Check's page counts Google's own checks apart from Candlepunch's, so a number that holds both says so. */
    private val googles: String
        get() {
            val theirs = blockers.count { it.source == BlockerSource.LAYER_ONE }
            return if (theirs in 1 until checkFails) ", $theirs of them from Google's own checks" else ""
        }

    /** The licence is listed under the same line and not counted in it, so the line names it. */
    private val andTheLicence: String get() = if (failCount > checkFails) ", and the licence is to choose" else ""

    private val onlyTheLicence: Boolean get() = checkRun && blocked && checkFails == 0

    /** The checklist's first line: `Check has 4 things to fix`, `Check has nothing to fix`, or `Check has not run yet`. */
    fun title(): String =
        when {
            !checkRun -> "Check has not run yet"
            checkFails == 0 && toJudge.size == 1 -> "Check found 1 thing for you to judge"
            checkFails == 0 && toJudge.isNotEmpty() -> "Check found ${toJudge.size} things for you to judge"
            checkFails == 0 -> "Check has nothing to fix"
            checkFails == 1 -> "Check has 1 thing to fix$andTheLicence"
            else -> "Check has $checkFails things to fix$googles$andTheLicence"
        }

    /** The ink block under the checklist while the build is stopped: `The folder waits until Check has nothing to fix. 4 to go.` */
    fun blockedSentence(): String =
        when {
            !checkRun -> "The folder waits until Check has run."
            onlyTheLicence -> "The folder waits for a licence that Google Fonts takes."
            canBeJudged && failCount == 1 -> "The folder waits for you: this is our own estimate, not a rule of Google's."
            canBeJudged -> "The folder waits for you: these are our own estimate, not a rule of Google's."
            else -> "The folder waits until Check has nothing to fix. $checkFails to go."
        }

    /** What a tap on the dimmed build circle says. */
    fun explanation(): String =
        when {
            !checkRun -> "The folder waits until Check has run: it has not looked at this font yet."
            onlyTheLicence -> "Google Fonts takes only the Open Font License. Choose it, or ship the font under your own licence."
            canBeJudged -> "Look at what Check found first, then press Build it anyway: ${blockers.joinToString(", ") { it.title }}."
            blocked -> "Check has things to fix first: ${blockers.joinToString(", ") { it.title }}. Fix them in Check."
            else -> "Nothing blocks the build."
        }
}

/**
 * The gate for [report] (layer two, with [layerOne]'s fails when a layer-one report is given or attached to the report). A null [report]
 * blocks: Check has not run. Every weight that goes into the font file counts, a fail that several have once, with their names. With
 * [forGoogleFonts] false, for a repository under the person's own licence, layer one's fails are not counted, since that profile is for fonts
 * that go to Google Fonts, and of layer two's only [ALWAYS_NEEDED] stop the build. [judged] is whether the person has looked at what is only an
 * estimate of ours and builds anyway. [licence] is what the project's own licence lines read as: Google Fonts takes new families under the Open
 * Font License and no other, and the folder for it must not call a font by a licence it does not have.
 */
fun shipGate(
    report: CheckReport?,
    layerOne: LayerOneReport? = report?.layerOne,
    forGoogleFonts: Boolean = true,
    embeddingStated: Boolean = false,
    judged: Boolean = false,
    licence: LicenceKind = LicenceKind.OFL,
): ShipGate {
    if (report == null) return ShipGate(emptyList(), checkRun = false)
    val fails =
        (listOf(WeightReport(report.weight.orEmpty(), report)) + report.otherWeights)
            .flatMap { (weight, found) -> found.items.filter { it.severity == Severity.FAIL }.map { weight to it } }
            .groupBy { (_, item) -> item.id }
            .values
            .map { same ->
                val item = same.first().second
                val route =
                    (item.action?.route as? CheckRoute.OpenFontInfo)?.let { open -> ShipRoute.FontInfoAt(open.target) } ?: ShipRoute.Check
                val where = if (report.otherWeights.isEmpty()) "" else same.joinToString(", ", prefix = " · ") { it.first }
                ShipBlocker(
                    BlockerSource.LAYER_TWO,
                    item.id,
                    item.plain.title + where,
                    item.plain.advice ?: firstSentence(item.summary),
                    route,
                )
            }
    val all = fails + report.undrawn.map(::undrawnBlocker)
    if (forGoogleFonts) {
        val licenceStop = listOfNotNull(notOflBlocker(licence))
        val (estimates, rules) = all.partition { it.id !in ALWAYS_NEEDED && it.id != ReviewOrder.VERTICAL_METRICS }
        val stops = licenceStop + rules + layerOneBlockers(layerOne, embeddingStated)
        return when {
            judged -> ShipGate(stops, toJudge = estimates)
            else -> ShipGate((licenceStop + all + stops).distinct(), canBeJudged = stops.isEmpty() && estimates.isNotEmpty())
        }
    }
    val googles =
        (listOf(report) + report.otherWeights.map { it.report })
            .flatMap { found -> found.items.filter { it.severity == Severity.FAIL && it.googleOnly } }
            .mapTo(HashSet()) { it.id }
    val (stops, rest) = all.partition { it.id in ALWAYS_NEEDED && it.id !in googles }
    return ShipGate(stops, toJudge = rest)
}

private const val NOT_OFL = "licence/not-ofl"

/** What stops a folder for Google Fonts when the font is not under the Open Font License, or null when it is. */
private fun notOflBlocker(licence: LicenceKind): ShipBlocker? {
    if (licence == LicenceKind.OFL) return null
    val has = if (licence == LicenceKind.NONE) "This font states no licence yet." else "This font states ${licenceWords(licence)}."
    return ShipBlocker(
        BlockerSource.LAYER_TWO,
        NOT_OFL,
        "Google Fonts takes only the Open Font License",
        "$has Choose the Open Font License, or ship it under your own licence.",
        ShipRoute.FontInfo(ShipFontInfoField.LICENCE_TEXT),
    )
}

private const val NOT_DRAWN = "weights/not-drawn"
private const val PARTLY_DRAWN = "weights/partly-drawn"

private fun undrawnBlocker(found: UndrawnWeight): ShipBlocker {
    val letters = if (found.letters == 1) "1 letter" else "${found.letters} letters"
    return if (found.all) {
        ShipBlocker(
            BlockerSource.LAYER_TWO,
            NOT_DRAWN,
            "${found.weight} is not drawn yet",
            "Every letter in it is still the one of ${found.of}. Draw it, or take it out of the font.",
            ShipRoute.Weights,
        )
    } else {
        ShipBlocker(
            BlockerSource.LAYER_TWO,
            PARTLY_DRAWN,
            "$letters of ${found.weight} still as in ${found.of}",
            "Draw what is missing, unless the two are meant to be alike there.",
            ShipRoute.Weights,
        )
    }
}

/**
 * What no font file goes out without, wherever it goes: a name of its own, a licence that says what others may do, and in every weight it says
 * it has a drawing of that weight, and something to see in every letter it answers to.
 */
private val ALWAYS_NEEDED = setOf(ReviewOrder.BLANK, ReviewOrder.NAMES, ReviewOrder.LICENCE, NOT_DRAWN)

/**
 * The gate for a compiled binary alone: the fails of Google Fonts' own profile on it, and nothing of layer two. [embeddingStated] is whether
 * the project states the embedding setting, which changes what the `fsType` fail says (see [shipGate]).
 */
fun binaryGate(
    layerOne: LayerOneReport,
    embeddingStated: Boolean = false,
): ShipGate = ShipGate(layerOneBlockers(layerOne, embeddingStated))

private const val FSTYPE_CHECK = "com.google.fonts/check/fstype"

/** What the `fsType` fail says when the project states the embedding setting: whose it is, and that the build left it as stated. */
const val EMBEDDING_STATED_SENTENCE: String =
    "Your project states an embedding restriction (openTypeOS2Type), which Google Fonts does not take; Candlepunch left it as you stated it."

private fun layerOneBlockers(
    layerOne: LayerOneReport?,
    embeddingStated: Boolean,
): List<ShipBlocker> {
    if (layerOne == null || layerOne.isUnavailable) return emptyList()
    return layerOne.results
        .filter { it.status == CheckStatus.FAIL }
        .map {
            val sentence = if (it.id == FSTYPE_CHECK && embeddingStated) EMBEDDING_STATED_SENTENCE else firstSentence(it.message)
            ShipBlocker(BlockerSource.LAYER_ONE, it.id, it.title ?: it.id, sentence, layerOneRoute(it.id))
        }
}

/**
 * Where a fail of Google Fonts' profile on the binary is put right: the Font info value that the check reads, for the checks whose ids name
 * one (the embedding setting is part of the licence; the file name is made from the family and style), and the Check page for the rest.
 * The ids are the ones Fontbakery 0.12 gives these checks.
 */
internal fun layerOneRoute(id: String): ShipRoute =
    when (id) {
        FSTYPE_CHECK, "com.google.fonts/check/name/license", "com.google.fonts/check/name/license_url" -> {
            ShipRoute.FontInfo(ShipFontInfoField.LICENCE_TEXT)
        }

        "com.google.fonts/check/font_copyright", "com.google.fonts/check/name/rfn" -> {
            ShipRoute.FontInfo(ShipFontInfoField.COPYRIGHT)
        }

        "com.google.fonts/check/canonical_filename",
        "com.google.fonts/check/name/family_and_style_max_length",
        "com.google.fonts/check/name/family_name_compliance",
        "com.google.fonts/check/name/familyname_first_char",
        "com.google.fonts/check/name/italic_names",
        "com.google.fonts/check/name/match_familyname_fullfont",
        -> {
            ShipRoute.FontInfo(ShipFontInfoField.FAMILY)
        }

        "com.google.fonts/check/vendor_id" -> {
            ShipRoute.FontInfo(ShipFontInfoField.VENDOR_ID)
        }

        else -> {
            ShipRoute.Check
        }
    }

/**
 * The first sentence of a finding's words (the first line, up to its first full stop followed by a space), cut at [LIMIT] characters at a
 * word, so that a list of fails stays a list and each fail is one line a person can take in.
 */
fun firstSentence(message: String): String {
    val line =
        message
            .trim()
            .lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
    val stop = SENTENCE_END.find(line)
    val sentence = if (stop != null) line.substring(0, stop.range.first + 1) else line
    if (sentence.length <= LIMIT) return sentence
    val cut = sentence.take(LIMIT).substringBeforeLast(' ', sentence.take(LIMIT))
    return cut.trimEnd('.', ',', ';', ':') + "…"
}

private const val LIMIT = 160
private val SENTENCE_END = Regex("""[.!?](?=\s)""")
