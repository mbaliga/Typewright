// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.project

import com.asoc.candlepunch.project.CreateResult
import com.asoc.candlepunch.project.Durability
import com.asoc.candlepunch.project.InMemoryProjectStore
import com.asoc.candlepunch.project.MetaChange
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.ProjectStore
import com.asoc.candlepunch.project.SaveStatus
import com.asoc.candlepunch.project.StorageProvider
import com.asoc.candlepunch.project.StoreLookup
import com.asoc.candlepunch.ui.ScreenshotHarness
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The question a person gets when work is not saved: what it says, what each answer does, and that no way out of a project goes round it. */
class SaveTroubleTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage = BreakableStorage()
    private val workspace = createProjectWorkspace(scope, storage = storage)
    private val copies = mutableListOf<String>()
    private val trouble =
        SaveTrouble(scope) {
            object : FileExporter {
                override val describe = "test"

                override suspend fun export(
                    suggestedName: String,
                    mimeType: String,
                    bytes: ByteArray,
                ): ExportOutcome {
                    copies += suggestedName
                    return ExportOutcome.Saved("in Downloads")
                }
            }
        }

    @AfterTest
    fun end() = scope.cancel()

    private suspend fun newProject(name: String): ProjectSession =
        (workspace.create(IN_MEMORY_WORKSPACE_ROOT, blankNewProjectSpec(name)) as CreateResult.Created).session

    /** An edit; every call changes the project. */
    private var edits = 0

    private fun ProjectSession.edit() {
        update(MetaChange.SetScripts(listOf("Latn", "Cy$edits")))
        edits++
    }

    private suspend fun until(
        what: String,
        met: () -> Boolean,
    ) = withTimeout(10_000) {
        while (!met()) delay(5)
        assertTrue(met(), what)
    }

    @Test
    fun aDrawingIsNamedByItsLetterAndNotByItsFile() {
        assertEquals("The letter n", savedThing("fonts/Hyle-Bold.ufo/glyphs/n.glif"))
        assertEquals("The letter A", savedThing("glyphs/A_.glif"))
        assertEquals("The letter T_h", savedThing("glyphs/T__h.glif"))
        assertEquals("fontinfo.plist", savedThing("Hyle.ufo/fontinfo.plist"))
    }

    @Test
    fun aFailedSaveIsSaidUntilItWorks() =
        runBlocking<Unit> {
            val session = newProject("Mine")
            workspace.mayLeaveUnsaved = trouble::mayLeave
            scope.launch { trouble.follow(session) }
            storage.broken = true
            session.edit()
            session.flush()
            until("the question comes up") { trouble.question != null }
            val question = assertNotNull(trouble.question)
            assertEquals("Not saved yet", question.title)
            assertTrue("no room left" in question.text, question.text)
            assertEquals(listOf(SaveChoice.TRY_AGAIN, SaveChoice.SAVE_A_COPY, SaveChoice.LATER), question.choices)

            trouble.choose(SaveChoice.SAVE_A_COPY)
            until("the copy is spoken of") { trouble.said != null }
            assertEquals(listOf("Mine.zip"), copies)
            assertEquals("The copy is saved in Downloads.", trouble.said)

            trouble.choose(SaveChoice.LATER)
            assertNull(trouble.question)
            assertTrue(trouble.isPutAway)
            trouble.bringBack()
            assertNotNull(trouble.question)

            storage.broken = false
            trouble.choose(SaveChoice.TRY_AGAIN)
            until("the question goes") { trouble.question == null }
            assertFalse(trouble.isPutAway)
            assertFalse(session.hasUnsavedWork)
        }

    @Test
    fun aFileChangedByAnotherAppOffersBothVersions() =
        runBlocking<Unit> {
            val session = newProject("Mine")
            scope.launch { trouble.follow(session) }
            storage.stores
                .getValue("Mine")
                .inner
                .writeAtomic("candlepunch.json", "somebody else's".encodeToByteArray())
            session.edit()
            assertIs<SaveStatus.Conflict>(session.flush())
            until("the question comes up") { trouble.question != null }
            val question = assertNotNull(trouble.question)
            assertTrue("candlepunch.json" in question.text, question.text)
            assertEquals(SaveChoice.KEEP_MINE, question.choices.first())
            assertTrue(SaveChoice.LOAD_THE_OTHER in question.choices)

            trouble.choose(SaveChoice.LOAD_THE_OTHER)
            until("it says the other cannot be read") { trouble.said != null }
            assertTrue(session.hasUnsavedWork)

            trouble.choose(SaveChoice.KEEP_MINE)
            until("the question goes") { trouble.question == null }
            assertFalse(session.hasUnsavedWork)
        }

    @Test
    fun leavingAsksFirstAndStayingKeepsTheProjectOpen() =
        runBlocking<Unit> {
            val session = newProject("Mine")
            workspace.mayLeaveUnsaved = trouble::mayLeave
            scope.launch { trouble.follow(session) }
            storage.broken = true
            session.edit()

            val first = scope.async { closeCurrentProject(workspace) }
            until("leaving is asked about") { trouble.isLeaving }
            assertEquals(listOf(SaveChoice.TRY_AGAIN, SaveChoice.SAVE_A_COPY, SaveChoice.LEAVE, SaveChoice.STAY), trouble.question?.choices)
            trouble.choose(SaveChoice.STAY)
            assertEquals("Close project: Mine has changes that could not be saved, so it stays open.", first.await())
            assertEquals(session, workspace.current.value)

            // Saving after all is an answer too: the project is left with nothing lost.
            val second = scope.async { workspace.readyToLeave() }
            until("leaving is asked about again") { trouble.isLeaving }
            storage.broken = false
            trouble.choose(SaveChoice.TRY_AGAIN)
            assertTrue(second.await())
            assertFalse(session.hasUnsavedWork)

            storage.broken = true
            session.edit()
            val third = scope.async { workspace.open(ProjectLocation.InMemory("nowhere")) }
            until("leaving is asked about a third time") { trouble.isLeaving }
            trouble.choose(SaveChoice.LEAVE)
            assertIs<OpenResult.Damaged>(third.await())
        }

    @Test
    fun theQuestionFitsAPhoneAndAWideScreen() =
        runBlocking<Unit> {
            val session = newProject("Hyle Deco")
            scope.launch { trouble.follow(session) }
            storage.broken = true
            session.edit()
            session.flush()
            until("the question comes up") { trouble.question != null }
            for ((name, width, height) in listOf(Triple("phone", 720, 1280), Triple("desktop", 2880, 1800))) {
                val shot =
                    ScreenshotHarness.captureWithText("save-trouble-$name", width, height) {
                        SaveTroublePanel(trouble, CanvasTextures.PAPER)
                    }
                assertTrue(shot.has("Not saved yet"))
                for (choice in trouble.question!!.choices) assertTrue(shot.isVisible(choice.label), "${choice.label} on a $name")
            }
        }

    private class BreakableStore(
        val inner: InMemoryProjectStore,
        private val isBroken: () -> Boolean,
    ) : ProjectStore by inner {
        override val durability = Durability.PERSISTENT

        override suspend fun writeAtomic(
            path: String,
            bytes: ByteArray,
        ) {
            check(!isBroken()) { "no room left" }
            inner.writeAtomic(path, bytes)
        }
    }

    private class BreakableStorage : StorageProvider {
        @Volatile
        var broken = false
        val stores = mutableMapOf<String, BreakableStore>()

        override suspend fun storeFor(location: ProjectLocation): StoreLookup =
            stores[(location as ProjectLocation.InMemory).name]?.let { StoreLookup.Available(it) } ?: StoreLookup.Missing

        override suspend fun createChild(
            parent: ProjectLocation,
            name: String,
        ): ProjectLocation {
            stores.getOrPut(name) { BreakableStore(InMemoryProjectStore(name)) { broken } }
            return ProjectLocation.InMemory(name)
        }
    }

    @Test
    fun aProjectWhoseFolderIsGoneIsSaidToBeSoAndCanBeWrittenAgain() =
        runBlocking<Unit> {
            val session = newProject("Mine")
            scope.launch { trouble.follow(session) }
            val store = storage.stores.getValue("Mine").inner
            for (path in store.list()) store.delete(path)
            session.edit()
            session.flush()
            until("the question comes up") { trouble.question != null }
            val question = assertNotNull(trouble.question)
            assertEquals("The project's folder is gone", question.title)
            assertFalse("Another app" in question.text, question.text)
            assertEquals(
                listOf(SaveChoice.TRY_AGAIN, SaveChoice.WRITE_IT_AGAIN, SaveChoice.SAVE_A_COPY, SaveChoice.LATER),
                question.choices,
            )
            trouble.choose(SaveChoice.WRITE_IT_AGAIN)
            until("the question goes") { trouble.question == null }
            assertTrue(store.list().size > 5, "the whole project is there again: ${store.list()}")
        }
}
