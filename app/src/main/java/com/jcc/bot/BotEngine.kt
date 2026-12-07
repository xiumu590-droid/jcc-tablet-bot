package com.jcc.bot

import android.graphics.Bitmap
import kotlinx.coroutines.delay

data class BotOptions(
    val lineup: LineupPreset,
    val autoLootOrbs: Boolean,
    val autoPickAugment: Boolean,
    val autoBuyShop: Boolean,
    val autoRollShop: Boolean
)

data class TickReport(
    val stage: String?,
    val gold: Int?,
    val actionSummary: String,
    val orbs: List<DetectedOrb> = emptyList(),
    val nextDelayMs: Long = 450L
)

/**
 * 托管主决策引擎：负责单帧场景识别、海克斯评分三选一、商店拿牌/D牌及奖励球拾取调度。
 */
class BotEngine {

    private val orbDetector = OrbDetector()

    private var augmentCooldownUntil = 0L
    private var rerolledThisAugment = false
    private val slotCooldownUntil = LongArray(5)
    private var rollCooldownUntil = 0L
    private var orbCooldownUntil = 0L
    private var idleTicks = 0

    fun reset() {
        orbDetector.clearHistory()
        rerolledThisAugment = false
        augmentCooldownUntil = 0L
        rollCooldownUntil = 0L
        orbCooldownUntil = 0L
        slotCooldownUntil.fill(0L)
        idleTicks = 0
    }

    suspend fun tick(
        capture: ScreenCaptureManager,
        realW: Int,
        realH: Int,
        options: BotOptions
    ): TickReport {
        if (realW < realH) {
            return TickReport(null, null, "请切回横屏游戏画面", emptyList(), 900L)
        }

        val fullBmp = capture.acquireLatestFullBitmap()
            ?: return TickReport(null, null, "等待画面帧...", emptyList(), 450L)

        val now = System.currentTimeMillis()
        var stage: String? = null
        var gold: Int? = null
        var orbs: List<DetectedOrb> = emptyList()
        var summary = "待机监控中"
        var activeWork = false

        try {
            stage = readStage(capture, fullBmp)
            orbDetector.resetIfStageChanged(stage)

            // 1. 优先识别海克斯三选一弹窗
            if (options.autoPickAugment && now >= augmentCooldownUntil) {
                val augResult = tryHandleAugment(capture, fullBmp, realW, realH, options)
                if (augResult != null) {
                    idleTicks = 0
                    return augResult.copy(stage = stage)
                }
            }

            // 2. 识别商店是否展开 -> 买牌 / 卡利息 D 牌
            if (options.autoBuyShop || options.autoRollShop) {
                val shopOutcome = tryHandleShop(capture, fullBmp, realW, realH, options, now)
                gold = shopOutcome.gold
                if (shopOutcome.shopVisible) {
                    activeWork = true
                    summary = shopOutcome.summary
                }
            }

            // 3. 棋盘奖励法球检测与走位拾取
            if (options.autoLootOrbs) {
                val arenaBmp = capture.cropRatio(fullBmp, TabletRoi.ARENA_ORB_ZONE)
                orbs = try {
                    orbDetector.detect(arenaBmp)
                } finally {
                    arenaBmp.recycle()
                }

                val targetOrb = orbs.firstOrNull { it.confirmed && !it.blacklisted }
                if (targetOrb != null && now >= orbCooldownUntil) {
                    AutoActionService.instance?.tapRatio(targetOrb.xRatio, targetOrb.yRatio, realW, realH)
                    orbDetector.markAttempted(targetOrb.xRatio, targetOrb.yRatio)
                    orbCooldownUntil = now + 1800L
                    summary = "拾取${targetOrb.kind} (${(targetOrb.xRatio * 100).toInt()}%,${(targetOrb.yRatio * 100).toInt()}%)"
                    activeWork = true
                } else if (orbs.any { !it.confirmed && !it.blacklisted }) {
                    // 有初筛光球等待下一帧静止校验，缩短采样间隔
                    activeWork = true
                }
            }
        } finally {
            fullBmp.recycle()
        }

        idleTicks = if (activeWork) 0 else idleTicks + 1
        val nextDelay = when {
            orbs.any { !it.confirmed && !it.blacklisted } -> 360L
            activeWork -> 450L
            idleTicks >= 10 -> 900L
            else -> 500L
        }
        return TickReport(stage, gold, summary, orbs, nextDelay)
    }

    private suspend fun readStage(capture: ScreenCaptureManager, fullBmp: Bitmap): String? {
        val bmp = capture.cropRatio(fullBmp, TabletRoi.STAGE_HUD)
        val txt = try {
            OcrEngine.recognizeText(bmp)
        } finally {
            bmp.recycle()
        }
        return OcrEngine.extractStage(txt)
    }

    private suspend fun tryHandleAugment(
        capture: ScreenCaptureManager,
        fullBmp: Bitmap,
        realW: Int,
        realH: Int,
        options: BotOptions
    ): TickReport? {
        val headerBmp = capture.cropRatio(fullBmp, TabletRoi.AUGMENT_HEADER)
        val headerTxt = try {
            OcrEngine.recognizeText(headerBmp)
        } finally {
            headerBmp.recycle()
        }

        val cleanHeader = OcrEngine.normalize(headerTxt)
        if (!cleanHeader.contains("强化") && !cleanHeader.contains("符文") && !cleanHeader.contains("海克斯")) {
            return null
        }

        val titles = mutableListOf<String>()
        for (roi in TabletRoi.AUGMENT_TITLES) {
            val bmp = capture.cropRatio(fullBmp, roi)
            val txt = try {
                OcrEngine.recognizeText(bmp)
            } finally {
                bmp.recycle()
            }
            titles.add(OcrEngine.normalize(txt))
        }

        // 防止无关提示框误判：至少有 2 张卡识别出有效字符
        if (titles.count { it.length >= 2 } < 2) return null

        val scores = titles.map { scoreAugment(it, options.lineup) }
        val bestIdx = scores.indices.maxByOrNull { scores[it] } ?: 0
        val worstIdx = scores.indices.minByOrNull { scores[it] } ?: 0
        val bestScore = scores[bestIdx]

        // 若三张卡均不理想且尚未尝试刷新，先点一次最差卡下方的刷新按钮
        if (bestScore < 60 && !rerolledThisAugment) {
            val rerollPt = TabletRoi.AUGMENT_REROLL_BUTTONS[worstIdx]
            AutoActionService.instance?.tapRatio(rerollPt.x, rerollPt.y, realW, realH)
            rerolledThisAugment = true
            return TickReport(null, null, "海克斯分低(${bestScore})，已刷新第${worstIdx + 1}张", emptyList(), 900L)
        }

        val pickPt = TabletRoi.AUGMENT_CARD_CENTERS[bestIdx]
        AutoActionService.instance?.tapRatio(pickPt.x, pickPt.y, realW, realH)
        augmentCooldownUntil = System.currentTimeMillis() + 3000L
        rerolledThisAugment = false
        val nameShown = titles[bestIdx].ifEmpty { "卡片${bestIdx + 1}" }
        return TickReport(null, null, "选海克斯: $nameShown (${bestScore}分)", emptyList(), 900L)
    }

    private fun scoreAugment(title: String, lineup: LineupPreset): Int {
        if (title.isEmpty()) return 0
        for ((name, score) in lineup.augmentScores) {
            val cleanName = OcrEngine.normalize(name)
            if (title.contains(cleanName) || cleanName.contains(title)) {
                return score
            }
        }
        var kwBest = 45
        for ((kw, score) in lineup.keywordScores) {
            if (title.contains(kw) && score > kwBest) {
                kwBest = score
            }
        }
        return kwBest
    }

    private data class ShopOutcome(
        val shopVisible: Boolean,
        val gold: Int?,
        val summary: String
    )

    private suspend fun tryHandleShop(
        capture: ScreenCaptureManager,
        fullBmp: Bitmap,
        realW: Int,
        realH: Int,
        options: BotOptions,
        now: Long
    ): ShopOutcome {
        val refreshBmp = capture.cropRatio(fullBmp, TabletRoi.SHOP_REFRESH_LABEL)
        val refreshTxt = try {
            OcrEngine.recognizeText(refreshBmp)
        } finally {
            refreshBmp.recycle()
        }

        val cleanRefresh = OcrEngine.normalize(refreshTxt)
        if (!cleanRefresh.contains("刷") && !cleanRefresh.contains("新")) {
            return ShopOutcome(false, null, "等待商店")
        }

        val gold = readGold(capture, fullBmp)
        val boughtHeroes = mutableListOf<String>()

        if (options.autoBuyShop) {
            for (i in TabletRoi.SHOP_NAMES.indices) {
                if (now < slotCooldownUntil[i]) continue
                val cardBmp = capture.cropRatio(fullBmp, TabletRoi.SHOP_NAMES[i])
                val cardTxt = try {
                    OcrEngine.recognizeText(cardBmp)
                } finally {
                    cardBmp.recycle()
                }
                val matched = OcrEngine.matchHero(
                    cardTxt,
                    options.lineup.coreHeroes,
                    options.lineup.heroAliases
                )
                if (matched != null) {
                    val pt = TabletRoi.SHOP_CARD_CENTERS[i]
                    AutoActionService.instance?.tapRatio(pt.x, pt.y, realW, realH)
                    slotCooldownUntil[i] = System.currentTimeMillis() + 700L
                    boughtHeroes.add(matched)
                    delay(180L)
                }
            }
        }

        if (boughtHeroes.isNotEmpty()) {
            return ShopOutcome(true, gold, "买牌: ${boughtHeroes.joinToString("/")}")
        }

        if (options.autoRollShop && gold != null && gold >= options.lineup.minInterestGold + 2 && now >= rollCooldownUntil) {
            val pt = TabletRoi.SHOP_REFRESH_ANCHOR
            AutoActionService.instance?.tapRatio(pt.x, pt.y, realW, realH)
            rollCooldownUntil = System.currentTimeMillis() + 700L
            return ShopOutcome(true, gold, "金币$gold >= ${options.lineup.minInterestGold}+2，D牌")
        }

        return ShopOutcome(true, gold, "商店监控中(未命中目标卡)")
    }

    private suspend fun readGold(capture: ScreenCaptureManager, fullBmp: Bitmap): Int? {
        val primaryBmp = capture.cropRatio(fullBmp, TabletRoi.GOLD_HUD)
        val primaryTxt = try {
            OcrEngine.recognizeText(primaryBmp)
        } finally {
            primaryBmp.recycle()
        }
        OcrEngine.extractInt(primaryTxt)?.let { if (it <= 500) return it }

        val altBmp = capture.cropRatio(fullBmp, TabletRoi.GOLD_HUD_ALT)
        val altTxt = try {
            OcrEngine.recognizeText(altBmp)
        } finally {
            altBmp.recycle()
        }
        return OcrEngine.extractInt(altTxt)?.takeIf { it <= 500 }
    }
}
