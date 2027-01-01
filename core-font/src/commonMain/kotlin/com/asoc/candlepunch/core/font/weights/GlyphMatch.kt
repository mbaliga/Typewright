// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.weights

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.reverse
import com.asoc.candlepunch.core.geometry.signedArea
import kotlin.math.abs
import kotlin.math.sign

/**
 * One reason a letter drawn in two weights has nothing in between them. A blend moves each point of one drawing to the same point of the
 * other, so both need the same shapes with the same points in the same order; how far apart the points are does not matter. The numbers are
 * those of the first drawing, then the second, and a shape is counted from 0.
 */
sealed interface MatchProblem {
    /** One drawing has [first] shapes and the other [second]. */
    data class ShapeCount(
        val first: Int,
        val second: Int,
    ) : MatchProblem

    /** Shape [shape] has [first] points on its line in one drawing and [second] in the other. */
    data class PointCount(
        val shape: Int,
        val first: Int,
        val second: Int,
    ) : MatchProblem

    /** Shape [shape] has as many points in both, but not the same kinds of point in the same order, or not the same kind of curve. */
    data class PointKinds(
        val shape: Int,
    ) : MatchProblem

    /** The points match in number but not in place: the shapes come in another order, run the other way or start elsewhere. [linedUp] mends it. */
    data object OutOfStep : MatchProblem

    /** The anchor [name] is in only one of the drawings; [inFirst] says which. */
    data class AnchorMissing(
        val name: String,
        val inFirst: Boolean,
    ) : MatchProblem
}

/** Every reason [first] and [second] do not blend; empty when they do. */
fun matchProblems(
    first: Glyph,
    second: Glyph,
): List<MatchProblem> {
    val problems = ArrayList<MatchProblem>()
    if (first.contours.size != second.contours.size) {
        problems += MatchProblem.ShapeCount(first.contours.size, second.contours.size)
    } else if (linedUp(first, second) !== second) {
        problems += MatchProblem.OutOfStep
    } else {
        first.contours.zip(second.contours).forEachIndexed { index, (a, b) -> shapeProblem(index, a, b)?.let(problems::add) }
    }
    val firstAnchors = first.anchors.mapTo(LinkedHashSet()) { it.name }
    val secondAnchors = second.anchors.mapTo(LinkedHashSet()) { it.name }
    (firstAnchors - secondAnchors).mapTo(problems) { MatchProblem.AnchorMissing(it, inFirst = true) }
    (secondAnchors - firstAnchors).mapTo(problems) { MatchProblem.AnchorMissing(it, inFirst = false) }
    return problems
}

private fun shapeProblem(
    index: Int,
    a: Contour,
    b: Contour,
): MatchProblem? =
    when {
        a.sameStructure(b) -> null
        a.nodes != b.nodes && a.format == b.format -> MatchProblem.PointCount(index, a.nodes, b.nodes)
        else -> MatchProblem.PointKinds(index)
    }

private val Contour.nodes: Int get() = points.count { it.onCurve }

/** Whether every point of this contour has a partner of its own kind in [other]. */
internal fun Contour.sameStructure(other: Contour): Boolean =
    format == other.format && points.size == other.points.size && points.indices.all { points[it].onCurve == other.points[it].onCurve }

/**
 * [glyph] with its shapes put in the order, the direction and the starting point [reference] has, so that the two blend. Not a point moves.
 * [glyph] itself, the same object, when it is in step already or when no re-ordering would make the two match.
 */
fun linedUp(
    reference: Glyph,
    glyph: Glyph,
): Glyph {
    // A built glyph has the order of its parts; lining those up lines it up too.
    if (glyph.components.isNotEmpty() || glyph.contours.isEmpty() || reference.contours.size != glyph.contours.size) return glyph
    val from = Frame.of(reference)
    val to = Frame.of(glyph)
    val fits =
        reference.contours.map { wanted ->
            glyph.contours.map { fit(wanted, it, from, to) }
        }
    val order = assign(fits) ?: return glyph
    val asDrawn = glyph.contours.indices.toList()
    // The order as drawn stands unless another is plainly nearer: two dots side by side must not swap because one is a hair heavier.
    val drawnCost = if (asDrawn.all { fits[it][it] != null }) asDrawn.sumOf { fits[it][it]!!.cost } else Double.MAX_VALUE
    val chosenCost = order.withIndex().sumOf { (i, j) -> fits[i][j]!!.cost }
    val kept = if (drawnCost <= chosenCost * CLEARLY_BETTER + SLACK * order.size) asDrawn else order
    val contours = kept.mapIndexed { i, j -> fits[i][j]!!.contour }
    if (contours.indices.all { contours[it] === glyph.contours[it] }) return glyph
    return glyph.copy(contours = contours)
}

/** A contour turned the way that comes nearest to the one it is to match, and how near it comes: the mean squared distance, in glyph heights. */
private class Fit(
    val contour: Contour,
    val cost: Double,
)

private const val CLEARLY_BETTER = 1.5
private const val SLACK = 0.002

/** Where a glyph's points lie, so that a wide bold is compared with a narrow regular point for point. */
private class Frame(
    private val x: Double,
    private val y: Double,
    private val width: Double,
    private val height: Double,
) {
    fun x(value: Int): Double = (value - x) / width

    fun y(value: Int): Double = (value - y) / height

    companion object {
        fun of(glyph: Glyph): Frame {
            val xs = glyph.contours.flatMap { c -> c.points.map { it.point.x } }
            val ys = glyph.contours.flatMap { c -> c.points.map { it.point.y } }
            return Frame(
                xs.min().toDouble(),
                ys.min().toDouble(),
                (xs.max() - xs.min()).toDouble().coerceAtLeast(1.0),
                (ys.max() - ys.min()).toDouble().coerceAtLeast(1.0),
            )
        }
    }
}

/** [contour] started and run so that it comes nearest to [wanted], or null when no start and direction gives it the same points. */
private fun fit(
    wanted: Contour,
    contour: Contour,
    from: Frame,
    to: Frame,
): Fit? {
    if (wanted.format != contour.format || wanted.points.size != contour.points.size) return null
    val turned = if (sign(wanted.signedArea()) * sign(contour.signedArea()) < 0) contour.reverse() else contour
    val step = if (contour.format == CurveFormat.CUBIC) 3 else 1
    val n = contour.points.size
    var best = Double.MAX_VALUE
    var start = -1
    var asDrawn = Double.MAX_VALUE
    for (offset in 0 until n step step) {
        val cost = cost(wanted, turned, offset, from, to) ?: continue
        if (offset == 0) asDrawn = cost
        if (cost < best) {
            best = cost
            start = offset
        }
    }
    if (start < 0) return null
    if (asDrawn <= best * CLEARLY_BETTER + SLACK) {
        start = 0
        best = asDrawn
    }
    val placed = if (start == 0) turned else turned.copy(points = turned.points.drop(start) + turned.points.take(start))
    return Fit(placed, best)
}

private fun cost(
    wanted: Contour,
    contour: Contour,
    offset: Int,
    from: Frame,
    to: Frame,
): Double? {
    val n = wanted.points.size
    var sum = 0.0
    for (i in 0 until n) {
        val a = wanted.points[i]
        val b = contour.points[(i + offset) % n]
        if (a.onCurve != b.onCurve) return null
        val dx = from.x(a.point.x) - to.x(b.point.x)
        val dy = from.y(a.point.y) - to.y(b.point.y)
        sum += dx * dx + dy * dy
    }
    return sum / n
}

/** For each row the column it takes, every column once, at the lowest total cost; null when some row fits no free column. */
private fun assign(fits: List<List<Fit?>>): List<Int>? {
    val n = fits.size
    if (n > MOST_TRIED) return fits.indices.toList().takeIf { all -> all.all { fits[it][it] != null } }
    var best: List<Int>? = null
    var bestCost = Double.MAX_VALUE
    val taken = BooleanArray(n)
    val chosen = IntArray(n)

    fun place(
        row: Int,
        cost: Double,
    ) {
        if (cost >= bestCost) return
        if (row == n) {
            best = chosen.toList()
            bestCost = cost
            return
        }
        val free = (0 until n).filter { !taken[it] && fits[row][it] != null }.sortedBy { fits[row][it]!!.cost + abs(it - row) * 1e-9 }
        for (column in free) {
            taken[column] = true
            chosen[row] = column
            place(row + 1, cost + fits[row][column]!!.cost)
            taken[column] = false
        }
    }
    place(0, 0.0)
    return best
}

/** Past this many shapes a glyph is an ornament, and trying every order takes too long; its shapes are then matched in the order they come. */
private const val MOST_TRIED = 9
