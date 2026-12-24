// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

/**
 * This contour in the curves a letter is drawn with. A TrueType outline holds its rounds in many short quadratic arcs; drawn over, they are
 * one cubic between one corner or extreme and the next, which is what a person can edit and what Google Fonts asks a source to be. Every
 * straight side stays where it is, every corner and extreme keeps its node, and nowhere is the result further than [tolerance] font units
 * (and the rounding of its nodes) from what it was: a stretch one curve cannot follow that closely gets two.
 *
 * A cubic contour is given back as it is.
 */
fun Contour.toDrawingCurves(tolerance: Double = DRAWING_TOLERANCE): Contour {
    if (format == CurveFormat.CUBIC || points.isEmpty()) return this
    val pieces =
        segments().flatMap { if (it is CurveSegment.Quadratic) it.cutAtExtremes() else listOf(it) }.filter {
            (it.end - it.start).length() >
                TINY
        }
    if (pieces.isEmpty()) return this
    val breaks = pieces.indices.filter { breaksAt(pieces[(it - 1 + pieces.size) % pieces.size], pieces[it]) }.ifEmpty { listOf(0) }
    val made = ArrayList<CurveSegment>()
    for ((k, from) in breaks.withIndex()) {
        val to = breaks[(k + 1) % breaks.size].let { if (it > from) it else it + pieces.size }
        val run = (from until to).map { pieces[it % pieces.size] }
        if (run.first() is CurveSegment.Line) made += run else made += redrawn(run, tolerance)
    }
    val nodes =
        made.flatMap { segment ->
            when (segment) {
                is CurveSegment.Cubic -> listOf(node(segment.start), handle(segment.control1), handle(segment.control2))
                else -> listOf(node(segment.start), handle(segment.start), handle(segment.end))
            }
        }
    val drawn = Contour(nodes, CurveFormat.CUBIC)
    val curved = { i: Int -> made[i] is CurveSegment.Cubic }
    return drawn.copy(
        points =
            drawn.points.mapIndexed { i, point ->
                val joinsACurve = point.onCurve && (curved(i / 3) || curved((i / 3 - 1 + made.size) % made.size))
                if (joinsACurve && drawn.smoothHolds(i)) point.copy(smooth = true) else point
            },
    )
}

private fun node(at: Vec2) = ContourPoint(at.roundToPoint(), onCurve = true)

private fun handle(at: Vec2) = ContourPoint(at.roundToPoint(), onCurve = false)

/** True where [before] and [after] meet in a node a drawing has: a corner, a straight side's end, or the outermost point of a round. */
private fun breaksAt(
    before: CurveSegment,
    after: CurveSegment,
): Boolean {
    if (before !is CurveSegment.Quadratic || after !is CurveSegment.Quadratic) return true
    val u = (before.end - before.control).direction() ?: return true
    val v = (after.control - after.start).direction() ?: return true
    if (u.dot(v) < cos(SMOOTH_TURN)) return true
    val middle = (u + v).direction() ?: return true
    return abs(middle.x) < LEVEL || abs(middle.y) < LEVEL
}

/** [run], arcs that flow into each other, as one cubic, or as two where one is further off than [tolerance]. */
private fun redrawn(
    run: List<CurveSegment>,
    tolerance: Double,
): List<CurveSegment> {
    val samples = listOf(run.first().start) + run.flatMap { arc -> (1..SAMPLES).map { arc.pointAt(it.toDouble() / SAMPLES) } }
    val first = run.first() as CurveSegment.Quadratic
    val last = run.last() as CurveSegment.Quadratic
    val leaving = squared((first.control - first.start).direction() ?: (first.end - first.start).direction() ?: return run.map(::straight))
    val arriving = squared((last.end - last.control).direction() ?: (last.end - last.start).direction() ?: return run.map(::straight))
    val fitted = fitCubicWithTangents(samples, leaving, arriving)
    if (fitted.error <= tolerance || run.size == 1) return listOf(fitted.curve)
    val half = run.size / 2
    return redrawn(run.take(half), tolerance) + redrawn(run.drop(half), tolerance)
}

private fun straight(segment: CurveSegment): CurveSegment = CurveSegment.Line(segment.start, segment.end)

/** A direction within a degree or two of level or upright, made exactly so: the arcs of a TrueType outline miss it by their rounding. */
private fun squared(direction: Vec2): Vec2 =
    when {
        abs(direction.x) < sin(NEARLY_SQUARE) -> Vec2(0.0, sign(direction.y))
        abs(direction.y) < sin(NEARLY_SQUARE) -> Vec2(sign(direction.x), 0.0)
        else -> direction
    }

private fun Vec2.direction(): Vec2? = length().let { if (it < TINY) null else this * (1.0 / it) }

/** This arc cut where it is level or upright, so that every extreme is a node. */
private fun CurveSegment.Quadratic.cutAtExtremes(): List<CurveSegment> {
    val places =
        listOf(
            start.x - 2 * control.x + end.x to start.x - control.x,
            start.y - 2 * control.y + end.y to start.y - control.y,
        ).mapNotNull { (bend, slope) ->
            if (abs(bend) <
                TINY
            ) {
                null
            } else {
                slope / bend
            }
        }.filter { it > NEAR_END && it < 1 - NEAR_END }
            .sorted()
    val cut = ArrayList<CurveSegment>()
    var from = 0.0
    for (to in places + 1.0) {
        val blend = start * ((1 - from) * (1 - to)) + control * (from * (1 - to) + to * (1 - from)) + end * (from * to)
        cut += CurveSegment.Quadratic(pointAt(from), blend, pointAt(to))
        from = to
    }
    return cut
}

/** How far a redrawn curve may be from the outline it came from, in font units: our heuristic, under what shows at any reading size. */
const val DRAWING_TOLERANCE: Double = 1.2

private const val TINY = 1e-9
private const val SAMPLES = 12
private const val LEVEL = 0.02
private const val NEAR_END = 0.02
private const val SMOOTH_TURN = 7.0 * PI / 180.0
private const val NEARLY_SQUARE = 1.7 * PI / 180.0
