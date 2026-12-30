// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.ship

import com.asoc.candlepunch.project.imports.LicenceKind

/** The two kinds of repository Ship writes: Google Fonts' upstream layout, or a plain one under a licence the person chose. */
enum class ShipMode(
    val label: String,
) {
    GOOGLE_FONTS("Google Fonts"),
    OWN_LICENCE("Own licence"),
}

/**
 * The five categories Google Fonts' `METADATA.pb` accepts for a family (Fontbakery's `metadata/category` check lists exactly these).
 * [fromStyleKey] is Candlepunch's own reading of a style class, which the screen calls our own estimate: the person can choose another.
 */
enum class GfCategory(
    val protoName: String,
    val label: String,
) {
    SANS_SERIF("SANS_SERIF", "Sans serif"),
    SERIF("SERIF", "Serif"),
    DISPLAY("DISPLAY", "Display"),
    HANDWRITING("HANDWRITING", "Handwriting"),
    MONOSPACE("MONOSPACE", "Monospace"),
    ;

    companion object {
        /**
         * The category Candlepunch reads a style-atlas class (`sans-geometric`, `slab`, `script-formal`…) as, or null for a key it does not
         * know: a class added to the atlas later reads as none until it is put here, never as a guess. The table follows the groups the brief's
         * own genre list puts each class in (a test in `ui` holds the two together): a fat face is a display face, a script is handwriting.
         */
        fun fromStyleKey(key: String?): GfCategory? = key?.let { BY_STYLE_KEY[it] }

        private val BY_STYLE_KEY: Map<String, GfCategory> =
            mapOf(
                "sans-geometric" to SANS_SERIF,
                "sans-grotesque" to SANS_SERIF,
                "sans-neogrotesque" to SANS_SERIF,
                "sans-humanist" to SANS_SERIF,
                "sans-rounded" to SANS_SERIF,
                "sans-superellipse" to SANS_SERIF,
                "sans-glyphic" to SANS_SERIF,
                "serif-garalde" to SERIF,
                "serif-transitional" to SERIF,
                "serif-didone" to SERIF,
                "serif-venetian" to SERIF,
                "serif-scotch" to SERIF,
                "serif-fatface" to DISPLAY,
                "slab" to SERIF,
                "script-formal" to HANDWRITING,
                "script-informal" to HANDWRITING,
                "script-handwritten" to HANDWRITING,
                "display-artdeco" to DISPLAY,
                "display-techno" to DISPLAY,
                "display-stencil" to DISPLAY,
                "display-inline" to DISPLAY,
                "blackletter" to DISPLAY,
                "monospace" to MONOSPACE,
            )
    }
}

/** What the font covers, for the subsets `METADATA.pb` names and the description's one measured paragraph. */
class ShipFont(
    val glyphCount: Int,
    val codepoints: Set<Int>,
    /** The scripts the project says it covers, by ISO 15924 tag (`Latn`). */
    val scripts: List<String>,
    val capHeight: Int?,
    val xHeight: Int?,
)

/** What the brief says in words, when it says anything: the genre's name and the uses. Both are the person's choices; neither is ever guessed. */
class ShipBrief(
    val genre: String? = null,
    val uses: List<String> = emptyList(),
)

/** What a layer-one tool said of the compiled font, for the line in the request text. */
class LayerOneSummary(
    val tool: String,
    val fail: Int,
    val warn: Int,
    val pass: Int,
)

/** A font of several weights as the folder holds it: every weight's own UFO and the designspace that ties them, for one font file with a weight axis. */
class ShipWeights(
    /** `HyleSans.designspace`: its name, beside the UFOs in `sources/`, and what it says. */
    val designspaceName: String,
    val designspace: ByteArray,
    /** Each weight's UFO files, by the folder name the designspace gives it. */
    val ufos: Map<String, Map<String, ByteArray>>,
    /** The names of the lightest and the heaviest weight, and their numbers. */
    val lightest: Pair<String, Int>,
    val heaviest: Pair<String, Int>,
)

/** Everything [buildShipPlan] reads. [ufo] holds the master UFO's files exactly as the session wrote them, keyed by path inside the UFO. */
class ShipInputs(
    val mode: ShipMode,
    val facts: ShipFacts,
    val font: ShipFont,
    val brief: ShipBrief,
    val ufoFolderName: String,
    val ufo: Map<String, ByteArray>,
    /** The compiled font, or null where nothing was compiled (a browser, or an app built without a compiler): then only the files that do not describe a binary are written. */
    val binary: ByteArray?,
    val category: GfCategory?,
    val layerOne: LayerOneSummary?,
    /**
     * The day Google Fonts added the family, `2026-10-24`, when the person states it; null otherwise, and then `METADATA.pb` has no
     * `date_added` line. The project does not know this day (Google Fonts sets it when it accepts a family), and the day the folder is made is
     * not it, so it is never filled in.
     */
    val dateAdded: String? = null,
    /**
     * The branch of the person's repository that Google Fonts' tooling should follow, when the person states it; null otherwise, and then there
     * is no `upstream.yaml`: the project is not a git repository and does not know it, and a file with a guessed branch would send the tooling
     * to a branch that may not exist.
     */
    val branch: String? = null,
    /** What compiled [binary], for the request text: "fontmake", "fontc 2.0.1". */
    val compiler: String = DEFAULT_COMPILER,
    /** Every weight, for a font of several that goes out as one file; [ufo] and [facts] are then those of the weight it opens on. */
    val weights: ShipWeights? = null,
    /** What Check found that the person looked at and let stand, by its title: the request says it, so that a reviewer is not left to find it. */
    val judged: List<String> = emptyList(),
)

/** The compiler a font is taken to be made with where nothing says otherwise: the one Google Fonts' own pipeline runs. */
const val DEFAULT_COMPILER: String = "fontmake"

/** A file the plan leaves out and the reason, in a sentence the screen can show. */
data class Omission(
    val path: String,
    val reason: String,
)

/**
 * The repository folder as data: every file by path, the files left out and why, the text of the request a person pastes, and the
 * family directory Google Fonts would receive. It is a pure function of [ShipInputs]; writing it is a platform's business.
 */
class ShipPlan(
    val files: Map<String, ByteArray>,
    val omissions: List<Omission>,
    /** The request text for an issue or a pull request, or null in a mode that does not ask Google Fonts for anything. */
    val requestText: String?,
    /** `hyledeco`: the directory name under `ofl/` that Google Fonts would give the family. */
    val familyDirectory: String?,
    /** The files as `upstream.yaml` maps them into Google Fonts' `ofl/<family>/`: destination path to bytes. */
    val familyFiles: Map<String, ByteArray>,
    /** The folders a writer replaces as a whole (the UFO), so that a glyph deleted since the last write does not linger in the old copy. */
    val ownedDirectories: List<String>,
) {
    /** Every path in the folder, sorted. */
    val paths: List<String> get() = files.keys.sorted()

    /**
     * The folder as a person reads it: every file, with the UFO's files folded into the one line `sources/<name>.ufo/`, sorted. A write reports
     * its files by these names, and a page that says what an existing folder loses lists them.
     */
    val tree: List<String>
        get() =
            paths
                .map { path -> ownedDirectories.firstOrNull { path.startsWith("$it/") }?.let { "$it/" } ?: path }
                .distinct()

    /**
     * The folder as the board draws it, five lines at most: the font, the UFO, the licence and authors files, the description, and the
     * METADATA and upstream files, each line holding the files of its kind that are in this folder (`OFL.txt · AUTHORS.txt`). A line with no
     * file in it is left out. Everything else in the folder is in [alsoWritten].
     */
    val boardLines: List<String>
        get() = boardGroups().first

    /** The files in the folder that are on none of the [boardLines], by name (the request text under `documentation/`). */
    val alsoWritten: List<String>
        get() = boardGroups().second

    private fun boardGroups(): Pair<List<String>, List<String>> {
        val entries = tree.map { it.removeSuffix("/") }
        val taken = HashSet<String>()

        fun line(vararg wanted: (String) -> Boolean): String? {
            val found = wanted.flatMap { match -> entries.filter(match) }.distinct()
            taken += found
            // Files of one folder name it once: `sources/HyleSans-Bold.ufo · HyleSans-Regular.ufo`.
            val folder = found.firstOrNull()?.substringBeforeLast('/', "").orEmpty()
            val shared = folder.isNotEmpty() && found.all { it.substringBeforeLast('/', "") == folder }
            return found.takeIf { it.isNotEmpty() }?.let { all ->
                if (shared) "$folder/" + all.joinToString(" · ") { it.substringAfterLast('/') } else all.joinToString(" · ")
            }
        }
        val lines =
            listOfNotNull(
                line({ it.startsWith("fonts/") }),
                line({ it.startsWith("sources/") }),
                line({ it == "OFL.txt" || it == "LICENSE.txt" }, { it == "AUTHORS.txt" }),
                line({ it == "DESCRIPTION.en_us.html" }),
                line({ it == "METADATA.pb" }, { it == "upstream.yaml" }),
            )
        return lines to entries.filter { it !in taken }
    }
}

/**
 * The files of the folder that begin as a draft and are the person's to write: a build never puts its draft over what they have made of it. The
 * rest is worked out from the project each time, so that a corrected copyright line or a new version reaches every file that holds it.
 */
val YOURS_TO_WRITE: Set<String> = setOf("DESCRIPTION.en_us.html", "AUTHORS.txt", "LICENSE.txt")

/** The path of the request text in the folder. */
const val REQUEST_TEXT_PATH: String = "documentation/GOOGLE_FONTS_REQUEST.md"

/**
 * The folder for [inputs]. Nothing is invented: a file whose content needs a fact the project does not state is left out and listed in
 * [ShipPlan.omissions], and a line of a file whose fact is missing is left out of that file.
 *
 * Google Fonts mode writes `OFL.txt`, `AUTHORS.txt`, `DESCRIPTION.en_us.html` (a draft from what the project and its brief say),
 * `METADATA.pb`, `upstream.yaml`, `fonts/ttf/<Family>-<Style>.ttf`, `sources/<Family>-<Style>.ufo/` and the request text. A font of several weights
 * has `fonts/variable/<Family>[wght].ttf` instead, and in `sources/` every weight's UFO, the designspace and the `config.yaml` that Google
 * Fonts' builder reads. Own licence mode
 * writes the font, the sources and the licence file the person's licence calls for, and nothing that is only for Google Fonts.
 */
fun buildShipPlan(inputs: ShipInputs): ShipPlan {
    val facts = inputs.facts
    val stem = shipFileStem(facts, inputs.ufoFolderName)
    val files = LinkedHashMap<String, ByteArray>()
    val omissions = mutableListOf<Omission>()

    fun put(
        path: String,
        text: String,
    ) {
        files[path] = text.encodeToByteArray()
    }
    val sources = putSources(inputs, stem, files)
    val fontPath = shipFontPath(facts, inputs.ufoFolderName, inputs.weights != null)
    inputs.binary?.let { files[fontPath] = it }
    if (inputs.binary == null) omissions += Omission(fontPath, "nothing was compiled here, so there is no font file")

    val copyright = facts.copyright
    when (inputs.mode) {
        ShipMode.GOOGLE_FONTS -> {
            if (copyright == null) {
                omissions += Omission("OFL.txt", "the project has no copyright line to put first in it")
            } else if (facts.licence != LicenceKind.OFL) {
                omissions += Omission("OFL.txt", "the project's licence is not the SIL Open Font License")
            } else {
                put("OFL.txt", generateOflFromCopyright(copyright))
            }
            val authors = facts.designer?.let(::authorsText)
            if (authors != null) put("AUTHORS.txt", authors) else omissions += Omission("AUTHORS.txt", "the project names no designer")
            put("DESCRIPTION.en_us.html", descriptionHtml(inputs))
            if (inputs.binary != null) {
                put("METADATA.pb", metadataPb(inputs, stem, omissions))
                if (inputs.branch != null) {
                    put("upstream.yaml", upstreamYaml(facts, fontPath, files.keys, inputs.branch, omissions))
                } else {
                    omissions += Omission("upstream.yaml", UPSTREAM_WITHOUT_BRANCH)
                }
            } else {
                omissions += Omission("METADATA.pb", "it describes the font file, and nothing was compiled here")
                omissions += Omission("upstream.yaml", "it maps the font file, and nothing was compiled here")
            }
            put(REQUEST_TEXT_PATH, requestText(inputs, stem))
        }

        ShipMode.OWN_LICENCE -> {
            ownLicenceFile(inputs)?.let { (path, text) -> put(path, text) }
                ?: omissions.add(Omission("LICENSE.txt", ownLicenceOmission(facts)))
        }
    }

    val sorted = files.entries.sortedBy { it.key }.associate { it.key to it.value }
    val (directory, family) = familyFilesOf(inputs, fontPath, sorted)
    return ShipPlan(
        files = sorted,
        omissions = omissions,
        requestText = if (inputs.mode == ShipMode.GOOGLE_FONTS) files[REQUEST_TEXT_PATH]?.decodeToString() else null,
        familyDirectory = directory,
        familyFiles = family,
        ownedDirectories = sources,
    )
}

/** Puts the drawings into [files] and answers the folders they are in: the one UFO, or every weight's with what ties them together. */
private fun putSources(
    inputs: ShipInputs,
    stem: String,
    files: MutableMap<String, ByteArray>,
): List<String> {
    val weights = inputs.weights
    if (weights == null) {
        for ((inside, bytes) in inputs.ufo) files["sources/$stem.ufo/$inside"] = bytes
        return if (inputs.ufo.isEmpty()) emptyList() else listOf("sources/$stem.ufo")
    }
    for ((folder, ufo) in weights.ufos) for ((inside, bytes) in ufo) files["sources/$folder/$inside"] = bytes
    files["sources/${weights.designspaceName}"] = weights.designspace
    files["sources/config.yaml"] = builderConfig(inputs.facts, weights).encodeToByteArray()
    return weights.ufos.keys.map { "sources/$it" }
}

/** Where the folder keeps the font file: `fonts/ttf/HyleDeco-Regular.ttf`, or `fonts/variable/HyleSans[wght].ttf` for one with [weights]. */
fun shipFontPath(
    facts: ShipFacts,
    ufoFolderName: String,
    weights: Boolean,
): String {
    val stem = shipFileStem(facts, ufoFolderName)
    if (!weights) return "fonts/ttf/$stem.ttf"
    val family = facts.family?.let(ShipFacts::pathSafe)?.takeIf { it.isNotEmpty() } ?: stem.substringBefore('-')
    return "fonts/variable/$family${if (facts.italic) "-Italic" else ""}[wght].ttf"
}

/** Why there is no `upstream.yaml`: the reason the plan lists and the page shows. */
const val UPSTREAM_WITHOUT_BRANCH: String = "it names the branch your repository publishes from, and the project does not know it"

/**
 * What the folder calls the font, its UFO and its request: `HyleDeco-Regular` from the family and the style the project states, and only
 * when it states no family or no style the name of the UFO folder it already has. The name is plain ASCII, as the compile backend's own
 * files are, so a family called `Hylé Deco` ships as `HyleDeco-Regular` and the same name is used for the font, the UFO and the family
 * directory. The compiled binary is checked under this name too, since Google Fonts' profile judges a file by its name, and a UFO that was
 * adopted from elsewhere can be called anything.
 */
fun shipFileStem(
    facts: ShipFacts,
    ufoFolderName: String,
): String = facts.fileStem ?: ShipFacts.pathSafe(ufoFolderName.removeSuffix(".ufo")).ifEmpty { "font" }

/** `ofl/<directory>` for [family]: lower case, ASCII letters and digits only (`Hylé Deco` is `hyledeco`), as Google Fonts' own check expects it. */
fun googleFontsDirectoryName(family: String): String = asciiFolded(family).lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

private fun familyFilesOf(
    inputs: ShipInputs,
    fontPath: String,
    files: Map<String, ByteArray>,
): Pair<String?, Map<String, ByteArray>> {
    if (inputs.mode != ShipMode.GOOGLE_FONTS) return null to emptyMap()
    val directory =
        inputs.facts.family
            ?.let(::googleFontsDirectoryName)
            ?.takeIf { it.isNotEmpty() }
    val mapped = linkedMapOf<String, ByteArray>()
    for ((from, to) in upstreamFileMap(fontPath, files.keys)) files[from]?.let { mapped[to] = it }
    return directory to mapped
}

/** Which files of the repository `upstream.yaml` hands to Google Fonts, from where in the repository to where in the family directory. */
internal fun upstreamFileMap(
    fontPath: String,
    present: Collection<String>,
): List<Pair<String, String>> =
    listOf(
        "OFL.txt" to "OFL.txt",
        "DESCRIPTION.en_us.html" to "DESCRIPTION.en_us.html",
        "METADATA.pb" to "METADATA.pb",
        fontPath to fontPath.substringAfterLast('/'),
    ).filter { it.first in present }
