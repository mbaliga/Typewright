// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.engine.construct.BooleanOp
import com.asoc.candlepunch.project.HistoryStep

/** The scope a command acts on, which is also the section of the rich menu it sits in (INTERACTION_V1 §5). */
enum class DrawScope(
    val title: String,
) {
    NODE("This node"),
    SEGMENT("This segment"),
    CONTOUR("This contour"),
    GLYPH("This letter"),
    EDIT("Edit"),
}

/**
 * One command as every view of the registry shows it: the radial, the rich menu, the palette and
 * the shortcut sheet. [consequence] is what running it would do, measured (the point-count change
 * is the real operation run on a copy, law 5). A command with a [reason] is disabled and the
 * reason is shown with it; a [destructive] command sits last and is marked. [gesture] is the radial
 * sweep that triggers it ("hold · ↘") and [keys] the chord ("Ctrl ⇧ E"); the screen shows whichever
 * suits the input in use.
 */
data class DrawCommand(
    val id: String,
    val label: String,
    val scope: DrawScope,
    val consequence: String?,
    val reason: String?,
    val keys: String?,
    val gesture: String?,
    val destructive: Boolean,
    /** What running it would do when that is costly to work out (a tidy), asked for only when a row is shown and kept per outline; [consequence] stays null. */
    val lazyConsequence: (() -> String?)? = null,
    val run: () -> Unit,
) {
    val enabled: Boolean get() = reason == null

    /** [consequence], else the lazy one worked out now. */
    val consequenceText: String? get() = consequence ?: lazyConsequence?.invoke()
}

/** What the registry's commands call back into. */
interface DrawHooks {
    /** An edit finished: select what it says, and show its note, or the lock prompt, or its reason. */
    fun applied(outcome: EditOutcome)

    /** An undo (or a redo) went through [step]: go to the letter it changed when that is not the open one, and say what it was. */
    fun wentThrough(
        step: HistoryStep?,
        undone: Boolean,
    ) = Unit

    fun fitGlyph()

    fun actualSize()

    fun selectAll()

    fun openPalette(goToGlyph: Boolean)

    /** Tidy was asked for: work it out, show "n → m" and wait for Apply. */
    fun proposeTidy() = Unit

    /** Split was asked for with fewer than two places named: arm the knife and wait for taps. */
    fun startKnife() = Unit

    /** Close the pen's path here, as it stands. */
    fun finishPen() = Unit

    /** True while the pen has a path in progress, which an undo steps back through before it touches the history. */
    fun penInProgress(): Boolean = false

    /** Steps the pen (or the stroke tool's centreline) back one point; false when neither has a path, and nothing was done. */
    fun stepBackPen(): Boolean = false

    /** The order the contours were tapped in with the Boolean tool, which decides what Subtract keeps. */
    fun booleanOrder(): List<Int> = emptyList()

    /** True while the Stroke tool has a centreline laid down, which an undo steps back through before it touches the history. */
    fun centrelineInProgress(): Boolean = false

    /** Strokes the laid centreline, or the selected contours, at the Stroke tool's width. */
    fun runStroke() = Unit

    /** The name of the anchor selected with the Anchors tool, or null. */
    fun selectedAnchor(): String? = null

    /** Deletes the anchor selected with the Anchors tool. */
    fun deleteSelectedAnchor() = Unit

    /** What was copied last, here or in another glyph. */
    val clipboard: DrawClipboard get() = DrawClipboard.shared

    /** The kind of curve this glyph is drawn with, or the font's where it is empty. */
    fun curveFormat(): CurveFormat = CurveFormat.CUBIC

    /** Says [text] on the glass. */
    fun say(text: String) = Unit
}

/** Everything the registry reads to decide what each command would do right now. */
class DrawCommandContext(
    val editor: DrawEditor,
    val selection: DrawSelection,
    val metrics: DrawMetrics,
    val hooks: DrawHooks,
)

/** The one registry (INTERACTION_V1 §5): ids, labels, scopes, availability with reasons, measured consequences and bindings. */
object DrawCommands {
    private const val LOCKED_REASON = "locked: unlock to edit"

    private val BOOLEAN_LABELS =
        mapOf(
            BooleanOp.UNION to "Union",
            BooleanOp.SUBTRACT to "Subtract",
            BooleanOp.INTERSECT to "Intersect",
            BooleanOp.EXCLUDE to "Exclude",
        )

    /** The trigger chip of Undo: two fingers tapped together on the sheet, whatever ring is open. */
    const val TWO_FINGER_TAP = "2-finger tap"

    /** The trigger chip of Redo. */
    const val THREE_FINGER_TAP = "3-finger tap"

    /** Every Draw command for [ctx], in menu order. */
    fun build(ctx: DrawCommandContext): List<DrawCommand> {
        val editor = ctx.editor
        val glyph = editor.glyph ?: return emptyList()
        val locked = editor.isLocked
        // The registry is built from menus, keys and compositions: whatever an undo left a selection naming is dropped first.
        val selection = ctx.selection.clippedTo(glyph)
        val nodes = selection.nodes(glyph)
        val smoothNow = nodes.isNotEmpty() && nodes.all { glyph.contours[it.contour].points[it.point].smooth }
        // The radial sweep that triggers a command depends on what is selected: a node's ring is not a segment's.
        val ring = RadialLayouts.forSelection(selection)

        fun gesture(id: String): String? = gestureFor(id, listOf(ring))

        fun fromPlan(
            id: String,
            label: String,
            scope: DrawScope,
            plan: EditPlan,
            keys: String?,
            destructive: Boolean = false,
            consequenceOverride: String? = null,
            runOverride: (() -> Unit)? = null,
        ): DrawCommand {
            val reason =
                when {
                    plan is EditPlan.Blocked -> plan.reason
                    locked -> LOCKED_REASON
                    else -> null
                }
            return DrawCommand(
                id = id,
                label = label,
                scope = scope,
                consequence = if (reason != null) null else consequenceOverride ?: editor.consequenceOf(plan),
                reason = reason,
                keys = keys,
                gesture = gesture(id),
                destructive = destructive,
                run = runOverride ?: { ctx.hooks.applied(editor.perform(plan)) },
            )
        }

        val out = mutableListOf<DrawCommand>()
        // This node
        val smoothPlan = editor.planToggleSmooth(selection)
        out +=
            fromPlan(
                id = "toggle-smooth",
                label = if (smoothNow) "Make corner" else "Make smooth",
                scope = DrawScope.NODE,
                plan = smoothPlan,
                keys = "Enter",
                consequenceOverride = if (smoothNow) "smooth → corner · no change in points" else "corner → smooth · no change in points",
            )
        out +=
            fromPlan(
                "break-handles",
                "Break handles",
                DrawScope.NODE,
                editor.planBreakHandles(selection),
                "Ctrl ⇧ B",
                consequenceOverride = "handles become independent",
            )
        out +=
            fromPlan(
                "delete",
                if (nodes.isEmpty() &&
                    selection.handles(glyph).isNotEmpty()
                ) {
                    "Delete handle"
                } else {
                    "Delete node, keep the curve"
                },
                DrawScope.NODE,
                editor.planDelete(selection),
                "⌫",
            )
        out += fromPlan("align", "Align to a metric line", DrawScope.NODE, editor.planAlignToMetrics(selection, ctx.metrics), "Ctrl ⇧ A")
        out +=
            fromPlan(
                "tangent",
                "Make tangent",
                DrawScope.NODE,
                editor.planTangent(selection),
                "Ctrl ⇧ T",
                consequenceOverride = "handle turns in line with the other side · no change in points",
            )
        out +=
            fromPlan(
                "tangent-metric",
                "Level the handle on a metric line",
                DrawScope.NODE,
                editor.planTangentToMetric(selection, ctx.metrics),
                null,
                consequenceOverride = "handle runs along the metric line · no change in points",
            )
        out +=
            fromPlan(
                "hobby",
                "Hobby curve through these nodes",
                DrawScope.CONTOUR,
                editor.planHobby(selection),
                "H",
                consequenceOverride = "handles become the Hobby spline's · nodes stay · no change in points",
            )
        // Two places named: the cut itself, with what it would do; fewer: the knife, which waits for taps.
        val splitPlan = editor.planSplit(selection)
        out +=
            if (splitPlan != null) {
                fromPlan(
                    "split",
                    "Split the contour here",
                    DrawScope.NODE,
                    splitPlan,
                    "Ctrl ⇧ K",
                    consequenceOverride = "one contour → two · cut along a straight line",
                )
            } else {
                DrawCommand(
                    "split",
                    "Split the contour here",
                    DrawScope.NODE,
                    "knife: tap two places on the outline",
                    if (locked) LOCKED_REASON else null,
                    "Ctrl ⇧ K",
                    gesture("split"),
                    false,
                ) { ctx.hooks.startKnife() }
            }
        // This segment
        val segment = selection.segment
        out +=
            fromPlan(
                id = "add-node",
                label = "Add node here",
                scope = DrawScope.SEGMENT,
                plan = if (segment == null) EditPlan.Blocked("select a segment first") else editor.planAddNode(segment, selection.segmentT),
                keys = null,
            )
        // This contour
        out += fromPlan("add-extremes", "Add extremes", DrawScope.CONTOUR, editor.planAddExtremes(selection), "Ctrl ⇧ E")
        out += fromPlan("reverse", "Reverse direction", DrawScope.CONTOUR, editor.planReverse(selection), "Ctrl Alt R")
        for (how in Reshape.entries) {
            out +=
                fromPlan(
                    how.id,
                    how.label,
                    DrawScope.CONTOUR,
                    editor.planReshape(selection, how),
                    null,
                    consequenceOverride = "about its own middle · no change in points",
                )
        }
        // Tidy is worked out only when its row is shown or it is run, and once per state of the outline (the editor keeps the answer).
        val tidyReason = editor.tidyBlockedReason(selection)
        out +=
            DrawCommand(
                id = "tidy",
                label = "Tidy its points",
                scope = DrawScope.CONTOUR,
                consequence = null,
                reason = tidyReason ?: if (locked) LOCKED_REASON else null,
                keys = "Ctrl ⇧ Y",
                gesture = gesture("tidy"),
                destructive = false,
                lazyConsequence = {
                    editor.tidyPreview(selection)?.text ?: (editor.planTidy(selection) as? EditPlan.Blocked)?.reason
                },
            ) { ctx.hooks.proposeTidy() }
        // Booleans and strokes are worked out only when run (a boolean flattens every contour it is given).
        for (op in BooleanOp.entries) {
            val picked = selection.contours.count { it in glyph.contours.indices }
            out +=
                DrawCommand(
                    id = "bool-" + op.name.lowercase(),
                    label = BOOLEAN_LABELS.getValue(op),
                    scope = DrawScope.CONTOUR,
                    consequence = null,
                    reason =
                        if (locked) {
                            LOCKED_REASON
                        } else if (picked < 2) {
                            "select two or more contours"
                        } else {
                            null
                        },
                    keys = null,
                    gesture = null,
                    destructive = false,
                    lazyConsequence = { editor.consequenceOf(editor.planBoolean(op, selection, ctx.hooks.booleanOrder())) },
                ) { ctx.hooks.applied(editor.boolean(op, selection, ctx.hooks.booleanOrder())) }
        }
        val ringable = selection.contours.any { it in glyph.contours.indices }
        out +=
            DrawCommand(
                id = "stroke",
                label = if (ctx.hooks.centrelineInProgress()) "Stroke the centreline" else "Stroke this contour into a ring",
                scope = DrawScope.CONTOUR,
                consequence = "a closed outline of the width in the Stroke tool (our own estimate: no measurement says how wide)",
                reason =
                    when {
                        locked -> LOCKED_REASON
                        !ctx.hooks.centrelineInProgress() && !ringable -> "tap a centreline with the Stroke tool, or select a contour"
                        else -> null
                    },
                keys = null,
                gesture = null,
                destructive = false,
            ) { ctx.hooks.runStroke() }
        ctx.hooks.selectedAnchor()?.let { name ->
            out +=
                DrawCommand(
                    id = "anchor-delete",
                    label = "Delete anchor $name",
                    scope = DrawScope.GLYPH,
                    consequence = "the anchor goes; one undo brings it back",
                    reason = if (locked) LOCKED_REASON else null,
                    keys = "⌫",
                    gesture = null,
                    destructive = false,
                ) { ctx.hooks.deleteSelectedAnchor() }
        }
        // This glyph
        out += fromPlan("correct-direction", "Correct path direction", DrawScope.GLYPH, editor.planCorrectDirection(selection), "Ctrl ⇧ R")
        out +=
            if (locked) {
                DrawCommand(
                    "lock",
                    "Unlock this letter",
                    DrawScope.GLYPH,
                    "so that it can be changed",
                    null,
                    "Ctrl L",
                    gesture("lock"),
                    false,
                ) { ctx.hooks.applied(editor.unlock(ctx.selection)) }
            } else {
                DrawCommand(
                    "lock",
                    "Mark as done",
                    DrawScope.GLYPH,
                    "it is locked until you unlock it",
                    if (editor.canBeDone) null else "Nothing is drawn yet.",
                    "Ctrl L",
                    gesture("lock"),
                    false,
                ) { ctx.hooks.applied(editor.approve(ctx.selection)) }
            }
        out +=
            DrawCommand("fit", "Fit to the screen", DrawScope.GLYPH, null, null, "Ctrl 0", gesture("fit"), false) { ctx.hooks.fitGlyph() }
        out +=
            DrawCommand(
                "actual-size",
                "Actual size",
                DrawScope.GLYPH,
                "1 unit to 1 dp",
                null,
                "Ctrl 1",
                null,
                false,
            ) { ctx.hooks.actualSize() }
        out +=
            DrawCommand(
                "select-all",
                "Select all",
                DrawScope.GLYPH,
                null,
                null,
                "Ctrl A",
                gesture("select-all"),
                false,
            ) { ctx.hooks.selectAll() }
        // Edit
        val takes = editor.copied(selection)
        out +=
            DrawCommand(
                "copy",
                "Copy " + (takes?.let(::nameOf) ?: "the outline"),
                DrawScope.EDIT,
                "paste it here or in another letter",
                if (takes == null) "there is no contour to copy" else null,
                "Ctrl C",
                null,
                false,
            ) {
                ctx.hooks.clipboard.held = takes
                takes?.let { ctx.hooks.say("Copied ${nameOf(it)}. ${pasteHint(it)}") }
            }
        val cutPlan = editor.planCutOut(selection)
        out +=
            fromPlan(
                "cut",
                "Cut " + nameOf(CopiedOutline.Contours(OutlineReuse.targets(glyph, selection).map { glyph.contours[it] })),
                DrawScope.EDIT,
                cutPlan,
                "Ctrl X",
            ) {
                val contours = CopiedOutline.Contours(OutlineReuse.targets(glyph, selection).map { glyph.contours[it] })
                val outcome = editor.perform(cutPlan)
                if (outcome is EditOutcome.Done) ctx.hooks.clipboard.held = contours
                ctx.hooks.applied(outcome)
            }
        val held = ctx.hooks.clipboard.held
        out +=
            fromPlan(
                "paste",
                when (held) {
                    is CopiedOutline.Contours -> if (held.contours.size == 1) "Paste the contour" else "Paste ${nameOf(held)}"
                    is CopiedOutline.Curves -> "Shape this like the copied ${if (held.curves.size == 1) "curve" else "curves"}"
                    null -> "Paste"
                },
                DrawScope.EDIT,
                editor.planPaste(selection, held, ctx.hooks.curveFormat()),
                "Ctrl V",
                consequenceOverride = "the nodes stay, only the handles between them move".takeIf { held is CopiedOutline.Curves },
            )
        out += fromPlan("duplicate", "Duplicate", DrawScope.EDIT, editor.planDuplicate(selection), "Ctrl D")
        out +=
            DrawCommand(
                "undo",
                "Undo",
                DrawScope.EDIT,
                null,
                if (editor.canUndo || ctx.hooks.penInProgress() || ctx.hooks.centrelineInProgress()) null else "nothing to undo",
                "Ctrl Z",
                TWO_FINGER_TAP,
                false,
            ) {
                val step = if (ctx.hooks.stepBackPen()) null else editor.undo()
                ctx.hooks.applied(EditOutcome.Done(ctx.selection))
                ctx.hooks.wentThrough(step, undone = true)
            }
        out +=
            DrawCommand(
                "redo",
                "Redo",
                DrawScope.EDIT,
                null,
                if (editor.canRedo) null else "nothing to redo",
                "Ctrl ⇧ Z",
                THREE_FINGER_TAP,
                false,
            ) {
                val step = editor.redo()
                ctx.hooks.applied(EditOutcome.Done(ctx.selection))
                ctx.hooks.wentThrough(step, undone = false)
            }
        if (ctx.hooks.penInProgress()) {
            out +=
                DrawCommand(
                    "close-path",
                    "Close path here",
                    DrawScope.GLYPH,
                    "the pen's path becomes a closed contour",
                    if (locked) LOCKED_REASON else null,
                    "Enter",
                    null,
                    false,
                ) { ctx.hooks.finishPen() }
        }
        out += fromPlan("clear", "Clear this letter", DrawScope.GLYPH, editor.planClear(), null, destructive = true)
        return out
    }

    private fun nameOf(outline: CopiedOutline): String =
        when (outline) {
            is CopiedOutline.Contours -> counted(outline.contours.size, "contour")
            is CopiedOutline.Curves -> counted(outline.curves.size, "curve")
        }

    private fun counted(
        n: Int,
        what: String,
    ): String = if (n == 1) "this $what" else "$n ${what}s"

    private fun pasteHint(outline: CopiedOutline): String =
        when (outline) {
            is CopiedOutline.Contours -> "Paste puts it in any letter, where it stood in this one."
            is CopiedOutline.Curves -> "Select a curve in any letter and paste to give it this shape."
        }

    /** The radial sweep that triggers [commandId] on the ring [layout] ("hold · ↘"), or null if it is not on the ring. */
    fun gestureFor(
        commandId: String,
        layouts: List<List<String?>> = listOf(RadialLayouts.NODE, RadialLayouts.SEGMENT, RadialLayouts.GLYPH),
    ): String? {
        val slot = layouts.firstNotNullOfOrNull { layout -> layout.indexOf(commandId).takeIf { it >= 0 } } ?: return null
        // The finger sweeps to the side opposite the sector it wants.
        val fingerAngle = (slot * 45 + 180) % 360
        return "hold · " + ARROWS[fingerAngle / 45]
    }

    private val ARROWS = listOf("↑", "↗", "→", "↘", "↓", "↙", "←", "↖")
}
