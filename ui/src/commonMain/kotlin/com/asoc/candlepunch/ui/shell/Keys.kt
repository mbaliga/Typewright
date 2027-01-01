// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput

/** Whether there has been any sign of a keyboard: a mouse, which seldom comes alone, or a key held with Ctrl or Command. */
@Stable
internal class KeysSeen {
    var seen: Boolean by mutableStateOf(false)
}

/** Whether menus and lists show the key that does the same. On a phone or a tablet that is only touched they say nothing and take room. */
internal val LocalShowsKeys = compositionLocalOf { true }

/** Watches what the app is used with until [keys] has seen a sign of a keyboard. */
internal fun Modifier.looksForKeys(keys: KeysSeen): Modifier =
    pointerInput(keys) {
        awaitPointerEventScope {
            while (!keys.seen) {
                if (awaitPointerEvent(PointerEventPass.Initial).changes.any { it.type == PointerType.Mouse }) keys.seen = true
            }
        }
    }.onPreviewKeyEvent { event ->
        if (event.isCtrlPressed || event.isMetaPressed) keys.seen = true
        false
    }
