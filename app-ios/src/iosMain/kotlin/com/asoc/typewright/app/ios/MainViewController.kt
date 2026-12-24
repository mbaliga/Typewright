// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.typewright.app.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.asoc.typewright.compile.IosFontc
import com.asoc.typewright.project.ProjectWorkspace
import com.asoc.typewright.project.storage.IosAppConfigStore
import com.asoc.typewright.project.storage.IosStorageProvider
import com.asoc.typewright.ui.TypewrightApp
import com.asoc.typewright.ui.capture.PlatformCaptureSupport
import com.asoc.typewright.ui.imports.PlatformImportSupport
import com.asoc.typewright.ui.project.createProjectWorkspace
import com.asoc.typewright.ui.settings.BuildChannel
import com.asoc.typewright.ui.settings.DistributionChannel
import com.asoc.typewright.ui.ship.IosShipSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import platform.UIKit.UIViewController

// One ProjectWorkspace for the process, built outside Compose so the Swift shell can flush it when
// the scene leaves the foreground (docs/PROJECT_MODEL.md section 13 asks every platform to flush
// on exit; iOS never sends a "closing" signal, only scene-phase changes).
private val workspaceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private val storage: IosStorageProvider by lazy { IosStorageProvider() }

private val workspace: ProjectWorkspace by lazy {
    createProjectWorkspace(
        scope = workspaceScope,
        storage = storage,
        config = IosAppConfigStore(),
    )
}

/**
 * Gives the app its font compiler and Google Fonts' checks: Xcode links fontc into the app, not into this framework, so Swift hands its calls over before
 * [mainViewController]. [compile] takes the UFO's path and the font's, and answers the library's report.
 */
fun connectFontCompiler(
    version: () -> String?,
    compile: (source: String, output: String) -> String?,
    check: (font: String, name: String) -> String?,
    stopChecking: () -> Unit,
) {
    IosFontc.connect(version, compile, check, stopChecking)
}

/** The root view controller for the SwiftUI shell: the existing Typewright app, unchanged, with the system's own pickers behind it. */
fun mainViewController(): UIViewController {
    BuildChannel.current = DistributionChannel.APP_STORE
    PlatformImportSupport.filePicker = IosFontFilePicker()
    PlatformImportSupport.destination = IosImportDestination(storage)
    PlatformCaptureSupport.picker = IosCaptureFilePicker()
    PlatformCaptureSupport.exporter = IosFileExporter()
    IosShipSupport.folderFor = IosShipFolder(storage)::folderFor
    return ComposeUIViewController { TypewrightApp(workspace = workspace) }
}

/** Writes any pending edit to disk now. The shell calls it when the scene goes inactive or to the background. */
fun flushWorkspace() {
    runBlocking { workspace.flush() }
}
