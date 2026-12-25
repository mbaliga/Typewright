// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A cubic fitted through points, and how far the furthest of them is from it, in font units. */
class TangentFit(
    val curve: CurveSegment.Cubic,
    val error: Double,
)

/**
 * The cubic from the first of [points] to the last, leaving in the direction [leaving] and arriving in the direction [arriving] (unit
 * vectors, both the way of travel), that passes closest to the ones between: only the lengths of its two handles are fitted, so what is
 * smooth where two such curves meet stays smooth. Least squares, with each point's place on the curve found again a few times.
 */
fun fitCubicWithTangents(
    points: List<Vec2>,
    leaving: Vec2,
    arriving: Vec2,
): TangentFit {
    require(points.size >= 2) { "a curve needs two points" }
    val a = points.first()
    val b = points.last()
    val travelled = points.zipWithNext { p, q -> (q - p).length() }.runningFold(0.0, Double::plus)
    val whole = max(travelled.last(), TINY)
    val places = travelled.map { it / whole }.toMutableList()
    var best = CurveSegment.Cubic(a, a + leaving * (whole / 3), b - arriving * (whole / 3), b)
    repeat(ROUNDS) {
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
        best = CurveSegment.Cubic(a, a + leaving * first, b - arriving * second, b)
        for (i in 1 until points.size - 1) {
            val off = best.pointAt(places[i]) - points[i]
            val along = best.pointAt(min(1.0, places[i] + STEP)) - best.pointAt(max(0.0, places[i] - STEP))
            val speed = along.dot(along)
            if (speed > TINY) places[i] = (places[i] - 2 * STEP * off.dot(along) / speed).coerceIn(places[i - 1], 1.0)
        }
    }
    return TangentFit(best, points.zip(places).maxOf { (point, t) -> (best.pointAt(t) - point).length() })
}

private const val ROUNDS = 12
private const val STEP = 1e-4
private const val TINY = 1e-9
