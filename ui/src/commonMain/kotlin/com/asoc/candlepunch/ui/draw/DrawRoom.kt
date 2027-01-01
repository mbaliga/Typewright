// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.asoc.candlepunch.brief.planFor
import com.asoc.candlepunch.brief.resolveBrief
import com.asoc.candlepunch.core.geometry.Vec2
import com.asoc.candlepunch.core.geometry.houseSlopes
import com.asoc.candlepunch.core.geometry.outlineBounds
import com.asoc.candlepunch.project.Ethos
import com.asoc.candlepunch.project.GlyphRef
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.ProjectState
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.puck.PrimitiveKind
import com.asoc.candlepunch.ui.puck.PuckUiState
import com.asoc.candlepunch.ui.puck.Tool
import com.asoc.candlepunch.ui.sheet.Room
import com.asoc.candlepunch.ui.sheet.SheetCameraState
import com.asoc.candlepunch.ui.shell.LocalGlyphNav

/** The glass the Draw room must leave free, in dp: below the header, above the inspector row and the deck, and beside the puck. */
data class DrawInsets(
    val top: Double,
    val bottom: Double,
    val left: Double,
    val right: Double,
)

/**
 * The Draw room's open glyph and everything built on it, or the reason there is none: [session] null
 * is "no project open", [glyphName] null is a project with no glyphs. [controller] exists exactly
 * when there is a glyph to edit.
 */
@Stable
class DrawRoom(
    val session: ProjectSession?,
    val glyphName: String?,
    val controller: DrawController?,
    val directory: GlyphDirectory,
    private val fitNow: () -> Unit,
    private val stepTo: (String) -> Unit,
    private val spaceNow: () -> DrawSpace,
) {
    /** Where the glyph is on screen right now: the map between font units and screen dp, for a host that needs to point at part of it. */
    fun space(): DrawSpace = spaceNow()

    /** Puts the glyph back in the middle of the free area at the size that fits (fit glyph, Ctrl 0, double-tap on empty canvas). */
    fun fit() = fitNow()

    /** Goes to the glyph named [name]. */
    fun goTo(name: String) = stepTo(name)

    /** Goes to the glyph [delta] places after (or before, when negative) the open one, in the font's order, wrapping at the ends. */
    fun stepGlyph(delta: Int) {
        directory.step(glyphName, delta)?.let(stepTo)
    }
}

/** The code points the project's brief asks to be drawn, in its order. */
private fun lettersInPlanOrder(state: ProjectState?): List<Int> {
    val ethos =
        state
            ?.meta
            ?.manifest
            ?.brief
            ?.ethos ?: Ethos()
    return runCatching { planFor(resolveBrief(ethos, null)).flatMap { step -> step.glyphs.map { it.code } } }.getOrDefault(emptyList())
}

/** The letter Draw shows when the router holds none, or null for a font with none: what "the letter in hand" is until the person picks one. */
internal fun firstLetterInDraw(project: OpenProject): String? =
    GlyphDirectory
        .of(
            project.master
                ?.ufo
                ?.glyphs
                .orEmpty(),
        ).defaultGlyph(lettersInPlanOrder(project.state))

/**
 * Finds the glyph Draw is on and builds its controller. Which glyph: the one the router holds
 * ([LocalGlyphNav]), if the open project has it; otherwise the first glyph of the brief's drawing
 * order that the project has, otherwise the project's first glyph; with no project open, none (never
 * a fixture). The camera is fitted to the glyph when the glyph changes and when the first real size
 * arrives, and when a person asks, but only while the camera is in the Draw room; never because the
 * window changed shape.
 */
@Composable
fun rememberDrawRoom(
    cameraState: SheetCameraState,
    canvasSizeDp: Vec2,
    sizeMeasured: Boolean,
    insets: DrawInsets,
    puck: PuckUiState,
    onOpenPalette: (goToGlyph: Boolean) -> Unit,
    onShowWords: () -> Unit,
    onShowShortcuts: () -> Unit,
    onTick: () -> Unit = {},
    onThump: () -> Unit = {},
): DrawRoom {
    val workspace = LocalProjectWorkspace.current
    val session: ProjectSession? = workspace?.current?.collectAsState()?.value
    val projectState = session?.state?.collectAsState()?.value
    val nav = LocalGlyphNav.current
    var localChoice by remember { mutableStateOf<String?>(null) }

    val openWeight = session?.openMaster?.collectAsState()?.value
    val master = projectState?.font?.masterOrDefault(openWeight)
    val glyphs = master?.ufo?.glyphs.orEmpty()
    val directory = remember(glyphs) { GlyphDirectory.of(glyphs) }
    val planOrder = remember(session, glyphs.isEmpty()) { lettersInPlanOrder(projectState) }
    val wanted = nav?.current ?: localChoice
    val glyphName = if (directory.entry(wanted) != null) wanted else directory.defaultGlyph(planOrder)

    val latestInsets by rememberUpdatedState(insets)
    val latestSize by rememberUpdatedState(canvasSizeDp)
    val latestPalette by rememberUpdatedState(onOpenPalette)
    val latestWords by rememberUpdatedState(onShowWords)
    val latestShortcuts by rememberUpdatedState(onShowShortcuts)
    val latestTick by rememberUpdatedState(onTick)
    val latestThump by rememberUpdatedState(onThump)
    val latestNav by rememberUpdatedState(nav)
    val latestGlyphName by rememberUpdatedState(glyphName)
    val latestDirectory by rememberUpdatedState(directory)

    val fit: () -> Unit = fit@{
        // Fitting is for the Draw room: with the camera in another room it would drag that room's view into Draw's world.
        if (cameraState.currentRoom != Room.DRAW) return@fit
        val name = latestGlyphName
        val live = session?.state?.value
        val drawn = live?.font?.masterOrDefault(session.openMaster.value)
        val current = drawn?.ufo?.glyphs?.firstOrNull { it.name == name }
        if (current != null) {
            val info = drawn.ufo.fontInfo
            val bounds = current.outlineBounds()
            val (lowest, highest) = DrawFit.heights(bounds?.yMin, bounds?.yMax, drawMetricsFor(info))
            val area =
                FitArea(
                    widthDp = latestSize.x,
                    heightDp = latestSize.y,
                    topDp = latestInsets.top,
                    bottomDp = latestInsets.bottom,
                    leftDp = latestInsets.left,
                    rightDp = latestInsets.right,
                )
            cameraState.snapTo(fitCamera(current.advanceWidth, lowest, highest, area))
        }
    }
    val latestFit by rememberUpdatedState(fit)

    val step: (String) -> Unit = { name -> latestNav?.select?.invoke(name) ?: run { localChoice = name } }

    val latestSession by rememberUpdatedState(session)
    // What to say once the letter an undo went to is open: it has a controller of its own, which does not know why it was opened.
    val arriving = remember(session) { mutableStateOf<Pair<GlyphRef, String>?>(null) }
    val host =
        remember(cameraState, puck, arriving) {
            object : DrawHost {
                override fun pickTool(tool: Tool) {
                    puck.selectTool(tool)
                }

                override fun pickPrimitive(kind: PrimitiveKind) {
                    puck.selectPrimitive(kind)
                }

                override fun fitGlyph() = latestFit()

                override fun actualSize() {
                    val centre = Vec2(latestSize.x / 2.0, (latestInsets.top + (latestSize.y - latestInsets.bottom)) / 2.0)
                    cameraState.snapTo(cameraState.camera.zoomedTo(1.0 / DrawWorld.UNIT_DP, centre))
                }

                override fun stepGlyph(delta: Int) {
                    latestDirectory.step(latestGlyphName, delta)?.let { step(it) }
                }

                override fun openPalette(goToGlyph: Boolean) = latestPalette(goToGlyph)

                override fun goTo(
                    ref: GlyphRef,
                    said: String,
                ) {
                    arriving.value = ref to said
                    latestSession?.openMaster(ref.master)
                    step(ref.glyph)
                }

                override fun showWords() = latestWords()

                override fun showShortcuts() = latestShortcuts()

                override fun tick() = latestTick()

                override fun thump() = latestThump()
            }
        }

    // One pen for the whole weight: the width and the ends stay as they were from one glyph to the next.
    val habit = remember(session, master?.id) { PenHabit(measuredStem(glyphs), houseSlopes(glyphs)) }
    val controller =
        remember(session, master?.id, glyphName, host) {
            val name = glyphName
            val editor = if (session != null && name != null) DrawEditor.forGlyph(session, name) else null
            if (session != null && editor != null) DrawController(session, editor, host, habit) else null
        }
    DisposableEffect(controller) {
        onDispose {
            controller?.end()
            controller?.layAside()
        }
    }
    LaunchedEffect(controller, arriving.value) {
        val (ref, said) = arriving.value ?: return@LaunchedEffect
        if (controller?.editor?.ref != ref) return@LaunchedEffect
        controller.say(said)
        arriving.value = null
    }

    // A glyph is fitted once, when it is first on screen at a real size in the Draw room: not on a later resize, and not while the
    // camera is in another room or still flying (the view the person had there is theirs). Coming back to a glyph already fitted
    // restores the view it was left in.
    var fittedFor by remember { mutableStateOf<Pair<ProjectSession?, String?>?>(null) }
    val inDraw by remember(cameraState) { derivedStateOf { cameraState.currentRoom == Room.DRAW && !cameraState.flying } }
    val fitKey = session to glyphName
    LaunchedEffect(fitKey, sizeMeasured, controller, inDraw, fittedFor) {
        if (controller != null && sizeMeasured && inDraw && fittedFor != fitKey) {
            latestFit()
            fittedFor = fitKey
        }
    }

    return remember(session, glyphName, controller, directory) {
        DrawRoom(session, glyphName, controller, directory, fitNow = {
            latestFit()
        }, stepTo = step, spaceNow = { DrawSpace.of(cameraState.camera) })
    }
}
