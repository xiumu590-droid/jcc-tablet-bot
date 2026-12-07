package com.jcc.bot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * 可穿透触摸的调试覆盖层：用于在真机上直观看清 OCR 裁剪框与法球检测圈是否对齐。
 */
class DebugOverlayView(context: Context) : View(context) {

    private val boxPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    private val textPaint = Paint().apply {
        textSize = 26f
        isAntiAlias = true
        setShadowLayer(3f, 1f, 1f, Color.BLACK)
    }

    private var detectedOrbs: List<DetectedOrb> = emptyList()

    fun updateOrbs(orbs: List<DetectedOrb>) {
        detectedOrbs = orbs
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        drawRoi(canvas, TabletRoi.STAGE_HUD, "阶段", Color.CYAN, w, h)
        drawRoi(canvas, TabletRoi.GOLD_HUD, "金币", Color.YELLOW, w, h)
        drawRoi(canvas, TabletRoi.AUGMENT_HEADER, "海克斯标题", Color.MAGENTA, w, h)
        TabletRoi.AUGMENT_TITLES.forEachIndexed { idx, rect ->
            drawRoi(canvas, rect, "海克斯${idx + 1}", Color.MAGENTA, w, h)
        }
        drawRoi(canvas, TabletRoi.SHOP_REFRESH_LABEL, "刷新", Color.GREEN, w, h)
        TabletRoi.SHOP_NAMES.forEachIndexed { idx, rect ->
            drawRoi(canvas, rect, "卡${idx + 1}", Color.GREEN, w, h)
        }
        drawRoi(canvas, TabletRoi.ARENA_ORB_ZONE, "法球检测区", 0xFF00E5FF.toInt(), w, h)

        for (orb in detectedOrbs) {
            val cx = orb.xRatio * w
            val cy = orb.yRatio * h
            val color = when {
                orb.blacklisted -> Color.RED
                orb.confirmed -> Color.GREEN
                else -> Color.YELLOW
            }
            boxPaint.color = color
            textPaint.color = color
            canvas.drawCircle(cx, cy, 38f, boxPaint)
            val label = if (orb.blacklisted) "${orb.kind}(忽略)" else orb.kind
            canvas.drawText(label, cx - 32f, cy - 44f, textPaint)
        }
    }

    private fun drawRoi(
        canvas: Canvas,
        roi: RectF,
        label: String,
        color: Int,
        w: Float,
        h: Float
    ) {
        boxPaint.color = color
        textPaint.color = color
        val r = RectF(roi.left * w, roi.top * h, roi.right * w, roi.bottom * h)
        canvas.drawRect(r, boxPaint)
        canvas.drawText(label, r.left + 4f, (r.top - 6f).coerceAtLeast(24f), textPaint)
    }
}
