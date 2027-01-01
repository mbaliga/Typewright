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
fun Contour.toDrawingCurves(tolerance: Double = DRAWING_TOLERANCE): Contour = listOf(this).toDrawingCurvesTogether(tolerance).single()

/**
 * The same shape drawn in several weights, each as [toDrawingCurves] has it and with the nodes of all of them at the same places along the
 * outline, so that weights that matched point for point still do. Shapes that did not match are each turned alone.
 */
fun List<Contour>.toDrawingCurvesTogether(tolerance: Double = DRAWING_TOLERANCE): List<Contour> {
    if (size > 1 && any { !it.sameKindsAs(first()) }) return map { it.toDrawingCurves(tolerance) }
    if (isEmpty() || first().format == CurveFormat.CUBIC || first().points.isEmpty()) return this
    val cut = map { it.segments() }
    val inStep = cut.first().indices.map { i -> cutAtExtremes(cut.map { it[i] }) }
    // One list of pieces for each weight, the k-th piece of one being the k-th of every other.
    val pieces =
        indices.map { w -> inStep.flatMap { it[w] } }.let { all ->
            val worth = all.first().indices.filter { k -> all.any { (it[k].end - it[k].start).length() > TINY } }
            all.map { weight -> worth.map(weight::get) }
        }
    val count = pieces.first().size
    if (count == 0) return this
    val breaks = (0 until count).filter { k -> pieces.any { breaksAt(it[(k - 1 + count) % count], it[k]) } }.ifEmpty { listOf(0) }
    val made = map { ArrayList<CurveSegment>() }
    for ((k, from) in breaks.withIndex()) {
        val to = breaks[(k + 1) % breaks.size].let { if (it > from) it else it + count }
        val runs = pieces.map { weight -> (from until to).map { weight[it % count] } }
        val drawn = if (runs.first().first() is CurveSegment.Line) runs else redrawn(runs, tolerance)
        made.zip(drawn).forEach { (all, run) -> all += run }
    }
    return made.map(::drawingOf)
}

private fun Contour.sameKindsAs(other: Contour): Boolean =
    format == other.format && points.size == other.points.size && points.indices.all { points[it].onCurve == other.points[it].onCurve }

/** The contour that [made] draws, its nodes marked smooth where a curve goes through them without a corner. */
private fun drawingOf(made: List<CurveSegment>): Contour {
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

/**
 * [runs], arcs that flow into each other in every weight, each as one cubic, or as two where the cubic of any weight is further off than
 * [tolerance].
 */
private fun redrawn(
    runs: List<List<CurveSegment>>,
    tolerance: Double,
): List<List<CurveSegment>> {
    val fitted = runs.map { redrawn(it) }
    // A run with no direction to leave or arrive in is no curve; the weights stay alike by all being straight there.
    if (fitted.any { it == null }) return runs.map { it.map(::straight) }
    if (runs.first().size == 1 || fitted.all { it!!.error <= tolerance }) return fitted.map { listOf(it!!.curve) }
    val half = runs.first().size / 2
    return redrawn(runs.map { it.take(half) }, tolerance).zip(redrawn(runs.map { it.drop(half) }, tolerance)) { a, b -> a + b }
}

private fun redrawn(run: List<CurveSegment>): TangentFit? {
    val samples = listOf(run.first().start) + run.flatMap { arc -> (1..SAMPLES).map { arc.pointAt(it.toDouble() / SAMPLES) } }
    val first = run.first() as CurveSegment.Quadratic
    val last = run.last() as CurveSegment.Quadratic
    val leaving = squared((first.control - first.start).direction() ?: (first.end - first.start).direction() ?: return null)
    val arriving = squared((last.end - last.control).direction() ?: (last.end - last.start).direction() ?: return null)
    return fitCubicWithTangents(samples, leaving, arriving)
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

/**
 * [same], one arc as each weight has it, cut where it is level or upright, so that every extreme is a node. Each weight is cut at its own
 * extreme, and only where every weight has one.
 */
private fun cutAtExtremes(same: List<CurveSegment>): List<List<CurveSegment>> {
    val arcs = same.map { it as? CurveSegment.Quadratic ?: return same.map(::listOf) }
    val places = arcs.map { arc -> listOf(arc.extremeAcross { it.x }, arc.extremeAcross { it.y }) }
    val shared = places.first().indices.filter { axis -> places.all { it[axis] != null } }
    // In another order the pieces would not correspond.
    val inOrder = shared.size < 2 || places.map { it[0]!! < it[1]!! }.distinct().size == 1
    return arcs.zip(places) { arc, at -> arc.cutAt(if (inOrder) shared.map { at[it]!! }.sorted() else emptyList()) }
}

/** Where this arc turns back along one axis, if that is well inside it. */
private inline fun CurveSegment.Quadratic.extremeAcross(axis: (Vec2) -> Double): Double? {
    val bend = axis(start) - 2 * axis(control) + axis(end)
    if (abs(bend) < TINY) return null
    return ((axis(start) - axis(control)) / bend).takeIf { it > NEAR_END && it < 1 - NEAR_END }
}

private fun CurveSegment.Quadratic.cutAt(places: List<Double>): List<CurveSegment> {
    val cut = ArrayList<CurveSegment>()
    var from = 0.0
    for (to in places + 1.0) {
        val blend = start * ((1 - from) * (1 - to)) + control * (from * (1 - to) + to * (1 - from)) + end * (from * to)
        cut += CurveSegment.Quadratic(pointAt(from), blend, pointAt(to))
        from = to
    }
    return cut
}

/** How far a redrawn curve may be from the outline it came from, in font units: our own estimate, under what shows at any reading size. */
const val DRAWING_TOLERANCE: Double = 1.2

private const val TINY = 1e-9
private const val SAMPLES = 12
private const val LEVEL = 0.02
private const val NEAR_END = 0.02
private const val SMOOTH_TURN = 7.0 * PI / 180.0
private const val NEARLY_SQUARE = 1.7 * PI / 180.0
