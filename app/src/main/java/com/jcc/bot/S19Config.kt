package com.jcc.bot

data class LineupPreset(
    val id: String,
    val name: String,
    val tier: String,
    val coreHeroes: List<String>,
    val rollLevel: Int,
    val minInterestGold: Int,
    val augmentScores: Map<String, Int>,
    val keywordScores: Map<String, Int>,
    val heroAliases: Map<String, String> = S19Config.DEFAULT_HERO_ALIASES
)

object S19Config {

    /** 针对游戏艺术字常见的中文 OCR 纠错映射 */
    val DEFAULT_HERO_ALIASES = mapOf(
        "姿娜" to "娑娜",
        "沙娜" to "娑娜",
        "可酷柏" to "可酷伯",
        "崔丝塔那" to "崔丝塔娜",
        "马尔扎哈" to "玛尔扎哈",
        "玛尔札哈" to "玛尔扎哈",
        "史密其" to "史密奇",
        "布龙" to "布隆",
        "佛耶哥" to "佛耶戈",
        "厄菲琉斯" to "厄斐琉斯",
        "奎桑提" to "奎桑提",
        "伊莉斯" to "伊莉丝",
        "蕾欧那" to "蕾欧娜",
        "萨勒芬妮" to "萨勒芬妮"
    )

    private val COMMON_AUGMENT_SCORES = mapOf(
        "棱彩门票" to 92,
        "团队建设" to 86,
        "英勇福袋" to 85,
        "大百宝袋" to 82,
        "珠光莲花" to 85,
        "飞升" to 82,
        "源计划植入" to 78,
        "升级咯" to 88,
        "潘朵拉的备战席" to 82,
        "潘多拉的备战席" to 82
    )

    private val COMMON_ECON_KEYWORDS = mapOf(
        "刷新" to 75,
        "门票" to 80,
        "金币" to 78,
        "经验" to 78,
        "升级" to 80,
        "冠冕" to 84,
        "纹章" to 82,
        "转职" to 82,
        "复制器" to 80,
        "战利品" to 74,
        "暴击" to 72,
        "攻速" to 70,
        "治疗" to 70
    )

    val lineups = listOf(
        LineupPreset(
            id = "hyperpop",
            name = "高能流行 (约德尔慢D)",
            tier = "S",
            coreHeroes = listOf("吉格斯", "璐璐", "崔丝塔娜", "可酷伯", "提莫", "斯维因", "盖伦"),
            rollLevel = 5,
            minInterestGold = 50,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "刷新.exe" to 100,
                "高能流行" to 96,
                "超流行乐" to 96,
                "贸易中心" to 88
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("流行" to 90, "刷新" to 86)
        ),
        LineupPreset(
            id = "sona17",
            name = "琴女17 (10级娑娜九五)",
            tier = "S",
            coreHeroes = listOf("娑娜", "史密奇", "洛", "蒙多", "蕾欧娜", "加里奥", "奎桑提", "阿狸", "泽丽"),
            rollLevel = 10,
            minInterestGold = 50,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "升级咯" to 100,
                "后期收益" to 96,
                "双排" to 92,
                "知识下载" to 90,
                "秘法手套" to 88
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("经验" to 92, "升级" to 95, "金币" to 88)
        ),
        LineupPreset(
            id = "prodigy_malz",
            name = "天才玛尔扎哈 (+纳什男爵)",
            tier = "S",
            coreHeroes = listOf("玛尔扎哈", "拉露恩", "艾克", "拉克丝", "妮蔻", "布隆", "蕾欧娜"),
            rollLevel = 7,
            minInterestGold = 50,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "悬枪济世" to 94,
                "天才" to 94,
                "源计划上行链路" to 88
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("天才" to 92, "法术" to 82, "法力" to 80)
        ),
        LineupPreset(
            id = "guofeng95",
            name = "国风95",
            tier = "S",
            coreHeroes = listOf("霞", "孙悟空", "迦娜", "李青", "厄斐琉斯", "拉露恩", "蒙多", "蕾欧娜", "奎桑提"),
            rollLevel = 9,
            minInterestGold = 50,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "国风" to 94,
                "升级咯" to 96,
                "后期收益" to 94
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("国风" to 90, "经验" to 88, "经济" to 86)
        ),
        LineupPreset(
            id = "jazz_jinx",
            name = "爵士金克丝 (稳分公式)",
            tier = "A",
            coreHeroes = listOf("金克丝", "史密奇", "希瓦娜", "梅尔", "悠米", "加里奥", "布隆", "卢锡安", "安妮"),
            rollLevel = 8,
            minInterestGold = 50,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "夜空正被点亮" to 96,
                "洗耳恭听" to 92,
                "爵士" to 90
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("爵士" to 90, "火花" to 88, "制作人" to 86)
        ),
        LineupPreset(
            id = "true_damage",
            name = "真实伤害",
            tier = "S",
            coreHeroes = listOf("亚索", "赛娜", "艾克", "凯南", "阿卡丽", "永恩", "奇亚娜"),
            rollLevel = 8,
            minInterestGold = 50,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "他是电 他是光" to 98,
                "真实伤害" to 94
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("真伤" to 88, "闪耀" to 86)
        ),
        LineupPreset(
            id = "kda_neeko",
            name = "K/DA 赌妮蔻",
            tier = "A",
            coreHeroes = listOf("妮蔻", "萨勒芬妮", "莉莉娅", "古拉加斯", "伊芙琳", "阿卡丽", "卡莎"),
            rollLevel = 6,
            minInterestGold = 30,
            augmentScores = COMMON_AUGMENT_SCORES + mapOf(
                "巨星能量" to 98,
                "叫嚣着狂乱的极致" to 94
            ),
            keywordScores = COMMON_ECON_KEYWORDS + mapOf("星级" to 88, "巨星" to 90)
        )
    )
}
