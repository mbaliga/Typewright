// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCREENS_V1 §9.1 "Three sizes each": which layout the launcher shows at the sizes Android 12 and
 * later really give a widget. The sizes are Android's own sizing table for a typical phone: in
 * portrait a widget n cells wide and m rows high gets about (73n − 16) × (118m − 16) dp, in
 * landscape about (142n − 15) × (66m − 15) dp.
 */
class WidgetSizesTest {
    private fun portrait(
        cells: Int,
        rows: Int,
    ) = SizeDp(73f * cells - 16f, 118f * rows - 16f)

    private fun landscape(
        cells: Int,
        rows: Int,
    ) = SizeDp(142f * cells - 15f, 66f * rows - 15f)

    private fun sizeAt(
        kind: WidgetKind,
        at: SizeDp,
    ) = WidgetSizes.sizeFor(kind, at.width, at.height)

    private val projectWidgets = WidgetKind.entries - WidgetKind.SHORTCUTS

    @Test
    fun inPortraitTwoCellsAreSmallFourByTwoIsMediumAndFourByThreeIsLarge() {
        for (kind in projectWidgets) {
            assertEquals(WidgetSize.SMALL, sizeAt(kind, portrait(2, 1)), "$kind at 2×1")
            assertEquals(WidgetSize.SMALL, sizeAt(kind, portrait(2, 2)), "$kind at 2×2")
            assertEquals(WidgetSize.SMALL, sizeAt(kind, portrait(4, 1)), "$kind at 4×1")
            assertEquals(WidgetSize.MEDIUM, sizeAt(kind, portrait(3, 2)), "$kind at 3×2")
            assertEquals(WidgetSize.MEDIUM, sizeAt(kind, portrait(4, 2)), "$kind at 4×2")
            assertEquals(WidgetSize.LARGE, sizeAt(kind, portrait(4, 3)), "$kind at 4×3")
            assertEquals(WidgetSize.LARGE, sizeAt(kind, portrait(5, 4)), "$kind at 5×4")
        }
    }

    @Test
    fun shortcutsShowThreePadsFromFourCellsInOneRowAndTheirLinesFromTwoRows() {
        val kind = WidgetKind.SHORTCUTS
        assertEquals(WidgetSize.SMALL, sizeAt(kind, portrait(2, 1)))
        // Three cells can't hold WORKBOOK in a pad: it stays one RESUME pad rather than squeezing three.
        assertEquals(WidgetSize.SMALL, sizeAt(kind, portrait(3, 1)))
        assertEquals(WidgetSize.MEDIUM, sizeAt(kind, portrait(4, 1)))
        assertEquals(WidgetSize.LARGE, sizeAt(kind, portrait(4, 2)))
        // A landscape row is about 51 dp: the pads are 48 dp and Shortcuts has no top or bottom padding.
        assertEquals(WidgetSize.MEDIUM, sizeAt(kind, landscape(4, 1)))
    }

    @Test
    fun inLandscapeALayoutIsChosenOnlyWhereItFits() {
        // Landscape rows are short: a 4×2 is about 553 × 117 dp, a 4×3 about 553 × 183 dp.
        assertEquals(WidgetSize.SMALL, sizeAt(WidgetKind.APPROVED, landscape(4, 2)))
        assertEquals(WidgetSize.MEDIUM, sizeAt(WidgetKind.APPROVED, landscape(4, 3)))
        assertEquals(WidgetSize.MEDIUM, sizeAt(WidgetKind.SAVED, landscape(4, 2)))
        assertEquals(WidgetSize.SMALL, sizeAt(WidgetKind.RECENTS, landscape(4, 2)))
        assertEquals(WidgetSize.MEDIUM, sizeAt(WidgetKind.LINEAGES, landscape(4, 2)))
    }

    @Test
    fun everyLayoutStartsWhereItsContentFits() {
        for (kind in WidgetKind.entries) {
            for ((size, start) in WidgetSizes.breakpoints(kind)) {
                if (size == WidgetSize.SMALL && kind != WidgetKind.SHORTCUTS) continue // small is also the fallback below every start
                val needed = WidgetSizes.contentHeight(kind, size)
                assertTrue(start.height >= needed, "$kind $size starts at ${start.height} dp but needs $needed dp")
            }
            // Small must fit a portrait row of cells, where most small widgets sit.
            val small = WidgetSizes.contentHeight(kind, WidgetSize.SMALL)
            assertTrue(small <= portrait(2, 1).height, "$kind small needs $small dp")
        }
    }

    @Test
    fun recentProjectsRowsAreFullTouchTargets() {
        // Three 48 dp rows under the label, and five plus the "more" line, each inside its frame.
        assertTrue(WidgetSizes.breakpoints(WidgetKind.RECENTS).getValue(WidgetSize.MEDIUM).height >= 24f + 16f + 3 * 48f)
        assertTrue(WidgetSizes.breakpoints(WidgetKind.RECENTS).getValue(WidgetSize.LARGE).height >= 24f + 16f + 5 * 48f + 22f)
    }

    @Test
    fun belowTheSmallestLayoutTheWidgetStillShowsItsSummary() {
        assertEquals(WidgetSize.SMALL, WidgetSizes.sizeFor(WidgetKind.APPROVED, 40f, 40f))
    }

    @Test
    fun everyWidgetHasThreeNestedSizes() {
        for (kind in WidgetKind.entries) {
            val sizes = WidgetSizes.breakpoints(kind)
            assertEquals(WidgetSize.entries.toSet(), sizes.keys, "$kind")
            val ordered = WidgetSize.entries.map { sizes.getValue(it) }
            for ((smaller, larger) in ordered.zipWithNext()) {
                assertTrue(smaller.width <= larger.width && smaller.height <= larger.height, "$kind: $smaller then $larger")
                assertTrue(smaller != larger, "$kind: two sizes start at $smaller")
            }
        }
    }

    @Test
    fun aSmallLayoutTakesTheShapeOfItsFrame() {
        for (kind in projectWidgets) {
            assertEquals(SmallShape.NARROW, WidgetSizes.layoutFor(kind, 130f, 102f).shape, "$kind at 2×1")
            assertEquals(SmallShape.NARROW, WidgetSizes.layoutFor(kind, 130f, 220f).shape, "$kind at 2×2")
            assertEquals(SmallShape.ROW, WidgetSizes.layoutFor(kind, 276f, 102f).shape, "$kind at 4×1")
            assertEquals(SmallShape.STRIP, WidgetSizes.layoutFor(kind, 269f, 51f).shape, "$kind in one landscape row")
            assertEquals(null, WidgetSizes.layoutFor(kind, 276f, 220f).shape, "$kind at 4×2")
        }
    }

    @Test
    fun everyLayoutHasItsOwnStart() {
        // The launcher's map is keyed by size and takes at most sixteen entries.
        for (kind in WidgetKind.entries) {
            for (scale in listOf(0.85f, 1f, 1.3f, 1.5f, 2f)) {
                val starts = WidgetSizes.layouts(kind, scale).map { it.start }
                assertEquals(starts.size, starts.toSet().size, "$kind at $scale")
                assertTrue(starts.size <= 16, "$kind at $scale")
            }
        }
    }

    @Test
    fun atLargerTextALayoutThatNoLongerFitsGivesWayToASmallerOne() {
        for (kind in WidgetKind.entries) {
            for (scale in listOf(1f, 1.15f, 1.3f, 1.5f)) {
                for (at in listOf(portrait(4, 2), portrait(4, 3))) {
                    val picked = WidgetSizes.layoutFor(kind, at.width, at.height, scale)
                    assertTrue(picked.size != WidgetSize.SMALL, "$kind is small at $at and $scale")
                    val needed = WidgetSizes.contentHeight(kind, picked.size, scale)
                    assertTrue(needed <= at.height, "$kind ${picked.size} needs $needed dp at $at and $scale")
                }
            }
        }
    }

    @Test
    fun lineagesShowsItsWholeCaptionAtFourByTwo() {
        val at = portrait(4, 2)
        assertEquals(7, WidgetSizes.layoutFor(WidgetKind.LINEAGES, at.width, at.height).captionLines)
        val low = landscape(4, 2)
        assertEquals(2, WidgetSizes.layoutFor(WidgetKind.LINEAGES, low.width, low.height).captionLines)
    }

    @Test
    fun approvedPutsItsLabelAboveACountTooLongToSitBeside() {
        assertFalse(WidgetSizes.approvedLabelAbove("52 / 338".length, null, 1f))
        assertTrue(WidgetSizes.approvedLabelAbove("52 / 338".length, SmallShape.NARROW, 1f))
        assertTrue(WidgetSizes.approvedLabelAbove("1,204 / 2,676".length, null, 1f))
        assertTrue(WidgetSizes.approvedLabelAbove("52 / 338".length, null, 1.5f))
    }

    @Test
    fun aNarrowLineCountNeverBreaksAWord() {
        assertEquals(1, WidgetSizes.narrowLines("Blackletter"))
        assertEquals(2, WidgetSizes.narrowLines("Not confirmed"))
        assertEquals(3, WidgetSizes.narrowLines("No project open"))
        assertEquals(3, WidgetSizes.narrowLines("Couldn't read the project's widget data"))
    }
}
