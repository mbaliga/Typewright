// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The platform's back (Android's back button or gesture, the browser's back) as one handler the
 * screen on top can claim. A screen that has a deck claims it and does exactly what the deck's left
 * circle does; the host asks [dispatch] first and only goes on to its own default when nothing
 * claimed it. The latest claim answers, and when it is released the claim under it answers again, so
 * closing the Camera leaves Capture's own back in place.
 */
class SystemBack {
    private class Claim(
        val onBack: () -> Unit,
    )

    private val claims = mutableStateListOf<Claim>()

    /** Whether a screen wants back now; Android's back callback is enabled only while this is true, so the system's own back can preview what it does. */
    val isClaimed: Boolean get() = claims.isNotEmpty()

    internal fun claim(onBack: () -> Unit): () -> Unit {
        val claim = Claim(onBack)
        claims += claim
        return { claims -= claim }
    }

    /** Runs the latest claimed handler and returns true, or returns false when nothing claimed back. */
    fun dispatch(): Boolean {
        val claim = claims.lastOrNull() ?: return false
        claim.onBack()
        return true
    }
}

val LocalSystemBack = staticCompositionLocalOf<SystemBack?> { null }

/** Claims the system back for as long as this is in the composition and [enabled]. */
@Composable
fun SystemBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
) {
    val registry = LocalSystemBack.current
    val latest = rememberUpdatedState(onBack)
    DisposableEffect(registry, enabled) {
        val release = if (enabled) registry?.claim { latest.value() } else null
        onDispose { release?.invoke() }
    }
}
