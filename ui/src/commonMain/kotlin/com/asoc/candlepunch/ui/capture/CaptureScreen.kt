// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.asoc.candlepunch.engine.trace.capture.CellStatus
import com.asoc.candlepunch.scripts.sheets.GuideStyle
import com.asoc.candlepunch.scripts.sheets.PaperSize
import com.asoc.candlepunch.scripts.sheets.PrintScript
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.project.NoProjectState
import com.asoc.candlepunch.ui.project.rememberOpenProject
import com.asoc.candlepunch.ui.shell.ConfirmBlock
import com.asoc.candlepunch.ui.shell.LocalDeckClearance
import com.asoc.candlepunch.ui.shell.PageMenu
import com.asoc.candlepunch.ui.shell.PageMenuItem
import com.asoc.candlepunch.ui.shell.RemoveCross
import com.asoc.candlepunch.ui.shell.SectionScaffold
import com.asoc.candlepunch.ui.shell.TwoPanes
import com.asoc.candlepunch.ui.shell.fingerHigh
import com.asoc.candlepunch.ui.shell.keepsPresses
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import com.asoc.candlepunch.ui.tokens.toColor
import kotlinx.coroutines.launch
import kotlin.math.atan2

/** The views of Capture: its deck's two toggles. */
enum class CaptureView { SHEETS, CELLS }

/** What the person has chosen on the page so far, held where a tap and a screenshot test can both set it. */
@Stable
class CapturePageState(
    view: CaptureView = CaptureView.SHEETS,
    sheet: String? = null,
    relabelCell: Int? = null,
    menuOpen: Boolean = false,
) {
    var view by mutableStateOf(view)

    /** The sheet the Cells view shows, by record id; null means the first that needs the person, else the first. */
    var sheet by mutableStateOf(sheet)

    /** The cell whose relabel list is open. */
    var relabelCell by mutableStateOf(relabelCell)

    /** The plus menu. */
    var menuOpen by mutableStateOf(menuOpen)

    /** A sheet the person swiped to remove, waiting for the confirmation. */
    var removing by mutableStateOf<CaptureItem?>(null)
}

/** What Capture needs done, handed to [CaptureFrame] so a test can drive the page without a library. */
class CaptureActions(
    val pick: (CaptureSource) -> Unit = {},
    val remove: (CaptureItem) -> Unit = {},
    val relabel: (recordId: String, cell: Int, glyph: String) -> Unit = { _, _, _ -> },
    val dismissFailure: () -> Unit = {},
    val openTemplates: () -> Unit = {},
    val keepBoth: (SheetAgain) -> Unit = {},
    val useTheNewer: (SheetAgain) -> Unit = {},
    val putBack: () -> Unit = {},
)

/**
 * Capture (S08) for the open project, with Templates (S07) as a state under it. Pictures come from the platform's pickers and
 * the camera and are read by the capture engine; what is read is kept in the project (`captures/`), so closing and opening the
 * project keeps it. With no project open it says so. [startOnTemplates] opens Templates first, which is where New project's
 * "draw on paper" leads.
 */
@Composable
fun CaptureScreen(
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
    /** A view that was asked for by name, from another page; null keeps the one that was open last. */
    initialView: CaptureView? = null,
) {
    val project = rememberOpenProject()
    val decoder = LocalImageDecoder.current
    val picker = LocalCaptureFilePicker.current
    val library = project?.let { CaptureLibraries.forSession(it.session, decoder) }
    // Kept across a visit to another page, by its place in the list, which every platform can keep.
    var kept by rememberSaveable { mutableStateOf(0) }
    val page = remember { CapturePageState(initialView ?: CaptureView.entries.getOrElse(kept) { CaptureView.SHEETS }) }
    LaunchedEffect(page.view) { kept = page.view.ordinal }
    var templates by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (library != null) {
        val dropped = PlatformCaptureSupport.dropped
        LaunchedEffect(library) { dropped.collect { files -> library.add(files, CaptureSource.FILE) } }
        val notice = PlatformCaptureSupport.dropNotice.collectAsState().value
        LaunchedEffect(notice) {
            if (notice != null) {
                library.reportFailure(notice, CaptureSource.FILE)
                PlatformCaptureSupport.clearDropNotice()
            }
        }
    }
    if (templates) {
        TemplatesScreen(texture = texture, onBack = { templates = false }, modifier = modifier)
        return
    }
    if (camera && library != null) {
        CameraScreen(
            onClose = { camera = false },
            onPhoto = { bytes, manual ->
                camera = false
                scope.launch { library.add(listOf(PickedFile("camera.jpg", bytes)), CaptureSource.CAMERA, lenient = manual) }
            },
            modifier = modifier,
        )
        return
    }
    val every =
        library
            ?.items
            ?.collectAsState()
            ?.value
            .orEmpty()
    val font = project?.state?.font
    val items = remember(every, project?.master?.id, font?.masters?.size) { CaptureLibrary.ofWeight(every, project?.master, font) }
    val failure = library?.failure?.collectAsState()?.value
    val note = library?.note?.collectAsState()?.value
    val again =
        library
            ?.again
            ?.collectAsState()
            ?.value
            ?.firstOrNull()
    // The question is on the list, where both photographs are.
    LaunchedEffect(again) { if (again != null) page.view = CaptureView.SHEETS }
    val canPutBack = library?.canPutBack?.collectAsState()?.value ?: false
    val busy = (library?.busyState?.collectAsState()?.value ?: 0) > 0

    fun pick(source: CaptureSource) {
        page.menuOpen = false
        if (library == null) return
        if (source == CaptureSource.CAMERA) {
            camera = true
            return
        }
        scope.launch {
            when (val outcome = picker.pick(source)) {
                is FilePickOutcome.Picked -> library.add(outcome.files, source)
                is FilePickOutcome.Failed -> library.reportFailure(outcome.message, source)
                FilePickOutcome.Cancelled -> Unit
            }
        }
    }
    CaptureFrame(
        texture = texture,
        projectName = project?.manifest?.name,
        hasProject = project != null,
        items = items,
        failure = failure,
        note = note,
        busy = busy,
        sources = picker.sources,
        acceptsDrops = PlatformCaptureSupport.acceptsDrops,
        page = page,
        actions =
            CaptureActions(
                pick = ::pick,
                remove = { library?.remove(it) },
                relabel = { id, cell, glyph -> library?.relabel(id, cell, glyph) },
                dismissFailure = { library?.dismissFailure() },
                openTemplates = { templates = true },
                keepBoth = { library?.keepBoth(it) },
                useTheNewer = { library?.useTheNewer(it) },
                putBack = { library?.putBack() },
            ),
        modifier = modifier,
        again = again,
        canPutBack = canPutBack,
    )
}

/** The page itself, drawn from its inputs with no coroutines of its own: what [CaptureScreen] shows and what a screenshot test draws. */
@Composable
fun CaptureFrame(
    texture: CanvasTexture,
    projectName: String?,
    hasProject: Boolean,
    items: List<CaptureItem>,
    failure: AddFailure?,
    note: String?,
    busy: Boolean,
    sources: List<CaptureSource>,
    acceptsDrops: Boolean,
    page: CapturePageState,
    actions: CaptureActions,
    modifier: Modifier = Modifier,
    again: SheetAgain? = null,
    canPutBack: Boolean = false,
) {
    val sheets = items.filterIsInstance<CaptureItem.Sheet>()
    val ready = sheets.filter { it.state is SheetState.Ready }
    val chosen =
        page.sheet?.let { id -> ready.firstOrNull { it.record.id == id } }
            ?: ready.firstOrNull { (it.state as SheetState.Ready).needYou > 0 }
            ?: ready.firstOrNull()
    val cells = page.view == CaptureView.CELLS && chosen != null
    val readyState = chosen?.state as? SheetState.Ready
    val script =
        readyState?.sheet?.identity?.script ?: sheets.firstNotNullOfOrNull { (it.state as? SheetState.Ready)?.sheet?.identity?.script }
            ?: PrintScript.LATIN
    val total = CaptureLibrary.sheetsIn(script)
    val have = CaptureLibrary.sheetsHeld(items, script)
    val scriptsHeld = sheets.map { it.record.script }.distinct().size
    val title = if (cells) "Sheet ${readyState!!.sheet.identity.index + 1} · boxes" else "Capture"
    val subtitle =
        when {
            cells -> readyState!!.summary.replace(" · ", " · ")
            !hasProject -> "no project open"
            else -> "${projectName.orEmpty()} · ${if (scriptsHeld > 1) script.label + " " else ""}$have of $total sheets"
        }
    val views =
        listOf(
            DeckToggle("Sheets", on = page.view == CaptureView.SHEETS),
            DeckToggle(
                "Boxes",
                on = page.view == CaptureView.CELLS,
                enabled = ready.isNotEmpty(),
                why = "Add a photo of a sheet first, and its boxes are here.",
            ),
        )
    SectionScaffold(
        texture = texture,
        section = DeckSection.CAPTURE,
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        views = views,
        onView = { page.view = if (it == 0) CaptureView.SHEETS else CaptureView.CELLS },
        right = DeckRight.PLUS,
        rightLabel = "Add photos",
        onRight = { page.menuOpen = !page.menuOpen },
        rightDimmed = false,
        rightExplanation = null,
    ) {
        val horizontal = 14.dp
        if (!hasProject) {
            Column(Modifier.padding(horizontal = horizontal), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NoProjectState(texture, "the sheets you drew on")
                LinkText("Print the sheets", texture, actions.openTemplates)
            }
        } else if (cells && readyState != null) {
            CellsView(texture, chosen!!, readyState, page, actions, horizontal)
        } else {
            SheetsView(
                texture,
                items,
                failure,
                again,
                note,
                canPutBack,
                busy,
                total,
                have,
                acceptsDrops,
                CaptureSource.CAMERA in sources,
                script,
                page,
                actions,
                horizontal,
            )
        }
        if (page.menuOpen) {
            PageMenu(
                texture = texture,
                items =
                    (if (hasProject) sources else emptyList()).map { source ->
                        PageMenuItem(source.label, source.note) { actions.pick(source) }
                    } +
                        PageMenuItem("Sheets to draw on", "to print, or as SVG files") {
                            page.menuOpen = false
                            actions.openTemplates()
                        },
                onDismiss = { page.menuOpen = false },
            )
        }
        page.removing?.let { item ->
            ConfirmBlock(
                texture = texture,
                message =
                    when (item) {
                        is CaptureItem.Sheet -> "Remove ${rowTitle(item)}? Its picture and its boxes are deleted from the project."
                        is CaptureItem.SvgBatch -> "Remove these ${item.cells.size} SVG drawings from the project?"
                    },
                confirmLabel = "Remove",
                cancelLabel = "Keep",
                onConfirm = {
                    page.removing = null
                    actions.remove(item)
                },
                onCancel = { page.removing = null },
            )
        }
    }
}

private fun rowTitle(item: CaptureItem.Sheet): String =
    when (val state = item.state) {
        is SheetState.Ready -> state.title
        else -> item.record.name
    }

// ---- Sheets ---------------------------------------------------------------------------------------

@Composable
private fun SheetsView(
    texture: CanvasTexture,
    items: List<CaptureItem>,
    failure: AddFailure?,
    again: SheetAgain?,
    note: String?,
    canPutBack: Boolean,
    busy: Boolean,
    total: Int,
    have: Int,
    acceptsDrops: Boolean,
    cameraOffered: Boolean,
    script: PrintScript,
    page: CapturePageState,
    actions: CaptureActions,
    horizontal: androidx.compose.ui.unit.Dp,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    TwoPanes(
        // What has come in, or before anything has, the sheets to print and draw on.
        main = {
            failure?.let { FailureCard(texture, it, actions) }
            if (busy) BasicText("Reading the picture…", style = sentence(muted))
            again?.let { AgainCard(texture, it, actions) }
            note?.let {
                Column {
                    BasicText(it, style = sentence(muted), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (canPutBack) LinkText("Put it back", texture, actions.putBack)
                }
            }
            for (item in items) {
                when (item) {
                    is CaptureItem.Sheet -> SheetRow(texture, item, page)
                    is CaptureItem.SvgBatch -> SvgRow(texture, item, page)
                }
            }
            if (items.isEmpty()) {
                SheetPictures(
                    texture,
                    script,
                    PaperSize.A4,
                    GuideStyle.LIGHT,
                    Modifier.clickable(onClickLabel = "Print the sheets", onClick = actions.openTemplates),
                )
            }
        },
        side = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val left = total - have
                val headline =
                    when {
                        items.isEmpty() -> "No sheets yet"
                        left > 0 -> "${if (left == 1) "1 sheet" else "$left sheets"} to go"
                        else -> "All $total sheets are in"
                    }
                BasicText(headline, style = sentence(fg, 14.0, FontWeight.SemiBold))
                BasicText(
                    text =
                        if (items.isEmpty()) {
                            "Print the sheets, draw a letter in each box with a dark pen, then add photos or scans of them" +
                                (if (acceptsDrops) ", or drop the files here" else "") +
                                ". One sheet is enough to begin. Letters in a sketchbook have to be copied onto a sheet: its corner marks are what is read."
                        } else {
                            "Add photos or scans of the sheets as you fill them" +
                                (if (acceptsDrops) ", or drop the files here" else "") + ". Trace then turns them into letters."
                        },
                    style = sentence(muted),
                )
                if (cameraOffered) BasicText(CAMERA_UNVERIFIED, style = sentence(muted, 11.5))
                LinkText("Print the sheets", texture, actions.openTemplates, Modifier.padding(top = 4.dp))
                LinkText("Add photos or scans", texture, { page.menuOpen = true })
            }
        },
        sideFirst = items.isEmpty(),
        sideLeads = items.isEmpty(),
        horizontal = horizontal,
        spacing = 26.dp,
    )
}

@Composable
private fun FailureCard(
    texture: CanvasTexture,
    failure: AddFailure,
    actions: CaptureActions,
) {
    val onInk = texture.canvas.toColor()
    Column(
        modifier = Modifier.fillMaxWidth().background(texture.ink.toColor()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText("● NOT READ · ${failure.name.uppercase()}", style = mono(onInk, 9.5))
        BasicText(failure.sentence, style = sentence(onInk, 13.0))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            failure.source?.let { source ->
                BasicText(
                    text = if (source == CaptureSource.CAMERA) "Retake" else "Choose again",
                    style = sentence(onInk, 12.5, FontWeight.SemiBold),
                    modifier = Modifier.clickable(role = Role.Button) { actions.pick(source) }.fingerHigh(),
                )
            }
            BasicText(
                text = "Dismiss",
                style = sentence(onInk.copy(alpha = 0.72f), 12.5),
                modifier = Modifier.clickable(role = Role.Button) { actions.dismissFailure() }.fingerHigh(),
            )
        }
    }
}

/** Asks what to do with the earlier photograph of a sheet that has come in again. Until there is an answer both stay. */
@Composable
private fun AgainCard(
    texture: CanvasTexture,
    sheet: SheetAgain,
    actions: CaptureActions,
) {
    val onInk = texture.canvas.toColor()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(texture.ink.toColor())
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 2.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(sheet.title, style = sentence(onInk, 15.0, FontWeight.SemiBold), modifier = Modifier.semantics { heading() })
        BasicText(sheet.sentence, style = sentence(onInk, 13.0))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            BasicText(
                text = "Keep both",
                style = sentence(onInk, 13.0, FontWeight.Bold),
                modifier = Modifier.clickable(role = Role.Button) { actions.keepBoth(sheet) }.fingerHigh(),
            )
            BasicText(
                text = "Remove the earlier one",
                style = sentence(onInk, 13.0, FontWeight.Medium),
                modifier = Modifier.clickable(role = Role.Button) { actions.useTheNewer(sheet) }.fingerHigh(),
            )
        }
    }
}

/**
 * A row with a cross at its end that asks to be removed, which the page confirms; swiping it left asks the same, as a shortcut: it follows the
 * finger up to [SWIPE_REMOVE_DP]. A tap on the rest opens the row.
 */
@Composable
private fun SwipeRow(
    texture: CanvasTexture,
    key: Any,
    removeLabel: String,
    onRemove: () -> Unit,
    onOpen: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var drag by remember { mutableStateOf(0f) }
    val latestRemove by rememberUpdatedState(onRemove)
    val threshold = with(density) { SWIPE_REMOVE_DP.dp.toPx() }
    Box(Modifier.fillMaxWidth()) {
        BasicText(
            "REMOVE",
            style = mono(texture.muted.toColor(), 9.5),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
        )
        Row(
            modifier =
                Modifier
                    .offset {
                        androidx.compose.ui.unit
                            .IntOffset(drag.toInt().coerceIn(-(threshold * 1.4f).toInt(), 0), 0)
                    }.background(texture.canvas.toColor())
                    .fillMaxWidth()
                    .pointerInput(key) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val pulled = drag <= -threshold
                                drag = 0f
                                if (pulled) latestRemove()
                            },
                            onDragCancel = { drag = 0f },
                        ) { _, dx -> drag = (drag + dx).coerceAtMost(0f) }
                    }.let { if (onOpen != null) it.clickable(onClick = onOpen) else it },
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) { content() }
            RemoveCross(removeLabel, texture, onRemove)
        }
    }
}

@Composable
private fun SheetRow(
    texture: CanvasTexture,
    item: CaptureItem.Sheet,
    page: CapturePageState,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    val ready = item.state as? SheetState.Ready
    val title = rowTitle(item)
    SwipeRow(
        texture,
        item.key,
        "Remove $title",
        onRemove = { page.removing = item },
        onOpen =
            if (ready == null) {
                null
            } else {
                {
                    page.sheet = item.record.id
                    page.view = CaptureView.CELLS
                }
            },
    ) {
        SheetThumb(texture, ready)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            BasicText(title, style = sentence(fg, 15.0, FontWeight.SemiBold))
            when (val state = item.state) {
                is SheetState.Ready -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.needYou > 0) {
                            InkTag("${state.needYou} need you", texture)
                            BasicText(" · ${state.read} READ", style = mono(fg, 9.5))
                        } else {
                            BasicText("✓ ${state.read} READ", style = mono(fg, 9.5))
                        }
                    }
                }

                SheetState.Reading -> {
                    BasicText("READING…", style = mono(fg, 9.5))
                }

                is SheetState.Unreadable -> {
                    BasicText("● NOT READ", style = mono(fg, 9.5))
                    BasicText(state.sentence, style = sentence(muted, 12.0), modifier = Modifier.width(220.dp))
                }
            }
            BasicText(item.sourceLine.uppercase(), style = mono(muted, 9.0))
        }
    }
}

private const val SWIPE_REMOVE_DP = 72

@Composable
private fun SheetThumb(
    texture: CanvasTexture,
    ready: SheetState.Ready?,
) {
    val desk = texture.ink.toColor().copy(alpha = 0.12f)
    val paper = texture.canvas.toColor()
    val ink = texture.ink.toColor()
    val tilt = ready?.let { tiltDegrees(it) } ?: 0.0
    Box(Modifier.size(width = 76.dp, height = 96.dp).background(desk), contentAlignment = Alignment.Center) {
        val thumb = ready?.thumbnail
        Box(
            Modifier.size(width = 56.dp, height = 78.dp).rotate(tilt.toFloat()).background(paper),
        ) {
            if (thumb != null) InkPicture(thumb, ink.copy(alpha = 0.8f), Modifier.fillMaxSize())
        }
    }
}

/** How far the sheet is turned in its photograph, in degrees, from where its top edge runs; the board tilts the thumbnail by it. */
internal fun tiltDegrees(ready: SheetState.Ready): Double {
    val h = ready.sheet.pageToPhoto
    val a = h.apply(0.0, 0.0)
    val b = h.apply(ready.sheet.layout.pageWidthMm, 0.0)
    val degrees = atan2(b.y - a.y, b.x - a.x) * 180.0 / kotlin.math.PI
    return degrees.coerceIn(-MAX_TILT, MAX_TILT)
}

private const val MAX_TILT = 6.0

@Composable
private fun SvgRow(
    texture: CanvasTexture,
    item: CaptureItem.SvgBatch,
    page: CapturePageState,
) {
    val fg = texture.fg.toColor()
    val muted = texture.muted.toColor()
    SwipeRow(texture, item.key, "Remove ${item.title}", onRemove = { page.removing = item }, onOpen = null) {
        Box(
            Modifier.size(width = 76.dp, height = 96.dp).background(texture.ink.toColor().copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            BasicText("SVG", style = mono(fg, 11.0))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            BasicText(item.title, style = sentence(fg, 15.0, FontWeight.SemiBold))
            BasicText(item.summary.uppercase(), style = mono(fg, 9.5))
            BasicText(item.sourceLine.uppercase(), style = mono(muted, 9.0))
            val notes = item.notes
            for (note in notes.take(NOTES_SHOWN)) BasicText(note, style = sentence(fg, 12.0))
            if (notes.size > NOTES_SHOWN) {
                BasicText("And ${notes.size - NOTES_SHOWN} more. Trace says it for each letter.", style = sentence(muted, 12.0))
            }
        }
    }
}

private const val NOTES_SHOWN = 4

// ---- Cells ----------------------------------------------------------------------------------------

@Composable
private fun CellsView(
    texture: CanvasTexture,
    item: CaptureItem.Sheet,
    ready: SheetState.Ready,
    page: CapturePageState,
    actions: CaptureActions,
    horizontal: androidx.compose.ui.unit.Dp,
) {
    val script = ready.sheet.identity.script
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Four boxes across on a phone, and as many of the same size as a wider page holds.
        val across = (maxWidth.value / CELL_DP).toInt().coerceAtLeast(CELL_COLUMNS)
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(
                        rememberScrollState(),
                    ).padding(horizontal = horizontal)
                    .padding(bottom = LocalDeckClearance.current),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (row in ready.cells.chunked(across)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (cell in row) {
                        CellTile(texture, script, cell, Modifier.weight(1f)) { page.relabelCell = cell.index }
                    }
                    repeat(across - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        val open = page.relabelCell?.let { index -> ready.cells.firstOrNull { it.index == index } }
        if (open != null) {
            RelabelList(texture, script, open, item.record.id, actions, onDone = { page.relabelCell = null })
        }
    }
}

private const val CELL_COLUMNS = 4
private const val CELL_DP = 104

@Composable
private fun CellTile(
    texture: CanvasTexture,
    script: PrintScript,
    cell: CellView,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val unsure = cell.needsYou
    val bg = if (unsure) texture.ink.toColor() else androidx.compose.ui.graphics.Color.Transparent
    val fg = if (unsure) texture.canvas.toColor() else texture.ink.toColor()
    Column(
        modifier =
            modifier
                .height(84.dp)
                .background(bg)
                .clickable(onClick = onClick)
                .semantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (cell.hasInk) {
            InkPicture(cell.outline, fg, Modifier.size(width = 56.dp, height = 44.dp))
        } else {
            BasicText("—", style = sentence(fg.copy(alpha = 0.5f), 20.0), modifier = Modifier.height(44.dp))
        }
        // The character as the template names it: a lower-case l is not a capital I, and telling them apart is what this page is for.
        BasicText(cellLabel(script, cell), style = mono(fg.copy(alpha = 0.78f), 9.5))
    }
}

/** What a cell is called under its drawing: the character it should be, or "l or I ?" when the reader is unsure, or the name when it has no character. */
internal fun cellLabel(
    script: PrintScript,
    cell: CellView,
): String {
    val status = cell.status
    if (cell.needsYou && status is CellStatus.Uncertain) {
        val top = status.candidates.take(2).map { glyphMark(script, it.glyphName) }
        return top.joinToString(" or ") + " ?"
    }
    if (!cell.hasInk) return glyphMark(script, cell.glyphName) + " empty"
    return glyphMark(script, cell.glyphName)
}

/** The character a glyph name stands for in [script]'s templates, or the name when it has none or is not one of them. */
internal fun glyphMark(
    script: PrintScript,
    name: String,
): String =
    TemplatePack
        .typedGlyph(script, name)
        .codePoint
        ?.takeIf { it <= Char.MAX_VALUE.code }
        ?.let { Char(it).toString() }
        ?.takeIf { it.isNotBlank() } ?: name

@Composable
private fun RelabelList(
    texture: CanvasTexture,
    script: PrintScript,
    cell: CellView,
    recordId: String,
    actions: CaptureActions,
    onDone: () -> Unit,
) {
    val ink = texture.ink.toColor()
    val paper = texture.canvas.toColor()
    val muted = texture.muted.toColor()
    val status = cell.status
    val names =
        buildList {
            if (status is CellStatus.Uncertain) status.candidates.forEach { add(it.glyphName) }
            if (cell.templateName !in this) add(cell.templateName)
        }.take(MAX_CANDIDATES)
    var typed by remember(cell.index) { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDone),
    ) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .offset(y = (-40).dp)
                    .width(240.dp)
                    .background(paper)
                    .keepsPresses()
                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                "BOX ${cell.index + 1} · ${if (status is CellStatus.Uncertain) "MOST LIKELY FIRST" else "WHAT IS IT?"}",
                style = mono(muted, 9.0),
            )
            names.forEachIndexed { i, name ->
                val first = i == 0 && status is CellStatus.Uncertain
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(if (first) Modifier.background(ink) else Modifier)
                            .clickable {
                                actions.relabel(recordId, cell.index, name)
                                onDone()
                            }.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    val color = if (first) paper else ink
                    BasicText(glyphMark(script, name), style = sentence(color, 20.0))
                    BasicText(
                        (TemplatePack.printGlyph(script, name)?.unicodeName?.lowercase() ?: name).uppercase(),
                        style = mono(color, 9.5),
                    )
                }
            }
            if (status is CellStatus.Uncertain) BasicText(status.rankedBy.sentence, style = mono(muted, 8.5, 0.04))
            BasicText(status.reasonLine(), style = sentence(muted, 11.5))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = typed,
                    onValueChange = { typed = it.take(MAX_NAME) },
                    singleLine = true,
                    textStyle = mono(ink, 11.0),
                    cursorBrush = SolidColor(ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (typed.isNotBlank()) {
                                    actions.relabel(recordId, cell.index, TemplatePack.typedGlyph(script, typed).name)
                                    onDone()
                                }
                            },
                        ),
                    modifier = Modifier.weight(1f).background(ink.copy(alpha = 0.08f)).padding(horizontal = 8.dp, vertical = 8.dp),
                    decorationBox = { inner ->
                        Box {
                            if (typed.isEmpty()) BasicText("OR TYPE THE LETTER", style = mono(muted, 9.0))
                            inner()
                        }
                    },
                )
            }
            if (typed.isNotBlank()) {
                val meant = TemplatePack.typedGlyph(script, typed)
                val said =
                    if (meant.codePoint !=
                        null
                    ) {
                        "It will be called ${meant.name}."
                    } else {
                        "No key brings up a letter called ${meant.name}; a font feature can."
                    }
                BasicText(said, style = sentence(muted, 11.5))
            }
            if (cell.relabelled) {
                BasicText(
                    text = "Back to ${glyphMark(script, cell.templateName)}",
                    style = sentence(texture.ink.toColor(), 12.0, FontWeight.SemiBold),
                    modifier =
                        Modifier
                            .clickable {
                                actions.relabel(recordId, cell.index, cell.templateName)
                                onDone()
                            }.fingerHigh(),
                )
            }
        }
    }
}

private fun CellStatus.reasonLine(): String =
    when (this) {
        is CellStatus.Uncertain -> reason.sentence
        CellStatus.Empty -> "Nothing is drawn in this box."
        CellStatus.Read -> "This box was read as the template says. Rename it if you drew a different letter here."
    }

private const val MAX_CANDIDATES = 5
private const val MAX_NAME = 40

/** The shared libraries of open projects: one per session, kept for the life of the process so leaving Capture does not throw away what was read. */
object CaptureLibraries {
    private var current: Pair<com.asoc.candlepunch.project.ProjectSession, CaptureLibrary>? = null
    private var scope: kotlinx.coroutines.CoroutineScope? = null

    /** The library for [session], made (and started) on first ask and replaced when another project is opened. */
    fun forSession(
        session: com.asoc.candlepunch.project.ProjectSession,
        decoder: ImageDecoder,
    ): CaptureLibrary {
        current?.takeIf { it.first === session }?.let { return it.second }
        scope?.let { (it.coroutineContext[kotlinx.coroutines.Job])?.cancel() }
        val fresh = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
        scope = fresh
        return CaptureLibrary(session, decoder, fresh).also {
            it.start()
            current = session to it
        }
    }
}

/** The texture the Camera draws on: black, as the board's black field. */
internal val CameraTexture: CanvasTexture get() = CanvasTextures.BLACK
