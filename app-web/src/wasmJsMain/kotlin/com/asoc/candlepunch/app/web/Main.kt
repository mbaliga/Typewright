// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.web

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.asoc.candlepunch.project.storage.BROWSER_PROJECTS
import com.asoc.candlepunch.project.storage.BrowserProjects
import com.asoc.candlepunch.project.storage.LocalStorageAppConfigStore
import com.asoc.candlepunch.ui.CandlepunchApp
import com.asoc.candlepunch.ui.imports.BrowserImportDestination
import com.asoc.candlepunch.ui.imports.PlatformImportSupport
import com.asoc.candlepunch.ui.project.createProjectWorkspace
import com.asoc.candlepunch.ui.settings.BuildChannel
import com.asoc.candlepunch.ui.settings.DistributionChannel
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.js.ExperimentalWasmJsInterop

/** The id of the element in index.html that the app mounts into. */
const val ROOT_ELEMENT_ID: String = "candlepunch"

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    BuildChannel.current = DistributionChannel.WEB
    // P11 WP5 (docs/PROJECT_MODEL.md §13): one ProjectWorkspace for the tab's whole life, built
    // and held here rather than inside CandlepunchApp's own default, so the visibility/unload
    // hooks below can flush this exact instance independently of Compose's own lifecycle.
    // kotlinx-browser is already on this target's classpath transitively through Compose
    // Multiplatform (gradle/libs.versions.toml's own comment on the `kotlinx-browser` version).
    val workspaceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // Projects are kept in the browser's own storage (IndexedDB) and the recent list and settings in localStorage, so the app opens
    // where it was left, in every browser, with nothing uploaded.
    val projects = BrowserProjects()
    val workspace = createProjectWorkspace(workspaceScope, storage = projects, config = LocalStorageAppConfigStore())
    // "Open a font…" and "Open project…": the browser's file input, for a font file and for a project's zip.
    PlatformImportSupport.filePicker = WebFontFilePicker()
    PlatformImportSupport.destination = BrowserImportDestination(BROWSER_PROJECTS)
    PlatformImportSupport.chooseProjectFolder = { pickProjectZip(projects) }
    // Capture: the file input, the download, and files dropped on the page (compile-verified only).
    installWebCaptureSupport(workspaceScope)

    // There is no reliable "the tab is about to close" event in a browser, so "no longer
    // visible" (switched away from, minimised, or genuinely closing) is the honest signal to
    // save by; `beforeunload` catches the one case (an actual close/navigate) that visibility
    // alone can arrive at too late to still flush from.
    document.addEventListener("visibilitychange") {
        if (documentIsHidden()) workspaceScope.launch { workspace.flush() }
    }
    window.addEventListener("beforeunload") { event ->
        // The browser does not wait for a save, so while one is still to be done it asks in its own words whether to leave.
        if (workspace.current.value?.hasUnsavedWork == true) event.preventDefault()
        workspaceScope.launch { workspace.flush() }
    }

    ComposeViewport(ROOT_ELEMENT_ID) {
        // Web only: "Download project (.zip)" (docs/PROJECT_MODEL.md §13's palette table).
        WithSigns { CandlepunchApp(workspace = workspace, supportsZipTransfer = true) }
        LaunchedEffect(Unit) {
            // The second frame starts only when the first has been drawn.
            repeat(2) { withFrameNanos { } }
            sayOpened()
        }
    }
}

/** Tells opening.js that the first page is up, so that a later error is no longer a failure to open. */
@OptIn(ExperimentalWasmJsInterop::class)
private fun sayOpened(): Unit = js("{ if (globalThis.candlepunchOpened) globalThis.candlepunchOpened() }")

/**
 * `document.visibilityState === "hidden"`. `kotlinx-browser` 0.5.0's own `org.w3c.dom.Document`
 * binding has no `visibilityState` property (confirmed at `compileKotlinWasmJs`), so this reads it
 * directly with the same `js("...")` interop `shape-preview`'s own `BrowserFontFaceVisualPreview.kt`
 * already establishes for a DOM member no typed binding covers.
 */
@OptIn(ExperimentalWasmJsInterop::class)
private fun documentIsHidden(): Boolean = js("document.visibilityState === 'hidden'")
