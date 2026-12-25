// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Where the navbar's two pills are. Every page draws the navbar itself, so this outlives a page: the pill slides from the place that was left
 * to the one that was opened instead of appearing there. Places are counted from 0 at the left; a view's pill is a middle and a half length in
 * radians on its ring.
 */
@Stable
class DeckMotion {
    internal val place = Animatable(UNSET)
    internal val viewCentre = Animatable(UNSET)
    internal val viewHalf = Animatable(0f)
    private var views: List<String> = emptyList()

    /** Where a finger holds the places' pill, or null. */
    internal var heldPlace: Float? by mutableStateOf(null)

    /** Where a finger holds the views' pill, or null. */
    internal var heldView: Float? by mutableStateOf(null)

    internal suspend fun toPlace(
        index: Int,
        still: Boolean,
    ) {
        val target = index.toFloat()
        if (still || place.value == UNSET) place.snapTo(target) else place.animateTo(target, SPRING)
    }

    /** Moves the views' pill to [span]; among other views than last time it is simply there, since it did not come from anywhere. */
    internal suspend fun toView(
        among: List<String>,
        span: DeckSeatSpan,
        still: Boolean,
    ) {
        val centre = span.centre.toFloat()
        val half = span.half.toFloat()
        if (still || among != views || viewCentre.value == UNSET) {
            views = among
            viewCentre.snapTo(centre)
            viewHalf.snapTo(half)
            return
        }
        coroutineScope {
            launch { viewHalf.animateTo(half, SPRING) }
            viewCentre.animateTo(centre, SPRING_FINE)
        }
    }

    internal companion object {
        const val UNSET = -1000f

        /** Quick, with one small overshoot, so a pill feels thrown and caught. */
        private val SPRING = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)
        private val SPRING_FINE = spring<Float>(dampingRatio = 0.78f, stiffness = 420f, visibilityThreshold = 0.0002f)
    }
}

/** The navbar's pills, kept by the app across pages; a navbar with none provided keeps its own. */
val LocalDeckMotion = staticCompositionLocalOf<DeckMotion?> { null }

/** True where the person has asked their device for less motion: everything that would slide is simply there. */
val LocalReducedMotion = staticCompositionLocalOf { false }
