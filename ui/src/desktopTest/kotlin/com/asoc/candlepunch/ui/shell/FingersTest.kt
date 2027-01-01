// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import kotlin.test.Test
import kotlin.test.assertEquals

/** A small thing is pressed by a finger that lands beside it, and never in place of what the finger is on. */
class FingersTest {
    /** Two links 20 high, 5 apart: what a touch at ([x], [y]) presses. */
    private fun touch(
        x: Float,
        y: Float,
    ): List<String> {
        val pressed = mutableListOf<String>()
        ImageComposeScene(width = 200, height = 200, density = Density(1f)) {
            CompositionLocalProvider(LocalViewConfiguration provides aFingersReach()) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.offset(x = 50.dp, y = 50.dp).size(width = 60.dp, height = 20.dp).clickable { pressed += "first" })
                    Box(Modifier.offset(x = 50.dp, y = 75.dp).size(width = 60.dp, height = 20.dp).clickable { pressed += "second" })
                }
            }
        }.use { scene ->
            scene.render(0)
            val at = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Press, at, type = PointerType.Touch)
            scene.render(16_000_000)
            scene.sendPointerEvent(PointerEventType.Release, at, type = PointerType.Touch)
            scene.render(32_000_000)
        }
        return pressed
    }

    @Test
    fun aTouchJustAboveALinkPressesIt() {
        assertEquals(listOf("first"), touch(80f, 41f))
        assertEquals(emptyList(), touch(80f, 20f), "and one well above it presses nothing")
    }

    @Test
    fun aTouchOnOneOfTwoCloseLinksPressesThatOne() {
        assertEquals(listOf("first"), touch(80f, 68f))
        assertEquals(listOf("second"), touch(80f, 77f))
    }
}
