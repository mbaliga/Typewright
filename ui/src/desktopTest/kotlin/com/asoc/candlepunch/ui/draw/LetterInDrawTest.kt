// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import com.asoc.candlepunch.project.GlyphRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Deleting and renaming the open letter from Draw, and where that leaves the person. */
class LetterInDrawTest {
    private class Went : DrawHost {
        var to: Pair<GlyphRef, String>? = null

        override fun pickTool(tool: com.asoc.candlepunch.ui.puck.Tool) = Unit

        override fun fitGlyph() = Unit

        override fun actualSize() = Unit

        override fun stepGlyph(delta: Int) = Unit

        override fun openPalette(goToGlyph: Boolean) = Unit

        override fun showWords() = Unit

        override fun showShortcuts() = Unit

        override fun goTo(
            ref: GlyphRef,
            said: String,
        ) {
            to = ref to said
        }
    }

    private val host = Went()

    private fun controllerOn(vararg names: String): Pair<com.asoc.candlepunch.project.ProjectSession, DrawController> {
        val drawn = DrawTestProjects.session(DrawTestProjects.small(*names.map(::slab).toTypedArray()), 1_000L)
        return drawn to DrawController(drawn, DrawTestProjects.editor(drawn, names.first()), host)
    }

    private fun slab(name: String): com.asoc.candlepunch.core.geometry.Glyph {
        val corners =
            listOf(50 to 0, 350 to 0, 350 to 400, 50 to 400).map { (x, y) ->
                com.asoc.candlepunch.core.geometry
                    .Point(x, y)
            }
        val points =
            corners.flatMapIndexed { i, p ->
                listOf(p to true, p to false, corners[(i + 1) % corners.size] to false).map { (at, on) ->
                    com.asoc.candlepunch.core.geometry
                        .ContourPoint(at, on)
                }
            }
        val contour =
            com.asoc.candlepunch.core.geometry
                .Contour(points, com.asoc.candlepunch.core.geometry.CurveFormat.CUBIC)
        return com.asoc.candlepunch.core.geometry
            .Glyph(name, 400, listOf(contour))
    }

    @Test
    fun deletingTheLetterGoesOnToTheNextAndUndoComesBackToIt() {
        val (session, controller) = controllerOn("I", "J")
        assertNull(controller.whyNotDeleted())
        controller.deleteLetter()
        val (next, said) = assertNotNull(host.to)
        assertEquals("J", next.glyph)
        assertTrue("I is out of the font" in said, said)
        assertNull(
            session.state.value.font
                .glyph(GlyphRef(next.master, "I")),
        )

        val onNext = DrawController(session, DrawTestProjects.editor(session, "J"), host)
        onNext.wentThrough(session.undoStep(), undone = true)
        assertEquals("I", host.to!!.first.glyph)
        assertNotNull(
            session.state.value.font
                .glyph(GlyphRef(next.master, "I")),
        )
    }

    @Test
    fun theOnlyLetterIsNotDeleted() {
        val (session, controller) = controllerOn("I")
        assertTrue("only letter" in assertNotNull(controller.whyNotDeleted()))
        controller.deleteLetter()
        assertNull(host.to)
        assertEquals(
            1,
            session.state.value.font.masters
                .single()
                .ufo.glyphs.size,
        )
    }

    @Test
    fun aNameThatWillNotDoIsAnsweredAndAGoodOneClosesTheQuestion() {
        val (session, controller) = controllerOn("I", "J")
        controller.renaming = true
        assertEquals("The font has a J already.", controller.renameLetter("J"))
        assertTrue(controller.renaming, "the question stays until it is answered or put away")
        assertNull(controller.renameLetter("é"))
        assertTrue(!controller.renaming)
        assertEquals("eacute", host.to!!.first.glyph)
        assertNotNull(
            session.state.value.font
                .glyph(host.to!!.first),
        )
    }
}
