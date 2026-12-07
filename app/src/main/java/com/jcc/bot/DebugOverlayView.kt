package com.jcc.bot

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * 调试覆盖层：
 * - 常规模式：完全穿透触摸，实时显示识别框与法球检测结果
 * - 调框模式（editMode=true）：支持手指拖动框内平移、拖动右下角圆柄缩放尺寸，自动保存
 */
class DebugOverlayView(context: Context) : View(context) {

    private val boxPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    private val fillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val textPaint = Paint().apply {
        textSize = 26f
        isAntiAlias = true
        setShadowLayer(3f, 1f, 1f, Color.BLACK)
    }

    private val bannerBgPaint = Paint().apply {
        style = Paint.Style.FILL
        color = 0xCC11111B.toInt()
    }

    private var detectedOrbs: List<DetectedOrb> = emptyList()

    var editMode: Boolean = false
        set(value) {
            field = value
            if (!value) activeEntry = null
            invalidate()
        }

    var onRoiChanged: (() -> Unit)? = null

    private var activeEntry: RoiEntry? = null
    private var dragMode: Int = MODE_NONE // 1=移动, 2=缩放右下角
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    companion object {
        private const val MODE_NONE = 0
        private const val MODE_MOVE = 1
        private const val MODE_RESIZE = 2
        private const val HANDLE_RADIUS = 18f
        private const val HANDLE_HIT_RADIUS = 52f
        private const val MIN_BOX_RATIO = 0.025f
    }

    fun updateOrbs(orbs: List<DetectedOrb>) {
        detectedOrbs = orbs
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 从大到小绘制，保证小框盖在大框上方
        val drawOrder = TabletRoi.entries.sortedByDescending { it.rect.width() * it.rect.height() }
        for (entry in drawOrder) {
            val isSelected = editMode && activeEntry === entry
            boxPaint.color = entry.color
            boxPaint.strokeWidth = if (isSelected) 6f else 3f
            textPaint.color = entry.color

            val r = RectF(
                entry.rect.left * w,
                entry.rect.top * h,
                entry.rect.right * w,
                entry.rect.bottom * h
            )
            if (isSelected) {
                fillPaint.color = (entry.color and 0x00FFFFFF) or 0x26000000
                canvas.drawRect(r, fillPaint)
            }
            canvas.drawRect(r, boxPaint)
            canvas.drawText(entry.label, r.left + 6f, (r.top - 8f).coerceAtLeast(28f), textPaint)

            // 调框模式下在每个框右下角绘制缩放圆柄
            if (editMode) {
                fillPaint.color = Color.WHITE
                canvas.drawCircle(r.right, r.bottom, HANDLE_RADIUS + 4f, fillPaint)
                fillPaint.color = entry.color
                canvas.drawCircle(r.right, r.bottom, HANDLE_RADIUS, fillPaint)
            }
        }

        // 绘制法球检测结果
        for (orb in detectedOrbs) {
            val cx = orb.xRatio * w
            val cy = orb.yRatio * h
            val color = when {
                orb.blacklisted -> Color.RED
                orb.confirmed -> Color.GREEN
                else -> Color.YELLOW
            }
            boxPaint.color = color
            boxPaint.strokeWidth = 4f
            textPaint.color = color
            canvas.drawCircle(cx, cy, 38f, boxPaint)
            val label = if (orb.blacklisted) "${orb.kind}(忽略)" else orb.kind
            canvas.drawText(label, cx - 32f, cy - 44f, textPaint)
        }

        // 调框模式顶部提示条
        if (editMode) {
            canvas.drawRect(0f, 0f, w, 56f, bannerBgPaint)
            textPaint.color = Color.WHITE
            val curInfo = activeEntry?.let { e ->
                "正在调整 [${e.label}] (${(e.rect.left * 100).toInt()}%,${(e.rect.top * 100).toInt()}%)"
            } ?: "调框模式：拖动框内=移动 | 拖动右下角圆点=缩放 | 调完取消勾选[调框]"
            canvas.drawText(curInfo, 28f, 38f, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!editMode) return false
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                activeEntry = null
                dragMode = MODE_NONE

                // 按面积从小到大优先命中（防止大框法球区抢走海克斯框的触摸）
                val sorted = TabletRoi.entries.sortedBy { it.rect.width() * it.rect.height() }

                // 1. 优先命中右下角缩放手柄
                for (entry in sorted) {
                    val hx = entry.rect.right * w
                    val hy = entry.rect.bottom * h
                    if (hypot(event.x - hx, event.y - hy) <= HANDLE_HIT_RADIUS) {
                        activeEntry = entry
                        dragMode = MODE_RESIZE
                        invalidate()
                        return true
                    }
                }

                // 2. 其次命中框内部（整体平移）
                for (entry in sorted) {
                    val r = RectF(
                        entry.rect.left * w,
                        entry.rect.top * h,
                        entry.rect.right * w,
                        entry.rect.bottom * h
                    )
                    if (r.contains(event.x, event.y)) {
                        activeEntry = entry
                        dragMode = MODE_MOVE
                        invalidate()
                        return true
                    }
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val entry = activeEntry ?: return true
                val dxRatio = (event.x - lastTouchX) / w
                val dyRatio = (event.y - lastTouchY) / h
                lastTouchX = event.x
                lastTouchY = event.y

                val rect = entry.rect
                if (dragMode == MODE_MOVE) {
                    val bw = rect.width()
                    val bh = rect.height()
                    val newL = (rect.left + dxRatio).coerceIn(0f, 1f - bw)
                    val newT = (rect.top + dyRatio).coerceIn(0f, 1f - bh)
                    rect.set(newL, newT, newL + bw, newT + bh)
                } else if (dragMode == MODE_RESIZE) {
                    val newR = (rect.right + dxRatio).coerceIn(rect.left + MIN_BOX_RATIO, 1f)
                    val newB = (rect.bottom + dyRatio).coerceIn(rect.top + MIN_BOX_RATIO, 1f)
                    rect.right = newR
                    rect.bottom = newB
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (activeEntry != null && dragMode != MODE_NONE) {
                    onRoiChanged?.invoke()
                }
                dragMode = MODE_NONE
                invalidate()
                return true
            }
        }
        return true
    }
}
