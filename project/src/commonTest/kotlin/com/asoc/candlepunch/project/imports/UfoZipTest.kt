// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.imports

import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.project.Fixtures
import com.asoc.candlepunch.project.InMemoryProjectFiles
import com.asoc.candlepunch.project.ProjectZip
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UfoZipTest {
    private val ufo = writeUfoProject(Fixtures.ufoProject()).mapValues { (_, text) -> text.encodeToByteArray() }

    private suspend fun zip(files: Map<String, ByteArray>): ByteArray = ProjectZip.write(InMemoryProjectFiles("Fixture", files), "", null)

    private suspend fun read(files: Map<String, ByteArray>) = readUfoZip("Fixture.zip", zip(files)) { it }

    @Test
    fun aZippedUfoFolderIsReadWithTheLicenceBesideIt() =
        runTest {
            val files = ufo.mapKeys { "sources/Fixture-Regular.ufo/${it.key}" } + ("sources/OFL.txt" to "licence".encodeToByteArray())
            val folder = assertIs<UfoFolderRead.Read>(read(files)).folder
            assertEquals("Fixture-Regular.ufo", folder.name)
            assertEquals(ufo.keys, folder.files.keys)
            assertEquals(listOf("licence"), folder.licenceFiles)
            val ready = assertIs<ImportReview.Ready>(folder.review())
            assertNull(ready.candidate.ufoFolder, "it lies in no folder, so it is brought into a project of its own")
            assertEquals(3, ready.candidate.ufo.glyphs.size)
        }

    @Test
    fun aUfozWithItsFilesAtTheTopIsReadToo() = runTest { assertEquals("Fixture.ufo", assertIs<UfoFolderRead.Read>(read(ufo)).folder.name) }

    @Test
    fun aZipWithNoUfoAndAFileThatIsNoZipSayWhatIsWrong() =
        runTest {
            val none = assertIs<UfoFolderRead.Failed>(read(mapOf("a.txt" to byteArrayOf(1))))
            assertTrue("no UFO" in none.message, none.message)
            val notAZip = assertIs<UfoFolderRead.Failed>(readUfoZip("x.zip", byteArrayOf(1, 2, 3)) { it })
            assertTrue("couldn't be read" in notAZip.message, notAZip.message)
        }
}
