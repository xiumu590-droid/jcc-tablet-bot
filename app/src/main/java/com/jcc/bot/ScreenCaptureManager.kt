package com.jcc.bot

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection

class ScreenCaptureManager(
    private val projection: MediaProjection,
    private val width: Int,
    private val height: Int,
    private val densityDpi: Int
) {
    private val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
    private var virtualDisplay: VirtualDisplay? = null

    fun start() {
        virtualDisplay = projection.createVirtualDisplay(
            "JccBotCapture",
            width, height, densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface, null, null
        )
    }

    /** 获取最新一帧并裁剪指定比例区域（避免全屏OCR发热） */
    fun captureCrop(xRatio: Float, yRatio: Float, wRatio: Float, hRatio: Float): Bitmap? {
        val image = imageReader.acquireLatestImage() ?: return null
        return try {
            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * width
            val fullBitmap = Bitmap.createBitmap(
                width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888
            )
            fullBitmap.copyPixelsFromBuffer(plane.buffer)

            val cx = (xRatio * width).toInt().coerceIn(0, width - 1)
            val cy = (yRatio * height).toInt().coerceIn(0, height - 1)
            val cw = (wRatio * width).toInt().coerceAtMost(width - cx)
            val ch = (hRatio * height).toInt().coerceAtMost(height - cy)

            val cropped = Bitmap.createBitmap(fullBitmap, cx, cy, cw, ch)
            fullBitmap.recycle()
            cropped
        } finally {
            image.close()
        }
    }

    fun stop() {
        virtualDisplay?.release()
        imageReader.close()
    }
}
