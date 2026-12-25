// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.weights

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesignspaceTest {
    private val space =
        Designspace(
            "Tide & Co",
            listOf(DesignspaceSource("Tide-Bold.ufo", "Bold", 700.0), DesignspaceSource("Tide-Regular.ufo", "Regular", 400.0)),
            400.0,
        )

    @Test
    fun whatIsWrittenReadsBack() {
        val read = readDesignspace(writeDesignspace(space))
        assertEquals(space.copy(sources = space.sources.reversed()), read)
    }

    @Test
    fun everyNamedWeightBetweenTheDrawnOnesIsAnInstance() {
        val xml = writeDesignspace(space)
        val names =
            Regex(
                """<instance familyname="[^"]*" stylename="([^"]*)" postscriptfontname="[A-Za-z0-9]+-[A-Za-z0-9]+">""",
            ).findAll(xml)
                .map {
                    it.groupValues[1]
                }.toList()
        assertEquals(listOf("Regular", "Medium", "SemiBold", "Bold"), names)
        assertTrue("minimum=\"400\" maximum=\"700\" default=\"400\"" in xml)
        assertTrue("stylename=\"Bold Italic\"" in writeDesignspace(space, italic = true))
    }

    @Test
    fun theAxisMapGivesTheWeightAPersonAsksFor() {
        val xml =
            """
            <designspace format="5.0"><axes>
              <axis tag="wght" name="Weight" minimum="100" maximum="900" default="400">
                <map input="100" output="20"/><map input="400" output="84"/><map input="900" output="210"/>
              </axis>
              <axis tag="ital" name="Italic" values="0 1" default="0"/>
            </axes><sources>
              <source filename="A-Thin.ufo" stylename="Thin"><location><dimension name="Weight" xvalue="20"/></location></source>
              <source filename="A-Regular.ufo"><location><dimension name="Weight" xvalue="84"/></location></source>
              <source filename="A-Regular.ufo" layer="{120}"><location><dimension name="Weight" xvalue="120"/></location></source>
            </sources></designspace>
            """.trimIndent()
        // An axis with a list of values can be drawn at several of them, and Candlepunch keeps weight alone.
        assertNull(readDesignspace(xml))
        val upright = readDesignspace(xml.replace(Regex("<axis tag=\"ital\"[^>]*/>"), ""))
        assertEquals(listOf(100.0, 400.0), upright?.sources?.map { it.weight })
        assertEquals("Thin", upright?.sources?.first()?.styleName)
    }

    @Test
    fun aWidthAxisIsNotRead() {
        val xml =
            writeDesignspace(
                space,
            ).replace("  </axes>", "<axis tag=\"wdth\" name=\"Width\" minimum=\"75\" maximum=\"100\" default=\"100\"/></axes>")
        assertNull(readDesignspace(xml))
    }

    @Test
    fun weightsHaveNamesAndNamesWeights() {
        assertEquals(700, weightOfStyleName("Bold Italic"))
        assertEquals("Italic", styleNameOf(400, italic = true))
        assertEquals("SemiBold Italic", styleNameOf(600, italic = true))
        assertEquals("450", styleNameOf(450))
        val info = UfoFontInfo(styleName = "Bold")
        assertEquals(700, info.weight())
        assertEquals(650, info.withWeightClass(650).weight())
        assertEquals(650, info.withWeightClass(700).withWeightClass(650).weightClass)
        assertEquals(400, UfoFontInfo().weight())
        assertEquals(300, UfoFontInfo().weight("Light"))
    }
}
