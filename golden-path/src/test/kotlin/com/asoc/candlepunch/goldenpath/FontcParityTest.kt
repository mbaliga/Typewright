// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.goldenpath

import com.asoc.candlepunch.compile.CompileBackend
import com.asoc.candlepunch.compile.CompileOptions
import com.asoc.candlepunch.compile.CompileRequest
import com.asoc.candlepunch.compile.CompileResult
import com.asoc.candlepunch.compile.CompileSource
import com.asoc.candlepunch.compile.SystemPythonFontmakeBackend
import com.asoc.candlepunch.compile.desktopFontcBackend
import com.asoc.candlepunch.core.font.sfnt.toUfoProject
import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.geometry.Anchor
import com.asoc.candlepunch.core.geometry.Contour
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.outlineBounds
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.fail

/**
 * The font fontc builds, which is what a phone gets, against the font fontmake builds from the same project, which is what Google Fonts' own
 * pipeline makes: `tools/compare_fonts.py` reads both with fontTools and fails on any difference it has no written reason for.
 *
 * This runs both real compilers, so it is its own task (`:golden-path:fontcParity`), outside the golden path's count: it needs
 * `CANDLEPUNCH_PYTHON` and `CANDLEPUNCH_FONTC_LIBRARY` and fails, never skips, without them.
 */
class FontcParityTest {
    private val out = File(System.getProperty("candlepunch.parityOutput") ?: "build/fontc-parity").also { it.mkdirs() }

    private fun build(
        backend: CompileBackend,
        project: UfoProject,
        name: String,
        options: CompileOptions,
    ): CompileResult {
        val root = ProjectFixtures.tempDir("parity-$name")
        writeUfoFiles(project, File(root, "$name.ufo"))
        return runBlocking { backend.compile(CompileRequest(FileProjectDirectory(root), CompileSource.Ufo("$name.ufo"), options)) }
    }

    private fun font(
        backend: CompileBackend,
        project: UfoProject,
        name: String,
        options: CompileOptions,
    ): CompileResult.Success =
        when (val result = build(backend, project, name, options)) {
            is CompileResult.Success -> {
                result
            }

            is CompileResult.Failure -> {
                fail("${backend.name} on $name: ${result.reason}\n${result.log.joinToString("\n") { it.message }}")
            }

            is CompileResult.NotImplemented -> {
                fail("${backend.name} on $name: ${result.planned}")
            }
        }

    /** Builds [project] with both and compares the two fonts; answers fontc's. */
    private fun compare(
        name: String,
        project: UfoProject,
        options: CompileOptions = CompileOptions(),
    ): CompileResult.Success {
        val fontmake = font(SystemPythonFontmakeBackend(), project, name, options)
        val fontc = font(desktopFontcBackend(), project, name, options)
        val left = File(out, "$name-fontmake.ttf").apply { writeBytes(fontmake.binaries.single().bytes) }
        val right = File(out, "$name-fontc.ttf").apply { writeBytes(fontc.binaries.single().bytes) }
        fontc.log.forEach { println("fontc on $name: ${it.level} ${it.message}") }
        val python = System.getenv("CANDLEPUNCH_PYTHON") ?: fail("CANDLEPUNCH_PYTHON is not set")
        val process =
            ProcessBuilder(python, "-I", File(Seeds.repoRoot, "tools/compare_fonts.py").path, name, left.path, right.path)
                .redirectErrorStream(true)
                .start()
        val said = process.inputStream.bufferedReader().readText()
        println(said)
        if (!process.waitFor(5, TimeUnit.MINUTES)) fail("the comparison of $name did not end")
        assertEquals(0, process.exitValue(), "the two fonts of $name differ:\n$said")
        return fontc
    }

    @Test
    fun hyleDecoOpenedFromItsTtf() {
        val built = compare("HyleDeco", Seeds.sTtfFont.toUfoProject())
        assertContains(built.compiler.orEmpty(), "fontc 2")
    }

    @Test
    fun poppinsWithRealCurves() {
        compare("Poppins", Seeds.sTtf2Font.toUfoProject())
    }

    @Test
    fun lettersTracedFromAPhotographedSheet() {
        val project = ScanSteps.tracedProject()
        assertEquals(4, project.glyphs.count { it.contours.isNotEmpty() }, "T, H, o and n are drawn")
        compare("ScanSeed", project)
    }

    @Test
    fun aFontWithKerningGroupsAnchorsAndFeatures() {
        compare("SeedBoxes", drawnProject(features = FEATURES))
    }

    @Test
    fun aHandWrittenKernFeatureReplacesTheKerningPageInBoth() {
        compare("SeedOwnKern", drawnProject(features = "feature kern {\n    pos A V -90;\n} kern;\n"))
    }

    @Test
    fun underThePersonsOwnLicenceTheFontIsTheCompilersOwn() {
        compare("SeedUntouched", drawnProject(features = null), CompileOptions(googleFontsFixes = false))
    }

    @Test
    fun aFeatureFileFontcCannotReadStopsTheBuildInWords() {
        val project = drawnProject("feature liga {\n    sub nosuchglyph by A;\n} liga;\n")
        val result = build(desktopFontcBackend(), project, "Broken", CompileOptions())
        val reason = assertIs<CompileResult.Failure>(result).reason
        println("fontc on a broken feature file: $reason")
        assertContains(reason, "nosuchglyph")
        assertEquals(false, "source.ufo" in reason, "the temporary folder is not named: $reason")
    }

    /** The clean seed with what a person adds in Space and Draw: pairs, groups, anchors, features, and glyphs drawn as overlapping shapes. */
    private fun drawnProject(features: String?): UfoProject {
        val seed = CleanSeed.ufo()
        val glyphs =
            seed.glyphs.map { glyph ->
                val top = glyph.outlineBounds()?.yMax ?: 0
                when (glyph.name) {
                    "A", "O", "a", "o" -> glyph.copy(anchors = listOf(Anchor("top", Point(glyph.advanceWidth / 2, top))))
                    "T" -> glyph.copy(contours = listOf(box(40, 600, 560, 700), box(250, 0, 350, 700)))
                    "uni002B" -> glyph.copy(contours = listOf(disc(300, 350, 200), box(80, 300, 520, 400)))
                    "uni0301" -> mark(glyph, half = 60)
                    "uni0307" -> mark(glyph, half = 40)
                    else -> glyph
                }
            }
        val kerning =
            UfoKerning(
                groups =
                    mapOf(
                        "public.kern1.round" to listOf("O", "Q", "D"),
                        "public.kern2.round" to listOf("o", "e", "c"),
                    ),
                kerning =
                    mapOf(
                        "T" to mapOf("public.kern2.round" to -60.0, "o" to -40.0),
                        "A" to mapOf("V" to -80.0, "T" to -50.0),
                        "public.kern1.round" to mapOf("A" to -20.0, "V" to -15.0),
                    ),
                features = features,
            )
        return seed.copy(glyphs = glyphs, kerningInfo = kerning)
    }

    /** A combining mark that goes on a base's "top" and takes another mark on its own. */
    private fun mark(
        glyph: Glyph,
        half: Int,
    ): Glyph =
        glyph.copy(
            advanceWidth = 0,
            contours = listOf(box(-half, 740, half, 800)),
            anchors = listOf(Anchor("_top", Point(0, 720)), Anchor("top", Point(0, 820))),
        )

    private fun box(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
    ): Contour {
        val corners = listOf(Point(x0, y0), Point(x1, y0), Point(x1, y1), Point(x0, y1))
        return cubic(corners.indices.flatMap { i -> listOf(corners[i], corners[i], corners[(i + 1) % corners.size]) })
    }

    /** A circle as four cubic arcs, counter-clockwise. */
    private fun disc(
        x: Int,
        y: Int,
        radius: Int,
    ): Contour {
        val k = (radius * 0.5523).toInt()
        return cubic(
            listOf(
                Point(x + radius, y),
                Point(x + radius, y + k),
                Point(x + k, y + radius),
                Point(x, y + radius),
                Point(x - k, y + radius),
                Point(x - radius, y + k),
                Point(x - radius, y),
                Point(x - radius, y - k),
                Point(x - k, y - radius),
                Point(x, y - radius),
                Point(x + k, y - radius),
                Point(x + radius, y - k),
            ),
        )
    }

    private fun cubic(points: List<Point>): Contour =
        Contour(points.mapIndexed { i, point -> ContourPoint(point, onCurve = i % 3 == 0) }, CurveFormat.CUBIC)

    private companion object {
        /** A substitution set of the kind Space's feature editor starts people with. */
        val FEATURES =
            """
            languagesystem DFLT dflt;
            languagesystem latn dflt;

            @figures = [uni0030 uni0031 uni0032 uni0033];

            feature ss01 {
                sub a by o;
            } ss01;

            feature liga {
                sub f i by uni00DF;
            } liga;

            feature tnum {
                pos @figures 10;
            } tnum;
            """.trimIndent() + "\n"
    }
}
