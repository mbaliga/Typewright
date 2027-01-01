// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.imports.ImportOutcome
import com.asoc.candlepunch.project.imports.ImportReview
import com.asoc.candlepunch.project.imports.ProjectImporter
import com.asoc.candlepunch.project.imports.reviewFontFile
import com.asoc.candlepunch.ui.ScreenshotHarness
import com.asoc.candlepunch.ui.imports.FontFilePicker
import com.asoc.candlepunch.ui.imports.FontImportController
import com.asoc.candlepunch.ui.imports.ImportDestination
import com.asoc.candlepunch.ui.imports.ImportFixtures
import com.asoc.candlepunch.ui.imports.ImportState
import com.asoc.candlepunch.ui.imports.LocalFontImport
import com.asoc.candlepunch.ui.imports.PickResult
import com.asoc.candlepunch.ui.project.IN_MEMORY_WORKSPACE_ROOT
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.SampleProject
import com.asoc.candlepunch.ui.project.createProjectWorkspace
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * S01's choices: the ways to start from something the person has, on the empty state and under a list of projects alike, with a UFO folder
 * opened from under Open a font. What each does is checked by tapping it on the rendered screen; the PNGs under `ui/build/screenshots/` are
 * for looking at.
 */
class ProjectsChoicesScreenshotTest {
    private class RecordingPicker(
        override val canPickUfoFolder: Boolean = true,
        override val ufoFolderUnavailableReason: String? = if (canPickUfoFolder) null else "the folder dialog isn't here",
    ) : FontFilePicker {
        val fonts = AtomicInteger()
        val folders = AtomicInteger()
        private val never = CompletableDeferred<PickResult>()

        override suspend fun pickFont(): PickResult {
            fonts.incrementAndGet()
            return never.await()
        }

        override suspend fun pickUfoFolder(): PickResult {
            folders.incrementAndGet()
            return never.await()
        }
    }

    private object Destination : ImportDestination {
        override val persists: Boolean get() = false

        override suspend fun parentFolder(): ProjectLocation = IN_MEMORY_WORKSPACE_ROOT

        override fun describe(
            parent: ProjectLocation?,
            folderName: String,
        ): String = "in memory"
    }

    private fun controllerOver(
        workspace: ProjectWorkspace,
        picker: FontFilePicker,
    ): FontImportController = FontImportController(workspace, picker, Destination, CoroutineScope(SupervisorJob() + Dispatchers.Default))

    private fun emptyWorkspace(): ProjectWorkspace = createProjectWorkspace(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    private fun render(
        name: String,
        workspace: ProjectWorkspace,
        controller: FontImportController,
    ) = ScreenshotHarness.captureWithText(name = name, width = 780, height = 1688, density = 2f) {
        CompositionLocalProvider(LocalProjectWorkspace provides workspace, LocalFontImport provides controller) {
            ProjectsScreen(texture = CanvasTextures.PAPER, onOpened = {})
        }
    }

    /** Taps the middle of the text on S01 that starts with [words]. */
    private fun tap(
        workspace: ProjectWorkspace,
        controller: FontImportController,
        words: String,
    ) {
        val text = render("projects-choices-tap", workspace, controller).texts.first { it.text.startsWith(words) }
        ImageComposeScene(width = 780, height = 1688, density = Density(2f)) {
            CompositionLocalProvider(LocalProjectWorkspace provides workspace, LocalFontImport provides controller) {
                ProjectsScreen(texture = CanvasTextures.PAPER, onOpened = {})
            }
        }.use { scene ->
            scene.render(0)
            val at = text.bounds.center
            val primary = PointerButtons(isPrimaryPressed = true)
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.render(16_000_000)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = primary, button = PointerButton.Primary)
            scene.render(32_000_000)
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
            scene.render(48_000_000)
        }
    }

    private fun awaitState(
        controller: FontImportController,
        predicate: (ImportState) -> Boolean,
    ) {
        val deadline = System.nanoTime() + 20_000_000_000L
        while (!predicate(controller.state.value)) {
            check(System.nanoTime() < deadline) { "the import never reached the state: ${controller.state.value}" }
            Thread.sleep(5)
        }
    }

    @Test
    fun theEmptyStateHasTheThreeChoicesTheBoardNamesAndNoOthers() {
        assertEquals(
            listOf("Make a new font", "Open a font", "Try the sample (Hyle Deco)"),
            startChoices(importAvailable = true).map { it.title },
        )
        assertEquals(
            listOf("Make a new font"),
            startChoices(importAvailable = false).map { it.title },
            "without an import flow only the drawings choice is offered",
        )
    }

    @Test
    fun aUfoFolderIsOfferedUnderOpenAFontOrTheReasonItCannotBeIsGiven() {
        val workspace = emptyWorkspace()
        assertEquals(UfoFolderOption.Offered, ufoFolderOption(controllerOver(workspace, RecordingPicker(canPickUfoFolder = true))))
        val none = ufoFolderOption(controllerOver(workspace, RecordingPicker(canPickUfoFolder = false)))
        assertEquals(UfoFolderOption.Unavailable("the folder dialog isn't here"), none)
        val noReason =
            ufoFolderOption(controllerOver(workspace, RecordingPicker(canPickUfoFolder = false, ufoFolderUnavailableReason = null)))
        assertIs<UfoFolderOption.Unavailable>(noReason)
        assertTrue(noReason.reason.isNotBlank())
    }

    @Test
    fun tappingEachChoiceOnTheEmptyScreenDoesWhatItSays() {
        val workspace = emptyWorkspace()
        val picker = RecordingPicker()
        val controller = controllerOver(workspace, picker)
        render("projects-choices-empty", workspace, controller)

        tap(workspace, controller, "Open a font")
        awaitState(controller) { it is ImportState.Picking }
        assertEquals(1, picker.fonts.get(), "Open a font asks the font picker")
        assertEquals(0, picker.folders.get())
        controller.cancel()

        tap(workspace, controller, "Open a font from another editor (UFO folder)")
        awaitState(controller) { it is ImportState.Picking }
        assertEquals(1, picker.folders.get(), "or a UFO folder asks the folder picker")
        assertEquals(1, picker.fonts.get())
        controller.cancel()

        tap(workspace, controller, "Try the sample")
        awaitState(controller) { it is ImportState.Auditing }
        assertTrue(
            (controller.state.value as ImportState.Auditing).sample,
            "Try the sample audits the bundled font and says it is the sample",
        )
        controller.cancel()
    }

    @Test
    fun withProjectsInTheListEveryWayToOpenAndToKeepACopyIsStillThere() {
        val workspace = SampleProject.workspace()
        val picker = RecordingPicker()
        val controller = controllerOver(workspace, picker)
        val page = render("projects-choices-with-project", workspace, controller)
        for (words in listOf("Make a new font", "Open a font", "Open a font from another", "Try the sample", "Save a copy of")) {
            assertTrue(page.isVisible(words), "$words, in the list of one project")
        }
        assertTrue(page.has("Its licence is checked"), "the line about each stays: one font in the list does not teach what the rest mean")

        tap(workspace, controller, "Open a font")
        awaitState(controller) { it is ImportState.Picking }
        assertEquals(1, picker.fonts.get())
        controller.cancel()
    }

    @Test
    fun theProjectsStandOverTheChoicesAndEachHasACrossOfItsOwn() {
        val workspace = SampleProject.workspace()
        val ready =
            assertIs<ImportReview.Ready>(
                reviewFontFile("Poppins-Regular.ttf", ImportFixtures.fontBytes("data/learn-faces/poppins/Poppins-Regular.ttf")),
            )
        val outcome = runBlocking { ProjectImporter(workspace).create(ready.candidate, IN_MEMORY_WORKSPACE_ROOT, "Poppins") }
        assertIs<ImportOutcome.Imported>(outcome)
        val page = render("projects-choices-two-projects", workspace, controllerOver(workspace, RecordingPicker()))
        val poppins = page.texts.first { it.text == "Poppins" }
        val first = page.texts.first { it.text.startsWith("Make a new font") }
        assertTrue(poppins.bounds.bottom < first.bounds.top)
        assertTrue(page.isVisible("Save a copy of Poppins"), "the copy is of the project that is open")
    }
}
