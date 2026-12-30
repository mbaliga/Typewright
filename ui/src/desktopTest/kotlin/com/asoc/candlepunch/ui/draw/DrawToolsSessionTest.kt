// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.CutPlace
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.PenPath
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.brokenSmoothNodes
import com.asoc.candlepunch.core.geometry.count
import com.asoc.candlepunch.core.geometry.outlineBounds
import com.asoc.candlepunch.core.geometry.polygonContour
import com.asoc.candlepunch.core.geometry.signedArea
import com.asoc.candlepunch.engine.construct.boundingBox
import com.asoc.candlepunch.project.GlyphRef
import com.asoc.candlepunch.project.PointRef
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.ui.puck.Tool
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Pen, the Knife and Tidy against real sessions: each is one undo step that undoes to exactly the outline it started
 * from, a locked glyph refuses all three, and Tidy never moves Hyle Deco's own letters past the bound it states.
 */
class DrawToolsSessionTest {
    private fun ProjectSession.glyph(name: String): Glyph = state.value.font.glyph(GlyphRef("regular", name))!!

    private fun ProjectSession.undoSteps(): Int = history.value.undoLabels.size

    private class QuietHost : DrawHost {
        override fun pickTool(tool: Tool) = Unit

        override fun fitGlyph() = Unit

        override fun actualSize() = Unit

        override fun stepGlyph(delta: Int) = Unit

        override fun openPalette(goToGlyph: Boolean) = Unit

        override fun showWords() = Unit

        override fun showShortcuts() = Unit
    }

    private fun slabGlyph(name: String = "I") =
        Glyph(name, 400, listOf(polygonContour(listOf(Point(50, 0), Point(350, 0), Point(350, 400), Point(50, 400)), CurveFormat.CUBIC)))

    private fun sessionOf(vararg glyphs: Glyph): ProjectSession = DrawTestProjects.session(DrawTestProjects.small(*glyphs))

    // ---- the pen ---------------------------------------------------------------------------------

    @Test
    fun aPenPathIsOneUndoStepAndUndoGivesBackTheEmptyGlyph() {
        val session = sessionOf(Glyph("a", 500, emptyList()))
        val editor = DrawTestProjects.editor(session, "a")
        val before = session.glyph("a")
        val path =
            PenPath()
                .plus(Point(100, 0))
                .plus(Point(300, 0), pull = Point(40, 60))
                .plus(Point(300, 400))
                .plus(Point(100, 400))
        assertIs<EditOutcome.Done>(editor.perform(editor.planPen(path, null, CurveFormat.CUBIC)))
        val made = session.glyph("a").contours.single()
        assertEquals(4, made.points.count { it.onCurve })
        assertTrue(made.points.any { it.smooth }, "the dragged point is smooth")
        assertTrue(made.brokenSmoothNodes().isEmpty(), "and the flag is true to the outline")
        assertTrue(made.signedArea() > 0, "a UFO outer contour winds anticlockwise")
        assertEquals(1, session.undoSteps())
        assertTrue(session.undo())
        assertEquals(before, session.glyph("a"))
    }

    @Test
    fun aPenContourInsideAnotherWindsTheOtherWayAsACounter() {
        val session = sessionOf(slabGlyph())
        val editor = DrawTestProjects.editor(session, "I")
        val hole =
            PenPath()
                .plus(Point(100, 100))
                .plus(Point(300, 100))
                .plus(Point(300, 300))
                .plus(Point(100, 300))
        assertIs<EditOutcome.Done>(editor.perform(editor.planPen(hole, null, CurveFormat.CUBIC)))
        val contours = session.glyph("I").contours
        assertEquals(2, contours.size)
        assertTrue(contours[0].signedArea() > 0 && contours[1].signedArea() < 0, "the outer winds anticlockwise, the counter clockwise")
    }

    @Test
    fun anUnclosablePenPathIsRefusedWithItsReasonAndChangesNothing() {
        val session = sessionOf(Glyph("a", 500, emptyList()))
        val editor = DrawTestProjects.editor(session, "a")
        val flat = PenPath().plus(Point(0, 0)).plus(Point(100, 100)).plus(Point(200, 200))
        val outcome = editor.perform(editor.planPen(flat, null, CurveFormat.CUBIC))
        assertTrue(assertIs<EditOutcome.Unchanged>(outcome).reason.contains("no area"))
        val curved = PenPath().plus(Point(0, 0)).plus(Point(100, 0), pull = Point(9, 9)).plus(Point(50, 80))
        val quadratic = editor.perform(editor.planPen(curved, null, CurveFormat.QUADRATIC))
        assertTrue(assertIs<EditOutcome.Unchanged>(quadratic).reason.contains("quadratic"))
        assertEquals(0, session.undoSteps())
    }

    @Test
    fun aLockedGlyphRefusesThePen() {
        val session = sessionOf(Glyph("a", 500, emptyList()))
        val editor = DrawTestProjects.editor(session, "a")
        assertIs<EditOutcome.Done>(editor.approve())
        val path = PenPath().plus(Point(0, 0)).plus(Point(100, 0)).plus(Point(100, 100))
        assertIs<EditOutcome.Locked>(editor.perform(editor.planPen(path, null, CurveFormat.CUBIC)))
        assertTrue(session.glyph("a").contours.isEmpty())
    }

    // ---- copy, paste, flip and turn --------------------------------------------------------------

    private fun commands(
        editor: DrawEditor,
        selection: DrawSelection,
        clipboard: DrawClipboard,
    ): Map<String, DrawCommand> {
        val hooks =
            object : DrawHooks {
                override val clipboard = clipboard

                override fun applied(outcome: EditOutcome) = Unit

                override fun fitGlyph() = Unit

                override fun actualSize() = Unit

                override fun selectAll() = Unit

                override fun openPalette(goToGlyph: Boolean) = Unit
            }
        return DrawCommands.build(DrawCommandContext(editor, selection, DrawMetrics.NONE, hooks)).associateBy { it.id }
    }

    /** Leaves (0, 0) level, turns through a corner and comes back straight: one curve, two sides. */
    private fun corner(
        name: String,
        full: Int,
        size: Int,
    ) = Glyph(
        name,
        500,
        listOf(
            Contour(
                listOf(
                    ContourPoint(Point(0, 0), true),
                    ContourPoint(Point(0, 0), false),
                    ContourPoint(Point(size, 0), false),
                    ContourPoint(Point(size, 0), true),
                    ContourPoint(Point(size, full), false),
                    ContourPoint(Point(full, size), false),
                    ContourPoint(Point(0, size), true),
                    ContourPoint(Point(0, size), false),
                    ContourPoint(Point(0, 0), false),
                ),
                CurveFormat.CUBIC,
            ),
        ),
    )

    @Test
    fun aCurveCopiedInOneLetterShapesACurveOfAnotherAndTheNodesStay() {
        val session = sessionOf(corner("h", 90, 100), corner("n", 20, 200))
        val clipboard = DrawClipboard()
        val h = DrawTestProjects.editor(session, "h")
        assertIs<EditOutcome.Done>(h.approve())
        val curve = DrawSelection.EMPTY.onlySegment(SegmentKey(0, 1), 0.5)
        val copy = commands(h, curve, clipboard).getValue("copy")
        assertTrue(copy.enabled, "a locked letter can be copied from")
        assertEquals("Copy this curve", copy.label)
        copy.run()
        val n = DrawTestProjects.editor(session, "n")
        assertFalse(commands(n, DrawSelection.EMPTY, clipboard).getValue("paste").enabled, "a curve needs a curve to go to")
        val before = session.glyph("n")
        commands(n, curve, clipboard).getValue("paste").run()
        val after = session.glyph("n")
        assertEquals(before.contours[0].points.filter { it.onCurve }, after.contours[0].points.filter { it.onCurve })
        assertEquals(
            listOf(Point(200, 180), Point(180, 200)),
            after.contours[0]
                .points
                .subList(4, 6)
                .map { it.point },
        )
        assertEquals(1, session.undoSteps() - 1, "one step beside the approval")
    }

    @Test
    fun aContourIsCutHereAndPastedThere() {
        val session = sessionOf(slabGlyph("I"), Glyph("a", 500, emptyList()))
        val clipboard = DrawClipboard()
        val slab = session.glyph("I").contours
        val from = DrawTestProjects.editor(session, "I")
        commands(from, DrawSelection.EMPTY, clipboard).getValue("cut").run()
        assertTrue(session.glyph("I").contours.isEmpty())
        val to = DrawTestProjects.editor(session, "a")
        commands(to, DrawSelection.EMPTY, clipboard).getValue("paste").run()
        assertEquals(slab, session.glyph("a").contours)
    }

    @Test
    fun aFlipKeepsTheBoxAndTheWindingAndTwiceIsNothing() {
        val session = sessionOf(corner("n", 90, 101))
        val editor = DrawTestProjects.editor(session, "n")
        val before = session.glyph("n").contours.single()
        for (how in listOf(Reshape.ACROSS, Reshape.OVER, Reshape.HALF)) {
            assertIs<EditOutcome.Done>(editor.perform(editor.planReshape(DrawSelection.EMPTY, how)))
            val once = session.glyph("n").contours.single()
            assertEquals(before.signedArea(), once.signedArea(), 0.001, "$how")
            assertEquals(before.boundingBox(), once.boundingBox(), "$how")
            assertIs<EditOutcome.Done>(editor.perform(editor.planReshape(DrawSelection.EMPTY, how)))
            val points =
                session
                    .glyph("n")
                    .contours
                    .single()
                    .points
            assertEquals(before.points.toSet(), points.toSet(), "$how twice")
        }
        assertIs<EditOutcome.Done>(editor.perform(editor.planReshape(DrawSelection.EMPTY, Reshape.QUARTER)))
        assertEquals(
            before.signedArea(),
            session
                .glyph("n")
                .contours
                .single()
                .signedArea(),
            0.001,
        )
    }

    private fun bar(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ) = polygonContour(listOf(Point(x, y), Point(x + w, y), Point(x + w, y + h), Point(x, y + h)), CurveFormat.CUBIC)

    @Test
    fun aDuplicateStandsBesideWhatItWasMadeOfAndIsSelected() {
        val glyph = Glyph("i", 300, listOf(bar(50, 0, 100, 500), bar(50, 600, 100, 100)))
        val plan = assertIs<EditPlan.Change>(OutlineReuse.duplicate(glyph, DrawSelection(setOf(PointRef(1, 0)))))
        assertEquals(3, plan.contours.size)
        assertEquals(glyph.contours, plan.contours.take(2))
        assertEquals(glyph.contours[1].signedArea(), plan.contours[2].signedArea())
        assertTrue(plan.contours[2] != glyph.contours[1], "it can be told from the first")
        assertEquals(setOf(2), plan.selection.contours)
    }

    // ---- places worth a second look ----------------------------------------------------------------

    @Test
    fun theSlipsOfAHandAreFoundAndACleanLetterHasNone() {
        val clean = polygonContour(listOf(Point(50, 0), Point(150, 0), Point(150, 700), Point(50, 700)), CurveFormat.CUBIC)
        val metrics = DrawMetrics(1000, listOf(MetricLine(MetricKind.CAP_HEIGHT, 700), MetricLine(MetricKind.BASELINE, 0)), emptyList())
        assertTrue(OutlineMarks.of(Glyph("l", 200, listOf(clean)), metrics).isEmpty())
        val slips =
            polygonContour(
                listOf(Point(50, 0), Point(150, 0), Point(150, 350), Point(150, 699), Point(100, 700), Point(50, 700)),
                CurveFormat.CUBIC,
            )
        val glyph = Glyph("l", 200, listOf(slips))
        val found = OutlineMarks.of(glyph, metrics)
        assertTrue(found.any { it.at == Point(150, 350) && "straight side" in it.why }, "a node nothing needs: $found")
        assertTrue(found.any { it.at == Point(150, 699) }, "a node one unit off the capitals' line: $found")
        assertEquals(PointRef(0, 6), OutlineMarks.nodeAt(glyph, found.first { it.at == Point(150, 350) }))
    }

    // ---- the knife -------------------------------------------------------------------------------

    @Test
    fun aCutIsOneUndoStepAndUndoGivesBackTheSameBytes() {
        val session = sessionOf(slabGlyph())
        val editor = DrawTestProjects.editor(session, "I")
        val before = session.glyph("I")
        val outcome = editor.cutContour(0, CutPlace.AtNode(0), CutPlace.AtNode(6))
        assertIs<EditOutcome.Done>(outcome)
        val after = session.glyph("I")
        assertEquals(2, after.contours.size)
        assertEquals(before.contours[0].signedArea(), after.contours.sumOf { it.signedArea() }, 1e-6)
        assertEquals(1, session.undoSteps())
        assertTrue(session.undo())
        assertEquals(before, session.glyph("I"))
        assertTrue(session.redo())
        assertEquals(after, session.glyph("I"))
    }

    @Test
    fun aCutBetweenTwoSelectedNodesIsTheSplitCommandAndOneSelectedNodeArmsTheKnife() {
        val session = sessionOf(slabGlyph())
        val editor = DrawTestProjects.editor(session, "I")
        val two = DrawSelection(setOf(PointRef(0, 0), PointRef(0, 6)))
        assertIs<EditPlan.Change>(editor.planSplit(two))
        assertNull(editor.planSplit(DrawSelection(setOf(PointRef(0, 0)))), "one place is a knife to arm, not a cut to make")
        assertNull(editor.planSplit(DrawSelection.EMPTY))
        val three = DrawSelection(setOf(PointRef(0, 0), PointRef(0, 3), PointRef(0, 6)))
        assertIs<EditPlan.Blocked>(editor.planSplit(three))
        val handleOnly = DrawSelection(setOf(PointRef(0, 1), PointRef(0, 2)))
        assertNull(editor.planSplit(handleOnly), "handles are not places a cut can end at")
    }

    @Test
    fun aRefusedCutSaysWhyAndLeavesTheGlyphAlone() {
        val session = sessionOf(slabGlyph())
        val editor = DrawTestProjects.editor(session, "I")
        val adjacent = editor.cutContour(0, CutPlace.AtNode(0), CutPlace.AtNode(3))
        assertTrue(assertIs<EditOutcome.Unchanged>(adjacent).reason.contains("no area"))
        val same = editor.cutContour(0, CutPlace.AtNode(3), CutPlace.AtNode(3))
        assertTrue(assertIs<EditOutcome.Unchanged>(same).reason.contains("same place"))
        assertEquals(0, session.undoSteps())
    }

    @Test
    fun aLockedGlyphRefusesTheKnife() {
        val session = sessionOf(slabGlyph())
        val editor = DrawTestProjects.editor(session, "I")
        editor.approve()
        assertIs<EditOutcome.Locked>(editor.cutContour(0, CutPlace.AtNode(0), CutPlace.AtNode(6)))
        assertEquals(1, session.glyph("I").contours.size)
    }

    // ---- tidy ------------------------------------------------------------------------------------

    @Test
    fun theTidyPreviewCountsThePolygonsOfHyleDecoBeforeAnythingChangesAndTheOutlineStaysWithinTheBound() {
        val session = DrawTestProjects.session(DrawTestProjects.hyleDecoCubic())
        for (name in listOf("T", "H", "n", "o")) {
            val editor = DrawTestProjects.editor(session, name)
            val before = session.glyph(name)
            val preview = assertNotNull(editor.tidyPreview(DrawSelection.EMPTY), "$name has nodes to tidy")
            assertEquals(before, session.glyph(name), "$name: a preview changes nothing")
            assertEquals(before.count().onCurveEquivalent, preview.report.before.onCurveEquivalent)
            assertTrue(preview.report.after.onCurveEquivalent < preview.report.before.onCurveEquivalent, "$name loses nodes")
            assertTrue(preview.text.contains("→") && preview.text.contains("our own estimate"), preview.text)
            assertTrue(preview.report.maxShift <= DrawEditor.TIDY_TOLERANCE_UNITS, "$name moved ${preview.report.maxShift}")
            assertIs<EditOutcome.Done>(editor.perform(preview.plan))
            val after = session.glyph(name)
            assertEquals(
                preview.report.after.onCurveEquivalent,
                after.count().onCurveEquivalent,
                "$name: the count shown is the count made",
            )
            val boundsBefore = checkNotNull(before.outlineBounds())
            val boundsAfter = checkNotNull(after.outlineBounds())
            assertTrue(abs(boundsBefore.xMin - boundsAfter.xMin) <= DrawEditor.TIDY_TOLERANCE_UNITS)
            assertTrue(abs(boundsBefore.yMax - boundsAfter.yMax) <= DrawEditor.TIDY_TOLERANCE_UNITS)
            val areaMoved = abs(before.contours.sumOf { it.signedArea() } - after.contours.sumOf { it.signedArea() })
            assertTrue(areaMoved <= DrawEditor.TIDY_TOLERANCE_UNITS * 4000, "$name: area moved by $areaMoved")
            assertEquals(1, session.undoSteps(), "$name: one undo step")
            assertTrue(session.undo())
            assertEquals(before, session.glyph(name), "$name: undo restores the same outline")
        }
    }

    @Test
    fun tidyOnAGlyphOfNeededNodesSaysSoAndMakesNoStep() {
        val session = sessionOf(slabGlyph())
        val editor = DrawTestProjects.editor(session, "I")
        assertNull(editor.tidyPreview(DrawSelection.EMPTY))
        val outcome = editor.tidy(DrawSelection.EMPTY)
        assertTrue(assertIs<EditOutcome.Unchanged>(outcome).reason.contains("every node is needed"))
        assertEquals(0, session.undoSteps())
    }

    @Test
    fun tidyWaitsForApplyAndApplyingAfterTheOutlineChangedIsRefused() {
        val session = DrawTestProjects.session(DrawTestProjects.hyleDecoCubic())
        val editor = DrawTestProjects.editor(session, "H")
        val controller = DrawController(session, editor, QuietHost())
        val before = session.glyph("H")
        controller.proposeTidy()
        val proposal = assertIs<DrawNotice.Proposal>(controller.notice)
        assertTrue(proposal.text.contains("→"), proposal.text)
        assertTrue(controller.tidyRemoved.isNotEmpty(), "the nodes that would go are marked")
        assertEquals(before, session.glyph("H"), "nothing is changed before Apply")
        assertEquals(0, session.undoSteps())
        // The person changes the outline before applying: the shown count no longer holds.
        assertIs<EditOutcome.Done>(editor.moveBy(DrawSelection(setOf(PointRef(0, 0))), 5, 0, label = "Nudge", merge = false))
        controller.applyProposal()
        assertTrue((controller.notice as DrawNotice.Toast).text.contains("changed since"))
        assertEquals(1, session.undoSteps(), "only the nudge is in the history")
        assertTrue(controller.tidyRemoved.isEmpty())
        // Asking again and applying makes exactly one more step.
        controller.proposeTidy()
        controller.applyProposal()
        assertEquals(2, session.undoSteps())
        assertTrue(session.glyph("H").count().onCurveEquivalent < before.count().onCurveEquivalent)
    }

    @Test
    fun cancellingATidyProposalChangesNothingAndALockedGlyphNeverGetsOne() {
        val session = DrawTestProjects.session(DrawTestProjects.hyleDecoCubic())
        val editor = DrawTestProjects.editor(session, "H")
        val controller = DrawController(session, editor, QuietHost())
        val before = session.glyph("H")
        controller.proposeTidy()
        controller.dismissProposal()
        assertNull(controller.notice)
        assertTrue(controller.tidyRemoved.isEmpty())
        controller.applyProposal()
        assertEquals(before, session.glyph("H"))
        editor.approve()
        controller.proposeTidy()
        assertIs<DrawNotice.Locked>(controller.notice)
        assertTrue(controller.tidyRemoved.isEmpty(), "a locked glyph shows no removal marks")
    }

    @Test
    fun theSplitAndTidyCommandsAreInTheRegistryWithTheirConsequences() {
        val session = DrawTestProjects.session(DrawTestProjects.hyleDecoCubic())
        val editor = DrawTestProjects.editor(session, "H")
        val controller = DrawController(session, editor, QuietHost())
        val commands =
            DrawCommands
                .build(
                    DrawCommandContext(editor, DrawSelection.EMPTY, controller.metrics(), controller),
                ).associateBy { it.id }
        val tidy = assertNotNull(commands["tidy"])
        assertTrue(tidy.consequenceText.orEmpty().contains("→"), "the menu row shows the live count: ${tidy.consequenceText}")
        val split = assertNotNull(commands["split"])
        assertTrue(split.enabled)
        assertEquals("Ctrl ⇧ K", split.keys)
        split.run()
        assertNotNull(controller.knife, "with no places named the command arms the knife")
    }
}
