// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.PenPath
import com.asoc.candlepunch.core.geometry.outlineBounds
import com.asoc.candlepunch.core.geometry.pointAt
import com.asoc.candlepunch.core.geometry.segments
import com.asoc.candlepunch.engine.construct.LineJoin
import com.asoc.candlepunch.engine.construct.PenEnd
import kotlin.math.floor

/**
 * The Stroke tool's pen as the person left it, kept for the whole font and not for one glyph: a font drawn with one pen has one width.
 * It starts at [stem], the font's own, and where there is none to measure at [UNMEASURED], which is our own estimate.
 */
@Stable
class PenHabit(
    private val stem: Double? = null,
    /** The slopes the font's own slanted sides keep to, in degrees from level: what the pen's lines are held to beside level and upright. */
    val slopes: List<Double> = emptyList(),
) {
    var width: Double by mutableStateOf(stem ?: UNMEASURED)
    var join: LineJoin by mutableStateOf(LineJoin.MITER)
    var start: PenEnd by mutableStateOf(PenEnd.SQUARE)
    var end: PenEnd by mutableStateOf(PenEnd.SQUARE)

    /** The paths that were begun and not closed, by glyph: another tool or another letter was wanted in between. */
    internal val begunPaths = HashMap<String, PenPath>()
    internal val begunStrokes = HashMap<String, PenPath>()

    /** True while [width] is still the stem that was measured. */
    val isMeasured: Boolean get() = stem != null && width == stem

    companion object {
        const val UNMEASURED = 60.0
    }
}

/**
 * How wide this font's upright strokes are: across the middle of its l, or of the first of the other plain stems it has drawn. Null when
 * none is drawn yet.
 */
fun measuredStem(glyphs: List<Glyph>): Double? {
    val byName = glyphs.associateBy { it.name }
    return PLAIN_STEMS.firstNotNullOfOrNull { name -> byName[name]?.let(::firstRunAcross) }
}

/** The width of the first filled run on the level line through the middle of [glyph]; null for an empty one. */
private fun firstRunAcross(glyph: Glyph): Double? {
    val bounds = glyph.outlineBounds() ?: return null
    // Off a whole unit, so that the line never runs along a level side or through a node.
    val y = floor((bounds.yMin + bounds.yMax) / 2.0) + OFF_UNIT
    val crossings = ArrayList<Double>()
    for (segment in glyph.contours.flatMap { it.segments() }) {
        var before = segment.pointAt(0.0)
        for (i in 1..STEPS) {
            val after = segment.pointAt(i.toDouble() / STEPS)
            if ((before.y < y) != (after.y < y)) crossings += before.x + (after.x - before.x) * (y - before.y) / (after.y - before.y)
            before = after
        }
    }
    crossings.sort()
    if (crossings.size < 2) return null
    return floor(crossings[1] - crossings[0] + ROUND_UP).takeIf { it >= 2.0 }
}

private val PLAIN_STEMS = listOf("l", "I", "H", "h", "n", "i")
private const val STEPS = 24
private const val OFF_UNIT = 0.37
private const val ROUND_UP = 0.5
