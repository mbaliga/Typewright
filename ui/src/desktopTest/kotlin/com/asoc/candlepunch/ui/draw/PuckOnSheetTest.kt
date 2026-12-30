// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.Vec2
import com.asoc.candlepunch.ui.puck.PuckEdge
import com.asoc.candlepunch.ui.puck.PuckGestureDefaults
import com.asoc.candlepunch.ui.puck.PuckGestureState
import com.asoc.candlepunch.ui.puck.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The puck on the real sheet, driven by touch pointers: where a finger lands is where the puck is, the
 * grip carries it to the nearer edge, a tap unfolds the tools, a swipe changes the tool, and a held
 * finger opens the tool ring on the puck's own centre. Touch on a real screen is owner-verified on a
 * device only.
 */
class PuckOnSheetTest {
    private fun on(
        x: Int,
        y: Int,
    ) = ContourPoint(Point(x, y), onCurve = true)

    private fun slab(): Glyph =
        Glyph(
            "I",
            400,
            listOf(
                Contour(
                    listOf(
                        on(50, 0),
                        ContourPoint(Point(50, 0), false),
                        ContourPoint(Point(350, 0), false),
                        on(350, 0),
                        ContourPoint(Point(350, 0), false),
                        ContourPoint(Point(350, 400), false),
                        on(350, 400),
                        ContourPoint(Point(350, 400), false),
                        ContourPoint(Point(50, 400), false),
                        on(50, 400),
                        ContourPoint(Point(50, 400), false),
                        ContourPoint(Point(50, 0), false),
                    ),
                    CurveFormat.CUBIC,
                ),
            ),
        )

    private fun withSlab(block: DrawSheetRig.() -> Unit) = withDrawSheet(DrawTestProjects.small(slab()), "I", 720, 1560, 2f, block = block)

    private val radius = PuckGestureDefaults.PUCK_DIAMETER_DP / 2.0

    @Test
    fun theGripCarriesThePuckAcrossTheScreenAndItPinsToTheNearerEdgeWhenLetGo() =
        withSlab {
            val start = pin.center
            val grip = Vec2(start.x, start.y - 25.0)
            press(grip, type = PointerType.Touch)
            // 148 dp to the right and 90 down, in steps: the finger and the puck stay together all the way.
            for (i in 1..10) {
                val at = Vec2(grip.x + 14.8 * i, grip.y + 9.0 * i)
                move(at, type = PointerType.Touch)
                assertEquals(start.x + 14.8 * i, pin.center.x, 0.05, "the puck is under the finger at step $i")
                assertEquals(start.y + 9.0 * i, pin.center.y, 0.05)
            }
            release(Vec2(grip.x + 148.0, grip.y + 90.0), type = PointerType.Touch)
            frames(700L)
            assertEquals(PuckEdge.RIGHT, pin.edge, "past the middle it goes to the right edge")
            assertEquals(360.0 - 18.0 - radius, pin.center.x, 0.05)
            assertEquals(start.y + 90.0, pin.center.y, 0.05, "at the height it was let go")
            assertEquals(PuckGestureState.Idle, puck.gestureState)
        }

    @Test
    fun aTapOnThePuckUnfoldsTheToolListAndAnotherTapFoldsItAgain() =
        withSlab {
            val body = Vec2(pin.center.x, pin.center.y + 10.0)
            press(body, type = PointerType.Touch)
            release(body, type = PointerType.Touch)
            assertTrue(puck.toolListUnfolded)
            press(body, type = PointerType.Touch)
            release(body, type = PointerType.Touch)
            assertEquals(false, puck.toolListUnfolded)
        }

    /** Every node a screen reader meets on the sheet. */
    private fun DrawSheetRig.nodes(): List<SemanticsNode> {
        fun under(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap { under(it) }
        return scene.semanticsOwners.flatMap { under(it.rootSemanticsNode) }
    }

    private fun DrawSheetRig.puckNode(): SemanticsNode =
        nodes().single {
            it.config
                .getOrNull(SemanticsProperties.ContentDescription)
                .orEmpty()
                .any { words -> words.startsWith("Tool: ") }
        }

    @Test
    fun aScreenReaderFindsThePuckAsAButtonThatOpensTheListAndNamesEveryTool() =
        withSlab {
            val button = puckNode()
            assertEquals(Role.Button, button.config[SemanticsProperties.Role])
            assertEquals(listOf("Tool: Select"), button.config[SemanticsProperties.ContentDescription])
            assertTrue(checkNotNull(button.config[SemanticsActions.OnClick].action).invoke())
            frames(100L)
            assertTrue(puck.toolListUnfolded, "pressing it does what a tap does")
            assertEquals(puck.tools.size, nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton })

            val pen = puckNode().config[SemanticsActions.CustomActions].single { it.label == "Pen" }
            assertTrue(pen.action())
            frames(100L)
            assertEquals(Tool.PEN, puck.currentTool)
            assertEquals(false, puck.toolListUnfolded, "and the list goes away")
            assertEquals(listOf("Tool: Pen"), puckNode().config[SemanticsProperties.ContentDescription])
        }

    @Test
    fun sweepingAFingerDownThePuckCyclesTheTool() =
        withSlab {
            val body = Vec2(pin.center.x, pin.center.y + 10.0)
            assertEquals(Tool.SELECT, puck.currentTool)
            press(body, type = PointerType.Touch)
            move(Vec2(body.x, body.y + 40.0), type = PointerType.Touch)
            move(Vec2(body.x, body.y + 80.0), type = PointerType.Touch)
            release(Vec2(body.x, body.y + 80.0), type = PointerType.Touch)
            assertNotEquals(Tool.SELECT, puck.currentTool, "34 dp of travel cycles a tool, and 80 dp cycled it")
        }

    @Test
    fun holdingThePuckOpensTheToolRingOnThePucksOwnCentre() =
        withSlab {
            val body = Vec2(pin.center.x, pin.center.y + 10.0)
            press(body, type = PointerType.Touch)
            Thread.sleep(520)
            frames(2)
            val ring = puck.gestureState as PuckGestureState.RadialOpen
            assertEquals(pin.center, ring.hubCenter, "the hub is the puck's centre in the sheet's own dp")
            release(body, type = PointerType.Touch)
            assertEquals(PuckGestureState.Idle, puck.gestureState)
        }

    @Test
    fun resizingTheWindowRePinsThePuckOnItsEdgeInsteadOfLeavingItBehind() =
        withSlab {
            val before = pin.center
            scene.constraints = Constraints.fixed(1000, 1800)
            frames(6)
            assertEquals(PuckEdge.LEFT, pin.edge)
            assertEquals(before.x, pin.center.x, 1e-6, "still 18 dp from the left edge")
            assertEquals(900.0 * 0.4, pin.center.y, 1e-6, "and still 40% of the way down the taller screen")
        }
}
