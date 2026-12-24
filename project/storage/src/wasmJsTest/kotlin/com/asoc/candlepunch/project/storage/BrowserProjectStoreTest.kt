// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.storage

import com.asoc.candlepunch.project.Durability
import com.asoc.candlepunch.project.ProjectStore
import com.asoc.candlepunch.project.StoreLookup
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** [BrowserProjectStore] against the test browser's real IndexedDB. Every test uses a project name of its own. */
class BrowserProjectStoreTest {
    private val projects = BrowserProjects()

    private suspend fun open(name: String): ProjectStore =
        assertIs<StoreLookup.Available>(projects.storeFor(projects.createChild(BROWSER_PROJECTS, name))).store

    private fun freshName(): String = "test-${Random.nextInt(Int.MAX_VALUE)}"

    @Test
    fun aProjectIsStillThereWhenItIsOpenedAgain() =
        runTest {
            val name = freshName()
            val bytes = ByteArray(70_000) { (it * 7).toByte() }
            open(name).apply {
                assertEquals(emptyList(), list())
                assertEquals(Durability.PERSISTENT, durability)
                writeAtomic("candlepunch.json", "{}\n".encodeToByteArray())
                writeAtomic("A.ufo/glyphs/é.glif", bytes)
                writeAtomic("gone.txt", byteArrayOf(1))
                writeAtomic("empty.txt", ByteArray(0))
                delete("gone.txt")
            }
            // A new store reads from the browser and not from the first one's memory, as a new tab does.
            open(name).apply {
                assertEquals(listOf("A.ufo/glyphs/é.glif", "empty.txt", "candlepunch.json"), list())
                assertContentEquals(bytes, read("A.ufo/glyphs/é.glif"))
                assertContentEquals(ByteArray(0), read("empty.txt"))
                assertNull(read("gone.txt"))
            }
        }

    @Test
    fun projectsDoNotSeeEachOther() =
        runTest {
            val name = freshName()
            open(name).writeAtomic("a", byteArrayOf(1))
            assertEquals(emptyList(), open("$name 2").list())
            assertEquals(emptyList(), open(name.dropLast(1)).list())
        }

    @Test
    fun aSecondWriterIsRefusedUntilTheFirstLetsGo() =
        runTest {
            val name = freshName()
            val first = assertNotNull(open(name).acquireWriteLease())
            assertNull(open(name).acquireWriteLease())
            first.release()
            assertNotNull(open(name).acquireWriteLease()).release()
        }

    @Test
    fun aZipBecomesAProjectWithANameOfItsOwn() =
        runTest {
            val name = freshName()
            val files = mapOf("candlepunch.json" to "{}".encodeToByteArray(), "x/y" to byteArrayOf(0, -1))
            val one = projects.add(name, files)
            val two = projects.add(name, files)
            assertNotEquals(one, two)
            val store = assertIs<StoreLookup.Available>(projects.storeFor(two)).store
            assertEquals("$name 2", store.displayName)
            assertContentEquals(byteArrayOf(0, -1), store.read("x/y"))
            assertEquals(true, projects.remove(two))
            assertEquals(emptyList(), assertIs<StoreLookup.Available>(projects.storeFor(two)).store.list())
            assertEquals(2, assertIs<StoreLookup.Available>(projects.storeFor(one)).store.list().size)
        }
}
