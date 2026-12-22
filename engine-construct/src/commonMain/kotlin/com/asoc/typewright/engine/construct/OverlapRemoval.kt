// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.engine.construct

import com.asoc.typewright.core.geometry.Contour
import com.asoc.typewright.core.geometry.CurveFormat
import com.asoc.typewright.core.geometry.CurveSegment
import com.asoc.typewright.core.geometry.Vec2
import com.asoc.typewright.core.geometry.segments
import com.asoc.typewright.core.geometry.signedArea
import kotlin.math.abs

/** What [removeOverlaps] found in a glyph's contours. */
sealed interface OverlapRemoval {
    /** No contour crosses or covers another or itself, and each is wound the right way: there is nothing to do. */
    data object Clean : OverlapRemoval

    /** The same shape with no overlaps: outer contours counter-clockwise, inner ones clockwise. */
    data class Cleaned(
        val contours: List<Contour>,
    ) : OverlapRemoval

    /** It was not done, for [reason]; the outline is to be used as it is. */
    data class Refused(
        val reason: String,
    ) : OverlapRemoval
}

/**
 * One outline for the ink [contours] make together: everything the non-zero winding rule fills, with the parts of a
 * contour that lie inside the ink gone. It is what a compiler does before it writes a static font, where a stem and a
 * bowl drawn as two overlapping shapes should be one.
 *
 * This is not [booleanMany] with [BooleanOp.UNION], which fills each contour by itself and so would fill a counter.
 * Here all the contours are one outline and their windings add up, so an inner contour that runs the other way stays a
 * hole. A contour that crosses itself is resolved too.
 *
 * The method is [booleanOp]'s: flatten with a breadcrumb per vertex, split every edge where another crosses it, keep the
 * edges with ink on one side only, trace them into loops and put the original curves back. Curves that nothing crosses
 * come back exactly as they were; a side that was straight stays a straight side.
 *
 * Quadratic contours, and outlines that touch in a way the tracer cannot close, are [OverlapRemoval.Refused].
 */
fun removeOverlaps(
    contours: List<Contour>,
    params: BooleanParameters = BooleanParameters(),
): OverlapRemoval {
    if (contours.isEmpty()) return OverlapRemoval.Clean
    if (contours.any { it.format != CurveFormat.CUBIC }) {
        return OverlapRemoval.Refused("overlaps are removed from cubic outlines only, and this one is quadratic")
    }
    val rings = contours.mapIndexed { i, contour -> flattenRingWithProvenance(contour, Side.SUBJECT, i, params.flattenTolerance) }
    val edges = rings.flatMap(::ringEdges).filter { (it.b - it.a).length() > BOOLEAN_EPSILON }
    val split = splitEachOther(edges)
    val outlines = rings.map { ring -> ring.map { it.point } }
    val kept = classifyEdges(split, outlines, emptyList(), BooleanOp.UNION)
    if (split.size == edges.size && kept.size == edges.size && kept.all { it.t0 <= it.t1 }) return OverlapRemoval.Clean

    val cleaned =
        try {
            traceLoops(kept).mapNotNull { loop ->
                buildResultContour(mergeIntoRuns(loop).map { it.restoredFrom(contours) }).withoutEmptyPieces()
            }
        } catch (_: IllegalStateException) {
            return OverlapRemoval.Refused(TOUCHING)
        } catch (_: IllegalArgumentException) {
            return OverlapRemoval.Refused(TOUCHING)
        }
    return if (cleaned.isEmpty()) OverlapRemoval.Refused("nothing would be left of the outline") else OverlapRemoval.Cleaned(cleaned)
}

/** [edges] split wherever any two of them cross. Both edges get the very same point, which [traceLoops] relies on. */
private fun splitEachOther(edges: List<PEdge>): List<PEdge> {
    val splits = Array(edges.size) { mutableListOf<Pair<Double, Vec2>>() }
    for (i in edges.indices) {
        val first = edges[i]
        for (j in i + 1 until edges.size) {
            val second = edges[j]
            if (!bboxOverlap(first, second, BOOLEAN_EPSILON)) continue
            for (crossing in intersectSegments(first.a, first.b, second.a, second.b)) {
                if (crossing.fracA.isInsideEdge()) splits[i] += crossing.fracA to crossing.point
                if (crossing.fracB.isInsideEdge()) splits[j] += crossing.fracB to crossing.point
            }
        }
    }
    return edges.indices.flatMap { splitEdge(edges[it], splits[it]) }
}

private fun Double.isInsideEdge(): Boolean = this > FRAC_TOLERANCE && this < 1.0 - FRAC_TOLERANCE

/** The curve this run came from, cut to the run. A piece of a straight side is a straight side: its controls sit on its own two ends. */
private fun Run.restoredFrom(contours: List<Contour>): CurveSegment.Cubic {
    val piece = runToCubic(this, contours, emptyList())
    val original = contours[ringIndex].segments()[segmentIndex] as CurveSegment.Cubic
    return if (original.isStraight()) CurveSegment.Cubic(piece.start, piece.start, piece.end, piece.end) else piece
}

/** Whether both controls lie exactly on the chord, between its ends. */
private fun CurveSegment.Cubic.isStraight(): Boolean {
    val chord = end - start
    return listOf(control1 - start, control2 - start).all { control ->
        chord.cross(control) == 0.0 && chord.dot(control) in 0.0..chord.dot(chord)
    }
}

/** This contour without the pieces that rounding to whole units left with no length, or null when it has no area left. */
private fun Contour.withoutEmptyPieces(): Contour? {
    val count = points.size / 3
    val pieces = (0 until count).map { points.subList(3 * it, 3 * it + 3) }
    val nonEmpty =
        pieces.filterIndexed { i, piece ->
            val end = pieces[(i + 1) % count].first().point
            piece.any { it.point != end }
        }
    if (nonEmpty.isEmpty()) return null
    return Contour(nonEmpty.flatten(), CurveFormat.CUBIC).takeIf { abs(it.signedArea()) >= SMALLEST_AREA }
}

/** Square units. Rounding a sliver to whole units can leave less than this, which is no ink at any size. */
private const val SMALLEST_AREA = 1.0

private const val TOUCHING = "its contours touch in a way that could not be resolved"
