package com.jcc.bot

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.hypot

data class DetectedOrb(
    val xRatio: Float,
    val yRatio: Float,
    val kind: String,
    val confirmed: Boolean,
    val blacklisted: Boolean
)

/**
 * 棋盘奖励法球（蓝/金/灰球）球体视觉检测器：
 * 1) ROI 限定 + 4x 降采样 + HSV 亮斑提取
 * 2) 球体几何校验（面积 + 长宽比 + 圆形填充率 + 质心对称度）
 * 3) 独立发光球体校验（球心明显亮于外环背景 + 中心高光问号核）
 * 4) 英雄血条排除（若候选区域上方紧邻横向血条像素则剔除，防止误点带同色特效的英雄）
 * 5) 两帧静止校验 + 失败坐标本回合黑名单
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
        val hueGrid = FloatArray(gridW * gridH)
        val satGrid = FloatArray(gridW * gridH)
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
                hueGrid[idx] = h
                satGrid[idx] = s
                valGrid[idx] = v

                mask[idx] = when {
                    h in 185f..230f && s >= 0.45f && v >= 0.65f -> 1 // 蓝球
                    h in 34f..56f && s >= 0.55f && v >= 0.70f -> 2   // 金球
                    v >= 0.80f && s <= 0.24f && b >= r - 8 -> 3      // 灰/棱彩球亮斑
                    else -> 0
                }
            }
        }

        val visited = BooleanArray(gridW * gridH)
        val totalCells = gridW * gridH
        val minCells = (totalCells * 0.00055f).toInt().coerceAtLeast(6)
        val maxCells = (totalCells * 0.0055f).toInt().coerceAtLeast(minCells + 6)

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
            var sumV = 0f
            var minX = gridW
            var maxX = 0
            var minY = gridH
            var maxY = 0
            var maxV = 0f
            var brightCoreCount = 0
            var cBlue = 0
            var cGold = 0

            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % gridW
                val cy = cur / gridW
                val v = valGrid[cur]
                count++
                sumX += cx
                sumY += cy
                sumV += v
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy
                if (v > maxV) maxV = v
                if (v >= 0.88f) brightCoreCount++
                when (mask[cur].toInt()) {
                    1 -> cBlue++
                    2 -> cGold++
                }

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

            // 1. 球体长宽比与圆形填充率校验（圆面积/外接矩形 ≈ 0.785）
            val aspect = bw.toFloat() / bh.toFloat()
            if (aspect !in 0.68f..1.45f) continue
            val fillRatio = count.toFloat() / (bw * bh).toFloat()
            if (fillRatio !in 0.48f..0.94f) continue

            // 2. 质心对称度校验（球体质心接近包围盒中心）
            val meanX = sumX / count
            val meanY = sumY / count
            val boxCenterX = (minX + maxX) * 0.5f
            val boxCenterY = (minY + maxY) * 0.5f
            if (abs(meanX - boxCenterX) > bw * 0.22f || abs(meanY - boxCenterY) > bh * 0.22f) continue

            // 3. 中心高光问号核校验
            if (maxV < 0.86f || brightCoreCount < 2) continue

            // 4. 独立球体与外环亮度对比度校验（过滤大片技能光效）
            val centerAvgV = sumV / count
            val ringAvgV = sampleOuterRingAvgV(valGrid, gridW, gridH, minX, maxX, minY, maxY)
            if (centerAvgV - ringAvgV < 0.12f) continue

            // 5. 英雄血条排除：若上方紧邻区域存在明显绿/红血条线段，大概率是英雄而非奖励球
            if (hasHealthBarAbove(hueGrid, satGrid, valGrid, gridW, gridH, minX, maxX, minY)) continue

            val kind = when {
                cBlue >= count / 3 -> "蓝球"
                cGold >= count / 3 -> "金球"
                else -> "灰球"
            }

            val rx = zone.left + (meanX / gridW.toFloat()) * zone.width()
            val ry = zone.top + (meanY / gridH.toFloat()) * zone.height()
            rawBlobs.add(RawBlob(rx, ry, kind))
        }

        // 6. 两帧静止校验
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

    private fun sampleOuterRingAvgV(
        valGrid: FloatArray,
        gridW: Int,
        gridH: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ): Float {
        val pad = 2
        val l = (minX - pad).coerceAtLeast(0)
        val r = (maxX + pad).coerceAtMost(gridW - 1)
        val t = (minY - pad).coerceAtLeast(0)
        val b = (maxY + pad).coerceAtMost(gridH - 1)

        var sum = 0f
        var n = 0
        for (y in t..b) {
            for (x in l..r) {
                if (x in minX..maxX && y in minY..maxY) continue
                sum += valGrid[y * gridW + x]
                n++
            }
        }
        return if (n > 0) sum / n else 1f
    }

    private fun hasHealthBarAbove(
        hueGrid: FloatArray,
        satGrid: FloatArray,
        valGrid: FloatArray,
        gridW: Int,
        gridH: Int,
        minX: Int,
        maxX: Int,
        minY: Int
    ): Boolean {
        val topCheck = (minY - 8).coerceAtLeast(0)
        val bottomCheck = (minY - 1).coerceAtLeast(0)
        if (bottomCheck <= topCheck) return false

        val l = (minX - 2).coerceAtLeast(0)
        val r = (maxX + 2).coerceAtMost(gridW - 1)

        var barPixels = 0
        for (y in topCheck..bottomCheck) {
            var rowStreak = 0
            for (x in l..r) {
                val idx = y * gridW + x
                val h = hueGrid[idx]
                val s = satGrid[idx]
                val v = valGrid[idx]
                val isGreenBar = h in 85f..145f && s >= 0.55f && v >= 0.50f
                val isRedBar = (h <= 18f || h >= 342f) && s >= 0.60f && v >= 0.50f
                if (isGreenBar || isRedBar) {
                    rowStreak++
                    if (rowStreak >= 4) barPixels++
                } else {
                    rowStreak = 0
                }
            }
        }
        return barPixels >= 2
    }
}
