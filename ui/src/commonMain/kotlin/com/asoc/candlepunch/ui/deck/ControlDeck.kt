// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.ui.theme.LocalAppearance
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.CloseToken
import com.asoc.candlepunch.ui.tokens.sheetOver
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The navbar (SCREENS_V1 §2): two solid bands that curve about one centre below the screen, and a round button at each end of the upper one.
 *
 * - The lower band holds the five places of the app ([DeckPlace]), always all in sight. Which one is open is an ink pill.
 * - The upper band holds the views of the open place and nothing else: no setting, no switch. A page with one view has no upper band.
 * - The left button shows the font in real words from wherever the person is, and goes back there; or it is the red Close of a page that
 *   commits nothing until it is finished.
 * - The right button is the page's one main action. A page with none has no button.
 *
 * A pill is tapped to or dragged; it springs along its ring and stretches with its speed. On a phone on its side everything is on one ring.
 * On a tablet or a computer the navbar keeps a phone's width, in the middle. Under it the page fades out on a phone, where the page runs
 * beneath; on a wide screen only a rim of ground is cut round the bands, so the page stays readable beside them.
 *
 * It draws what it is given and reports what was pressed. Everything in it is a button or a tab to a screen reader and can be reached with
 * the Tab key.
 */
@Composable
fun ControlDeck(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
    /** The room that is open; its place holds the pill. A page in no place (Learn, the Workbook, the projects) leaves the lower band without one. */
    section: DeckSection? = DeckSection.HOME,
    left: DeckLeftButton = DeckLeftButton.WORDS,
    /** The words are what is showing: the left button is pressed in, and a press goes back. */
    wordsShown: Boolean = false,
    right: DeckRight = DeckRight.NONE,
    /** The views on the upper band. */
    views: List<DeckToggle> = emptyList(),
    /** False in something that is finished or closed before anything else can be done, as the camera is: the lower band is not there. */
    showPlaces: Boolean = true,
    rightDimmed: Boolean = false,
    rightLabel: String? = null,
    sectionStatus: (DeckSection) -> StationStatus? = { null },
    onLeft: () -> Unit = {},
    onRight: () -> Unit = {},
    onRightLong: (() -> Unit)? = null,
    onView: (Int) -> Unit = {},
    onPlace: (DeckPlace) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    // Everything is worked out and drawn in dp; this is how many pixels one is.
    val pixels = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current
    val hapticsOn = LocalAppearance.current?.settings?.haptics ?: true
    val still = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val own = remember { DeckMotion() }
    val motion = LocalDeckMotion.current ?: own
    val place = DeckPlace.of(section)
    val placeIndex = place?.ordinal ?: -1

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val frame = DeckGeometry.frame(maxWidth.value.toDouble(), maxHeight.value.toDouble(), views.isNotEmpty())
        // Labels are measured at one pixel a unit: the canvas is already in dp.
        val unit = Density(1f, 1f)
        val labels =
            remember(views.map { it.label to it.opens }) {
                views.map { measurer.measure(it.label + if (it.opens) " ›" else "", VIEW_STYLE, density = unit) }
            }
        val (viewSeats, viewFit) = remember(frame, labels) { DeckGeometry.viewSeats(frame.views, labels.map { it.size.width.toDouble() }) }
        val placeSeats = remember(frame) { DeckGeometry.placeSeats(frame.places) }
        val placeLabels = remember { DeckPlace.entries.map { measurer.measure(it.label, PLACE_STYLE, density = unit) } }
        val words = remember { measurer.measure(WORDS_MARK, WORDS_STYLE, density = unit) }
        // What the two round buttons do, in a word or two over each: an icon alone is a guess.
        val leftSays = if (left == DeckLeftButton.NONE) null else leftCaption(left, wordsShown)
        val rightSays = if (right.isButton) rightLabel?.takeIf { it.length <= LONGEST_CAPTION } ?: right.words else null
        val captions =
            remember(leftSays, rightSays) {
                listOf(leftSays, rightSays).map { says -> says?.let { measurer.measure(it, CAPTION_STYLE, density = unit) } }
            }
        val viewIndex = views.indexOfFirst { it.on }
        val wide = maxWidth.value > BLOOM_MAX_WIDTH_DP

        LaunchedEffect(placeIndex) { if (placeIndex >= 0) motion.toPlace(placeIndex, still) }
        LaunchedEffect(viewIndex, viewSeats) {
            viewSeats.getOrNull(viewIndex)?.let { motion.toView(views.map { view -> view.label }, it, still) }
        }

        fun tick(strong: Boolean = false) {
            if (hapticsOn) haptics.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        }
        val latestViews by rememberUpdatedState(views)
        val latestOnView by rememberUpdatedState(onView)
        val latestOnPlace by rememberUpdatedState(onPlace)
        val latestPlace by rememberUpdatedState(placeIndex)
        val latestView by rememberUpdatedState(viewIndex)

        Box(
            Modifier
                .fillMaxWidth()
                .height(frame.height.dp)
                .pointerInput(frame, viewSeats, placeSeats, showPlaces) {
                    var band: DeckBand? = null
                    var last = -1

                    fun angleAt(at: Offset) = frame.polar(at.x / pixels.toDouble(), at.y / pixels.toDouble()).second

                    fun hold(at: Offset) {
                        val angle = angleAt(at)
                        val near =
                            if (band === frame.places) {
                                val first = placeSeats.first().centre
                                val step = placeSeats[1].centre - first
                                val held = ((angle - first) / step).coerceIn(0.0, placeSeats.lastIndex.toDouble())
                                motion.heldPlace = held.toFloat()
                                held.roundToInt()
                            } else {
                                val held = angle.coerceIn(viewSeats.first().centre, viewSeats.last().centre)
                                motion.heldView = held.toFloat()
                                DeckGeometry.nearest(viewSeats, held)
                            }
                        if (near != last) {
                            if (last >= 0) tick()
                            last = near
                        }
                    }

                    fun letGo(commit: Boolean) {
                        val was = band ?: return
                        band = null
                        val to = last
                        last = -1
                        if (was === frame.places) {
                            val from = motion.heldPlace ?: return
                            scope.launch {
                                motion.place.snapTo(from)
                                motion.heldPlace = null
                                // Where it settles until the page that was asked for says it is open; a page that asks first keeps its place.
                                motion.toPlace(latestPlace.coerceAtLeast(0), still)
                            }
                            if (commit) {
                                tick(strong = true)
                                latestOnPlace(DeckPlace.entries[to])
                            }
                        } else {
                            val from = motion.heldView ?: return
                            scope.launch {
                                motion.viewCentre.snapTo(from)
                                motion.heldView = null
                                viewSeats.getOrNull(latestView)?.let { motion.toView(latestViews.map { view -> view.label }, it, still) }
                            }
                            if (commit && to != latestView) {
                                tick(strong = true)
                                latestOnView(to)
                            }
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { at ->
                            val under = frame.bandAt(at.x / pixels.toDouble(), at.y / pixels.toDouble())
                            band =
                                when {
                                    under === frame.places && showPlaces && latestPlace >= 0 -> under
                                    under === frame.views && viewSeats.size > 1 && latestView >= 0 -> under
                                    else -> null
                                }
                            if (band != null) hold(at)
                        },
                        onDragEnd = { letGo(commit = true) },
                        onDragCancel = { letGo(commit = false) },
                    ) { change, _ -> if (band != null) hold(change.position) }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                if (!wide) drawFade(texture)
                // Before the first frame has set them going, the pills are where they belong.
                val viewSeat = viewSeats.getOrNull(viewIndex)
                val placeAt = motion.heldPlace ?: motion.place.value.takeIf { it != DeckMotion.UNSET } ?: placeIndex.toFloat()
                val viewAt =
                    motion.heldView ?: motion.viewCentre.value.takeIf { it != DeckMotion.UNSET } ?: viewSeat?.centre?.toFloat() ?: 0f
                val viewHalf = if (motion.viewCentre.value == DeckMotion.UNSET) viewSeat?.half?.toFloat() ?: 0f else motion.viewHalf.value
                withTransform({ scale(pixels, pixels, pivot = Offset.Zero) }) {
                    val paint = DeckPaint(texture)
                    drawGround(frame, paint, buttons = left != DeckLeftButton.NONE || right.isButton, views = views.isNotEmpty())
                    if (showPlaces) {
                        drawBand(frame, frame.places, paint.band)
                        if (placeIndex >= 0) {
                            val first = placeSeats.first().centre
                            val step = placeSeats[1].centre - first
                            val pull = stretch(motion.place.velocity * step, frame.places)
                            drawPill(
                                frame,
                                frame.places,
                                first + placeAt * step,
                                placeSeats.first().half + pull,
                                DeckGeometry.INSET,
                                paint.ink,
                            )
                        }
                        for ((index, seat) in placeSeats.withIndex()) {
                            val on = placeIndex >= 0 && abs(placeAt - index) < 0.5f
                            drawPlace(
                                frame,
                                seat,
                                DeckPlace.entries[index],
                                placeLabels[index],
                                DeckPlace.entries[index].status(sectionStatus),
                                if (on) paint.ground else paint.ink,
                            )
                        }
                    }
                    if (views.isNotEmpty()) {
                        drawBand(frame, frame.views, paint.band)
                        if (viewIndex >= 0) {
                            val pull = stretch(motion.viewCentre.velocity.toDouble(), frame.views)
                            drawPill(frame, frame.views, viewAt.toDouble(), viewHalf + pull, DeckGeometry.VIEW_INSET, paint.ink)
                        }
                        val under = if (viewIndex >= 0) DeckGeometry.nearest(viewSeats, viewAt.toDouble()) else -1
                        for ((index, seat) in viewSeats.withIndex()) {
                            val alpha = if (views[index].enabled) 1f else DIMMED
                            val color = if (index == under) paint.ground else paint.ink
                            drawOnRing(frame, frame.views.radius, seat.centre) {
                                drawLabel(labels[index], color.copy(alpha = alpha), 0f, viewFit.toFloat())
                            }
                        }
                    }
                    drawLeft(frame, left, wordsShown, words, paint, texture.dark)
                    drawRight(frame, right, if (rightDimmed) DIMMED else 1f, paint)
                    // On one ring there is no room over the buttons: that is a phone on its side.
                    if (!frame.oneRing) {
                        captions[0]?.let { drawCaption(frame, frame.leftAngle, it, paint, 1f) }
                        captions[1]?.let { drawCaption(frame, frame.rightAngle, it, paint, if (rightDimmed) DIMMED_WORDS else 1f) }
                    }
                }
            }

            val ring = texture.ink.toColor()
            if (showPlaces) {
                for ((index, seat) in placeSeats.withIndex()) {
                    val at = DeckPlace.entries[index]
                    val status = at.status(sectionStatus)
                    HitArea(
                        description = at.label,
                        frame = frame,
                        ring = frame.places.radius,
                        seat = seat,
                        width = placeSeats[1].centre.minus(placeSeats[0].centre) * frame.places.radius,
                        height = frame.places.thickness,
                        focus = ring,
                        role = Role.Tab,
                        isSelected = index == placeIndex,
                        says = listOfNotNull("Current page".takeIf { index == placeIndex }, status?.word),
                        onClick = { onPlace(at) },
                    )
                }
            }
            for ((index, seat) in viewSeats.withIndex()) {
                HitArea(
                    description = views[index].label,
                    frame = frame,
                    ring = frame.views.radius,
                    seat = seat,
                    width =
                        max(
                            DeckGeometry.MIN_TOUCH,
                            2 * seat.half * frame.views.radius + frame.views.thickness - 2 * DeckGeometry.VIEW_INSET,
                        ),
                    height = frame.views.thickness,
                    focus = ring,
                    role = Role.Tab,
                    isSelected = views[index].on,
                    says = listOfNotNull("Not available yet".takeIf { !views[index].enabled }),
                    onClick = { onView(index) },
                )
            }
            if (left != DeckLeftButton.NONE) {
                HitArea(
                    description = if (left == DeckLeftButton.CLOSE) "Close" else WORDS_LABEL,
                    frame = frame,
                    ring = frame.buttonRing,
                    seat = DeckSeatSpan(frame.leftAngle, 0.0),
                    width = 2 * frame.buttonRadius + BUTTON_SLOP,
                    height = 2 * frame.buttonRadius + BUTTON_SLOP,
                    focus = ring,
                    role = Role.Button,
                    isSelected = left == DeckLeftButton.WORDS && wordsShown,
                    says = emptyList(),
                    onClick = onLeft,
                )
            }
            if (right.isButton) {
                HitArea(
                    description = rightLabel ?: right.words,
                    frame = frame,
                    ring = frame.buttonRing,
                    seat = DeckSeatSpan(frame.rightAngle, 0.0),
                    width = 2 * frame.buttonRadius + BUTTON_SLOP,
                    height = 2 * frame.buttonRadius + BUTTON_SLOP,
                    focus = ring,
                    role = Role.Button,
                    isSelected = false,
                    says = listOfNotNull("Not available yet".takeIf { rightDimmed }),
                    onClick = onRight,
                    onLongClick = onRightLong,
                )
            }
        }
    }
}

/** What the left button says to a screen reader. */
const val WORDS_LABEL = "See it in words"

private val DeckRight.isButton: Boolean get() = this != DeckRight.NONE && this != DeckRight.MENU

/** What a right button says to a screen reader when the page has no better words. */
private val DeckRight.words: String
    get() =
        when (this) {
            DeckRight.PLUS -> "Add"
            DeckRight.REFRESH -> "Run again"
            DeckRight.BUILD -> "Build"
            DeckRight.DOWNLOAD -> "Save"
            DeckRight.SHUTTER -> "Shutter"
            DeckRight.CHECK -> "Done"
            DeckRight.APPROVE -> "Mark as done"
            DeckRight.UNLOCK -> "Unlock"
            DeckRight.SUGGEST -> "Suggest"
            DeckRight.NEXT, DeckRight.MENU, DeckRight.NONE -> "Next"
        }

/** What stands over the left button. */
private fun leftCaption(
    left: DeckLeftButton,
    wordsShown: Boolean,
): String =
    when {
        left == DeckLeftButton.CLOSE -> "Close"
        wordsShown -> "Back"
        else -> "In words"
    }

private const val WORDS_MARK = "abc"

/** A label longer than this is for a screen reader alone, and the button's own word stands over it. */
private const val LONGEST_CAPTION = 14
private const val DIMMED_WORDS = 0.6f
private val CAPTION_STYLE = TextStyle(fontFamily = FontFamily.Default, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
private const val DIMMED = 0.35f
private const val BUTTON_SLOP = 4.0

/** Wider than this the page is readable either side of the navbar, so it is not faded out under it. */
private const val BLOOM_MAX_WIDTH_DP = 640f

private val VIEW_STYLE = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
private val PLACE_STYLE = TextStyle(fontFamily = FontFamily.Default, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
private val WORDS_STYLE = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

private fun degrees(radians: Double): Float = (radians * 180.0 / PI).toFloat()

/** How much longer a pill is while it moves at [velocity] radians a second along [band], in radians: a sixtieth of a second's travel, no more than its own height. */
private fun stretch(
    velocity: Double,
    band: DeckBand,
): Double = min(abs(velocity) / 60.0, band.thickness / 3 / band.radius)

private class DeckPaint(
    texture: CanvasTexture,
) {
    val ink = texture.ink.toColor()
    val ground = texture.canvas.toColor()

    val band: Color = texture.sheetOver()
}

/** On a phone the page runs under the navbar, and goes out as it does. */
private fun DrawScope.drawFade(texture: CanvasTexture) {
    val ground = texture.canvas.toColor()
    drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.55f to ground.copy(alpha = 0.9f), 1f to ground))
}

/**
 * The ground the navbar stands on: one shape under all its parts, whose edge runs along the outer ring, so that a page passing under the
 * navbar ends in one clean curve and nothing of it shows between the bands or beside the buttons.
 */
private fun DrawScope.drawGround(
    frame: DeckFrame,
    paint: DeckPaint,
    buttons: Boolean,
    views: Boolean,
) {
    val onOuterRing = buttons || views || frame.oneRing
    val ring = if (onOuterRing) frame.buttonRing else frame.places.radius
    val outer = ring + (if (onOuterRing) max(frame.views.thickness / 2, frame.buttonRadius) else frame.places.thickness / 2)
    val places = frame.places.to + frame.places.thickness / 2 / frame.places.radius
    val half = max(places, max(frame.rightAngle, -frame.leftAngle) + frame.buttonRadius / ring)
    for (step in SOFT_STEPS downTo 0) {
        val grow = RIM + step * SOFT_STEP
        val radius = outer + grow
        val reach = half + grow / ring
        val path =
            Path().apply {
                for (i in 0..EDGE_POINTS) {
                    val at = frame.at(radius, -reach + 2 * reach * i / EDGE_POINTS)
                    if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
                }
                lineTo(frame.at(radius, reach).x, frame.height.toFloat())
                lineTo(frame.at(radius, -reach).x, frame.height.toFloat())
                close()
            }
        drawPath(path, paint.ground, alpha = if (step == 0) 1f else SOFT_ALPHA)
    }
}

/** How far the ground reaches past the navbar, and the steps in which it goes out beyond that. */
private const val RIM = 7.0
private const val SOFT_STEPS = 4
private const val SOFT_STEP = 2.5
private const val SOFT_ALPHA = 0.3f
private const val EDGE_POINTS = 24

private fun DeckFrame.at(
    radius: Double,
    angle: Double,
): Offset = point(radius, angle).let { (x, y) -> Offset(x.toFloat(), y.toFloat()) }

private fun DrawScope.drawBand(
    frame: DeckFrame,
    band: DeckBand,
    color: Color,
) = drawArcStroke(frame, band.radius, band.from, band.to, band.thickness, color)

private fun DrawScope.drawPill(
    frame: DeckFrame,
    band: DeckBand,
    centre: Double,
    half: Double,
    inset: Double,
    color: Color,
) {
    // A stretched pill stays inside its band.
    val from = max(centre - half, band.from)
    val to = min(centre + half, band.to)
    drawArcStroke(frame, band.radius, min(from, to), max(from, to), band.thickness - 2 * inset, color)
}

private fun DrawScope.drawArcStroke(
    frame: DeckFrame,
    radius: Double,
    from: Double,
    to: Double,
    thickness: Double,
    color: Color,
) {
    if ((to - from) * radius < 0.5) {
        drawCircle(color, (thickness / 2).toFloat(), frame.at(radius, (from + to) / 2))
        return
    }
    val r = radius.toFloat()
    drawArc(
        color = color,
        startAngle = degrees(from) - 90f,
        sweepAngle = degrees(to - from),
        useCenter = false,
        topLeft = Offset(frame.centreX.toFloat() - r, frame.centreY.toFloat() - r),
        size = Size(2 * r, 2 * r),
        style = Stroke(thickness.toFloat(), cap = StrokeCap.Round),
    )
}

/** Draws [content] about the point at [angle] on the ring of [radius], turned to stand on the ring there. */
private fun DrawScope.drawOnRing(
    frame: DeckFrame,
    radius: Double,
    angle: Double,
    content: DrawScope.() -> Unit,
) {
    val at = frame.at(radius, angle)
    withTransform({
        translate(at.x, at.y)
        rotate(degrees(angle), pivot = Offset.Zero)
    }) { content() }
}

/** [text] centred on the origin, [down] below it, [scale] times its size. */
private fun DrawScope.drawLabel(
    text: TextLayoutResult,
    color: Color,
    down: Float,
    scale: Float,
) {
    withTransform({
        translate(0f, down)
        scale(scale, scale, pivot = Offset.Zero)
    }) {
        drawText(text, color = color, topLeft = Offset(-text.size.width / 2f, -text.size.height / 2f))
    }
}

private fun DrawScope.drawIcon(
    icon: DeckIcon,
    color: Color,
    scale: Float,
) {
    withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
        drawPath(icon.linePath, color, style = Stroke(icon.width, cap = StrokeCap.Square))
        icon.solidPath?.let { drawPath(it, color, style = Fill) }
    }
}

private fun DrawScope.drawPlace(
    frame: DeckFrame,
    seat: DeckSeatSpan,
    place: DeckPlace,
    label: TextLayoutResult,
    status: StationStatus?,
    color: Color,
) {
    val scale = frame.scale.toFloat()
    val up = if (frame.oneRing) 0f else ICON_UP * scale
    drawOnRing(frame, frame.places.radius, seat.centre) {
        withTransform({ translate(0f, -up) }) {
            drawIcon(DeckGlyphs.of(place), color, scale * if (frame.oneRing) 1.05f else 1f)
            status?.let { drawStatus(it, color, scale) }
        }
        if (!frame.oneRing) drawLabel(label, color, LABEL_DOWN * scale, scale)
    }
}

private const val ICON_UP = 7f
private const val LABEL_DOWN = 14f

/** The place's status, up and to the right of its icon: a dot for work to do, a tick for done, and nothing for not started. */
private fun DrawScope.drawStatus(
    status: StationStatus,
    color: Color,
    scale: Float,
) {
    val at = Offset(15.5f * scale, -8f * scale)
    when (status) {
        StationStatus.TO_REFIT -> {
            drawCircle(color, 2.6f * scale, at)
        }

        // Nothing to say is said with nothing: a ring on every place of a new font was read as something to find out about.
        StationStatus.NOT_STARTED -> {
            Unit
        }

        StationStatus.DONE -> {
            val path =
                Path().apply {
                    moveTo(at.x - 3f * scale, at.y)
                    lineTo(at.x - 0.9f * scale, at.y + 2.2f * scale)
                    lineTo(at.x + 3.2f * scale, at.y - 2.6f * scale)
                }
            drawPath(path, color, style = Stroke(1.5f * scale))
        }
    }
}

private fun DrawScope.drawLeft(
    frame: DeckFrame,
    left: DeckLeftButton,
    pressedIn: Boolean,
    words: TextLayoutResult,
    paint: DeckPaint,
    dark: Boolean,
) {
    if (left == DeckLeftButton.NONE) return
    val r = frame.buttonRadius.toFloat()
    drawOnRing(frame, frame.buttonRing, frame.leftAngle) {
        if (left == DeckLeftButton.CLOSE) {
            // The one red in the app (CLAUDE.md law 8).
            drawCircle(CloseToken.red(dark).toColor(), r, Offset.Zero)
            drawIcon(DeckGlyphs.CLOSE, CloseToken.CROSS.toColor(), frame.scale.toFloat())
        } else {
            val mark = if (pressedIn) paint.ground else paint.ink
            drawCircle(if (pressedIn) paint.ink else paint.band, r, Offset.Zero)
            // Letters on their line: a word is what this shows.
            drawLabel(words, mark, -1.5f, frame.scale.toFloat())
            val half = words.size.width / 2f * frame.scale.toFloat()
            drawLine(mark, Offset(-half, 8f), Offset(half, 8f), strokeWidth = 1.5f)
        }
    }
}

private fun DrawScope.drawRight(
    frame: DeckFrame,
    right: DeckRight,
    alpha: Float,
    paint: DeckPaint,
) {
    if (!right.isButton) return
    val r = frame.buttonRadius.toFloat()
    drawOnRing(frame, frame.buttonRing, frame.rightAngle) {
        drawCircle(paint.ink, r, Offset.Zero, alpha = alpha)
        val icon = DeckGlyphs.of(right)
        val mark = paint.ground.copy(alpha = alpha)
        if (icon != null) {
            drawIcon(icon, mark, frame.scale.toFloat())
        } else {
            // The shutter: a ring of ground and a core inside it.
            drawCircle(mark, r * 0.66f, Offset.Zero, style = Stroke(2f))
            drawCircle(mark, r * 0.46f, Offset.Zero)
        }
    }
}

/** [text] over the button at [angle], on a little ground of its own where the page shows through. */
private fun DrawScope.drawCaption(
    frame: DeckFrame,
    angle: Double,
    text: TextLayoutResult,
    paint: DeckPaint,
    alpha: Float,
) {
    val (x, y) = frame.caption(angle, text.size.width.toDouble())
    val size = Size(text.size.width + 10f, text.size.height + 2f)
    val corner = Offset(x.toFloat() - size.width / 2, y.toFloat() - size.height / 2)
    drawRoundRect(paint.ground.copy(alpha = 0.88f), corner, size, CornerRadius(size.height / 2))
    drawText(text, color = paint.ink.copy(alpha = alpha), topLeft = Offset(corner.x + 5f, corner.y + 1f))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HitArea(
    description: String,
    frame: DeckFrame,
    /** The ring its middle is on. */
    ring: Double,
    seat: DeckSeatSpan,
    width: Double,
    height: Double,
    focus: Color,
    role: Role,
    isSelected: Boolean,
    says: List<String>,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = if (role == Role.Button) CircleShape else RoundedCornerShape(percent = 50)
    val (x, y) = frame.point(ring, seat.centre)
    Box(
        Modifier
            .offset(x = (x - width / 2).dp, y = (y - height / 2).dp)
            .size(width = width.dp, height = height.dp)
            .clip(shape)
            .let { if (focused) it.border(FOCUS_RING, focus, shape) else it }
            .semantics {
                contentDescription = description
                if (role == Role.Tab || isSelected) selected = isSelected
                if (says.isNotEmpty()) stateDescription = says.joinToString(", ")
            }.onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = role,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    )
}

/** The visible focus ring on every part of the navbar. */
private val FOCUS_RING: Dp = 2.dp
