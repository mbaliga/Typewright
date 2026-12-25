// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import com.asoc.candlepunch.core.geometry.CurveSegment
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.isEffectivelyStraight
import com.asoc.candlepunch.core.geometry.segmentLayout
import com.asoc.candlepunch.project.PointRef
import com.asoc.candlepunch.qa.checkAlignmentMiss
import com.asoc.candlepunch.qa.checkExtremaOnCurve
import com.asoc.candlepunch.qa.checkSemiVertical
import com.asoc.candlepunch.qa.checkShortSegments
import kotlin.math.abs
import kotlin.math.hypot

/** One place in an outline that is worth a second look, and [why] in a sentence. */
data class OutlineMark(
    val at: Point,
    val why: String,
)

/**
 * The slips a hand makes that an eye does not see at this size, found again after every edit so they are put right while the letter is
 * open: a side a unit or two off level or upright, a node just off a metric line, two nodes almost on top of each other, a node in the
 * middle of a straight side, and a curve whose highest or widest point has no node. They are the Check page's own measures for one glyph
 * (`:qa`), but for the node on a straight side: Check asks it of every turn, and a gentle curve would be marked all over.
 */
object OutlineMarks {
    fun of(
        glyph: Glyph,
        metrics: DrawMetrics,
    ): List<OutlineMark> {
        // A traced outline of a thousand points would be marked at every one, and is for Trace to fit first.
        if (glyph.contours.isEmpty() || glyph.contours.sumOf { it.points.size } > MOST_POINTS) return emptyList()
        val lines = metrics.lines.filter { it.kind in SAT_ON }.associate { it.kind.label.lowercase() to it.y }
        val found =
            checkSemiVertical(
                glyph,
            ).map { OutlineMark(it.location, "This side is almost ${sideOf(it.message)}. Straighten it, or slant it more.") } +
                checkAlignmentMiss(glyph, lines).map { OutlineMark(it.location, "This node is a unit or two off a metric line.") } +
                checkShortSegments(glyph).map { OutlineMark(it.location, "Two nodes are almost on top of each other here.") } +
                straightThrough(glyph).map { OutlineMark(it, "This node sits on a straight side, so nothing needs it.") } +
                checkExtremaOnCurve(glyph).map { OutlineMark(it.location, "The curve turns back here with no node at its furthest point.") }
        return found.distinctBy { it.at }
    }

    /** The node at [mark], for selecting it; null for a place between nodes. */
    fun nodeAt(
        glyph: Glyph,
        mark: OutlineMark,
    ): PointRef? =
        glyph.contours.withIndex().firstNotNullOfOrNull { (c, contour) ->
            contour.points
                .indexOfFirst { it.onCurve && it.point == mark.at }
                .takeIf { it >= 0 }
                ?.let { PointRef(c, it) }
        }

    private fun sideOf(message: String): String = if ("horizontal" in message) "level" else "upright"

    /** The nodes with a straight side before them and after them that run on in one line. */
    private fun straightThrough(glyph: Glyph): List<Point> =
        glyph.contours.flatMap { contour ->
            val sides = contour.segmentLayout().map { it.segment }
            sides.indices.mapNotNull { i ->
                val before = sides[i]
                val after = sides[(i + 1) % sides.size]
                if (!straight(before) || !straight(after)) return@mapNotNull null
                val ax = before.end.x - before.start.x
                val ay = before.end.y - before.start.y
                val bx = after.end.x - after.start.x
                val by = after.end.y - after.start.y
                val long = hypot(ax, ay) * hypot(bx, by)
                val runsOn = long > 0 && ax * bx + ay * by > 0 && abs(ax * by - ay * bx) / long < ONE_LINE
                if (runsOn) before.end.let { Point(it.x.toInt(), it.y.toInt()) } else null
            }
        }

    private fun straight(side: CurveSegment): Boolean =
        when (side) {
            is CurveSegment.Line -> true
            is CurveSegment.Cubic -> side.isEffectivelyStraight()
            is CurveSegment.Quadratic -> false
        }

    private val SAT_ON = setOf(MetricKind.BASELINE, MetricKind.X_HEIGHT, MetricKind.CAP_HEIGHT)

    private const val MOST_POINTS = 600

    /** The sine of the turn below which two sides are one line: half a degree, the turn Check calls "semi-vertical". */
    private const val ONE_LINE = 0.0087
}
