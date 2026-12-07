package com.jcc.bot

import android.content.Context
import android.graphics.Color
import android.graphics.Point
import android.graphics.PointF
import android.graphics.RectF
import android.os.Build
import android.view.WindowManager

data class RoiEntry(
    val key: String,
    val label: String,
    val color: Int,
    val rect: RectF,
    val defaultRect: RectF
)

/**
 * 16:10 横屏安卓平板（3008x1880 / 2560x1600 等比）归一化视觉区域与点击锚点。
 * 支持通过悬浮窗调试面板手动拖动/缩放校准，并持久化保存在本地。
 */
object TabletRoi {

    private const val PREFS_NAME = "jcc_roi_prefs"

    /** 顶部阶段指示区（如 "3-6"） */
    val STAGE_HUD = RectF(0.335f, 0.008f, 0.388f, 0.048f)

    /** 底部商店正上方居中金币数值区（如 "56"） */
    val GOLD_HUD = RectF(0.465f, 0.772f, 0.545f, 0.818f)

    /** 备选金币读取区（部分界面或分辨率兜底） */
    val GOLD_HUD_ALT = RectF(0.24f, 0.775f, 0.34f, 0.825f)

    /** 海克斯选择弹窗顶部标题区 */
    val AUGMENT_HEADER = RectF(0.35f, 0.08f, 0.65f, 0.18f)

    /** 海克斯三张卡片标题 OCR 区域（左/中/右） */
    val AUGMENT_TITLES = listOf(
        RectF(0.17f, 0.28f, 0.35f, 0.43f),
        RectF(0.41f, 0.28f, 0.59f, 0.43f),
        RectF(0.65f, 0.28f, 0.83f, 0.43f)
    )

    /** 商店刷新按钮文字检验区（用于判断商店当前是否展开） */
    val SHOP_REFRESH_LABEL = RectF(0.140f, 0.880f, 0.245f, 0.975f)

    /** 商店 5 张英雄牌底部名称 OCR 区 */
    val SHOP_NAMES = listOf(
        RectF(0.258f, 0.935f, 0.375f, 0.978f),
        RectF(0.384f, 0.935f, 0.501f, 0.978f),
        RectF(0.510f, 0.935f, 0.627f, 0.978f),
        RectF(0.636f, 0.935f, 0.753f, 0.978f),
        RectF(0.762f, 0.935f, 0.879f, 0.978f)
    )

    /** 棋盘中央奖励球识别区域（避开上下栏、左右备战席与角落火盆） */
    val ARENA_ORB_ZONE = RectF(0.20f, 0.20f, 0.77f, 0.68f)

    val entries: List<RoiEntry> = listOf(
        RoiEntry("stage", "阶段", Color.CYAN, STAGE_HUD, RectF(STAGE_HUD)),
        RoiEntry("gold", "金币", Color.YELLOW, GOLD_HUD, RectF(GOLD_HUD)),
        RoiEntry("aug_header", "海克斯标题", Color.MAGENTA, AUGMENT_HEADER, RectF(AUGMENT_HEADER)),
        RoiEntry("aug_1", "海克斯1", Color.MAGENTA, AUGMENT_TITLES[0], RectF(AUGMENT_TITLES[0])),
        RoiEntry("aug_2", "海克斯2", Color.MAGENTA, AUGMENT_TITLES[1], RectF(AUGMENT_TITLES[1])),
        RoiEntry("aug_3", "海克斯3", Color.MAGENTA, AUGMENT_TITLES[2], RectF(AUGMENT_TITLES[2])),
        RoiEntry("shop_refresh", "刷新", Color.GREEN, SHOP_REFRESH_LABEL, RectF(SHOP_REFRESH_LABEL)),
        RoiEntry("shop_1", "卡1", Color.GREEN, SHOP_NAMES[0], RectF(SHOP_NAMES[0])),
        RoiEntry("shop_2", "卡2", Color.GREEN, SHOP_NAMES[1], RectF(SHOP_NAMES[1])),
        RoiEntry("shop_3", "卡3", Color.GREEN, SHOP_NAMES[2], RectF(SHOP_NAMES[2])),
        RoiEntry("shop_4", "卡4", Color.GREEN, SHOP_NAMES[3], RectF(SHOP_NAMES[3])),
        RoiEntry("shop_5", "卡5", Color.GREEN, SHOP_NAMES[4], RectF(SHOP_NAMES[4])),
        RoiEntry("arena_orb", "法球检测区", 0xFF00E5FF.toInt(), ARENA_ORB_ZONE, RectF(ARENA_ORB_ZONE))
    )

    fun shopRefreshAnchor(): PointF {
        return PointF(SHOP_REFRESH_LABEL.centerX(), SHOP_REFRESH_LABEL.centerY())
    }

    fun shopCardCenter(index: Int): PointF {
        val r = SHOP_NAMES[index]
        return PointF(r.centerX(), (r.top - 0.045f).coerceIn(0.75f, 0.95f))
    }

    fun augmentCardCenter(index: Int): PointF {
        val r = AUGMENT_TITLES[index]
        return PointF(r.centerX(), (r.bottom + 0.08f).coerceAtMost(0.65f))
    }

    fun augmentRerollButton(index: Int): PointF {
        val r = AUGMENT_TITLES[index]
        return PointF(r.centerX(), 0.72f)
    }

    fun save(context: Context) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ed = sp.edit()
        for (e in entries) {
            ed.putString(e.key, "${e.rect.left},${e.rect.top},${e.rect.right},${e.rect.bottom}")
        }
        ed.apply()
    }

    fun load(context: Context) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        for (e in entries) {
            val saved = sp.getString(e.key, null) ?: continue
            val parts = saved.split(",")
            if (parts.size == 4) {
                val l = parts[0].toFloatOrNull() ?: continue
                val t = parts[1].toFloatOrNull() ?: continue
                val r = parts[2].toFloatOrNull() ?: continue
                val b = parts[3].toFloatOrNull() ?: continue
                if (r > l && b > t) {
                    e.rect.set(
                        l.coerceIn(0f, 0.97f),
                        t.coerceIn(0f, 0.97f),
                        r.coerceIn(0.03f, 1f),
                        b.coerceIn(0.03f, 1f)
                    )
                }
            }
        }
    }

    fun reset(context: Context) {
        for (e in entries) {
            e.rect.set(e.defaultRect)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** 获取完整物理屏幕尺寸（不受状态栏/导航栏内边距缩减影响） */
    fun getRealScreenSize(wm: WindowManager): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            val pt = Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(pt)
            pt
        }
    }
}
