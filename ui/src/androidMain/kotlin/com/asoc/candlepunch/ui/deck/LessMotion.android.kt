// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** "Remove animations" in Android's accessibility settings sets the length of every animation to nothing. */
@Composable
internal actual fun asksForLessMotion(): Boolean {
    val settings = LocalContext.current.contentResolver
    return remember(settings) { Settings.Global.getFloat(settings, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}
