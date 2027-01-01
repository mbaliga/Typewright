// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The rooms of the app, each a page of its own. The navbar groups the first seven into its five places ([DeckPlace]); the last two are in the menu. */
enum class DeckSection(
    val label: String,
) {
    HOME("Font"),
    CAPTURE("Capture"),
    TRACE("Trace"),
    DRAW("Draw"),
    SPACE("Space"),
    CHECK("Check"),
    SHIP("Export"),
    LEARN("Learn"),
    WORKBOOK("Workbook"),
}

/** The five places on the navbar's lower ring, always all in sight, in the order a font is made, and the rooms in each. */
enum class DeckPlace(
    val label: String,
    val sections: List<DeckSection>,
) {
    FONT("Font", listOf(DeckSection.HOME)),
    CAPTURE("Capture", listOf(DeckSection.CAPTURE, DeckSection.TRACE)),
    DRAW("Draw", listOf(DeckSection.DRAW)),
    SPACE("Space", listOf(DeckSection.SPACE)),
    FINISH("Finish", listOf(DeckSection.CHECK, DeckSection.SHIP)),
    ;

    companion object {
        /** The place [section] is in, or null for one that is reached from the menu, and for no room at all. */
        fun of(section: DeckSection?): DeckPlace? = entries.firstOrNull { section in it.sections }
    }

    /** One status for the place out of its rooms': work to do in any of them shows first, and done only when all that report are. */
    fun status(of: (DeckSection) -> StationStatus?): StationStatus? {
        val all = sections.mapNotNull(of)
        return when {
            StationStatus.TO_REFIT in all -> StationStatus.TO_REFIT
            all.isNotEmpty() && all.all { it == StationStatus.DONE } -> StationStatus.DONE
            StationStatus.NOT_STARTED in all -> StationStatus.NOT_STARTED
            else -> null
        }
    }
}

/** How a page is left: Back loses nothing, Close leaves without committing (red, with a white ✕), or there is nowhere to go. */
enum class DeckLeft { BACK, CLOSE, NONE }

/** What the navbar's left button is: the font in real words, the red Close of something unfinished, or not there. */
enum class DeckLeftButton { WORDS, CLOSE, NONE }

/**
 * The right button: the page's one main action. [MENU] is a page with none, whose menu in the header is all it offers, and draws no button.
 * [REFRESH] is Check's Run again; [BUILD] is Ship's build and write (an arrow rising from a base), and [DOWNLOAD] an export where only a
 * file can be offered (an arrow falling to one). [SHUTTER] is the Camera's. [APPROVE] and [UNLOCK] are Draw's.
 */
enum class DeckRight { MENU, NEXT, CHECK, PLUS, REFRESH, BUILD, DOWNLOAD, SHUTTER, APPROVE, UNLOCK, SUGGEST, NONE }

/** How far along a room's work is, drawn beside its place's icon. */
enum class StationStatus(
    val shape: String,
    val word: String,
) {
    TO_REFIT("●", "to refit"),
    NOT_STARTED("○", "not started"),
    DONE("✓", "done"),
}

/** One view on the navbar's upper ring, or one switch on a page. [groupStart] leaves a gap before it. */
data class DeckToggle(
    val label: String,
    val on: Boolean = false,
    val groupStart: Boolean = false,
    /** False draws it at 35% and makes a tap explain [why] instead of going anywhere. */
    val enabled: Boolean = true,
    val why: String? = null,
    /** True for one that opens another page, drawn with a trailing ›. */
    val opens: Boolean = false,
)

/**
 * A band of the navbar: an arc about the ring's centre from [from] to [to] (radians clockwise from straight up, the centres of its two round
 * ends), [thickness] dp thick.
 */
data class DeckBand(
    val radius: Double,
    val from: Double,
    val to: Double,
    val thickness: Double,
) {
    /** The band's length along its middle, round ends included. */
    val length: Double get() = (to - from) * radius + thickness
}

/** A seat on a band: where its middle is ([centre], radians) and how far either side the straight part of its pill runs ([half], radians). */
data class DeckSeatSpan(
    val centre: Double,
    val half: Double,
)

/**
 * Where everything on the navbar is, in dp, in a box [width] wide and [height] tall at the foot of the screen. Both bands and both buttons
 * lie on rings about one centre far below the screen, so they curve together. On a phone on its side everything shares one ring, because two
 * would take half the screen ([oneRing]).
 */
data class DeckFrame(
    val width: Double,
    val height: Double,
    val centreX: Double,
    val centreY: Double,
    val places: DeckBand,
    val views: DeckBand,
    val buttonRadius: Double,
    val leftAngle: Double,
    val rightAngle: Double,
    val oneRing: Boolean,
    /** 1 on a 393 dp phone; what the icons and labels are scaled by. */
    val scale: Double,
) {
    /** The ring both buttons lie on. */
    val buttonRing: Double get() = views.radius

    /** The middle of the words that stand over the button at [angle], [width] wide: over its middle, and never past the edge of the screen. */
    fun caption(
        angle: Double,
        width: Double,
    ): Pair<Double, Double> {
        val (x, y) = point(buttonRing, angle)
        val edge = width / 2 + CAPTION_EDGE
        return x.coerceIn(edge, (this.width - edge).coerceAtLeast(edge)) to y - buttonRadius - CAPTION_UP
    }

    /** The point at [angle] on the ring of [radius]. */
    fun point(
        radius: Double,
        angle: Double,
    ): Pair<Double, Double> = centreX + radius * sin(angle) to centreY - radius * cos(angle)

    /** The ring and the angle of the point ([x], [y]). */
    fun polar(
        x: Double,
        y: Double,
    ): Pair<Double, Double> = hypot(x - centreX, centreY - y) to atan2(x - centreX, centreY - y)

    /** The band under the point ([x], [y]), with a little to spare round it, or null. */
    fun bandAt(
        x: Double,
        y: Double,
        slop: Double = 4.0,
    ): DeckBand? {
        val (radius, angle) = polar(x, y)
        return listOf(places, views).firstOrNull { band ->
            val reach = (band.thickness / 2 + slop)
            kotlin.math.abs(radius - band.radius) <= reach && angle >= band.from - reach / band.radius &&
                angle <= band.to + reach / band.radius
        }
    }
}

private const val CAPTION_EDGE = 6.0
private const val CAPTION_UP = 9.0

/** The navbar's shape for the room there is. */
object DeckGeometry {
    /** The phone it is drawn for, and the widest it grows: on a tablet or a computer it stays in reach of one hand, in the middle. */
    const val WIDTH: Double = 393.0
    const val MAX_WIDTH: Double = 460.0

    /** Under this height, on a screen wide enough, everything goes on one ring. */
    const val SHORT_DP: Double = 480.0
    private const val ONE_RING_MIN_WIDTH = 600.0
    private const val ONE_RING_MAX_WIDTH = 760.0

    private const val RADIUS = 905.0
    private const val ONE_RING_RADIUS = 2400.0
    private const val EDGE = 12.0
    private const val FOOT = 10.0
    private const val HEAD = 8.0
    private const val GAP = 7.0

    /** Every band and button can be touched: UI_SPEC §6's floor is 44 dp. */
    const val MIN_TOUCH: Double = 44.0

    /** How far a pill stays inside its band. */
    const val INSET: Double = 5.0
    const val VIEW_INSET: Double = 4.0

    fun frame(
        width: Double,
        screenHeight: Double,
        hasViews: Boolean = true,
    ): DeckFrame = if (screenHeight < SHORT_DP && width >= ONE_RING_MIN_WIDTH) oneRing(width, hasViews) else twoRings(width)

    private fun twoRings(width: Double): DeckFrame {
        val across = min(width, MAX_WIDTH)
        val scale = min(across / WIDTH, 1.1)
        val placesThick = max(52.0, 62 * scale)
        val viewsThick = max(MIN_TOUCH, 46 * scale)
        val radius = RADIUS * across / WIDTH
        val placesHalf = (across / 2 - EDGE - placesThick / 2) / radius
        val viewsRadius = radius + placesThick / 2 + GAP + viewsThick / 2
        val button = viewsThick / 2
        val buttonAngle = (across / 2 - EDGE - button) / viewsRadius
        val viewsHalf = buttonAngle - (2 * button + GAP + 3) / viewsRadius
        val apex = HEAD + viewsThick / 2
        val centreY = apex + viewsRadius
        // The lowest thing is the foot of the lower band's ends.
        val height = centreY - radius * cos(placesHalf) + placesThick / 2 + FOOT
        return DeckFrame(
            width = width,
            height = height,
            centreX = width / 2,
            centreY = centreY,
            places = DeckBand(radius, -placesHalf, placesHalf, placesThick),
            views = DeckBand(viewsRadius, -viewsHalf, viewsHalf, viewsThick),
            buttonRadius = button,
            leftAngle = -buttonAngle,
            rightAngle = buttonAngle,
            oneRing = false,
            scale = scale,
        )
    }

    private fun oneRing(
        width: Double,
        hasViews: Boolean,
    ): DeckFrame {
        val thick = MIN_TOUCH
        val button = thick / 2
        val placesLength = 5 * 54.0
        val most = min(width - 2 * EDGE, ONE_RING_MAX_WIDTH)
        val viewsLength = if (hasViews) min(most - 2 * thick - 3 * GAP - placesLength, 300.0) else 0.0
        val total = 2 * thick + 2 * GAP + placesLength + if (hasViews) viewsLength + GAP else 0.0
        val radius = ONE_RING_RADIUS
        var at = -total / 2

        fun next(length: Double): Pair<Double, Double> {
            val from = at
            at += length + GAP
            return (from + thick / 2) / radius to (from + length - thick / 2) / radius
        }
        val left = next(thick).first
        val views = if (hasViews) next(viewsLength) else left to left
        val places = next(placesLength)
        val right = next(thick).first
        val centreY = HEAD + thick / 2 + radius
        return DeckFrame(
            width = width,
            height = centreY - radius * cos(right) + thick / 2 + FOOT,
            centreX = width / 2,
            centreY = centreY,
            places = DeckBand(radius, places.first, places.second, thick),
            views = DeckBand(radius, views.first, views.second, thick),
            buttonRadius = button,
            leftAngle = left,
            rightAngle = right,
            oneRing = true,
            scale = 1.0,
        )
    }

    /** The five places' seats on [band]: evenly spaced, the first and last pills as far inside the ends as they are inside the edges. */
    fun placeSeats(band: DeckBand): List<DeckSeatSpan> {
        val half = PLACE_PILL_HALF / band.radius
        val first = band.from + half
        val step = (band.to - half - first) / (DeckPlace.entries.size - 1)
        return DeckPlace.entries.indices.map { DeckSeatSpan(first + it * step, half) }
    }

    /**
     * The views' seats on [band], for labels [widths] dp wide: each as wide as its label with the same air either side, and together the whole
     * band. The second value is what the labels are scaled by when there are more words than room.
     */
    fun viewSeats(
        band: DeckBand,
        widths: List<Double>,
    ): Pair<List<DeckSeatSpan>, Double> {
        if (widths.isEmpty()) return emptyList<DeckSeatSpan>() to 1.0
        val room = band.length - 2 * VIEW_INSET
        val fit = min(1.0, (room - widths.size * 2 * LEAST_AIR) / widths.sum()).coerceAtLeast(0.6)
        val air = (room - widths.sum() * fit) / widths.size
        val cap = band.thickness / 2 - VIEW_INSET
        var at = band.from * band.radius - band.thickness / 2 + VIEW_INSET
        val seats =
            widths.map { width ->
                val length = width * fit + air
                DeckSeatSpan((at + length / 2) / band.radius, max(0.0, length / 2 - cap) / band.radius).also { at += length }
            }
        return seats to fit
    }

    /** The seat whose middle is nearest [angle]. */
    fun nearest(
        seats: List<DeckSeatSpan>,
        angle: Double,
    ): Int = seats.indices.minByOrNull { kotlin.math.abs(seats[it].centre - angle) } ?: 0

    private const val PLACE_PILL_HALF = 7.0
    private const val LEAST_AIR = 7.0
}
