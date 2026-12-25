// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/**
 * One of the navbar's icons, drawn here and nowhere else: SVG path data about the origin, 10 units or so to each side, a [line] stroked with
 * square ends and an optional [solid] that is filled. They are made of what the app is about: corner marks, a node and its handles, stems.
 */
internal class DeckIcon(
    val line: String,
    val solid: String? = null,
    val width: Float = 1.7f,
) {
    /** [line] and [solid] as paths about the origin. */
    val linePath: Path by lazy { PathParser().parsePathString(line).toPath() }

    val solidPath: Path? by lazy { solid?.let { PathParser().parsePathString(it).toPath() } }
}

internal object DeckGlyphs {
    /** Font: a letter. */
    val FONT =
        DeckIcon(
            "M -5.5 -5.2 C -4.6 -7.6 -2.6 -8.6 0 -8.6 C 3.8 -8.6 5.6 -6.6 5.6 -3 V 8.6 " +
                "M 5.6 -1.2 H 0.6 C -3.4 -1.2 -5.8 0.6 -5.8 3.8 C -5.8 6.8 -3.8 8.6 -0.8 8.6 C 2.8 8.6 5.6 6.2 5.6 2.6",
        )

    /** Capture: the corner marks of a printed sheet round a drawing. */
    val CAPTURE =
        DeckIcon("M -9 -4.5 V -9 H -4.5 M 4.5 -9 H 9 V -4.5 M 9 4.5 V 9 H 4.5 M -4.5 9 H -9 V 4.5", disc(0f, 0f, 3.2f))

    /** Draw: a curve, its node and its two handles. */
    val DRAW =
        DeckIcon(
            "M -8.5 7.5 C -8.5 -2.5 -4 -6 0 -6 C 4 -6 8.5 -2.5 8.5 7.5 M -9 -6 H 9",
            "M -2.7 -8.7 H 2.7 V -3.3 H -2.7 Z " + disc(-9.2f, -6f, 1.9f) + " " + disc(9.2f, -6f, 1.9f),
            width = 1.5f,
        )

    /** Space: two stems and the white between them. */
    val SPACE =
        DeckIcon("M -9 -8.5 V 8.5 M 9 -8.5 V 8.5 M -4.8 0 H 4.8 M -2.4 -2.8 L -5.2 0 L -2.4 2.8 M 2.4 -2.8 L 5.2 0 L 2.4 2.8")

    /** Finish: a tick over the box the font leaves in. */
    val FINISH = DeckIcon("M -9 3 V 8.6 H 9 V 3 M -5.4 -2.6 L -1.4 1.6 L 6 -8")

    fun of(place: DeckPlace): DeckIcon =
        when (place) {
            DeckPlace.FONT -> FONT
            DeckPlace.CAPTURE -> CAPTURE
            DeckPlace.DRAW -> DRAW
            DeckPlace.SPACE -> SPACE
            DeckPlace.FINISH -> FINISH
        }

    val CLOSE = DeckIcon("M -6.5 -6.5 L 6.5 6.5 M 6.5 -6.5 L -6.5 6.5", width = 2.2f)

    private val TICK = DeckIcon("M -7.5 0.8 L -2.2 6 L 8 -6", width = 2.2f)
    private val PLUS = DeckIcon("M -8 0 H 8 M 0 -8 V 8", width = 2.2f)
    private val NEXT = DeckIcon("M -7.5 0 H 7 M 1.5 -5.5 L 7 0 L 1.5 5.5", width = 2.1f)

    /** Run again: an arc that stops short of closing, and a head at the open end. */
    private val REFRESH = DeckIcon("M 7 -2 A 7.5 7.5 0 1 0 5.4 5.3 M 7.8 -8.5 L 7.4 -1.6 L 1 -2.8", width = 2.1f)
    private val BUILD = DeckIcon("M 0 5 V -8 M -6 -2 L 0 -8 L 6 -2 M -8 9 H 8", width = 2.1f)
    private val DOWNLOAD = DeckIcon("M 0 -8 V 5 M -6 -1 L 0 5 L 6 -1 M -8 9 H 8", width = 2.1f)

    /** Unlock: an open padlock. */
    private val UNLOCK = DeckIcon("M -6.5 -0.5 H 6.5 V 8 H -6.5 Z M -4 -0.5 V -4 C -4 -9.4 4 -9.4 4 -4.6", width = 2f)

    /** Suggest: two stems with a spark between them. */
    private val SUGGEST =
        DeckIcon(
            "M -8.5 -7.5 V 7.5 M 8.5 -7.5 V 7.5",
            "M 0 -7 L 1.7 -1.7 L 5 0 L 1.7 1.7 L 0 7 L -1.7 1.7 L -5 0 L -1.7 -1.7 Z",
            width = 2f,
        )

    /** The icon of the right button, or null for one that is not an icon (the shutter) or not there. */
    fun of(right: DeckRight): DeckIcon? =
        when (right) {
            DeckRight.CHECK, DeckRight.APPROVE -> TICK
            DeckRight.PLUS -> PLUS
            DeckRight.NEXT -> NEXT
            DeckRight.REFRESH -> REFRESH
            DeckRight.BUILD -> BUILD
            DeckRight.DOWNLOAD -> DOWNLOAD
            DeckRight.UNLOCK -> UNLOCK
            DeckRight.SUGGEST -> SUGGEST
            DeckRight.SHUTTER, DeckRight.MENU, DeckRight.NONE -> null
        }

    /** A filled circle as path data. */
    private fun disc(
        x: Float,
        y: Float,
        r: Float,
    ): String = "M ${x - r} $y A $r $r 0 1 1 ${x + r} $y A $r $r 0 1 1 ${x - r} $y Z"
}
