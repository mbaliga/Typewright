// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa.report

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.outlineBounds

/** The basic Latin letters of [this] that have been drawn. */
private fun UfoProject.drawnLetters(): List<Glyph> =
    glyphs.filter { glyph -> glyph.unicodes.any { it in 'a'.code..'z'.code || it in 'A'.code..'Z'.code } && glyph.outlineBounds() != null }

/**
 * The width that nearly every letter of [project] has although they are drawn far wider and narrower than one another, or null when they have
 * widths of their own. It is what letters look like that were each drawn in a box and never spaced. A font that says it is monospaced is meant
 * to be like that, and one with only a few letters says nothing yet.
 */
fun oneWidthForAll(project: UfoProject): Int? {
    if (project.isMarkedMonospaced()) return null
    val width = widthOfNearlyAll(project) ?: return null
    val drawn =
        project
            .drawnLetters()
            .filter { it.advanceWidth == width }
            .mapNotNull { it.outlineBounds() }
            .map { it.xMax - it.xMin }
    return width.takeIf { drawn.min() < drawn.max() * NARROW }
}

/** The width that nearly every basic Latin letter of [project] has, or null when they differ or there are too few to tell. */
fun widthOfNearlyAll(project: UfoProject): Int? {
    val letters = project.drawnLetters()
    if (letters.size < FEW_LETTERS) return null
    val (width, alike) = letters.groupBy { it.advanceWidth }.maxBy { it.value.size }
    return width.takeIf { alike.size >= letters.size * NEARLY_ALL }
}

/** Whether the font says that its letters all have one width (`postscriptIsFixedPitch`). */
private fun UfoProject.isMarkedMonospaced(): Boolean =
    (fontInfo.other.firstOrNull { it.first == "postscriptIsFixedPitch" }?.second as? PlistValue.PBoolean)?.value == true

private const val FEW_LETTERS = 4
private const val MANY_LETTERS = 20
private const val NEARLY_ALL = 0.8
private const val NARROW = 0.6

internal fun spacingItem(inputs: CheckInputs): CheckItem {
    val letters = inputs.project.drawnLetters()
    val width = oneWidthForAll(inputs.project)
    val widths = letters.map { it.advanceWidth }.distinct().size
    // Every last letter, with shapes drawn to fill it: a font for code that has not said that it is one.
    val unsaid = letters.size >= MANY_LETTERS && widths == 1 && width == null && !inputs.project.isMarkedMonospaced()
    return CheckItem(
        id = ReviewOrder.SPACING,
        group = CheckGroup.METRICS,
        title = "Letter widths",
        detail = null,
        severity = if (width == null && !unsaid) Severity.PASS else Severity.WARN,
        summary =
            when {
                width != null -> {
                    "Nearly every letter is ${width.withThousands()} units wide, though the letters themselves are far wider and " +
                        "narrower than one another. That is how letters come out of the boxes of a sheet, and they have not been " +
                        "spaced yet. If the font is meant to be monospaced, mark it so in Font info."
                }

                unsaid -> {
                    "Every letter is ${letters.first().advanceWidth.withThousands()} units wide, and the font does not say that it is " +
                        "monospaced. Programs then do not list it as a font for code, and Google Fonts refuses it."
                }

                letters.size < FEW_LETTERS -> {
                    "There are too few letters to say anything about their widths yet."
                }

                else -> {
                    "The ${letters.size} letters have $widths different widths."
                }
            },
        reviewerQuote = null,
        action =
            when {
                width != null -> CheckAction("Space the letters", CheckRoute.OpenSpace)
                unsaid -> CheckAction("Mark it in Font info", CheckRoute.OpenFontInfo(FontInfoTarget.METRICS))
                else -> null
            },
        basis = Basis.HEURISTIC,
        basisNote =
            "Our own rule: a warning when four in five letters have one width and the narrowest is drawn under three fifths as wide as " +
                "the widest. A font marked as monospaced is left alone, and one that has a single width without the mark is " +
                "asked about it. It does not judge whether the spacing is good.",
        raw = letters.joinToString("\n") { "${it.name}: ${it.advanceWidth}" },
    )
}
