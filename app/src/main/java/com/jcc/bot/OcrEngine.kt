package com.jcc.bot

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.min

/**
 * 离线中文 OCR 封装与游戏文字模糊匹配工具。
 */
object OcrEngine {

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    /** 识别 Bitmap 文本；若裁剪图小于 64px 自动放大 2 倍以满足 ML Kit 最小尺寸并提升小字识别率 */
    suspend fun recognizeText(bitmap: Bitmap): String {
        val target = if (bitmap.width < 64 || bitmap.height < 64) {
            Bitmap.createScaledBitmap(bitmap, bitmap.width * 2, bitmap.height * 2, true)
        } else {
            bitmap
        }

        return try {
            suspendCancellableCoroutine { cont ->
                val image = InputImage.fromBitmap(target, 0)
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.text.trim())
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume("")
                    }
            }
        } finally {
            if (target !== bitmap) target.recycle()
        }
    }

    fun normalize(raw: String): String {
        return raw.replace(Regex("[\\s·•.,，。:：;；!！?？'\"\\[\\]()（）]"), "")
    }

    /** 从文本中提取首个整数（例如金币数量） */
    fun extractInt(raw: String): Int? {
        val m = Regex("\\d+").find(raw) ?: return null
        return m.value.toIntOrNull()
    }

    /** 从顶部文本提取阶段号（如 "1-2"、"3-2"） */
    fun extractStage(raw: String): String? {
        val m = Regex("([1-8])\\s*[-—–]\\s*([1-7])").find(raw) ?: return null
        return "${m.groupValues[1]}-${m.groupValues[2]}"
    }

    /** 模糊匹配英雄名（先别名纠错，再精确包含，最后允许最多 1 个字编辑距离） */
    fun matchHero(
        rawOcr: String,
        targets: List<String>,
        aliases: Map<String, String>
    ): String? {
        val clean = normalize(rawOcr)
        if (clean.isEmpty()) return null

        val mapped = aliases[clean] ?: clean
        for (hero in targets) {
            if (mapped.contains(hero) || hero == mapped) return hero
        }
        // 允许至少 2 字以上英雄存在 1 字 OCR 偏差
        for (hero in targets) {
            if (hero.length >= 2 && levenshtein(mapped, hero) <= 1) {
                return hero
            }
        }
        return null
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) {
                    prev
                } else {
                    1 + min(prev, min(dp[j], dp[j - 1]))
                }
                prev = temp
            }
        }
        return dp[b.length]
    }
}
