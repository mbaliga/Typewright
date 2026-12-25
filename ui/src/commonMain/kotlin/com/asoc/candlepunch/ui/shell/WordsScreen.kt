// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.ship.rememberTrialFont
import com.asoc.candlepunch.ui.tokens.CanvasTexture

/** What the words page sets: the person's own words, the letter they are working on among others, the alphabet, or figures and signs. */
enum class WordsView { WORDS, LETTER, ALPHABET, FIGURES }

/**
 * The open font in real words: what the navbar's left button shows over any page, and leaves again for exactly that page. Opened from Draw,
 * Space or Trace it starts on the letter in hand ([glyph]) set among others, so that a change is one press from being read; opened from
 * anywhere else it starts on the view that was open last. The right button saves the font to try somewhere else.
 */
@Composable
fun WordsScreen(
    texture: CanvasTexture,
    project: OpenProject,
    font: ProjectFont,
    section: DeckSection,
    glyph: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val memory = ProofMemory.shared
    val letter = glyph?.let { font.glyph(it)?.unicodes?.firstOrNull() }?.takeIf { it in 0x21..0xFFFF }?.toChar()
    val inHand = letter != null && section in listOf(DeckSection.DRAW, DeckSection.SPACE, DeckSection.TRACE)
    var view by remember { mutableStateOf(if (inHand) WordsView.LETTER else memory.view) }
    var asBefore by remember { mutableStateOf(false) }
    val trial = rememberTrialFont(project)
    val views = WordsView.entries.filter { it != WordsView.LETTER || letter != null }
    val shown = view.takeIf { it in views } ?: WordsView.WORDS
    val changed = memory.changed(project.master)
    SectionScaffold(
        texture = texture,
        section = section,
        title = "${project.manifest.name} in words",
        subtitle = if (shown == WordsView.WORDS) "Your words, in the letters as they stand" else "The letters as they stand",
        modifier = modifier,
        views =
            views.map {
                DeckToggle(
                    label =
                        when (it) {
                            WordsView.WORDS -> "Words"
                            WordsView.LETTER -> "With $letter"
                            WordsView.ALPHABET -> "Alphabet"
                            WordsView.FIGURES -> "Figures"
                        },
                    on = it == shown,
                )
            },
        onView = {
            view = views[it]
            if (view != WordsView.LETTER) memory.view = view
        },
        switches = if (changed) listOf(DeckToggle("Before", on = asBefore), DeckToggle("Now", on = !asBefore)) else emptyList(),
        onSwitch = { asBefore = it == 0 },
        onBack = onBack,
        backLabel = null,
        right = if (trial.available) DeckRight.DOWNLOAD else DeckRight.NONE,
        rightLabel = "Save a font to try",
        rightDimmed = trial.building,
        rightExplanation = "Building a font to try…",
        onRight = trial::save,
    ) {
        ProofView(
            texture = texture,
            project = project,
            font = font,
            memory = memory,
            own =
                when (shown) {
                    WordsView.WORDS -> null
                    WordsView.LETTER -> wordsWith(letter ?: 'n')
                    WordsView.ALPHABET -> ALPHABET
                    WordsView.FIGURES -> FIGURES
                },
            asBefore = asBefore && changed,
            said = if (trial.building) "Building a font to try…" else trial.said,
            onKept = { asBefore = false },
        )
    }
}

private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ abcdefghijklmnopqrstuvwxyz"
private const val FIGURES = "0123456789 £1,240.50 $86 €73 ₹9,500 24:07 (3/8) 50% #1 & “Yes?” ‘No!’ — a–z; [i] a*b=c+d"

/**
 * [letter] as it is met in text: between the straight and the round letters that show its spacing, next to itself, then in a few words that
 * have it. A letter with no words here, an accented one or a sign, has its neighbours alone.
 */
internal fun wordsWith(letter: Char): String {
    val c = letter
    return when {
        c in 'a'..'z' -> "n${c}n o${c}o $c$c " + WORDS.filter { c in it }.take(WORDS_SHOWN).joinToString(" ")
        c in 'A'..'Z' -> "H${c}H O${c}O " + NAMES.filter { it.startsWith(c) }.joinToString(" ") + " H${c}HO${c}O"
        c.isDigit() -> "0${c}0 1${c}1 $c$c 20$c$c $c,$c$c$c.$c$c"
        c.isUpperCase() -> "H${c}H O${c}O n${c}n"
        else -> "n${c}n o${c}o H${c}H O${c}O"
    }
}

private const val WORDS_SHOWN = 7

/** Ordinary words, picked so that every letter is in at least four of them, at the start, the middle and the end where English allows it. */
private val WORDS =
    (
        "again bubble cactus dodge even fluff gauge hatch illicit jinx kayak little minimum noon opposite puppy quiz rhythm " +
            "scissors tattoo unusual vivid window extra yearly zigzag banjo major object quick squeeze equator buzz jazz fizz " +
            "wax box fix waxwing khaki knock back buckle verve savvy above awkward whisky oxygen hyphen shoulder thought " +
            "daybreak paragraph affair coffee aquarium maximum"
    ).split(' ')

/** Two or three places for each capital. */
private val NAMES =
    (
        "Agra Avignon Bhopal Bergen Cusco Chennai Delhi Dakar Ely Essen Fez Florence Goa Graz Hyderabad Havana Indore Izmir " +
            "Jaipur Jeju Kochi Kyoto Leh Lagos Mysuru Malmö Nashik Nara Oslo Osaka Pune Prague Quito Quebec Rome Riga Surat Split " +
            "Turin Tartu Udaipur Ulm Vienna Varanasi Warsaw Wien Xi’an Xalapa York Yangon Zürich Zadar"
    ).split(' ')
