// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What was saved while the app was called Typewright opens, and is saved under the names of today. */
class FormerNameTest {
    private val spec =
        NewProjectSpec(
            name = "Fixture Project",
            brief = Fixtures.manifest().brief,
            scripts = listOf("Latn"),
            masters = listOf(NewMaster(id = "regular", styleName = "Regular", ufo = Fixtures.ufoProject())),
        )

    /** The files of a new project, as they stood before the app changed its name. */
    private suspend fun formerFiles(env: SessionEnvironment): Map<String, ByteArray> {
        val store = InMemoryProjectStore("Fixture Project")
        assertIs<CreateResult.Created>(ProjectSession.create(store, spec, env)).session.close()
        return store.list().associate { path ->
            val bytes = store.read(path)!!
            if (path != "candlepunch.json") {
                path to bytes
            } else {
                "typewright.json" to bytes.decodeToString().replace("candlepunch-project", "typewright-project").encodeToByteArray()
            }
        }
    }

    @Test
    fun aProjectOfTheFormerNameOpensAndItsRecordTakesTheNewNameWhenSaved() =
        runTest {
            val env = Fixtures.env(backgroundScope)
            val store = InMemoryProjectStore("Fixture Project")
            for ((path, bytes) in formerFiles(env)) store.writeAtomic(path, bytes)

            val session = assertIs<OpenResult.Opened>(ProjectSession.open(store, env)).session
            assertEquals("Fixture Project", session.state.value.meta.manifest.name)
            assertNotNull(store.read("typewright.json"), "opening a project changes nothing")

            val ref = GlyphRef("regular", "A")
            session.execute(SetAdvance(ref, 640))
            assertTrue(session.flush() is SaveStatus.TabOnly)
            assertNull(store.read("typewright.json"))
            assertTrue(store.read("candlepunch.json")!!.decodeToString().contains("\"candlepunch-project\""))
            session.close()

            val again = assertIs<OpenResult.Opened>(ProjectSession.open(store, env)).session
            assertEquals(
                640,
                again.state.value.font
                    .glyph(ref)!!
                    .advanceWidth,
            )
        }

    @Test
    fun aZippedProjectFolderOfTheFormerNameIsTakenOutOfItsFolder() =
        runTest {
            val store = InMemoryProjectStore("Fixture Project")
            for ((path, bytes) in formerFiles(Fixtures.env(backgroundScope))) if (".ufo/" !in path) store.writeAtomic(path, bytes)
            val zip = ProjectZip.write(store.snapshot(), "Fixture Project", deflate = null)
            assertTrue("typewright.json" in ProjectZip.read(zip) { it })
        }

    @Test
    fun recentProjectsAndLessonsOfTheFormerNameRead() {
        val recents = RecentProjectsCodec.encode(RecentProjectsFile(emptyList(), null))
        assertEquals(emptyList(), RecentProjectsCodec.decode(recents.replace("candlepunch-", "typewright-")).projects)
        val lessons = WorkbookLessonsCodec.encode(WorkbookLessons("latin", emptyList()))
        assertEquals("latin", WorkbookLessonsCodec.decode(lessons.replace("candlepunch-", "typewright-")).workbook)
    }

    @Test
    fun anUnfinishedSaveOfTheFormerRecordIsStillTheAppsOwn() {
        assertTrue(ProjectLayout.isFormatPath("typewright.json"))
        assertTrue(ProjectLayout.isFormatPath("candlepunch.json"))
    }
}
