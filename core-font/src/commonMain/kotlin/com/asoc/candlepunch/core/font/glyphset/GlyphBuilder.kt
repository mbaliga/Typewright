// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.glyphset

import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.OutlineBounds
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.outlineBounds
import com.asoc.candlepunch.core.geometry.placedContours
import com.asoc.candlepunch.core.geometry.pointAt
import com.asoc.candlepunch.core.geometry.segments
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tan

/** The heights the builder places marks by, in font units. [italicAngle] is the font's own (negative leans right), in degrees. */
data class BuildMetrics(
    val unitsPerEm: Int,
    val xHeight: Int,
    val capHeight: Int,
    val italicAngle: Double = 0.0,
)

/** How far a font is with a [GoogleGlyphSet]. */
data class GlyphSetCoverage(
    val set: GoogleGlyphSet,
    /** The set's glyphs the font has. */
    val present: List<GlyphSetEntry>,
    /** What can be built now from what is drawn, in the set's order; a glyph that needs another one of these comes after it. */
    val ready: List<BuiltGlyph>,
    /** What has to be drawn, the glyph that lets most others be built first. */
    val toDraw: List<ToDraw>,
) {
    val total: Int get() = set.glyphs.size
}

/** A glyph the builder made: [glyph] is whole, with its parts, outline, width, code point and anchors. */
data class BuiltGlyph(
    val entry: GlyphSetEntry,
    val glyph: Glyph,
)

/** A glyph that has to be drawn by hand, and the names of the glyphs that wait for it. */
data class ToDraw(
    val entry: GlyphSetEntry,
    val waiting: List<String>,
)

/**
 * Builds accented letters and other glyphs that are made of glyphs the font already has.
 *
 * Marks are placed by anchors where the drawing has them: the letter's `top` and the mark's `_top` meet, and `bottom`, `ogonek` and `horn`
 * likewise. Where there are none they are placed by measurement: centred on the letter, or on its stem when only a stem reaches that
 * height (ĺ, ĥ), as far above the letter as the mark was drawn above the x-height, sheared along in an italic. Every number is measured
 * from the person's own drawings, and what comes out is made of parts, so it follows them when they change.
 *
 * Nothing here changes a glyph that exists.
 */
class GlyphBuilder(
    glyphs: List<Glyph>,
    private val metrics: BuildMetrics,
) {
    private val byName = glyphs.associateByTo(LinkedHashMap()) { it.name }
    private val byCode = HashMap<Int, Glyph>()

    init {
        // A glyph that was started and has nothing in it yet is still to be drawn; a space has nothing in it and is whole.
        for (glyph in glyphs.filterNot(::isDrawn)) byName.remove(glyph.name)
        for (glyph in byName.values) for (code in glyph.unicodes) byCode.getOrPut(code) { glyph }
    }

    /** Where the font stands with [set]: what it has, what can be built and what is left to draw. */
    fun coverage(set: GoogleGlyphSet): GlyphSetCoverage {
        val present = set.glyphs.filter { find(it) != null }
        val missing = set.glyphs.filterTo(LinkedHashSet()) { find(it) == null }
        val ready = ArrayList<BuiltGlyph>()
        // Some are built from others that are built themselves, so it goes round until nothing more comes of it.
        val made = GlyphBuilder(byName.values.toList(), metrics)
        do {
            val before = ready.size
            for (entry in missing.toList()) {
                val glyph = made.build(entry) ?: continue
                ready += BuiltGlyph(entry, glyph)
                missing -= entry
                made.add(glyph)
            }
        } while (ready.size > before)
        return GlyphSetCoverage(set, present, ready, toDraw(set, missing, made))
    }

    /** [entry] built from the font's glyphs, or null when one it needs is not drawn, or it is not made of others. */
    fun build(entry: GlyphSetEntry): Glyph? =
        when (val parts = entry.parts) {
            null -> null
            is GlyphParts.Accented -> accented(entry, parts)
            is GlyphParts.Same -> byCode[parts.glyph]?.let { finished(entry, listOf(GlyphComponent(it.name)), it.advanceWidth, it.anchors) }
            is GlyphParts.Alone -> alone(entry, parts)
            is GlyphParts.Combining -> combining(entry, parts)
            is GlyphParts.Turned -> turned(entry, parts)
            is GlyphParts.Undotted -> undotted(entry, parts)
            is GlyphParts.Repeated -> repeated(entry, parts)
        }

    private fun isDrawn(glyph: Glyph): Boolean =
        glyph.contours.isNotEmpty() || glyph.name in EMPTY_NAMES || glyph.unicodes.any { it in EMPTY_CODES }

    private fun add(glyph: Glyph) {
        byName.getOrPut(glyph.name) { glyph }
        for (code in glyph.unicodes) byCode.getOrPut(code) { glyph }
    }

    private fun find(entry: GlyphSetEntry): Glyph? = entry.codePoint?.let(byCode::get) ?: byName[entry.name]

    private fun toDraw(
        set: GoogleGlyphSet,
        missing: Set<GlyphSetEntry>,
        made: GlyphBuilder,
    ): List<ToDraw> {
        val waiting = LinkedHashMap<Int, MutableList<String>>()
        for (entry in missing) {
            val needed = entry.parts?.uses?.filterNot { made.hasPart(it) } ?: continue
            for (code in needed) waiting.getOrPut(code) { mutableListOf() } += entry.name
        }
        val names = (set.glyphs + GoogleGlyphSet.entries.last().glyphs).filter { it.codePoint != null }.associateBy { it.codePoint }
        val drawn = missing.filter { entry -> entry.parts == null || entry.parts.uses.all(made::hasPart) }
        val needed =
            waiting.keys.map { names[it] ?: GlyphSetEntry("uni" + it.toString(16).uppercase().padStart(4, '0'), it) }.filter {
                made.find(it) ==
                    null
            }
        return (drawn + needed.filter { it.parts == null })
            .distinctBy { it.name }
            .map { ToDraw(it, it.codePoint?.let(waiting::get).orEmpty()) }
            .sortedByDescending { it.waiting.size }
    }

    /** Whether the part [code] names is there: the glyph, or for a mark the same accent standing alone. */
    private fun hasPart(code: Int): Boolean = byCode[code] != null || ALONE_OF_MARK[code]?.let(byCode::get) != null

    // ---- letters with marks --------------------------------------------------------------------

    private fun accented(
        entry: GlyphSetEntry,
        parts: GlyphParts.Accented,
    ): Glyph? {
        val marks = parts.marks.map { mark -> mark to (markGlyph(mark) ?: return null) }
        val letter = letterFor(parts) ?: return null
        val letterBounds = letter.outlineBounds() ?: return null
        val components = mutableListOf(GlyphComponent(letter.name))
        var width = letter.advanceWidth
        // Where the next mark above, and the next below, goes: on the letter, then on the mark before it.
        var top = letter.anchor("top") ?: topOf(letter, letterBounds)
        var bottom = letter.anchor("bottom") ?: Point(centreAt(letter, letterBounds, letterBounds.yMin + reach(), 0), 0)
        var stacked = false
        for ((mark, glyph) in marks) {
            val bounds = glyph.outlineBounds() ?: return null
            when {
                mark.form == GlyphParts.Form.SLIM -> {
                    // Clear of everything beside it, the bar of a t included.
                    val beside =
                        letterBounds.yMax - (bounds.yMax - bounds.yMin) - reach()..letterBounds.yMax - reach() step max(1, reach() / 2)
                    val edge = beside.mapNotNull { runsAt(letter, it).lastOrNull()?.second }.maxOrNull() ?: letterBounds.xMax
                    val gap = metrics.unitsPerEm / SLIM_GAP
                    val dx = edge + gap - bounds.xMin
                    components += GlyphComponent(glyph.name, dx, letterBounds.yMax - bounds.yMax)
                    val room = max(0, (letter.advanceWidth - letterBounds.xMax) / 2)
                    width = max(width, bounds.xMax + dx + room)
                }

                mark.form == GlyphParts.Form.TURNED_ABOVE -> {
                    val at = Point(top.x, top.y + gapAbove())
                    components +=
                        GlyphComponent(
                            glyph.name,
                            xScale = -1.0,
                            yScale = -1.0,
                            xOffset = (at.x + middleAt(bounds, bounds.yMax)).toDouble(),
                            yOffset = (at.y + bounds.yMax).toDouble(),
                        )
                }

                mark.codePoint == OGONEK -> {
                    val at = letter.anchor("ogonek") ?: Point(tailOf(letter, letterBounds, bounds), 0)
                    val own = glyph.anchor("_ogonek") ?: Point(centreAt(glyph, bounds, bounds.yMax - reach() / 2, 0), 0)
                    components += GlyphComponent(glyph.name, at.x - own.x, at.y - own.y)
                }

                mark.codePoint == HORN -> {
                    val at = letter.anchor("horn") ?: return null
                    val own = glyph.anchor("_horn") ?: return null
                    components += GlyphComponent(glyph.name, at.x - own.x, at.y - own.y)
                }

                mark.codePoint in BELOW -> {
                    val own = glyph.anchor("_bottom") ?: middleOf(bounds, if (bounds.yMin >= 0) bounds.yMax + gapAbove() / 2 else 0)
                    val part = GlyphComponent(glyph.name, bottom.x - own.x, bottom.y - own.y)
                    components += part
                    bottom = glyph.anchor("bottom")?.let(part::place) ?: Point(bottom.x, bottom.y + bounds.yMin - own.y)
                }

                else -> {
                    val own = glyph.anchor("_top") ?: middleOf(bounds, standsOn(bounds))
                    // A mark on a mark sits closer than a mark on a letter.
                    val closer = if (stacked) ((bounds.yMin - own.y) * STACK_CLOSER).roundToInt() else 0
                    val part = GlyphComponent(glyph.name, top.x - own.x, top.y - own.y - closer)
                    components += part
                    val next = glyph.anchor("top")
                    top = next?.let(part::place) ?: part.place(middleOf(bounds, bounds.yMax))
                    stacked = next == null
                }
            }
        }
        val anchors =
            letter.anchors.map {
                when (it.name) {
                    "top" -> Anchor("top", top)
                    "bottom" -> Anchor("bottom", bottom)
                    else -> it
                }
            }
        return finished(entry, components, width, anchors)?.let {
            if (parts.marks.all { mark ->
                    mark.form == GlyphParts.Form.PLAIN
                }
            ) {
                roomFor(it, letterBounds)
            } else {
                it
            }
        }
    }

    /** [glyph] with room for a mark that is wider than its letter (ï, ĺ), so that it does not run into its neighbours: the letter moves in and the glyph widens. */
    private fun roomFor(
        glyph: Glyph,
        letter: OutlineBounds,
    ): Glyph {
        val bounds = glyph.outlineBounds() ?: return glyph
        val side = metrics.unitsPerEm / LEAST_SIDE
        val left = if (bounds.xMin < letter.xMin) max(0, side - bounds.xMin) else 0
        val right = if (bounds.xMax > letter.xMax) max(0, bounds.xMax + side - glyph.advanceWidth) else 0
        if (left == 0 && right == 0) return glyph
        val components = glyph.components.map { it.moved(left, 0) }
        return glyph.copy(
            advanceWidth = glyph.advanceWidth + left + right,
            components = components,
            contours = placedContours(components, byName::get).orEmpty(),
            anchors = glyph.anchors.map { it.copy(point = Point(it.point.x + left, it.point.y)) },
        )
    }

    /** The letter under the marks: i and j lose their dot under a mark above, and wait for the dotless drawing when there is none. */
    private fun letterFor(parts: GlyphParts.Accented): Glyph? {
        val dotless = DOTLESS[parts.letter]
        val above = parts.marks.any { it.codePoint !in BELOW && it.codePoint != OGONEK }
        return byCode[if (dotless != null && above) dotless else parts.letter]
    }

    private fun markGlyph(mark: GlyphParts.Mark): Glyph? =
        if (mark.form == GlyphParts.Form.SLIM) {
            byName["caroncomb.alt"] ?: byName["uni030C.alt"] ?: byCode[RIGHT_QUOTE]
        } else {
            byCode[mark.codePoint] ?: ALONE_OF_MARK[mark.codePoint]?.let(byCode::get)
        }

    /** The height a mark drawn at [bounds] was drawn to stand on: the capitals' or the small letters', or just under it when it was drawn low. */
    private fun standsOn(bounds: OutlineBounds): Int =
        when {
            bounds.yMin >= metrics.capHeight -> metrics.capHeight
            bounds.yMin >= metrics.xHeight - overshoot() -> metrics.xHeight
            else -> bounds.yMin - gapAbove()
        }

    /** The point a mark above the letter stands on: its middle, at the height the letter is drawn to, with the overshoot of a round one left out. */
    private fun topOf(
        letter: Glyph,
        bounds: OutlineBounds,
    ): Point {
        val line = listOf(metrics.xHeight, metrics.capHeight).firstOrNull { abs(bounds.yMax - it) <= overshoot() } ?: bounds.yMax
        return Point(centreAt(letter, bounds, bounds.yMax - reach(), line), line)
    }

    /** Where the ogonek hangs: the middle of the rightmost stem that stands on the line, or just inside the right end of a flat or round foot. */
    private fun tailOf(
        letter: Glyph,
        bounds: OutlineBounds,
        mark: OutlineBounds,
    ): Int {
        val foot = runsAt(letter, bounds.yMin + reach()).lastOrNull() ?: return bounds.xMax
        val stem = foot.second - foot.first <= (bounds.xMax - bounds.xMin) * STEM_SHARE
        return if (stem) (foot.first + foot.second) / 2 else foot.second - (mark.xMax - mark.xMin) / 2
    }

    // ---- the other ways ------------------------------------------------------------------------

    private fun alone(
        entry: GlyphSetEntry,
        parts: GlyphParts.Alone,
    ): Glyph? {
        val mark = byCode[parts.mark] ?: return null
        val bounds = mark.outlineBounds() ?: return null
        val side = metrics.unitsPerEm / ALONE_SIDE
        return finished(entry, listOf(GlyphComponent(mark.name, side - bounds.xMin, 0)), bounds.xMax - bounds.xMin + 2 * side)
    }

    /** No width, and drawn back over the letter before it, for a program that places no marks; one that does uses the anchor. */
    private fun combining(
        entry: GlyphSetEntry,
        parts: GlyphParts.Combining,
    ): Glyph? {
        val accent = byCode[parts.accent] ?: return null
        val bounds = accent.outlineBounds() ?: return null
        val dx = -(metrics.xHeight / 2) - middle(bounds)
        val below = entry.codePoint in BELOW || entry.codePoint == OGONEK
        val name =
            if (entry.codePoint == OGONEK) {
                "_ogonek"
            } else if (below) {
                "_bottom"
            } else {
                "_top"
            }
        // The comma that goes under a letter is the comma, lowered.
        val dy = if (entry.codePoint == COMMA_BELOW) -(bounds.yMax + gapAbove() / 2) else 0
        val anchor = accent.anchor(name) ?: middleOf(bounds, if (below) -dy else standsOn(bounds))
        return finished(entry, listOf(GlyphComponent(accent.name, dx, dy)), 0, listOf(Anchor(name, Point(anchor.x + dx, anchor.y + dy))))
    }

    private fun turned(
        entry: GlyphSetEntry,
        parts: GlyphParts.Turned,
    ): Glyph? {
        val glyph = byCode[parts.glyph] ?: return null
        val bounds = glyph.outlineBounds() ?: return null
        val part =
            GlyphComponent(
                glyph.name,
                xScale = -1.0,
                yScale = -1.0,
                xOffset = glyph.advanceWidth.toDouble(),
                yOffset = (metrics.xHeight + bounds.yMin).toDouble(),
            )
        return finished(entry, listOf(part), glyph.advanceWidth)
    }

    private fun undotted(
        entry: GlyphSetEntry,
        parts: GlyphParts.Undotted,
    ): Glyph? {
        val letter = byCode[parts.letter] ?: return null
        if (letter.contours.size < 2) return null
        val heights = letter.contours.map { contour -> contour.points.minOf { it.point.y } to contour.points.maxOf { it.point.y } }
        val body = heights.filter { it.first < metrics.xHeight / 2 }.maxOfOrNull { it.second } ?: return null
        val kept = letter.contours.filterIndexed { i, _ -> heights[i].first < body }
        // A letter with nothing above its body has no dot to lose.
        if (kept.size == letter.contours.size) return null
        return Glyph(entry.name, letter.advanceWidth, kept, letter.anchors, unicodes = listOfNotNull(entry.codePoint))
    }

    private fun repeated(
        entry: GlyphSetEntry,
        parts: GlyphParts.Repeated,
    ): Glyph? {
        val glyph = byCode[parts.glyph] ?: return null
        val bounds = glyph.outlineBounds() ?: return null
        // Three dots keep the spacing they have as full stops; a pair of quotes stands closer than two quotes would.
        val between = glyph.advanceWidth - (bounds.xMax - bounds.xMin)
        val step = if (parts.times > 2) glyph.advanceWidth else glyph.advanceWidth - (between * PAIR_CLOSER).roundToInt()
        return finished(
            entry,
            List(parts.times) { GlyphComponent(glyph.name, it * step, 0) },
            step * (parts.times - 1) + glyph.advanceWidth,
        )
    }

    private fun finished(
        entry: GlyphSetEntry,
        components: List<GlyphComponent>,
        width: Int,
        anchors: List<Anchor> = emptyList(),
    ): Glyph? {
        val contours = placedContours(components, byName::get) ?: return null
        // A blank glyph (the no-break space) is blank by itself.
        val parts = if (contours.isEmpty()) emptyList() else components
        return Glyph(entry.name, width, contours, anchors, unicodes = listOfNotNull(entry.codePoint), components = parts)
    }

    // ---- measuring -----------------------------------------------------------------------------

    private fun Glyph.anchor(name: String): Point? = anchors.find { it.name == name }?.point

    /** How far from an end of a letter its shape is looked at: past a rounded corner or a cut, not into the letter. */
    private fun reach(): Int = metrics.unitsPerEm / REACH

    private fun overshoot(): Int = metrics.unitsPerEm / OVERSHOOT

    private fun gapAbove(): Int = metrics.unitsPerEm / GAP

    private fun leanAt(height: Int): Int = (height * tan(-metrics.italicAngle * PI / HALF_TURN)).roundToInt()

    private fun middle(bounds: OutlineBounds): Int = (bounds.xMin + bounds.xMax) / 2

    /** The middle of a shape at height [y]: straight above the middle of its box, or in an italic along the slant from it. */
    private fun middleAt(
        bounds: OutlineBounds,
        y: Int,
    ): Int = middle(bounds) + leanAt(y - (bounds.yMin + bounds.yMax) / 2)

    private fun middleOf(
        bounds: OutlineBounds,
        y: Int,
    ): Point = Point(middleAt(bounds, y), y)

    /** The middle of [glyph] at height [at]: of its stem when only a stem reaches [y], and of the whole letter otherwise. */
    private fun centreAt(
        glyph: Glyph,
        bounds: OutlineBounds,
        y: Int,
        at: Int,
    ): Int {
        val runs = runsAt(glyph, y)
        if (runs.isEmpty()) return middleAt(bounds, at)
        val from = runs.first().first
        val to = runs.last().second
        return if (to - from <= (bounds.xMax - bounds.xMin) * NARROW_SHARE) (from + to) / 2 + leanAt(at - y) else middleAt(bounds, at)
    }

    /** The stretches of ink [glyph] has at height [y], left to right. */
    private fun runsAt(
        glyph: Glyph,
        y: Int,
    ): List<Pair<Int, Int>> {
        val line = y + HALF // never through a corner, which sits on a whole unit
        val crossings = ArrayList<Double>()
        for (contour in glyph.contours) {
            for (segment in contour.segments()) {
                var from = segment.pointAt(0.0)
                for (i in 1..STEPS) {
                    val to = segment.pointAt(i.toDouble() / STEPS)
                    if ((from.y < line) != (to.y < line)) crossings += from.x + (to.x - from.x) * (line - from.y) / (to.y - from.y)
                    from = to
                }
            }
        }
        crossings.sort()
        return crossings.chunked(2).filter { it.size == 2 }.map { (a, b) -> a.roundToInt() to b.roundToInt() }
    }

    private companion object {
        const val OGONEK = 0x328

        /** Glyphs that are whole with nothing in them: the spaces, the joiners and the controls Google asks for. */
        val EMPTY_NAMES = setOf("space", "uni00A0", "nbspace", ".null", "nonmarkingreturn", "NULL", "CR")
        val EMPTY_CODES = setOf(0x0, 0xD, 0x20, 0xA0, 0x202F) + (0x2000..0x200D)
        const val HORN = 0x31B
        const val COMMA_BELOW = 0x326
        const val RIGHT_QUOTE = 0x2019

        /** The combining marks that go under a letter. */
        val BELOW = setOf(0x323, 0x324, 0x325, 0x326, 0x327, 0x32D, 0x32E, 0x330, 0x331)
        val DOTLESS = mapOf(0x69 to 0x131, 0x6A to 0x237)

        /** Where a mark is drawn only as the accent that stands alone, that drawing is used. */
        val ALONE_OF_MARK =
            mapOf(
                0x300 to 0x60,
                0x301 to 0xB4,
                0x302 to 0x2C6,
                0x303 to 0x2DC,
                0x304 to 0xAF,
                0x306 to 0x2D8,
                0x307 to 0x2D9,
                0x308 to 0xA8,
                0x30A to 0x2DA,
                0x30B to 0x2DD,
                0x30C to 0x2C7,
                0x327 to 0xB8,
                0x328 to 0x2DB,
            )

        // Shares of the em, as divisors.
        const val REACH = 25
        const val OVERSHOOT = 32
        const val GAP = 11
        const val SLIM_GAP = 30
        const val ALONE_SIDE = 16
        const val LEAST_SIDE = 40

        const val NARROW_SHARE = 0.45
        const val STEM_SHARE = 0.35
        const val STACK_CLOSER = 0.4
        const val PAIR_CLOSER = 0.6
        const val HALF = 0.5
        const val HALF_TURN = 180.0
        const val STEPS = 12
    }
}
