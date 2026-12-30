// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.report

/**
 * A finding for somebody who draws letters and has never read a font specification: [title] says what is the matter, [advice] what to do about
 * it or why it matters, in words that need no glossary. The terms, the numbers and what the line rests on stay in the [CheckItem] itself, one
 * tap further.
 */
data class PlainWords(
    val title: String,
    val advice: String? = null,
)

/** This finding in plain words. Every check has them for each verdict it can give. */
val CheckItem.plain: PlainWords
    get() =
        when (severity) {
            Severity.PASS -> PlainWords(FINE[id] ?: title)
            Severity.NOT_MEASURED -> PlainWords("${SUBJECT[id] ?: title}: could not be checked yet", summary)
            Severity.FAIL, Severity.WARN -> TROUBLE[id] ?: PlainWords(title, summary)
        }

private val TROUBLE: Map<String, PlainWords> =
    mapOf(
        ReviewOrder.BLANK to
            PlainWords(
                "Some letters have nothing drawn in them",
                "Anyone who types one sees a gap. Draw it, or delete it in Draw, and another font fills in.",
            ),
        ReviewOrder.NODE_ECONOMY to
            PlainWords(
                "Some letters have far more points than they need",
                "Fewer points give a smoother letter that is easier to change. Trace them again, or tidy them in Draw.",
            ),
        ReviewOrder.CURVES_ARE_POLYGONS to
            PlainWords(
                "Some curves are made of short straight lines",
                "They look round when small and show their corners when large. Trace those letters again to get real curves.",
            ),
        ReviewOrder.OVERSHOOT to
            PlainWords(
                "Round letters will look smaller than flat ones",
                "An o drawn exactly as tall as an x looks shorter. Let round shapes go a little past the line, above and below.",
            ),
        ReviewOrder.ALIGNMENT_MISS to
            PlainWords(
                "Some points just miss the line they belong on",
                "They sit a hair above or below the baseline or the top of the letters. Move them onto it, or clearly off it.",
            ),
        ReviewOrder.EXTREMA to
            PlainWords(
                "Some curves have no point at their widest or highest spot",
                "Without one the curve can wobble at small sizes. Draw can add them all at once.",
            ),
        ReviewOrder.COLLINEAR to
            PlainWords(
                "Some points sit on a straight line and do nothing",
                "The letter looks the same without them. Tidy, in Draw, takes them out.",
            ),
        ReviewOrder.JAGGY to
            PlainWords(
                "Some corners look like slips",
                "They are too slight for a corner and too sharp for a curve. Smooth them, or make them real corners.",
            ),
        ReviewOrder.SHORT_SEGMENTS to
            PlainWords(
                "Some lines are too short to see",
                "They are usually left over from tracing, and can show as specks. Tidy, in Draw, takes them out.",
            ),
        ReviewOrder.SEMI_VERTICAL to
            PlainWords(
                "Some lines are almost straight up or level, but not quite",
                "They look like they were meant to be. Set them straight, or lean them enough to see.",
            ),
        ReviewOrder.ANCHORS to
            PlainWords(
                "Accents have nowhere to sit on some letters",
                "Mark once on each letter where its accent goes, and every accented letter builds itself.",
            ),
        ReviewOrder.SPACING to
            PlainWords(
                "Every letter takes the same room",
                "In a font for code that is right, and Font info can mark it as one. In any other, words will look full of holes, and Space " +
                    "can set each letter's sides from its shape.",
            ),
        ReviewOrder.VERTICAL_METRICS to
            PlainWords(
                "The space between lines of text needs setting",
                "As it is, lines may sit too close or too far apart, or differ from one program to the next.",
            ),
        ReviewOrder.SOURCE_FOSSIL to
            PlainWords(
                "These outlines came out of a finished font file",
                "Google Fonts asks for the drawings a font was made from. Letters you draw or trace here count as yours.",
            ),
        ReviewOrder.NAMES to
            PlainWords(
                "The font's name needs another look",
                "It may be missing, too long, taken, or written in a way Google Fonts turns down.",
            ),
        ReviewOrder.LICENCE to
            PlainWords(
                "The font does not yet say who owns it and how it may be used",
                "It needs a line with the year and the maker, and the name of its licence.",
            ),
    )

private val FINE: Map<String, String> =
    mapOf(
        ReviewOrder.BLANK to "Every letter has something drawn in it",
        ReviewOrder.NODE_ECONOMY to "The letters have about as many points as they need",
        ReviewOrder.CURVES_ARE_POLYGONS to "The curves are real curves",
        ReviewOrder.OVERSHOOT to "No round letter stops exactly on its line",
        ReviewOrder.ALIGNMENT_MISS to "Points sit on their lines, or clearly off them",
        ReviewOrder.EXTREMA to "Every curve has a point at its widest and highest spots",
        ReviewOrder.COLLINEAR to "No point is there for nothing",
        ReviewOrder.JAGGY to "Every corner looks meant",
        ReviewOrder.SHORT_SEGMENTS to "No stray specks of line",
        ReviewOrder.SEMI_VERTICAL to "Upright and level lines are exactly that",
        ReviewOrder.ANCHORS to "Every letter has a place for its accent",
        ReviewOrder.SPACING to "Letters take the room their shapes need",
        ReviewOrder.VERTICAL_METRICS to "The space between lines suits Google Fonts",
        ReviewOrder.SOURCE_FOSSIL to "The outlines were drawn in this project",
        ReviewOrder.NAMES to "The font's name is in order",
        ReviewOrder.LICENCE to "The font says who owns it and how it may be used",
    )

private val SUBJECT: Map<String, String> =
    mapOf(
        ReviewOrder.NODE_ECONOMY to "The number of points",
        ReviewOrder.CURVES_ARE_POLYGONS to "The curves",
        ReviewOrder.ANCHORS to "Where accents sit",
    )
