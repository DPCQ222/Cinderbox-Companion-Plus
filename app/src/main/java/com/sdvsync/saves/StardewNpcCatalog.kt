package com.sdvsync.saves

data class NpcCatalogEntry(
    val npcId: String,
    val nameZh: String,
    val birthdaySeason: Int,
    val birthdayDay: Int,
    val marriageable: Boolean,
    val lovedGiftIds: List<String>
) {
    val birthdayDayOfYear: Int get() = birthdaySeason * 28 + birthdayDay
}

object StardewNpcCatalog {
    val ALL: List<NpcCatalogEntry> = listOf(
        // Spring
        NpcCatalogEntry("Kent", "肯特", 0, 4, false, listOf("607", "649")),
        NpcCatalogEntry("Lewis", "刘易斯", 0, 7, false, listOf("200", "235", "260", "614")),
        NpcCatalogEntry("Vincent", "文森特", 0, 10, false, listOf("221", "398", "721")),
        NpcCatalogEntry("Haley", "海莉", 0, 14, true, listOf("88", "221", "421", "610")),
        NpcCatalogEntry("Pam", "潘姆", 0, 18, false, listOf("24", "90", "199", "303", "346", "459")),
        NpcCatalogEntry("Shane", "谢恩", 0, 20, true, listOf("206", "215", "260", "346")),
        NpcCatalogEntry("Pierre", "皮埃尔", 0, 26, false, listOf("202")),
        NpcCatalogEntry("Emily", "艾米丽", 0, 27, true, listOf("60", "62", "64", "66", "68", "428", "440")),
        // Summer
        NpcCatalogEntry("Jas", "贾斯", 1, 4, false, listOf("221", "595", "604")),
        NpcCatalogEntry("Gus", "格斯", 1, 8, false, listOf("72", "213", "635", "729")),
        NpcCatalogEntry("Maru", "玛鲁", 1, 10, true, listOf("72", "215", "254", "336", "400", "787")),
        NpcCatalogEntry("Alex", "亚历克斯", 1, 13, true, listOf("201", "212")),
        NpcCatalogEntry("Sam", "山姆", 1, 17, true, listOf("90", "206", "731")),
        NpcCatalogEntry("Demetrius", "德米特里厄斯", 1, 19, false, listOf("207", "233", "232", "400")),
        NpcCatalogEntry("Dwarf", "矮人", 1, 22, false, listOf("60", "62", "64", "66", "68", "70", "749")),
        NpcCatalogEntry("Willy", "威利", 1, 24, false, listOf("72", "143", "149", "154", "337", "459")),
        NpcCatalogEntry("Leo", "雷欧", 1, 26, false, listOf("444", "834", "848", "289")),
        // Fall
        NpcCatalogEntry("Penny", "潘妮", 2, 2, true, listOf("60", "72", "254", "376", "212")),
        NpcCatalogEntry("Elliott", "艾利欧特", 2, 5, true, listOf("444", "637", "715", "732")),
        NpcCatalogEntry("Jodi", "乔迪", 2, 11, false, listOf("72", "200", "220", "222", "211")),
        NpcCatalogEntry("Abigail", "阿比盖尔", 2, 13, true, listOf("66", "128", "220", "276", "226")),
        NpcCatalogEntry("Sandy", "桑迪", 2, 15, false, listOf("18", "402", "593")),
        NpcCatalogEntry("Marnie", "玛妮", 2, 18, false, listOf("72", "221", "608", "240")),
        NpcCatalogEntry("Robin", "罗宾", 2, 21, false, listOf("224", "426", "636")),
        NpcCatalogEntry("George", "乔治", 2, 24, false, listOf("20", "205")),
        // Winter
        NpcCatalogEntry("Krobus", "科罗布斯", 3, 1, false, listOf("72", "276", "305", "308", "337")),
        NpcCatalogEntry("Linus", "莱纳斯", 3, 3, false, listOf("88", "90", "280", "234")),
        NpcCatalogEntry("Caroline", "卡洛琳", 3, 7, false, listOf("213", "593", "614")),
        NpcCatalogEntry("Sebastian", "塞巴斯蒂安", 3, 10, true, listOf("84", "227", "236", "575", "305")),
        NpcCatalogEntry("Harvey", "哈维", 3, 14, true, listOf("348", "395", "342", "432")),
        NpcCatalogEntry("Wizard", "法师", 3, 17, false, listOf("422", "155", "768", "769")),
        NpcCatalogEntry("Evelyn", "艾芙琳", 3, 20, false, listOf("72", "220", "284", "591", "595")),
        NpcCatalogEntry("Leah", "莉亚", 3, 23, true, listOf("196", "348", "426", "430", "606")),
        NpcCatalogEntry("Clint", "克林特", 3, 26, false, listOf("60", "62", "64", "66", "68", "70", "337", "749"))
    )

    val BY_ID: Map<String, NpcCatalogEntry> = ALL.associateBy { it.npcId.lowercase() }

    /**
     * Find upcoming birthdays within [withinDays] days (inclusive of today = 0) from (season, dayOfMonth).
     * Wraps cleanly across Winter 28 -> Spring 1.
     */
    fun upcomingBirthdays(currentSeason: Int, currentDay: Int, withinDays: Int = 7): List<Pair<NpcCatalogEntry, Int>> {
        val today = currentSeason.coerceIn(0, 3) * 28 + currentDay.coerceIn(1, 28)
        return ALL.mapNotNull { npc ->
            val rawDiff = npc.birthdayDayOfYear - today
            val diff = if (rawDiff >= 0) rawDiff else rawDiff + 112
            if (diff in 0..withinDays) npc to diff else null
        }.sortedBy { it.second }
    }
}
