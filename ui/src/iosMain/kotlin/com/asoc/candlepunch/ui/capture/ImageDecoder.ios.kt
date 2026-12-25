// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.capture

import com.asoc.candlepunch.engine.trace.GrayscaleRaster
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * iOS reads pictures with Skia, which the app already draws with: JPEG, PNG, GIF, BMP and WebP. The app's own pickers turn a photo
 * library's HEIC into JPEG first. Compile-verified only: nothing here has run on a device (CLAUDE.md law 4).
 */
actual fun platformImageDecoder(): ImageDecoder = IosImageDecoder

internal object IosImageDecoder : ImageDecoder {
    override suspend fun decodeGray(
        bytes: ByteArray,
        maxSide: Int,
    ): GrayscaleRaster? =
        withContext(Dispatchers.Default) {
            try {
                val bitmap = Bitmap.makeFromImage(Image.makeFromEncoded(bytes))
                val w = bitmap.width
                val h = bitmap.height
                val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
                val bgra = bitmap.readPixels(info, w * BYTES_PER_PIXEL, 0, 0) ?: return@withContext null
                val argb =
                    IntArray(w * h) { i ->
                        val at = i * BYTES_PER_PIXEL
                        (bgra[at].toInt() and 0xFF) or
                            ((bgra[at + 1].toInt() and 0xFF) shl 8) or
                            ((bgra[at + 2].toInt() and 0xFF) shl 16) or
                            ((bgra[at + 3].toInt() and 0xFF) shl 24)
                    }
                ImagePixels.grayFromArgb(w, h, argb, maxSide)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

    private const val BYTES_PER_PIXEL = 4
}
