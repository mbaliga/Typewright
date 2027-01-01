// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.weights

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.weights.MatchProblem
import com.asoc.candlepunch.core.font.weights.withWeightClass
import com.asoc.candlepunch.project.CopiedLetters
import com.asoc.candlepunch.project.FontState
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.project.UnmatchedGlyph
import com.asoc.candlepunch.project.WeightMatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the Weights page says and where its slider lands. */
class WeightWordsTest {
    private fun drawn(
        name: String,
        weight: Int,
        default: Boolean = false,
    ) = Master(name.lowercase(), "$name.ufo", name, default, UfoProject(UfoFontInfo(styleName = name).withWeightClass(weight), emptyList()))

    private val regular = drawn("Regular", 400, default = true)
    private val bold = drawn("Bold", 700)
    private val black = drawn("Black", 900)

    @Test
    fun aLetterThatDoesNotMatchSaysWhatIsDifferent() {
        assertEquals("1 shape here, 2 in Regular", problemWords(MatchProblem.ShapeCount(2, 1), "Regular"))
        assertEquals("a shape with 26 points here and 24 in Regular", problemWords(MatchProblem.PointCount(0, 24, 26), "Regular"))
        val many = listOf(MatchProblem.AnchorMissing("top", true), MatchProblem.AnchorMissing("ogonek", false), MatchProblem.OutOfStep)
        assertEquals("no anchor “top” here; no anchor “ogonek” in Regular; 1 more", problemLine(many, "Regular"))
    }

    @Test
    fun aWeightSaysHowItStandsAgainstTheOther() {
        fun words(
            wrong: Int,
            missing: Int,
        ) = matchWords(
            WeightMatch(
                regular,
                bold,
                List(wrong) { UnmatchedGlyph("g$it", listOf(MatchProblem.OutOfStep)) },
                List(missing) { "m$it" },
                emptyList(),
            ),
        )
        assertEquals("✓ Every letter matches Regular", words(0, 0))
        assertEquals("○ Not drawn yet: every letter is still Regular's", copiedWords(CopiedLetters(regular, listOf("a", "b"), 2)))
        assertEquals("◐ 1 letter still Regular's, the rest matches", copiedWords(CopiedLetters(regular, listOf("a"), 2)))
        assertEquals("● 1 letter does not match Regular yet", words(1, 0))
        assertEquals("● 3 letters do not match Regular yet", words(3, 0))
        assertEquals("● 2 letters in one weight only", words(0, 2))
        assertEquals("● 3 letters not matching Regular yet, 2 in one weight only", words(3, 2))
    }

    @Test
    fun theSliderCatchesOnANamedWeightAndReachesEveryNumberBetween() {
        assertEquals(listOf(400, 700), listOf(0.0, 1.0).map { weightAt(it, 400, 700) })
        assertEquals(500, weightAt(0.34, 400, 700))
        assertEquals(550, weightAt(0.5, 400, 700))
        assertEquals(700, weightAt(3.0, 400, 700), "a hand past the end is at the end")
        assertEquals("Medium · 500", sliderWords(500))
        assertEquals("547", sliderWords(547))
    }

    @Test
    fun aPressGoesToTheNextHeavierWeightAndRoundToTheLightest() {
        val font = FontState(listOf(black, regular, bold), emptyMap())
        assertEquals(listOf("bold", "black", "regular"), listOf(regular, bold, black).map { nextWeight(font, it)?.id })
        assertNull(nextWeight(FontState(listOf(regular), emptyMap()), regular))
        assertEquals(listOf(100, 200, 300, 500, 600, 800), weightsToOffer(font))
        assertEquals(700, weightsToOffer(FontState(listOf(regular), emptyMap())).first())
    }
}
