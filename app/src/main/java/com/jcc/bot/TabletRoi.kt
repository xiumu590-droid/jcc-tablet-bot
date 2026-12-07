package com.jcc.bot

import android.graphics.Point
import android.graphics.PointF
import android.graphics.RectF
import android.os.Build
import android.view.WindowManager

/**
 * 16:10 横屏安卓平板（3008x1880 / 2560x1600 等比）归一化视觉区域与点击锚点。
 */
object TabletRoi {

    /** 顶部阶段指示区（如 "1-2"、"3-2"） */
    val STAGE_HUD = RectF(0.37f, 0.01f, 0.45f, 0.055f)

    /** 底部商店左上角金币数值区 */
    val GOLD_HUD = RectF(0.24f, 0.775f, 0.34f, 0.825f)

    /** 备选金币读取区（部分平板布局金币在商店正上方居中） */
    val GOLD_HUD_ALT = RectF(0.45f, 0.775f, 0.56f, 0.825f)

    /** 海克斯选择弹窗顶部标题区 */
    val AUGMENT_HEADER = RectF(0.35f, 0.08f, 0.65f, 0.18f)

    /** 海克斯三张卡片标题 OCR 区域（左/中/右） */
    val AUGMENT_TITLES = listOf(
        RectF(0.17f, 0.28f, 0.35f, 0.43f),
        RectF(0.41f, 0.28f, 0.59f, 0.43f),
        RectF(0.65f, 0.28f, 0.83f, 0.43f)
    )

    /** 海克斯三张卡片点击中心 */
    val AUGMENT_CARD_CENTERS = listOf(
        PointF(0.26f, 0.50f),
        PointF(0.50f, 0.50f),
        PointF(0.74f, 0.50f)
    )

    /** 海克斯三张卡片下方刷新按钮中心 */
    val AUGMENT_REROLL_BUTTONS = listOf(
        PointF(0.26f, 0.72f),
        PointF(0.50f, 0.72f),
        PointF(0.74f, 0.72f)
    )

    /** 商店刷新按钮文字检验区（用于判断商店当前是否展开） */
    val SHOP_REFRESH_LABEL = RectF(0.15f, 0.88f, 0.27f, 0.98f)

    /** 商店刷新（D牌）点击中心 */
    val SHOP_REFRESH_ANCHOR = PointF(0.21f, 0.93f)

    /** 商店 5 张英雄牌底部名称 OCR 区 */
    val SHOP_NAMES = listOf(
        RectF(0.275f, 0.925f, 0.385f, 0.975f),
        RectF(0.395f, 0.925f, 0.505f, 0.975f),
        RectF(0.515f, 0.925f, 0.625f, 0.975f),
        RectF(0.635f, 0.925f, 0.745f, 0.975f),
        RectF(0.755f, 0.925f, 0.865f, 0.975f)
    )

    /** 商店 5 张英雄牌点击中心 */
    val SHOP_CARD_CENTERS = listOf(
        PointF(0.33f, 0.90f),
        PointF(0.45f, 0.90f),
        PointF(0.57f, 0.90f),
        PointF(0.69f, 0.90f),
        PointF(0.81f, 0.90f)
    )

    /** 棋盘中央奖励球识别区域（避开上下栏、左右备战席与角落火盆） */
    val ARENA_ORB_ZONE = RectF(0.23f, 0.22f, 0.77f, 0.68f)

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
