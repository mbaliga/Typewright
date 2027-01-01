// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.weights.Designspace
import com.asoc.candlepunch.core.font.weights.DesignspaceSource
import com.asoc.candlepunch.core.font.weights.MatchProblem
import com.asoc.candlepunch.core.font.weights.NAMED_WEIGHTS
import com.asoc.candlepunch.core.font.weights.between
import com.asoc.candlepunch.core.font.weights.blended
import com.asoc.candlepunch.core.font.weights.isItalicStyleName
import com.asoc.candlepunch.core.font.weights.matchProblems
import com.asoc.candlepunch.core.font.weights.styleNameOf
import com.asoc.candlepunch.core.font.weights.weight
import com.asoc.candlepunch.core.font.weights.weightOfStyleName
import com.asoc.candlepunch.core.font.weights.withWeightClass
import com.asoc.candlepunch.core.font.weights.writeDesignspace
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.Glyph
import kotlin.math.abs

/** One letter that two weights of the font do not draw alike enough to blend, and why. */
data class UnmatchedGlyph(
    val glyph: String,
    val problems: List<MatchProblem>,
) {
    /** Whether [LineUpOutlines] puts it right with no redrawing. */
    val linesUp: Boolean get() = problems == listOf(MatchProblem.OutOfStep)
}

/** How the weight [other] stands against the weight [reference]: which letters would not blend, and which only one of them has. */
data class WeightMatch(
    val reference: Master,
    val other: Master,
    val unmatched: List<UnmatchedGlyph>,
    val onlyInReference: List<String>,
    val onlyInOther: List<String>,
) {
    /** Whether a font with every weight between the two can be made. */
    val blends: Boolean get() = unmatched.isEmpty() && onlyInReference.isEmpty() && onlyInOther.isEmpty()
}

/** The [letters] of a weight that are still those of the weight [of] it was copied from, out of the [drawn] ones it has. */
data class CopiedLetters(
    val of: Master,
    val letters: List<String>,
    val drawn: Int,
) {
    /** Whether the weight is no drawing of its own yet. */
    val all: Boolean get() = letters.size == drawn
}

/** The weights of a font: adding one, checking that they match, and what lies between them. */
object FontWeights {
    /**
     * [other] against [reference]. A letter built from others is named only when the two weights build it from different parts; one built the same
     * way matches as soon as its parts do.
     */
    fun match(
        reference: Master,
        other: Master,
    ): WeightMatch {
        val theirs = other.ufo.glyphs.associateBy { it.name }
        val ours = reference.ufo.glyphs.mapTo(HashSet()) { it.name }
        val unmatched =
            reference.ufo.glyphs.mapNotNull { glyph ->
                val drawn = theirs[glyph.name]?.takeIf { it !== glyph } ?: return@mapNotNull null
                val alike = glyph.components.isNotEmpty() && glyph.components.map { it.base } == drawn.components.map { it.base }
                val problems = matchProblems(glyph, drawn).filter { !alike || it is MatchProblem.AnchorMissing }
                if (problems.isEmpty()) null else UnmatchedGlyph(glyph.name, problems)
            }
        return WeightMatch(
            reference,
            other,
            unmatched,
            onlyInReference =
                reference.ufo.glyphs
                    .map { it.name }
                    .filter { it !in theirs },
            onlyInOther =
                other.ufo.glyphs
                    .map { it.name }
                    .filter { it !in ours },
        )
    }

    /**
     * A new weight called after [weight], starting as [from] letter for letter, so that it matches it point for point from the first and stays
     * matched as long as points are moved and not added or removed. It is a drawing to work on, never a weight made by thickening: a bold is
     * drawn (docs/KNOWLEDGE.md B1). [font] is the one it is for, and [path] a free folder name ([ProjectSession.freeMasterPath]).
     */
    fun copyOf(
        font: FontState,
        from: Master,
        weight: Int,
        path: String,
    ): Master {
        val italic = isItalicStyleName(from.ufo.fontInfo.styleName ?: from.styleName)
        val style = styleNameOf(weight, italic)
        val info = namedAfter(from.ufo.fontInfo, style, weight)
        return Master(freeId(font, style), path, style, isDefault = false, ufo = from.ufo.copy(fontInfo = info))
    }

    /**
     * The letters of [master] that are still, point for point, those of a weight it came after: a copy to draw on that nobody has drawn on yet.
     * Null when every one is its own, and for the weight the font opens on. A letter built from others is its parts, so only the parts count.
     */
    fun stillCopied(
        font: FontState,
        master: Master,
    ): CopiedLetters? {
        if (master.isDefault) return null
        val before = font.masters.takeWhile { it.id != master.id } + listOfNotNull(font.defaultMaster)
        val drawn = master.ufo.glyphs.filter { it.components.isEmpty() && it.contours.isNotEmpty() }
        return before
            .distinctBy { it.id }
            .map { other ->
                val theirs = other.ufo.glyphs.associateBy { it.name }
                CopiedLetters(
                    other,
                    drawn.filter { drawing -> theirs[drawing.name]?.let { sameDrawing(drawing, it) } == true }.map { it.name },
                    drawn.size,
                )
            }.maxByOrNull { it.letters.size }
            ?.takeIf { it.letters.isNotEmpty() }
    }

    /** Whether [one] is drawn as [other] is, wherever each stands between its sides: room at the side is spacing, not drawing. */
    private fun sameDrawing(
        one: Glyph,
        other: Glyph,
    ): Boolean {
        if (one.contours == other.contours) return true
        val by = (one.contours.firstPoint() ?: return false) - (other.contours.firstPoint() ?: return false)
        return one.contours ==
            other.contours.map { contour ->
                contour.copy(points = contour.points.map { it.copy(point = it.point.copy(x = it.point.x + by)) })
            }
    }

    private fun List<Contour>.firstPoint(): Int? =
        firstOrNull()
            ?.points
            ?.firstOrNull()
            ?.point
            ?.x

    /**
     * Why [read], a font opened from a file, cannot become a weight of [font], in a sentence, or null when it can. A weight comes from the same
     * font: one that is somebody else's drawing is refused, whatever its licence, because its letters would go out under this font's name.
     */
    fun whyNotAWeight(
        font: FontState,
        read: UfoProject,
    ): String? {
        val default = font.defaultMaster ?: return "This project has no letters yet, so open that file as a project."
        val mine = default.ufo.fontInfo
        val theirs = read.fontInfo
        val family = theirs.familyName ?: "a font with no name"
        val leans = isItalicStyleName(theirs.styleName.orEmpty())
        if (leans != isItalicStyleName(mine.styleName ?: default.styleName)) {
            val (that, ours_lean) = if (leans) "an italic" to "upright" else "upright" to "an italic"
            return "That file is $that and this font is $ours_lean. An italic is a font of its own, so open it as a project."
        }
        val sameFamily = mine.familyName != null && plain(mine.familyName) == plain(theirs.familyName)
        val sameOwner = mine.copyright != null && mine.copyright == theirs.copyright
        if (!sameFamily && !sameOwner) return "That file is $family, which is not this font. A weight has to be of the same font."
        val weight = theirs.weight()
        font.masters
            .firstOrNull {
                it.weight == weight
            }?.let { return "That file is ${styleNameOf(weight)}, and the font has a ${it.styleName} already." }
        val (grid, ours) = (theirs.unitsPerEm ?: DEFAULT_EM) to (mine.unitsPerEm ?: DEFAULT_EM)
        if (grid != ours) return "That file is drawn on $grid units and this font on $ours. Both have to use the same number."
        return null
    }

    /**
     * [read], a font opened from a file, as a weight of [font]: its own letters, spacing and heights, and the family's names, licence, groups
     * and features, which every weight shares. Its kerning is written with those groups, every pair keeping its value ([regrouped]). [path] as in
     * [copyOf].
     */
    fun fromFile(
        font: FontState,
        read: UfoProject,
        path: String,
    ): Master {
        val default = font.defaultMaster ?: error("a font with no weights")
        val weight = read.fontInfo.weight()
        val style = styleNameOf(weight, isItalicStyleName(default.ufo.fontInfo.styleName ?: default.styleName))
        val info = FamilyInfo.carried(read.fontInfo, read.fontInfo, default.ufo.fontInfo)
        val shared = default.ufo.kerningInfo
        val pairs = regrouped(read.kerningInfo, shared.groups, read.glyphs.map { it.name })
        val ufo =
            read.copy(
                fontInfo = info,
                kerningInfo = read.kerningInfo.copy(groups = shared.groups, features = shared.features, kerning = pairs),
            )
        return Master(freeId(font, style), path, style, isDefault = false, ufo = ufo.copy(fontInfo = namedAfter(info, style, weight)))
    }

    /** UFO's units per em where a font states none. */
    private const val DEFAULT_EM = 1000

    private fun plain(name: String?): String? = name?.lowercase()?.filter { it.isLetterOrDigit() }

    /** The first weight that does not blend with the one the font opens on, or null when all do and one font file can hold every weight. */
    fun firstUnmatched(font: FontState): WeightMatch? {
        val default = font.defaultMaster ?: return null
        return font.masters
            .asSequence()
            .filter { it.id != default.id }
            .map { match(default, it) }
            .firstOrNull { !it.blends }
    }

    /** The drawn weight a new [weight] is best started from: the nearest one, the lighter of two as near. */
    fun nearest(
        font: FontState,
        weight: Int,
    ): Master? = font.masters.sortedBy { it.weight }.minByOrNull { abs(it.weight - weight) }

    /** The weight that [open] is held against: the one the font opens on, or for that one the nearest other. Null for a font of one weight. */
    fun partnerOf(
        font: FontState,
        open: Master,
    ): Master? {
        val default = font.defaultMaster
        if (default != null && default.id != open.id) return default
        return font.masters.filter { it.id != open.id }.minByOrNull { abs(it.weight - open.weight) }
    }

    /**
     * The id a new weight called [styleName] goes by in the project's record: `extrabold-italic`, with a number behind it when [font] has that id
     * already. The first weight of a project is `regular` whatever it is called, and an id never changes, so a font that began as a Light has one
     * by the time its Regular comes.
     */
    fun freeId(
        font: FontState,
        styleName: String,
    ): String {
        val wanted =
            styleName
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifEmpty { "weight" }
        val taken = font.masters.mapTo(HashSet()) { it.id }
        return generateSequence(1) { it + 1 }.map { if (it == 1) wanted else "$wanted-$it" }.first { it !in taken }
    }

    /**
     * The `.designspace` that ties the weights of [font] together, by its file name beside their UFOs, or null for a font of one weight. It is
     * worked out from the weights each time and is never a file the project keeps: a build, an exported zip and Ship's folder get one.
     */
    fun designspaceOf(
        font: FontState,
        projectName: String,
    ): Pair<String, String>? {
        val default = font.defaultMaster ?: return null
        if (font.masters.size < 2) return null
        val family =
            default.ufo.fontInfo.familyName
                ?.takeIf { it.isNotBlank() } ?: projectName
        val space =
            Designspace(
                family,
                font.masters.map { DesignspaceSource(it.path, it.ufo.fontInfo.styleName ?: it.styleName, it.weight.toDouble()) },
                default.weight.toDouble(),
            )
        val italic = isItalicStyleName(default.ufo.fontInfo.styleName ?: default.styleName)
        val stem = family.filter { it.isLetterOrDigit() || it == '-' }.ifEmpty { "Font" }
        return "$stem${if (italic) "-Italic" else ""}.designspace" to writeDesignspace(space, italic)
    }

    /** The weights Google Fonts names that [font] does not have yet, lightest first. */
    fun toAdd(font: FontState): List<Int> = NAMED_WEIGHTS.keys.filter { weight -> font.masters.none { it.weight == weight } }

    private fun namedAfter(
        info: UfoFontInfo,
        style: String,
        weight: Int,
    ) = info
        .copy(
            styleName = style,
            openTypeNamePreferredSubfamilyName = info.openTypeNamePreferredSubfamilyName?.let { style },
            postscriptFontName = info.postscriptFontName?.let { "${it.substringBefore('-')}-${style.replace(" ", "")}" },
            other = info.other.filterNot { it.first in NAMES_THE_STYLE },
        ).withWeightClass(weight)

    /**
     * [info] called [style]. A style name that names a weight sets the weight with it, `Bold` 700, since a menu, a page that asks for bold and the
     * slider between weights all go by the number; one that does not ([weightOfStyleName]) leaves it as it is.
     */
    fun restyled(
        info: UfoFontInfo,
        style: String,
    ): UfoFontInfo = namedAfter(info, style, weightOfStyleName(style) ?: info.weight())

    /** Facts that would still say the old style in a copy; a compiler works each out from the style name when it is not stated. */
    private val NAMES_THE_STYLE =
        setOf(
            "styleMapFamilyName",
            "styleMapStyleName",
            "openTypeNameUniqueID",
            "openTypeNameCompatibleFullName",
            "openTypeOS2Selection",
            "openTypeOS2Panose",
            "postscriptFullName",
            "postscriptWeightName",
            "postscriptUniqueID",
            "macintoshFONDName",
        )

    /** A weight between two drawn ones, for looking at; [held] are the letters that could not be blended and are the nearer weight's. */
    class Blend(
        val master: Master,
        val held: List<String>,
    )

    /**
     * The font at [weight], every letter moved between the two drawn weights either side of it, as a variable font draws it. At a drawn weight it
     * is that weight; past the lightest or the heaviest, that one. Null for a font with no weights.
     */
    fun at(
        font: FontState,
        weight: Double,
    ): Blend? {
        val drawn = font.masters.sortedBy { it.weight }
        val below = drawn.lastOrNull { it.weight <= weight }
        val above = drawn.firstOrNull { it.weight >= weight }
        if (below == null || above == null || below === above) return (below ?: above)?.let { Blend(it, emptyList()) }
        return blend(below, above, (weight - below.weight) / (above.weight - below.weight))
    }

    /** [font] with nothing in it but the letters [glyphs] and the pairs between them: what a line of words needs, quick enough to blend on every move of a hand. */
    fun only(
        font: FontState,
        glyphs: Set<String>,
    ): FontState =
        FontState(
            font.masters.map { master ->
                val kerning = master.ufo.kerningInfo
                val kept = glyphs + kerning.groups.filterValues { members -> members.any { it in glyphs } }.keys
                val pairs =
                    kerning.kerning
                        .filterKeys { it in kept }
                        .mapValues { (_, seconds) -> seconds.filterKeys { it in kept } }
                        .filterValues { it.isNotEmpty() }
                master.copy(
                    ufo =
                        master.ufo.copy(
                            glyphs = master.ufo.glyphs.filter { it.name in glyphs },
                            kerningInfo = kerning.copy(kerning = pairs),
                        ),
                )
            },
            emptyMap(),
        )

    private fun blend(
        below: Master,
        above: Master,
        share: Double,
    ): Blend {
        val nearer = if (share < 0.5) below else above
        val heavy = above.ufo.glyphs.associateBy { it.name }
        val near = nearer.ufo.glyphs.associateBy { it.name }
        val held = ArrayList<String>()
        val glyphs =
            below.ufo.glyphs.map { glyph ->
                val other = heavy[glyph.name]
                other?.let { blended(glyph, it, share) } ?: (near[glyph.name] ?: glyph).also { held += glyph.name }
            } +
                above.ufo.glyphs
                    .filterNot { g -> below.ufo.glyphs.any { it.name == g.name } }
                    .onEach { held += it.name }
        val low = below.ufo.fontInfo
        val high = above.ufo.fontInfo

        fun line(
            a: Int?,
            b: Int?,
        ): Int? = if (a == null || b == null) a ?: b else between(a, b, share)
        val weight = between(below.weight, above.weight, share)
        val info =
            low
                .copy(
                    styleName = styleNameOf(weight, isItalicStyleName(low.styleName ?: below.styleName)),
                    xHeight = line(low.xHeight, high.xHeight),
                    capHeight = line(low.capHeight, high.capHeight),
                ).withWeightClass(weight)
        val kerning = blendedKerning(below.ufo.kerningInfo, above.ufo.kerningInfo, share)
        val ufo = below.ufo.copy(fontInfo = info, glyphs = glyphs, kerningInfo = kerning)
        return Blend(below.copy(id = "between", styleName = info.styleName ?: below.styleName, isDefault = false, ufo = ufo), held)
    }

    /** Both weights' pairs; one that only one of them states is worth in the other what that weight's groups give it. */
    private fun blendedKerning(
        below: UfoKerning,
        above: UfoKerning,
        share: Double,
    ): UfoKerning {
        if (below.kerning == above.kerning) return below
        val low = KerningTable(below)
        val high = KerningTable(above)

        fun KerningTable.stated(
            first: String,
            second: String,
        ): Double = entry(KernKey(first, second)) ?: value(first, second)
        val pairs = LinkedHashMap<String, MutableMap<String, Double>>()
        for (kerning in listOf(below.kerning, above.kerning)) {
            for ((first, seconds) in kerning) {
                for (second in seconds.keys) {
                    pairs.getOrPut(first) { LinkedHashMap() }.getOrPut(second) {
                        between(low.stated(first, second), high.stated(first, second), share)
                    }
                }
            }
        }
        return below.copy(kerning = pairs)
    }

    /** Whether [first] and [second] are the same letter drawn well enough alike to blend; used while drawing, letter by letter. */
    fun problems(
        first: Glyph,
        second: Glyph,
    ): List<MatchProblem> = if (first === second) emptyList() else matchProblems(first, second)
}
