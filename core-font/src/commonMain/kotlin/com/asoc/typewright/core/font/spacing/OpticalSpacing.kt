// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.core.font.spacing

import com.asoc.typewright.core.font.ufo.UfoKerning
import com.asoc.typewright.core.geometry.Glyph
import com.asoc.typewright.core.geometry.pointAt
import com.asoc.typewright.core.geometry.segments
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What a glyph's two side bearings are and what would give it the same white as the font's own n (or H, for a capital). */
data class BearingSuggestion(
    val glyph: String,
    val left: Int,
    val right: Int,
    val suggestedLeft: Int,
    val suggestedRight: Int,
) {
    val changes: Boolean get() = left != suggestedLeft || right != suggestedRight
}

/** A kerning value for [first] before [second], each a glyph's name or a kerning group's, and what the pair has [now]. */
data class KernSuggestion(
    val first: String,
    val second: String,
    val now: Double,
    val suggested: Int,
)

/** Kerning for a whole font: the groups to have and a value for every pair of them whose white is off. */
data class KerningProposal(
    val groups: Map<String, List<String>>,
    val pairs: List<KernSuggestion>,
) {
    /**
     * [kerning] with this proposal in it. With [keepSet], a pair that has a value already keeps it, so nothing a person has set by hand
     * changes; without, the suggested values replace them. Pairs the proposal says nothing of stay as they are either way.
     */
    fun appliedTo(
        kerning: UfoKerning,
        keepSet: Boolean,
    ): UfoKerning {
        val rows = LinkedHashMap<String, MutableMap<String, Double>>()
        for ((first, seconds) in kerning.kerning) rows[first] = LinkedHashMap(seconds)
        for (pair in pairs) {
            val row = rows.getOrPut(pair.first) { LinkedHashMap() }
            if (!keepSet || pair.second !in row) row[pair.second] = pair.suggested.toDouble()
        }
        return kerning.copy(groups = groups, kerning = rows.filterValues { it.isNotEmpty() })
    }
}

/**
 * Spacing by the white between letters, as a type designer judges it: how much of it there is between two letters at the heights where
 * the eye reads, counting a deep hollow (the side of a T, the inside of a c) only so far in. What is right is measured on the font itself,
 * as the white between two of its n's, and between two of its H's for capitals, so a tight font stays tight.
 *
 * The rest are our heuristics, each a share of the em so that they mean the same in every font: how deep a hollow counts
 * ([HOLLOW]), how much of a difference is put right by kerning ([CLOSE], [OPEN]: closing a gap shows less than opening one), the smallest
 * kern worth having, the largest, and the least white two letters may keep between them ([CLEAR]). They are the ones Hyle Deco was
 * spaced with.
 */
class OpticalSpacing(
    glyphs: List<Glyph>,
    private val kerning: UfoKerning = UfoKerning(),
    unitsPerEm: Int = 1000,
    xHeight: Int? = null,
    capHeight: Int? = null,
) {
    private val byName = glyphs.associateBy { it.name }
    private val em = unitsPerEm.toDouble()
    private val step = em / 100.0
    private val top = (max(capHeight ?: 0, (em * 0.7).toInt()) + step).toInt()
    private val bottom = -(em * 0.21).toInt()
    private val rows = ((top - bottom) / step).toInt() + 1
    private val lower = 0.0..(xHeight ?: heightOf("x") ?: (em * 0.5).toInt()).toDouble()
    private val upper = 0.0..(capHeight ?: heightOf("H") ?: (em * 0.7).toInt()).toDouble()
    private val sides = HashMap<String, Sides?>()

    /** How far in a hollow counts, for kerning: a little more than the white between two straight stems of this font. */
    private val hollow: Double = HOLLOW * ((stemWhite(LOWER_MODELS, lower) ?: stemWhite(UPPER_MODELS, upper)) ?: (em * UNMEASURED))

    /** The white between two n's, in font units; null when the font has no n (or other plain letter) to measure. */
    val lowercaseWhite: Double? = whiteOfTwo(LOWER_MODELS, lower)

    /** The white between two H's, in font units; null when the font has no H (or other plain capital) to measure. */
    val capitalWhite: Double? = whiteOfTwo(UPPER_MODELS, upper)

    /** The empty run from each edge of the glyph's width to its outline, row by row from [bottom] up; [FAR] where a row is empty. */
    private class Sides(
        val left: DoubleArray,
        val right: DoubleArray,
    )

    private fun heightOf(name: String): Int? = byName[name]?.contours?.flatMap { it.points }?.maxOfOrNull { it.point.y }

    private fun rowHeight(row: Int): Double = bottom + row * step

    private fun sidesOf(name: String): Sides? = sides.getOrPut(name) { byName[name]?.let(::measure) }

    private fun measure(glyph: Glyph): Sides? {
        if (glyph.contours.isEmpty()) return null
        val low = DoubleArray(rows) { FAR }
        val high = DoubleArray(rows) { -FAR }

        fun note(
            row: Int,
            x: Double,
        ) {
            low[row] = min(low[row], x)
            high[row] = max(high[row], x)
        }
        for (segment in glyph.contours.flatMap { it.segments() }) {
            var from = segment.pointAt(0.0)
            for (i in 1..CURVE_STEPS) {
                val to = segment.pointAt(i.toDouble() / CURVE_STEPS)
                val a = min(from.y, to.y)
                val b = max(from.y, to.y)
                val first = max(0, floor((a - step / 2 - bottom) / step).toInt() + 1)
                val last = min(rows - 1, floor((b + step / 2 - bottom) / step).toInt())
                for (row in first..last) {
                    if (to.y == from.y) {
                        note(row, from.x)
                        note(row, to.x)
                    } else {
                        val y = rowHeight(row).coerceIn(a, b)
                        note(row, from.x + (to.x - from.x) * (y - from.y) / (to.y - from.y))
                    }
                }
                from = to
            }
        }
        return Sides(low, DoubleArray(rows) { glyph.advanceWidth - high[it] })
    }

    private fun stemWhite(
        models: List<String>,
        zone: ClosedFloatingPointRange<Double>,
    ): Double? = models.firstNotNullOfOrNull(::sidesOf)?.let { white(it.right, it.left, zone, em * DEEP_ENOUGH) }

    private fun whiteOfTwo(
        models: List<String>,
        zone: ClosedFloatingPointRange<Double>,
    ): Double? = models.firstNotNullOfOrNull(::sidesOf)?.let { white(it.right, it.left, zone) }

    /** The white between the right side [r] of one letter and the left side [l] of the next, on average over [zone]. */
    private fun white(
        r: DoubleArray,
        l: DoubleArray,
        zone: ClosedFloatingPointRange<Double>,
        deep: Double = hollow,
    ): Double {
        var sum = 0.0
        var counted = 0
        for (row in 0 until rows) {
            if (rowHeight(row) !in zone) continue
            sum += min(min(r[row], deep) + min(l[row], deep), deep * DEEPEST)
            counted++
        }
        return sum / max(1, counted)
    }

    /** The least distance between two sides, where a part of a letter is felt a little above and below itself too. */
    private fun clearance(
        r: DoubleArray,
        l: DoubleArray,
    ): Double {
        val a = felt(r)
        val b = felt(l)
        return (0 until rows).minOf { a[it] + b[it] }
    }

    private fun felt(side: DoubleArray): DoubleArray =
        DoubleArray(rows) { row ->
            var least = side[row]
            for (away in 1..FELT_ROWS) {
                val slack = away * step * FELT_SLOPE
                if (row + away < rows) least = min(least, side[row + away] + slack)
                if (row - away >= 0) least = min(least, side[row - away] + slack)
            }
            least
        }

    /**
     * What each of [names] would need on its sides to stand as far from an n as another n does (a capital from an H). A letter drawn to be
     * uneven is left uneven: only the white is evened. Glyphs with nothing drawn, and a font with no model letter, give none.
     */
    fun bearings(names: List<String>): List<BearingSuggestion> =
        names.mapNotNull { name ->
            val glyph = byName[name] ?: return@mapNotNull null
            val own = sidesOf(name) ?: return@mapNotNull null
            val capital = isCapital(name)
            val zone = if (capital) upper else lower
            val model = (if (capital) UPPER_MODELS else LOWER_MODELS).firstNotNullOfOrNull(::sidesOf) ?: return@mapNotNull null
            // Shallower than for kerning: a side bearing serves every neighbour, so only what is open for all of them counts.
            val deep = hollow * SIDE_HOLLOW
            val want = white(model.right, model.left, zone, deep)
            val left = nudge(want - white(model.right, own.left, zone, deep))
            val right = nudge(want - white(own.right, model.left, zone, deep))
            val points = glyph.contours.flatMap { it.points }
            val lsb = points.minOf { it.point.x }
            val rsb = glyph.advanceWidth - points.maxOf { it.point.x }
                        // Never past the edge of its own width: what an open side needs beyond that is kerning's to give, pair by pair.
            BearingSuggestion(name, lsb, rsb, max(min(lsb, 0), lsb + left), max(min(rsb, 0), rsb + right))
        }

    /** What to add to a side whose white is [off] what is wanted: part of it, and nothing for a difference no one would see. */
    private fun nudge(off: Double): Int =
        if (abs(off) < em * SMALLEST_DIFFERENCE) 0 else (off * (if (off < 0) CLOSE else OPEN)).roundToInt()

    /**
     * Kerning groups and values for the letters and marks of the font. Letters built on another (é on e) go in its group, and so do letters
     * whose side has the same shape (o, c and e on the left), so that one value does for all of them. A group a person made is kept as it is,
     * and a pair the font already has a value for is in the proposal only where the value it would get is another.
     */
    fun kerning(): KerningProposal {
        val letters = byName.values.filter { sidesOf(it.name) != null && kindOf(it) != Kind.OTHER }
        val bases =
            letters.filter { letter ->
                val under = letter.components.firstOrNull()?.let { byName[it.base] }
                under == null || kindOf(under) == Kind.OTHER
            }
        val first = groupsFor(bases, FIRST_PREFIX) { it.right }
        val second = groupsFor(bases, SECOND_PREFIX) { it.left }
        val pairs = ArrayList<KernSuggestion>()
        for (a in first) {
            for (b in second) {
                val k = kernBetween(a.leader, b.leader) ?: continue
                val now = kerning.kerning[a.name]?.get(b.name) ?: 0.0
                if (k.toDouble() != now) pairs += KernSuggestion(a.name, b.name, now, k)
            }
        }
        val groups = LinkedHashMap(kerning.groups)
        for (side in first + second) if (side.members.size > 1) groups[side.name] = side.members
        return KerningProposal(groups, pairs)
    }

    /** One side of the kerning: the group's name (or the glyph's, for one alone), the letter measured for it and everything in it. */
    private class Class(
        val leader: String,
        val members: List<String>,
        prefix: String,
        named: String?,
    ) {
        val name: String = named ?: if (members.size > 1) prefix + leader else leader
    }

    private fun groupsFor(
        bases: List<Glyph>,
        prefix: String,
        side: (Sides) -> DoubleArray,
    ): List<Class> {
        val made = kerning.groups.filterKeys { it.startsWith(prefix) }
        val taken = HashSet<String>()
        val classes = ArrayList<Class>()
        for ((name, members) in made) {
            val drawn = members.filter { it !in taken && sidesOf(it) != null }
            taken += members
            // The group's own members, and the accented letters of theirs that nobody has put in a group yet.
            val grouped = made.values.flatten().toSet()
            val joining = drawn.flatMap(::builtOn).filter { it !in taken && it !in grouped && sameSide(it, prefix, side) }
            taken += joining
            drawn.firstOrNull()?.let { classes += Class(it, members + joining, prefix, name) }
        }
        val leaders = ArrayList<Pair<Glyph, ArrayList<String>>>()
        for (glyph in bases.sortedBy { ORDER.indexOf(it.name).let { at -> if (at < 0) Int.MAX_VALUE else at } }) {
            if (glyph.name in taken) continue
            val own = listOf(glyph.name) + builtOn(glyph.name).filter { it !in taken && sameSide(it, prefix, side) }
            val shape = side(sidesOf(glyph.name)!!)
            val alike = leaders.firstOrNull { (leader, _) -> kindOf(leader) == kindOf(glyph) && alike(side(sidesOf(leader.name)!!), shape) }
            if (alike != null) alike.second += own else leaders += glyph to ArrayList(own)
            taken += own
        }
        // What is built on a letter and is too different from it on this side (ì, whose accent reaches past the i) stands alone.
        val alone = bases.flatMap { builtOn(it.name) }.filter { it !in taken }.map { Class(it, listOf(it), prefix, null) }
        return classes + leaders.map { (leader, members) -> Class(leader.name, members, prefix, null) } + alone
    }

    private fun builtOn(base: String): List<String> =
        byName.values
            .filter { it.name != base && it.components.firstOrNull()?.base == base }
            .filter { kindOf(it) != Kind.OTHER && sidesOf(it.name) != null }
            .map { it.name }

    /** True when the mark on [built] does not reach out past its base, so what is right beside the base is right beside it. */
    private fun sameSide(
        built: String,
        prefix: String,
        side: (Sides) -> DoubleArray,
    ): Boolean {
        val base = byName[built]?.components?.firstOrNull()?.base ?: return false
        val own = side(sidesOf(built) ?: return false)
        val of = side(sidesOf(base) ?: return false)
        val reach = of.min()
        return own.min() >= reach - em * MARK_REACH || (prefix == SECOND_PREFIX && own.min() >= reach - em * MARK_REACH_BEFORE)
    }

    /** The same shape at the same place, as far as the eye can tell at reading size. */
    private fun alike(
        a: DoubleArray,
        b: DoubleArray,
    ): Boolean {
        var total = 0.0
        for (row in 0 until rows) {
            val off = abs(min(a[row], hollow) - min(b[row], hollow))
            if (off > em * MOST_UNLIKE) return false
            total += off
        }
        return total / rows <= em * UNLIKE_ON_AVERAGE
    }

    /** The kern the white between [a] and [b] asks for, or null where it is near enough. */
    private fun kernBetween(
        a: String,
        b: String,
    ): Int? {
        val r = sidesOf(a)?.right ?: return null
        val l = sidesOf(b)?.left ?: return null
        val kinds = kindOf(byName.getValue(a)) to kindOf(byName.getValue(b))
        val capitals = kinds.first == Kind.CAPITAL && kinds.second == Kind.CAPITAL
        val clear = clearance(r, l)
        val least = em * CLEAR - clear
        if (Kind.POINT in kinds.toList()) {
            if (kinds.first == kinds.second) return null
            val own = if (kinds.first == Kind.POINT) l else r
            val point = byName.getValue(if (kinds.first == Kind.POINT) a else b)
            val at = point.contours.flatMap { it.points }.map { it.point.y }
            // Under the baseline most letters have nothing, and that is no reason to pull a full stop in.
            val zone = max(0.0, at.min() - em * POINT_REACH)..(at.max() + em * POINT_REACH)
            var open = 0.0
            var counted = 0
            for (row in 0 until rows) {
                if (rowHeight(row) !in zone) continue
                open += min(own[row], em * POINT_HOLLOW)
                counted++
            }
            if (counted == 0) return null
            val k = max(-(open / counted - em * POINT_WHITE) * POINT_CLOSE, -em * MOST_CLOSED)
            return max(k, least).takeIf { it <= -em * POINT_SMALLEST || (it >= em * SMALLEST_KERN && clear < em * CLEAR) }?.roundToInt()
        }
        val want = (if (capitals) capitalWhite else lowercaseWhite) ?: return null
        val off = want - white(r, l, if (capitals) upper else lower)
        val asked = if (abs(off) < em * SMALLEST_DIFFERENCE) 0.0 else off * if (off < 0) CLOSE else OPEN
        val k = max(asked.coerceIn(-em * MOST_CLOSED, em * MOST_OPENED), least)
        return k.takeIf { abs(it) >= em * SMALLEST_KERN }?.roundToInt()
    }

    private enum class Kind { LOWER, CAPITAL, POINT, OTHER }

    private fun isCapital(name: String): Boolean = byName[name]?.let(::kindOf) == Kind.CAPITAL

    private fun kindOf(glyph: Glyph): Kind {
        val code = glyph.unicodes.firstOrNull() ?: return Kind.OTHER
        return when {
            code in POINTS -> Kind.POINT
            code in 0x41..0x5A || (code in 0xC0..0xDE && code != 0xD7) -> Kind.CAPITAL
            code in 0x61..0x7A || (code in 0xDF..0xFF && code != 0xF7) -> Kind.LOWER
            code in LATIN_EXTENDED -> code.toChar().let { if (it.isUpperCase()) Kind.CAPITAL else Kind.LOWER }
            else -> Kind.OTHER
        }
    }

    private companion object {
        const val FIRST_PREFIX = "public.kern1."
        const val SECOND_PREFIX = "public.kern2."
        const val FAR = 9999.0
        const val CURVE_STEPS = 16
        const val HOLLOW = 1.28
        const val SIDE_HOLLOW = 0.7
        const val DEEP_ENOUGH = 0.3
        const val UNMEASURED = 0.12
        const val DEEPEST = 1.35
        const val CLOSE = 0.72
        const val OPEN = 0.5
        const val SMALLEST_DIFFERENCE = 0.009
        const val SMALLEST_KERN = 0.006
        const val MOST_CLOSED = 0.095
        const val MOST_OPENED = 0.016
        const val CLEAR = 0.046
        const val FELT_ROWS = 4
        const val FELT_SLOPE = 0.9
        const val MARK_REACH = 0.004
        const val MARK_REACH_BEFORE = 0.01
        const val MOST_UNLIKE = 0.02
        const val UNLIKE_ON_AVERAGE = 0.003
        const val POINT_REACH = 0.06
        const val POINT_HOLLOW = 0.2
        const val POINT_WHITE = 0.07
        const val POINT_CLOSE = 0.55
        const val POINT_SMALLEST = 0.014
        val LOWER_MODELS = listOf("n", "h", "m", "u", "l", "i")
        val UPPER_MODELS = listOf("H", "I", "N", "M")
        val LATIN_EXTENDED = 0x100..0x24F
        val POINTS = setOf(0x2C, 0x2E, 0x2D, 0x2010, 0x2013, 0x27, 0x22, 0x2018, 0x2019, 0x201A, 0x201C, 0x201D, 0x201E)

        /** The letters a group is named for, before any other: the plainest of each shape. */
        val ORDER = "n o v H O V A T a b c d e f g h i j k l m p q r s t u w x y z B C D E F G I J K L M N P Q R S U W X Y Z".split(" ")
    }
}
