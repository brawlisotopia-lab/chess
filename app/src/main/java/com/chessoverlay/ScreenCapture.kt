package com.chessoverlay

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * On-demand single-frame screen capture using MediaProjection + ImageReader.
 * No continuous capture loop: captures exactly one frame when requested.
 */
class ScreenCapture(
    private val mediaProjection: MediaProjection,
    private val width: Int,
    private val height: Int,
    private val densityDpi: Int
) {
    private val handler = Handler(Looper.getMainLooper())

    suspend fun captureOnce(timeoutMs: Long = 1500L): Bitmap? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            var virtualDisplay: VirtualDisplay? = null
            var completed = false

            fun cleanup() {
                virtualDisplay?.release()
                virtualDisplay = null
                imageReader.close()
            }

            cont.invokeOnCancellation {
                cleanup()
            }

            imageReader.setOnImageAvailableListener({ reader ->
                if (completed) return@setOnImageAvailableListener
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                completed = true
                try {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width

                    val rawBitmap = Bitmap.createBitmap(
                        width + rowPadding / pixelStride,
                        height,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)

                    val cropped = if (rowPadding == 0) {
                        rawBitmap
                    } else {
                        Bitmap.createBitmap(rawBitmap, 0, 0, width, height).also {
                            rawBitmap.recycle()
                        }
                    }
                    cont.resume(cropped)
                } catch (e: Exception) {
                    cont.resume(null)
                } finally {
                    image.close()
                    cleanup()
                }
            }, handler)

            virtualDisplay = mediaProjection.createVirtualDisplay(
                "ChessOverlayCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                handler
            )
        }
    }
}
