// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.compile

import com.asoc.typewright.compile.native.typewright_fontc_compile
import com.asoc.typewright.compile.native.typewright_fontc_free
import com.asoc.typewright.compile.native.typewright_fontc_version
import com.asoc.typewright.core.font.sfnt.NameId
import com.asoc.typewright.core.font.sfnt.readSfntFont
import com.asoc.typewright.core.font.ufo.UfoFontInfo
import com.asoc.typewright.core.font.ufo.UfoProject
import com.asoc.typewright.core.font.ufo.writeUfoProject
import com.asoc.typewright.core.geometry.Contour
import com.asoc.typewright.core.geometry.ContourPoint
import com.asoc.typewright.core.geometry.CurveFormat
import com.asoc.typewright.core.geometry.Glyph
import com.asoc.typewright.core.geometry.Point
import com.asoc.typewright.project.InMemoryProjectFiles
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The compiler the iPhone and iPad app uses, with the real library, on an iOS simulator: a project becomes a font, and one that cannot be
 * built says why. The app itself hands the same three functions over from Swift. Needs `TYPEWRIGHT_FONTC_IOS` (build.gradle.kts).
 */
@OptIn(ExperimentalForeignApi::class)
class FontcOnIosTest {
    @BeforeTest
    fun connect() {
        IosFontc.connect(
            version = { taken(typewright_fontc_version()) },
            compile = { source, output -> taken(typewright_fontc_compile(source, output)) },
        )
    }

    private fun taken(text: CPointer<ByteVar>?): String? = text?.toKString().also { typewright_fontc_free(text) }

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
        return runBlocking { platformCompileBackend().compile(CompileRequest(project, CompileSource.Ufo("Sample.ufo"))) }
    }

    private fun ufo(): Map<String, String> =
        writeUfoProject(
            UfoProject(UfoFontInfo(familyName = "Hylé Sample", styleName = "Regular", unitsPerEm = 1000), listOf(stem, cross, kana)),
        )

    @Test
    fun aProjectBecomesAFontOnThisDevice() {
        assertEquals(BackendAvailability.Available, runBlocking { platformCompileBackend().availability() })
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

    private fun leftBehind(): List<String> =
        NSFileManager.defaultManager
            .contentsOfDirectoryAtPath(NSTemporaryDirectory(), error = null)
            .orEmpty()
            .mapNotNull { it as? String }
            .filter { it.startsWith("typewright-build-") }
}
