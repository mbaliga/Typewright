// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.imports

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.ufo.readUfoProject
import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.project.ApprovalOrigin
import com.asoc.candlepunch.project.BriefSource
import com.asoc.candlepunch.project.EditResult
import com.asoc.candlepunch.project.Fixtures
import com.asoc.candlepunch.project.GlyphRef
import com.asoc.candlepunch.project.InMemoryAppConfigStore
import com.asoc.candlepunch.project.InMemoryProjectFiles
import com.asoc.candlepunch.project.InMemoryProjectStore
import com.asoc.candlepunch.project.LockState
import com.asoc.candlepunch.project.MovePoints
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.PointRef
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.ProjectZip
import com.asoc.candlepunch.project.SaveStatus
import com.asoc.candlepunch.project.SetAdvance
import com.asoc.candlepunch.project.StorageProvider
import com.asoc.candlepunch.project.StoreLookup
import com.asoc.candlepunch.project.Unlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Storage that hands back the same store for the same (parent, name), as a real folder does, so a name clash is real. */
private class SharedNameStorage : StorageProvider {
    val stores = mutableMapOf<ProjectLocation, InMemoryProjectStore>()
    var failCreateChild: Boolean = false

    override suspend fun storeFor(location: ProjectLocation): StoreLookup {
        val store = stores[location] ?: return StoreLookup.Missing
        return StoreLookup.Available(store)
    }

    override suspend fun createChild(
        parent: ProjectLocation,
        name: String,
    ): ProjectLocation {
        check(!failCreateChild) { "the disk is full" }
        val parentName = (parent as? ProjectLocation.InMemory)?.name ?: "root"
        val store = stores.values.firstOrNull { it.displayName == "$parentName/$name" } ?: InMemoryProjectStore("$parentName/$name")
        stores[store.location] = store
        return store.location
    }
}

class ProjectImporterTest {
    private val root = ProjectLocation.InMemory("root")

    private fun workspace(
        scope: CoroutineScope,
        storage: StorageProvider,
    ) = ProjectWorkspace(storage, InMemoryAppConfigStore()) { Fixtures.env(scope) }

    private fun candidate(
        info: UfoFontInfo =
            UfoFontInfo(
                familyName = "Fixture",
                styleName = "Regular",
                unitsPerEm = 1000,
                copyright = "Copyright 2020 The Fixture Authors",
                openTypeNameLicense = "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
            ),
        ufoFolder: String? = null,
    ): ImportCandidate {
        val ufo =
            Fixtures.ufoProject(listOf("A", "B", "n")).let { project ->
                project.copy(fontInfo = info, glyphs = project.glyphs.map { it.copy(unicodes = listOf(it.name.first().code)) })
            }
        val audit = auditLicence("Fixture.ttf", info, AuditSource.FONT_FILE)
        return ImportCandidate("Fixture.ttf", ufo, audit, reportFor(ImportFormat.FONT_FILE, ufo, emptyList()), ufoFolder)
    }

    @Test
    fun anImportMakesAnOpenProjectWhoseGlyphsAreAllApprovedAndLockedAsImported() =
        runTest {
            val ws = workspace(backgroundScope, SharedNameStorage())
            val outcome = ProjectImporter(ws).create(candidate(), root, "Fixture")
            assertIs<ImportOutcome.Imported>(outcome)
            val session = outcome.session
            assertEquals(session, ws.current.value)
            val state = session.state.value
            assertEquals("Fixture", state.meta.manifest.name)
            assertEquals(BriefSource.FONT, state.meta.manifest.brief.source)
            assertNull(state.meta.manifest.brief.styleClass.declared, "an import does not guess a style class")
            assertEquals(listOf("Latn"), state.meta.manifest.scripts)
            assertEquals(3, state.font.locks.size)
            for ((ref, lock) in state.font.locks) {
                assertEquals(LockState.LOCKED, lock.state, ref.glyph)
                assertEquals(ApprovalOrigin.IMPORT, lock.origin, ref.glyph)
            }
            assertEquals(false, session.history.value.canUndo, "importing is not an edit")
        }

    @Test
    fun lockedImportedGlyphsRefuseEditsUntilUnlocked() =
        runTest {
            val ws = workspace(backgroundScope, SharedNameStorage())
            val session = (ProjectImporter(ws).create(candidate(), root, "Fixture") as ImportOutcome.Imported).session
            val ref = GlyphRef("regular", "A")
            val refused = session.execute(MovePoints(ref, setOf(PointRef(0, 0)), 5, 0))
            assertIs<com.asoc.candlepunch.project.EditResult.Refused>(refused)
            assertIs<com.asoc.candlepunch.project.Refusal.Locked>(refused.refusal)
        }

    @Test
    fun theCurrentProjectIsClosedBeforeTheNewOneIsMadeAndItsLeaseIsReleased() =
        runTest {
            val storage = SharedNameStorage()
            val ws = workspace(backgroundScope, storage)
            val importer = ProjectImporter(ws)
            val first = (importer.create(candidate(), root, "First") as ImportOutcome.Imported).session
            val firstStore = first.store
            val second = (importer.create(candidate(), root, "Second") as ImportOutcome.Imported).session
            assertEquals(second, ws.current.value)
            assertFailsWith<IllegalStateException>("the first session is closed") { first.undo() }
            val lease = firstStore.acquireWriteLease()
            assertNotNull(lease, "the first project's write lease was released, so it can be opened again")
            lease.release()
        }

    @Test
    fun aNameClashTriesTheNextFreeName() =
        runTest {
            val storage = SharedNameStorage()
            val ws = workspace(backgroundScope, storage)
            val importer = ProjectImporter(ws)
            val one = (importer.create(candidate(), root, "Fixture") as ImportOutcome.Imported).session
            val two = (importer.create(candidate(), root, "Fixture") as ImportOutcome.Imported).session
            val three = (importer.create(candidate(), root, "Fixture") as ImportOutcome.Imported).session
            assertEquals(listOf("Fixture", "Fixture 2", "Fixture 3"), listOf(one, two, three).map { it.state.value.meta.manifest.name })
            assertEquals(3, storage.stores.size)
        }

    @Test
    fun aFailedImportPutsThePreviousProjectBack() =
        runTest {
            val storage = SharedNameStorage()
            val ws = workspace(backgroundScope, storage)
            val importer = ProjectImporter(ws)
            val first = (importer.create(candidate(), root, "First") as ImportOutcome.Imported).session
            storage.failCreateChild = true
            val outcome = importer.create(candidate(), root, "Second")
            assertIs<ImportOutcome.Failed>(outcome)
            assertTrue(outcome.restoredPrevious)
            assertTrue("disk is full" in outcome.message, outcome.message)
            val now = ws.current.value
            assertNotNull(now, "the person still has a project open")
            assertEquals("First", now.state.value.meta.manifest.name)
            assertEquals(first.store.location, now.store.location)
        }

    @Test
    fun aFailedImportWithNothingOpenLeavesNothingOpen() =
        runTest {
            val storage = SharedNameStorage().also { it.failCreateChild = true }
            val ws = workspace(backgroundScope, storage)
            val outcome = ProjectImporter(ws).create(candidate(), root, "Fixture")
            assertIs<ImportOutcome.Failed>(outcome)
            assertEquals(false, outcome.restoredPrevious)
            assertNull(ws.current.value)
        }

    @Test
    fun aFontThatReservesANameCannotBeImportedWithoutANewOne() =
        runTest {
            val info =
                UfoFontInfo(
                    familyName = "Josefin Sans",
                    styleName = "Regular",
                    unitsPerEm = 1000,
                    copyright = "Copyright 2010 The Josefin Sans Project Authors, with Reserved Font Name \"Josefin Sans\".",
                    openTypeNameLicense = "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
                    postscriptFontName = "JosefinSans-Regular",
                )
            val ws = workspace(backgroundScope, SharedNameStorage())
            val importer = ProjectImporter(ws)
            val refused = importer.create(candidate(info), root, "Josefin Sans")
            assertIs<ImportOutcome.Failed>(refused)
            assertTrue("new family name is required" in refused.message, refused.message)

            val renamed = importer.create(candidate(info), root, "Lumen Script", newFamily = "Lumen Script")
            assertIs<ImportOutcome.Imported>(renamed)
            val font =
                renamed.session.state.value.font.masters
                    .single()
                    .ufo.fontInfo
            assertEquals("Lumen Script", font.familyName)
            assertEquals("LumenScript-Regular", font.postscriptFontName)
            assertEquals(emptyList(), nameTableKeysMentioning(font, listOf("Josefin Sans")))
            assertEquals(false, renamed.session.history.value.canUndo, "the project starts renamed; renaming is not an undo step")
            assertTrue("Reserved Font Name" in font.copyright.orEmpty(), "the copyright line is kept as it was")
        }

    @Test
    fun theDeclaredStyleClassIsRecordedOnlyWhenGiven() =
        runTest {
            val ws = workspace(backgroundScope, SharedNameStorage())
            val session =
                (
                    ProjectImporter(
                        ws,
                    ).create(candidate(), root, "Fixture", declaredStyleClass = "sans-geometric") as ImportOutcome.Imported
                ).session
            assertEquals(
                "sans-geometric",
                session.state.value.meta.manifest.brief.styleClass.declared,
            )
        }

    // ---- Adoption --------------------------------------------------------------------------------

    private fun ufoStore(
        parent: String,
        ufo: UfoProject,
        folder: String = "Fixture-Regular.ufo",
        extra: Map<String, String> = emptyMap(),
    ): InMemoryProjectStore {
        val files = mutableMapOf<String, ByteArray>()
        for ((path, text) in writeUfoProject(ufo)) files["$folder/$path"] = text.encodeToByteArray()
        for ((path, text) in extra) files[path] = text.encodeToByteArray()
        return InMemoryProjectStore(parent, files)
    }

    @Test
    fun adoptingAUfoWritesOnlyTheProjectFilesAndNeverTouchesTheUfo() =
        runTest {
            val storage = SharedNameStorage()
            val ufo = Fixtures.ufoProject(listOf("A", "B", "n"))
            val store =
                ufoStore(
                    "fonts",
                    ufo,
                    extra =
                        mapOf(
                            "README.md" to "# my fonts\n",
                            "Other-Bold.ufo/metainfo.plist" to "<plist/>",
                            "OFL.txt" to "licence text",
                        ),
                )
            storage.stores[store.location] = store
            val before = store.list().associateWith { store.read(it)!!.decodeToString() }

            val ws = workspace(backgroundScope, storage)
            val info = ufo.fontInfo
            val audit = auditLicence("Fixture-Regular.ufo", info, AuditSource.UFO)
            val candidate =
                ImportCandidate(
                    "Fixture-Regular.ufo",
                    readUfoProject(
                        before.filterKeys { it.startsWith("Fixture-Regular.ufo/") }.mapKeys { it.key.removePrefix("Fixture-Regular.ufo/") },
                    ),
                    audit,
                    reportFor(ImportFormat.UFO, ufo, emptyList()),
                    ufoFolder = "Fixture-Regular.ufo",
                )
            val outcome = ProjectImporter(ws).adopt(candidate, store.location, "Fixture fonts")
            assertIs<ImportOutcome.Imported>(outcome)

            val after = store.list()
            for ((path, text) in before) assertEquals(text, store.read(path)!!.decodeToString(), "$path is unchanged")
            val added = after.filterNot { it in before }
            assertTrue("candlepunch.json" in added)
            assertTrue(added.any { it.startsWith("locks/regular/") }, added.toString())
            assertTrue(
                added.none { it.startsWith("Fixture-Regular.ufo/") || it.startsWith("Other-Bold.ufo/") },
                "no UFO file is written: $added",
            )
            assertEquals("# my fonts\n", store.read("README.md")!!.decodeToString())

            val session = outcome.session
            assertEquals("Fixture fonts", session.state.value.meta.manifest.name)
            assertEquals(3, session.state.value.font.locks.size)
            assertTrue(
                session.state.value.font.locks.values
                    .all { it.state == LockState.LOCKED && it.origin == ApprovalOrigin.IMPORT },
            )
            assertEquals(
                "Fixture-Regular.ufo",
                session.state.value.font.masters
                    .single()
                    .path,
            )
            assertTrue(session.openReport.externalEdits.isEmpty(), "adoption must not read as an external edit")
        }

    @Test
    fun aUfoOutOfAZipBecomesAProjectWithEveryFileItHad() =
        runTest {
            val ufo = Fixtures.ufoProject(listOf("A", "B", "n"))
            val noted =
                writeUfoProject(ufo).mapValues { (path, text) ->
                    if (path == "glyphs/A_.glif") text.replace("</glyph>", "  <note>widen the bar</note>\n</glyph>") else text
                }
            val files =
                noted.mapValues { it.value.encodeToByteArray() } +
                    mapOf(
                        "layercontents.plist" to
                            (
                                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<plist version=\"1.0\"><array>" +
                                    "<array><string>public.default</string><string>glyphs</string></array>" +
                                    "<array><string>sketches</string><string>glyphs.sketches</string></array></array></plist>\n"
                            ).encodeToByteArray(),
                        "glyphs.sketches/contents.plist" to "<plist version=\"1.0\"><dict/></plist>".encodeToByteArray(),
                        "images/photo.png" to byteArrayOf(-119, 80, 78, 71),
                    )
            val zip = ProjectZip.write(InMemoryProjectFiles("Zip", files.mapKeys { "Fixture-Regular.ufo/${it.key}" }), "", null)
            val read = assertIs<UfoFolderRead.Read>(readUfoZip("Fixture.zip", zip) { it }).folder
            val candidate = assertIs<ImportReview.Ready>(read.review()).candidate
            val ws = workspace(backgroundScope, SharedNameStorage())
            val importer = ProjectImporter(ws)
            val session = assertIs<ImportOutcome.Imported>(importer.create(candidate, ProjectLocation.InMemory("fonts"), "Fixture")).session
            for ((path, bytes) in files) assertContentEquals(bytes, session.store.read("Fixture-Regular.ufo/$path"), path)
            assertEquals(
                LockState.LOCKED,
                session.lockOf(GlyphRef(checkNotNull(session.openMaster.value), "A"))?.state,
                "what came in is approved, as from a folder",
            )

            val b = GlyphRef(checkNotNull(session.openMaster.value), "B")
            session.execute(Unlock(b))
            assertIs<EditResult.Applied>(session.execute(SetAdvance(b, 733)))
            session.flush()
            for ((path, bytes) in files - "glyphs/B_.glif") {
                assertContentEquals(bytes, session.store.read("Fixture-Regular.ufo/$path"), "$path after an edit of another letter")
            }
        }

    @Test
    fun aSaveLeavesTheOtherLayersPicturesAndDataOfAnAdoptedUfoAsTheyWere() =
        runTest {
            val folder = "Fixture-Regular.ufo"
            val theirs =
                mapOf(
                    "$folder/layercontents.plist" to
                        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<plist version=\"1.0\"><array>" +
                        "<array><string>foreground</string><string>glyphs</string></array>" +
                        "<array><string>sketches</string><string>glyphs.sketches</string></array></array></plist>\n",
                    "$folder/glyphs/layerinfo.plist" to "<plist version=\"1.0\"><dict/></plist>",
                    "$folder/glyphs.sketches/contents.plist" to
                        "<plist version=\"1.0\"><dict><key>A</key><string>A_.glif</string></dict></plist>",
                    "$folder/glyphs.sketches/A_.glif" to "<glyph name=\"A\" format=\"2\"><outline/></glyph>",
                    "$folder/images/a photo.png" to "not really a picture",
                    "$folder/data/com.example.tool/settings.json" to "{}",
                )
            val storage = SharedNameStorage()
            val ufo = Fixtures.ufoProject(listOf("A", "B", "n"))
            val store = ufoStore("fonts", ufo, extra = theirs)
            storage.stores[store.location] = store
            val ws = workspace(backgroundScope, storage)

            suspend fun checkTheirs(after: String) {
                for ((path, text) in theirs) assertEquals(text, store.read(path)?.decodeToString(), "$path after $after")
            }
            val session = assertIs<ImportOutcome.Imported>(ProjectImporter(ws).adopt(candidateFor(ufo), store.location, "Fixture")).session

            suspend fun widen(
                session: ProjectSession,
                width: Int,
            ) {
                val b =
                    GlyphRef(
                        session.state.value.font.masters
                            .single()
                            .id,
                        "B",
                    )
                if (session.lockOf(b)?.state == LockState.LOCKED) session.execute(Unlock(b))
                assertIs<EditResult.Applied>(session.execute(SetAdvance(b, width)))
                assertIs<SaveStatus.TabOnly>(session.flush(), "saved, in a store that lives in memory")
            }
            widen(session, 700)
            checkTheirs("an edit")
            assertIs<SaveStatus.TabOnly>(session.rewriteAll())
            checkTheirs("writing every file again")

            val copy = session.buildSnapshot(includeBuild = false, withKeptFiles = true)
            for ((path, text) in theirs) assertEquals(text, copy.readBytes(path).decodeToString(), "$path in a copy of the project")
            val build = session.buildSnapshot(includeBuild = false)
            assertTrue(build.listFiles().none { it in theirs && !it.endsWith("layercontents.plist") }, "a build takes only the letters")
            assertTrue("sketches" !in build.readBytes("$folder/layercontents.plist").decodeToString())

            ws.closeCurrent()
            val again = assertIs<OpenResult.Opened>(ws.open(store.location)).session
            widen(again, 730)
            checkTheirs("opening the project again and another edit")
        }

    @Test
    fun aFolderThatAlreadyHoldsAProjectIsNotAdoptedAgain() =
        runTest {
            val storage = SharedNameStorage()
            val ws = workspace(backgroundScope, storage)
            val ufo = Fixtures.ufoProject()
            val store = ufoStore("fonts", ufo, extra = mapOf("candlepunch.json" to "{}"))
            storage.stores[store.location] = store
            val candidate = candidateFor(ufo)
            val outcome = ProjectImporter(ws).adopt(candidate, store.location, "x")
            assertIs<ImportOutcome.Failed>(outcome)
            assertTrue("already holds a Candlepunch project" in outcome.message, outcome.message)
        }

    @Test
    fun aMissingFolderFailsWithoutThrowing() =
        runTest {
            val ws = workspace(backgroundScope, SharedNameStorage())
            val outcome = ProjectImporter(ws).adopt(candidateFor(Fixtures.ufoProject()), ProjectLocation.InMemory("nowhere"), "x")
            assertIs<ImportOutcome.Failed>(outcome)
        }

    @Test
    fun adoptingARepeatedlyOpenedFolderReopensThroughTheNormalOpenPath() =
        runTest {
            val storage = SharedNameStorage()
            val ws = workspace(backgroundScope, storage)
            val ufo = Fixtures.ufoProject()
            val store = ufoStore("fonts", ufo)
            storage.stores[store.location] = store
            val adopted = (ProjectImporter(ws).adopt(candidateFor(ufo), store.location, "Fixture") as ImportOutcome.Imported).session
            ws.closeCurrent()
            val reopened = ws.open(store.location)
            assertIs<OpenResult.Opened>(reopened)
            assertEquals(adopted.state.value.font.locks.keys, reopened.session.state.value.font.locks.keys)
        }

    // ---- A UFO that reserves a font name --------------------------------------------------------------

    private val reservedInfo =
        UfoFontInfo(
            familyName = "Foo",
            styleName = "Regular",
            unitsPerEm = 1000,
            copyright = "Copyright 2012 The Foo Project Authors, with Reserved Font Name \"Foo\".",
            openTypeNameLicense = "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
            postscriptFontName = "Foo-Regular",
            other =
                listOf(
                    "openTypeNameCompatibleFullName" to PlistValue.PString("Foo Regular"),
                    "openTypeNameRecords" to
                        PlistValue.PArray(
                            listOf(
                                PlistValue.PDict(
                                    listOf(
                                        "nameID" to PlistValue.PInteger(4),
                                        "platformID" to PlistValue.PInteger(3),
                                        "encodingID" to PlistValue.PInteger(1),
                                        "languageID" to PlistValue.PInteger(1033),
                                        "string" to PlistValue.PString("Foo Regular"),
                                    ),
                                ),
                            ),
                        ),
                    "openTypeNameUniqueID" to PlistValue.PString("1.000;FOO;Foo-Regular"),
                    "openTypeOS2WeightClass" to PlistValue.PInteger(400),
                    "postscriptFullName" to PlistValue.PString("Foo Regular"),
                    "styleMapFamilyName" to PlistValue.PString("Foo"),
                ),
        )

    private val reservedUfoFolder = "Foo-Regular.ufo"

    /** A folder of fonts holding a UFO that declares a Reserved Font Name in its copyright line, with a note of the person's beside it. */
    private fun reservedNameStore(): InMemoryProjectStore {
        val ufo =
            Fixtures.ufoProject(listOf("A", "B", "n")).let { project ->
                project.copy(fontInfo = reservedInfo, glyphs = project.glyphs.map { it.copy(unicodes = listOf(it.name.first().code)) })
            }
        return ufoStore("fonts", ufo, folder = reservedUfoFolder, extra = mapOf("README.md" to "# my fonts\n"))
    }

    private suspend fun filesOf(store: InMemoryProjectStore): Map<String, String> =
        store.list().associateWith { store.read(it)!!.decodeToString() }

    /** The review a person sees for the UFO in [store]: read exactly as the desktop reader hands it over. */
    private suspend fun reviewOf(store: InMemoryProjectStore): ImportCandidate {
        val prefix = "$reservedUfoFolder/"
        val files = filesOf(store).filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
        val review = reviewUfoFolder(reservedUfoFolder, files, siblings = UfoSiblings("fonts", emptyList()))
        return assertIs<ImportReview.Ready>(review).candidate
    }

    private suspend fun fontInfoOnDisk(store: InMemoryProjectStore): UfoFontInfo {
        val prefix = "$reservedUfoFolder/"
        return readUfoProject(filesOf(store).filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }).fontInfo
    }

    @Test
    fun adoptingAUfoThatReservesANameRenamesItsFontInfoAndNothingElseInTheUfo() =
        runTest {
            val storage = SharedNameStorage()
            val store = reservedNameStore()
            storage.stores[store.location] = store
            val candidate = reviewOf(store)
            assertEquals(ImportVerdict.RENAME, candidate.audit.verdict)
            assertEquals(listOf("Foo"), candidate.audit.reservedFontNames)
            val before = filesOf(store)

            val ws = workspace(backgroundScope, storage)
            val outcome = ProjectImporter(ws).adopt(candidate, store.location, "Bar Redraw", newFamily = "Bar Redraw")
            assertIs<ImportOutcome.Imported>(outcome)

            // The UFO's fontinfo.plist is the one file of the UFO that changed, and every other file in the folder is as it was.
            val after = filesOf(store)
            assertTrue(after.keys.containsAll(before.keys), "nothing was deleted")
            assertEquals(
                listOf("$reservedUfoFolder/fontinfo.plist"),
                before.keys.filter { before[it] != after[it] },
                "only fontinfo.plist differs",
            )

            // The file on disk now carries the new name under every key a compiler would emit.
            val onDisk = fontInfoOnDisk(store)
            assertEquals("Bar Redraw", onDisk.familyName)
            assertEquals("BarRedraw-Regular", onDisk.postscriptFontName)
            assertEquals(emptyList(), nameTableKeysMentioning(onDisk, listOf("Foo")), "no name key still uses the reserved name")
            val otherKeys = onDisk.other.map { it.first }
            for (derived in listOf("styleMapFamilyName", "postscriptFullName", "openTypeNameUniqueID", "openTypeNameCompatibleFullName")) {
                assertTrue(derived !in otherKeys, "$derived was built from the old name, so it is dropped for the compiler to rebuild")
            }
            assertTrue("openTypeOS2WeightClass" in otherKeys, "keys that are not names are carried over")
            assertTrue("Reserved Font Name" in onDisk.copyright.orEmpty(), "the copyright line is kept as it was")

            // The open project holds the same renamed font, begins with an empty history, and reopens to the same thing.
            val session = outcome.session
            val held =
                session.state.value.font.masters
                    .single()
                    .ufo.fontInfo
            assertEquals(onDisk, held)
            assertEquals(false, session.history.value.canUndo, "renaming is how the project starts, not an edit to undo")
            ws.closeCurrent()
            val reopened = assertIs<OpenResult.Opened>(ws.open(store.location))
            assertEquals(
                onDisk,
                reopened.session.state.value.font.masters
                    .single()
                    .ufo.fontInfo,
            )
        }

    @Test
    fun adoptingAUfoThatReservesANameNeedsANewOneAndWritesNothingWithoutIt() =
        runTest {
            val storage = SharedNameStorage()
            val store = reservedNameStore()
            storage.stores[store.location] = store
            val candidate = reviewOf(store)
            val before = filesOf(store)
            val ws = workspace(backgroundScope, storage)

            val outcome = ProjectImporter(ws).adopt(candidate, store.location, "Foo")
            assertIs<ImportOutcome.Failed>(outcome)
            assertTrue("new family name is required" in outcome.message, outcome.message)
            assertEquals(before, filesOf(store), "a refused adoption leaves the folder exactly as it was")
            assertNull(ws.current.value)
        }

    @Test
    fun aNewNameThatStillUsesTheReservedNameIsRefusedBeforeAnythingIsWritten() =
        runTest {
            val storage = SharedNameStorage()
            val store = reservedNameStore()
            storage.stores[store.location] = store
            val candidate = reviewOf(store)
            val before = filesOf(store)
            val ws = workspace(backgroundScope, storage)

            val outcome = ProjectImporter(ws).adopt(candidate, store.location, "Foo Redraw", newFamily = "Foo Redraw")
            assertIs<ImportOutcome.Failed>(outcome)
            assertTrue("reserved name" in outcome.message, outcome.message)
            assertEquals(before, filesOf(store))
            assertNull(ws.current.value)
        }

    @Test
    fun aUfoThatReservesNoNameIsStillAdoptedWithoutTouchingItsFontInfo() =
        runTest {
            val storage = SharedNameStorage()
            val store = ufoStore("fonts", Fixtures.ufoProject(listOf("A", "B", "n")))
            storage.stores[store.location] = store
            val before = filesOf(store)
            val ws = workspace(backgroundScope, storage)
            val outcome = ProjectImporter(ws).adopt(candidateFor(Fixtures.ufoProject(listOf("A", "B", "n"))), store.location, "Fixture")
            assertIs<ImportOutcome.Imported>(outcome)
            for ((path, text) in before) assertEquals(text, filesOf(store)[path], "$path is unchanged")
        }

    @Test
    fun aRenamedCopyOfAUfoLeavesTheOriginalExactlyAsItWas() =
        runTest {
            val storage = SharedNameStorage()
            val store = reservedNameStore()
            storage.stores[store.location] = store
            val candidate = reviewOf(store)
            val before = filesOf(store)
            val ws = workspace(backgroundScope, storage)

            val outcome = ProjectImporter(ws).create(candidate, root, "Bar Redraw", newFamily = "Bar Redraw")
            assertIs<ImportOutcome.Imported>(outcome)
            assertEquals(before, filesOf(store), "the original folder is untouched")
            val copy =
                outcome.session.state.value.font.masters
                    .single()
                    .ufo.fontInfo
            assertEquals("Bar Redraw", copy.familyName)
            assertEquals(emptyList(), nameTableKeysMentioning(copy, listOf("Foo")))
        }

    private fun candidateFor(ufo: UfoProject): ImportCandidate =
        ImportCandidate(
            "Fixture-Regular.ufo",
            readUfoProject(writeUfoProject(ufo)),
            auditLicence("Fixture-Regular.ufo", ufo.fontInfo, AuditSource.UFO),
            reportFor(ImportFormat.UFO, ufo, emptyList()),
            ufoFolder = "Fixture-Regular.ufo",
        )

    @Test
    fun theOwnersFontKeepsItsReservedNameAndTheProjectRemembersWhoseItIs() =
        runTest {
            val storage = SharedNameStorage()
            val store = reservedNameStore()
            storage.stores[store.location] = store
            val prefix = "$reservedUfoFolder/"
            val files = filesOf(store).filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
            val review = reviewUfoFolder(reservedUfoFolder, files, siblings = UfoSiblings("fonts", emptyList()), own = true)
            val candidate = assertIs<ImportReview.Ready>(review).candidate
            val before = fontInfoOnDisk(store)
            val ws = workspace(backgroundScope, storage)

            assertIs<ImportOutcome.Imported>(ProjectImporter(ws).adopt(candidate, store.location, "Mine"))
            assertEquals(before, fontInfoOnDisk(store))
            assertTrue(
                ws.current.value!!
                    .state.value.meta.manifest.brief.own,
            )

            // It is in the project's file, so it holds the next time too.
            ws.closeCurrent()
            val again = assertIs<OpenResult.Opened>(ws.open(store.location)).session
            assertTrue(again.state.value.meta.manifest.brief.isTheirs)
        }

    @Test
    fun aUfoBesideAProjectComesInAsAWholeCopyInAFolderOfItsOwn() =
        runTest {
            val storage = SharedNameStorage()
            val store =
                ufoStore(
                    "fonts",
                    Fixtures.ufoProject(listOf("A", "B", "n")),
                    extra = mapOf("candlepunch.json" to "{ damaged", "Fixture-Regular.ufo/images/sketch.png" to "a picture"),
                )
            storage.stores[store.location] = store
            val before = filesOf(store)
            val prefix = "Fixture-Regular.ufo/"
            val inside = before.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
            val folder =
                UfoFolder(
                    "Fixture-Regular.ufo",
                    "fonts",
                    inside - "images/sketch.png",
                    listOf("images/sketch.png"),
                    emptyList(),
                    emptyList(),
                    besideProject = true,
                    readWhole = { inside.mapValues { it.value.encodeToByteArray() } },
                )
            val candidate = assertIs<ImportReview.Ready>(folder.review()).candidate
            assertEquals(true, candidate.siblings?.holdsProject)
            val ws = workspace(backgroundScope, storage)
            assertIs<ImportOutcome.Failed>(ProjectImporter(ws).adopt(candidate, store.location, "Fixture"))

            val session = assertIs<ImportOutcome.Imported>(ProjectImporter(ws).create(candidate, root, "Fixture")).session
            assertEquals(before, filesOf(store), "where it came from is as it was")
            assertEquals("a picture", session.store.read("Fixture-Regular.ufo/images/sketch.png")?.decodeToString())
            assertEquals(
                listOf("A", "B", "n"),
                session.state.value.font.masters
                    .single()
                    .ufo.glyphs
                    .map { it.name },
            )
        }

    @Test
    fun aUfoWhoseFeaturesTakeInAnotherFileSaysSo() {
        val files = writeUfoProject(Fixtures.ufoProject(listOf("A")))
        val notes = { fea: String ->
            assertIs<ImportReview.Ready>(reviewUfoFolder("Fixture-Regular.ufo", files + ("features.fea" to fea))).candidate.report.notes
        }
        assertTrue(notes("languagesystem DFLT dflt;\ninclude(../shared.fea);\n").any { "include()" in it })
        assertTrue(notes("# include(../shared.fea)\n").none { "include()" in it })
    }

    @Test
    fun aUfoWithTwoLettersForOneCharacterSaysSo() {
        val sound = Fixtures.ufoProject(listOf("A", "B"))
        val twice = sound.copy(glyphs = sound.glyphs.map { it.copy(unicodes = listOf(0x41)) })
        val notes = { ufo: UfoProject ->
            assertIs<ImportReview.Ready>(reviewUfoFolder("Fixture-Regular.ufo", writeUfoProject(ufo))).candidate.report.notes
        }
        val said = notes(twice).single { "two letters" in it }
        assertTrue("U+0041 to A and B" in said, said)
        assertTrue(notes(sound).none { "two letters" in it })
    }
}
