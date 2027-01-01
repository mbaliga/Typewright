// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.puck

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.Vec2
import com.asoc.candlepunch.ui.toIntOffset
import com.asoc.candlepunch.ui.toVec2
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.MotionTokens
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.TimeSource

/**
 * The puck's live UI state: everything [Puck] needs to render and that other glass elements
 * ([RadialDial], [UnfoldedToolList]) need to read. Deliberately separate from [PuckGestureState]
 * (P4a's own pure state, re-exposed here as a Compose snapshot so reads trigger recomposition)
 * and from [PuckPinState] (position only).
 *
 * [primitivesMenuStage]/[selectedPrimitiveKind]/[activeConstruction] are P5b's own addition
 * (task "primitives entry-method sub-menu" / "Construct inspector"): when [currentTool] is
 * [Tool.PRIMITIVES], the puck's own tap-to-unfold gesture (see [Puck]'s own `handleOutputs`)
 * drives this two-level menu instead of the plain [tools] list -- see [PrimitivesMenuStage]'s own
 * KDoc for why tap is reused rather than a new gesture invented for it. They live here, next to
 * [toolListUnfolded], rather than in a second parallel state holder, because they are exactly the
 * same kind of thing: puck-glass UI state a `remember` block owns for the lifetime of one
 * [Puck] composition.
 */
class PuckUiState(
    initialTools: List<Tool> = Tool.ORDERED,
) {
    val tools: List<Tool> = initialTools
    var toolIndex: Int by mutableStateOf(0)
        internal set
    var gestureState: PuckGestureState by mutableStateOf(PuckGestureState.Idle)
        internal set
    var toolListUnfolded: Boolean by mutableStateOf(false)
        internal set
    var primitivesMenuStage: PrimitivesMenuStage by mutableStateOf(PrimitivesMenuStage.CLOSED)
        internal set
    var selectedPrimitiveKind: PrimitiveKind? by mutableStateOf(null)
        internal set

    /** The shape the Primitives tool drags out on the sheet, or null until one is picked. */
    var primitiveKind: PrimitiveKind? by mutableStateOf(null)
        internal set

    /** The live, not-yet-baked instance the primitives menu last created ([defaultPrimitiveInstance]), read by the Construct inspector ([com.asoc.candlepunch.ui.glass.constructInspectorFields]). `null` until an entry method has been picked at least once. */
    var activeConstruction: ActiveConstruction? by mutableStateOf(null)
        internal set

    val currentTool: Tool get() = tools[((toolIndex % tools.size) + tools.size) % tools.size]

    /** True while a finger is down on the puck, whatever it is becoming (a tap, a swipe, the radial, a grip drag). */
    var fingerOnPuck: Boolean by mutableStateOf(false)
        internal set

    /** True once a touch on the canvas has taken the held puck as its modifier: the puck's own tap, swipe and radial are then off until the finger lifts. */
    var usedAsModifier: Boolean by mutableStateOf(false)
        internal set

    /**
     * True while the puck is held as a modifier for the other hand (INTERACTION_V1 §4.1: hold the puck
     * and drag on the canvas to keep a move on one axis). A finger resting on the puck that has not yet
     * become a swipe, the radial or a grip drag counts, and so does one a canvas touch already took.
     */
    val modifierHeld: Boolean
        get() = fingerOnPuck && (usedAsModifier || gestureState is PuckGestureState.HoldTimerRunning)

    /** A canvas touch takes the held puck as its modifier: the puck stops waiting to become a tap or the radial, and its release does nothing. */
    fun takeHoldAsModifier() {
        if (modifierHeld) usedAsModifier = true
    }

    /** Makes [kind] the shape the Primitives tool drags out, and Primitives the current tool. */
    fun selectPrimitive(kind: PrimitiveKind) {
        primitiveKind = kind
        selectedPrimitiveKind = kind
        activeConstruction = null
        selectTool(Tool.PRIMITIVES)
    }

    /** Whether a list hangs from the puck: the tools, or the Primitives tool's shapes. */
    val listOpen: Boolean get() = toolListUnfolded || primitivesMenuStage != PrimitivesMenuStage.CLOSED

    /** [selectTool], with whatever list was open put away. */
    fun chooseTool(tool: Tool) {
        selectTool(tool)
        toolListUnfolded = false
        primitivesMenuStage = PrimitivesMenuStage.CLOSED
    }

    /** Makes [tool] the current tool (a tool key, the desktop rail); does nothing if this puck does not offer it. */
    fun selectTool(tool: Tool) {
        val at = tools.indexOf(tool)
        if (at >= 0) toolIndex = at
    }
}

@Composable
fun rememberPuckUiState(tools: List<Tool> = Tool.ORDERED): PuckUiState = remember { PuckUiState(tools) }

/**
 * The tool puck (UI_SPEC §3 "Puck"), wired to P4a's [reducePuckGesture] through **one**
 * `pointerInput` block built on `awaitEachGesture`/`awaitFirstDown` -- `docs/
 * ARCHITECTURE_REVIEW.md` §4.2's exact recommendation ("Detect with `awaitEachGesture` +
 * `awaitFirstDown` + `withTimeoutOrNull(max(380, longPressTimeoutMillis))`"), not
 * `detectTransformGestures`/`detectTapGestures` run separately, since those each own the whole
 * gesture and cannot arbitrate hold-vs-swipe-vs-tap-vs-grip themselves.
 *
 * GESTURE HONESTY (CLAUDE.md law 4): this wiring is implemented per the reviewed spec and driven
 * by P4a's own unit-tested [reducePuckGesture]; it has not run on a real touchscreen, stylus or
 * trackpad (no device in this container). Only that the *reducer* behaves correctly for a given
 * input sequence is verified (`PuckGestureMachineTest`); that Compose's pointer APIs deliver the
 * sequence this code assumes is owner-verified on device only.
 */
@Composable
fun Puck(
    state: PuckUiState,
    pin: PuckPinState,
    texture: CanvasTexture,
    canvasSizeDp: Vec2,
    /**
     * The sheet's current view centre, in font units (P5b: "creates a default-parameterized
     * instance of that primitive at the sheet's current view centre"). Read once, at the moment
     * an entry method is picked ([PrimitivesMenuStage.ENTRY_METHOD] -> [defaultPrimitiveInstance]),
     * not tracked live -- the created [ActiveConstruction] does not itself follow the camera
     * afterwards (the on-canvas point-picking/dragging flow this would need is this task's own
     * documented deferral, see [PrimitiveKind]'s KDoc).
     */
    viewCentreFontUnits: () -> Point = { Point(0, 0) },
    config: PuckGestureConfig = PuckGestureConfig(),
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val machine = remember(config) { PuckGestureMachine(config) }
    val rollAnim = remember { Animatable(0f) }

    fun geometryNow() = PuckGeometry(center = pin.center)

    fun handleOutputs(outputs: List<PuckOutputEvent>) {
        for (event in outputs) {
            when (event) {
                PuckOutputEvent.ToolListToggled -> {
                    // P5b: on the Primitives tool, the puck's one tap-to-unfold gesture drives the
                    // primitive-kind/entry-method menu instead of the plain tool list -- the
                    // explorer shows no dedicated screen for this two-level content (task's own
                    // "the explorer does NOT show this specific two-level content anywhere"), so
                    // reusing the puck's existing, documented tap affordance (UI_SPEC §3: "Tap:
                    // unfold the collapsible tool list") is this task's own reasonable reading,
                    // recorded in docs/OPEN_QUESTIONS.md, rather than inventing a second gesture.
                    if (state.currentTool == Tool.PRIMITIVES) {
                        state.primitivesMenuStage =
                            if (state.primitivesMenuStage == PrimitivesMenuStage.CLOSED) {
                                PrimitivesMenuStage.KIND
                            } else {
                                PrimitivesMenuStage.CLOSED
                            }
                    } else {
                        state.toolListUnfolded = !state.toolListUnfolded
                    }
                }

                is PuckOutputEvent.ToolCycled -> {
                    state.toolIndex += event.steps
                    scope.launch {
                        rollAnim.snapTo(0f)
                        rollAnim.animateTo(1f, tween(MotionTokens.PUCK_ICON_ROLL_MS))
                    }
                }

                // state.gestureState (set below) already reflects RadialOpen; nothing further to do.
                is PuckOutputEvent.RadialOpened -> {}

                // Haptic hook point (review §4.2 rec. 4: SegmentFrequentTick); desktop/wasmJs have
                // no vibrator (UI_SPEC §6, brief §6: "Android only in v1").
                is PuckOutputEvent.RadialDetentTicked -> {}

                is PuckOutputEvent.RadialCommitted -> {
                    // The ring has eight sectors and the sheet offers fewer tools: a sector with no tool in it chooses nothing.
                    if (event.sector < state.tools.size) state.toolIndex = event.sector
                }

                PuckOutputEvent.RadialCancelled -> {}

                is PuckOutputEvent.GripDragged -> {
                    pin.dragTo(pin.center + event.delta)
                }

                is PuckOutputEvent.GripReleased -> {
                    val target = pin.nearestEdgeTarget(canvasSizeDp)
                    scope.launch { pin.animateReleaseTo(target) }
                }
            }
        }
        state.gestureState = machine.state
    }

    val holding = state.gestureState is PuckGestureState.RadialOpen
    val dragging = state.gestureState is PuckGestureState.GripDragging
    val targetScale =
        if (holding) {
            0.94f
        } else if (dragging) {
            1.06f
        } else {
            1.0f
        }
    // UI_SPEC §3: "dragging (no transition, scale 1.06)" -- everything else eases.
    val scale by animateFloatAsState(targetValue = targetScale, animationSpec = if (dragging) snap() else tween(150))

    val diameterDp = PuckGestureDefaults.PUCK_DIAMETER_DP
    val placement = remember { PuckPlacement() }
    // The pointer layer sits outside the scale, so the positions it reports are the box's own unscaled ones.
    Box(
        modifier =
            modifier
                .offset { (pin.center - Vec2(diameterDp / 2.0, diameterDp / 2.0)).toIntOffset(density) }
                .size(diameterDp.dp)
                .onGloballyPositioned { placement.topLeftDp = it.positionInParent().toVec2(density) }
                .pointerInput(config) {
                    puckGestureArbiter(
                        density = density,
                        config = config,
                        geometryProvider = ::geometryNow,
                        placement = placement,
                        machine = machine,
                        state = state,
                        onOutputs = ::handleOutputs,
                    )
                }.clearAndSetSemantics {
                    // The gestures above are for a hand on the glass. A screen reader or a switch gets a button that opens the list of tools.
                    role = Role.Button
                    contentDescription = "Tool: ${state.currentTool.label}"
                    stateDescription = if (state.listOpen) "List of tools open" else "Press for the other tools"
                    onClick(label = if (state.listOpen) "Close the list" else "Choose a tool") {
                        handleOutputs(listOf(PuckOutputEvent.ToolListToggled))
                        true
                    }
                    // Primitives opens its shapes instead of the list, so every tool is also an action of the button itself.
                    customActions =
                        state.tools.filter { it != state.currentTool }.map { tool ->
                            CustomAccessibilityAction(tool.label) {
                                state.chooseTool(tool)
                                true
                            }
                        }
                }.scale(scale),
        contentAlignment = Alignment.Center,
    ) {
        PuckBody(
            texture = texture,
            tool = state.currentTool,
            rollProgress = if (state.gestureState == PuckGestureState.Idle) rollAnim.value else 0f,
            showLabel = !holding,
        )
    }

    val radialState = state.gestureState
    if (radialState is PuckGestureState.RadialOpen) {
        RadialDial(state = radialState, tools = state.tools, texture = texture, density = density)
    }

    if (state.toolListUnfolded) {
        UnfoldedToolList(
            pin = pin,
            tools = state.tools,
            currentIndex = state.toolIndex,
            texture = texture,
            canvasSizeDp = canvasSizeDp,
        ) { index ->
            state.toolIndex = index
            state.toolListUnfolded = false
        }
    }

    // P5b: the Primitives tool's own two-level unfolded list (kind, then that kind's entry
    // methods) -- see PuckOutputEvent.ToolListToggled's own handling above for why this reuses
    // the puck's tap gesture, and PrimitivesMenuStage's KDoc for the two stages.
    when (state.primitivesMenuStage) {
        PrimitivesMenuStage.CLOSED -> {}

        PrimitivesMenuStage.KIND -> {
            PrimitiveKindMenu(pin = pin, texture = texture, canvasSizeDp = canvasSizeDp) { kind ->
                // The shapes on offer are the ones a drag on the sheet makes; picking one arms the drag.
                state.selectPrimitive(kind)
                state.primitivesMenuStage = PrimitivesMenuStage.CLOSED
            }
        }

        PrimitivesMenuStage.ENTRY_METHOD -> {
            val kind = state.selectedPrimitiveKind
            if (kind == null) {
                state.primitivesMenuStage = PrimitivesMenuStage.CLOSED
            } else {
                PrimitiveEntryMethodMenu(pin = pin, kind = kind, texture = texture, canvasSizeDp = canvasSizeDp) { methodIndex ->
                    state.activeConstruction = defaultPrimitiveInstance(kind, methodIndex, viewCentreFontUnits())
                    state.primitivesMenuStage = PrimitivesMenuStage.CLOSED
                }
            }
        }
    }
}

/**
 * The one pointer arbiter for the puck (see [Puck]'s own doc). Runs for the lifetime of the
 * composable ([Modifier.pointerInput]'s own `awaitEachGesture` loop starts a fresh gesture per
 * down), converting raw [androidx.compose.ui.input.pointer.PointerInputChange]s into P4a's
 * Compose-free [PuckInputEvent]s and feeding them to [machine]. [nowMs] is a session-relative
 * monotonic clock ([TimeSource.Monotonic]); [PuckGestureState]'s own timestamps are bookkeeping
 * only (`reducePuckGesture` never gates a transition on an absolute time value), so a clock that
 * is not wall-clock-synchronised across platforms is exactly as correct as one that is.
 */
private suspend fun PointerInputScope.puckGestureArbiter(
    density: Density,
    config: PuckGestureConfig,
    geometryProvider: () -> PuckGeometry,
    placement: PuckPlacement,
    machine: PuckGestureMachine,
    state: PuckUiState,
    onOutputs: (List<PuckOutputEvent>) -> Unit,
) {
    val clockOrigin = TimeSource.Monotonic.markNow()

    fun nowMs(): Long = clockOrigin.elapsedNow().inWholeMilliseconds

    // Pointer positions are reported inside the puck's box; the machine works in the parent's dp.
    fun parentPosition(local: Offset): Vec2 = placement.toParent(local.toVec2(density))

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        state.usedAsModifier = false
        state.fingerOnPuck = true
        try {
            val downTimeMs = nowMs()
            onOutputs(machine.onEvent(PuckInputEvent.PointerDown(parentPosition(down.position), downTimeMs), geometryProvider()))

            // review §4.2 recommendation 2: "withTimeoutOrNull(max(380, longPressTimeoutMillis))".
            // PuckGestureConfig.holdTimeoutMs already applies that floor (PuckGestureConfig.kt).
            val deadlineMs = downTimeMs + config.holdTimeoutMs
            var holdArmed = true
            var handedOver = false
            val pointerId = down.id

            while (true) {
                val remaining = deadlineMs - nowMs()
                val event =
                    when {
                        holdArmed && remaining > 0 -> withTimeoutOrNull(remaining) { awaitPointerEvent() }
                        holdArmed -> null
                        else -> awaitPointerEvent()
                    }

                // A touch on the canvas took this hold as its modifier: the puck stops being a tap, a swipe or the radial.
                if (!handedOver && state.usedAsModifier) {
                    handedOver = true
                    holdArmed = false
                    onOutputs(machine.onEvent(PuckInputEvent.PointerCancel(nowMs()), geometryProvider()))
                }

                if (event == null) {
                    holdArmed = false
                    if (!handedOver) onOutputs(machine.onEvent(PuckInputEvent.HoldTimeout(nowMs()), geometryProvider()))
                    continue
                }

                val change = event.changes.firstOrNull { it.id == pointerId } ?: continue

                if (change.isConsumed && !change.pressed) {
                    // Consumed elsewhere (e.g. the root sheet arbiter) and released: treated as a
                    // platform cancel (review §4.2 rec. 2: "... and on pointer cancel").
                    change.consume()
                    if (!handedOver) onOutputs(machine.onEvent(PuckInputEvent.PointerCancel(nowMs()), geometryProvider()))
                    break
                }

                if (!change.pressed) {
                    change.consume()
                    if (!handedOver) onOutputs(machine.onEvent(PuckInputEvent.PointerUp(nowMs()), geometryProvider()))
                    break
                }

                change.consume()
                if (handedOver) continue
                onOutputs(machine.onEvent(PuckInputEvent.PointerMove(parentPosition(change.position), nowMs()), geometryProvider()))
                if (machine.state !is PuckGestureState.HoldTimerRunning) holdArmed = false
            }
        } finally {
            // Whatever ended the gesture (a lift, a cancel, the composable leaving), nothing stays open.
            if (machine.state !=
                PuckGestureState.Idle
            ) {
                onOutputs(machine.onEvent(PuckInputEvent.PointerCancel(nowMs()), geometryProvider()))
            }
            state.fingerOnPuck = false
            state.usedAsModifier = false
        }
    }
}

/** The circle is narrow where the label stands, so a long name is set closer and smaller. */
private fun puckLabelFor(tool: Tool) =
    if (tool.label.length <= ROOMY_LABEL) Typography.puckLabel else Typography.puckLabel.copy(fontSize = 8.sp, letterSpacing = 0.02.em)

private const val ROOMY_LABEL = 6

@Composable
private fun PuckBody(
    texture: CanvasTexture,
    tool: Tool,
    rollProgress: Float,
    showLabel: Boolean,
) {
    val ink = texture.ink.toColor()
    val canvas = texture.canvas.toColor()
    val diameterDp = PuckGestureDefaults.PUCK_DIAMETER_DP

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(diameterDp.dp)) {
        Canvas(Modifier.size(diameterDp.dp)) {
            drawCircle(color = ink, radius = size.minDimension / 2f)
            // Grip: "18x3 dp bar at the top inside the circle (canvas at 45%)" (UI_SPEC §3).
            val gripWidth = 18.dp.toPx()
            val gripY = 9.dp.toPx()
            drawLine(
                color = canvas.copy(alpha = 0.45f),
                start = Offset(size.width / 2f - gripWidth / 2f, gripY),
                end = Offset(size.width / 2f + gripWidth / 2f, gripY),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // "rolling (icon slides up 6 dp and fades to 20% for 110 ms on tool change)" -- a
        // dip-and-return over rollProgress 0..1, not a settle-and-hold (no reference video exists
        // to confirm the exact curve; this is a documented, reasonable reading of the sentence).
        val phase = sin(PI * rollProgress).toFloat().coerceIn(0f, 1f)
        val iconAlpha = 1f - 0.8f * phase
        val iconOffsetDp = -6f * phase
        Box(modifier = Modifier.offset(y = iconOffsetDp.dp)) {
            ToolIcon(tool = tool, color = canvas.copy(alpha = iconAlpha))
        }
        if (showLabel) {
            Box(modifier = Modifier.offset(y = 20.dp)) {
                BasicText(text = tool.label.uppercase(), style = puckLabelFor(tool).copy(color = canvas))
            }
        }
    }
}

/**
 * The real tool icon (P5b; replaces task P4b's own documented "minimal geometric stand-in" --
 * that KDoc's own words -- now that P5b's own task explicitly asks to "reproduce these paths
 * faithfully... the same way `Puck.kt`'s existing `ToolIcon` composable draws SELECT/PEN/SHAPE
 * today... and feel free to also correct the existing 3 icons"). UI_SPEC §3: "canvas-coloured
 * icon (26 dp, 1.6 stroke)" -- [drawToolIcon] (`ToolIcons.kt`) does the actual path tracing, from
 * the explorer's own `ic-*` symbol defs, shared with [RadialDial]'s own per-sector glyph and
 * [UnfoldedToolList]'s own 18 dp row icon (its own `sizeDp` here).
 */
@Composable
fun ToolIcon(
    tool: Tool,
    color: Color,
    sizeDp: Dp = 26.dp,
) {
    Canvas(Modifier.size(sizeDp)) {
        drawToolIcon(tool = tool, topLeft = Offset.Zero, boxSizePx = size.width, color = color)
    }
}
