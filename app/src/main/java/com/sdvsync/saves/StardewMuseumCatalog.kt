package com.sdvsync.saves

enum class MuseumCategory {
    ARTIFACT,
    MINERAL
}

data class MuseumCatalogItem(val id: String, val enName: String, val zhName: String, val category: MuseumCategory) {
    fun localizedName(isChinese: Boolean): String = if (isChinese) zhName else enName
}

/**
 * Complete offline catalog of all 95 vanilla Stardew Valley Museum donations
 * (42 Artifacts + 53 Minerals).
 */
object StardewMuseumCatalog {

    val items: List<MuseumCatalogItem> = listOf(
        // --- 42 Artifacts ---
        MuseumCatalogItem("96", "Dwarf Scroll I", "矮人卷轴 I", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("97", "Dwarf Scroll II", "矮人卷轴 II", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("98", "Dwarf Scroll III", "矮人卷轴 III", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("99", "Dwarf Scroll IV", "矮人卷轴 IV", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("100", "Chipped Amphora", "有缺口的土罐", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("101", "Arrowhead", "箭头", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("103", "Ancient Doll", "古代玩偶", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("104", "Elvish Jewelry", "精灵珠宝", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("105", "Chewing Stick", "咀嚼洁齿棒", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("106", "Ornamental Fan", "装饰用扇子", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("107", "Dinosaur Egg", "恐龙蛋", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("108", "Rare Disc", "稀有圆盘", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("109", "Ancient Sword", "古剑", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("110", "Rusty Spoon", "生锈的汤匙", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("111", "Rusty Spur", "生锈的靴刺", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("112", "Rusty Cog", "生锈的齿轮", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("113", "Chicken Statue", "鸡雕像", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("114", "Ancient Seed", "古代种子", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("115", "Prehistoric Tool", "史前工具", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("116", "Dried Starfish", "干海星", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("117", "Anchor", "锚", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("118", "Glass Shards", "玻璃碎片", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("119", "Bone Flute", "骨笛", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("120", "Prehistoric Handaxe", "史前手斧", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("121", "Dwarvish Helm", "矮人头盔", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("122", "Dwarf Gadget", "矮人小工具", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("123", "Ancient Drum", "古代鼓", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("124", "Golden Mask", "黄金面具", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("125", "Golden Relic", "黄金遗物", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("126", "Strange Doll (Green)", "诡异玩偶（绿）", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("127", "Strange Doll (Yellow)", "诡异玩偶（黄）", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("579", "Prehistoric Scapula", "史前肩胛骨", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("580", "Prehistoric Tibia", "史前胫骨", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("581", "Prehistoric Skull", "史前头骨", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("582", "Skeletal Hand", "手部骨骼", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("583", "Prehistoric Rib", "史前肋骨", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("584", "Prehistoric Vertebra", "史前脊骨", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("585", "Skeletal Tail", "尾部骨骼", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("586", "Nautilus Fossil", "鹦鹉螺化石", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("587", "Amphibian Fossil", "两栖动物化石", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("588", "Palm Fossil", "棕榈化石", MuseumCategory.ARTIFACT),
        MuseumCatalogItem("589", "Trilobite", "三叶虫", MuseumCategory.ARTIFACT),
        // --- 53 Minerals ---
        MuseumCatalogItem("60", "Emerald", "绿宝石", MuseumCategory.MINERAL),
        MuseumCatalogItem("62", "Aquamarine", "海蓝宝石", MuseumCategory.MINERAL),
        MuseumCatalogItem("64", "Ruby", "红宝石", MuseumCategory.MINERAL),
        MuseumCatalogItem("66", "Amethyst", "紫水晶", MuseumCategory.MINERAL),
        MuseumCatalogItem("68", "Topaz", "黄水晶", MuseumCategory.MINERAL),
        MuseumCatalogItem("70", "Jade", "翡翠", MuseumCategory.MINERAL),
        MuseumCatalogItem("72", "Diamond", "钻石", MuseumCategory.MINERAL),
        MuseumCatalogItem("74", "Prismatic Shard", "五彩碎片", MuseumCategory.MINERAL),
        MuseumCatalogItem("80", "Quartz", "石英", MuseumCategory.MINERAL),
        MuseumCatalogItem("82", "Fire Quartz", "火水晶", MuseumCategory.MINERAL),
        MuseumCatalogItem("84", "Frozen Tear", "泪晶", MuseumCategory.MINERAL),
        MuseumCatalogItem("86", "Earth Crystal", "地晶", MuseumCategory.MINERAL),
        MuseumCatalogItem("538", "Alamite", "透闪石", MuseumCategory.MINERAL),
        MuseumCatalogItem("539", "Bixite", "黑方锰矿", MuseumCategory.MINERAL),
        MuseumCatalogItem("540", "Baryte", "重晶石", MuseumCategory.MINERAL),
        MuseumCatalogItem("541", "Aerinite", "青泥石", MuseumCategory.MINERAL),
        MuseumCatalogItem("542", "Calcite", "方解石", MuseumCategory.MINERAL),
        MuseumCatalogItem("543", "Dolomite", "白云石", MuseumCategory.MINERAL),
        MuseumCatalogItem("544", "Esperite", "硅钙铅锌矿", MuseumCategory.MINERAL),
        MuseumCatalogItem("545", "Fluorapatite", "氟磷灰石", MuseumCategory.MINERAL),
        MuseumCatalogItem("546", "Geminite", "杰明石", MuseumCategory.MINERAL),
        MuseumCatalogItem("547", "Helvite", "日光榴石", MuseumCategory.MINERAL),
        MuseumCatalogItem("548", "Jamborite", "绿镍矿", MuseumCategory.MINERAL),
        MuseumCatalogItem("549", "Jagoite", "铁硅铅矿", MuseumCategory.MINERAL),
        MuseumCatalogItem("550", "Kyanite", "蓝晶石", MuseumCategory.MINERAL),
        MuseumCatalogItem("551", "Lunarite", "月光石", MuseumCategory.MINERAL),
        MuseumCatalogItem("552", "Malachite", "孔雀石", MuseumCategory.MINERAL),
        MuseumCatalogItem("553", "Neptunite", "柱星叶石", MuseumCategory.MINERAL),
        MuseumCatalogItem("554", "Lemon Stone", "柠檬石", MuseumCategory.MINERAL),
        MuseumCatalogItem("555", "Nekoite", "水硅钙石", MuseumCategory.MINERAL),
        MuseumCatalogItem("556", "Orpiment", "雌黄", MuseumCategory.MINERAL),
        MuseumCatalogItem("557", "Petrified Slime", "石化史莱姆", MuseumCategory.MINERAL),
        MuseumCatalogItem("558", "Thunder Egg", "雷公蛋", MuseumCategory.MINERAL),
        MuseumCatalogItem("559", "Pyrite", "黄铁矿", MuseumCategory.MINERAL),
        MuseumCatalogItem("560", "Ocean Stone", "海洋石", MuseumCategory.MINERAL),
        MuseumCatalogItem("561", "Ghost Crystal", "幽灵水晶", MuseumCategory.MINERAL),
        MuseumCatalogItem("562", "Tigerseye", "虎眼石", MuseumCategory.MINERAL),
        MuseumCatalogItem("563", "Jasper", "碧玉", MuseumCategory.MINERAL),
        MuseumCatalogItem("564", "Opal", "猫眼石", MuseumCategory.MINERAL),
        MuseumCatalogItem("565", "Fire Opal", "火欧泊", MuseumCategory.MINERAL),
        MuseumCatalogItem("566", "Celestine", "天青石", MuseumCategory.MINERAL),
        MuseumCatalogItem("567", "Marble", "大理石", MuseumCategory.MINERAL),
        MuseumCatalogItem("568", "Sandstone", "沙岩", MuseumCategory.MINERAL),
        MuseumCatalogItem("569", "Granite", "花岗岩", MuseumCategory.MINERAL),
        MuseumCatalogItem("570", "Basalt", "玄武岩", MuseumCategory.MINERAL),
        MuseumCatalogItem("571", "Limestone", "石灰石", MuseumCategory.MINERAL),
        MuseumCatalogItem("572", "Soapstone", "皂石", MuseumCategory.MINERAL),
        MuseumCatalogItem("573", "Hematite", "赤铁矿", MuseumCategory.MINERAL),
        MuseumCatalogItem("574", "Mudstone", "泥石", MuseumCategory.MINERAL),
        MuseumCatalogItem("575", "Obsidian", "黑曜石", MuseumCategory.MINERAL),
        MuseumCatalogItem("576", "Slate", "板岩", MuseumCategory.MINERAL),
        MuseumCatalogItem("577", "Fairy Stone", "精灵石", MuseumCategory.MINERAL),
        MuseumCatalogItem("578", "Star Shards", "陶瓷碎片", MuseumCategory.MINERAL)
    )

    val byId: Map<String, MuseumCatalogItem> = items.associateBy { it.id }

    const val TOTAL_ARTIFACTS: Int = 42
    const val TOTAL_MINERALS: Int = 53
    const val TOTAL_VANILLA_ITEMS: Int = 95
}
