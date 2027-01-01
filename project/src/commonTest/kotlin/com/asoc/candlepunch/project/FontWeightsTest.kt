// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo
import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.font.weights.MatchProblem
import com.asoc.candlepunch.core.font.weights.readDesignspace
import com.asoc.candlepunch.core.font.weights.weightClass
import com.asoc.candlepunch.core.font.weights.withWeightClass
import com.asoc.candlepunch.core.geometry.ContourPoint
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.GlyphComponent
import com.asoc.candlepunch.core.geometry.Point
import com.asoc.candlepunch.core.geometry.placedContours
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A font with several weights: what every weight shares, what each has for itself, whether they match, and what lies between them. */
class FontWeightsTest {
    private val regular = Fixtures.master()
    private val bold = FontWeights.copyOf(Fixtures.fontState(regular), regular, 700, "Fixture-Bold.ufo")
    private val two = Fixtures.fontState(regular).after(AddMaster(bold))

    @Test
    fun aNewWeightStartsAsTheOneItIsMadeFromAndIsNamedForItself() {
        assertEquals("Bold", bold.styleName)
        assertEquals("bold", bold.id)
        assertEquals("Bold", bold.ufo.fontInfo.styleName)
        assertEquals(700, bold.ufo.fontInfo.weightClass)
        assertEquals(regular.ufo.glyphs, bold.ufo.glyphs)
        assertEquals(listOf("regular", "bold"), two.masters.map { it.id })
        assertEquals(regular.ufo.glyphs.size, two.letterCount(), "a letter in two weights is one letter")
        assertEquals("regular", two.defaultMaster?.id)
        assertTrue(FontWeights.match(two.masters[0], two.masters[1]).blends)
        assertEquals(listOf(100, 200, 300, 500, 600, 800, 900), FontWeights.toAdd(two))
        val leaning = regular.copy(styleName = "Italic", ufo = regular.ufo.copy(fontInfo = regular.ufo.fontInfo.copy(styleName = "Italic")))
        assertEquals("Bold Italic", FontWeights.copyOf(Fixtures.fontState(leaning), leaning, 700, "x.ufo").styleName)
    }

    @Test
    fun aBuildGetsTheFileThatTiesTheWeightsTogether() {
        val (path, text) = checkNotNull(FontWeights.designspaceOf(two, "A project"))
        assertTrue(path.endsWith(".designspace") && '/' !in path, path)
        val space = checkNotNull(readDesignspace(text))
        assertEquals(two.masters.map { it.path }, space.sources.map { it.filename })
        assertEquals(listOf(400.0, 700.0), space.sources.map { it.weight })
        assertEquals(400.0, space.defaultWeight)
        assertNull(FontWeights.designspaceOf(Fixtures.fontState(regular), "A project"), "one weight needs none")
    }

    @Test
    fun theWeightsAreKeptLightestFirstAndNoneTwice() {
        val light = FontWeights.copyOf(Fixtures.fontState(regular), regular, 300, "Fixture-Light.ufo")
        assertEquals(listOf("light", "regular", "bold"), two.after(AddMaster(light)).masters.map { it.id })
        assertIs<Refusal.Invalid>(two.refusal(AddMaster(bold.copy(id = "heavy", path = "Fixture-Heavy.ufo"))))
        assertTrue("a weight kept as" in two.refusal(AddMaster(light.copy(path = "fixture-BOLD.ufo"))).message, "a weight is not a glyph")
    }

    @Test
    fun aFontThatBeganAsAnotherWeightGetsARegularAndCanOpenOnIt() {
        val style = regular.ufo.fontInfo.copy(styleName = "Light")
        val began = Fixtures.fontState(regular.copy(styleName = "Light", ufo = regular.ufo.copy(fontInfo = style.withWeightClass(300))))
        val added = FontWeights.copyOf(began, began.masters.single(), 400, "Second.ufo")
        assertEquals("regular-2" to "Regular", added.id to added.styleName)
        val both = began.after(AddMaster(added))
        assertEquals(listOf("Light", "Regular"), both.masters.map { it.styleName })
        assertTrue("another weight first" in both.refusal(RemoveMaster("regular")).message)
        val opens = both.after(OpenOnWeight("regular-2"))
        assertEquals("Regular", opens.defaultMaster?.styleName)
        assertEquals(1, opens.masters.count { it.isDefault })
        assertEquals(400.0, readDesignspace(checkNotNull(FontWeights.designspaceOf(opens, "A project")).second)?.defaultWeight)
        assertEquals(listOf("Regular"), opens.after(RemoveMaster("regular")).masters.map { it.styleName })
    }

    @Test
    fun anItalicIsNoWeightOfAnUprightFont() {
        val one = Fixtures.fontState(regular)
        val italic = bold.ufo.copy(fontInfo = bold.ufo.fontInfo.copy(styleName = "Bold Italic"))
        assertTrue("an italic and this font is upright" in FontWeights.whyNotAWeight(one, italic).orEmpty())
        val leaning = regular.copy(styleName = "Italic", ufo = regular.ufo.copy(fontInfo = regular.ufo.fontInfo.copy(styleName = "Italic")))
        assertTrue("upright and this font is an italic" in FontWeights.whyNotAWeight(Fixtures.fontState(leaning), bold.ufo).orEmpty())
        assertNull(FontWeights.whyNotAWeight(Fixtures.fontState(leaning), italic))
    }

    @Test
    fun callingAWeightByAnotherNameMovesItAndNeverOntoAnother() {
        fun UfoFontInfo.string(key: String) = (other.toMap()[key] as? PlistValue.PString)?.value
        val named =
            regular.ufo.fontInfo.copy(
                familyName = "Tide",
                postscriptFontName = "Tide-Regular",
                other =
                    listOf(
                        "postscriptFullName" to PlistValue.PString("Tide Regular"),
                        "styleMapFamilyName" to PlistValue.PString("Tide"),
                        "styleMapStyleName" to PlistValue.PString("regular"),
                    ),
            )
        val tide = regular.copy(ufo = regular.ufo.copy(fontInfo = named))
        val font = Fixtures.fontState(tide).let { it.after(AddMaster(FontWeights.copyOf(it, tide, 700, "Tide-Bold.ufo"))) }

        val light = FontWeights.restyled(named, "Light")
        assertEquals("Light" to 300, light.styleName to light.weightClass)
        assertEquals("Tide-Light", light.postscriptFontName)
        assertNull(light.string("styleMapStyleName"), "it would still say regular")
        assertEquals(300, FontWeights.restyled(light, "Poster").weightClass, "a name that is no weight leaves the weight alone")
        val moved = font.after(UpdateFontInfo("regular", light))
        assertEquals("Light" to 300, moved.master("regular")?.let { it.styleName to it.weight })
        val second700 = UpdateFontInfo("regular", FontWeights.restyled(named, "Bold"))
        assertEquals("Bold is already the weight 700.", font.refusal(second700).message)

        val surf = font.after(UpdateFontInfo("regular", FontName.called(named, "Surf")))
        val first = checkNotNull(surf.master("regular")).ufo.fontInfo
        assertEquals("Surf Regular" to "Surf", first.string("postscriptFullName") to first.string("styleMapFamilyName"))
        val second = checkNotNull(surf.master("bold")).ufo.fontInfo
        assertEquals("Surf" to "Surf-Bold", second.familyName to second.postscriptFontName)
    }

    @Test
    fun aWeightLeavesWithItsLettersApprovedOrNot() {
        val approved = two.after(Approve(GlyphRef("bold", "A"), ApprovalOrigin.DRAW))
        val left = approved.after(RemoveMaster("bold"))
        assertEquals(listOf("regular"), left.masters.map { it.id })
        assertTrue(left.locks.isEmpty())
        assertIs<Refusal.Invalid>(two.refusal(RemoveMaster("regular")))
    }

    @Test
    fun aWeightOpenedFromAFileIsApproved() {
        val font = Fixtures.fontState(regular).after(AddMaster(bold, ApprovalOrigin.IMPORT))
        assertEquals(setOf("A", "B", "C"), font.locks.keys.mapTo(HashSet()) { it.glyph })
        assertIs<Refusal.Locked>(font.refusal(RemoveGlyph(GlyphRef("regular", "A"))))
    }

    @Test
    fun aFileBecomesAWeightOnlyOfItsOwnFont() {
        val one = Fixtures.fontState(regular)
        val drawn = bold.ufo.copy(fontInfo = bold.ufo.fontInfo.copy(versionMajor = 9, copyright = null))
        assertNull(FontWeights.whyNotAWeight(one, drawn))
        val stranger = drawn.copy(fontInfo = drawn.fontInfo.copy(familyName = "Somebody Else"))
        assertTrue("not this font" in FontWeights.whyNotAWeight(one, stranger).orEmpty())
        assertTrue("already" in FontWeights.whyNotAWeight(one, regular.ufo).orEmpty())
        val large = drawn.copy(fontInfo = drawn.fontInfo.copy(unitsPerEm = 2048))
        assertTrue("2048" in FontWeights.whyNotAWeight(one, large).orEmpty())

        val pairs = mapOf("A" to mapOf("B" to -30.0, "gone" to 5.0), "public.kern1.gone" to mapOf("A" to 1.0))
        val read = FontWeights.fromFile(one, drawn.copy(kerningInfo = drawn.kerningInfo.copy(kerning = pairs)), "x.ufo")
        assertEquals("bold" to "Bold", read.id to read.styleName)
        assertEquals(regular.ufo.fontInfo.copyright, read.ufo.fontInfo.copyright, "the family's facts are the family's")
        assertEquals(regular.ufo.fontInfo.versionMajor, read.ufo.fontInfo.versionMajor)
        assertEquals(
            mapOf("A" to mapOf("B" to -30.0)),
            read.ufo.kerningInfo.kerning,
            "a pair of something the font has not got is left out",
        )
        assertEquals(two.masters.map { it.id }, one.after(AddMaster(read)).masters.map { it.id })
    }

    @Test
    fun aWeightIsHeldAgainstTheOneTheFontOpensOn() {
        val black = FontWeights.copyOf(Fixtures.fontState(regular), regular, 900, "Fixture-Black.ufo")
        val three = two.after(AddMaster(black))
        assertEquals(listOf("bold", "regular", "regular"), three.masters.map { FontWeights.partnerOf(three, it)?.id })
        assertNull(FontWeights.partnerOf(Fixtures.fontState(regular), regular))
        assertEquals(listOf("regular", "regular", "bold"), listOf(300, 500, 800).map { FontWeights.nearest(two, it)?.id })
    }

    @Test
    fun aFewLettersBlendAsTheWholeFontDoes() {
        val wide = two.after(ReplaceOutline(GlyphRef("bold", "A"), listOf(Fixtures.squareContour(0, 0, 500, 700)), "Widen"))
        val few = FontWeights.only(wide, setOf("A"))
        assertEquals(listOf(listOf("A"), listOf("A")), few.masters.map { m -> m.ufo.glyphs.map { it.name } })
        assertEquals(
            FontWeights
                .at(wide, 550.0)!!
                .master.ufo.glyphs
                .first { it.name == "A" },
            FontWeights
                .at(few, 550.0)!!
                .master.ufo.glyphs
                .single(),
        )
    }

    @Test
    fun everyWeightHasTheSameLetters() {
        val accent = Glyph("mark", 0, listOf(Fixtures.squareContour(0, 700, 100, 800)))
        val wide = two.after(ReplaceOutline(GlyphRef("bold", "A"), listOf(Fixtures.squareContour(0, 0, 500, 700)), "Widen"))
        val marked = wide.after(AddGlyph("regular", accent))
        assertEquals(
            listOf("A", "B", "C", "mark"),
            marked.masters[1]
                .ufo.glyphs
                .map { it.name },
        )

        val parts = listOf(GlyphComponent("A"), GlyphComponent("mark", 200, 0))
        val regulars =
            marked.masters[0]
                .ufo.glyphs
                .associateBy { it.name }
        val built = Glyph("Amark", 500, placedContours(parts, regulars::get)!!, components = parts)
        val font = marked.after(AddGlyph("regular", built))
        assertEquals(
            500,
            font
                .glyph(GlyphRef("bold", "Amark"))!!
                .contours[0]
                .points
                .maxOf { it.point.x },
        )
        assertEquals(
            450,
            font
                .glyph(GlyphRef("regular", "Amark"))!!
                .contours[0]
                .points
                .maxOf { it.point.x },
        )

        val renamed = font.after(RenameGlyph(GlyphRef("bold", "B"), "Bee")).after(SetUnicodes(GlyphRef("regular", "Bee"), listOf(66)))
        assertEquals(listOf(66), renamed.glyph(GlyphRef("bold", "Bee"))!!.unicodes)
        assertNull(renamed.glyph(GlyphRef("regular", "B")))
        assertNull(renamed.after(RemoveGlyph(GlyphRef("regular", "C"))).glyph(GlyphRef("bold", "C")))
    }

    @Test
    fun theFamilyIsNamedOnceAndEachWeightForItself() {
        val info = regular.ufo.fontInfo
        val named = two.after(UpdateFontInfo("regular", info.copy(familyName = "Tide", ascender = 900, xHeight = 480, styleName = "Book")))
        val heavy = named.masters[1].ufo.fontInfo
        assertEquals("Tide", heavy.familyName)
        assertEquals(900, heavy.ascender)
        assertNull(heavy.xHeight)
        assertEquals("Bold", heavy.styleName)
        assertEquals(700, heavy.weightClass)
    }

    @Test
    fun groupsAndFeaturesAreTheFontsAndPairsAreTheWeights() {
        val groups = mapOf("public.kern1.round" to listOf("A", "B"))
        val font =
            two
                .after(SetKerning("bold", "A", "C", -30.0))
                .after(SetGroup("bold", "public.kern1.old", listOf("C")))
                .after(SetKerning("bold", "public.kern1.old", "C", -9.0))
                .after(ReplaceKerning("regular", groups, mapOf("public.kern1.round" to mapOf("C" to -20.0))))
                .after(SetFeatures("regular", "feature liga {} liga;"))
        val heavy = font.masters[1].ufo.kerningInfo
        assertEquals(groups, heavy.groups)
        assertEquals(mapOf("A" to mapOf("C" to -30.0)), heavy.kerning)
        assertEquals("feature liga {} liga;", heavy.features)
    }

    @Test
    fun aLetterThatNoLongerMatchesIsNamedAndLiningUpMendsWhatItCan() {
        val square = regular.ufo.glyphs[0].contours[0]
        val turned = square.copy(points = square.points.drop(6) + square.points.take(6))
        val font =
            two
                .after(ReplaceOutline(GlyphRef("bold", "A"), listOf(turned), "Turn"))
                .after(ReplaceOutline(GlyphRef("bold", "B"), listOf(square, Fixtures.squareContour(0, 0, 9, 9)), "Add"))
                .after(Approve(GlyphRef("bold", "A"), ApprovalOrigin.DRAW))
        val match = FontWeights.match(font.masters[0], font.masters[1])
        assertEquals(listOf("A", "B"), match.unmatched.map { it.glyph })
        assertEquals(listOf(true, false), match.unmatched.map { it.linesUp })
        assertEquals(listOf<MatchProblem>(MatchProblem.ShapeCount(1, 2)), match.unmatched[1].problems)
        assertFalse(match.blends)

        val mended = font.after(LineUpOutlines("bold", "regular"))
        assertEquals(square, mended.glyph(GlyphRef("bold", "A"))!!.contours[0])
        assertEquals(LockState.LOCKED, mended.locks.getValue(GlyphRef("bold", "A")).state)
        assertEquals(mended.glyph(GlyphRef("bold", "A")), mended.locks.getValue(GlyphRef("bold", "A")).approved)
        assertEquals(listOf("B"), FontWeights.match(mended.masters[0], mended.masters[1]).unmatched.map { it.glyph })
    }

    @Test
    fun betweenTwoWeightsEveryPointIsBetween() {
        val font =
            two
                .after(ReplaceOutline(GlyphRef("bold", "A"), listOf(Fixtures.squareContour(10, 0, 550, 700)), "Widen"))
                .after(ReplaceOutline(GlyphRef("bold", "B"), listOf(Fixtures.squareContour(), Fixtures.squareContour(0, 0, 9, 9)), "Add"))
        val half = FontWeights.at(font, 550.0)!!
        assertEquals("550", half.master.styleName)
        assertEquals(
            Point(30, 0),
            half.master.ufo.glyphs[0]
                .contours[0]
                .points[0]
                .point,
        )
        assertEquals(listOf("B"), half.held)
        assertEquals(font.masters[1], FontWeights.at(font, 700.0)!!.master)
        assertEquals(font.masters[1], FontWeights.at(font, 900.0)!!.master)
        assertEquals(font.masters[0], FontWeights.at(font, 100.0)!!.master)
    }

    @Test
    fun aPairOneWeightLeavesToItsGroupsIsBlendedFromThere() {
        val groups = mapOf("public.kern1.a" to listOf("A"))
        val light = regular.copy(ufo = regular.ufo.copy(kerningInfo = UfoKerning(groups, mapOf("public.kern1.a" to mapOf("B" to -20.0)))))
        val heavy = bold.copy(ufo = bold.ufo.copy(kerningInfo = UfoKerning(groups, mapOf("A" to mapOf("B" to -40.0)))))
        val half = FontWeights.at(FontState(listOf(light, heavy), emptyMap()), 550.0)!!.master
        assertEquals(-30.0, KerningTable(half.ufo.kerningInfo).value("A", "B"))
    }

    @Test
    fun severalWeightsAreSavedAndOpenedAgain() =
        runTest {
            val store = InMemoryProjectStore("p", mapOf())
            val spec = NewProjectSpec("Fixture", Brief(BriefSource.BLANK), listOf("Latn"), listOf(NewMaster(ufo = Fixtures.ufoProject())))
            val session = assertIs<CreateResult.Created>(ProjectSession.create(store, spec, Fixtures.env(backgroundScope))).session
            assertEquals("Fixture-Bold.ufo", session.freeMasterPath("Bold"))
            assertEquals("Fixture-Regular-2.ufo", session.freeMasterPath("Regular"))
            session.execute(AddMaster(bold))
            session.openMaster("bold")
            session.openMaster("nothing")
            assertEquals("bold", session.openMaster.value)
            // Bent in Regular alone: the straight side of Bold is written as a curve too.
            val bent =
                Fixtures.squareContour().let { c ->
                    c.copy(
                        points =
                            c.points.toMutableList().also {
                                it[1] =
                                    it[1].copy(point = Point(200, -9))
                            },
                    )
                }
            session.execute(ReplaceOutline(GlyphRef("regular", "A"), listOf(bent), "Bend"))
            session.flush()
            assertEquals(1, curvesOf(store, "Fixture-Bold.ufo/glyphs/A_.glif"))
            session.execute(ReplaceOutline(GlyphRef("regular", "A"), listOf(Fixtures.squareContour()), "Straighten"))
            session.flush()
            assertEquals(0, curvesOf(store, "Fixture-Bold.ufo/glyphs/A_.glif"))
            session.close()

            val opened = assertIs<OpenResult.Opened>(ProjectSession.open(store, Fixtures.env(backgroundScope))).session
            assertEquals(
                listOf("regular", "bold"),
                opened.state.value.font.masters
                    .map { it.id },
            )
            assertEquals("regular", opened.openMaster.value)
            opened.execute(RemoveMaster("bold"))
            opened.flush()
            assertTrue(store.list().none { it.startsWith("Fixture-Bold.ufo/") })
            assertTrue(opened.undo())
            opened.flush()
            assertTrue("Fixture-Bold.ufo/glyphs/A_.glif" in store.list())
            opened.close()
        }

    private suspend fun curvesOf(
        store: ProjectStore,
        path: String,
    ): Int = Regex("type=\"curve\"").findAll(store.read(path)!!.decodeToString()).count()

    private fun FontState.after(command: FontCommand): FontState {
        val (result, font) = FontCommandEngine.applyWithState(this, command, Fixtures.EPOCH)
        assertIs<EditResult.Applied>(result, "$command: $result")
        return font
    }

    private fun FontState.refusal(command: FontCommand): Refusal =
        assertIs<EditResult.Refused>(FontCommandEngine.applyWithState(this, command, Fixtures.EPOCH).first).refusal

    @Test
    fun aCopiedWeightSaysWhichLettersNobodyHasDrawnInIt() {
        val regular =
            Fixtures
                .fontState()
                .masters
                .first()
                .copy(isDefault = true)
        val bold = FontWeights.copyOf(Fixtures.fontState(regular), regular, 700, "Bold.ufo")
        val drawn =
            regular.ufo.glyphs
                .filter { it.contours.isNotEmpty() && it.components.isEmpty() }
                .map { it.name }
        val copy = checkNotNull(FontWeights.stillCopied(FontState(listOf(regular, bold), emptyMap()), bold))
        assertTrue(copy.all)
        assertEquals(drawn, copy.letters)
        assertNull(FontWeights.stillCopied(FontState(listOf(regular, bold), emptyMap()), regular))
        val (first, rest) = bold.ufo.glyphs.partition { it.name == drawn.first() }

        fun List<Glyph>.with(change: (Int, ContourPoint) -> ContourPoint): List<Glyph> =
            map { g -> g.copy(contours = g.contours.map { c -> c.copy(points = c.points.mapIndexed(change)) }) }
        val shifted = first.with { _, p -> p.copy(point = p.point.copy(x = p.point.x + 9)) }
        val spaced = bold.copy(ufo = bold.ufo.copy(glyphs = shifted + rest))
        assertEquals(
            true,
            FontWeights.stillCopied(FontState(listOf(regular, spaced), emptyMap()), spaced)?.all,
            "room at the side is no drawing",
        )
        val moved = first.with { i, p -> if (i == 0) p.copy(point = p.point.copy(x = p.point.x + 9)) else p }
        val begun = bold.copy(ufo = bold.ufo.copy(glyphs = moved + rest))
        val left = FontWeights.stillCopied(FontState(listOf(regular, begun), emptyMap()), begun)
        assertEquals(drawn.drop(1), left?.letters)
        assertEquals(false, left?.all)
    }
}
