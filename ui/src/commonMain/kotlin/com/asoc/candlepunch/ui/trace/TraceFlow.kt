// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.trace

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.Vec2
import com.asoc.candlepunch.core.geometry.withSmoothKept
import com.asoc.candlepunch.engine.trace.TraceParameters
import com.asoc.candlepunch.project.AcceptTrace
import com.asoc.candlepunch.project.AddGlyph
import com.asoc.candlepunch.project.Batch
import com.asoc.candlepunch.project.FontCommand
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.GlyphRef
import com.asoc.candlepunch.project.LockState
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.project.ProjectState
import com.asoc.candlepunch.project.ScanSpacing
import com.asoc.candlepunch.project.SetSidebearings
import com.asoc.candlepunch.project.SpaceGlyph
import com.asoc.candlepunch.scripts.sheets.PaperSize
import com.asoc.candlepunch.scripts.sheets.PrintScript
import com.asoc.candlepunch.scripts.sheets.SheetLayout
import com.asoc.candlepunch.ui.capture.TraceSource
import kotlin.math.roundToInt

/** The decisions around Trace that are not drawing: which lines a point snaps to, what Accept sends the project, and which glyph comes next. */
object TraceFlow {
    /** How many units of the font one unit of a sheet is: every sheet is drawn on an em of 1000, and a font may be on 2048 or any other. */
    fun unitsPerSheetUnit(info: UfoFontInfo): Double = (info.unitsPerEm?.takeIf { it > 0 } ?: SHEET_EM) / SHEET_EM.toDouble()

    /** [y], a height of the font's, in the units of a sheet, which is what a drawing is traced in. */
    private fun onSheet(
        y: Int,
        info: UfoFontInfo,
    ): Int = (y / unitsPerSheetUnit(info)).roundToInt()

    /** [contours], traced in the units of a sheet, in those of the font: a point on one of the font's own heights is on it exactly. */
    internal fun inFontUnits(
        contours: List<Contour>,
        info: UfoFontInfo,
    ): List<Contour> {
        val scale = unitsPerSheetUnit(info)
        if (scale == 1.0) return contours
        val heights = ownHeights(info).associateBy { onSheet(it, info) }
        return contours.map { contour ->
            contour
                .copy(
                    points =
                        contour.points.map {
                            val y = heights[it.point.y] ?: (it.point.y * scale).roundToInt()
                            it.copy(point = Point((it.point.x * scale).roundToInt(), y))
                        },
                ).withSmoothKept(contour)
        }
    }

    /** [contours] of the font's in the units of a sheet, to be shown beside a trace. */
    internal fun inSheetUnits(
        contours: List<List<Vec2>>,
        info: UfoFontInfo,
    ): List<List<Vec2>> {
        val scale = unitsPerSheetUnit(info)
        return contours.map { line -> line.map { Vec2(it.x / scale, it.y / scale) } }
    }

    private fun ownHeights(info: UfoFontInfo): List<Int> = listOfNotNull(0, info.xHeight, info.capHeight, info.ascender, info.descender)

    /**
     * The heights the Snap stage may move a point onto, in the units of a sheet: the project's own baseline, x-height, cap height, ascender
     * and descender where its font info sets them, and otherwise the guides the template was drawn against. A value the font does not set is
     * never invented.
     */
    fun metricLines(
        info: UfoFontInfo,
        script: PrintScript,
    ): List<Int> {
        val own = ownHeights(info).map { onSheet(it, info) }
        val fromTemplate =
            SheetLayout
                .of(PaperSize.A4, script)
                .guides.lines
                .map { it.y }
        return (if (info.xHeight != null || info.capHeight != null) own else fromTemplate).distinct().sorted()
    }

    /**
     * The words printed on each line of [metricLines]: the project's own names where it sets them ("X-HEIGHT 500"), and two names
     * joined where they share a height ("CAP HEIGHT 700 / ASCENDER 700"); the template's own guide names when the font sets none.
     */
    fun metricLabels(
        info: UfoFontInfo,
        script: PrintScript,
    ): Map<Int, String> {
        val own =
            listOfNotNull(
                0 to "baseline",
                info.xHeight?.let { it to "x-height" },
                info.capHeight?.let { it to "cap height" },
                info.ascender?.let { it to "ascender" },
                info.descender?.let { it to "descender" },
            )
        val labels = LinkedHashMap<Int, String>()
        if (info.xHeight != null || info.capHeight != null) {
            for ((y, name) in own) {
                val at = onSheet(y, info)
                labels[at] = (labels[at]?.let { "$it / " } ?: "") + "$name $y"
            }
        } else {
            for (line in SheetLayout.of(PaperSize.A4, script).guides.lines) labels[line.y] = line.label
        }
        return labels.mapValues { it.value.uppercase() }
    }

    /**
     * Whether [outcome] was made from exactly this [source] and these [parameters] (with the metric lines the screen currently
     * uses). A run takes time, so the outcome on screen can belong to the previous glyph or the previous settings; Accept must not
     * write that into the glyph now in hand.
     */
    fun isCurrent(
        outcome: TraceOutcome?,
        source: TraceSource?,
        parameters: TraceParameters,
    ): Boolean = outcome != null && source != null && sameDrawing(outcome.source, source) && outcome.parameters == parameters

    private fun sameDrawing(
        a: TraceSource,
        b: TraceSource,
    ): Boolean =
        a.glyphName == b.glyphName &&
            a.origin == b.origin &&
            when {
                a is TraceSource.Raster && b is TraceSource.Raster -> a.raster === b.raster && a.frame == b.frame
                a is TraceSource.Vector && b is TraceSource.Vector -> a.contours == b.contours
                else -> false
            }

    /**
     * [sources] with each drawing under the name its letter has in [master]. A sheet calls a one `one`, and a font that was opened from a file
     * may call it `uni0031`: the drawing is for that letter, and a second one for the same character would stop every build.
     */
    fun inTheFontsNames(
        sources: List<TraceSource>,
        master: Master?,
    ): List<TraceSource> {
        val glyphs = master?.ufo?.glyphs.orEmpty()
        val names = glyphs.mapTo(HashSet()) { it.name }
        return sources.map { source ->
            val code = source.codePoint
            if (code == null || source.glyphName in names) return@map source
            glyphs.firstOrNull { code in it.unicodes }?.let { source.of(it.name) } ?: source
        }
    }

    /**
     * What Accept sends the project for [source]'s glyph: the outline replaced and the glyph approved, as one history entry. A
     * glyph the font does not have yet is added first (with its code point, and the advance the trace suggests), in the same
     * entry. A Latin letter gets the sides its shape asks for, and the letters before it follow ([ScanSpacing]): its box says nothing
     * about them. The other scripts keep the room of their box, which is what their letters are drawn to fill. A glyph that already has an
     * outline with sides of its own keeps those and its advance; Space is where that is decided. A font with no space between
     * words gets one in the same entry too ([SpaceGlyph]): a sheet has no box for it, and nobody would miss it until the text ran on.
     */
    fun acceptCommand(
        font: FontState,
        master: Master,
        source: TraceSource,
        outcome: TraceOutcome,
    ): FontCommand {
        val ref = GlyphRef(master.id, source.glyphName)
        val existing = master.ufo.glyphs.firstOrNull { it.name == source.glyphName }
        val fresh = existing == null || existing.contours.isEmpty()
        val info = master.ufo.fontInfo
        val advance = (outcome.suggestedAdvance * unitsPerSheetUnit(info)).roundToInt()
        val added = Glyph(source.glyphName, advance, emptyList(), unicodes = listOfNotNull(source.codePoint))
        val boxed =
            (existing ?: added).let {
                it.copy(
                    contours = inFontUnits(outcome.contours, info),
                    advanceWidth = if (fresh) advance else it.advanceWidth,
                )
            }
        val placed = if (source.script == PrintScript.LATIN) ScanSpacing.place(master.ufo, boxed) else ScanSpacing.Placed(boxed)
        val drawn = placed.letter
        val locked = SpaceGlyph.of(master.ufo)?.let { font.locks[GlyphRef(master.id, it.name)]?.state == LockState.LOCKED } ?: false
        val accept = AcceptTrace(ref, drawn.contours, drawn.advanceWidth.takeIf { it != existing?.advanceWidth })
        val commands =
            listOfNotNull(AddGlyph(master.id, added).takeIf { existing == null }, accept) +
                placed.others.mapNotNull { other ->
                    ScanSpacing.sidesOf(other)?.let { SetSidebearings(GlyphRef(master.id, other.name), it.left, it.right) }
                } + listOfNotNull(SpaceGlyph.keepingUp(master, drawn, locked, placed.others))
        return commands.singleOrNull() ?: Batch(accept.label, commands)
    }

    /**
     * Whether [glyph] holds a drawing that was not approved: one somebody is working on by hand. A trace replaces it only when it is asked to,
     * and is not led to it as one that is still to do.
     */
    fun isWorkedOn(
        state: ProjectState,
        master: String,
        glyph: String,
    ): Boolean {
        val there = state.font.glyph(GlyphRef(master, glyph)) ?: return false
        val lock = state.font.locks[GlyphRef(master, glyph)]
        if (lock?.state == LockState.LOCKED || (there.contours.isEmpty() && there.components.isEmpty())) return false
        // Unlocked and still as it was approved: it was unlocked to be drawn anew, and nothing by hand is in it.
        return lock == null || there.contours != lock.approved.contours || there.components != lock.approved.components
    }

    /** Whether [glyph] is locked in [state]'s master [master]. */
    fun isLocked(
        state: ProjectState,
        master: String,
        glyph: String,
    ): Boolean = state.font.locks[GlyphRef(master, glyph)]?.state == LockState.LOCKED

    /**
     * The glyph to trace after [current]: the next captured drawing, in capture order and wrapping round, whose glyph is not
     * [done]. Null when every captured glyph is (or none is captured).
     */
    fun nextUntraced(
        sources: List<TraceSource>,
        current: String?,
        done: (String) -> Boolean,
    ): String? {
        val names = sources.map { it.glyphName }.distinct()
        if (names.isEmpty()) return null
        val start = names.indexOf(current).let { if (it < 0) 0 else it + 1 }
        return (names.drop(start) + names.take(start)).firstOrNull { it != current && !done(it) }
    }

    /** The glyph Trace opens on: [current] if a drawing exists for it, otherwise the first captured glyph that is not [done], otherwise the first. */
    fun opening(
        sources: List<TraceSource>,
        current: String?,
        done: (String) -> Boolean,
    ): String? {
        val names = sources.map { it.glyphName }.distinct()
        return when {
            current != null && current in names -> current
            else -> names.firstOrNull { !done(it) } ?: names.firstOrNull()
        }
    }

    /** The em of the printed sheets and the drawing templates. */
    private const val SHEET_EM = 1000
}
