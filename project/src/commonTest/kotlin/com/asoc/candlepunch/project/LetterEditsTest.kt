// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.geometry.GlyphComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [LetterEdits]: a letter taken out or called something else, in every weight, with its kerning and the letters built from it. */
class LetterEditsTest {
    private val kerning =
        UfoKerning(
            groups = mapOf("public.kern1.A" to listOf("A", "B"), "public.kern2.C" to listOf("C")),
            kerning =
                mapOf(
                    "A" to mapOf("C" to -30.0),
                    "B" to mapOf("A" to -10.0, "public.kern2.C" to -20.0),
                    "public.kern1.A" to mapOf("A" to 5.0),
                ),
        )
    private val regular =
        Fixtures.master().let { master ->
            val coded =
                master.ufo.glyphs.map { it.copy(unicodes = listOf(it.name.single().code)) } +
                    Fixtures.glyph("built").copy(components = listOf(GlyphComponent("B")))
            master.copy(ufo = master.ufo.copy(glyphs = coded, kerningInfo = kerning))
        }
    private val bold = FontWeights.copyOf(Fixtures.fontState(regular), regular, 700, "Fixture-Bold.ufo")
    private val font = Fixtures.fontState(regular).after(AddMaster(bold))

    private fun FontState.after(command: FontCommand): FontState {
        val (result, state) = FontCommandEngine.applyWithState(this, command, Fixtures.EPOCH)
        assertIs<EditResult.Applied>(result)
        return state
    }

    private fun ref(name: String) = GlyphRef("regular", name)

    private fun refused(edit: LetterEdit) = assertIs<LetterEdit.Refused>(edit).reason

    @Test
    fun aDeletedLetterLeavesEveryWeightAndTakesItsKerningAlong() {
        val edit = assertIs<LetterEdit.Run>(LetterEdits.delete(font, ref("A")))
        assertEquals(ref("B"), edit.then)
        assertTrue("in every weight" in edit.said, edit.said)
        val after = font.after(edit.command)
        for (weight in after.masters) {
            assertNull(weight.ufo.glyphs.firstOrNull { it.name == "A" })
            val left = weight.ufo.kerningInfo
            assertEquals(listOf("B"), left.groups["public.kern1.A"])
            assertEquals(mapOf("B" to mapOf("public.kern2.C" to -20.0)), left.kerning, "no pair names a letter that is gone")
        }
    }

    @Test
    fun aLetterBuiltFromADeletedOneKeepsItsShape() {
        val edit = assertIs<LetterEdit.Run>(LetterEdits.delete(font, ref("B")))
        assertTrue("The letter built from it keeps its shape." in edit.said, edit.said)
        val built = font.after(edit.command).glyph(ref("built"))!!
        assertEquals(emptyList(), built.components)
        assertEquals(font.glyph(ref("built"))!!.contours, built.contours)
    }

    @Test
    fun theLastLetterGoesToTheOneBeforeItAndTheOnlyOneStays() {
        assertEquals(ref("C"), assertIs<LetterEdit.Run>(LetterEdits.delete(font, ref("built"))).then)
        val one = Fixtures.fontState(Fixtures.master(ufo = Fixtures.ufoProject(listOf("A"))))
        assertTrue("only letter" in refused(LetterEdits.delete(one, ref("A"))))
        assertTrue("no glyph named" in refused(LetterEdits.delete(font, ref("Z"))))
    }

    @Test
    fun anApprovedLetterIsUnlockedBeforeItGoesAndTheWeightIsNamed() {
        val approved = font.after(Approve(GlyphRef("bold", "A"), ApprovalOrigin.TRACE))
        assertEquals("It is marked as done in Bold. Unlock it first.", refused(LetterEdits.delete(approved, ref("A"))))
    }

    @Test
    fun aCharacterNamesTheLetterAndSaysWhatBringsItUp() {
        val edit = assertIs<LetterEdit.Run>(LetterEdits.rename(font, ref("A"), "é"))
        assertEquals(ref("eacute"), edit.then)
        assertEquals("A is eacute now. A reader gets it by typing é.", edit.said)
        val after = font.after(edit.command)
        for (weight in after.masters) {
            assertEquals(
                listOf(0xE9),
                weight.ufo.glyphs
                    .first { it.name == "eacute" }
                    .unicodes,
            )
            assertEquals(
                -30.0,
                weight.ufo.kerningInfo.kerning
                    .getValue("eacute")
                    .getValue("C"),
            )
        }
    }

    @Test
    fun anotherFormOfALetterIsTypedByNobodyAndAnyOtherNameKeepsItsCharacter() {
        val alternate = font.after(assertIs<LetterEdit.Run>(LetterEdits.rename(font, ref("A"), "A.alt")).command)
        assertEquals(emptyList(), alternate.glyph(ref("A.alt"))!!.unicodes)
        val named = font.after(assertIs<LetterEdit.Run>(LetterEdits.rename(font, ref("A"), "my-letter")).command)
        assertEquals(listOf('A'.code), named.glyph(ref("my-letter"))!!.unicodes)
    }

    @Test
    fun aNameOrACharacterThatIsTakenIsRefusedWithWhoHasIt() {
        assertEquals("The font has a B already.", refused(LetterEdits.rename(font, ref("A"), "B")))
        val odd = font.after(assertIs<LetterEdit.Run>(LetterEdits.rename(font, ref("B"), "my-letter")).command)
        assertTrue("my-letter is what a reader gets" in refused(LetterEdits.rename(odd, ref("A"), "B")))
        assertEquals("That is what it is called now.", refused(LetterEdits.rename(font, ref("A"), " A ")))
        assertEquals("Type a character or a name.", refused(LetterEdits.rename(font, ref("A"), "  ")))
        assertTrue("one word" in refused(LetterEdits.rename(font, ref("A"), "two words")))
    }

    @Test
    fun featuresThatStillSayTheOldNameArePointedOut() {
        val rules = font.after(SetFeatures("regular", "feature salt { sub A by A.alt; } salt;"))
        assertTrue("features still say A" in assertIs<LetterEdit.Run>(LetterEdits.rename(rules, ref("A"), "my-letter")).said)
        assertTrue("features" !in assertIs<LetterEdit.Run>(LetterEdits.rename(rules, ref("B"), "my-letter")).said)
    }

    @Test
    fun aDeletedLetterThatFeaturesNameIsPointedOutToo() {
        val rules = font.after(SetFeatures("regular", "feature salt { sub A by B; } salt;"))
        assertTrue("features still say A" in assertIs<LetterEdit.Run>(LetterEdits.delete(rules, ref("A"))).said)
        assertTrue("features" !in assertIs<LetterEdit.Run>(LetterEdits.delete(rules, ref("C"))).said)
    }

    @Test
    fun whatAFontSourceSaysOfALetterByNameFollowsItOrGoesWithIt() {
        val lib =
            PlistValue.PDict(
                listOf(
                    "com.other.tool" to PlistValue.PArray(listOf(PlistValue.PString("A"))),
                    "public.postscriptNames" to PlistValue.PDict(listOf("A" to PlistValue.PString("uni0041"))),
                    "public.skipExportGlyphs" to PlistValue.PArray(listOf(PlistValue.PString("A"), PlistValue.PString("B"))),
                ),
            )
        val told =
            font.copy(
                masters =
                    font.masters.map {
                        it.copy(
                            ufo =
                                it.ufo.copy(
                                    lib =
                                        it.ufo.lib
                                            .copy(other = lib),
                                ),
                        )
                    },
            )

        fun FontState.skipped() = masters.map { it.ufo.lib.other["public.skipExportGlyphs"] }
        val renamed = told.after(RenameGlyph(ref("A"), "my-letter"))
        val names = PlistValue.PArray(listOf(PlistValue.PString("my-letter"), PlistValue.PString("B")))
        assertEquals(listOf<PlistValue?>(names, names), renamed.skipped())
        val first =
            renamed.masters
                .first()
                .ufo.lib.other
        assertEquals(PlistValue.PDict(listOf("my-letter" to PlistValue.PString("uni0041"))), first["public.postscriptNames"])
        assertEquals(lib["com.other.tool"], first["com.other.tool"], "another tool's own keys are not read, and not touched")

        val without = told.after(RemoveGlyph(ref("A")))
        val left = PlistValue.PArray(listOf(PlistValue.PString("B")))
        assertEquals(listOf<PlistValue?>(left, left), without.skipped())
        assertEquals(
            PlistValue.PDict(emptyList()),
            without.masters
                .first()
                .ufo.lib.other["public.postscriptNames"],
        )
    }
}
