// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.asoc.candlepunch.ui.deck.ControlDeck
import com.asoc.candlepunch.ui.deck.DeckGeometry
import com.asoc.candlepunch.ui.deck.DeckKeyCommand
import com.asoc.candlepunch.ui.deck.DeckKeys
import com.asoc.candlepunch.ui.deck.DeckLeft
import com.asoc.candlepunch.ui.deck.DeckLeftButton
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.deck.SystemBackHandler
import com.asoc.candlepunch.ui.deck.deckKeys
import com.asoc.candlepunch.ui.glass.CommandPalette
import com.asoc.candlepunch.ui.glass.commandPaletteShortcut
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.Typography
import com.asoc.candlepunch.ui.tokens.toColor
import com.asoc.candlepunch.ui.weights.WeightSwitch
import kotlinx.coroutines.delay

/** One line of a page's ⋯ menu: [title], a mono [note] under it, and what it does. */
class PageMenuItem(
    val title: String,
    val note: String,
    val run: () -> Unit,
)

/**
 * The page frame every screen shares but the Brief and the two that are drawn on the sheet: a header ([PageHeader]) with the page's menu in it,
 * the page, and the navbar at the foot.
 *
 * [views] are this room's own views, for the navbar's upper band; a room that shares its place with another ([placeViews]) has the rooms there
 * instead. [switches] are settings of the page: they stay on the page, in a row under its header, and never on the navbar. [onBack] is given
 * by a page that lies under another, which then has a ‹ in its header, and only its own views on the band; the platform's back and Esc do the
 * same. On a page that lies under nothing they go to Font, and from there to the projects.
 *
 * [left] is [DeckLeft.CLOSE] in something that commits nothing until it is finished: the navbar then holds the red Close and the page's action
 * alone. The menu holds [menuItems], then what the whole app has.
 */
@Composable
fun SectionScaffold(
    texture: CanvasTexture,
    section: DeckSection?,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    views: List<DeckToggle> = emptyList(),
    onView: (Int) -> Unit = {},
    switches: List<DeckToggle> = emptyList(),
    onSwitch: (Int) -> Unit = {},
    /** False on a page that is about the whole font whichever weight is open, and so has no switch between weights. */
    weights: Boolean = true,
    left: DeckLeft = DeckLeft.BACK,
    onBack: (() -> Unit)? = null,
    /** What the ‹ says to a screen reader; null where something else on the page goes back and no ‹ is drawn. */
    backLabel: String? = "Back",
    menuItems: List<PageMenuItem> = emptyList(),
    /** False where the places lead nowhere yet, as with no project open. */
    places: Boolean = true,
    /** The page's one main action, or none; [onRight] runs it and [rightDimmed] says that it cannot run yet. */
    right: DeckRight = DeckRight.NONE,
    onRight: (() -> Unit)? = null,
    rightDimmed: Boolean = false,
    rightLabel: String? = null,
    /** What a tap on a dimmed right button says. */
    rightExplanation: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val nav = LocalSectionNav.current
    val openProjects = LocalOpenProjects.current
    var menuOpen by remember { mutableStateOf(false) }
    var paletteOpen by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(TOAST_MILLIS)
            toast = null
        }
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    val closing = left == DeckLeft.CLOSE
    val band =
        if (onBack != null || closing) {
            views.mapIndexed { index, toggle -> PlaceView(toggle) { onView(index) } }
        } else {
            placeViews(section, views, onView, nav)
        }

    fun leave() {
        when {
            onBack != null -> onBack()
            left == DeckLeft.NONE -> Unit
            section != DeckSection.HOME -> nav?.goTo?.invoke(DeckSection.HOME)
            else -> openProjects?.invoke()
        }
    }

    fun press(index: Int) {
        val view = band.getOrNull(index) ?: return
        if (view.toggle.enabled) view.open() else toast = view.toggle.why
    }

    fun act() {
        when {
            onRight == null -> Unit
            rightDimmed -> toast = rightExplanation ?: "Not available yet"
            else -> onRight()
        }
    }
    SystemBackHandler(enabled = left != DeckLeft.NONE) { leave() }
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .background(texture.canvas.toColor())
                .commandPaletteShortcut { paletteOpen = !paletteOpen }
                .deckKeys { command ->
                    when (command) {
                        is DeckKeyCommand.StepPlace -> {
                            DeckKeys.step(section, command.delta)?.takeIf { !closing && places }?.let { nav?.goToPlace?.invoke(it) } != null
                        }

                        is DeckKeyCommand.GoToPlace -> {
                            if (closing || !places) false else nav?.goToPlace?.invoke(command.place) != null
                        }

                        is DeckKeyCommand.StepView -> {
                            val to = band.indexOfFirst { it.toggle.on } + command.delta
                            (to in band.indices).also { if (it) press(to) }
                        }

                        DeckKeyCommand.Words -> {
                            if (closing) false else nav?.toggleWords?.invoke() != null
                        }

                        DeckKeyCommand.Leave -> {
                            true.also { leave() }
                        }
                    }
                }.focusRequester(focusRequester)
                .focusable(),
    ) {
        val clearance = deckClearance(maxWidth, maxHeight, band.isNotEmpty())
        Column(modifier = Modifier.fillMaxSize()) {
            PageHeader(
                title = title,
                subtitle = subtitle,
                texture = texture,
                onBack = onBack.takeIf { !closing && backLabel != null },
                backLabel = backLabel ?: "Back",
                onMenu = { menuOpen = !menuOpen },
                weights = weights && section != null && onBack == null && places && !closing,
                switches =
                    if (switches.isEmpty()) {
                        null
                    } else {
                        { PageSwitches(texture, switches, onRefused = { toast = it }, onSwitch = onSwitch) }
                    },
            )
            CompositionLocalProvider(LocalDeckClearance provides clearance) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
            }
        }
        ControlDeck(
            texture = texture,
            modifier = Modifier.align(Alignment.BottomCenter),
            section = section,
            left =
                when {
                    closing -> DeckLeftButton.CLOSE
                    left != DeckLeft.NONE && nav?.toggleWords != null -> DeckLeftButton.WORDS
                    else -> DeckLeftButton.NONE
                },
            wordsShown = nav?.wordsShown == true,
            right = right,
            rightDimmed = rightDimmed,
            rightLabel = rightLabel,
            views = band.map { it.toggle },
            showPlaces = !closing && places && nav != null,
            sectionStatus = nav?.statusOf ?: { null },
            onLeft = { if (closing) leave() else nav?.toggleWords?.invoke() },
            onRight = ::act,
            onView = ::press,
            onPlace = { nav?.goToPlace?.invoke(it) },
        )
        if (menuOpen) {
            PageMenu(
                texture = texture,
                items =
                    menuItems + (if (closing) emptyList() else nav?.menu.orEmpty()) +
                        findCommand(LocalShowsKeys.current) { paletteOpen = true },
                onDismiss = { menuOpen = false },
                fromHeader = true,
            )
        }
        toast?.let { SectionToast(text = it, texture = texture, modifier = Modifier.align(Alignment.BottomCenter)) }
        CommandPalette(
            visible = paletteOpen,
            onDismiss = { paletteOpen = false },
            texture = texture,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

/** The menu's last line on every page: whatever the app can do, found by its name. */
internal fun findCommand(
    showsKeys: Boolean,
    run: () -> Unit,
) = PageMenuItem("Find a command", if (showsKeys) "Ctrl or ⌘ K" else "Everything there is, by name", run)

private const val TOAST_MILLIS = 2600L

/** How much room a page leaves at its foot, so that its last line can be scrolled clear of the navbar. */
val LocalDeckClearance = compositionLocalOf { 180.dp }

/** The navbar's height on a screen [width] by [height], and a little air. */
fun deckClearance(
    width: Dp,
    height: Dp,
    hasViews: Boolean = true,
): Dp = (DeckGeometry.frame(width.value.toDouble(), height.value.toDouble(), hasViews).height + 26).dp

/**
 * A page's header: a ‹ when the page lies under another, the [title] (14, semibold) over where in it the person is (mono, 11, muted), the
 * page's own switches, and ⋯, which opens the menu. The two marks are 44 dp targets that take no room from the words.
 */
@Composable
fun PageHeader(
    title: String,
    subtitle: String,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    onMenu: (() -> Unit)? = null,
    /** Whether the page shows the open weight of the font, and so has the switch to the next one. */
    weights: Boolean = false,
    switches: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
        val besideTitle = maxWidth >= SWITCHES_BESIDE_TITLE_DP.dp
        Column {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
                if (onBack != null) HeaderMark(backLabel, texture, onBack) { ink -> drawChevron(ink) }
                Column(
                    modifier = Modifier.weight(1f).padding(start = if (onBack == null) 18.dp else 0.dp, top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(
                        text = title,
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = texture.fg.toColor(),
                            ),
                    )
                    if (subtitle.isNotEmpty()) {
                        BasicText(
                            text = subtitle,
                            style = Typography.mono(sizeSp = 11.0).copy(color = texture.muted.toColor(), letterSpacing = 0.sp),
                        )
                    }
                }
                if (besideTitle) switches?.invoke()
                if (weights) WeightSwitch(texture, Modifier.padding(start = if (besideTitle && switches != null) 14.dp else 0.dp))
                if (onMenu != null) HeaderMark("Menu", texture, onMenu) { ink -> drawDots(ink) }
            }
            if (!besideTitle && switches != null) Box(Modifier.padding(start = 11.dp, bottom = 8.dp)) { switches() }
        }
    }
}

/** From this width the page's switches stand beside its title and not under it. */
private const val SWITCHES_BESIDE_TITLE_DP = 560

/** One of the header's two marks: 44 dp to press, a drawn sign in the middle. */
@Composable
internal fun HeaderMark(
    description: String,
    texture: CanvasTexture,
    onClick: () -> Unit,
    draw: DrawScope.(Color) -> Unit,
) {
    val ink = texture.ink.toColor()
    Canvas(
        Modifier
            .size(44.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
    ) { draw(ink) }
}

/** The ⋯ of a header that is not [PageHeader]: Draw has its own, which holds the glyph and its lock. */
@Composable
internal fun MenuMark(
    texture: CanvasTexture,
    onClick: () -> Unit,
) = HeaderMark("Menu", texture, onClick) { ink -> drawDots(ink) }

private fun DrawScope.drawChevron(ink: Color) {
    val path =
        Path().apply {
            moveTo(center.x + 3.dp.toPx(), center.y - 7.dp.toPx())
            lineTo(center.x - 4.dp.toPx(), center.y)
            lineTo(center.x + 3.dp.toPx(), center.y + 7.dp.toPx())
        }
    drawPath(path, ink, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Square))
}

private fun DrawScope.drawDots(ink: Color) {
    for (step in -1..1) drawCircle(ink, 1.9.dp.toPx(), Offset(center.x + step * 6.5.dp.toPx(), center.y))
}

/** The page's settings, in a row: an ink block where one is on, with a gap between groups. One that cannot be turned on yet says why. */
@Composable
internal fun PageSwitches(
    texture: CanvasTexture,
    switches: List<DeckToggle>,
    onRefused: (String?) -> Unit,
    onSwitch: (Int) -> Unit,
) {
    val ink = texture.ink.toColor()
    val ground = texture.canvas.toColor()
    Row(verticalAlignment = Alignment.CenterVertically) {
        switches.forEachIndexed { index, switch ->
            if (switch.groupStart && index > 0) Spacer(Modifier.width(14.dp))
            Box(
                modifier =
                    Modifier
                        .heightIn(min = 44.dp)
                        .semantics {
                            role = Role.Tab
                            selected = switch.on
                        }.clickable { if (switch.enabled) onSwitch(index) else onRefused(switch.why) },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = switch.label,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = (if (switch.on) ground else ink).copy(alpha = if (switch.enabled) 1f else 0.35f),
                        ),
                    modifier =
                        Modifier
                            .background(if (switch.on) ink else Color.Transparent)
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** The header of a page with nothing in its header but words, as the screens that have no menu use it. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) = PageHeader(title = title, subtitle = subtitle, texture = texture, modifier = modifier)

/**
 * A menu: ink blocks with paper text and a mono second line. It hangs from the header's ⋯, or, for the choices of a page's main action, rises
 * from the navbar's right button. It scrolls when it is longer than the page, and a tap elsewhere closes it.
 */
@Composable
fun PageMenu(
    texture: CanvasTexture,
    items: List<PageMenuItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    fromHeader: Boolean = false,
) {
    val onInk = texture.canvas.toColor()
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        // Over the right button, which on a wide screen is in the middle of the page.
        val aside = ((maxWidth - DeckGeometry.MAX_WIDTH.dp) / 2).coerceAtLeast(0.dp)
        val place =
            if (fromHeader) {
                Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = MENU_TOP.dp, bottom = 10.dp)
            } else {
                Modifier.align(Alignment.BottomEnd).padding(end = aside + 12.dp, top = MENU_TOP.dp, bottom = MENU_BOTTOM.dp)
            }
        Column(
            modifier = place.width(MENU_WIDTH.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (item in items) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(texture.ink.toColor())
                            .clickable {
                                onDismiss()
                                item.run()
                            }.padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(text = item.title, style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, color = onInk))
                    BasicText(
                        text = item.note.uppercase(),
                        style = Typography.mono(sizeSp = 9.0).copy(color = onInk.copy(alpha = 0.72f), letterSpacing = 0.12.em),
                    )
                }
            }
        }
    }
}

private const val MENU_WIDTH = 230
private const val MENU_BOTTOM = 152
private const val MENU_TOP = 48

/** One line on the glass, in an ink block above the deck: why a control did not go anywhere. */
@Composable
fun SectionToast(
    text: String,
    texture: CanvasTexture,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.5.sp, color = texture.canvas.toColor()),
        modifier =
            modifier
                .padding(start = 18.dp, end = 18.dp, bottom = 168.dp)
                .background(texture.ink.toColor())
                .padding(horizontal = 13.dp, vertical = 10.dp),
    )
}

/** An ink block on the glass that asks before something is lost (build brief §4.5): the message, then two words to press, the one that loses nothing in bold. */
@Composable
fun ConfirmBlock(
    texture: CanvasTexture,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val onInk = texture.canvas.toColor()
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(texture.canvas.toColor().copy(alpha = 0.72f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .padding(horizontal = 18.dp)
                    .widthIn(max = 340.dp)
                    .background(texture.ink.toColor())
                    .keepsPresses()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                text = message,
                style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, lineHeight = 18.sp, color = onInk),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText(
                    text = confirmLabel,
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, color = onInk.copy(alpha = 0.85f)),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onConfirm).fingerHigh(),
                )
                BasicText(
                    text = cancelLabel,
                    style = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = onInk),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onCancel).fingerHigh(),
                )
            }
        }
    }
}
