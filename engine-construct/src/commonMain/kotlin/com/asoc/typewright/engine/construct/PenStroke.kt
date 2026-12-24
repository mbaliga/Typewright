// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.engine.construct

import com.asoc.typewright.core.geometry.Contour
import com.asoc.typewright.core.geometry.CurveSegment
import com.asoc.typewright.core.geometry.Direction
import com.asoc.typewright.core.geometry.Vec2
import com.asoc.typewright.core.geometry.direction
import com.asoc.typewright.core.geometry.pointAt
import com.asoc.typewright.core.geometry.reverse
import com.asoc.typewright.core.geometry.signedArea
import com.asoc.typewright.core.geometry.smoothHolds
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

/** How the pen's line is cut where it ends. */
enum class PenEnd(
    val label: String,
) {
    /** Straight across the line. */
    SQUARE("square"),

    /** Level with the baseline, whatever way the line runs. */
    LEVEL("level"),

    /** Upright, whatever way the line runs. */
    UPRIGHT("upright"),

    /** A half circle past the end. */
    ROUND("round"),
}

/** A pen of one width: how wide, what its corners do and how each end is cut. */
data class PenStyle(
    val width: Double,
    val join: LineJoin = LineJoin.MITER,
    val start: PenEnd = PenEnd.SQUARE,
    val end: PenEnd = PenEnd.SQUARE,
    val miterLimit: Double = DEFAULT_MITER_LIMIT,
)

/**
 * The outline of a pen of one width drawn along [centreline]: straight lines and curves, one after the other, each beginning where the
 * last one ended. [closed] joins the end to the beginning and gives a ring, outer and inner.
 *
 * The outline costs what the line costs: each side of a curve is one curve ([OFFSET_TOLERANCE] units at most from the true one, split in
 * two only where one cannot follow it), and a node sits only where the centreline has one, at a corner or at an end. Outside a corner the
 * two sides run on until they meet; inside it they are cut where they cross. Refused, with the reason, when the width folds the line over
 * itself, and when the line crosses itself.
 */
fun strokePen(
    centreline: List<CurveSegment>,
    style: PenStyle,
    closed: Boolean = false,
): StrokeResult {
    strokeWidthProblem(style.width)?.let { return StrokeResult.Refused(it) }
    val line = centreline.map { it.asSpan() }.filter { it.length() > SHORTEST }
    if (line.isEmpty()) return StrokeResult.Refused("A centreline needs two different points.")
    val half = style.width / 2.0
    val back = line.asReversed().map { it.reversed() }
    val right = side(line, half, style, closed) ?: return StrokeResult.Refused(tooWide(style.width))
    val left = side(back, half, style, closed) ?: return StrokeResult.Refused(tooWide(style.width))
    if (closed) return ring(right, left, style.width)
    cut(right, atEnd = true, line.last().end, line.last().arriving(), half, style.end)
    cut(left, atEnd = false, line.last().end, back.first().leaving(), half, style.end)
    cut(left, atEnd = true, line.first().start, back.last().arriving(), half, style.start)
    cut(right, atEnd = false, line.first().start, line.first().leaving(), half, style.start)
    val corners = ArrayList<Corner>()
    addTo(corners, right)
    if (style.end == PenEnd.ROUND) roundJoin(corners, line.last().end, line.last().arriving(), line.last().arriving().rightNormal(), PI, half)
    addTo(corners, left)
    if (style.start == PenEnd.ROUND) roundJoin(corners, line.first().start, back.last().arriving(), back.last().arriving().rightNormal(), PI, half)
    val outline = contourOf(corners).withSmoothWhereItHolds()
    if (outline.selfCrosses(CROSSING_TOLERANCE)) {
        val spine = line.flatMap { span -> (0 until FINE).map { span.at(it.toDouble() / FINE) } } + line.last().end
        return StrokeResult.Refused(if (polylineCrossesItself(spine)) FOLDS else tooWide(style.width))
    }
    return StrokeResult.Done(listOf(if (outline.direction() == Direction.CLOCKWISE) outline.reverse() else outline))
}

private fun ring(
    right: MutableList<Span>,
    left: MutableList<Span>,
    width: Double,
): StrokeResult {
    val rings = listOf(right, left).map { spans -> contourOf(ArrayList<Corner>().also { addTo(it, spans) }).withSmoothWhereItHolds() }
    if (rings.any { it.selfCrosses(CROSSING_TOLERANCE) }) return StrokeResult.Refused(tooWide(width))
    val (inner, outer) = rings.sortedBy { abs(it.signedArea()) }
    if (outer.direction() == inner.direction()) return StrokeResult.Refused(tooWide(width))
    return StrokeResult.Done(if (outer.direction() == Direction.CLOCKWISE) listOf(outer.reverse(), inner.reverse()) else listOf(outer, inner))
}

// ---- one piece of a side -----------------------------------------------------------------------

/** A straight or curved piece between two points; [c1] is null for a straight one. */
private class Span(
    val start: Vec2,
    val c1: Vec2?,
    val c2: Vec2?,
    val end: Vec2,
) {
    private val straight get() = c1 == null || c2 == null

    fun at(t: Double): Vec2 = if (straight) start + (end - start) * t else CurveSegment.Cubic(start, c1!!, c2!!, end).pointAt(t)

    /** The direction of travel at the start. */
    fun leaving(): Vec2 = listOfNotNull(c1, c2, end).map { it - start }.first { it.length() > TINY }.unit()

    /** The direction of travel at the end. */
    fun arriving(): Vec2 = listOfNotNull(c2, c1, start).map { end - it }.first { it.length() > TINY }.unit()

    fun directionAt(t: Double): Vec2 {
        if (straight) return (end - start).unit()
        if (t <= 0.0) return leaving()
        if (t >= 1.0) return arriving()
        val u = 1.0 - t
        val d = (c1!! - start) * (u * u) + (c2!! - c1) * (2.0 * u * t) + (end - c2) * (t * t)
        return if (d.length() > TINY) d.unit() else (at(min(1.0, t + STEP)) - at(max(0.0, t - STEP))).unit()
    }

    fun length(): Double = (0 until ROUGH).sumOf { (at((it + 1.0) / ROUGH) - at(it.toDouble() / ROUGH)).length() }

    fun reversed(): Span = Span(end, c2, c1, start)

    /** The part of this from [from] to [to]. */
    fun part(
        from: Double,
        to: Double,
    ): Span {
        if (straight) return Span(at(from), null, null, at(to))
        val whole = CurveSegment.Cubic(start, c1!!, c2!!, end)
        val head = if (to >= 1.0) whole else whole.subdivide(to).first
        val tail = if (from <= 0.0) head else head.subdivide(from / to).second
        return Span(tail.start, tail.control1, tail.control2, tail.end)
    }

    fun isStraight(): Boolean = straight
}

private fun CurveSegment.asSpan(): Span =
    when (this) {
        is CurveSegment.Line -> {
            Span(start, null, null, end)
        }

        is CurveSegment.Quadratic -> {
            Span(start, start + (control - start) * TWO_THIRDS, end + (control - end) * TWO_THIRDS, end)
        }

        is CurveSegment.Cubic -> {
            val chord = end - start
            val off = listOf(control1, control2).maxOf { abs(chord.cross(it - start)) / max(chord.length(), TINY) }
            if (off < SHORTEST && chord.length() > TINY) Span(start, null, null, end) else Span(start, control1, control2, end)
        }
    }

private fun addTo(
    corners: MutableList<Corner>,
    spans: List<Span>,
) {
    for ((i, span) in spans.withIndex()) {
        val previous = spans.getOrNull(i - 1)
        if (previous == null || (previous.end - span.start).length() > TINY) corners += Corner(previous?.end ?: span.start)
        if (previous != null && (previous.end - span.start).length() > TINY) corners += Corner(span.start)
        corners.last().out = if (span.isStraight()) null else span.c1!! to span.c2!!
        corners += Corner(span.end)
    }
}

// ---- a side ------------------------------------------------------------------------------------

/** The outline [half] to the right of [line], joined at every corner; null when the width folds a curve over itself. */
private fun side(
    line: List<Span>,
    half: Double,
    style: PenStyle,
    closed: Boolean,
): MutableList<Span>? {
    val pieces = line.map { offset(it, half) ?: return null }.toMutableList()
    val joints = if (closed) line.indices else 0 until line.size - 1
    val out = ArrayList<Span>()
    val joins = HashMap<Int, List<Span>>()
    for (i in joints) {
        val j = (i + 1) % line.size
        val before = line[i].arriving()
        val after = line[j].leaving()
        if (i == j || abs(atan2(before.cross(after), before.dot(after))) < STRAIGHT_ON) {
            // Smooth: the two pieces meet, up to rounding.
            val meet = (pieces[i].last().end + pieces[j].first().start) * HALF
            pieces[i] = pieces[i].endingAt(meet)
            pieces[j] = pieces[j].startingAt(meet)
        } else if (before.cross(after) > 0) {
            joins[i] = outside(pieces, i, j, line[i].end, before, after, half, style)
        } else if (!inside(pieces, i, j)) {
            return null
        }
    }
    for (i in line.indices) {
        out += pieces[i]
        out += joins[i].orEmpty()
    }
    return out
}

private fun List<Span>.endingAt(point: Vec2): List<Span> = dropLast(1) + last().let { Span(it.start, it.c1, it.c2, point) }

private fun List<Span>.startingAt(point: Vec2): List<Span> = listOf(first().let { Span(point, it.c1, it.c2, it.end) }) + drop(1)

/** Joins pieces [i] and [j] on the outside of a corner: straight pieces are drawn on to where they meet, and a curve gets a short straight run to it. */
private fun outside(
    pieces: MutableList<List<Span>>,
    i: Int,
    j: Int,
    corner: Vec2,
    before: Vec2,
    after: Vec2,
    half: Double,
    style: PenStyle,
): List<Span> {
    val from = pieces[i].last().end
    val to = pieces[j].first().start
    val meet = crossing(from, before, to, after)
    val within = meet != null && (meet - corner).length() <= style.miterLimit * half
    if (style.join == LineJoin.ROUND) {
        val arc = mutableListOf<Corner>()
        roundJoin(arc, corner, before, before.rightNormal(), atan2(before.cross(after), before.dot(after)), half)
        return arc.zipWithNext { a, b -> Span(a.at, a.out!!.first, a.out!!.second, b.at) }
    }
    if (style.join == LineJoin.BEVEL || !within) return listOf(Span(from, null, null, to))
    val leads = ArrayList<Span>()
    if (pieces[i].last().isStraight()) pieces[i] = pieces[i].endingAt(meet!!) else leads += Span(from, null, null, meet!!)
    if (pieces[j].first().isStraight()) pieces[j] = pieces[j].startingAt(meet) else leads += Span(meet, null, null, to)
    return leads
}

/** Cuts pieces [i] and [j] where they cross on the inside of a corner; false when they never do, because the corner is tighter than the pen. */
private fun inside(
    pieces: MutableList<List<Span>>,
    i: Int,
    j: Int,
): Boolean {
    val a = pieces[i]
    val b = pieces[j]
    // The crossing nearest the corner: from the end of one piece and the start of the other.
    for (reach in 0 until a.size + b.size - 1) {
        for (back in 0..reach) {
            val x = a.getOrNull(a.size - 1 - back) ?: continue
            val y = b.getOrNull(reach - back) ?: continue
            val (s, t) = meeting(x, y) ?: continue
            pieces[i] = a.dropLast(back + 1) + x.part(0.0, s)
            pieces[j] = listOf(y.part(t, 1.0)) + b.drop(reach - back + 1)
            // Both are cut at the same point, not at two that differ by a rounding.
            val point = pieces[i].last().end
            pieces[j] = pieces[j].startingAt(point)
            return true
        }
    }
    return false
}

/** Where [a] and [b] cross, as a place on each, latest on [a]; found on fine chords and then closed in on. */
private fun meeting(
    a: Span,
    b: Span,
): Pair<Double, Double>? {
    val stepsA = if (a.isStraight()) 1 else FINE
    val stepsB = if (b.isStraight()) 1 else FINE
    for (i in stepsA - 1 downTo 0) {
        val a0 = i.toDouble() / stepsA
        val a1 = (i + 1.0) / stepsA
        for (k in 0 until stepsB) {
            var (s0, s1) = a0 to a1
            var (t0, t1) = k.toDouble() / stepsB to (k + 1.0) / stepsB
            var hit = chordMeeting(a.at(s0), a.at(s1), b.at(t0), b.at(t1)) ?: continue
            repeat(REFINE) {
                val s = s0 + (s1 - s0) * hit.first
                val t = t0 + (t1 - t0) * hit.second
                val ds = (s1 - s0) / FINE
                val dt = (t1 - t0) / FINE
                val next = chordMeeting(a.at(max(0.0, s - ds)), a.at(min(1.0, s + ds)), b.at(max(0.0, t - dt)), b.at(min(1.0, t + dt)))
                if (next != null) {
                    s0 = max(0.0, s - ds)
                    s1 = min(1.0, s + ds)
                    t0 = max(0.0, t - dt)
                    t1 = min(1.0, t + dt)
                    hit = next
                }
            }
            return s0 + (s1 - s0) * hit.first to t0 + (t1 - t0) * hit.second
        }
    }
    return null
}

private fun chordMeeting(
    a0: Vec2,
    a1: Vec2,
    b0: Vec2,
    b1: Vec2,
): Pair<Double, Double>? {
    val d = a1 - a0
    val e = b1 - b0
    val across = d.cross(e)
    if (abs(across) < TINY) return null
    val s = (b0 - a0).cross(e) / across
    val t = (b0 - a0).cross(d) / across
    return if (s in -TINY..1.0 + TINY && t in -TINY..1.0 + TINY) s.coerceIn(0.0, 1.0) to t.coerceIn(0.0, 1.0) else null
}

/** Where the line through [p] along [u] meets the one through [q] along [v]. */
private fun crossing(
    p: Vec2,
    u: Vec2,
    q: Vec2,
    v: Vec2,
): Vec2? {
    val across = u.cross(v)
    return if (abs(across) < PARALLEL) null else p + u * ((q - p).cross(v) / across)
}

// ---- the ends ----------------------------------------------------------------------------------

/**
 * Cuts one side at an end of the pen's line. A level or upright cut goes through the centre of the end: the side that reaches past it is
 * cut there, and the other runs straight on to it. A cut that would run nearly along the line is made square instead.
 */
private fun cut(
    side: MutableList<Span>,
    atEnd: Boolean,
    centre: Vec2,
    direction: Vec2,
    half: Double,
    end: PenEnd,
) {
    if (end == PenEnd.SQUARE || end == PenEnd.ROUND) return
    val along = if (end == PenEnd.LEVEL) Vec2(1.0, 0.0) else Vec2(0.0, 1.0)
    if (abs(direction.cross(along)) < SHALLOWEST_CUT) return
    val span = if (atEnd) side.last() else side.first()
    val tip = if (atEnd) span.end else span.start
    val target = crossing(tip, direction, centre, along) ?: return
    if (span.isStraight()) {
        if (atEnd) side[side.size - 1] = Span(span.start, null, null, target) else side[0] = Span(target, null, null, span.end)
        return
    }
    val outward = if (atEnd) direction else direction * -1.0
    if ((target - tip).dot(outward) > SHORTEST) {
        if (atEnd) side += Span(tip, null, null, target) else side.add(0, Span(target, null, null, tip))
        return
    }
    val reach = half * CUT_REACH
    val (s, _) = meeting(if (atEnd) span else span.reversed(), Span(centre - along * reach, null, null, centre + along * reach)) ?: return
    if (atEnd) side[side.size - 1] = span.part(0.0, s) else side[0] = span.reversed().part(0.0, s).reversed()
}

// ---- the curve beside a curve --------------------------------------------------------------------

/** The curve [distance] to the right of [span], as few pieces as follow it; null where the pen is wider than the curve is round. */
private fun offset(
    span: Span,
    distance: Double,
): List<Span>? {
    if (span.isStraight()) {
        val shift = (span.end - span.start).unit().rightNormal() * distance
        return listOf(Span(span.start + shift, null, null, span.end + shift))
    }
    val points = (0..FINE).map { i -> (i.toDouble() / FINE).let { t -> span.at(t) + span.directionAt(t).rightNormal() * distance } }
    for (i in 0 until FINE) {
        val step = points[i + 1] - points[i]
        if (step.length() > TINY && step.dot(span.directionAt((i + HALF) / FINE)) < 0) return null
    }
    val (fitted, error) = fit(points, span.leaving(), span.arriving())
    if (error <= OFFSET_TOLERANCE || span.length() < distance * SHORT_SPLIT) return listOf(fitted)
    val first = offset(span.part(0.0, HALF), distance) ?: return null
    val second = offset(span.part(HALF, 1.0), distance) ?: return null
    return first + second
}

/** The cubic through the ends of [points] with the given directions there that passes closest to the rest, and how far off it is at worst. */
private fun fit(
    points: List<Vec2>,
    leaving: Vec2,
    arriving: Vec2,
): Pair<Span, Double> {
    val a = points.first()
    val b = points.last()
    val travelled = points.zipWithNext { p, q -> (q - p).length() }.runningFold(0.0, Double::plus)
    val places = travelled.map { it / travelled.last() }.toMutableList()
    var best = Span(a, a + leaving * (travelled.last() / 3), b - arriving * (travelled.last() / 3), b)
    repeat(FIT_ROUNDS) {
        var m11 = 0.0
        var m12 = 0.0
        var m22 = 0.0
        var r1 = 0.0
        var r2 = 0.0
        for ((point, t) in points.zip(places)) {
            val u = 1.0 - t
            val b1 = 3 * u * u * t
            val b2 = 3 * u * t * t
            val rest = point - a * (u * u * u + b1) - b * (b2 + t * t * t)
            m11 += b1 * b1
            m12 -= b1 * b2 * leaving.dot(arriving)
            m22 += b2 * b2
            r1 += b1 * leaving.dot(rest)
            r2 -= b2 * arriving.dot(rest)
        }
        val determinant = m11 * m22 - m12 * m12
        if (abs(determinant) < TINY) return@repeat
        val first = (r1 * m22 - r2 * m12) / determinant
        val second = (r2 * m11 - r1 * m12) / determinant
        if (first <= 0 || second <= 0) return@repeat
        best = Span(a, a + leaving * first, b - arriving * second, b)
        for (i in 1 until points.size - 1) {
            val off = best.at(places[i]) - points[i]
            val along = best.at(min(1.0, places[i] + STEP)) - best.at(max(0.0, places[i] - STEP))
            val speed = along.dot(along)
            if (speed > TINY) places[i] = (places[i] - 2 * STEP * off.dot(along) / speed).coerceIn(places[i - 1], 1.0)
        }
    }
    return best to points.zip(places).maxOf { (point, t) -> (best.at(t) - point).length() }
}

/** Every node whose two handles, or handle and side, are in line is smooth: the pen ran through it without turning. */
private fun Contour.withSmoothWhereItHolds(): Contour {
    val all = copy(points = points.map { if (it.onCurve) it.copy(smooth = true) else it })
    return copy(
        points =
            points.mapIndexed { i, point ->
                val curved =
                    point.onCurve &&
                        (points[(i + 1) % points.size].point != point.point || points[(i - 1 + points.size) % points.size].point != point.point)
                if (curved && all.smoothHolds(i)) point.copy(smooth = true) else point
            },
    )
}

/** Our heuristics, in font units where a length: how far a side may be from the true one, and what counts as no length at all. */
private const val OFFSET_TOLERANCE = 0.75
private const val SHORTEST = 0.5
private const val CROSSING_TOLERANCE = 0.5
private const val TINY = 1e-9
private const val PARALLEL = 1e-6
private const val STRAIGHT_ON = 0.02
private const val SHALLOWEST_CUT = 0.2
private const val CUT_REACH = 20.0
private const val SHORT_SPLIT = 0.25
private const val HALF = 0.5
private const val TWO_THIRDS = 2.0 / 3.0
private const val STEP = 1e-4
private const val FINE = 48
private const val ROUGH = 12
private const val REFINE = 4
private const val FIT_ROUNDS = 12
private const val FOLDS = "The line crosses itself, so its stroke would overlap itself. Draw it as separate strokes and join them with a union."
