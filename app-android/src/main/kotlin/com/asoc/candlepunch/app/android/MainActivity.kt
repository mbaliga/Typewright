// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android

import android.content.Intent
import android.os.Bundle
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.asoc.candlepunch.app.android.widget.WidgetDestination
import com.asoc.candlepunch.app.android.widget.WidgetLaunch
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.storage.AndroidFolderPicker
import com.asoc.candlepunch.ui.CandlepunchApp
import com.asoc.candlepunch.ui.capture.PlatformCaptureSupport
import com.asoc.candlepunch.ui.crash.CrashReportScreen
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.SystemBack
import com.asoc.candlepunch.ui.imports.PlatformImportSupport
import com.asoc.candlepunch.ui.rememberCandlepunchAppNavState
import com.asoc.candlepunch.ui.ship.AndroidShipSupport
import com.asoc.candlepunch.ui.ship.ShipChoice
import com.asoc.candlepunch.ui.tokens.CanvasTextures
import com.asoc.candlepunch.ui.tokens.toColor

/**
 * Hosts the shared UI, and lands a home-screen widget tap on the screen it names
 * (docs/SCREENS_V1.md §9.2). On-device behaviour is owner-verified only (CLAUDE.md law 4).
 */
class MainActivity : ComponentActivity() {
    private val app: CandlepunchApplication get() = application as CandlepunchApplication

    /** [CandlepunchApplication]'s process-scoped session; survives this Activity's own recreate. */
    val workspace: ProjectWorkspace get() = app.workspace

    private lateinit var folderPicker: AndroidFolderPicker
    private lateinit var fontPicker: AndroidFontFilePicker
    private lateinit var capturePicker: AndroidCaptureFilePicker
    private lateinit var exporter: AndroidFileExporter
    private val camera = AndroidCameraProvider()
    private var chooseShipFolder: (suspend (folderName: String) -> ShipChoice)? = null
    private val systemBack = SystemBack()

    /** The section a widget tap asked for, until the app's router has taken it. */
    private var widgetSection by mutableStateOf<DeckSection?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15 draws every app behind the system bars; this makes Android 12 to 14 do the same, so there is one layout.
        enableEdgeToEdge()
        folderPicker = AndroidFolderPicker(activityResultRegistry, contentResolver)
        // "Open a font…": the system document picker, and the folder picker for where the project goes.
        // Both are tied to this activity, so a recreated activity installs its own.
        fontPicker = AndroidFontFilePicker(activityResultRegistry, contentResolver)
        PlatformImportSupport.filePicker = fontPicker
        PlatformImportSupport.destination = AndroidImportDestination { pickProjectParentFolder() }
        PlatformImportSupport.chooseProjectFolder = { pickProjectParentFolder() }
        // Capture: the gallery and Files for pictures, the system save screen for the sheets, and the camera.
        capturePicker = AndroidCaptureFilePicker(activityResultRegistry, contentResolver)
        exporter = AndroidFileExporter(activityResultRegistry, contentResolver)
        PlatformCaptureSupport.picker = capturePicker
        PlatformCaptureSupport.exporter = exporter
        PlatformCaptureSupport.camera = camera
        // Ship writes its repository folder through the same document tree.
        val shipFolder = AndroidShipFolderChooser({ pickProjectParentFolder() }, app.storage)
        chooseShipFolder = shipFolder::choose
        AndroidShipSupport.chooseFolder = chooseShipFolder
        // Enabled only while a screen claims back, so at the app's root the system's own back, with its preview, applies.
        val backCallback =
            object : OnBackPressedCallback(false) {
                override fun handleOnBackPressed() {
                    systemBack.dispatch()
                }
            }
        onBackPressedDispatcher.addCallback(this, backCallback)
        // A recreate keeps the intent that started it; only a fresh start acts on its widget tap.
        if (savedInstanceState == null) handleWidgetTap(intent)
        val crashFile = java.io.File(filesDir, CRASH_FILE)
        val lastCrash = runCatching { if (crashFile.exists()) crashFile.readText() else null }.getOrNull()
        setContent {
            LaunchedEffect(Unit) { snapshotFlow { systemBack.isClaimed }.collect { backCallback.isEnabled = it } }
            var crash by remember { mutableStateOf(lastCrash) }
            val shown = crash
            val opening by app.widgetOpening.collectAsState()
            when {
                shown != null -> {
                    LaunchedEffect(Unit) { useBarIconsFor(darkGround = false) }
                    CrashReportScreen(
                        report = shown,
                        texture = CanvasTextures.DEFAULT,
                        onContinue = {
                            runCatching { crashFile.delete() }
                            crash = null
                        },
                    )
                }

                opening -> {
                    // The app's UI waits while a tapped project opens, so it never reopens the last one alongside it.
                    Box(Modifier.fillMaxSize().background(CanvasTextures.DEFAULT.canvas.toColor()))
                }

                else -> {
                    val navState = rememberCandlepunchAppNavState()
                    LaunchedEffect(widgetSection) {
                        widgetSection?.let {
                            navState.requestedSection = it
                            widgetSection = null
                        }
                    }
                    CandlepunchApp(
                        navState = navState,
                        workspace = workspace,
                        systemBack = systemBack,
                        onDarkGround = ::useBarIconsFor,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetTap(intent)
    }

    /** The autosave waits for a pause in the drawing; leaving the app does not wait for it (docs/PROJECT_MODEL.md §8.2). */
    override fun onStop() {
        app.saveNow()
        super.onStop()
    }

    override fun onDestroy() {
        // A pick in flight belongs to this activity; end it rather than leave it waiting for a screen that is gone.
        folderPicker.release()
        fontPicker.release()
        capturePicker.release()
        exporter.release()
        // An activity that was left can be destroyed after its successor was created, whose hooks these then are.
        if (PlatformCaptureSupport.camera === camera) PlatformCaptureSupport.camera = null
        if (AndroidShipSupport.chooseFolder === chooseShipFolder) AndroidShipSupport.chooseFolder = null
        super.onDestroy()
    }

    /** S02's folder picker (docs/PROJECT_MODEL.md §5, §13): a SAF tree, or null if the user backs out. */
    suspend fun pickProjectParentFolder(): ProjectLocation.SafTree? = folderPicker.pick()

    /** The clock and the navigation bar are drawn over the app's ground, which follows the app's theme and not only the phone's. */
    private fun useBarIconsFor(darkGround: Boolean) {
        val lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (darkGround) 0 else lightBars, lightBars)
    }

    private fun handleWidgetTap(intent: Intent?) {
        val request =
            WidgetLaunch.parse(
                action = intent?.action,
                destination = intent?.getStringExtra(WidgetLaunch.EXTRA_DESTINATION),
                projectKey = intent?.getStringExtra(WidgetLaunch.EXTRA_PROJECT_KEY),
                fromHistory = intent != null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0,
            ) ?: return
        // HOME is Candlepunch where you left it: bringing the task forward is all it takes. A PROJECT, once it
        // has opened, lands on the section it was left on.
        when (request.destination) {
            WidgetDestination.HOME -> Unit
            WidgetDestination.WORKBOOK -> widgetSection = DeckSection.WORKBOOK
            WidgetDestination.LEARN -> widgetSection = DeckSection.LEARN
            WidgetDestination.PROJECT -> request.projectKey?.let(app::openRecentFromWidget)
        }
    }
}
