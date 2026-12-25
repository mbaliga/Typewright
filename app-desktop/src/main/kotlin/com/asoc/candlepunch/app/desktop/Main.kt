// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.asoc.candlepunch.project.FileAppConfigStore
import com.asoc.candlepunch.project.storage.desktopConfigDir
import com.asoc.candlepunch.ui.CandlepunchApp
import com.asoc.candlepunch.ui.capture.PlatformCaptureSupport
import com.asoc.candlepunch.ui.imports.PlatformImportSupport
import com.asoc.candlepunch.ui.project.createProjectWorkspace
import com.asoc.candlepunch.ui.settings.BuildChannel
import com.asoc.candlepunch.ui.settings.DistributionChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.datatransfer.DataFlavor
import java.io.File

/** The window title. */
const val APP_TITLE: String = "Candlepunch"

private const val SHUTDOWN_FLUSH_MILLIS: Long = 3_000L

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
fun main() {
    // Desktop builds show the support link in About (docs/LICENSING.md section 3).
    BuildChannel.current = DistributionChannel.DESKTOP
    // P11 WP5 (docs/PROJECT_MODEL.md §13): one ProjectWorkspace for the app's whole run, built
    // and held here rather than inside CandlepunchApp's own default, so onCloseRequest below can
    // flush this exact instance even as the composition itself is torn down by exitApplication().
    val workspaceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // "Open a font…": the desktop's file dialogs, and a folder on disk for the project (docs/PROJECT_MODEL.md §13).
    PlatformImportSupport.filePicker = DesktopFontFilePicker()
    PlatformImportSupport.destination = DesktopImportDestination()
    PlatformImportSupport.chooseProjectFolder = ::chooseProjectFolder
    // Recent projects, settings and themes live in the computer's own folder for settings, so the app opens where it was left.
    val workspace =
        createProjectWorkspace(workspaceScope, storage = DesktopImportStorage(), config = FileAppConfigStore(desktopConfigDir()))
    // Capture: pictures and SVG drawings from a file dialog or dropped on the window, and the sheets saved with a save dialog.
    PlatformCaptureSupport.picker = DesktopCaptureFilePicker()
    PlatformCaptureSupport.exporter = DesktopFileExporter()
    PlatformCaptureSupport.acceptsDrops = true
    val dropTarget =
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val dropped =
                    try {
                        (
                            event.awtTransferable.getTransferData(
                                DataFlavor.javaFileListFlavor,
                            ) as? List<*>
                        )?.filterIsInstance<File>().orEmpty()
                    } catch (e: java.io.IOException) {
                        PlatformCaptureSupport.reportDropProblem(
                            "The dropped files could not be read: ${e.message ?: "the drag ended early"}.",
                        )
                        return true
                    } catch (e: java.awt.datatransfer.UnsupportedFlavorException) {
                        PlatformCaptureSupport.reportDropProblem("What was dropped is not a file, so Capture did not take it.")
                        return true
                    }
                workspaceScope.launch(Dispatchers.IO) {
                    val read = readDroppedFiles(dropped)
                    read.notice?.let(PlatformCaptureSupport::reportDropProblem)
                    PlatformCaptureSupport.deliverDrop(read.files)
                }
                return dropped.isNotEmpty()
            }
        }

    // The window's close button is not the only way out: Quit in a Mac's app menu ends the JVM, and on Linux a logout, `kill` or a
    // system shutdown sends SIGTERM/SIGHUP, which skips onCloseRequest and runs only JVM shutdown hooks.
    // Flush there too, bounded so a stuck write cannot hang the shutdown. SIGKILL and a crash still
    // lose the last debounced edit; the swap-protocol store keeps what was already written intact.
    val shutdownFlush =
        Thread(
            { runBlocking { withTimeoutOrNull(SHUTDOWN_FLUSH_MILLIS) { workspace.flush() } } },
            "candlepunch-shutdown-flush",
        )
    Runtime.getRuntime().addShutdownHook(shutdownFlush)

    application {
        Window(
            onCloseRequest = {
                // A debounced autosave may not have run yet (docs/PROJECT_MODEL.md §8); flush
                // before exiting rather than risk losing the last edit. runBlocking is deliberate:
                // this *is* the app's own exit path, so a brief, bounded wait for the last write
                // is the honest trade, not a stall anyone downstream will see.
                runBlocking { workspace.flush() }
                exitApplication()
            },
            title = APP_TITLE,
        ) {
            // Ubuntu Touch freezes an app soon after another one covers it, with no word that it is ending; and on any desktop,
            // looking away is a good moment to have the last edit on disk.
            val focused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(focused) {
                if (!focused) workspaceScope.launch(Dispatchers.IO) { workspace.flush() }
            }
            Box(
                Modifier.fillMaxSize().dragAndDropTarget(
                    shouldStartDragAndDrop = { it.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor) },
                    target = dropTarget,
                ),
            ) {
                CandlepunchApp(workspace = workspace)
            }
        }
    }
}
