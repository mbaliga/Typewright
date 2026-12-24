// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.geometry

import kotlin.math.roundToInt

/**
 * One part of a glyph that is built from other glyphs, as É is from E and an acute: which glyph it places ([base]) and where. The six
 * numbers are UFO 3's `<component>` attributes under the same names: `x' = xScale·x + yxScale·y + xOffset` and
 * `y' = xyScale·x + yScale·y + yOffset`. The defaults place the glyph as it is.
 */
data class GlyphComponent(
    val base: String,
    val xScale: Double = 1.0,
    val xyScale: Double = 0.0,
    val yxScale: Double = 0.0,
    val yScale: Double = 1.0,
    val xOffset: Double = 0.0,
    val yOffset: Double = 0.0,
) {
    constructor(base: String, xOffset: Int, yOffset: Int) : this(base, xOffset = xOffset.toDouble(), yOffset = yOffset.toDouble())

    /** Whether the glyph is only moved, not scaled, turned or slanted. */
    val movesOnly: Boolean get() = xScale == 1.0 && xyScale == 0.0 && yxScale == 0.0 && yScale == 1.0

    /** [point] of the base where this part puts it, rounded to whole units. */
    fun place(point: Point): Point =
        Point(
            (xScale * point.x + yxScale * point.y + xOffset).roundToInt(),
            (xyScale * point.x + yScale * point.y + yOffset).roundToInt(),
        )

    /** [contour] of the base where this part puts it. */
    fun place(contour: Contour): Contour = contour.copy(points = contour.points.map { it.copy(point = place(it.point)) })

    /** This part moved by ([dx], [dy]). */
    fun moved(
        dx: Int,
        dy: Int,
    ): GlyphComponent = if (dx == 0 && dy == 0) this else copy(xOffset = xOffset + dx, yOffset = yOffset + dy)
}

/** The outline [components] draw, in their order, from the drawings [glyph] answers; null when one of them names a glyph there is not. */
fun placedContours(
    components: List<GlyphComponent>,
    glyph: (String) -> Glyph?,
): List<Contour>? {
    val contours = ArrayList<Contour>()
    for (component in components) {
        val base = glyph(component.base) ?: return null
        base.contours.mapTo(contours, component::place)
    }
    return contours
}

/** This glyph as a drawing of its own: the same outline, no longer built from other glyphs. */
fun Glyph.flattened(): Glyph = if (components.isEmpty()) this else copy(components = emptyList())
