// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android

import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.asoc.candlepunch.compile.BackendAvailability
import com.asoc.candlepunch.compile.CompileRequest
import com.asoc.candlepunch.compile.CompileResult
import com.asoc.candlepunch.compile.CompileSource
import com.asoc.candlepunch.compile.platformCompileBackend
import com.asoc.candlepunch.compile.platformFontChecks
import com.asoc.candlepunch.core.font.sfnt.NameId
import com.asoc.candlepunch.core.font.sfnt.readSfntFont
import com.asoc.candlepunch.project.CreateResult
import com.asoc.candlepunch.project.EditResult
import com.asoc.candlepunch.project.FileSystemProjectStore
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.SessionEnvironment
import com.asoc.candlepunch.project.SetKerning
import com.asoc.candlepunch.project.imports.ImportReview
import com.asoc.candlepunch.project.imports.reviewFontFile
import com.asoc.candlepunch.project.imports.toNewProjectSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Compiling on the device itself, with the real native library: a project is made from Hyle Deco as a person opens a font, saved,
 * closed and opened again, given a kerned pair, and built by the compiler the app uses. The font is read back with core-font and by
 * Android's own font loader, which has to draw with it.
 *
 * CI runs this on an x86_64 emulator (.github/workflows/fontc.yml). An ARM phone runs a library built from the same source for its own
 * processor; whether that one works is for the owner to see on theirs (CLAUDE.md law 4).
 */
@RunWith(AndroidJUnit4::class)
class FontcDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** `fonts/HyleDeco-Regular.ttf`, packed into the test's own APK (app-android/build.gradle.kts); the app is not asked for it. */
    private val fixture: ByteArray by lazy {
        InstrumentationRegistry
            .getInstrumentation()
            .context.assets
            .open("HyleDeco-Regular.ttf")
            .use { it.readBytes() }
    }

    @Test
    fun aProjectOpenedOnThisDeviceCompilesToAFontAndroidDrawsWith() {
        val folder = Files.createTempDirectory(context.cacheDir.toPath(), "fontc-device-test-")
        try {
            runBlocking {
                val env = SessionEnvironment(scope = this, io = Dispatchers.IO)
                val store = FileSystemProjectStore(folder)
                val review = assertIs<ImportReview.Ready>(reviewFontFile("HyleDeco-Regular.ttf", fixture))
                val created = ProjectSession.create(store, review.candidate.toNewProjectSpec(projectName = "Sample"), env)
                assertIs<CreateResult.Created>(created).session.close()

                val session = assertIs<OpenResult.Opened>(ProjectSession.open(store, env)).session
                val master =
                    session.state.value.font.masters
                        .single()
                assertIs<EditResult.Applied>(session.execute(SetKerning(master.id, "T", "o", -40.0)))
                val snapshot = session.buildSnapshot(includeBuild = false)
                session.close()

                val backend = platformCompileBackend()
                assertEquals(BackendAvailability.Available, backend.availability())
                val started = System.nanoTime()

                fun elapsed() = (System.nanoTime() - started) / 1_000_000
                val result =
                    backend.compile(CompileRequest(snapshot, CompileSource.Ufo(master.path))) { line ->
                        Log.i("FontcDeviceTest", "at ${elapsed()} ms: ${line.level} ${line.message}")
                    }
                val millis = elapsed()
                val success = assertIs<CompileResult.Success>(result, (result as? CompileResult.Failure)?.reason)
                val bytes = success.binaries.single().bytes
                Log.i("FontcDeviceTest", "${success.compiler} made ${bytes.size} bytes in $millis ms")
                assertTrue(success.compiler.orEmpty().startsWith("fontc "), "made by ${success.compiler}")

                val checks = checkNotNull(platformFontChecks())
                val checking = System.nanoTime()
                val findings = checks.run("Sample-Regular.ttf", bytes).substringBefore('\u0000').lines()
                Log.i("FontcDeviceTest", "${findings.size} findings by Google's checks in ${(System.nanoTime() - checking) / 1_000_000} ms")
                assertTrue(findings.size > 50, "Google's checks ran: ${findings.take(3)}")

                val font = readSfntFont(bytes)
                assertEquals(master.ufo.fontInfo.familyName, font.name.get(NameId.FAMILY))
                assertEquals(master.ufo.fontInfo.unitsPerEm, font.head.unitsPerEm)
                assertEquals(master.ufo.glyphs.map { it.name }, (0 until font.numGlyphs).map(font::glyphName), "glyph order")
                for ((gid, glyph) in master.ufo.glyphs.withIndex()) {
                    assertEquals(glyph.advanceWidth, font.glyph(gid).advanceWidth, "advance of ${glyph.name}")
                    for (codePoint in glyph.unicodes) assertEquals(gid, font.cmap.bestMapping[codePoint], "U+${codePoint.toString(16)}")
                }

                val file = File(folder.toFile(), "built.ttf").apply { writeBytes(bytes) }
                val paint =
                    Paint().apply {
                        typeface = Typeface.Builder(file).build()
                        textSize = 1000f
                        fontFeatureSettings = "'kern' 1"
                    }
                val advances = listOf("T", "o", "To").map { paint.measureText(it) }
                val capital = font.glyph(font.glyphIdForCodePoint('T'.code)!!)
                assertEquals(capital.advanceWidth.toFloat(), advances[0], 1f, "Android draws with this font")
                assertEquals(advances[0] + advances[1] - 40f, advances[2], 1f, "and kerns T o as the project says")
            }
        } finally {
            folder.toFile().deleteRecursively()
        }
    }
}
