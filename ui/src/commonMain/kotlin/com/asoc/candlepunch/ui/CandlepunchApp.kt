// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import com.asoc.candlepunch.brief.Door
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.ui.brief.BriefScreen
import com.asoc.candlepunch.ui.brief.LocalOpenBrief
import com.asoc.candlepunch.ui.brief.LocalOpenNewProjectBrief
import com.asoc.candlepunch.ui.brief.rememberBriefScreenUiState
import com.asoc.candlepunch.ui.brief.rememberBriefStateKeeper
import com.asoc.candlepunch.ui.capture.CaptureScreen
import com.asoc.candlepunch.ui.capture.CaptureView
import com.asoc.candlepunch.ui.capture.LocalOpenTemplates
import com.asoc.candlepunch.ui.capture.rememberCaptureStatus
import com.asoc.candlepunch.ui.check.CheckScreen
import com.asoc.candlepunch.ui.check.rememberCheckShipStatus
import com.asoc.candlepunch.ui.deck.DeckMotion
import com.asoc.candlepunch.ui.deck.DeckPlace
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.LocalDeckMotion
import com.asoc.candlepunch.ui.deck.LocalReducedMotion
import com.asoc.candlepunch.ui.deck.LocalSystemBack
import com.asoc.candlepunch.ui.deck.StationStatus
import com.asoc.candlepunch.ui.deck.SystemBack
import com.asoc.candlepunch.ui.deck.asksForLessMotion
import com.asoc.candlepunch.ui.draw.firstLetterInDraw
import com.asoc.candlepunch.ui.imports.FontImportHost
import com.asoc.candlepunch.ui.imports.LocalFontImport
import com.asoc.candlepunch.ui.imports.rememberFontImportController
import com.asoc.candlepunch.ui.learn.LearnScreen
import com.asoc.candlepunch.ui.project.LocalNameFirst
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.LocalZipTransferSupported
import com.asoc.candlepunch.ui.project.NameFirst
import com.asoc.candlepunch.ui.project.NameFirstPanel
import com.asoc.candlepunch.ui.project.ProjectResumeEffect
import com.asoc.candlepunch.ui.project.SaveTroublePanel
import com.asoc.candlepunch.ui.project.rememberOpenProject
import com.asoc.candlepunch.ui.project.rememberProjectStationStatus
import com.asoc.candlepunch.ui.project.rememberProjectWorkspace
import com.asoc.candlepunch.ui.project.rememberSaveTrouble
import com.asoc.candlepunch.ui.settings.AboutScreen
import com.asoc.candlepunch.ui.settings.SettingsScreen
import com.asoc.candlepunch.ui.settings.ThemeEditorScreen
import com.asoc.candlepunch.ui.settings.ThemeEditorState
import com.asoc.candlepunch.ui.sheet.CandlepunchSheet
import com.asoc.candlepunch.ui.shell.GlyphNav
import com.asoc.candlepunch.ui.shell.HomeScreen
import com.asoc.candlepunch.ui.shell.HomeView
import com.asoc.candlepunch.ui.shell.LocalGlyphNav
import com.asoc.candlepunch.ui.shell.LocalOpenProjects
import com.asoc.candlepunch.ui.shell.LocalOpenSettings
import com.asoc.candlepunch.ui.shell.LocalSectionNav
import com.asoc.candlepunch.ui.shell.PageMenuItem
import com.asoc.candlepunch.ui.shell.ProjectsScreen
import com.asoc.candlepunch.ui.shell.SectionNav
import com.asoc.candlepunch.ui.shell.WordsScreen
import com.asoc.candlepunch.ui.shell.aFingersReach
import com.asoc.candlepunch.ui.shell.sectionFor
import com.asoc.candlepunch.ui.ship.ShipScreen
import com.asoc.candlepunch.ui.theme.AppearanceState
import com.asoc.candlepunch.ui.theme.LocalAppearance
import com.asoc.candlepunch.ui.theme.Theme
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import com.asoc.candlepunch.ui.tokens.toColor
import com.asoc.candlepunch.ui.trace.TraceScreen
import com.asoc.candlepunch.ui.workbook.WorkbookScreen
import com.asoc.candlepunch.ui.workbook.rememberWorkbookScreenUiState

/**
 * The app: one router, one navbar.
 *
 * The router ([CandlepunchAppNavState]) holds which room is open and what lies over it. Every page draws the navbar itself and reaches the
 * router through [LocalSectionNav]: the lower band goes to the five places from anywhere, the upper band to the views of the open one, and the
 * left button shows the font in words and comes back. Learn, the Workbook, the projects and Settings are in the menu every header has. Draw
 * and Space are two regions of one sheet ([CandlepunchSheet], kept in composition so its camera and tool survive a trip to another place). The
 * Brief opens over the section it was opened from and keeps its answers when the person leaves it ([rememberBriefStateKeeper]).
 *
 * [workspace] is the app-wide project holder, reachable everywhere through [LocalProjectWorkspace];
 * its own default is an in-memory stopgap, and each platform's `main()` passes its own so its
 * lifecycle hooks can reach the same instance. [supportsZipTransfer] is passed by the web app only.
 * [systemBack] lets the platform's back reach whichever screen is on top. [onDarkGround] is told
 * whether the theme's ground is dark, now and whenever it changes, so a platform that draws its own
 * marks over the app (Android's status bar) can keep them readable.
 */
@Composable
fun CandlepunchApp(
    modifier: Modifier = Modifier,
    navState: CandlepunchAppNavState = rememberCandlepunchAppNavState(),
    workspace: ProjectWorkspace = rememberProjectWorkspace(),
    supportsZipTransfer: Boolean = false,
    systemBack: SystemBack? = null,
    onDarkGround: (Boolean) -> Unit = {},
) {
    // Guarded: a caller that already holds a live session across this composable's own recreate
    // must not have it silently replaced by whatever the workspace would reopen from disk.
    LaunchedEffect(workspace) {
        if (workspace.current.value == null) workspace.reopenLast()
        val reopened = workspace.current.value
        if (reopened == null) {
            // First launch, or nothing to reopen: the app's root is Projects.
            navState.openProjects()
        } else {
            // Back on the section the project was left on.
            workspace.recents.value
                .firstOrNull { it.location == reopened.store.location }
                ?.let { navState.goToSection(sectionFor(it)) }
        }
        navState.settled = true
    }
    // A section asked for from outside the app waits for that, or reopening the last project would override it.
    LaunchedEffect(navState.requestedSection, navState.settled) {
        val requested = navState.requestedSection
        if (requested != null && navState.settled) {
            navState.goToSection(requested)
            navState.requestedSection = null
        }
    }
    val fontImport = rememberFontImportController(inWorkspace = workspace) { navState.goToSection(DeckSection.HOME) }
    val briefKeeper = rememberBriefStateKeeper()
    val scope = rememberCoroutineScope()
    val appearance = remember(workspace) { AppearanceState(workspace.appConfig, scope) }
    LaunchedEffect(appearance) { appearance.load() }
    val texture = appearance.resolve(isSystemInDarkTheme()).toTexture()
    LaunchedEffect(texture.dark) { onDarkGround(texture.dark) }
    val density = LocalDensity.current
    val session = workspace.current.collectAsState().value
    val trouble = rememberSaveTrouble(workspace)
    val nameFirst = remember(session) { NameFirst() }
    val lettersToSet = session != null && hasLetters(session)
    val nav =
        SectionNav(
            current = navState.section,
            goTo = navState::goToSection,
            goToPlace = navState::goToPlace,
            goToSheets = { navState.goToCapture(CaptureView.SHEETS) },
            goToCells = { navState.goToCapture(CaptureView.CELLS) },
            goToWeights = { navState.goToHome(HomeView.WEIGHTS) },
            statusOf = rememberDeckStatus(workspace),
            wordsShown = navState.wordsShown,
            toggleWords = if (lettersToSet && !navState.showProjects) navState::toggleWords else null,
            menu =
                listOfNotNull(
                    if (trouble.isPutAway) PageMenuItem("Not saved", "What to do about it", trouble::bringBack) else null,
                    PageMenuItem("Projects", "Open another, or start one", navState::openProjects),
                    PageMenuItem("Learn", "Lineages, anatomy, a scrapbook", navState::openLearn),
                    PageMenuItem("Workbook", "Twelve tasks to a finished font", navState::openWorkbook),
                    PageMenuItem("Settings", "Theme, text size, haptics", navState::openSettings),
                ),
        )
    val motion = remember { DeckMotion() }
    CompositionLocalProvider(
        LocalProjectWorkspace provides workspace,
        LocalZipTransferSupported provides supportsZipTransfer,
        LocalOpenBrief provides navState::openBrief,
        LocalSystemBack provides systemBack,
        LocalOpenNewProjectBrief provides navState::openNewProjectBrief,
        LocalSectionNav provides nav,
        LocalNameFirst provides nameFirst,
        LocalViewConfiguration provides aFingersReach(),
        LocalDeckMotion provides motion,
        LocalReducedMotion provides (LocalReducedMotion.current || asksForLessMotion()),
        LocalFontImport provides fontImport,
        LocalOpenTemplates provides navState::openTemplates,
        LocalGlyphNav provides
            GlyphNav(
                current = navState.currentGlyph,
                open = navState::openGlyph,
                select = { navState.currentGlyph = it },
            ),
        LocalAppearance provides appearance,
        LocalOpenSettings provides navState::openSettings,
        LocalOpenProjects provides navState::openProjects,
        LocalDensity provides Density(density.density, density.fontScale * appearance.settings.textScale.toFloat()),
    ) {
        ProjectResumeEffect(section = navState.section, glyph = navState.currentGlyph) { navState.currentGlyph = it }
        // The ground runs under the system's bars; the glass stays clear of the gesture bar, a cutout and the keyboard.
        // The status bar is left to each header, which draws under it.
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(texture.canvas.toColor())
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            val onSheet = navState.section == DeckSection.DRAW || navState.section == DeckSection.SPACE
            val sheetShows =
                onSheet && !navState.showProjects && !navState.wordsShown && !navState.showBrief && navState.overlay == null
            CandlepunchSheet(
                // Behind another page the sheet keeps its camera and its tool, and is nothing to a screen reader or to the Tab key.
                modifier = Modifier.fillMaxSize().then(if (sheetShows) Modifier else Modifier.outOfReach()),
                initialTexture = texture,
                section = if (onSheet) navState.section else DeckSection.DRAW,
                onSectionChanged = { if (onSheet && !navState.showBrief) navState.section = it },
                deckVisible = onSheet && !navState.showBrief && !navState.wordsShown,
            )
            // What a page was scrolled to and which view it was on are kept while another is open, by the page's name, for this project.
            val pages = key(session) { rememberSaveableStateHolder() }
            when {
                navState.showProjects -> {
                    ProjectsScreen(texture = texture, onOpened = navState::goToSection, modifier = Modifier.fillMaxSize())
                }

                navState.overlay == AppOverlay.SETTINGS -> {
                    SettingsScreen(
                        appearance = appearance,
                        texture = texture,
                        section = navState.section,
                        onBack = navState::closeOverlay,
                        onCustomTheme = navState::openThemeEditor,
                        onAbout = navState::openAbout,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                navState.overlay == AppOverlay.THEME_EDITOR && navState.editorBase != null -> {
                    val base = navState.editorBase!!
                    val editor =
                        remember(navState.editorToken) {
                            ThemeEditorState(
                                base,
                                appearance.freshId(navState.editorExisting?.name ?: "${base.name} copy"),
                                navState.editorExisting,
                            )
                        }
                    ThemeEditorScreen(
                        state = editor,
                        section = navState.section,
                        onSave = {
                            appearance.saveTheme(it)
                            navState.closeOverlay()
                        },
                        onLeave = navState::closeOverlay,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                navState.overlay == AppOverlay.ABOUT -> {
                    AboutScreen(
                        texture = texture,
                        section = navState.section,
                        onBack = navState::closeOverlay,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                navState.wordsShown -> {
                    Words(navState, texture)
                }

                navState.showBrief -> {
                    val briefState = rememberBriefScreenUiState(briefKeeper)
                    // Callers can ask for a specific door (References from Workbook Task 1); applied once, then cleared.
                    LaunchedEffect(navState.pendingBriefDoor) {
                        navState.pendingBriefDoor?.let { door ->
                            briefState.chooseDoor(door)
                            navState.pendingBriefDoor = null
                        }
                    }
                    LaunchedEffect(navState.pendingNewProject) {
                        if (navState.pendingNewProject) {
                            briefState.beginNewProject()
                            navState.pendingNewProject = false
                        }
                    }
                    BriefScreen(
                        modifier = Modifier.fillMaxSize(),
                        texture = texture,
                        // Back from the doors leaves the Brief for the section it was opened from.
                        onBack = navState::closeBrief,
                        state = briefState,
                        // Start drawing leaves the Brief for the sheet.
                        onStartDrawing = { navState.goToSection(DeckSection.DRAW) },
                        onOpenLearn = { navState.goToSection(DeckSection.LEARN) },
                        section = navState.briefFrom,
                    )
                }

                navState.section == DeckSection.HOME -> {
                    pages.SaveableStateProvider(DeckSection.HOME.name) {
                        HomeScreen(
                            texture = texture,
                            modifier = Modifier.fillMaxSize(),
                            onOpenDraw = { navState.goToSection(DeckSection.DRAW) },
                            onOpenWorkbook = { navState.goToSection(DeckSection.WORKBOOK) },
                            askedView = navState.askedHomeView,
                            onAskedViewShown = { navState.askedHomeView = null },
                        )
                    }
                }

                navState.section == DeckSection.LEARN -> {
                    pages.SaveableStateProvider(DeckSection.LEARN.name) {
                        LearnScreen(modifier = Modifier.fillMaxSize(), texture = texture, onBack = navState::closeLearn)
                    }
                }

                navState.section == DeckSection.WORKBOOK -> {
                    pages.SaveableStateProvider(DeckSection.WORKBOOK.name) {
                        WorkbookScreen(
                            modifier = Modifier.fillMaxSize(),
                            texture = texture,
                            onBack = navState::closeWorkbook,
                            uiState = rememberWorkbookScreenUiState(),
                        )
                    }
                }

                navState.section == DeckSection.CAPTURE -> {
                    pages.SaveableStateProvider(DeckSection.CAPTURE.name) {
                        key(navState.captureAsk) {
                            CaptureScreen(
                                texture = texture,
                                modifier = Modifier.fillMaxSize(),
                                startOnTemplates = navState.pendingTemplates,
                                initialView = navState.pendingCaptureView,
                            )
                        }
                        LaunchedEffect(navState.captureAsk) {
                            navState.pendingTemplates = false
                            navState.pendingCaptureView = null
                        }
                    }
                }

                navState.section == DeckSection.TRACE -> {
                    pages.SaveableStateProvider(DeckSection.TRACE.name) {
                        TraceScreen(texture = texture, modifier = Modifier.fillMaxSize())
                    }
                }

                navState.section == DeckSection.CHECK -> {
                    pages.SaveableStateProvider(DeckSection.CHECK.name) {
                        CheckScreen(texture = texture, modifier = Modifier.fillMaxSize())
                    }
                }

                navState.section == DeckSection.SHIP -> {
                    pages.SaveableStateProvider(DeckSection.SHIP.name) {
                        ShipScreen(texture = texture, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            // Late, so the import's audit covers whichever screen the person started it from.
            fontImport?.let { FontImportHost(controller = it, texture = texture, modifier = Modifier.fillMaxSize()) }
            NameFirstPanel(nameFirst, texture)
            SaveTroublePanel(trouble, texture)
        }
    }
}

/** Takes what this covers out of the accessibility tree and out of the way of the keyboard's focus. */
private fun Modifier.outOfReach(): Modifier =
    clearAndSetSemantics {}
        .focusProperties { onEnter = { cancelFocusChange() } }
        .focusGroup()

/** The states that sit under a section (SCREENS_V1 S21–S23). */
enum class AppOverlay { SETTINGS, THEME_EDITOR, ABOUT }

/**
 * The router's state: the current [section], whether the font is showing in words ([wordsShown]), and whether the
 * Brief is open over the section it was opened from ([briefFrom]). A plain class over Compose state,
 * constructible in any state with no simulated gesture. [showLearn], [showWorkbook] and [showBrief]
 * read the same state, so each screen is reachable and testable by its own name.
 */
class CandlepunchAppNavState(
    initialShowLearn: Boolean = false,
    initialShowWorkbook: Boolean = false,
    initialShowBrief: Boolean = false,
    initialSection: DeckSection =
        when {
            initialShowLearn -> DeckSection.LEARN
            initialShowWorkbook -> DeckSection.WORKBOOK
            else -> DeckSection.HOME
        },
    initialBriefFrom: DeckSection = DeckSection.HOME,
) {
    /** The section the app is on: Home is where it starts. */
    var section: DeckSection by mutableStateOf(initialSection)
        internal set

    var showBrief: Boolean by mutableStateOf(initialShowBrief)
        internal set

    /** The glyph Draw and Space are on, by name; null until one is chosen. The open project's resume point is where it is remembered. */
    var currentGlyph: String? by mutableStateOf(null)

    /** Makes [name] the current glyph and goes to Draw. */
    fun openGlyph(name: String) {
        currentGlyph = name
        goToSection(DeckSection.DRAW)
    }

    /** [openTemplates] was called: Capture opens on Templates, consumed (and cleared) by the Capture branch. */
    var pendingTemplates: Boolean by mutableStateOf(false)
        internal set

    /** Goes to Capture on its Templates state: where New project's "draw on paper" leads. */
    fun openTemplates() {
        pendingTemplates = true
        captureAsk += 1
        goToSection(DeckSection.CAPTURE)
    }

    /** A section something outside the app asked for (a home-screen widget's tap); taken once the app has [settled]. */
    var requestedSection: DeckSection? by mutableStateOf(null)

    /** True once the last project has been reopened, or there was none; until then the router has not chosen its first section. */
    internal var settled: Boolean by mutableStateOf(false)

    /** True while the font is showing in words over the page the person is on ([WordsScreen]); leaving goes back to that page. */
    var wordsShown: Boolean by mutableStateOf(false)
        internal set

    fun toggleWords() {
        wordsShown = !wordsShown
    }

    /** The room each place was left on, so that coming back to Capture or Finish comes back to where the work was. */
    private val lastRoom = mutableMapOf<DeckPlace, DeckSection>()

    /**
     * Goes to [place]: to the room of it that was open last. Pressed while the place is already open, it uncovers what lies over its room
     * (the words, Settings, the Brief); with nothing over it, it goes to the place's first room.
     */
    fun goToPlace(place: DeckPlace) {
        val here = section in place.sections
        val covered = wordsShown || overlay != null || showBrief || showProjects
        goToSection(
            when {
                here && covered -> section
                here -> place.sections.first()
                else -> lastRoom[place] ?: place.sections.first()
            },
        )
    }

    /** The view of Capture that was asked for by name, consumed by the Capture branch; [captureAsk] changes with each ask. */
    var pendingCaptureView: CaptureView? by mutableStateOf(null)
        internal set
    var captureAsk: Int by mutableStateOf(0)
        private set

    /** The view of the Font place another page asked for, until it shows. */
    var askedHomeView: HomeView? by mutableStateOf(null)

    /** Goes to the Font place on [view], whatever it showed last. */
    fun goToHome(view: HomeView) {
        askedHomeView = view
        goToSection(DeckSection.HOME)
    }

    /** Goes to Capture on [view], from another room of its place. */
    fun goToCapture(view: CaptureView) {
        pendingCaptureView = view
        captureAsk += 1
        goToSection(DeckSection.CAPTURE)
    }

    /** True while Projects (S01), the app's root, covers the screen. */
    var showProjects: Boolean by mutableStateOf(false)
        internal set

    fun openProjects() {
        showBrief = false
        wordsShown = false
        overlay = null
        showProjects = true
    }

    /** A state that sits under the current section, which stays current but dimmed and inert: Settings, the theme editor or About. */
    var overlay: AppOverlay? by mutableStateOf(null)
        internal set

    /** The theme the editor opened with, and the custom theme it is editing (null for a new one); [editorToken] changes on each open so its state starts fresh. */
    var editorBase: Theme? by mutableStateOf(null)
        private set
    var editorExisting: Theme? by mutableStateOf(null)
        private set
    var editorToken: Int by mutableStateOf(0)
        private set

    fun openSettings() {
        wordsShown = false
        overlay = AppOverlay.SETTINGS
    }

    fun openAbout() {
        overlay = AppOverlay.ABOUT
    }

    fun openThemeEditor(
        base: Theme,
        existing: Theme? = null,
    ) {
        editorBase = base
        editorExisting = existing
        editorToken += 1
        overlay = AppOverlay.THEME_EDITOR
    }

    /** Back from an overlay: the editor and About go back to Settings, and Settings goes back to the screen under it. */
    fun closeOverlay() {
        overlay = if (overlay == AppOverlay.SETTINGS) null else AppOverlay.SETTINGS
    }

    val showLearn: Boolean get() = section == DeckSection.LEARN && !showBrief
    val showWorkbook: Boolean get() = section == DeckSection.WORKBOOK && !showBrief

    /** A door [openBrief] was asked to open straight into, consumed (and cleared) by the Brief branch. */
    var pendingBriefDoor: Door? by mutableStateOf(null)
        internal set

    /** [openNewProjectBrief] was called: the Brief opens on the new-project step, consumed like [pendingBriefDoor]. */
    var pendingNewProject: Boolean by mutableStateOf(false)
        internal set

    /** The section the Brief was opened from, which stays current and live on its deck: Home, or Workbook when opened from Task 1. */
    var briefFrom: DeckSection by mutableStateOf(initialBriefFrom)
        internal set

    /**
     * Goes to [target] from anywhere, closing the Brief and the words. The Brief's answers are kept
     * either way, because its state lives outside this screen.
     */
    fun goToSection(target: DeckSection) {
        showBrief = false
        wordsShown = false
        overlay = null
        showProjects = false
        section = target
        DeckPlace.of(target)?.let { lastRoom[it] = target }
    }

    fun openLearn() = goToSection(DeckSection.LEARN)

    /** Back from Learn goes up one level: Home. */
    fun closeLearn() = goToSection(DeckSection.HOME)

    fun openWorkbook() = goToSection(DeckSection.WORKBOOK)

    /** Back from Workbook goes up one level: Home. */
    fun closeWorkbook() = goToSection(DeckSection.HOME)

    /**
     * Opens the Brief over [from] (Home, or Workbook from Task 1), on [door] when given, otherwise on
     * the doors, or the Guide once there are answers.
     */
    fun openBrief(
        door: Door? = null,
        from: DeckSection = DeckSection.HOME,
    ) {
        briefFrom = from
        section = from
        wordsShown = false
        showBrief = true
        pendingBriefDoor = door
    }

    /** What "New project…" calls once the project exists: opens the Brief on S02's second step, the new-project board. */
    fun openNewProjectBrief() {
        openBrief(null)
        pendingNewProject = true
    }

    /** Back from the Brief's doors: leaves it for the section it was opened from. */
    fun closeBrief() {
        showBrief = false
    }

    internal fun save(): List<Int> = listOf(section.ordinal, if (showBrief) 1 else 0, briefFrom.ordinal)

    internal companion object {
        fun restore(saved: List<Int>) =
            CandlepunchAppNavState(
                initialShowBrief = saved[1] == 1,
                initialSection = DeckSection.entries[saved[0]],
                initialBriefFrom = DeckSection.entries[saved[2]],
            )

        val Saver = listSaver<CandlepunchAppNavState, Int>(save = { it.save() }, restore = ::restore)
    }
}

/** Remembers a [CandlepunchAppNavState] across recomposition and across the process being recreated, on Home unless told otherwise. */
@Composable
fun rememberCandlepunchAppNavState(
    initialShowLearn: Boolean = false,
    initialShowWorkbook: Boolean = false,
    initialShowBrief: Boolean = false,
): CandlepunchAppNavState =
    rememberSaveable(saver = CandlepunchAppNavState.Saver) {
        CandlepunchAppNavState(initialShowLearn, initialShowWorkbook, initialShowBrief)
    }

/** The font in words over the room the router is on. It follows the project itself, so that the app around it does not redraw with every edit. */
@Composable
private fun Words(
    navState: CandlepunchAppNavState,
    texture: CanvasTexture,
) {
    val project = rememberOpenProject()
    val font = project?.font
    if (project == null || font == null) {
        LaunchedEffect(Unit) { navState.wordsShown = false }
        return
    }
    WordsScreen(
        texture = texture,
        project = project,
        font = font,
        section = navState.section,
        // Draw and Space start on a letter of their own until the person picks one.
        glyph = navState.currentGlyph ?: remember(project.session) { firstLetterInDraw(project) },
        onBack = { navState.wordsShown = false },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Whether [session]'s font has a drawing to set in words, followed as it changes. It recomposes its caller only when the answer changes. */
@Composable
private fun hasLetters(session: ProjectSession): Boolean {
    val state = session.state.collectAsState()
    val has by remember(session) {
        derivedStateOf {
            state.value.font.masters
                .firstOrNull()
                ?.ufo
                ?.glyphs
                ?.any { it.contours.isNotEmpty() && it.unicodes.isNotEmpty() } == true
        }
    }
    return has
}

/** One status function for the deck: Check and Ship from Candlepunch's own checks, Draw and Trace from the project's locks and outliers, Capture from the sheets held. */
@Composable
private fun rememberDeckStatus(workspace: ProjectWorkspace): (DeckSection) -> StationStatus? {
    val project = rememberProjectStationStatus(workspace)
    val checkShip = rememberCheckShipStatus(workspace)
    val capture = rememberCaptureStatus(workspace)
    return remember(project, checkShip, capture) { { section -> checkShip(section) ?: project(section) ?: capture(section) } }
}
