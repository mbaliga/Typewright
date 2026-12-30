// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.ufo.readUfoProject
import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.core.font.weights.Designspace
import com.asoc.candlepunch.core.font.weights.DesignspaceSource
import com.asoc.candlepunch.core.font.weights.readDesignspace
import com.asoc.candlepunch.core.font.weights.writeDesignspace
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.project.InMemoryProjectFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [FontcBackend] around a stand-in for the native library: what fontc is given to read, what the person is told, and what a cancelled, a
 * slow or a failed build leaves behind. It runs on the desktop JVM and on Android's host JVM. The real library is exercised by
 * `golden-path`'s `FontcParityTest` on Linux and by `app-android`'s `FontcDeviceTest` on an emulator.
 */
class FontcBackendTest {
    /** Records what it was given and answers [answer]; writes [font] first when there is one. */
    private class FakeFontc(
        private val problem: String? = null,
        private val font: ByteArray? = tinyFont(),
        private val answer: (source: String) -> String? = { "ok 1" },
    ) : FontcLibrary {
        var read: Map<String, String> = emptyMap()
        var folder: File? = null
        var entry: String? = null

        override fun ready(): String? = problem

        override fun version(): String = "2.0.1"

        override fun compile(
            source: String,
            output: String,
        ): String? {
            folder = File(source).parentFile.parentFile
            entry = File(source).name
            // One UFO is told by the paths inside it, a family by the paths beside its designspace.
            val ufo = File(source).let { if (it.isDirectory) it else it.parentFile }
            read = ufo.walkTopDown().filter { it.isFile }.associate { it.relativeTo(ufo).path to it.readText() }
            font?.let { File(output).writeBytes(it) }
            return answer(source)
        }
    }

    private val where = CompileLocation.OnThisDevice("fontc")

    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): Contour {
        val corners = listOf(Point(x0, y0), Point(x1, y0), Point(x1, y1), Point(x0, y1))
        return Contour(
            corners.indices.flatMap { i ->
                val next = corners[(i + 1) % corners.size]
                listOf(ContourPoint(corners[i], true), ContourPoint(corners[i], false), ContourPoint(next, false))
            },
            CurveFormat.CUBIC,
        )
    }

    private val cross = Glyph("plus", 700, listOf(box(0, 300, 700, 400), box(300, 0, 400, 700)), unicodes = listOf(0x2B))
    private val stem = Glyph("I", 200, listOf(box(50, 0, 150, 700)), unicodes = listOf(0x49))
    private val kana = Glyph("あ", 1000, listOf(box(100, 0, 900, 800)), unicodes = listOf(0x3042))

    private fun project(info: UfoFontInfo = UfoFontInfo(familyName = "Fixture", styleName = "Regular", unitsPerEm = 1000)) =
        InMemoryProjectFiles(
            "Fixture",
            writeUfoProject(UfoProject(info, listOf(stem, cross, kana)))
                .map { (path, text) -> "Fixture-Regular.ufo/$path" to text.encodeToByteArray() }
                .toMap(),
        )

    private fun build(
        library: FontcLibrary,
        project: ProjectDirectory = project(),
        options: CompileOptions = CompileOptions(),
    ): CompileResult =
        runBlocking { FontcBackend(library, where).compile(CompileRequest(project, CompileSource.Ufo("Fixture-Regular.ufo"), options)) }

    @Test
    fun aBuildReturnsTheFontUnderTheProjectsNameAndSaysWhatMadeIt() {
        val fontc = FakeFontc()
        val result =
            assertIs<CompileResult.Success>(build(fontc, options = CompileOptions(googleFontsFixes = false, freeEmbedding = false)))
        val binary = result.binaries.single()
        assertEquals("Fixture-Regular.ttf", binary.fileName)
        assertContentEquals(tinyFont(), binary.bytes, "with no fix-ups the font is fontc's, byte for byte")
        assertEquals("fontc 2.0.1", result.compiler)
        assertEquals("fontc 2.0.1", runBlocking { FontcBackend(fontc, where).compilerName() })
        assertFalse(assertNotNull(fontc.folder).exists(), "the temporary folder is removed")
    }

    @Test
    fun overlapsAreJoinedInTheCopyOnlyAndTheLogSaysSo() {
        val fontc = FakeFontc()
        val project = project()
        val before = project.listFiles().associateWith { project.readBytes(it).toList() }
        val result = build(fontc, project)
        val read = readUfoProject(fontc.read)
        val plus = read.glyphs.single { it.name == "plus" }
        assertEquals(1, plus.contours.size, "two crossing bars are one outline")
        assertEquals(stem, read.glyphs.single { it.name == "I" }, "a glyph with nothing to join goes in as it is")
        assertTrue(result.log.any { it.message.startsWith("Joined overlapping contours in 1 glyph") })
        assertEquals(before, project.listFiles().associateWith { project.readBytes(it).toList() }, "the project is not changed")

        val kept = FakeFontc()
        build(kept, options = CompileOptions(removeOverlaps = false))
        assertEquals(cross, readUfoProject(kept.read).glyphs.single { it.name == "plus" })
    }

    @Test
    fun aGlyphFileFontcNamesIsToldAsTheGlyph() {
        val fontc =
            FakeFontc(font = null) { source ->
                "warn odd thing in '$source/glyphs/I_.glif'\nerror unable to read \"$source/glyphs/candlepunch-glyph-1.glif\":\\nbad point"
            }
        val failure = assertIs<CompileResult.Failure>(build(fontc))
        assertEquals("fontc could not build the font: unable to read glyph \"あ\": bad point.", failure.reason)
        assertTrue(failure.log.any { it.level == CompileLogLine.Level.WARNING && it.message == "fontc: odd thing in glyph \"I\"" })
        assertTrue(fontc.read.keys.all { isPlainAscii(it) }, "every file fontc reads has a plain ASCII name")
    }

    @Test
    fun aBreakdownInFontcIsToldApartFromAFaultInTheDrawing() {
        val failure = assertIs<CompileResult.Failure>(build(FakeFontc(font = null) { "panic index out of bounds" }))
        assertContains(failure.reason, "a fault in it, not in your drawing")
        assertContains(failure.reason, "index out of bounds")
        assertContains(assertIs<CompileResult.Failure>(build(FakeFontc(font = null) { null })).reason, "it gave no answer")
        assertContains(assertIs<CompileResult.Failure>(build(FakeFontc(font = null))).reason, "wrote no font file")
    }

    @Test
    fun anAppBuiltWithoutTheLibrarySaysSoAndMakesNothing() {
        val none = FakeFontc(problem = "No compiler in this build.")
        val backend = FontcBackend(none, where)
        val unavailable = assertIs<BackendAvailability.Unavailable>(runBlocking { backend.availability() })
        assertEquals("No compiler in this build.", unavailable.reason)
        assertEquals("fontc", runBlocking { backend.compilerName() })
        assertEquals("No compiler in this build.", assertIs<CompileResult.Failure>(build(none)).reason)

        val missing = NativeFontcLibrary("Not here.") { throw UnsatisfiedLinkError("no candlepunch_fontc") }
        assertEquals("Not here.", missing.ready())
    }

    @Test
    fun cancellingReturnsAtOnceAndTheLeftBehindBuildCleansUpAfterItself() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val fontc =
            FakeFontc {
                started.countDown()
                release.await(30, TimeUnit.SECONDS)
                "ok 1"
            }
        runBlocking {
            val build =
                async(Dispatchers.Default) {
                    FontcBackend(fontc, where).compile(CompileRequest(project(), CompileSource.Ufo("Fixture-Regular.ufo")))
                }
            assertTrue(started.await(30, TimeUnit.SECONDS))
            build.cancelAndJoin()
            assertTrue(build.isCancelled, "the caller is free while fontc still runs")
        }
        val folder = assertNotNull(fontc.folder)
        assertTrue(folder.exists(), "fontc is still reading it")
        release.countDown()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (folder.exists() && System.nanoTime() < deadline) Thread.sleep(10)
        assertFalse(folder.exists(), "the folder goes when fontc ends")
    }

    @Test
    fun aBuildThatTakesTooLongIsGivenUp() {
        val release = CountDownLatch(1)
        val fontc =
            FakeFontc {
                release.await(30, TimeUnit.SECONDS)
                "ok 1"
            }
        val result =
            runBlocking {
                FontcBackend(fontc, where, timeoutMillis = 200)
                    .compile(CompileRequest(project(), CompileSource.Ufo("Fixture-Regular.ufo")))
            }
        release.countDown()
        assertContains(assertIs<CompileResult.Failure>(result).reason, "did not finish within 1 second")
    }

    @Test
    fun theGoogleFontsFixUpsRunAndAValueTheProjectStatesStays() {
        val fixed = assertIs<CompileResult.Success>(build(FakeFontc()))
        assertTrue(fixed.log.any { it.message == "Google Fonts fix-up: OS/2 fsType 4 -> 0 (installable embedding)" })
        assertTrue(fixed.log.any { it.message.startsWith("Google Fonts fix-up: gasp table added") })

        val restricted = listOf("openTypeOS2Type" to PlistValue.PArray(emptyList()))
        val stating = UfoFontInfo(familyName = "Fixture", unitsPerEm = 1000, other = restricted)
        val kept = assertIs<CompileResult.Success>(build(FakeFontc(), project(stating)))
        assertTrue(kept.log.any { it.level == CompileLogLine.Level.WARNING && "fsType stays 4: the project states it" in it.message })
    }

    private val variable = CompileOptions(formats = setOf(OutputFormat.VARIABLE_TTF))

    private fun family(vararg sources: Pair<String, Double>): InMemoryProjectFiles {
        val space = Designspace("Fixture", sources.map { (style, weight) -> DesignspaceSource("Fixture-$style.ufo", style, weight) }, 400.0)
        val files = LinkedHashMap<String, ByteArray>()
        files["Fixture.designspace"] = writeDesignspace(space).encodeToByteArray()
        val drawn = project()
        for (style in listOf("Regular", "Bold")) {
            for (path in drawn.listFiles()) files[path.replace("-Regular", "-$style")] = drawn.readBytes(path)
        }
        return InMemoryProjectFiles("Fixture", files)
    }

    @Test
    fun severalWeightsMakeOneFontWithTheirOverlapsKept() {
        val fontc = FakeFontc()
        val request =
            CompileRequest(family("Regular" to 400.0, "Bold" to 700.0), CompileSource.Designspace("Fixture.designspace"), variable)
        val result = assertIs<CompileResult.Success>(runBlocking { FontcBackend(fontc, where).compile(request) })
        val binary = result.binaries.single()
        assertEquals("Fixture[wght].ttf", binary.fileName)
        assertEquals(OutputFormat.VARIABLE_TTF, binary.format)
        assertEquals("source.designspace", fontc.entry)
        val space = assertNotNull(readDesignspace(fontc.read.getValue("source.designspace")))
        assertEquals(listOf("weight-1.ufo" to 400.0, "weight-2.ufo" to 700.0), space.sources.map { it.filename to it.weight })
        for (folder in listOf("weight-1.ufo", "weight-2.ufo")) {
            val ufo = fontc.read.filterKeys { it.startsWith("$folder/") }.mapKeys { it.key.removePrefix("$folder/") }
            assertEquals(
                2,
                readUfoProject(ufo)
                    .glyphs
                    .single { it.name == "plus" }
                    .contours.size,
                "the crossing bars of $folder stay two",
            )
            assertTrue(ufo.keys.all(::isPlainAscii), "$folder has plain file names")
        }
        assertTrue(result.log.any { "One font from 2 weights (Regular, Bold)" in it.message })
    }

    @Test
    fun aDesignspaceThatNamesADrawingTheProjectLacksIsRefusedInWords() {
        val request =
            CompileRequest(family("Regular" to 400.0, "Black" to 900.0), CompileSource.Designspace("Fixture.designspace"), variable)
        val result = runBlocking { FontcBackend(FakeFontc(), where).compile(request) }
        assertContains(assertIs<CompileResult.Failure>(result).reason, "names Fixture-Black.ufo, which the project does not have")
    }

    @Test
    fun whatCannotBeBuiltIsRefusedInWords() {
        val request = CompileRequest(project(), CompileSource.Designspace("Fixture.designspace"), variable)
        val designspace = runBlocking { FontcBackend(FakeFontc(), where).compile(request) }
        assertContains(assertIs<CompileResult.Failure>(designspace).reason, "no designspace at \"Fixture.designspace\"")
        val woff = build(FakeFontc(), options = CompileOptions(formats = setOf(OutputFormat.WOFF2)))
        assertContains(assertIs<CompileResult.Failure>(woff).reason, "Only TTF builds")
        val nothing = runBlocking { FontcBackend(FakeFontc(), where).compile(CompileRequest(project(), CompileSource.Ufo("Other.ufo"))) }
        assertContains(assertIs<CompileResult.Failure>(nothing).reason, "no UFO at \"Other.ufo\"")
    }
}
