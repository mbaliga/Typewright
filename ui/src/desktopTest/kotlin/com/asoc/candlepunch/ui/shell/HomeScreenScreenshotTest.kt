// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toPixelMap
import com.asoc.candlepunch.ui.Screenshot
import com.asoc.candlepunch.ui.ScreenshotHarness
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.SampleProject
import com.asoc.candlepunch.ui.project.rememberOpenProject
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Home (S04) and Font info (S06) drawn from the open project, as PNGs under `ui/build/screenshots/`
 * and checked for what they must contain. Phone width (390 dp at density 2). Nothing here asserts
 * that it looks right; the PNGs are for a person to look at, and the assertions are that the screen
 * is not blank, that it changes when the project changes, and that no project means no letters.
 */
class HomeScreenScreenshotTest {
    private val sample = SampleProject.workspace()
    private val poppins by lazy {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }
        SampleProject.workspaceFor("Poppins-Regular.ttf", File(file, "data/learn-faces/poppins/Poppins-Regular.ttf").readBytes())
    }

    @Composable
    private fun With(
        workspace: com.asoc.candlepunch.project.ProjectWorkspace?,
        content: @Composable () -> Unit,
    ) {
        CompositionLocalProvider(LocalProjectWorkspace provides workspace, content = content)
    }

    private fun shot(
        name: String,
        workspace: com.asoc.candlepunch.project.ProjectWorkspace?,
        view: HomeView = HomeView.SPECIMEN,
        height: Int = 1688,
    ): Screenshot =
        ScreenshotHarness.capture(name = name, width = 780, height = height, density = 2f) {
            With(workspace) { HomeScreen(texture = CanvasTextures.PAPER, initialView = view) }
        }

    private fun inkFraction(shot: Screenshot): Double {
        val pixels = shot.bitmap.toPixelMap()
        val background = pixels[0, 0]
        var ink = 0
        var total = 0
        for (x in 0 until pixels.width step 2) {
            for (y in 0 until pixels.height step 2) {
                total++
                val p = pixels[x, y]
                if (p.red != background.red || p.green != background.green || p.blue != background.blue) ink++
            }
        }
        return ink.toDouble() / total
    }

    private fun differentPixels(
        a: Screenshot,
        b: Screenshot,
    ): Int {
        val pa = a.bitmap.toPixelMap()
        val pb = b.bitmap.toPixelMap()
        var different = 0
        for (x in 0 until minOf(pa.width, pb.width) step 2) {
            for (y in 0 until minOf(pa.height, pb.height) step 2) if (pa[x, y] != pb[x, y]) different++
        }
        return different
    }

    @Test
    fun specimenGlyphsAndFontInfoAreDrawnFromTheSample() {
        val specimen = shot("home-specimen", sample)
        val glyphs = shot("home-glyphs", sample, HomeView.GLYPHS)
        val info = shot("home-font-info", sample, HomeView.FONT_INFO)
        for (s in listOf(specimen, glyphs, info)) {
            assertTrue(s.file.length() > 0)
            assertTrue(inkFraction(s) > 0.02, "${s.file.name} is nearly blank")
        }
    }

    @Test
    fun theProofSetsTheWordsAtEverySizeAndNamesWhatIsNotDrawn() {
        val proof =
            ScreenshotHarness.capture(name = "words", width = 780, height = 2400, density = 2f) {
                With(sample) {
                    val project = checkNotNull(rememberOpenProject())
                    WordsScreen(CanvasTextures.PAPER, project, checkNotNull(project.font), DeckSection.DRAW, glyph = "n", onBack = {})
                }
            }
        assertTrue(inkFraction(proof) > 0.05, "the words are there, and a panel of them light on dark")
        val font =
            checkNotNull(sample.current.value).let {
                ProjectFont.of(
                    it.state.value.font.masters
                        .first(),
                )
            }
        assertTrue(wordsWith('e').startsWith("nen oeo ee "), "a letter is shown between straight ones, round ones and itself first")
        for (letter in 'a'..'z') assertTrue(wordsWith(letter).split(' ').size >= 6, "$letter has words of its own: ${wordsWith(letter)}")
        for (letter in 'A'..'Z') assertTrue(wordsWith(letter).split(' ').size >= 4, "$letter has names of its own: ${wordsWith(letter)}")
        assertEquals(listOf('\u4E2D'), notDrawn(font, "nn \u4E2D\u4E2D"))
    }

    @Test
    fun theScreensChangeWhenTheProjectChanges() {
        for ((view, name) in listOf(HomeView.SPECIMEN to "specimen", HomeView.GLYPHS to "glyphs", HomeView.FONT_INFO to "font-info")) {
            val mine = shot("home-$name-sample", sample, view)
            val theirs = shot("home-$name-poppins", poppins, view)
            assertTrue(differentPixels(mine, theirs) > 2000, "$name looks the same for two different fonts: it is not reading the project")
        }
    }

    @Test
    fun withNoProjectOpenThereAreNoLettersJustAnInvitationToOpenOne() {
        val empty = shot("home-no-project", null, height = 900)
        val withProject = shot("home-no-project-compare", sample, height = 900)
        assertTrue(inkFraction(empty) < inkFraction(withProject), "an empty Home should hold less than a font's")
    }
}
