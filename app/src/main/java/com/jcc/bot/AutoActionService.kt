package com.jcc.bot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlin.random.Random

class AutoActionService : AccessibilityService() {

    companion object {
        var instance: AutoActionService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** 按屏幕比例点击（适配不同安卓平板分辨率），带随机偏移防固定点 */
    fun tapRatio(xRatio: Float, yRatio: Float, screenW: Int, screenH: Int) {
        val x = (xRatio * screenW + Random.nextInt(-6, 7)).coerceIn(0f, screenW - 1f)
        val y = (yRatio * screenH + Random.nextInt(-6, 7)).coerceIn(0f, screenH - 1f)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, Random.nextLong(45, 95))
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    /** 按屏幕比例拖拽（用于上阵、换位、合装） */
    fun dragRatio(
        x1Ratio: Float, y1Ratio: Float,
        x2Ratio: Float, y2Ratio: Float,
        screenW: Int, screenH: Int
    ) {
        val path = Path().apply {
            moveTo(x1Ratio * screenW, y1Ratio * screenH)
            lineTo(x2Ratio * screenW, y2Ratio * screenH)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, Random.nextLong(220, 320))
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
