// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.placedContours
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Glyphs built from other glyphs, as the command engine keeps them. */
class ComponentsTest {
    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ) = Contour(
        listOf(Point(x0, y0), Point(x0, y1), Point(x1, y1), Point(x1, y0)).map { ContourPoint(it, onCurve = true) },
        CurveFormat.QUADRATIC,
    )

    private val e = Glyph("E", 500, listOf(box(50, 0, 450, 700)), listOf(Anchor("top", Point(250, 700))))
    private val acute = Glyph("acutecomb", 0, listOf(box(-30, 760, 30, 860)), listOf(Anchor("_top", Point(0, 700))))
    private val parts = listOf(GlyphComponent("E"), GlyphComponent("acutecomb", 250, 0))
    private val eacute =
        Glyph(
            "Eacute",
            500,
            placedContours(parts, listOf(e, acute).associateBy { it.name }::get).orEmpty(),
            listOf(Anchor("top", Point(250, 860))),
            components = parts,
        )

    private val font: FontState =
        Fixtures.fontState().let { state ->
            val master = state.masters.first()
            state.copy(masters = listOf(master.copy(ufo = master.ufo.copy(glyphs = listOf(eacute, e, acute)))) + state.masters.drop(1))
        }
    private val master = font.masters.first().id

    private fun ref(name: String) = GlyphRef(master, name)

    private fun run(
        vararg commands: FontCommand,
        on: FontState = font,
    ): Pair<EditResult, FontState> {
        var state = on
        var result: EditResult = EditResult.NoChange
        for (command in commands) {
            val (next, after) = FontCommandEngine.applyWithState(state, command, Fixtures.EPOCH)
            result = next
            state = after
        }
        return result to state
    }

    /**
     * A UFO from another editor can keep an Oslash as an O with a bar drawn beside it. Here it is one drawing, and its file has to say so
     * from the first save: pointing at an O that is gone would leave a project that does not open.
     */
    @Test
    fun aLetterThatMixesItsOwnDrawingWithAPartIsSavedAsTheDrawingItWasReadAs() =
        runTest {
            val store = InMemoryProjectStore("Mixed")
            val spec =
                NewProjectSpec(
                    name = "Mixed",
                    brief = Fixtures.manifest().brief,
                    scripts = listOf("Latn"),
                    masters = listOf(NewMaster(id = "regular", styleName = "Regular", ufo = font.masters.first().ufo)),
                )
            val first = assertIs<CreateResult.Created>(ProjectSession.create(store, spec, Fixtures.env(backgroundScope))).session
            first.flush()
            first.close()
            val path = checkNotNull(store.list().find { it.endsWith("glyphs/E_acute.glif") })
            val corners = listOf(0 to 300, 0 to 340, 500 to 340).joinToString("") { (x, y) -> """<point x="$x" y="$y" type="line"/>""" }
            val bar = "<contour>$corners</contour>"
            val mixed = checkNotNull(store.read(path)).decodeToString().replace("<outline>", "<outline>$bar")
            assertTrue(bar in mixed && "<component" in mixed)
            store.writeAtomic(path, mixed.encodeToByteArray())

            val session = assertIs<OpenResult.Opened>(ProjectSession.open(store, Fixtures.env(backgroundScope))).session
            val ref =
                GlyphRef(
                    session.state.value.font.masters
                        .first()
                        .id,
                    "Eacute",
                )
            val asRead =
                checkNotNull(
                    session.state.value.font
                        .glyph(ref),
                ).contours
            assertEquals(3, asRead.size)
            val snapshot = session.buildSnapshot(includeBuild = false)
            assertFalse(
                "<component" in checkNotNull(snapshot.readBytes(path)).decodeToString(),
                "what the compiler reads is what is on the screen",
            )
            assertIs<EditResult.Applied>(session.execute(RemoveGlyph(GlyphRef(ref.master, "E"))))
            session.flush()
            session.close()
            val again = assertIs<OpenResult.Opened>(ProjectSession.open(store, Fixtures.env(backgroundScope)), "it still opens").session
            assertEquals(
                asRead,
                again.state.value.font
                    .glyph(ref)
                    ?.contours,
            )
        }

    @Test
    fun anAccentedLetterFollowsItsLetter() {
        val (result, after) = run(ReplaceOutline(ref("E"), listOf(box(60, 0, 460, 700)), "Draw"))
        assertEquals(setOf(ref("E"), ref("Eacute")), assertIs<EditResult.Applied>(result).changed)
        val built = after.glyph(ref("Eacute"))!!
        assertEquals(listOf(box(60, 0, 460, 700), box(220, 760, 280, 860)), built.contours)
        assertEquals(parts, built.components, "the anchor did not move, so the accent did not")
    }

    @Test
    fun theAccentStaysOnTheAnchorWhenItMoves() {
        val (_, after) = run(SetAnchors(ref("E"), listOf(Anchor("top", Point(270, 720)))))
        val built = after.glyph(ref("Eacute"))!!
        assertEquals(GlyphComponent("acutecomb", 270, 20), built.components[1])
        assertEquals(
            880,
            built.anchors
                .single()
                .point.y,
        )
        val (_, lower) = run(SetAnchors(ref("acutecomb"), listOf(Anchor("_top", Point(0, 710)))))
        assertEquals(GlyphComponent("acutecomb", 250, -10), lower.glyph(ref("Eacute"))!!.components[1])
    }

    @Test
    fun aSideBearingMovesTheAccentAlongAndTheWidthFollows() {
        val (_, after) = run(SetSidebearings(ref("E"), left = 70, right = 60))
        val built = after.glyph(ref("Eacute"))!!
        assertEquals(530, built.advanceWidth)
        assertEquals(GlyphComponent("acutecomb", 270, 0), built.components[1])
        assertEquals(
            270,
            built.anchors
                .single()
                .point.x,
        )
    }

    @Test
    fun aWidthOfItsOwnIsKept() {
        val (_, after) = run(SetAdvance(ref("Eacute"), 640), SetAdvance(ref("E"), 520))
        assertEquals(640, after.glyph(ref("Eacute"))!!.advanceWidth)
    }

    @Test
    fun drawingOnABuiltGlyphMakesItADrawingOfItsOwn() {
        val (_, after) =
            run(
                MovePoints(ref("Eacute"), setOf(PointRef(0, 0)), 5, 0),
                ReplaceOutline(ref("E"), listOf(box(0, 0, 9, 9)), "Draw"),
            )
        val glyph = after.glyph(ref("Eacute"))!!
        assertEquals(emptyList(), glyph.components)
        assertEquals(2, glyph.contours.size)
        assertEquals(
            700,
            glyph.contours[0]
                .points[1]
                .point.y,
            "it no longer follows E",
        )
    }

    @Test
    fun aRemovedPartLeavesTheDrawingBehind() {
        val (_, after) = run(RemoveGlyph(ref("acutecomb")))
        val glyph = after.glyph(ref("Eacute"))!!
        assertEquals(emptyList(), glyph.components)
        assertEquals(eacute.contours, glyph.contours)
    }

    @Test
    fun aRenamedPartIsStillThePart() {
        val (_, after) = run(RenameGlyph(ref("E"), "Eletter"))
        val glyph = after.glyph(ref("Eacute"))!!
        assertEquals(listOf("Eletter", "acutecomb"), glyph.components.map { it.base })
        assertEquals(eacute.contours, glyph.contours)
    }

    @Test
    fun anApprovedAccentedLetterFollowsAndStaysApproved() {
        val (result, after) =
            run(
                Approve(ref("Eacute"), ApprovalOrigin.DRAW),
                ReplaceOutline(ref("E"), listOf(box(60, 0, 460, 700)), "Draw"),
            )
        assertIs<EditResult.Applied>(result)
        val lock = after.locks.getValue(ref("Eacute"))
        assertEquals(LockState.LOCKED, lock.state)
        assertEquals(after.glyph(ref("Eacute")), lock.approved)
        // It is still approved in the usual sense: drawing on it is refused.
        val (refused, _) = run(MovePoints(ref("Eacute"), setOf(PointRef(0, 0)), 5, 9), on = after)
        assertEquals(EditResult.Refused(Refusal.Locked(ref("Eacute"))), refused)
        // And an approved letter does not change because something is built from it.
        val (locked, _) = run(Approve(ref("E"), ApprovalOrigin.DRAW), ReplaceOutline(ref("E"), listOf(box(0, 0, 9, 9)), "Draw"))
        assertEquals(EditResult.Refused(Refusal.Locked(ref("E"))), locked)
    }

    @Test
    fun redrawingAndApprovingInOneStepIsStillRefusedOnAnApprovedGlyph() {
        val both =
            Batch("Redraw", listOf(ReplaceOutline(ref("E"), listOf(box(0, 0, 9, 9)), "Draw"), Approve(ref("E"), ApprovalOrigin.DRAW)))
        val (result, _) = run(Approve(ref("E"), ApprovalOrigin.DRAW), both)
        assertEquals(EditResult.Refused(Refusal.Locked(ref("E"))), result)
    }

    @Test
    fun partsAreSetInOneStepAndACircleIsRefused() {
        val (_, plain) = run(ReplaceOutline(ref("Eacute"), emptyList(), "Clear"))
        val (result, built) = run(SetComponents(ref("Eacute"), parts, 510, emptyList()), on = plain)
        assertIs<EditResult.Applied>(result)
        assertEquals(eacute.contours, built.glyph(ref("Eacute"))!!.contours)
        assertEquals(510, built.glyph(ref("Eacute"))!!.advanceWidth)
        val (circle, _) = run(SetComponents(ref("E"), listOf(GlyphComponent("Eacute"))))
        assertTrue(assertIs<EditResult.Refused>(circle).refusal is Refusal.Invalid)
        val (missing, _) = run(SetComponents(ref("E"), listOf(GlyphComponent("nothing"))))
        assertEquals(EditResult.Refused(Refusal.NoSuchGlyph(ref("nothing"))), missing)
    }
}
