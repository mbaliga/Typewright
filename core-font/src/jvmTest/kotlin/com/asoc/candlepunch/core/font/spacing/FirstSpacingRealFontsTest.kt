// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.spacing

import com.asoc.candlepunch.core.font.sfnt.readSfntFont
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.Point
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** [FirstSpacing] against the sides that the designers of the faces in `data/learn-faces` gave their own letters. */
class FirstSpacingRealFontsTest {
    /** [glyph] as a scan has it: in the middle of a box that is as wide for every letter, so that its own sides are not in it. */
    private fun boxed(
        glyph: Glyph,
        em: Int,
    ): Glyph {
        val drawn = glyph.contours.flatMap { it.points }.map { it.point.x }
        val dx = (em - drawn.min() - drawn.max()) / 2
        val moved =
            glyph.contours.map { contour ->
                contour.copy(points = contour.points.map { it.copy(point = Point(it.point.x + dx, it.point.y)) })
            }
        return glyph.copy(contours = moved, advanceWidth = em)
    }

    @Test
    fun lettersFromBoxesEndUpNearWhereTheirDesignersPutThem() {
        val files = File(repoRoot(), "data/learn-faces").walkTopDown().filter { it.extension == "ttf" && "Unifraktur" !in it.name }.toList()
        assertTrue(files.size >= 15, "expected the learn faces, found ${files.size}")
        val offs = mutableListOf<Double>()
        for (file in files) {
            val font = readSfntFont(file.readBytes())
            val em = font.head.unitsPerEm
            val letters = (('a'..'z') + ('A'..'Z')).mapNotNull { font.glyphForCodePoint(it.code) }.filter { it.contours.isNotEmpty() }
            val spacing = FirstSpacing(letters.map { boxed(it, em) }, em)
            val off =
                letters.flatMap { letter ->
                    val xs = letter.contours.flatMap { it.points }.map { it.point.x }
                    val sides = assertNotNull(spacing.sides(letter.name), letter.name)
                    listOf(sides.left - xs.min(), sides.right - (letter.advanceWidth - xs.max())).map { abs(it).toDouble() / em }
                }
            assertTrue(off.average() < 0.035, "${file.name}: ${off.average()} of the em off, on average")
            offs += off
        }
        assertTrue(offs.average() < 0.018, "${offs.average()} of the em off, on average")
    }

    private fun repoRoot(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "data/learn-faces").isDirectory }
}
