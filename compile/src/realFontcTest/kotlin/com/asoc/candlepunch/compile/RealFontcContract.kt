// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import com.asoc.candlepunch.core.font.sfnt.NameId
import com.asoc.candlepunch.core.font.sfnt.readSfntFont
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.ufo.writeUfoProject
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.project.InMemoryProjectFiles
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * What the app's own compiler does with the real native library, wherever it runs: a project becomes a font, and one that cannot be read
 * says why. A folder of its own, added to the desktop's and the iOS simulator's tests (build.gradle.kts); Android has `FontcDeviceTest`.
 */
abstract class RealFontcContract {
    protected abstract val backend: CompileBackend

    /** The names of the folders builds have left in the temporary folder. */
    protected abstract fun leftBehind(): List<String>

    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): Contour {
        val corners = listOf(Point(x0, y0), Point(x1, y0), Point(x1, y1), Point(x0, y1))
        return Contour(
            corners.indices.flatMap { i ->
                listOf(
                    ContourPoint(corners[i], true),
                    ContourPoint(corners[i], false),
                    ContourPoint(corners[(i + 1) % corners.size], false),
                )
            },
            CurveFormat.CUBIC,
        )
    }

    private val stem = Glyph("I", 200, listOf(box(50, 0, 150, 700)), unicodes = listOf(0x49))
    private val cross = Glyph("plus", 700, listOf(box(0, 300, 700, 400), box(300, 0, 400, 700)), unicodes = listOf(0x2B))
    private val kana = Glyph("あ", 1000, listOf(box(100, 0, 900, 800)), unicodes = listOf(0x3042))

    private fun build(files: Map<String, String>): CompileResult {
        val project = InMemoryProjectFiles("Sample", files.map { (path, text) -> "Sample.ufo/$path" to text.encodeToByteArray() }.toMap())
        return runBlocking { backend.compile(CompileRequest(project, CompileSource.Ufo("Sample.ufo"))) }
    }

    private fun ufo(): Map<String, String> =
        writeUfoProject(
            UfoProject(UfoFontInfo(familyName = "Hylé Sample", styleName = "Regular", unitsPerEm = 1000), listOf(stem, cross, kana)),
        )

    @Test
    fun aProjectBecomesAFontOnThisDevice() {
        assertEquals(BackendAvailability.Available, runBlocking { backend.availability() })
        val result = build(ufo())
        val success = assertIs<CompileResult.Success>(result, (result as? CompileResult.Failure)?.reason)
        assertTrue(success.compiler.orEmpty().startsWith("fontc "), "made by ${success.compiler}")
        val binary = success.binaries.single()
        assertEquals("Sample.ttf", binary.fileName)

        val font = readSfntFont(binary.bytes)
        assertEquals("Hylé Sample", font.name.get(NameId.FAMILY))
        assertEquals(1000, font.head.unitsPerEm)
        for (glyph in listOf(stem, cross, kana)) {
            val gid = assertIs<Int>(font.glyphIdForCodePoint(glyph.unicodes.single()), "${glyph.name} is in the font")
            assertEquals(glyph.advanceWidth, font.glyph(gid).advanceWidth, "advance of ${glyph.name}")
        }
        assertTrue(leftBehind().isEmpty(), "the build's temporary folder is removed: ${leftBehind()}")
    }

    @Test
    fun aProjectThatCannotBeReadSaysSo() {
        val broken = ufo().mapValues { (path, text) -> if (path.endsWith("I_.glif")) "<glyph" else text }
        val failure = assertIs<CompileResult.Failure>(build(broken))
        assertContains(failure.reason, "UFO")
        assertTrue(leftBehind().isEmpty())
    }

    @Test
    fun googlesOwnChecksRunOnTheFontItMade() {
        val info = UfoFontInfo(familyName = "Sample", styleName = "Regular", unitsPerEm = 1000)
        val built = assertIs<CompileResult.Success>(build(writeUfoProject(UfoProject(info, listOf(stem, cross)))))
        val checks = checkNotNull(platformFontChecks())
        val answer =
            runBlocking {
                assertEquals(null, checks.ready())
                checks.run("Sample-Regular.ttf", built.binaries.single().bytes)
            }
        val lines = answer.substringBefore('\u0000').lines()
        assertTrue(lines.size > 50, "only ${lines.size} findings: ${answer.take(500)}")
        assertTrue(lines.all { it.count { c -> c == '\t' } == 4 }, "each finding is status, id, code, title and message")
        assertTrue(lines.any { it.startsWith("FAIL\t") }, "a font of two glyphs is not ready for Google Fonts")
    }
}
