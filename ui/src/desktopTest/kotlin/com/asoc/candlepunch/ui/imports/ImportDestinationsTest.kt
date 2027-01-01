// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.imports

import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.project.IN_MEMORY_WORKSPACE_ROOT
import com.asoc.candlepunch.ui.project.createProjectWorkspace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What the audit tells a person about where their project will live, for the browser's destination. The storage itself is tested in a browser (:project:storage). */
class ImportDestinationsTest {
    private val browser = BrowserImportDestination(IN_MEMORY_WORKSPACE_ROOT)

    @Test
    fun theBrowserBuildSaysTheProjectStaysOnThisDeviceAndNamesTheCommandThatSavesACopy() {
        val text = browser.describe(IN_MEMORY_WORKSPACE_ROOT, "Poppins")
        assertTrue("on this device" in text, text)
        assertTrue("Nothing is uploaded" in text, text)
        // The command it names hands the zip to the browser as a download (ProjectPaletteActionsTest).
        assertTrue("Download project (.zip)" in text, text)
        assertTrue(browser.persists)
    }

    @Test
    fun theAuditShownOnTheBrowserBuildCarriesThatSentenceAndMakesTheProjectUnderItsRoot() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val poppins = ImportFixtures.fontBytes("data/learn-faces/poppins/Poppins-Regular.ttf")
            val picker =
                object : FontFilePicker {
                    override val canPickUfoFolder: Boolean get() = false
                    override val ufoFolderUnavailableReason: String get() = "n/a"

                    override suspend fun pickFont(): PickResult = PickResult.Font("Poppins-Regular.ttf", poppins)

                    override suspend fun pickUfoFolder(): PickResult = pickFont()
                }
            val workspace = createProjectWorkspace(scope)
            val controller = FontImportController(workspace, picker, browser, scope)
            controller.openFont(DeckSection.HOME)
            val auditing = withTimeout(20_000) { controller.state.first { it is ImportState.Auditing } } as ImportState.Auditing
            assertEquals(browser.describe(null, "Poppins"), auditing.where)
            assertEquals(IN_MEMORY_WORKSPACE_ROOT, auditing.parent)

            controller.confirm()
            withTimeout(20_000) { controller.state.first { it == ImportState.Idle } }
            val session = workspace.current.value
            assertIs<ProjectLocation.InMemory>(session?.store?.location, "under the root the destination was given")
            Unit
        }
}
