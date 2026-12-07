package com.jcc.bot

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import kotlin.math.hypot

data class DetectedOrb(
    val xRatio: Float,
    val yRatio: Float,
    val kind: String,
    val confirmed: Boolean,
    val blacklisted: Boolean
)

/**
 * 棋盘奖励法球（蓝/金/灰球）检测器：
 * ROI 限定 + 4x 降采样 + HSV 聚类 + 尺寸圆度过滤 + 两帧静止校验 + 失败坐标黑名单。
 */
class OrbDetector {

    private data class RawBlob(
        val xRatio: Float,
        val yRatio: Float,
        val kind: String
    )

    private data class AttemptRecord(
        val xRatio: Float,
        val yRatio: Float,
        var count: Int
    )

    private var prevBlobs: List<RawBlob> = emptyList()
    private val attempts = mutableListOf<AttemptRecord>()
    private var currentStageKey: String = ""

    fun resetIfStageChanged(stage: String?) {
        if (!stage.isNullOrEmpty() && stage != currentStageKey) {
            currentStageKey = stage
            attempts.clear()
            prevBlobs = emptyList()
        }
    }

    fun markAttempted(xRatio: Float, yRatio: Float) {
        val existing = attempts.firstOrNull { hypot(it.xRatio - xRatio, it.yRatio - yRatio) < 0.03f }
        if (existing != null) {
            existing.count += 1
        } else {
            attempts.add(AttemptRecord(xRatio, yRatio, 1))
        }
    }

    fun isBlacklisted(xRatio: Float, yRatio: Float): Boolean {
        return attempts.any { it.count >= 2 && hypot(it.xRatio - xRatio, it.yRatio - yRatio) < 0.03f }
    }

    fun clearHistory() {
        prevBlobs = emptyList()
        attempts.clear()
    }

    fun detect(arenaBitmap: Bitmap, zone: RectF = TabletRoi.ARENA_ORB_ZONE): List<DetectedOrb> {
        val step = 4
        val gridW = arenaBitmap.width / step
        val gridH = arenaBitmap.height / step
        if (gridW < 16 || gridH < 16) return emptyList()

        val pixels = IntArray(arenaBitmap.width * arenaBitmap.height)
        arenaBitmap.getPixels(pixels, 0, arenaBitmap.width, 0, 0, arenaBitmap.width, arenaBitmap.height)

        val mask = ByteArray(gridW * gridH) // 0=无, 1=蓝, 2=金, 3=灰白
        val valGrid = FloatArray(gridW * gridH)
        val hsv = FloatArray(3)

        for (gy in 0 until gridH) {
            val py = gy * step
            val rowOff = py * arenaBitmap.width
            for (gx in 0 until gridW) {
                val px = gx * step
                val c = pixels[rowOff + px]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                Color.RGBToHSV(r, g, b, hsv)
                val h = hsv[0]
                val s = hsv[1]
                val v = hsv[2]
                val idx = gy * gridW + gx
                valGrid[idx] = v

                mask[idx] = when {
                    h in 182f..232f && s >= 0.42f && v >= 0.62f -> 1 // 蓝球
                    h in 32f..58f && s >= 0.52f && v >= 0.70f -> 2   // 金球
                    v >= 0.80f && s <= 0.24f && b >= r - 8 -> 3      // 灰/棱彩球核心亮斑
                    else -> 0
                }
            }
        }

        val visited = BooleanArray(gridW * gridH)
        val totalCells = gridW * gridH
        val minCells = (totalCells * 0.00045f).toInt().coerceAtLeast(4)
        val maxCells = (totalCells * 0.0065f).toInt().coerceAtLeast(minCells + 4)

        val queue = IntArray(gridW * gridH)
        val rawBlobs = mutableListOf<RawBlob>()

        for (start in 0 until totalCells) {
            if (mask[start].toInt() == 0 || visited[start]) continue

            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true

            var count = 0
            var sumX = 0f
            var sumY = 0f
            var minX = gridW
            var maxX = 0
            var minY = gridH
            var maxY = 0
            var maxV = 0f
            var cBlue = 0
            var cGold = 0

            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % gridW
                val cy = cur / gridW
                count++
                sumX += cx
                sumY += cy
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy
                if (valGrid[cur] > maxV) maxV = valGrid[cur]
                when (mask[cur].toInt()) {
                    1 -> cBlue++
                    2 -> cGold++
                }

                // 4-邻域扩展
                val neighbors = intArrayOf(
                    if (cx > 0) cur - 1 else -1,
                    if (cx + 1 < gridW) cur + 1 else -1,
                    if (cy > 0) cur - gridW else -1,
                    if (cy + 1 < gridH) cur + gridW else -1
                )
                for (nb in neighbors) {
                    if (nb >= 0 && !visited[nb] && mask[nb].toInt() != 0) {
                        visited[nb] = true
                        queue[tail++] = nb
                    }
                }
            }

            if (count !in minCells..maxCells) continue
            val bw = (maxX - minX + 1).coerceAtLeast(1)
            val bh = (maxY - minY + 1).coerceAtLeast(1)
            val aspect = bw.toFloat() / bh.toFloat()
            if (aspect !in 0.55f..1.65f) continue
            if (maxV < 0.84f) continue

            val kind = when {
                cBlue >= count / 3 -> "蓝球"
                cGold >= count / 3 -> "金球"
                else -> "灰球"
            }

            val rx = zone.left + (sumX / count / gridW.toFloat()) * zone.width()
            val ry = zone.top + (sumY / count / gridH.toFloat()) * zone.height()
            rawBlobs.add(RawBlob(rx, ry, kind))
        }

        // 两帧静止校验：当前帧团块在上一帧 ±0.03 范围内也出现才确认为静止法球
        val results = rawBlobs.map { blob ->
            val stationary = prevBlobs.any {
                hypot(it.xRatio - blob.xRatio, it.yRatio - blob.yRatio) < 0.03f
            }
            val blocked = isBlacklisted(blob.xRatio, blob.yRatio)
            DetectedOrb(
                xRatio = blob.xRatio,
                yRatio = blob.yRatio,
                kind = blob.kind,
                confirmed = stationary && !blocked,
                blacklisted = blocked
            )
        }

        prevBlobs = rawBlobs
        return results
    }
}
