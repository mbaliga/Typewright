// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.runtime.staticCompositionLocalOf

/** Opens Settings (S21) over the current section; null where nothing provided it. */
val LocalOpenSettings = staticCompositionLocalOf<(() -> Unit)?> { null }
