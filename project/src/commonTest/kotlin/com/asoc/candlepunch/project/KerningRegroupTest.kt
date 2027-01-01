// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoKerning
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A weight's kerning written with another weight's groups gives every pair what it had. */
class KerningRegroupTest {
    private val glyphs = ('A'..'Z').map { it.toString() } + ('a'..'z').map { it.toString() }

    private fun assertSameValues(
        before: UfoKerning,
        groups: Map<String, List<String>>,
    ): Map<String, Map<String, Double>> {
        val after = regrouped(before, groups, glyphs)
        val old = KerningTable(before)
        val new = KerningTable(UfoKerning(groups, after))
        for (a in glyphs) for (b in glyphs) assertEquals(old.value(a, b), new.value(a, b), "$a $b")
        for (name in after.keys + after.values.flatMap { it.keys }) {
            assertTrue(name in glyphs || name in groups, "$name is neither a glyph nor a group of the font")
        }
        return after
    }

    private fun groups(
        random: Random,
        side: KernSide,
    ): Map<String, List<String>> =
        glyphs
            .groupBy { random.nextInt(14) }
            .filterKeys { it < 9 }
            .entries
            .associate { (n, members) -> KerningGroups.nameOn(side, "g$n") to members }

    @Test
    fun everyPairKeepsItsValueWhateverTheGroups() {
        repeat(30) { round ->
            val random = Random(round)
            val own = groups(random, KernSide.FIRST) + groups(random, KernSide.SECOND)
            val firsts = glyphs + own.keys.filter { KerningGroups.sideOf(it) == KernSide.FIRST }
            val seconds = glyphs + own.keys.filter { KerningGroups.sideOf(it) == KernSide.SECOND }
            val kerning =
                List(120) { Triple(firsts.random(random), seconds.random(random), random.nextInt(-6, 4) * 10.0) }
                    .groupBy { it.first }
                    .mapValues { (_, pairs) -> pairs.associate { it.second to it.third } }
            assertSameValues(UfoKerning(own, kerning), groups(random, KernSide.FIRST) + groups(random, KernSide.SECOND))
        }
    }

    @Test
    fun theSameGroupsUnderOtherNamesStayGroupsAndNotALongListOfPairs() {
        val before =
            UfoKerning(
                mapOf("public.kern1.one" to listOf("A", "V"), "public.kern2.two" to listOf("o", "e", "c")),
                mapOf("public.kern1.one" to mapOf("public.kern2.two" to -40.0), "A" to mapOf("o" to -10.0)),
            )
        val groups = mapOf("public.kern1.A" to listOf("A", "V"), "public.kern2.o" to listOf("c", "e", "o"))
        val after = assertSameValues(before, groups)
        assertEquals(mapOf("public.kern1.A" to mapOf("public.kern2.o" to -40.0), "A" to mapOf("o" to -10.0)), after)
    }

    @Test
    fun aGlyphTheOldGroupLeftOutIsNotKernedByTheNewOne() {
        val before = UfoKerning(mapOf("public.kern1.T" to listOf("T")), mapOf("public.kern1.T" to mapOf("o" to -50.0)))
        val after = assertSameValues(before, mapOf("public.kern1.T" to listOf("T", "Y", "V")))
        assertEquals(-50.0, KerningTable(UfoKerning(emptyMap(), after)).value("T", "o"))
    }
}
