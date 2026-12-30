// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.runtime.Composable

/** Whether the person has asked their device, or their browser, for less motion. A desktop does not say. */
@Composable
internal expect fun asksForLessMotion(): Boolean
