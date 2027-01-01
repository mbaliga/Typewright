// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import com.asoc.candlepunch.project.CreateResult
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.ui.ScreenshotHarness
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A font file is not saved as Untitled without a question: what is asked, when, and what each answer does. */
class NameFirstTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val workspace = createProjectWorkspace(scope)
    private val nameFirst = NameFirst()
    private var saved = 0

    @AfterTest
    fun end() = scope.cancel()

    private fun newProject(name: String): ProjectSession =
        runBlocking { (workspace.create(IN_MEMORY_WORKSPACE_ROOT, blankNewProjectSpec(name)) as CreateResult.Created).session }

    private fun ProjectSession.family(): String? =
        state.value.font.defaultMaster
            ?.ufo
            ?.fontInfo
            ?.familyName

    @Test
    fun aFontWithANameIsSavedAtOnce() {
        nameFirst.before(newProject("Marigold")) { saved++ }
        assertNull(nameFirst.question)
        assertEquals(1, saved)
    }

    @Test
    fun anUntitledFontIsAskedForItsNameAndTakesIt() {
        val session = newProject("Untitled")
        nameFirst.before(session) { saved++ }
        assertNotNull(nameFirst.question)
        assertEquals(0, saved, "nothing is saved before the answer")
        nameFirst.answer("  Untitled ")
        assertNotNull(nameFirst.question, "Untitled is no answer")
        nameFirst.answer(" Marigold ")
        assertNull(nameFirst.question)
        assertEquals("Marigold", session.family())
        assertEquals(1, saved)
        nameFirst.before(session) { saved++ }
        assertEquals(2, saved, "and is not asked again")
    }

    @Test
    fun theNameCanStayAndTheSaveCanBeLeft() {
        val session = newProject("Untitled")
        nameFirst.before(session) { saved++ }
        nameFirst.goOn()
        assertEquals(1, saved)
        assertEquals("Untitled", session.family())
        nameFirst.before(session) { saved++ }
        nameFirst.cancel()
        assertNull(nameFirst.question)
        assertEquals(1, saved)
    }

    @Test
    fun theQuestionSaysWhatItIsFor() {
        nameFirst.before(newProject("Untitled")) {}
        val page =
            ScreenshotHarness.captureWithText(name = "name-first", width = 780, height = 1688) {
                NameFirstPanel(nameFirst, CanvasTextures.PAPER)
            }
        for (words in listOf("What is your font called?", "still called Untitled", "Save it under this name", "Keep Untitled", "Not now")) {
            assertTrue(page.isVisible(words), words)
        }
    }
}
