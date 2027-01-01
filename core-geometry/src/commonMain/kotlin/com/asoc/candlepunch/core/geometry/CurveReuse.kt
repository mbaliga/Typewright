// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/*
 * Using a curve drawn once in another place: n's shoulder from h's, a's bowl from d's. The nodes of the place it goes stay where they
 * are, so the stem and the stroke keep their widths, and only the handles between them change. What is carried over is how full the curve
 * is, turned or mirrored to suit the place.
 */

/**
 * [target] with the shape of [like]: the same two ends, and [like]'s handles stretched to them, across and up on their own. The curve is
 * read from whichever of its ends leaves [target]'s closest to the way it runs now, so a curve taken from the left of a bowl suits the
 * right of another. A curve whose two ends are level or upright of each other has no size in that direction to stretch by, and is scaled
 * and turned as one instead.
 */
fun reshapedLike(
    target: CurveSegment.Cubic,
    like: CurveSegment.Cubic,
): CurveSegment.Cubic = shapings(target, like).minByOrNull { (_, off) -> off }?.first ?: target

/**
 * This contour with segments [which] (indices into [segmentLayout]) shaped like [curves], one for one, first to last or last to first,
 * whichever is closer to the way they run now. Nodes stay; a smooth node whose handles are no longer in line becomes a corner. Null when
 * the contour is not cubic, or the counts differ.
 */
fun Contour.withSegmentsLike(
    which: List<Int>,
    curves: List<CurveSegment.Cubic>,
): Contour? {
    if (format != CurveFormat.CUBIC || which.isEmpty() || which.size != curves.size) return null
    val layout = segmentLayout()
    val targets = which.map { layout[it].segment as? CurveSegment.Cubic ?: return null }

    fun paired(order: List<CurveSegment.Cubic>) =
        targets.zip(order) { target, like -> shapings(target, like).minByOrNull { (_, off) -> off } ?: (target to 0.0) }
    val chosen = listOf(paired(curves), paired(curves.reversed())).minBy { pairs -> pairs.sumOf { it.second } }
    val moved = points.toMutableList()
    for ((segment, shaped) in which.zip(chosen)) {
        val (first, second) = layout[segment].controlPoints
        moved[first] = moved[first].copy(point = shaped.first.control1.roundToPoint())
        moved[second] = moved[second].copy(point = shaped.first.control2.roundToPoint())
    }
    val shaped = copy(points = moved)
    val broken = points.indices.filter { points[it].smooth && !shaped.smoothHolds(it) }
    return if (broken.isEmpty()) {
        shaped
    } else {
        shaped.copy(
            points =
                moved.mapIndexed { i, p ->
                    if (i in
                        broken
                    ) {
                        p.copy(smooth = false)
                    } else {
                        p
                    }
                },
        )
    }
}

/** Every way [like] can be laid between [target]'s ends, each with how far its end directions are from [target]'s now, in radians. */
private fun shapings(
    target: CurveSegment.Cubic,
    like: CurveSegment.Cubic,
): List<Pair<CurveSegment.Cubic, Double>> {
    val turned = CurveSegment.Cubic(like.end, like.control2, like.control1, like.start)
    return listOf(like, turned).flatMap { stretched(target, it) }.map { it to offBy(it, target) }
}

private fun stretched(
    target: CurveSegment.Cubic,
    like: CurveSegment.Cubic,
): List<CurveSegment.Cubic> {
    val from = like.end - like.start
    val to = target.end - target.start
    if (abs(from.x) >= SPAN_UNITS && abs(from.y) >= SPAN_UNITS) {
        val across = to.x / from.x
        val up = to.y / from.y

        fun lay(p: Vec2) = Vec2(target.start.x + (p.x - like.start.x) * across, target.start.y + (p.y - like.start.y) * up)
        return listOf(CurveSegment.Cubic(target.start, lay(like.control1), lay(like.control2), target.end))
    }
    val square = from.x * from.x + from.y * from.y
    if (square < SPAN_UNITS) return emptyList()
    // Along and beside the line between the ends, with the bulge on either side of it.
    return listOf(1.0, -1.0).map { side ->
        fun lay(p: Vec2): Vec2 {
            val d = p - like.start
            val along = (d.x * from.x + d.y * from.y) / square
            val beside = side * (d.y * from.x - d.x * from.y) / square
            return Vec2(target.start.x + along * to.x - beside * to.y, target.start.y + along * to.y + beside * to.x)
        }
        CurveSegment.Cubic(target.start, lay(like.control1), lay(like.control2), target.end)
    }
}

/** How far apart the two curves run at their ends, both ends added, in radians. A straight [target] says nothing, and every way suits it. */
private fun offBy(
    shaped: CurveSegment.Cubic,
    target: CurveSegment.Cubic,
): Double {
    if (target.isEffectivelyStraight()) return 0.0

    fun leaving(c: CurveSegment.Cubic) = listOf(c.control1, c.control2, c.end).map { it - c.start }.firstOrNull { it.reaches() }

    fun arriving(c: CurveSegment.Cubic) = listOf(c.control2, c.control1, c.start).map { c.end - it }.firstOrNull { it.reaches() }
    return angle(leaving(shaped), leaving(target)) + angle(arriving(shaped), arriving(target))
}

private fun Vec2.reaches(): Boolean = abs(x) + abs(y) >= SPAN_UNITS

private fun angle(
    a: Vec2?,
    b: Vec2?,
): Double {
    if (a == null || b == null) return 0.0
    val turn = abs(atan2(a.y, a.x) - atan2(b.y, b.x))
    return if (turn > PI) 2 * PI - turn else turn
}

private const val SPAN_UNITS = 1.0
