// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
internal actual fun asksForLessMotion(): Boolean = remember { prefersLessMotion() }

private fun prefersLessMotion(): Boolean = js("globalThis.matchMedia ? matchMedia('(prefers-reduced-motion: reduce)').matches : false")
