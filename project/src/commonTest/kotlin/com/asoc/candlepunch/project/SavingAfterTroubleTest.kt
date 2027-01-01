// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.readUfoProject
import com.asoc.candlepunch.project.scrapbook.ScrapbookManifest
import com.asoc.candlepunch.project.scrapbook.ScrapbookPin
import com.asoc.candlepunch.project.scrapbook.ScrapbookPinKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What [ProjectSession] does after a save that went wrong: it goes on saving. A write that failed half way through the files, an edit made
 * while a save was running and a file another program changed each used to end in lost work.
 */
class SavingAfterTroubleTest {
    private val a = GlyphRef("regular", "A")
    private val b = GlyphRef("regular", "B")

    private suspend fun session(
        env: SessionEnvironment,
        store: ProjectStore,
    ): ProjectSession {
        val spec =
            NewProjectSpec(
                name = "Fixture Project",
                brief = Fixtures.manifest().brief,
                scripts = listOf("Latn"),
                masters = listOf(NewMaster(id = "regular", styleName = "Regular", ufo = Fixtures.ufoProject())),
            )
        return (ProjectSession.create(store, spec, env) as CreateResult.Created).session
    }

    private fun ProjectSession.ufoPath() =
        state.value.font.masters
            .single()
            .path

    private suspend fun FaultyStore.widthOf(
        session: ProjectSession,
        glyph: String,
    ): Int? {
        val folder = "${session.ufoPath()}/"
        val files = inner.snapshot().files.filterKeys { it.startsWith(folder) }
        return readUfoProject(files.mapKeys { it.key.removePrefix(folder) }.mapValues { it.value.decodeToString() })
            .glyphs
            .single { it.name == glyph }
            .advanceWidth
    }

    private fun assertSaved(status: SaveStatus) = assertIs<SaveStatus.Saved>(status, "expected a finished save, was $status")

    @Test
    fun aSaveThatFailedHalfWayIsFinishedByTheNextOne() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            session.execute(SetAdvance(b, 610))
            store.failsOn = { it.endsWith("B_.glif") }
            val failed = assertIs<SaveStatus.Failed>(session.flush())
            assertTrue(failed.path.endsWith("B_.glif"), failed.path)
            assertTrue(session.hasUnsavedWork)

            store.failsOn = { false }
            assertSaved(session.flush())
            assertEquals(600, store.widthOf(session, "A"))
            assertEquals(610, store.widthOf(session, "B"))
            assertFalse(session.hasUnsavedWork)
        }

    @Test
    fun workDoneAfterAFailedSaveIsSavedToo() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            session.execute(SetAdvance(b, 610))
            store.failsOn = { it.endsWith("B_.glif") }
            assertIs<SaveStatus.Failed>(session.flush())
            store.failsOn = { false }
            session.execute(SetAdvance(a, 620))
            session.execute(SetAdvance(b, 630))
            assertSaved(session.flush())
            assertEquals(620, store.widthOf(session, "A"))
            assertEquals(630, store.widthOf(session, "B"))
        }

    @Test
    fun aWriteThatLandedAndThenFailedIsNotTakenForSomebodyElses() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            store.failsOn = { true }
            store.writesBeforeFailing = true
            assertIs<SaveStatus.Failed>(session.flush())
            store.failsOn = { false }
            session.execute(SetAdvance(a, 640))
            assertSaved(session.flush())
            assertEquals(640, store.widthOf(session, "A"))
        }

    @Test
    fun aFailedSaveIsTriedAgainByItself() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            store.failsOn = { true }
            session.execute(SetAdvance(a, 600))
            advanceTimeBy(2_000)
            assertIs<SaveStatus.Failed>(session.saveStatus.value)
            store.failsOn = { false }
            advanceTimeBy(AutosavePolicy().retryMillis.first() + 1)
            runCurrent()
            assertSaved(session.saveStatus.value)
            assertEquals(600, store.widthOf(session, "A"))
        }

    @Test
    fun aStoreThatStaysBrokenIsNotAskedForEver() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            store.failsOn = { true }
            session.execute(SetAdvance(a, 600))
            advanceUntilIdle()
            advanceTimeBy(24 * 60 * 60 * 1_000L)
            assertIs<SaveStatus.Failed>(session.saveStatus.value)
            assertTrue(session.hasUnsavedWork)
        }

    @Test
    fun anEditMadeWhileASaveRunsNeitherStopsItNorIsForgotten() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            val gate = CompletableDeferred<Unit>()
            store.gate = gate
            session.execute(SetAdvance(a, 600))
            session.execute(SetAdvance(b, 610))
            advanceTimeBy(1_600)
            assertEquals(SaveStatus.Saving, session.saveStatus.value)

            session.execute(SetAdvance(a, 700))
            store.gate = null
            gate.complete(Unit)
            runCurrent()
            assertTrue(session.hasUnsavedWork, "the edit made meanwhile still has to be saved")
            assertIs<SaveStatus.Pending>(session.saveStatus.value)
            advanceTimeBy(1_600)
            assertSaved(session.saveStatus.value)
            assertEquals(700, store.widthOf(session, "A"))
            assertEquals(610, store.widthOf(session, "B"))
        }

    @Test
    fun aDragLetGoOfAfterASaveLeavesNoTraceOnDisk() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            session.execute(SetAdvance(b, 610))
            val gesture = session.beginGesture("Move")
            gesture.update(SetAdvance(a, 900))
            advanceTimeBy(1_600)
            assertEquals(900, store.widthOf(session, "A"))
            gesture.cancel()
            assertTrue(session.hasUnsavedWork)
            advanceTimeBy(1_600)
            assertEquals(500, store.widthOf(session, "A"))
        }

    @Test
    fun aFlushInTheMiddleOfADragSavesWhereItIs() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            val gesture = session.beginGesture("Move")
            gesture.update(SetAdvance(a, 900))
            assertTrue(session.hasUnsavedWork)
            assertSaved(session.flush())
            assertEquals(900, store.widthOf(session, "A"))
        }

    @Test
    fun aFileThatAlreadyHoldsWhatIsBeingSavedIsNoConflict() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            val path = "${session.ufoPath()}/glyphs/A_.glif"
            session.execute(SetAdvance(a, 600))
            store.inner.writeAtomic(path, session.buildSnapshot(includeBuild = false).readBytes(path))
            assertSaved(session.flush())
        }

    @Test
    fun loadingTheOtherVersionStartsAFreshHistory() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            session.flush()
            val path = "${session.ufoPath()}/glyphs/A_.glif"
            val theirs =
                store
                    .read(path)!!
                    .decodeToString()
                    .replace("600", "777")
                    .encodeToByteArray()
            store.inner.writeAtomic(path, theirs)
            session.execute(SetAdvance(a, 700))
            assertIs<SaveStatus.Conflict>(session.flush())
            session.resolveConflict(keepMine = false)
            assertEquals(
                777,
                session.state.value.font
                    .glyph(a)!!
                    .advanceWidth,
            )
            assertFalse(session.hasUnsavedWork)
            assertFalse(session.undo(), "undo would bring back a font that is no longer the project")
            session.execute(SetAdvance(a, 710))
            assertSaved(session.flush())
        }

    @Test
    fun loadingAnotherVersionThatCannotBeReadKeepsMine() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            session.flush()
            val path = "${session.ufoPath()}/glyphs/A_.glif"
            store.inner.writeAtomic(path, "half a file".encodeToByteArray())
            session.execute(SetAdvance(a, 700))
            assertIs<SaveStatus.Conflict>(session.flush())
            assertIs<SaveStatus.Conflict>(session.resolveConflict(keepMine = false))
            assertEquals(
                700,
                session.state.value.font
                    .glyph(a)!!
                    .advanceWidth,
            )
            assertSaved(session.resolveConflict(keepMine = true))
            assertEquals(700, store.widthOf(session, "A"))
        }

    @Test
    fun picturesSurviveARewriteAndASaveThatWasUnderWay() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            val pin = { id: String ->
                ScrapbookPin(id, ScrapbookPinKind.PHOTO, id, captionSource = "test", imagePath = "scrapbook/$id.png")
            }
            assertIs<EditResult.Applied>(session.update(MetaChange.AddPin(pin("one"), byteArrayOf(1), "png")))
            val gate = CompletableDeferred<Unit>()
            store.gate = gate
            advanceTimeBy(1_600)
            assertEquals(SaveStatus.Saving, session.saveStatus.value)
            assertIs<EditResult.Applied>(session.update(MetaChange.AddPin(pin("two"), byteArrayOf(2), "png")))
            store.gate = null
            gate.complete(Unit)
            assertSaved(session.flush())
            session.rewriteAll()
            val pictures = store.list().filter { it.startsWith("scrapbook/") && it != ScrapbookManifest.PATH }
            assertEquals(2, pictures.size, "$pictures")
        }

    @Test
    fun aProjectThatAnotherWindowHasOpenIsNotDeleted() =
        runTest {
            val storage = OneFaultyStorage()
            storage.keeps = true
            val workspace = ProjectWorkspace(storage, InMemoryAppConfigStore()) { Fixtures.env(backgroundScope) }
            val spec = NewProjectSpec("Mine", Fixtures.manifest().brief, listOf("Latn"), listOf(NewMaster(ufo = Fixtures.ufoProject())))
            assertIs<CreateResult.Created>(workspace.create(ProjectLocation.InMemory("root"), spec))
            assertTrue(workspace.closeCurrent())
            val location =
                workspace.recents.value
                    .single()
                    .location
            val elsewhere =
                checkNotNull(
                    storage.stores.values
                        .single()
                        .acquireWriteLease(),
                )
            assertEquals(ProjectWorkspace.Deletion.OPEN_ELSEWHERE, workspace.delete(location))
            assertEquals(1, storage.stores.size)
            assertEquals(1, workspace.recents.value.size)
            elsewhere.release()
            assertEquals(ProjectWorkspace.Deletion.DONE, workspace.delete(location))
            assertTrue(storage.stores.isEmpty())
        }

    @Test
    fun aProjectTheAppKeepsItselfIsDeletedForGood() =
        runTest {
            val storage = OneFaultyStorage()
            val workspace = ProjectWorkspace(storage, InMemoryAppConfigStore()) { Fixtures.env(backgroundScope) }
            val spec = NewProjectSpec("Mine", Fixtures.manifest().brief, listOf("Latn"), listOf(NewMaster(ufo = Fixtures.ufoProject())))
            val session = (workspace.create(ProjectLocation.InMemory("root"), spec) as CreateResult.Created).session
            val location =
                workspace.recents.value
                    .single()
                    .location
            val own = "a folder of the person's own is only taken off the list"
            assertEquals(ProjectWorkspace.Deletion.FAILED, workspace.delete(location), own)
            storage.keeps = true
            session.execute(SetAdvance(a, 600))
            assertEquals(ProjectWorkspace.Deletion.DONE, workspace.delete(location))
            assertNull(workspace.current.value)
            assertEquals(emptyList(), workspace.recents.value)
            assertEquals(emptyList(), storage.stores.keys.toList())
        }

    @Test
    fun leavingAProjectThatCannotBeSavedIsAskedAboutFirst() =
        runTest {
            val storage = OneFaultyStorage()
            val workspace = ProjectWorkspace(storage, InMemoryAppConfigStore()) { Fixtures.env(backgroundScope) }
            val spec = NewProjectSpec("First", Fixtures.manifest().brief, listOf("Latn"), listOf(NewMaster(ufo = Fixtures.ufoProject())))
            val parent = ProjectLocation.InMemory("root")
            val first = (workspace.create(parent, spec) as CreateResult.Created).session
            storage.stores.getValue("First").failsOn = { true }
            first.execute(SetAdvance(a, 600))

            // Nobody to ask: the project stays open.
            assertEquals(CreateResult.StillUnsaved("First"), workspace.create(parent, spec.copy(name = "Second")))
            assertFalse(workspace.closeCurrent())
            assertEquals(first, workspace.current.value)

            // Asked, and the answer is to stay.
            val asked = mutableListOf<String>()
            var leave = false
            workspace.mayLeaveUnsaved = {
                asked += it.state.value.meta.manifest.name
                leave
            }
            assertIs<CreateResult.StillUnsaved>(workspace.create(parent, spec.copy(name = "Second")))
            assertEquals(first, workspace.current.value)
            assertEquals(listOf("First"), asked)

            leave = true
            assertTrue(workspace.closeCurrent())
            assertNull(workspace.current.value)

            // With everything saved nobody is asked.
            val third = (workspace.create(parent, spec.copy(name = "Third")) as CreateResult.Created).session
            third.execute(SetAdvance(a, 620))
            assertTrue(workspace.closeCurrent())
            assertEquals(2, asked.size)
        }

    /** One [FaultyStore] for every project, by its name. */
    private class OneFaultyStorage : StorageProvider {
        val stores = mutableMapOf<String, FaultyStore>()
        var keeps = false

        override fun keepsItself(location: ProjectLocation) = keeps

        override suspend fun remove(location: ProjectLocation): Boolean =
            stores.remove((location as ProjectLocation.InMemory).name.substringAfterLast('/')) != null

        override suspend fun storeFor(location: ProjectLocation): StoreLookup =
            stores[(location as ProjectLocation.InMemory).name.substringAfterLast('/')]?.let { StoreLookup.Available(it) }
                ?: StoreLookup.Missing

        override suspend fun createChild(
            parent: ProjectLocation,
            name: String,
        ): ProjectLocation {
            stores.getOrPut(name) { FaultyStore(InMemoryProjectStore(name)) }
            return ProjectLocation.InMemory(name)
        }
    }

    private suspend fun FaultyStore.empty() {
        for (path in inner.list()) inner.delete(path)
    }

    @Test
    fun aProjectWhoseFolderIsGoneIsNotSavedAsTheFewFilesThatChanged() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            assertSaved(session.flush())
            val whole = store.inner.list().toSet()
            store.empty()
            session.execute(SetAdvance(a, 700))
            assertTrue(assertIs<SaveStatus.Conflict>(session.flush()).gone)
            assertEquals(emptyList(), store.inner.list(), "nothing is written where the project no longer is")
            assertTrue(session.hasUnsavedWork)

            assertSaved(session.resolveConflict(keepMine = true))
            assertEquals(whole, store.inner.list().toSet(), "written there again, it is the whole project")
            assertEquals(700, store.widthOf(session, "A"))
            session.close()
            assertIs<OpenResult.Opened>(ProjectSession.open(store, Fixtures.env(backgroundScope)))
        }

    @Test
    fun aFolderThatIsBackIsSavedToAgain() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            assertSaved(session.flush())
            val kept = store.inner.list().associateWith { store.inner.read(it)!! }
            store.empty()
            session.execute(SetAdvance(a, 700))
            assertTrue(assertIs<SaveStatus.Conflict>(session.flush()).gone)
            for ((path, bytes) in kept) store.inner.writeAtomic(path, bytes)
            assertSaved(session.flush())
            assertEquals(700, store.widthOf(session, "A"))
        }

    @Test
    fun keepingMineLeavesNoMixtureOfTwoVersions() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            session.execute(SetAdvance(b, 600))
            assertSaved(session.flush())
            val older = { bytes: ByteArray -> bytes.decodeToString().replace("600", "555").encodeToByteArray() }
            val paths = listOf("A_", "B_").map { "${session.ufoPath()}/glyphs/$it.glif" }
            for (path in paths) store.inner.writeAtomic(path, older(store.read(path)!!))
            session.execute(SetAdvance(a, 700))
            assertEquals(paths, assertIs<SaveStatus.Conflict>(session.flush()).paths, "both files that went back are named")
            assertSaved(session.resolveConflict(keepMine = true))
            assertEquals(700, store.widthOf(session, "A"))
            assertEquals(600, store.widthOf(session, "B"), "the letter that was not touched here is mine as well")
        }

    @Test
    fun aNoteIsThereTheNextTimeAndNoPartOfTheFont() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope), store)
            assertNull(session.note("features.fea"))
            session.keepNote("features.fea", "feature liga {")
            assertEquals("feature liga {", session.note("features.fea"))
            assertFalse(session.hasUnsavedWork, "a note never holds a project open")
            advanceTimeBy(2_000)
            runCurrent()
            session.close()
            val again = assertIs<OpenResult.Opened>(ProjectSession.open(store, Fixtures.env(backgroundScope))).session
            assertEquals("feature liga {", again.note("features.fea"))
            assertTrue(again.buildSnapshot(includeBuild = false).listFiles().none { "features.fea" in it && "notes" in it })
            again.keepNote("features.fea", null)
            again.close()
            assertTrue(store.inner.list().none { it.startsWith("build/notes/") })
        }

    @Test
    fun aNoteDoesNotMakeAFolderThatIsGoneAgain() =
        runTest {
            val store = FaultyStore()
            val session = session(Fixtures.env(backgroundScope, autosave = AutosavePolicy(enabled = false)), store)
            session.execute(SetAdvance(a, 600))
            assertSaved(session.flush())
            store.empty()
            session.keepNote("features.fea", "text")
            session.flush()
            assertEquals(emptyList(), store.inner.list())
        }
}
