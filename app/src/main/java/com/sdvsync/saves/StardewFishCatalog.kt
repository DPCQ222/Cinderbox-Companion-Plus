package com.sdvsync.saves

enum class FishWeather { ANY, SUN, RAIN }

data class FishCatalogEntry(
    val itemId: String,
    val nameEn: String,
    val nameZh: String,
    val seasons: Set<Int>,
    val weather: FishWeather,
    val timeRange: String,
    val locationEn: String,
    val locationZh: String,
    val isCrabPot: Boolean = false
)

object StardewFishCatalog {
    private val ALL_S = setOf(0, 1, 2, 3)

    private fun f(
        id: String,
        en: String,
        zh: String,
        s: Set<Int>,
        w: FishWeather,
        t: String,
        lEn: String,
        lZh: String,
        pot: Boolean = false
    ) = FishCatalogEntry(id, en, zh, s, w, t, lEn, lZh, pot)

    val ALL: List<FishCatalogEntry> = listOf(
        f("128", "Pufferfish", "河豚", setOf(1), FishWeather.SUN, "12pm–4pm", "Ocean / Island", "大海 / 姜岛"),
        f("129", "Anchovy", "鳀鱼", setOf(0, 2), FishWeather.ANY, "Anytime", "Ocean", "大海"),
        f("130", "Tuna", "金枪鱼", setOf(1, 3), FishWeather.ANY, "6am–7pm", "Ocean / Island", "大海 / 姜岛"),
        f("131", "Sardine", "沙丁鱼", setOf(0, 2, 3), FishWeather.ANY, "6am–7pm", "Ocean", "大海"),
        f("132", "Bream", "鲷鱼", ALL_S, FishWeather.ANY, "6pm–2am", "River", "河流"),
        f("136", "Largemouth Bass", "大嘴鲈鱼", ALL_S, FishWeather.ANY, "6am–7pm", "Mountain Lake", "矿湖"),
        f("137", "Smallmouth Bass", "小嘴鲈鱼", setOf(0, 2), FishWeather.ANY, "Anytime", "River / Pond", "河流 / 池塘"),
        f("138", "Rainbow Trout", "虹鳟鱼", setOf(1), FishWeather.SUN, "6am–7pm", "River / Lake", "河流 / 矿湖"),
        f("139", "Salmon", "鲑鱼", setOf(2), FishWeather.ANY, "6am–7pm", "River", "河流"),
        f("140", "Walleye", "大眼鱼", setOf(2), FishWeather.RAIN, "12pm–2am", "River / Lake", "河流 / 矿湖"),
        f("141", "Perch", "河鲈", setOf(3), FishWeather.ANY, "Anytime", "River / Lake", "河流 / 矿湖"),
        f("142", "Carp", "鲤鱼", ALL_S, FishWeather.ANY, "Anytime", "Lake / Woods", "矿湖 / 秘密森林"),
        f("143", "Catfish", "鲶鱼", setOf(0, 2), FishWeather.RAIN, "6am–12am", "River / Woods", "河流 / 秘密森林"),
        f("144", "Pike", "狗鱼", setOf(1, 3), FishWeather.ANY, "Anytime", "River / Pond", "河流 / 池塘"),
        f("145", "Sunfish", "太阳鱼", setOf(0, 1), FishWeather.SUN, "6am–7pm", "River", "河流"),
        f("146", "Red Mullet", "红鲻鱼", setOf(1, 3), FishWeather.ANY, "6am–7pm", "Ocean", "大海"),
        f("147", "Herring", "鲱鱼", setOf(0, 3), FishWeather.ANY, "Anytime", "Ocean", "大海"),
        f("148", "Eel", "鳗鱼", setOf(0, 2), FishWeather.RAIN, "4pm–2am", "Ocean", "大海"),
        f("149", "Octopus", "章鱼", setOf(1), FishWeather.ANY, "6am–1pm", "Ocean / Island", "大海 / 姜岛"),
        f("150", "Red Snapper", "红鲷鱼", setOf(1, 2), FishWeather.RAIN, "6am–7pm", "Ocean", "大海"),
        f("151", "Squid", "鱿鱼", setOf(3), FishWeather.ANY, "6pm–2am", "Ocean", "大海"),
        f("154", "Sea Cucumber", "海参", setOf(2, 3), FishWeather.ANY, "6am–7pm", "Ocean", "大海"),
        f("155", "Super Cucumber", "大海参", setOf(1, 2), FishWeather.ANY, "6pm–2am", "Ocean / Island", "大海 / 姜岛"),
        f("156", "Ghostfish", "鬼鱼", ALL_S, FishWeather.ANY, "Anytime", "Mines 20/60", "矿井 20/60 层"),
        f("158", "Stonefish", "石鱼", ALL_S, FishWeather.ANY, "Anytime", "Mines 20", "矿井 20 层"),
        f("159", "Crimsonfish", "绯红鱼", setOf(1), FishWeather.ANY, "Anytime", "East Pier", "东码头（传说）"),
        f("160", "Angler", "鮟鱇鱼", setOf(2), FishWeather.ANY, "Anytime", "North of Joja", "Joja 北桥（传说）"),
        f("161", "Ice Pip", "冰柱鱼", ALL_S, FishWeather.ANY, "Anytime", "Mines 60", "矿井 60 层"),
        f("162", "Lava Eel", "岩浆鳗鱼", ALL_S, FishWeather.ANY, "Anytime", "Mines 100 / Volcano", "矿井100/火山"),
        f("163", "Legend", "传说之鱼", setOf(0), FishWeather.RAIN, "Anytime", "Mountain Lake", "矿湖圆木（传说）"),
        f("164", "Sandfish", "沙鱼", ALL_S, FishWeather.ANY, "6am–8pm", "Calico Desert", "沙漠池塘"),
        f("165", "Scorpion Carp", "蝎鲤鱼", ALL_S, FishWeather.ANY, "6am–8pm", "Calico Desert", "沙漠池塘"),
        f("267", "Flounder", "比目鱼", setOf(0, 1), FishWeather.ANY, "6am–8pm", "Ocean / Island", "大海 / 姜岛"),
        f("269", "Midnight Carp", "午夜鲤鱼", setOf(2, 3), FishWeather.ANY, "10pm–2am", "Lake / Pond", "矿湖 / 池塘"),
        f("682", "Mutant Carp", "变种鲤鱼", ALL_S, FishWeather.ANY, "Anytime", "The Sewers", "下水道（传说）"),
        f("698", "Sturgeon", "鲟鱼", setOf(1, 3), FishWeather.ANY, "6am–7pm", "Mountain Lake", "矿湖"),
        f("699", "Tiger Trout", "虎纹鳟鱼", setOf(2, 3), FishWeather.ANY, "6am–7pm", "River", "河流"),
        f("700", "Bullhead", "大头鱼", ALL_S, FishWeather.ANY, "Anytime", "Mountain Lake", "矿湖"),
        f("701", "Tilapia", "罗非鱼", setOf(1, 2), FishWeather.ANY, "6am–2pm", "Ocean / Island", "大海 / 姜岛"),
        f("702", "Chub", "鲢鱼", ALL_S, FishWeather.ANY, "Anytime", "River / Lake", "森林河 / 矿湖"),
        f("704", "Dorado", "麻哈脂鲤", setOf(1), FishWeather.ANY, "6am–7pm", "Forest River", "森林河流"),
        f("705", "Albacore", "青花鱼", setOf(2, 3), FishWeather.ANY, "6am–11am, 6pm–2am", "Ocean", "大海"),
        f("706", "Shad", "西鲱", setOf(0, 1, 2), FishWeather.RAIN, "9am–2am", "River", "河流"),
        f("707", "Lingcod", "蛇齿单线鱼", setOf(3), FishWeather.ANY, "Anytime", "River / Lake", "河流 / 矿湖"),
        f("708", "Halibut", "大比目鱼", setOf(0, 1, 3), FishWeather.ANY, "6am–11am, 7pm–2am", "Ocean", "大海"),
        f("734", "Woodskip", "木跃鱼", ALL_S, FishWeather.ANY, "Anytime", "Secret Woods", "秘密森林"),
        f("775", "Glacierfish", "冰川鱼", setOf(3), FishWeather.ANY, "Anytime", "Arrowhead Island", "箭头岛（传说）"),
        f("795", "Void Salmon", "虚空鲑鱼", ALL_S, FishWeather.ANY, "Anytime", "Witch's Swamp", "女巫沼泽"),
        f("796", "Slimejack", "史莱姆鱼", ALL_S, FishWeather.ANY, "Anytime", "Mutant Bug Lair", "突变虫穴"),
        f("798", "Midnight Squid", "午夜鱿鱼", setOf(3), FishWeather.ANY, "5pm–2am", "Night Market", "夜市潜艇"),
        f("799", "Spook Fish", "幽灵鱼", setOf(3), FishWeather.ANY, "5pm–2am", "Night Market", "夜市潜艇"),
        f("800", "Blobfish", "水滴鱼", setOf(3), FishWeather.ANY, "5pm–2am", "Night Market", "夜市潜艇"),
        f("836", "Stingray", "黄貂鱼", ALL_S, FishWeather.ANY, "Anytime", "Pirate Cove", "姜岛海盗湾"),
        f("837", "Lionfish", "狮子鱼", ALL_S, FishWeather.ANY, "Anytime", "Island Ocean", "姜岛大海"),
        f("838", "Blue Discus", "蓝铁饼鱼", ALL_S, FishWeather.ANY, "Anytime", "Island River", "姜岛河流"),
        f("372", "Clam", "蛤", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("715", "Lobster", "龙虾", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("716", "Crayfish", "小龙虾", ALL_S, FishWeather.ANY, "Crab Pot", "Freshwater", "淡水蟹笼", true),
        f("717", "Crab", "螃蟹", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("718", "Cockle", "鸟蛤", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("719", "Mussel", "蚌", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("720", "Shrimp", "虾", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("721", "Snail", "蜗牛", ALL_S, FishWeather.ANY, "Crab Pot", "Freshwater", "淡水蟹笼", true),
        f("722", "Periwinkle", "玉黍螺", ALL_S, FishWeather.ANY, "Crab Pot", "Freshwater", "淡水蟹笼", true),
        f("723", "Oyster", "牡蛎", ALL_S, FishWeather.ANY, "Crab Pot", "Ocean", "大海蟹笼", true),
        f("Goby", "Goby", "虾虎鱼", ALL_S, FishWeather.ANY, "Anytime", "Forest Waterfalls", "煤矿森林瀑布")
    )

    val BY_ID: Map<String, FishCatalogEntry> = ALL.associateBy { it.itemId }

    fun missingInSeason(season: Int, caughtIds: Set<String>): List<FishCatalogEntry> =
        ALL.filter { !it.isCrabPot && season in it.seasons && it.itemId !in caughtIds }
}
