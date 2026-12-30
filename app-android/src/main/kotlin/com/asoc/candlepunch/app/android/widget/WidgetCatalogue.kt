// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android.widget

/** The six home-screen widgets of docs/SCREENS_V1.md §9.2, W1 to W6 in order. */
enum class WidgetKind {
    APPROVED,
    SAVED,
    RECENTS,
    WORKBOOK,
    LINEAGES,
    SHORTCUTS,
}

/** A widget's layout size (SCREENS_V1 §9.1 "Three sizes each"). */
enum class WidgetSize {
    SMALL,
    MEDIUM,
    LARGE,
}

/**
 * How a small layout fills its frame: two cells hold two short lines, a sideways row (about 51 dp
 * tall) holds one line, and four cells in one portrait row hold a label over a line.
 */
enum class SmallShape {
    NARROW,
    STRIP,
    ROW,
}

/** A width and height in dp. */
data class SizeDp(
    val width: Float,
    val height: Float,
)

/**
 * One entry of the size-to-layout map a provider hands the launcher: [size]'s layout from [start].
 * [shape] is set on small layouts, [captionLines] on Lineages' medium and large ones.
 */
data class WidgetLayout(
    val size: WidgetSize,
    val start: SizeDp,
    val shape: SmallShape? = null,
    val captionLines: Int = 0,
)

/**
 * Where each size starts, per widget (SCREENS_V1 §9.1 "Three sizes each"). On Android 12 and
 * later the launcher shows the largest layout whose start fits the space the widget really has, so
 * these are the keys of the size-to-layout map each provider hands it.
 *
 * Each start is at least as tall as its layout's content at font scale 1 ([contentHeight]), so the
 * layout the launcher picks fits its frame. Above that, medium never starts higher than a typical
 * portrait 4×2 (about 276 × 220 dp) and large never lower than [LARGE_FROM], so a 4×2 shows medium
 * and a 4×3 (about 276 × 337 dp) shows large, as the sizes are meant to go. At a larger font scale
 * the starts grow with the text, so a layout that no longer fits gives way to the one below it.
 */
object WidgetSizes {
    /** Below this width every widget but Shortcuts shows its small layout: under three cells. */
    private const val WIDE_FROM = 180f

    /** The lowest medium start: one row of cells (about 102 dp in portrait) stays small. */
    private const val MEDIUM_FROM = 110f

    /** The lowest large start: two rows of cells (about 220 dp in portrait) stay medium. */
    private const val LARGE_FROM = 250f

    /** Shortcuts' three pads need this width: three 75 dp blocks, two 8 dp gaps and the frame's sides. */
    private const val PADS_FROM = 270f

    /** Every widget's smallest width: the two cells it resizes down to. */
    private const val SMALL_FROM = 110f

    /** The lowest start of a small layout with a label over its line; anything flatter is one line. */
    private const val ROW_FROM = 70f

    /** How many lines Lineages' caption takes on medium, as the frame grows; the longest caption needs seven at three cells. */
    private val MEDIUM_CAPTION_LINES = (2..7).toList()
    private const val LARGE_CAPTION_LINES = 5

    /** The size at which each of [kind]'s layouts starts, on a phone whose text is [fontScale] times its usual size. */
    fun breakpoints(
        kind: WidgetKind,
        fontScale: Float = 1f,
    ): Map<WidgetSize, SizeDp> {
        fun needed(size: WidgetSize) = contentHeight(kind, size, fontScale)
        return if (kind == WidgetKind.SHORTCUTS) {
            mapOf(
                WidgetSize.SMALL to SizeDp(SMALL_FROM, needed(WidgetSize.SMALL)),
                WidgetSize.MEDIUM to SizeDp(PADS_FROM, needed(WidgetSize.MEDIUM)),
                WidgetSize.LARGE to SizeDp(PADS_FROM, maxOf(MEDIUM_FROM, roundUp(needed(WidgetSize.LARGE)))),
            )
        } else {
            mapOf(
                WidgetSize.SMALL to SizeDp(SMALL_FROM, SMALL_HEIGHT),
                WidgetSize.MEDIUM to SizeDp(WIDE_FROM, maxOf(MEDIUM_FROM, roundUp(needed(WidgetSize.MEDIUM)))),
                WidgetSize.LARGE to SizeDp(WIDE_FROM, maxOf(LARGE_FROM, roundUp(needed(WidgetSize.LARGE)))),
            )
        }
    }

    /**
     * Every layout [kind] hands the launcher: the three sizes of [breakpoints], with small in its
     * three shapes and, for Lineages, medium with a longer caption where the frame is taller.
     */
    fun layouts(
        kind: WidgetKind,
        fontScale: Float = 1f,
    ): List<WidgetLayout> {
        val starts = breakpoints(kind, fontScale)
        val small = starts.getValue(WidgetSize.SMALL)
        val medium = starts.getValue(WidgetSize.MEDIUM)
        val large = WidgetLayout(WidgetSize.LARGE, starts.getValue(WidgetSize.LARGE), captionLines = LARGE_CAPTION_LINES)
        if (kind == WidgetKind.SHORTCUTS) {
            return listOf(WidgetLayout(WidgetSize.SMALL, small), WidgetLayout(WidgetSize.MEDIUM, medium), large)
        }
        val rowFrom = maxOf(ROW_FROM, roundUp(contentHeight(kind, WidgetSize.SMALL, fontScale)))
        val smalls =
            listOf(
                WidgetLayout(WidgetSize.SMALL, small, SmallShape.NARROW),
                WidgetLayout(WidgetSize.SMALL, SizeDp(WIDE_FROM, SMALL_HEIGHT), SmallShape.STRIP),
                WidgetLayout(WidgetSize.SMALL, SizeDp(WIDE_FROM, rowFrom), SmallShape.ROW),
            )
        val mediums =
            if (kind == WidgetKind.LINEAGES) {
                MEDIUM_CAPTION_LINES.map { lines ->
                    val more = (lines - MEDIUM_CAPTION_LINES.first()) * BODY * fontScale
                    WidgetLayout(WidgetSize.MEDIUM, SizeDp(medium.width, medium.height + roundUp(more)), captionLines = lines)
                }
            } else {
                listOf(WidgetLayout(WidgetSize.MEDIUM, medium))
            }
        return smalls + mediums + large
    }

    /** The layout the launcher picks from [layouts] at [widthDp] × [heightDp]: of those that fit, the one closest in size. */
    fun layoutFor(
        kind: WidgetKind,
        widthDp: Float,
        heightDp: Float,
        fontScale: Float = 1f,
    ): WidgetLayout {
        val all = layouts(kind, fontScale)
        return all
            .filter { it.start.width <= widthDp && it.start.height <= heightDp }
            .minByOrNull {
                val dx = widthDp - it.start.width
                val dy = heightDp - it.start.height
                dx * dx + dy * dy
            } ?: all.first()
    }

    /**
     * Whether W1's label must sit above its count: always at two cells, and elsewhere when
     * [valueLength] characters of mono 22 sp and the label don't fit side by side at four cells.
     */
    fun approvedLabelAbove(
        valueLength: Int,
        shape: SmallShape?,
        fontScale: Float,
    ): Boolean = shape == SmallShape.NARROW || (valueLength * NUMBER_CHAR + APPROVED_LABEL) * fontScale + 8f > FOUR_CELLS_INSIDE

    /** The lines [text] may take in a two-cell layout: up to three, but never more than its words, so no word is broken. */
    fun narrowLines(text: String): Int = minOf(3, 1 + text.trim().count { it == ' ' })

    /** The layout the launcher picks for [kind] at [widthDp] × [heightDp]: the largest that fits, else small. */
    fun sizeFor(
        kind: WidgetKind,
        widthDp: Float,
        heightDp: Float,
    ): WidgetSize =
        breakpoints(kind)
            .filter { (_, start) -> start.width <= widthDp && start.height <= heightDp }
            .keys
            .maxByOrNull { it.ordinal } ?: WidgetSize.SMALL

    /**
     * The height in dp, at [fontScale], of [kind]'s [size] layout with every optional part shown
     * and every text at its line limit: the frame's padding plus its parts, top to bottom, as
     * `res/layout/widget_*.xml` stacks them. A line includes Android's font padding.
     */
    fun contentHeight(
        kind: WidgetKind,
        size: WidgetSize,
        fontScale: Float = 1f,
    ): Float {
        val label = LABEL * fontScale
        val title = TITLE * fontScale
        val body = BODY * fontScale
        val number = NUMBER * fontScale
        val state = STATE * fontScale
        val asOf = GAP + label // the as-of line under its gap
        return when (kind) {
            WidgetKind.APPROVED -> {
                val head = title + 2f + label + number + GAP + BAR
                FRAME +
                    when (size) {
                        WidgetSize.SMALL -> label + number + GAP + BAR
                        WidgetSize.MEDIUM -> head + GAP + body + asOf
                        WidgetSize.LARGE -> head + 3 * (GAP + body) + asOf
                    }
            }

            WidgetKind.SAVED -> {
                val head = title + 4f + state + asOf
                FRAME +
                    when (size) {
                        WidgetSize.SMALL -> 2 * state
                        WidgetSize.MEDIUM -> head
                        WidgetSize.LARGE -> head + GAP + 4 * body
                    }
            }

            WidgetKind.RECENTS -> {
                val row = maxOf(TOUCH, title + label)
                FRAME +
                    when (size) {
                        WidgetSize.SMALL -> label + maxOf(TOUCH, title)
                        WidgetSize.MEDIUM -> label + 3 * row
                        WidgetSize.LARGE -> label + 5 * row + GAP + label
                    }
            }

            WidgetKind.WORKBOOK -> {
                val medium = label + 2f + 2 * title + STRIP + GAP + label + asOf
                FRAME +
                    when (size) {
                        WidgetSize.SMALL -> label + 2f + title
                        WidgetSize.MEDIUM -> medium
                        WidgetSize.LARGE -> medium + GAP + 2 * body + CHECKS + 5 * label + GAP + label
                    }
            }

            WidgetKind.LINEAGES -> {
                val head = label + 2f + title
                FRAME +
                    when (size) {
                        WidgetSize.SMALL -> title
                        WidgetSize.MEDIUM -> head + GAP + MEDIUM_CAPTION_LINES.first() * body
                        WidgetSize.LARGE -> head + GAP + LARGE_CAPTION_LINES * body + GAP + 2 * label + GAP + 2 * body + GAP + label
                    }
            }

            // Small and medium Shortcuts have no top or bottom padding, so a one-row widget keeps its 48 dp pads.
            WidgetKind.SHORTCUTS -> {
                when (size) {
                    WidgetSize.SMALL, WidgetSize.MEDIUM -> TOUCH
                    WidgetSize.LARGE -> PADS_FRAME + 3 * maxOf(TOUCH, 2 * PAD_LINE * fontScale) + 2 * GAP
                }
            }
        }
    }

    private fun roundUp(dp: Float): Float = kotlin.math.ceil(dp / 5f) * 5f

    // Parts, in dp at font scale 1 (SCREENS_V1 §9.1 "Type"; res/values/widget_dimens.xml).
    private const val FRAME = 24f // 12 dp top and bottom
    private const val LABEL = 16f // a line of mono 12 sp
    private const val TITLE = 20f // a line of sans 15 sp
    private const val BODY = 20f // a line of sans 14 sp at 1.2 spacing
    private const val NUMBER = 29f // mono 22 sp
    private const val STATE = 24f // sans 18 sp
    private const val TOUCH = 48f // a tappable row or pad
    private const val GAP = 6f
    private const val BAR = 4f
    private const val STRIP = 8f + 14f // the Workbook strip under its 8 dp gap
    private const val CHECKS = 4f + 4 * 2f // the gaps around up to five check lines: 4 dp above, 2 dp between
    private const val PADS_FRAME = 16f // large Shortcuts: 8 dp top and bottom
    private const val PAD_LINE = 17f // a line of sans 14 sp at single spacing

    // Widths, in dp at font scale 1.
    private const val NUMBER_CHAR = 13.2f // a character of mono 22 sp
    private const val APPROVED_LABEL = 71f // APPROVED in mono 12 sp with its tracking
    private const val FOUR_CELLS_INSIDE = 248f // four portrait cells less the frame's sides

    /** The smallest layout's own start, which the launcher also falls back to below every start. */
    private const val SMALL_HEIGHT = 40f
}

/**
 * Whether a widget may show a project's name (SCREENS_V1 §9.1 "Privacy"). A project's name is the
 * family name its maker typed and also its folder's name, and a home screen is public.
 */
enum class ProjectNames {
    SHOWN,
    WITHHELD,
}

/** The privacy setting every widget draws with. */
object WidgetPrivacy {
    /**
     * Withheld until the owner decides otherwise (docs/OPEN_QUESTIONS.md item 236): the widgets say
     * "Your font" and identify a recent project by its glyph count and the time it was opened.
     */
    val projectNames: ProjectNames = ProjectNames.WITHHELD
}

/**
 * The state shapes of SCREENS_V1 §9.1: the explorer's five `mk-*` marks plus the ink block.
 * Each is always drawn next to its word, or given a spoken name where it stands alone.
 */
enum class Mark {
    /** ✓ done: approved, saved, a task done, a check passing. */
    PASS,

    /** ◐ part way: unlocked for editing, a change waiting to save, a check warning. */
    WARN,

    /** ● needs you: a save failed or conflicts, a check failing. */
    FAIL,

    /** ○ for information: read-only, an information check. */
    INFO,

    /** ◌ not started or not known: not yet approved, a task to do, a save not confirmed. */
    TODO,

    /** ■ the current one: the task you're on, the project open now. */
    BLOCK,
}
