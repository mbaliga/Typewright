// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.weights

import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import kotlin.math.roundToInt

/**
 * The letter [share] of the way from [first] (0) to [second] (1), every point on the straight line between its two drawings, as a variable
 * font draws it; past either end it carries on in the same direction. Null when the two do not match ([matchProblems]). Anchors in only one
 * drawing are left out; guidelines, name and Unicode are [first]'s.
 */
fun blended(
    first: Glyph,
    second: Glyph,
    share: Double,
): Glyph? {
    if (first === second) return first
    if (first.contours.size != second.contours.size) return null
    val contours =
        first.contours.zip(second.contours).map { (a, b) ->
            if (!a.sameStructure(b)) return null
            a.copy(
                points =
                    a.points.zip(b.points).map { (p, q) ->
                        p.copy(point = between(p.point, q.point, share), smooth = p.smooth && q.smooth)
                    },
            )
        }
    val anchors = second.anchors.associateBy { it.name }
    return first.copy(
        advanceWidth = between(first.advanceWidth, second.advanceWidth, share),
        contours = contours,
        anchors = first.anchors.mapNotNull { a -> anchors[a.name]?.let { a.copy(point = between(a.point, it.point, share)) } },
        components = blendedParts(first.components, second.components, share),
    )
}

/** The parts of a built glyph, moved between where the two weights put them; empty (a drawing of its own) when the two are built differently. */
private fun blendedParts(
    first: List<GlyphComponent>,
    second: List<GlyphComponent>,
    share: Double,
): List<GlyphComponent> {
    if (first.map { it.base } != second.map { it.base }) return emptyList()
    return first.zip(second).map { (a, b) ->
        GlyphComponent(
            a.base,
            between(a.xScale, b.xScale, share),
            between(a.xyScale, b.xyScale, share),
            between(a.yxScale, b.yxScale, share),
            between(a.yScale, b.yScale, share),
            between(a.xOffset, b.xOffset, share),
            between(a.yOffset, b.yOffset, share),
        )
    }
}

/** The number [share] of the way from [a] to [b]. */
fun between(
    a: Double,
    b: Double,
    share: Double,
): Double = a + (b - a) * share

/** The whole number nearest to [share] of the way from [a] to [b]. */
fun between(
    a: Int,
    b: Int,
    share: Double,
): Int = between(a.toDouble(), b.toDouble(), share).roundToInt()

private fun between(
    a: Point,
    b: Point,
    share: Double,
): Point = Point(between(a.x, b.x, share), between(a.y, b.y, share))
