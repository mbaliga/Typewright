// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter
import com.asoc.candlepunch.ui.project.ProjectFolderPicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * End-to-end proof that the command palette's project entries (`CommandPalette.kt`'s own
 * `projectPaletteEntries`, docs/PROJECT_MODEL.md §13's palette table) do the real
 * [ProjectWorkspace] call through this worktree's stopgap wiring, not a stub: [createProjectWorkspace]'s
 * own in-memory [InMemoryStorageProvider]/[InMemoryAppConfigStore] (the fallback for WP3's real
 * desktop folder-and-file storage, not yet in this worktree) stand in for "a temp dir" here --
 * every write really happens, is really read back, and a name clash is really retried, exactly as
 * a real filesystem store would behave for the same sequence of calls.
 */
class ProjectPaletteActionsTest {
    private fun workspace(): ProjectWorkspace = createProjectWorkspace(CoroutineScope(Dispatchers.Default))

    @Test
    fun aFolderThatCannotBeMadeIsReportedNotThrown() =
        runBlocking {
            val workspace = workspace()
            val broken =
                object : ProjectFolderPicker {
                    override suspend fun pickNewProjectParent(): ProjectLocation =
                        throw IllegalArgumentException("AndroidStorageProvider.createChild needs a SafTree location")

                    override suspend fun pickProjectToOpen(): ProjectLocation? = null
                }

            val result = createUntitledProject(workspace, broken)

            assertTrue(result.startsWith("New project…: could not create the project"), result)
            assertTrue("needs a SafTree location" in result, "the cause is named: $result")
            assertEquals(null, workspace.current.value, "nothing was opened")
        }

    @Test
    fun newProjectCreatesABlankUntitledProjectAndItBecomesCurrent() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)

            val result = createUntitledProject(workspace, picker)

            assertTrue(result.contains("created \"Untitled\""), result)
            val session = workspace.current.value
            requireNotNull(session) { "expected a project to be open after New project…" }
            assertEquals("Untitled", session.state.value.meta.manifest.name)
            assertEquals(
                "Regular",
                session.state.value.font.masters
                    .single()
                    .styleName,
            )
        }

    @Test
    fun newProjectRunsOnCreatedOnceTheProjectActuallyExists() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)
            var created = 0

            createUntitledProject(workspace, picker, onCreated = { created++ })

            assertEquals(1, created)
        }

    @Test
    fun newProjectWithNoFolderChosenNeverRunsOnCreated() =
        runBlocking {
            val workspace = workspace()
            val picker =
                object : ProjectFolderPicker {
                    override suspend fun pickNewProjectParent() = null

                    override suspend fun pickProjectToOpen() = null
                }
            var created = 0

            val result = createUntitledProject(workspace, picker, onCreated = { created++ })

            assertTrue(result.contains("no folder was chosen"), result)
            assertEquals(0, created)
        }

    @Test
    fun aSecondNewProjectRetriesAsUntitled2OnANameClash() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)

            createUntitledProject(workspace, picker)
            val second = createUntitledProject(workspace, picker)

            assertTrue(second.contains("created \"Untitled 2\""), second)
            assertEquals(
                "Untitled 2",
                workspace.current.value
                    ?.state
                    ?.value
                    ?.meta
                    ?.manifest
                    ?.name,
            )
        }

    @Test
    fun openProjectReopensTheMostRecentlyTouchedProjectAfterItWasClosed() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)
            createUntitledProject(workspace, picker)
            closeCurrentProject(workspace)
            assertNull(workspace.current.value)

            val result = openPickedProject(workspace, picker)

            assertTrue(result.contains("opened \"Untitled\""), result)
            assertEquals(
                "Untitled",
                workspace.current.value
                    ?.state
                    ?.value
                    ?.meta
                    ?.manifest
                    ?.name,
            )
        }

    @Test
    fun openProjectWithNothingToOpenSaysSoHonestly() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)

            val result = openPickedProject(workspace, picker)

            assertTrue(result.contains("nothing to open yet"), result)
        }

    @Test
    fun saveNowFlushesTheOpenInMemoryProjectAndReportsItsRealStatus() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)
            createUntitledProject(workspace, picker)

            // InMemoryProjectStore is Durability.TAB_ONLY -- the honest status word for it is
            // "in this tab only", never "saved" (that would claim persistence this fallback store
            // does not have).
            val result = saveProjectNow(workspace)

            assertEquals("Save now: in this tab only.", result)
        }

    @Test
    fun saveNowWithNoProjectOpenSaysSoHonestly() =
        runBlocking {
            assertEquals("Save now: no project is open.", saveProjectNow(workspace()))
        }

    @Test
    fun closeProjectClosesTheOpenProjectAndClearsCurrent() =
        runBlocking {
            val workspace = workspace()
            val picker = InMemoryProjectFolderPicker(workspace)
            createUntitledProject(workspace, picker)

            val result = closeCurrentProject(workspace)

            assertEquals("Close project: closed.", result)
            assertNull(workspace.current.value)
        }

    @Test
    fun closeProjectWithNoneOpenSaysSoHonestly() =
        runBlocking {
            assertEquals("Close project: no project is open.", closeCurrentProject(workspace()))
        }

    @Test
    fun openProjectClosesTheOneThatWasOpenOnlyOnceAnotherHasOpened() =
        runBlocking {
            val workspace = workspace()
            val home = InMemoryProjectFolderPicker(workspace)
            createUntitledProject(workspace, home)
            val first = checkNotNull(workspace.current.value)
            createUntitledProject(workspace, home)
            val second = checkNotNull(workspace.current.value)
            var opened = 0

            val nowhere = pickerFor(ProjectLocation.InMemory("workspace/never made"))
            val refused = openPickedProject(workspace, nowhere) { opened++ }

            assertTrue(refused.startsWith("Open project…: "), refused)
            assertEquals(second, workspace.current.value, "a folder that can't be opened leaves the open project open")
            assertEquals(0, opened)

            openPickedProject(workspace, pickerFor(second.store.location)) { opened++ }
            assertEquals(second, workspace.current.value, "a project that is open already stays the same session")
            assertEquals(1, opened)

            val result = openPickedProject(workspace, pickerFor(first.store.location)) { opened++ }
            assertTrue(result.contains("opened \"Untitled\""), result)
            assertEquals(
                first.store.location,
                workspace.current.value
                    ?.store
                    ?.location,
            )
            assertEquals(2, opened)
        }

    @Test
    fun aFolderPickerThatCannotBeShownSaysSo() =
        runBlocking {
            val broken =
                object : ProjectFolderPicker {
                    override suspend fun pickNewProjectParent(): ProjectLocation? = null

                    override suspend fun pickProjectToOpen(): ProjectLocation? = error("no document picker")
                }

            val result = openPickedProject(workspace(), broken)

            assertEquals("Open project…: the folder picker could not be shown (no document picker).", result)
        }

    @Test
    fun downloadProjectZipHandsTheOpenProjectsFilesToTheExporter() =
        runBlocking {
            val workspace = workspace()
            createUntitledProject(workspace, InMemoryProjectFolderPicker(workspace))
            val exporter = RecordingExporter()

            val result = downloadProjectZip(workspace, exporter)

            assertEquals("Handed over.", result)
            assertEquals("Untitled.zip", exporter.name)
            assertEquals("application/zip", exporter.mimeType)
            val names = mutableListOf<String>()
            java.util.zip.ZipInputStream(exporter.bytes.inputStream()).use { zip ->
                while (true) names += (zip.nextEntry ?: break).name
            }
            assertTrue("candlepunch.json" in names, names.toString())
            assertTrue(names.any { it.endsWith(".ufo/metainfo.plist") }, names.toString())
        }

    @Test
    fun downloadProjectZipWithNoProjectOpenSaysSoHonestly() =
        runBlocking {
            assertEquals("Download project (.zip): no project is open.", downloadProjectZip(workspace(), RecordingExporter()))
        }

    private fun pickerFor(location: ProjectLocation) =
        object : ProjectFolderPicker {
            override suspend fun pickNewProjectParent(): ProjectLocation? = null

            override suspend fun pickProjectToOpen(): ProjectLocation = location
        }

    private class RecordingExporter : FileExporter {
        var name = ""
        var mimeType = ""
        var bytes = ByteArray(0)
        override val describe: String get() = "download"

        override suspend fun export(
            suggestedName: String,
            mimeType: String,
            bytes: ByteArray,
        ): ExportOutcome {
            name = suggestedName
            this.mimeType = mimeType
            this.bytes = bytes
            return ExportOutcome.Handed("Handed over.")
        }
    }
}
