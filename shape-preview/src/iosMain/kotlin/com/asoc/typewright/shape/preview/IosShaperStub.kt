// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.shape.preview

/**
 * iOS shaper: an honest stub (this interface's own KDoc: "no shaper fakes glyphs"). The plan
 * expects Skiko's `Shaper` (Skia's SkShaper over HarfBuzz) to be present in Skiko-iOS because
 * Compose text on iOS runs on Skia's paragraph stack, but that has not been checked; the
 * one-day spike (the porting plan, pull request 4, IOS-3, section 8 item 8) decides it. Until a Mac run
 * answers it this returns [ShapeResult.NotImplemented] and the UI keeps saying so.
 */
class IosShaperStub : Shaper {
    override val stack: ShapingStack = ShapingStack.SKIKO_SHAPER

    override suspend fun shape(request: ShapeRequest): ShapeResult =
        ShapeResult.NotImplemented(
            stack = stack,
            planned =
                "The iPad version does not shape text yet, so conjunct and joining previews " +
                    "(Devanagari, Naskh) show on Android and on the desktop only.",
        )
}

actual fun platformShaper(): Shaper = IosShaperStub()
