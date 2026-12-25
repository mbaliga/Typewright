// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.CurveSegment
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.reverse
import com.asoc.candlepunch.core.geometry.segmentLayout
import com.asoc.candlepunch.core.geometry.withSegmentsLike
import com.asoc.candlepunch.engine.construct.boundingBox
import com.asoc.candlepunch.project.PointRef
import kotlin.math.floor

/** What Copy took from a glyph, and Paste puts into this one or another. */
sealed interface CopiedOutline {
    /** Whole contours, which are pasted where they stood. */
    data class Contours(
        val contours: List<Contour>,
    ) : CopiedOutline

    /** Curves between nodes, first to last, whose shape is pasted onto as many curves of another letter. */
    data class Curves(
        val curves: List<CurveSegment.Cubic>,
    ) : CopiedOutline
}

/**
 * What was copied last, for every letter of every project open in this app: h's shoulder is copied in h and pasted in n. It holds outlines
 * only, stays in the app and is empty when the app starts.
 */
class DrawClipboard {
    var held: CopiedOutline? = null

    companion object {
        val shared = DrawClipboard()
    }
}

/** Which way a contour is flipped or turned. */
enum class Reshape(
    val id: String,
    val label: String,
    val flips: Boolean,
) {
    ACROSS("flip-across", "Flip left to right", true),
    OVER("flip-over", "Flip top to bottom", true),
    QUARTER("turn-quarter", "Turn a quarter", false),
    HALF("turn-half", "Turn half way round", false),
}

/** Copy, paste, flip and turn, worked out on a glyph with nothing changed. */
internal object OutlineReuse {
    /** The curves [selection] names: the segment picked, or every segment both of whose ends are selected in the one contour touched. */
    fun curvesOf(
        glyph: Glyph,
        selection: DrawSelection,
    ): Pair<Int, List<Int>>? {
        selection.segment?.let { return it.contour to listOf(it.segment) }
        val nodes = selection.nodes(glyph)
        val contour = nodes.map { it.contour }.distinct().singleOrNull() ?: return null
        val picked = nodes.map { it.point }.toSet()
        val layout = glyph.contours[contour].segmentLayout()
        val which = layout.indices.filter { layout[it].startPoint in picked && layout[it].endPoint in picked }
        if (which.isEmpty() || which.size == layout.size) return null
        // First to last along the contour, also when the run goes over its start.
        val first = which.firstOrNull { it > 0 && it - 1 !in which } ?: which.first()
        return contour to which.sortedBy { (it - first + layout.size) % layout.size }
    }

    /** What Copy would take for [selection]: the curves it names, else the whole contours it touches, else the whole outline. */
    fun copied(
        glyph: Glyph,
        selection: DrawSelection,
    ): CopiedOutline? {
        curvesOf(glyph, selection)?.let { (contour, which) ->
            val layout = glyph.contours[contour].segmentLayout()
            val curves = which.mapNotNull { layout[it].segment as? CurveSegment.Cubic }
            if (curves.size == which.size) return CopiedOutline.Curves(curves)
        }
        val contours = targets(glyph, selection).map { glyph.contours[it] }
        return if (contours.isEmpty()) null else CopiedOutline.Contours(contours)
    }

    /** What pasting [held] would do in [glyph]. */
    fun paste(
        glyph: Glyph,
        selection: DrawSelection,
        held: CopiedOutline?,
        format: CurveFormat,
    ): EditPlan =
        when (held) {
            null -> {
                EditPlan.Blocked("Nothing is copied yet.")
            }

            is CopiedOutline.Contours -> {
                if (held.contours.any { it.format != format }) {
                    EditPlan.Blocked(
                        "What was copied has another kind of curve than this font. Home can turn a font's curves over in one step.",
                    )
                } else {
                    val contours = glyph.contours + held.contours
                    EditPlan.Change("Paste", contours, whole(contours, glyph.contours.size until contours.size))
                }
            }

            is CopiedOutline.Curves -> {
                shapeLike(glyph, selection, held)
            }
        }

    private fun shapeLike(
        glyph: Glyph,
        selection: DrawSelection,
        held: CopiedOutline.Curves,
    ): EditPlan {
        val n = held.curves.size
        val (contour, which) = curvesOf(glyph, selection) ?: return EditPlan.Blocked(selectAsMany(n))
        if (which.size != n) return EditPlan.Blocked(selectAsMany(n))
        val shaped =
            glyph.contours[contour].withSegmentsLike(which, held.curves)
                ?: return EditPlan.Blocked("This font has TrueType curves. Home can turn them all into ones to draw with in one step.")
        return EditPlan.Change(
            "Shape like the copied curve",
            glyph.contours.mapIndexed { i, c -> if (i == contour) shaped else c },
            selection,
            "The nodes stay, and the curve between them has the copied shape.",
        )
    }

    private fun selectAsMany(n: Int): String =
        if (n == 1) "Select the curve that should take the copied shape." else "Select $n curves in a row to take the copied shape."

    /** The contours [selection] touches, or all of them when it touches none, taken out of [glyph]. */
    fun cut(
        glyph: Glyph,
        selection: DrawSelection,
    ): EditPlan {
        if (glyph.contours.isEmpty()) return EditPlan.Blocked("There is no contour to cut.")
        val which = targets(glyph, selection)
        return EditPlan.Change("Cut", glyph.contours.filterIndexed { i, _ -> i !in which }, DrawSelection.EMPTY)
    }

    /** The contours [selection] touches, or all of them, once more: up and to the right by enough to be seen and taken hold of. */
    fun duplicate(
        glyph: Glyph,
        selection: DrawSelection,
    ): EditPlan {
        if (glyph.contours.isEmpty()) return EditPlan.Blocked("There is no contour to duplicate.")
        val again =
            targets(glyph, selection).map { which ->
                val contour = glyph.contours[which]
                contour.copy(points = contour.points.map { it.copy(point = Point(it.point.x + BESIDE, it.point.y + BESIDE)) })
            }
        val contours = glyph.contours + again
        return EditPlan.Change("Duplicate", contours, whole(contours, glyph.contours.size until contours.size))
    }

    /** How far a duplicate stands from what it was made of, in font units. */
    private const val BESIDE = 40

    /**
     * The contours [selection] touches (all of them when it touches none) flipped or turned about the middle of the box they fill, in whole
     * units, so that nothing is bent by rounding. A flipped contour is wound the way it was before.
     */
    fun reshape(
        glyph: Glyph,
        selection: DrawSelection,
        how: Reshape,
    ): EditPlan {
        val which = targets(glyph, selection)
        if (which.isEmpty()) return EditPlan.Blocked("There is no contour to turn.")
        val box = which.map { glyph.contours[it] }.boundingBox()
        val twiceX = floor(box.minX + box.maxX + 0.5).toInt()
        val twiceY = floor(box.minY + box.maxY + 0.5).toInt()

        fun moved(p: Point): Point =
            when (how) {
                Reshape.ACROSS -> Point(twiceX - p.x, p.y)
                Reshape.OVER -> Point(p.x, twiceY - p.y)
                Reshape.QUARTER -> Point((twiceX + twiceY).floorDiv(2) - p.y, p.x + (twiceY - twiceX).floorDiv(2))
                Reshape.HALF -> Point(twiceX - p.x, twiceY - p.y)
            }
        val contours =
            glyph.contours.mapIndexed { i, contour ->
                if (i !in which) {
                    contour
                } else {
                    val turned = contour.copy(points = contour.points.map { it.copy(point = moved(it.point)) })
                    if (how.flips) turned.reverse() else turned
                }
            }
        return EditPlan.Change(how.label, contours, whole(contours, which))
    }

    /** The contours a contour-wide edit is for: those [selection] touches, else all of them. */
    fun targets(
        glyph: Glyph,
        selection: DrawSelection,
    ): List<Int> =
        selection.contours
            .filter { it in glyph.contours.indices }
            .ifEmpty { glyph.contours.indices.toList() }
            .sorted()

    private fun whole(
        contours: List<Contour>,
        which: Iterable<Int>,
    ): DrawSelection = DrawSelection(which.flatMap { c -> contours[c].points.indices.map { PointRef(c, it) } }.toSet())
}
