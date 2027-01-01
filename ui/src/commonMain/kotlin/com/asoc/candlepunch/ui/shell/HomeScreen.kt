// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.project.capture.CaptureManifest
import com.asoc.candlepunch.project.imports.scriptCoverage
import com.asoc.candlepunch.project.scrapbook.ScrapbookManifest
import com.asoc.candlepunch.qa.corpus.NodeEconomyVerdict
import com.asoc.candlepunch.ui.brief.LocalOpenBrief
import com.asoc.candlepunch.ui.capture.LinkText
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.deck.StationStatus
import com.asoc.candlepunch.ui.deck.ownsDeckKeys
import com.asoc.candlepunch.ui.glass.projectStatusText
import com.asoc.candlepunch.ui.project.GlyphCell
import com.asoc.candlepunch.ui.project.GlyphFilter
import com.asoc.candlepunch.ui.project.NoProjectState
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.project.ProjectDataPacks
import com.asoc.candlepunch.ui.project.ProjectEconomy
import com.asoc.candlepunch.ui.project.ProjectFont
import com.asoc.candlepunch.ui.project.ProjectGlyphInBox
import com.asoc.candlepunch.ui.project.ProjectStyle
import com.asoc.candlepunch.ui.project.ProjectText
import com.asoc.candlepunch.ui.project.filterCells
import com.asoc.candlepunch.ui.project.filterCounts
import com.asoc.candlepunch.ui.project.fontVersionText
import com.asoc.candlepunch.ui.project.glyphBoxSentence
import com.asoc.candlepunch.ui.project.glyphCells
import com.asoc.candlepunch.ui.project.groupThousands
import com.asoc.candlepunch.ui.project.heaviestGlyphs
import com.asoc.candlepunch.ui.project.projectCounts
import com.asoc.candlepunch.ui.project.projectStyle
import com.asoc.candlepunch.ui.project.rememberOpenProject
import com.asoc.candlepunch.ui.project.rememberProjectEconomy
import com.asoc.candlepunch.ui.ship.rememberTrialFont
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor
import com.asoc.candlepunch.ui.weights.WeightsScreen
import com.asoc.candlepunch.ui.workbook.WorkbookCampaignSnapshot
import com.asoc.candlepunch.ui.workbook.loadWorkbookCampaignSnapshot
import kotlinx.coroutines.delay

/**
 * The Font place (S04) from what the open project really holds, never a stand-in: its name, style, version and
 * save state; the hero word and a pangram set in its own outlines with its own kerning; what it
 * counts and how its letters fare against its style class; the workbook's next task; the glyphs
 * with the most points; and where the pipeline stands. Its three views are Overview, Glyphs (every glyph, filterable, a tap opens it in
 * Draw; the right button adds the characters it has not got) and Info, where the names, metrics and licence lines are changed. The
 * overview's right button saves a font to try. With no project open it says so and offers Projects.
 */
@Composable
fun HomeScreen(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
    onOpenDraw: () -> Unit = {},
    onOpenWorkbook: () -> Unit = {},
    /** The view the screen opens on; the person changes it on the navbar. */
    initialView: HomeView = HomeView.SPECIMEN,
    /** A view another page has asked for, shown once; [onAskedViewShown] says that it is. */
    askedView: HomeView? = null,
    onAskedViewShown: () -> Unit = {},
) {
    // Kept across a visit to another page, by its place in the list, which every platform can keep.
    var kept by rememberSaveable { mutableStateOf(initialView.ordinal) }
    val view = HomeView.entries.getOrElse(kept) { initialView }

    fun show(next: HomeView) {
        kept = next.ordinal
    }
    LaunchedEffect(askedView) {
        if (askedView != null) {
            show(askedView)
            onAskedViewShown()
        }
    }
    val glyphsView = view == HomeView.GLYPHS
    val openBrief = LocalOpenBrief.current
    val glyphNav = LocalGlyphNav.current
    val project = rememberOpenProject()
    val font = project?.font
    // Home is the first page of an opened project, so this is the font as it was opened.
    LaunchedEffect(
        project?.session,
        project
            ?.state
            ?.font
            ?.masters
            ?.size,
    ) {
        project?.let { ProofMemory.shared.seen(it.session, it.state.font.masters) }
    }
    val economy = rememberProjectEconomy(project)
    val trial = rememberTrialFont(project)
    val views = VIEWS.map { (name, of) -> DeckToggle(name, on = view == of) }
    if (view == HomeView.FONT_INFO && project != null && font != null) {
        FontInfoScreen(texture = texture, project = project, modifier = modifier, views = views, onView = { show(VIEWS[it].second) })
        return
    }
    val onOpenGlyph: (String) -> Unit = { name -> glyphNav?.open?.invoke(name) ?: onOpenDraw() }
    if (view == HomeView.CHARACTERS && project != null && font != null) {
        CharacterSetScreen(texture, project, onBack = { show(HomeView.GLYPHS) }, onOpenGlyph = onOpenGlyph, modifier = modifier)
        return
    }
    val open = project?.master
    if (view == HomeView.WEIGHTS && project != null && open != null) {
        WeightsScreen(texture, project, open, views, onView = { show(VIEWS[it].second) }, onOpenGlyph = onOpenGlyph, modifier = modifier)
        return
    }
    val manifest = project?.manifest
    val blank = project != null && nothingDrawn(project.state.font)
    val style = economy?.style ?: if (manifest != null && font != null) projectStyle(manifest, font) else null
    SectionScaffold(
        texture = texture,
        section = DeckSection.HOME,
        title =
            when {
                manifest == null -> "Candlepunch"
                glyphsView -> "${manifest.name} · letters"
                else -> manifest.name
            },
        subtitle =
            when {
                font == null -> projectStatusText()
                blank -> projectStatusText()
                glyphsView -> glyphsSubtitle(manifest?.scripts.orEmpty(), economy, style)
                else -> specimenSubtitle(font, projectStatusText())
            },
        modifier = modifier,
        views = if (font == null) emptyList() else views,
        onView = { show(VIEWS[it].second) },
        right =
            when {
                font == null -> DeckRight.NONE
                glyphsView -> DeckRight.PLUS
                trial.available && !blank -> DeckRight.DOWNLOAD
                else -> DeckRight.NONE
            },
        rightLabel = if (glyphsView) "Add letters" else "Save the font",
        rightDimmed = !glyphsView && trial.building,
        rightExplanation = "Building the font…",
        onRight = { if (glyphsView) show(HomeView.CHARACTERS) else trial.save() },
        menuItems =
            listOfNotNull(
                openBrief?.let { open -> PageMenuItem("Brief", "What the font is for, and like") { open(null, DeckSection.HOME) } },
            ),
    ) {
        when {
            project == null -> {
                NoProjectState(texture = texture, what = "your font", modifier = Modifier.padding(horizontal = 18.dp))
            }

            font == null -> {
                BasicText(
                    text = "This project has no drawings in it, so there is nothing to show yet.",
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp, color = texture.fg.toColor()),
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }

            blank && glyphsView -> {
                StartDrawingPage(texture, "No letters yet", "Each letter you draw or photograph is kept here.")
            }

            blank -> {
                StartDrawingPage(
                    texture,
                    "Draw your first letter",
                    "A few letters already make a font you can save and type with. Add the rest in any order.",
                ) {
                    LinkText("Learn it in twelve steps", texture, onOpenWorkbook, Modifier.fingerHigh())
                    startedEmpty(project.session.openReport.unreadable)?.let {
                        BasicText(
                            text = it,
                            style =
                                TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    color = texture.fg.toColor(),
                                ),
                        )
                    }
                }
            }

            glyphsView -> {
                GlyphsView(texture, project, font, economy, style, onOpenGlyph)
            }

            else -> {
                SpecimenView(
                    texture,
                    project,
                    font,
                    economy,
                    style,
                    if (trial.building) "Building the font…" else trial.said,
                    onOpenGlyph,
                    onOpenWorkbook,
                ) { show(HomeView.CHARACTERS) }
            }
        }
    }
}

/** What to say of the lists beside the font ([paths]) that could not be read when the project was opened, or null when all could. */
internal fun startedEmpty(paths: List<String>): String? {
    if (paths.isEmpty()) return null
    val lists =
        paths
            .map {
                when (it) {
                    CaptureManifest.PATH -> "the list of your photographs"
                    ScrapbookManifest.PATH -> "your scrapbook"
                    else -> "your Workbook answers"
                }
            }.distinct()
    val named = if (lists.size == 1) lists.single() else lists.dropLast(1).joinToString(", ") + " and " + lists.last()
    val them = if (lists.size == 1) "it starts empty" else "they start empty"
    return named.replaceFirstChar { it.uppercase() } +
        " could not be read, so $them. The font is whole, and the damaged files are kept in the project's folder."
}

/** The views of the Font place: the four on the navbar's upper band, and the character set, which lies under the glyphs. */
enum class HomeView {
    SPECIMEN,
    GLYPHS,
    CHARACTERS,
    FONT_INFO,
    WEIGHTS,
}

/** The upper band's views, in the order they sit on it. */
private val VIEWS =
    listOf("Overview" to HomeView.SPECIMEN, "Letters" to HomeView.GLYPHS, "Weights" to HomeView.WEIGHTS, "Info" to HomeView.FONT_INFO)

/** The header line under the project's name on the Specimen view: style, version when it has one, then the save state. */
internal fun specimenSubtitle(
    font: ProjectFont,
    saveState: String,
): String = listOfNotNull(font.styleName, fontVersionText(font.ufo.fontInfo), saveState).joinToString(" · ")

/** The header line on the Glyphs view: the first script, then what the letters are compared with, and whether that style is our guess. */
internal fun glyphsSubtitle(
    scripts: List<String>,
    economy: ProjectEconomy?,
    style: ProjectStyle?,
): String {
    val script = scriptName(scripts.firstOrNull() ?: "Latn")
    val against =
        when {
            economy != null -> "compared with ${economy.classFaces} ${economy.style.name} fonts"
            style != null -> "${style.name}, with no fonts here to compare with"
            else -> "no style chosen to compare with"
        }
    val reading = if (style?.isHeuristic == true) " · the style is our own estimate" else ""
    return "$script · $against$reading"
}

/** Why the letters were not compared, in one sentence; used in place of the counts when [ProjectEconomy] is null. */
internal fun notJudgedReason(
    corpusAvailable: Boolean,
    style: ProjectStyle?,
): String =
    when {
        !corpusAvailable -> "the fonts to compare with cannot be read on this device"
        style == null -> "there are too few letters to tell the style from; choose one in the Brief"
        else -> "there are no ${style.name} fonts here to compare with"
    }

internal fun scriptName(code: String): String =
    when (code) {
        "Latn" -> "Latin"
        "Hira" -> "Hiragana"
        "Kana", "Hrkt" -> "Kana"
        "Deva" -> "Devanagari"
        "Arab" -> "Arabic"
        else -> code
    }

private const val HERO_WORD = "Hamburgefonstiv"
private const val PANGRAM = "Sphinx of black quartz, judge my vow."

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpecimenView(
    texture: CanvasTexture,
    project: OpenProject,
    font: ProjectFont,
    economy: ProjectEconomy?,
    style: ProjectStyle?,
    /** What came of the last font saved to try, or null. */
    said: String?,
    onOpenGlyph: (String) -> Unit,
    onOpenWorkbook: () -> Unit,
    onOpenCharacters: () -> Unit,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val locks = project.state.font.locks
    val cells = remember(font, economy, locks) { glyphCells(font, economy, locks) }
    val counts = remember(font) { projectCounts(font) }
    val coverage = remember(font) { scriptCoverage(font.glyphs.flatMapTo(HashSet()) { it.unicodes }) }
    val word = remember(font) { font.showWord(HERO_WORD) }
    val snapshot = remember(project.state) { loadWorkbookCampaignSnapshot(project) }
    val unreadable = project.session.openReport.unreadable
    val facts: @Composable (Boolean) -> Unit = {
        listOfNotNull(said, startedEmpty(unreadable)).forEach {
            BasicText(text = it, style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.5.sp, lineHeight = 17.sp, color = fg))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val listed = project.manifest.scripts
            val codes = listed + coverage.map { it.code }.filter { it !in listed }
            for (code in codes) {
                val have = coverage.firstOrNull { it.code == code }
                val text = if (have != null) "${have.name} · ${have.characters}" else "○ ${scriptName(code)} · none yet"
                BasicText(text = text, style = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.5.sp, color = fg))
            }
        }
        CharacterSetLine(texture, project, onOpenCharacters)
        DrawingCurvesLine(texture, project)
        LettersToTidy(texture, font, cells, economy, style, onOpenGlyph)
        if (snapshot is WorkbookCampaignSnapshot.Loaded) NextTask(texture, snapshot, onOpenWorkbook)
        WhereThingsStand(texture, economy)
        BasicText(
            text =
                listOf(
                    counted(counts.glyphs, "character"),
                    counted(counts.points, "point"),
                    counted(counts.curves, "curve"),
                ).joinToString(" · "),
            style = Typography.mono(sizeSp = 10.5).copy(color = muted, letterSpacing = 0.sp),
        )
    }
    val letters: @Composable (Boolean) -> Unit = { big ->
        if (word != null) {
            val ink = texture.ink.toColor()
            ProjectText(font = font, text = word, sizeSp = if (big) BIG_WORD else 54f, color = ink, shrinkToFit = true)
            if (font.canSet(PANGRAM.filter { it.isLetter() })) {
                ProjectText(font = font, text = PANGRAM, sizeSp = if (big) 34f else 18f, color = ink, wrap = true, lineHeight = 1.25f)
            }
            if (big) {
                for (line in ALPHABETS) {
                    val drawn = line.filter { font.canSet(it.toString()) }
                    if (drawn.isNotEmpty()) {
                        ProjectText(
                            font = font,
                            text = drawn.toList().joinToString(" "),
                            sizeSp = 24f,
                            color = ink,
                            wrap = true,
                            lineHeight = 1.5f,
                        )
                    }
                }
            }
        } else {
            BasicText(
                text = "The letters drawn so far do not make a word yet. They are all under Letters.",
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp, color = fg),
            )
        }
    }
    // The letters take the larger part, and what there is to do about them stands beside or under them.
    TwoPanes(main = letters, side = facts)
}

private const val BIG_WORD = 150f

private val ALPHABETS = listOf("ABCDEFGHIJKLMNOPQRSTUVWXYZ", "abcdefghijklmnopqrstuvwxyz", "0123456789&?!@")

/** "338 characters", "1 point". */
internal fun counted(
    count: Int,
    one: String,
): String = "${groupThousands(count)} $one${if (count == 1) "" else "s"}"

/** The letters with the most points to spare, the worst first, and how many there are of them; a tap opens one in Draw. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LettersToTidy(
    texture: CanvasTexture,
    font: ProjectFont,
    cells: List<GlyphCell>,
    economy: ProjectEconomy?,
    style: ProjectStyle?,
    onOpenGlyph: (String) -> Unit,
) {
    val muted = texture.muted.toColor()
    val note = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.5.sp, lineHeight = 16.sp, color = muted)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (economy != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Count(texture, "● ", economy.outliers.toString(), "with too many points")
                Count(texture, "◐ ", economy.above.toString(), "with a few to spare")
                Count(texture, "✓ ", economy.inRange.toString(), "as they should be")
            }
            BasicText(text = comparedWith(economy), style = note)
            if (economy.outliers + economy.above > 0) {
                BasicText(text = "They work as they are. Fewer points only make a letter easier to change.", style = note)
            }
        } else {
            BasicText(text = "Points not compared yet: ${notJudgedReason(ProjectDataPacks.corpus != null, style)}.", style = note)
        }
        // Which ones come first is known only once they have been compared.
        val heaviest = if (economy == null) emptyList() else heaviestGlyphs(cells)
        if (heaviest.isNotEmpty()) {
            BasicText(
                text = "Tidy these first",
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = texture.fg.toColor(),
                    ),
                modifier = Modifier.padding(top = 8.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (cell in heaviest) {
                    Column(
                        modifier = Modifier.clickable { onOpenGlyph(cell.glyph.name) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ProjectGlyphInBox(font, cell.glyph, 34f, texture.ink.toColor(), Modifier.width(50.dp).height(52.dp))
                        CountBadge(texture, cell)
                    }
                }
            }
        }
    }
}

/** What the letters' point counts are compared with, in one sentence that says which part of it is only our estimate (CLAUDE.md law 5). */
internal fun comparedWith(economy: ProjectEconomy): String =
    "Compared with the same letters in ${economy.classFaces} ${economy.style.name} fonts. " +
        if (economy.style.isHeuristic) {
            "That style, and where too many begins, are our own estimate."
        } else {
            "Where too many begins is our own estimate."
        }

/** The task of the Workbook the person is on. */
@Composable
private fun NextTask(
    texture: CanvasTexture,
    snapshot: WorkbookCampaignSnapshot.Loaded,
    onOpenWorkbook: () -> Unit,
) {
    val task = snapshot.tasks.firstOrNull { it.index == snapshot.currentTaskIndex } ?: return
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenWorkbook).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText(
                text = "Next in the Workbook: ${task.title}",
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = texture.fg.toColor(),
                    ),
            )
            BasicText(
                text = doneWhen(task.gate.summary),
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 11.5.sp, lineHeight = 16.sp, color = texture.muted.toColor()),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicText(text = "›", style = TextStyle(fontSize = 18.sp, color = texture.fg.toColor()))
    }
}

/** When a task is done, in words: the task's own measure, or that it is for the person to say. */
internal fun doneWhen(summary: String): String = if (summary == "yours to judge") "Done when you say it is" else "What decides it: $summary"

/** Where Capture, Trace and Check stand, each a line that opens it. */
@Composable
private fun WhereThingsStand(
    texture: CanvasTexture,
    economy: ProjectEconomy?,
) {
    val nav = LocalSectionNav.current
    Column {
        for ((section, words) in standing(economy, nav?.statusOf ?: { null })) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { nav?.goTo?.invoke(section) }.fingerHigh(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText(
                    text = section.label,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = texture.fg.toColor(),
                        ),
                    modifier = Modifier.width(60.dp),
                )
                BasicText(
                    text = words,
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.5.sp, color = texture.muted.toColor()),
                )
            }
        }
    }
}

/** Capture, Trace and Check, each with where it stands in plain words: the same statuses the navbar draws as marks. */
internal fun standing(
    economy: ProjectEconomy?,
    statusOf: (DeckSection) -> StationStatus?,
): List<Pair<DeckSection, String>> =
    listOf(
        DeckSection.CAPTURE to
            when (statusOf(DeckSection.CAPTURE)) {
                StationStatus.DONE -> "every sheet is in"
                StationStatus.TO_REFIT -> "more sheets to photograph"
                StationStatus.NOT_STARTED, null -> "no photos of letters"
            },
        DeckSection.TRACE to
            when {
                economy == null -> {
                    "nothing to go by yet"
                }

                // A font that was opened has no drawing to trace: its letters are tidied in Draw.
                statusOf(DeckSection.CAPTURE).let { it == null || it == StationStatus.NOT_STARTED } && economy.outliers > 0 -> {
                    if (economy.outliers == 1) "1 letter with too many points" else "${economy.outliers} letters with too many points"
                }

                economy.outliers == 1 -> {
                    "1 letter to trace again"
                }

                economy.outliers > 0 -> {
                    "${economy.outliers} letters to trace again"
                }

                else -> {
                    "no letter needs tracing again"
                }
            },
        DeckSection.CHECK to
            when (statusOf(DeckSection.CHECK)) {
                StationStatus.DONE -> "no problems found"
                StationStatus.TO_REFIT -> "problems to put right"
                StationStatus.NOT_STARTED, null -> "not run yet"
            },
    )

/** One figure of the counts line: [shape] (a word as well as a colour, never colour alone), the bold number, then what it counts. */
@Composable
private fun Count(
    texture: CanvasTexture,
    shape: String,
    number: String,
    label: String,
) {
    val text: AnnotatedString =
        buildAnnotatedString {
            append(shape)
            withStyle(SpanStyle(color = texture.fg.toColor(), fontWeight = FontWeight.SemiBold)) { append(number) }
            append(" ")
            append(label)
        }
    BasicText(text = text, style = Typography.mono(sizeSp = 11.0).copy(color = texture.muted.toColor(), letterSpacing = 0.sp))
}

/** A letter's point count with the shape of its verdict. */
@Composable
private fun CountBadge(
    texture: CanvasTexture,
    cell: GlyphCell,
) {
    BasicText(
        text = groupThousands(cell.count.onCurveEquivalent) + verdictMark(cell.verdict)?.let { " $it" }.orEmpty(),
        style = Typography.mono(sizeSp = 9.5).copy(color = texture.fg.toColor(), letterSpacing = 0.sp),
    )
}

/** Under a letter in the grid: a shape only where there is something to do about it. How many points it has is told when it is held. */
@Composable
private fun VerdictMark(
    texture: CanvasTexture,
    cell: GlyphCell,
) {
    val text = if (cell.drawn) verdictMark(cell.verdict).takeIf { cell.verdict != NodeEconomyVerdict.IN_RANGE } else "○"
    BasicText(
        text = text.orEmpty(),
        style = Typography.mono(sizeSp = 9.5).copy(color = texture.fg.toColor(), letterSpacing = 0.sp),
    )
}

private fun verdictMark(verdict: NodeEconomyVerdict?): String? =
    when (verdict) {
        NodeEconomyVerdict.OUTLIER -> "●"
        NodeEconomyVerdict.ABOVE -> "◐"
        NodeEconomyVerdict.IN_RANGE -> "✓"
        null -> null
    }

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun GlyphsView(
    texture: CanvasTexture,
    project: OpenProject,
    font: ProjectFont,
    economy: ProjectEconomy?,
    style: ProjectStyle?,
    onOpenGlyph: (String) -> Unit,
) {
    val locks = project.state.font.locks
    val cells = remember(font, economy, locks) { glyphCells(font, economy, locks) }
    val counts = remember(cells) { filterCounts(cells) }
    var filter by remember { mutableStateOf(GlyphFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var boxNote by remember { mutableStateOf<String?>(null) }
    val shown = remember(cells, filter, query) { filterCells(cells, filter, query) }
    // Each weight has letters of its own to finish, so a new one starts at none: with its name there, nothing looks lost.
    val doneIn = project.master?.styleName?.takeIf { project.state.font.masters.size > 1 }

    fun chipLabel(chip: GlyphFilter): String = if (chip == GlyphFilter.LOCKED && doneIn != null) "${chip.label} in $doneIn" else chip.label
    val verdictChips = setOf(GlyphFilter.OUTLIERS, GlyphFilter.ABOVE, GlyphFilter.IN_RANGE)
    LaunchedEffect(boxNote) {
        if (boxNote != null) {
            delay(BOX_NOTE_MILLIS)
            boxNote = null
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // As many letters as the width holds, each large enough to tell from its neighbour and to press.
        val roomy = maxWidth >= TWO_PANES_DP.dp
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (roomy) 70.dp else 50.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
            contentPadding = PaddingValues(bottom = LocalDeckClearance.current),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (chip in GlyphFilter.entries) {
                            if (chip in verdictChips && economy == null) continue
                            if (chip == GlyphFilter.NOT_DRAWN && counts[chip] == 0) continue
                            val on = chip == filter
                            BasicText(
                                text = "${chipLabel(chip)} ${counts[chip] ?: 0}",
                                style =
                                    Typography.mono(sizeSp = 10.5).copy(
                                        color = if (on) texture.canvas.toColor() else texture.fg.toColor(),
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                        letterSpacing = 0.sp,
                                    ),
                                modifier =
                                    Modifier
                                        .clickable { filter = chip }
                                        .linkHigh()
                                        .background(if (on) texture.ink.toColor() else texture.ink.toColor().copy(alpha = 0.12f))
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                            )
                        }
                    }
                    SearchField(texture, query) { query = it }
                }
            }
            items(shown, key = { it.glyph.name }) { cell ->
                GlyphGridCell(
                    texture = texture,
                    font = font,
                    cell = cell,
                    sizeSp = if (roomy) 38f else 28f,
                    onOpen = { onOpenGlyph(cell.glyph.name) },
                    onBox = {
                        val result = economy?.result(cell.glyph.name)
                        boxNote = glyphBoxSentence(cell.glyph.name, result?.onCurve ?: cell.count.onCurveEquivalent, result, style)
                    },
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                BasicText(
                    text =
                        if (shown.isEmpty()) {
                            "No letter matches. Clear the search or choose All."
                        } else {
                            "Press a letter to draw it · hold it to see how many points it has and how many it needs"
                        },
                    style = Typography.mono(sizeSp = 9.5).copy(color = texture.muted.toColor(), letterSpacing = 0.sp),
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        boxNote?.let { note -> GlyphBoxNote(texture, note, onDismiss = { boxNote = null }) }
    }
}

@Composable
private fun BoxScope.GlyphBoxNote(
    texture: CanvasTexture,
    text: String,
    onDismiss: () -> Unit,
) {
    BasicText(
        text = text,
        style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.5.sp, lineHeight = 17.sp, color = texture.canvas.toColor()),
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 18.dp, end = 18.dp, bottom = LocalDeckClearance.current)
                .background(texture.ink.toColor())
                .clickable(onClick = onDismiss)
                .padding(horizontal = 13.dp, vertical = 10.dp),
    )
}

@Composable
private fun SearchField(
    texture: CanvasTexture,
    query: String,
    onChange: (String) -> Unit,
) {
    val fg = texture.fg.toColor()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, color = fg),
            cursorBrush = SolidColor(fg),
            modifier = Modifier.fillMaxWidth().ownsDeckKeys(),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        BasicText(
                            text = "Find a letter by its name or itself",
                            style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, color = texture.muted.toColor()),
                        )
                    }
                    inner()
                }
            },
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(texture.muted.toColor().copy(alpha = 0.5f)))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlyphGridCell(
    texture: CanvasTexture,
    font: ProjectFont,
    cell: GlyphCell,
    sizeSp: Float,
    onOpen: () -> Unit,
    onBox: () -> Unit,
) {
    val verdictWord =
        when (cell.verdict) {
            NodeEconomyVerdict.OUTLIER -> ", too many"
            NodeEconomyVerdict.ABOVE -> ", a few to spare"
            NodeEconomyVerdict.IN_RANGE -> ", as it should be"
            null -> ""
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f / CELL_HEIGHT_RATIO)
                .semantics(mergeDescendants = true) {
                    contentDescription = "${cell.glyph.name}, ${cell.count.onCurveEquivalent} points$verdictWord"
                }.combinedClickable(onClick = onOpen, onLongClick = onBox)
                .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ProjectGlyphInBox(font, cell.glyph, sizeSp, texture.ink.toColor(), Modifier.fillMaxSize())
        }
        VerdictMark(texture, cell)
    }
}

private const val CELL_HEIGHT_RATIO = 1.16f
private const val BOX_NOTE_MILLIS = 7000L
