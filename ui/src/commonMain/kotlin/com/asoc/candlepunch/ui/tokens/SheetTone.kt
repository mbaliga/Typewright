// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.tokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** A sheet lying on this ground, as the navbar's bands do: lighter than it; on a white ground, where nothing is lighter, a shade darker. */
internal fun CanvasTexture.sheetOver(): Color {
    val ground = canvas.toColor()
    return when {
        dark -> lerp(ground, Color.White, DARK_LIFT)
        ground.red + ground.green + ground.blue > NEAR_WHITE -> lerp(ground, ink.toColor(), WHITE_DROP)
        else -> lerp(ground, Color.White, LIFT)
    }
}

private const val LIFT = 0.62f
private const val DARK_LIFT = 0.12f
private const val WHITE_DROP = 0.07f

/** The three channels of a ground summed, from which it is as good as white. */
private const val NEAR_WHITE = 2.94f
