// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.weights

import com.asoc.candlepunch.core.font.weights.MatchProblem
import com.asoc.candlepunch.core.font.weights.NAMED_WEIGHTS
import com.asoc.candlepunch.project.CopiedLetters
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.FontWeights
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.project.WeightMatch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Why a letter does not blend with the same letter in the weight called [reference], in a few plain words. */
internal fun problemWords(
    problem: MatchProblem,
    reference: String,
): String =
    when (problem) {
        is MatchProblem.ShapeCount -> {
            "${shapes(problem.second)} here, ${problem.first} in $reference"
        }

        is MatchProblem.PointCount -> {
            "a shape with ${points(problem.second)} here and ${problem.first} in $reference"
        }

        is MatchProblem.PointKinds -> {
            "curves and straight lines in other places than in $reference"
        }

        MatchProblem.OutOfStep -> {
            "the same points, started or ordered another way"
        }

        is MatchProblem.AnchorMissing -> {
            if (problem.inFirst) "no anchor “${problem.name}” here" else "no anchor “${problem.name}” in $reference"
        }
    }

/** Every reason a letter does not blend, in one line; a letter with many says the first two and how many more. */
internal fun problemLine(
    problems: List<MatchProblem>,
    reference: String,
): String {
    val said = problems.take(MOST_REASONS).joinToString("; ") { problemWords(it, reference) }
    val more = problems.size - MOST_REASONS
    return if (more > 0) "$said; $more more" else said
}

/** How a weight stands against the one it is held against, with the mark that says the same without words. */
internal fun matchWords(
    match: WeightMatch,
    copied: CopiedLetters? = null,
): String {
    val reference = match.reference.styleName
    val wrong = match.unmatched.size
    val missing = match.onlyInReference.size + match.onlyInOther.size
    return when {
        match.blends && copied != null -> copiedWords(copied)
        match.blends -> "✓ Every letter matches $reference"
        wrong == 0 -> "● ${letters(missing)} in one weight only"
        missing == 0 -> "● ${letters(wrong)} ${if (wrong == 1) "does" else "do"} not match $reference yet"
        else -> "● ${letters(wrong)} not matching $reference yet, $missing in one weight only"
    }
}

/** What a weight still owes, of the letters it was given to start from. */
internal fun copiedWords(copied: CopiedLetters): String =
    if (copied.all) {
        "○ Not drawn yet: every letter is still ${copied.of.styleName}'s"
    } else {
        "◐ ${letters(copied.letters.size)} still ${copied.of.styleName}'s, the rest matches"
    }

private fun letters(count: Int): String = if (count == 1) "1 letter" else "$count letters"

private fun shapes(count: Int): String = if (count == 1) "1 shape" else "$count shapes"

private fun points(count: Int): String = if (count == 1) "1 point" else "$count points"

/** The name a weight on the slider goes by: `Medium · 500` where Google Fonts has a name for it, the number alone between two. */
internal fun sliderWords(weight: Int): String = NAMED_WEIGHTS[weight]?.let { "$it · $weight" } ?: "$weight"

/** Where a hand at [share] of the way along the slider means to be: a named weight when it is near one, a whole number otherwise. */
internal fun weightAt(
    share: Double,
    lightest: Int,
    heaviest: Int,
): Int {
    val weight = (lightest + (heaviest - lightest) * share.coerceIn(0.0, 1.0)).roundToInt()
    val catch = ((heaviest - lightest) * CATCH_SHARE).roundToInt()
    return NAMED_WEIGHTS.keys.filter { it in lightest..heaviest && abs(it - weight) <= catch }.minByOrNull { abs(it - weight) } ?: weight
}

/** The weight a press moves on to: the next heavier, and from the heaviest the lightest. Null for a font of one weight. */
internal fun nextWeight(
    font: FontState,
    open: Master?,
): Master? {
    val order = font.masters.sortedBy { it.weight }
    if (order.size < 2) return null
    return order[(order.indexOfFirst { it.id == open?.id } + 1) % order.size]
}

/** The weights to offer, the ones a family is most often asked for first: bold, then regular, then the rest from light to heavy. */
internal fun weightsToOffer(font: FontState): List<Int> {
    val free = FontWeights.toAdd(font)
    return MOST_WANTED.filter { it in free } + free.filter { it !in MOST_WANTED }
}

private val MOST_WANTED = listOf(700, 400)
private const val MOST_REASONS = 2

/** How near a named weight a hand has to come before the slider takes it to be meant, as a share of the whole. */
private const val CATCH_SHARE = 0.015
