package com.jcc.bot

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper

/**
 * 基于 MediaProjection 的半分辨率截屏管理器：
 * 1) 兼容 Android 14（createVirtualDisplay 前注册 Callback）
 * 2) 0.5x 等比采集（如 3008x1880 -> 1504x940），单帧约 5.6MB，降低平板发热
 */
class ScreenCaptureManager(
    private val projection: MediaProjection,
    private val realWidth: Int,
    private val realHeight: Int,
    private val densityDpi: Int,
    private val onProjectionStopped: () -> Unit
) {
    val captureWidth: Int = (realWidth / 2).coerceAtLeast(640)
    val captureHeight: Int = (realHeight / 2).coerceAtLeast(360)

    private val imageReader = ImageReader.newInstance(
        captureWidth, captureHeight, PixelFormat.RGBA_8888, 2
    )
    private var virtualDisplay: VirtualDisplay? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            onProjectionStopped()
        }
    }

    fun start() {
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        virtualDisplay = projection.createVirtualDisplay(
            "JccBotCapture",
            captureWidth, captureHeight, (densityDpi / 2).coerceAtLeast(160),
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface, null, null
        )
    }

    /** 获取最新一整帧半分辨率 Bitmap（调用方必须在同一周期裁剪完后立即 recycle） */
    fun acquireLatestFullBitmap(): Bitmap? {
        val image = imageReader.acquireLatestImage() ?: return null
        return try {
            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * captureWidth
            val paddedW = captureWidth + rowPadding / pixelStride
            val full = Bitmap.createBitmap(paddedW, captureHeight, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(plane.buffer)
            if (paddedW == captureWidth) {
                full
            } else {
                val exact = Bitmap.createBitmap(full, 0, 0, captureWidth, captureHeight)
                full.recycle()
                exact
            }
        } finally {
            image.close()
        }
    }

    /** 从整帧 Bitmap 按归一化比例裁剪局部区域 */
    fun cropRatio(fullBitmap: Bitmap, roi: RectF): Bitmap {
        val cx = (roi.left * fullBitmap.width).toInt().coerceIn(0, fullBitmap.width - 2)
        val cy = (roi.top * fullBitmap.height).toInt().coerceIn(0, fullBitmap.height - 2)
        val cw = (roi.width() * fullBitmap.width).toInt().coerceIn(2, fullBitmap.width - cx)
        val ch = (roi.height() * fullBitmap.height).toInt().coerceIn(2, fullBitmap.height - cy)
        return Bitmap.createBitmap(fullBitmap, cx, cy, cw, ch)
    }

    fun stop() {
        try {
            projection.unregisterCallback(projectionCallback)
        } catch (_: Exception) {
        }
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader.close()
        try {
            projection.stop()
        } catch (_: Exception) {
        }
    }
}
