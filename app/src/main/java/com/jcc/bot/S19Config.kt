package com.jcc.bot

data class LineupPreset(
    val id: String,
    val name: String,
    val tier: String,
    val coreHeroes: List<String>,
    val rollLevel: Int
)

object S19Config {
    val lineups = listOf(
        LineupPreset(
            id = "hyperpop",
            name = "高能流行 (约德尔慢D)",
            tier = "S",
            coreHeroes = listOf("吉格斯", "璐璐", "崔丝塔娜", "可酷伯", "提莫", "斯维因", "盖伦"),
            rollLevel = 5
        ),
        LineupPreset(
            id = "sona17",
            name = "琴女17 (10级娑娜九五)",
            tier = "S",
            coreHeroes = listOf("娑娜", "史密奇", "洛", "蒙多", "蕾欧娜", "加里奥", "奎桑提"),
            rollLevel = 10
        ),
        LineupPreset(
            id = "prodigy_malz",
            name = "天才玛尔扎哈 (+纳什男爵)",
            tier = "S",
            coreHeroes = listOf("玛尔扎哈", "拉露恩", "艾克", "拉克丝", "妮蔻", "布隆", "蕾欧娜"),
            rollLevel = 7
        ),
        LineupPreset(
            id = "guofeng95",
            name = "国风95",
            tier = "S",
            coreHeroes = listOf("霞", "孙悟空", "迦娜", "李青", "厄斐琉斯", "蒙多", "蕾欧娜"),
            rollLevel = 9
        ),
        LineupPreset(
            id = "jazz_jinx",
            name = "爵士金克丝 (稳分公式)",
            tier = "A",
            coreHeroes = listOf("金克丝", "史密奇", "希瓦娜", "梅尔", "悠米", "加里奥", "布隆"),
            rollLevel = 8
        )
    )
}
