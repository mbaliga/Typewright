// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

/** A direction a line was pulled onto: [point] is where its end lands and [degrees] how far it leans from level, 0 to 90. */
data class SnappedDirection(
    val point: Vec2,
    val degrees: Double,
)

/**
 * The slopes this font keeps coming back to, in degrees from level, the most used first: a face drawn to one angle is only as good as how
 * exactly it keeps it. Every straight slanted side counts by its length, both ways it can lean, in steps of half a degree. A slope is
 * the font's own when it holds [HOUSE_SHARE] of all of them, and at most two are given: both numbers are our own estimate.
 */
fun houseSlopes(glyphs: List<Glyph>): List<Double> {
    val steps = DoubleArray(STEPS)
    var whole = 0.0
    for (contour in glyphs.flatMap { it.contours }) {
        for (segment in contour.segments()) {
            if (!segment.isStraight()) continue
            val along = segment.end - segment.start
            val length = along.length()
            if (length < SHORTEST) continue
            val degrees = degreesFromLevel(along)
            if (degrees < NEAR_SQUARE || degrees > 90 - NEAR_SQUARE) continue
            steps[(degrees * 2).toInt().coerceIn(0, STEPS - 1)] += length
            whole += length
        }
    }
    if (whole == 0.0) return emptyList()
    val found = ArrayList<Double>()
    // A slope drawn on whole units falls to either side of a step, so each step is taken with its neighbours.
    for (i in steps.indices.sortedByDescending { around(steps, it) }) {
        if (found.size == MOST_SLOPES || around(steps, i) < whole * HOUSE_SHARE) break
        val near = (i - 1..i + 1).filter { it in steps.indices }
        val middle = near.sumOf { steps[it] * (it + 0.5) / 2 } / near.sumOf { steps[it] }
        if (found.none { abs(it - middle) < APART }) found += round(middle * 2) / 2
    }
    return found
}

/**
 * Where the line from [from] to [to] ends when it is held to the nearest of level, upright, the diagonal and [slopes] (degrees from level,
 * leaning either way), or null when [to] is further than [band] font units from all of them.
 */
fun snapDirection(
    from: Vec2,
    to: Vec2,
    slopes: List<Double>,
    band: Double,
): SnappedDirection? {
    val along = to - from
    if (along.length() < 1.0) return null
    val leans = (listOf(0.0, 90.0) + slopes + 45.0).distinct()
    return leans
        .flatMap { lean -> if (lean == 0.0 || lean == 90.0) listOf(lean to lean) else listOf(lean to lean, lean to -lean) }
        .map { (lean, angle) ->
            val unit = Vec2(cos(angle * PI / 180), sin(angle * PI / 180))
            val foot = from + unit * along.dot(unit)
            Triple(lean, foot, (to - foot).length())
        }.filter { it.third <= band }
        // The font's own slope wins over the diagonal when both are in reach, and the nearest wins otherwise.
        .minByOrNull { (lean, _, off) -> off + if (lean == 45.0 && 45.0 !in slopes) band / 2 else 0.0 }
        ?.let { (lean, foot, _) -> SnappedDirection(foot, lean) }
}

/** How far a line running [along] leans from level, 0 to 90 degrees, whichever way it goes. */
fun degreesFromLevel(along: Vec2): Double = atan2(abs(along.y), abs(along.x)) * 180 / PI

private fun CurveSegment.isStraight(): Boolean =
    when (this) {
        is CurveSegment.Line -> true
        is CurveSegment.Quadratic -> false
        is CurveSegment.Cubic -> control1 == start && control2 == end
    }

private fun around(
    steps: DoubleArray,
    i: Int,
): Double = (i - 1..i + 1).sumOf { steps.getOrElse(it) { 0.0 } }

private const val STEPS = 180
private const val SHORTEST = 40.0
private const val NEAR_SQUARE = 3.0
private const val HOUSE_SHARE = 0.2
private const val MOST_SLOPES = 2
private const val APART = 3.0
