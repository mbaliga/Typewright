// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoProject
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A project and the font in it carry one name until somebody gives one of them its own. */
class FontNameTest {
    private suspend fun TestScope.session(
        name: String,
        family: String?,
        source: BriefSource,
        postscript: String? = null,
    ): ProjectSession {
        val info = UfoFontInfo(familyName = family, styleName = "Regular", unitsPerEm = 1000, postscriptFontName = postscript)
        val spec =
            NewProjectSpec(
                name = name,
                brief = Brief(source),
                scripts = listOf("Latn"),
                masters = listOf(NewMaster(ufo = UfoProject(info, emptyList()))),
            )
        return assertIs<CreateResult.Created>(ProjectSession.create(InMemoryProjectStore("p"), spec, Fixtures.env(backgroundScope))).session
    }

    private val ProjectSession.family get() =
        state.value.font.masters
            .single()
            .ufo.fontInfo.familyName
    private val ProjectSession.name get() = state.value.meta.manifest.name

    @Test
    fun namingANewProjectNamesItsFont() =
        runTest {
            val session = session("Untitled", "Untitled", BriefSource.BLANK, postscript = "Untitled-Regular")
            session.rename("Harbour Light")
            assertEquals("Harbour Light" to "Harbour Light", session.name to session.family)
            assertEquals(
                "HarbourLight-Regular",
                session.state.value.font.masters
                    .single()
                    .ufo.fontInfo.postscriptFontName,
            )
            session.rename("Harbour")
            assertEquals("Harbour" to "Harbour", session.name to session.family)
        }

    @Test
    fun aFontWithANameOfItsOwnKeepsIt() =
        runTest {
            val opened = session("Poppins", "Poppins", BriefSource.FONT)
            opened.rename("Poppins for the shop")
            assertEquals("Poppins", opened.family)
            val named = session("Untitled", "Harbour", BriefSource.BLANK)
            named.rename("My first font")
            assertEquals("Harbour", named.family)
        }

    @Test
    fun namingTheFontNamesAProjectThatHasNoNameYet() =
        runTest {
            val session = session("Untitled 2", "Untitled 2", BriefSource.PAPER)
            session.nameFont("Harbour")
            assertEquals("Harbour" to "Harbour", session.name to session.family)
            session.nameFont("Harbour Text")
            assertEquals("Harbour" to "Harbour Text", session.name to session.family)
        }

    @Test
    fun onlyUntitledStandsInForAName() {
        for (name in listOf(null, "", "  ", "Untitled", "untitled 12")) assertTrue(FontName.isStandIn(name), "$name")
        for (name in listOf("Untitled Sans", "Harbour")) assertFalse(FontName.isStandIn(name), name)
    }
}
