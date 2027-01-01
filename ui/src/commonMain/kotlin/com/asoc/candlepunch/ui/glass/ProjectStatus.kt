// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.asoc.candlepunch.ui.project.LocalProjectWorkspace
import com.asoc.candlepunch.ui.project.saveStatusWord

/**
 * The line under a page title that says which project is open and whether it is saved:
 * `"<name> · saved/saving/in this tab only"` (docs/PROJECT_MODEL.md §13), read from
 * [LocalProjectWorkspace], or [NO_PROJECT_STATUS] when none is open.
 */
@Composable
fun projectStatusText(): String {
    val workspace = LocalProjectWorkspace.current
    val session =
        workspace
            ?.current
            ?.collectAsState()
            ?.value ?: return NO_PROJECT_STATUS
    val name =
        session.state
            .collectAsState()
            .value.meta.manifest.name
    val status = session.saveStatus.collectAsState().value
    return "$name · ${saveStatusWord(status, inBrowser = workspace.keepsItself(session.store.location))}"
}

/** The status line with no project open. */
const val NO_PROJECT_STATUS = "No project open"
