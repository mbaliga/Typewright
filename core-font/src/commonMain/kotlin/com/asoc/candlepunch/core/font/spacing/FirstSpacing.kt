// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.spacing

import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.outlineBounds
import com.asoc.candlepunch.core.geometry.pointAt
import com.asoc.candlepunch.core.geometry.segments
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A letter's two side bearings, in font units. */
data class LetterSides(
    val left: Int,
    val right: Int,
)

/**
 * The first side bearings for letters that were drawn one by one, each in a box of its own, from their shapes alone. The boxes of a sheet are
 * all as wide as each other, so what a scan says about spacing is nothing; [OpticalSpacing] evens the letters to the font's own n, and needs
 * an n that has been spaced.
 *
 * The white beside a straight stem comes from the font's n (from its H for a capital): the wider its inside and the longer its serifs, the
 * more. Every other side gets as much white as that on average over the height the eye reads, with a hollow counted only so far in, so a round
 * side stands closer than a straight one and an open one closer still.
 *
 * This is a rule of our own, not a standard (docs/OPEN_QUESTIONS.md 263). Its numbers were fitted to the letters of sixteen published
 * families in up to three weights, where it lands 0.013 of the em from the side their designers chose, on average. It is a place to start.
 */
class FirstSpacing(
    glyphs: List<Glyph>,
    unitsPerEm: Int = 1000,
    xHeight: Int? = null,
    capHeight: Int? = null,
) {
    private val byName = glyphs.associateBy { it.name }
    private val em = unitsPerEm.toDouble()
    private val step = em / 100.0
    private val lower = xHeight ?: heightOf("x") ?: heightOf("n") ?: (em * 0.5).roundToInt()
    private val upper = capHeight ?: heightOf("H") ?: (em * 0.7).roundToInt()
    private val besideN = byName["n"]?.let { besideStem(it, N_INSIDE_AT) }
    private val besideH = byName["H"]?.let { besideStem(it, H_INSIDE_AT) }

    /** The white beside a straight stem of a small letter, in units. */
    private val small: Double = besideN ?: besideH?.let { it * SMALL_TO_CAPITAL } ?: (em * SMALL_UNMEASURED)

    /** The white beside a straight stem of a capital or a figure. */
    private val capital: Double = besideH ?: besideN?.let { it / SMALL_TO_CAPITAL } ?: (em * SMALL_UNMEASURED / SMALL_TO_CAPITAL)

    /** The sides that suit the shape of [name], or null for a glyph that is not there, has nothing drawn or is built from others. */
    fun sides(name: String): LetterSides? {
        val glyph = byName[name]?.takeIf { it.contours.isNotEmpty() } ?: return null
        val drawn = glyph.outlineBounds() ?: return null
        val code =
            glyph.unicodes
                .firstOrNull()
                ?.takeIf { it <= 0xFFFF }
                ?.toChar()
        val big = code != null && (code.isUpperCase() || code.isDigit())
        val zone =
            when {
                big -> 0..upper
                code != null && code.isLetter() -> 0..lower
                else -> drawn.yMin..drawn.yMax
            }
        val hollows = hollows(glyph, zone, drawn.xMin, drawn.xMax)
        val stem = if (big) capital else small
        return LetterSides(side(hollows.map { it.first }, stem), side(hollows.map { it.second }, stem))
    }

    private fun heightOf(name: String): Int? = byName[name]?.outlineBounds()?.yMax

    /** The white beside [model]'s stems, from what is between them [at] this share of its height, and from its serifs. */
    private fun besideStem(
        model: Glyph,
        at: Double,
    ): Double? {
        val drawn = model.outlineBounds() ?: return null
        val edges = edgesAt(model, drawn.yMax * at)
        if (edges.size < STEM_EDGES) return null
        val inside = edges[2] - edges[1]
        val serif = edges[0] - drawn.xMin
        return (em * STEM_BASE + inside * STEM_INSIDE + serif * STEM_SERIF).coerceIn(em * STEM_LEAST, em * STEM_MOST)
    }

    /** Where the outline of [glyph] crosses the height [y], from left to right. */
    private fun edgesAt(
        glyph: Glyph,
        y: Double,
    ): List<Double> {
        val edges = ArrayList<Double>()
        eachLine(glyph) { ax, ay, bx, by ->
            if (ay != by && y >= min(ay, by) &&
                y < max(ay, by)
            ) {
                edges += ax + (bx - ax) * (y - ay) / (by - ay)
            }
        }
        return edges.sorted()
    }

    /** Row by row over [zone], how far the outline is from the glyph's leftmost and rightmost points. */
    private fun hollows(
        glyph: Glyph,
        zone: IntRange,
        left: Int,
        right: Int,
    ): List<Pair<Double, Double>> {
        val rows = max(1, ((zone.last - zone.first) / step).toInt() + 1)
        val low = DoubleArray(rows) { FAR }
        val high = DoubleArray(rows) { -FAR }
        eachLine(glyph) { ax, ay, bx, by ->
            val bottom = min(ay, by)
            val top = max(ay, by)
            val first = max(0, floor((bottom - step / 2 - zone.first) / step).toInt() + 1)
            val last = min(rows - 1, floor((top + step / 2 - zone.first) / step).toInt())
            for (row in first..last) {
                val at = if (ay == by) 0.0 else ((zone.first + row * step).coerceIn(bottom, top) - ay) / (by - ay)
                val x = ax + (bx - ax) * at
                low[row] = min(low[row], if (ay == by) min(ax, bx) else x)
                high[row] = max(high[row], if (ay == by) max(ax, bx) else x)
            }
        }
        return List(rows) { (low[it] - left) to (right - high[it]) }
    }

    /** The bearing that gives a side with these [hollows] as much white, on average, as a straight stem has at [stem]. */
    private fun side(
        hollows: List<Double>,
        stem: Double,
    ): Int {
        var least = -HOLD * stem
        var most = HOLD * stem
        repeat(HALVINGS) {
            val middle = (least + most) / 2
            if (hollows.sumOf { min(it + middle, stem * HOLLOW) } / hollows.size < stem) least = middle else most = middle
        }
        // Ink keeps its distance where the eye reads. A hook above or a tail below it may reach over the next letter, but not far.
        return max(most, max(stem * CLOSEST - hollows.min(), -stem * REACH)).roundToInt()
    }

    private inline fun eachLine(
        glyph: Glyph,
        line: (Double, Double, Double, Double) -> Unit,
    ) {
        for (contour in glyph.contours) {
            for (segment in contour.segments()) {
                var from = segment.pointAt(0.0)
                for (i in 1..CURVE_STEPS) {
                    val to = segment.pointAt(i.toDouble() / CURVE_STEPS)
                    line(from.x, from.y, to.x, to.y)
                    from = to
                }
            }
        }
    }

    private companion object {
        const val FAR = 1.0e6
        const val CURVE_STEPS = 16
        const val HALVINGS = 30
        const val HOLD = 6.0

        /** An n or an H cut across its stems shows four edges: in and out of one stem, in and out of the other. */
        const val STEM_EDGES = 4
        const val N_INSIDE_AT = 0.45
        const val H_INSIDE_AT = 0.25

        const val STEM_BASE = 0.04
        const val STEM_INSIDE = 0.15
        const val STEM_SERIF = 0.33
        const val STEM_LEAST = 0.03
        const val STEM_MOST = 0.16
        const val SMALL_UNMEASURED = 0.084
        const val SMALL_TO_CAPITAL = 0.82

        const val HOLLOW = 1.5
        const val CLOSEST = 0.2
        const val REACH = 0.7
    }
}
