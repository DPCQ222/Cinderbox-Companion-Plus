package com.sdvsync.saves

import java.util.Locale

/**
 * Offline Stardew Valley 1.6 Bilingual (ZH/EN) dictionary for Community Center rooms,
 * vanilla & remixed bundles, item IDs, villagers, farm animals, buildings, and recipes.
 * Modded / unknown IDs gracefully fall back to their raw name or ID.
 */
object StardewDictionary {

    fun isChineseLocale(locale: Locale = Locale.getDefault()): Boolean = locale.language.equals("zh", ignoreCase = true)

    private val roomNamesZh = mapOf(
        "Crafts Room" to "工艺室",
        "Pantry" to "茶水间",
        "Fish Tank" to "鱼缸",
        "Boiler Room" to "锅炉房",
        "Bulletin Board" to "布告栏",
        "Vault" to "金库",
        "Abandoned Joja Mart" to "废弃 Joja 超市"
    )

    private val roomRewards = mapOf(
        "Crafts Room" to ("Bridge Repair" to "修复采石场桥梁"),
        "Pantry" to ("Greenhouse" to "修复温室"),
        "Fish Tank" to ("Glittering Boulder" to "移除闪光巨石（淘盘）"),
        "Boiler Room" to ("Minecarts" to "修复矿车传送"),
        "Bulletin Board" to ("Town Friendship" to "全镇村民好感度提升"),
        "Vault" to ("Bus Repair" to "修复前往沙漠的巴士"),
        "Abandoned Joja Mart" to ("Movie Theater" to "解锁电影院")
    )

    private val jojaProjects = mapOf(
        "jojaPantry" to ("Greenhouse (35,000g)" to "温室（35,000g）"),
        "jojaCraftsRoom" to ("Bridge (25,000g)" to "采石场桥梁（25,000g）"),
        "jojaFishTank" to ("Panning (20,000g)" to "移除巨石 / 淘盘（20,000g）"),
        "jojaBoilerRoom" to ("Minecarts (15,000g)" to "矿车系统（15,000g）"),
        "jojaVault" to ("Bus (40,000g)" to "沙漠巴士（40,000g）"),
        "ccMovieTheaterJoja" to ("Movie Theater (500,000g)" to "电影院（500,000g）")
    )

    private val bundleNamesZh = mapOf(
        // Crafts Room
        "Spring Foraging" to "春季觅食收集包",
        "Summer Foraging" to "夏季觅食收集包",
        "Fall Foraging" to "秋季觅食收集包",
        "Winter Foraging" to "冬季觅食收集包",
        "Construction" to "建筑收集包",
        "Exotic Foraging" to "异国情调觅食收集包",
        "Sticky" to "粘稠收集包",
        "Wild Medicine" to "草药收集包",
        // Pantry
        "Spring Crops" to "春季作物收集包",
        "Summer Crops" to "夏季作物收集包",
        "Fall Crops" to "秋季作物收集包",
        "Quality Crops" to "高品质作物收集包",
        "Animal" to "动物收集包",
        "Artisan" to "工匠收集包",
        "Rare Crops" to "稀有作物收集包",
        "Fish Farmer's" to "养鱼人收集包",
        "Garden" to "花园收集包",
        "Brewer's" to "酿酒师收集包",
        // Fish Tank
        "River Fish" to "河鱼收集包",
        "Lake Fish" to "湖鱼收集包",
        "Ocean Fish" to "海鱼收集包",
        "Night Fishing" to "夜间垂钓收集包",
        "Crab Pot" to "蟹笼收集包",
        "Specialty Fish" to "特色鱼类收集包",
        "Quality Fish" to "高品质鱼收集包",
        "Master Fisher's" to "钓鱼大师收集包",
        // Boiler Room
        "Blacksmith's" to "铁匠收集包",
        "Geologist's" to "地质学家收集包",
        "Adventurer's" to "冒险家收集包",
        "Treasure Hunter's" to "寻宝猎人收集包",
        "Engineer's" to "工程师收集包",
        // Bulletin Board
        "Chef's" to "厨师收集包",
        "Dye" to "染料收集包",
        "Field Research" to "土地研究收集包",
        "Fodder" to "饲料收集包",
        "Enchanter's" to "魔法师收集包",
        "Children's" to "儿童收集包",
        "Forager's" to "觅食者收集包",
        "Home Cook's" to "家庭主厨收集包",
        // Vault
        "2,500" to "2,500 金币收集包",
        "2,500g" to "2,500 金币收集包",
        "5,000" to "5,000 金币收集包",
        "5,000g" to "5,000 金币收集包",
        "10,000" to "10,000 金币收集包",
        "10,000g" to "10,000 金币收集包",
        "25,000" to "25,000 金币收集包",
        "25,000g" to "25,000 金币收集包",
        // Abandoned Joja Mart
        "The Missing" to "遗失收集包",
        "Missing" to "遗失收集包"
    )

    // Vanilla + 1.6 Bundle Item IDs (EN to ZH)
    private val itemById: Map<String, Pair<String, String>> = mapOf(
        // Vault gold
        "-1" to ("Gold" to "金币"),
        // Forage
        "16" to ("Wild Horseradish" to "野山葵"),
        "18" to ("Daffodil" to "黄水仙"),
        "20" to ("Leek" to "韭葱"),
        "22" to ("Dandelion" to "蒲公英"),
        "78" to ("Cave Carrot" to "山洞萝卜"),
        "88" to ("Coconut" to "椰子"),
        "90" to ("Cactus Fruit" to "仙人掌果子"),
        "92" to ("Sap" to "树液"),
        "257" to ("Morel" to "羊肚菌"),
        "259" to ("Fiddlehead Fern" to "蕨菜"),
        "281" to ("Chanterelle" to "鸡油菌"),
        "296" to ("Salmonberry" to "美洲大树莓"),
        "396" to ("Spice Berry" to "香味浆果"),
        "398" to ("Grape" to "葡萄"),
        "402" to ("Sweet Pea" to "甜豌豆"),
        "404" to ("Common Mushroom" to "普通蘑菇"),
        "406" to ("Wild Plum" to "野梅"),
        "408" to ("Hazelnut" to "榛子"),
        "410" to ("Blackberry" to "黑莓"),
        "412" to ("Winter Root" to "冬根"),
        "414" to ("Crystal Fruit" to "水晶果"),
        "416" to ("Snow Yam" to "雪山药"),
        "418" to ("Crocus" to "番红花"),
        "420" to ("Red Mushroom" to "红蘑菇"),
        "422" to ("Purple Mushroom" to "紫蘑菇"),
        "724" to ("Maple Syrup" to "枫糖浆"),
        "725" to ("Oak Resin" to "橡树树脂"),
        "726" to ("Pine Tar" to "松焦油"),
        "388" to ("Wood" to "木材"),
        "390" to ("Stone" to "石头"),
        "709" to ("Hardwood" to "硬木"),
        "771" to ("Fiber" to "纤维"),
        "Moss" to ("Moss" to "苔藓"),
        // Crops & Fruit
        "24" to ("Parsnip" to "防风草"),
        "188" to ("Green Bean" to "青豆"),
        "190" to ("Cauliflower" to "花椰菜"),
        "192" to ("Potato" to "土豆"),
        "248" to ("Garlic" to "蒜"),
        "250" to ("Kale" to "甘蓝菜"),
        "252" to ("Rhubarb" to "大黄"),
        "254" to ("Melon" to "甜瓜"),
        "256" to ("Tomato" to "西红柿"),
        "258" to ("Blueberry" to "蓝莓"),
        "260" to ("Hot Pepper" to "辣椒"),
        "262" to ("Wheat" to "小麦"),
        "264" to ("Radish" to "萝卜"),
        "266" to ("Red Cabbage" to "红叶卷心菜"),
        "268" to ("Starfruit" to "杨桃"),
        "270" to ("Corn" to "玉米"),
        "272" to ("Eggplant" to "茄子"),
        "274" to ("Artichoke" to "洋蓟"),
        "276" to ("Pumpkin" to "南瓜"),
        "278" to ("Bok Choy" to "小白菜"),
        "280" to ("Yam" to "山药"),
        "282" to ("Cranberries" to "蔓越莓"),
        "284" to ("Beet" to "甜菜"),
        "300" to ("Amaranth" to "苋菜"),
        "304" to ("Hops" to "啤酒花"),
        "417" to ("Sweet Gem Berry" to "宝石甜莓"),
        "421" to ("Sunflower" to "向日葵"),
        "433" to ("Coffee Bean" to "咖啡豆"),
        "454" to ("Ancient Fruit" to "上古水果"),
        "591" to ("Tulip" to "郁金香"),
        "593" to ("Summer Spangle" to "夏季亮片"),
        "595" to ("Fairy Rose" to "玫瑰仙子"),
        "597" to ("Blue Jazz" to "蓝爵"),
        "376" to ("Poppy" to "虞美人花"),
        "613" to ("Apple" to "苹果"),
        "634" to ("Apricot" to "杏子"),
        "635" to ("Orange" to "橙子"),
        "636" to ("Peach" to "桃子"),
        "637" to ("Pomegranate" to "石榴"),
        "638" to ("Cherry" to "樱桃"),
        // Animal & Artisan
        "174" to ("Large Egg (White)" to "大鸡蛋"),
        "176" to ("Egg" to "鸡蛋"),
        "182" to ("Large Egg (Brown)" to "棕色大鸡蛋"),
        "184" to ("Milk" to "牛奶"),
        "186" to ("Large Milk" to "大壶牛奶"),
        "436" to ("Goat Milk" to "羊奶"),
        "438" to ("Large Goat Milk" to "大瓶羊奶"),
        "440" to ("Wool" to "动物毛"),
        "442" to ("Duck Egg" to "鸭蛋"),
        "444" to ("Duck Feather" to "鸭毛"),
        "446" to ("Rabbit's Foot" to "兔子的脚"),
        "307" to ("Dinosaur Mayonnaise" to "恐龙蛋黄酱"),
        "308" to ("Void Mayonnaise" to "虚空蛋黄酱"),
        "340" to ("Honey" to "蜂蜜"),
        "342" to ("Pickles" to "腌菜"),
        "344" to ("Jelly" to "果酱"),
        "346" to ("Beer" to "啤酒"),
        "348" to ("Wine" to "果酒"),
        "350" to ("Juice" to "果汁"),
        "424" to ("Cheese" to "奶酪"),
        "426" to ("Goat Cheese" to "山羊奶酪"),
        "428" to ("Cloth" to "布料"),
        "430" to ("Truffle" to "松露"),
        "432" to ("Truffle Oil" to "松露油"),
        "459" to ("Mead" to "蜜蜂酒"),
        "303" to ("Pale Ale" to "淡啤酒"),
        "614" to ("Green Tea" to "绿茶"),
        "812" to ("Roe" to "鱼籽"),
        "447" to ("Aged Roe" to "腌鱼籽"),
        "445" to ("Caviar" to "鱼子酱"),
        "Raisins" to ("Raisins" to "葡萄干"),
        "DriedFruit" to ("Dried Fruit" to "果干"),
        "DriedMushrooms" to ("Dried Mushrooms" to "蘑菇干"),
        "SmokedFish" to ("Smoked Fish" to "熏鱼"),
        // Fish & Crab Pot
        "128" to ("Pufferfish" to "河豚"),
        "129" to ("Anchovy" to "鳀鱼"),
        "130" to ("Tuna" to "金枪鱼"),
        "131" to ("Sardine" to "沙丁鱼"),
        "132" to ("Bream" to "鲷鱼"),
        "136" to ("Largemouth Bass" to "大嘴鲈鱼"),
        "137" to ("Smallmouth Bass" to "小嘴鲈鱼"),
        "138" to ("Rainbow Trout" to "虹鳟鱼"),
        "139" to ("Salmon" to "鲑鱼"),
        "140" to ("Walleye" to "大眼鱼"),
        "141" to ("Perch" to "河鲈"),
        "142" to ("Carp" to "鲤鱼"),
        "143" to ("Catfish" to "鲶鱼"),
        "144" to ("Pike" to "狗鱼"),
        "145" to ("Sunfish" to "太阳鱼"),
        "146" to ("Red Mullet" to "红鲻鱼"),
        "147" to ("Herring" to "鲱鱼"),
        "148" to ("Eel" to "鳗鱼"),
        "149" to ("Octopus" to "章鱼"),
        "150" to ("Red Snapper" to "红鲷鱼"),
        "151" to ("Squid" to "鱿鱼"),
        "154" to ("Sea Cucumber" to "海参"),
        "155" to ("Super Cucumber" to "大海参"),
        "156" to ("Ghostfish" to "鬼鱼"),
        "158" to ("Stonefish" to "石鱼"),
        "161" to ("Ice Pip" to "冰柱鱼"),
        "162" to ("Lava Eel" to "岩浆鳗鱼"),
        "164" to ("Sandfish" to "沙鱼"),
        "165" to ("Scorpion Carp" to "蝎鲤鱼"),
        "267" to ("Flounder" to "比目鱼"),
        "269" to ("Midnight Carp" to "午夜鲤鱼"),
        "698" to ("Sturgeon" to "鲟鱼"),
        "699" to ("Tiger Trout" to "虎纹鳟鱼"),
        "700" to ("Bullhead" to "大头鱼"),
        "701" to ("Tilapia" to "罗非鱼"),
        "702" to ("Chub" to "鲢鱼"),
        "704" to ("Dorado" to "麻哈脂鲤"),
        "705" to ("Albacore" to "青花鱼"),
        "706" to ("Shad" to "西鲱"),
        "707" to ("Lingcod" to "蛇齿单线鱼"),
        "708" to ("Halibut" to "大比目鱼"),
        "734" to ("Woodskip" to "木跃鱼"),
        "795" to ("Void Salmon" to "虚空鲑鱼"),
        "796" to ("Slimejack" to "史莱姆鱼"),
        "798" to ("Midnight Squid" to "午夜鱿鱼"),
        "799" to ("Spook Fish" to "幽灵鱼"),
        "800" to ("Blobfish" to "水滴鱼"),
        "372" to ("Clam" to "蛤"),
        "715" to ("Lobster" to "龙虾"),
        "716" to ("Crayfish" to "小龙虾"),
        "717" to ("Crab" to "螃蟹"),
        "718" to ("Cockle" to "鸟蛤"),
        "719" to ("Mussel" to "蚌"),
        "720" to ("Shrimp" to "虾"),
        "721" to ("Snail" to "蜗牛"),
        "722" to ("Periwinkle" to "玉黍螺"),
        "723" to ("Oyster" to "牡蛎"),
        "393" to ("Coral" to "珊瑚"),
        "397" to ("Sea Urchin" to "海胆"),
        "392" to ("Nautilus Shell" to "鹦鹉螺"),
        // Boiler Room / Mining / Combat / Misc
        "334" to ("Copper Bar" to "铜锭"),
        "335" to ("Iron Bar" to "铁锭"),
        "336" to ("Gold Bar" to "金锭"),
        "337" to ("Iridium Bar" to "铱锭"),
        "338" to ("Refined Quartz" to "精炼石英"),
        "378" to ("Copper Ore" to "铜矿石"),
        "380" to ("Iron Ore" to "铁矿石"),
        "382" to ("Coal" to "煤炭"),
        "384" to ("Gold Ore" to "金矿石"),
        "386" to ("Iridium Ore" to "铱矿石"),
        "766" to ("Slime" to "史莱姆泥"),
        "767" to ("Bat Wing" to "蝙蝠翅膀"),
        "768" to ("Solar Essence" to "太阳精华"),
        "769" to ("Void Essence" to "虚空精华"),
        "881" to ("Bone Fragment" to "骨头碎片"),
        "787" to ("Battery Pack" to "电池组"),
        "178" to ("Hay" to "干草"),
        "245" to ("Sugar" to "糖"),
        "246" to ("Wheat Flour" to "大麦粉"),
        "194" to ("Fried Egg" to "煎鸡蛋"),
        "228" to ("Maki Roll" to "生鱼寿司"),
        "229" to ("Tortilla" to "墨西哥薄饼"),
        "233" to ("Ice Cream" to "冰淇淋"),
        "234" to ("Blueberry Tart" to "蓝莓千层酥"),
        "220" to ("Chocolate Cake" to "巧克力蛋糕"),
        "221" to ("Pink Cake" to "粉红蛋糕"),
        "222" to ("Rhubarb Pie" to "大黄派"),
        "223" to ("Cookie" to "饼干"),
        "395" to ("Coffee" to "咖啡"),
        "611" to ("Blackberry Cobbler" to "黑莓脆皮饼"),
        "731" to ("Maple Bar" to "枫糖棒"),
        "728" to ("Fish Stew" to "烩鱼汤"),
        "201" to ("Complete Breakfast" to "完美早餐"),
        "167" to ("Joja Cola" to "Joja 可乐"),
        "815" to ("Tea Leaves" to "茶叶"),
        "305" to ("Void Egg" to "虚空蛋"),
        "684" to ("Bug Meat" to "虫肉"),
        "495" to ("Spring Seeds" to "春季种子"),
        "496" to ("Summer Seeds" to "夏季种子"),
        "497" to ("Fall Seeds" to "秋季种子"),
        "498" to ("Winter Seeds" to "冬季种子"),
        "770" to ("Mixed Seeds" to "混合种子"),
        "309" to ("Acorn" to "橡子"),
        "310" to ("Maple Seed" to "枫树种子"),
        "311" to ("Pine Cone" to "松果"),
        "292" to ("Mahogany Seed" to "桃花心木种子"),
        "465" to ("Speed-Gro" to "生长激素"),
        "466" to ("Deluxe Speed-Gro" to "高级生长激素"),
        "368" to ("Basic Fertilizer" to "初级肥料"),
        "369" to ("Quality Fertilizer" to "高级肥料"),
        "370" to ("Basic Retaining Soil" to "初级保湿土壤"),
        "371" to ("Quality Retaining Soil" to "高级保湿土壤"),
        "299" to ("Amaranth Seeds" to "苋菜种子"),
        "690" to ("Warp Totem: Farm" to "传送图腾：农场"),
        "689" to ("Warp Totem: Mountains" to "传送图腾：山岭"),
        "688" to ("Warp Totem: Beach" to "传送图腾：海滩"),
        "261" to ("Warp Totem: Desert" to "传送图腾：沙漠"),
        "535" to ("Geode" to "晶球"),
        "536" to ("Frozen Geode" to "冰封晶球"),
        "537" to ("Magma Geode" to "岩浆晶球"),
        "749" to ("Omni Geode" to "万象晶球"),
        "275" to ("Artifact Trove" to "古物宝藏"),
        "791" to ("Golden Coconut" to "金椰子"),
        "394" to ("Rainbow Shell" to "彩虹贝壳"),
        "373" to ("Golden Pumpkin" to "黄金南瓜"),
        "797" to ("Pearl" to "珍珠"),
        "107" to ("Dinosaur Egg" to "恐龙蛋"),
        "423" to ("Rice" to "大米")
    )

    private val npcNamesZh = mapOf(
        "Abigail" to "阿比盖尔",
        "Alex" to "亚历克斯",
        "Caroline" to "卡洛琳",
        "Clint" to "克林特",
        "Demetrius" to "德米特里厄斯",
        "Dwarf" to "矮人",
        "Elliott" to "艾利欧特",
        "Emily" to "艾米丽",
        "Evelyn" to "艾芙琳",
        "George" to "乔治",
        "Gus" to "格斯",
        "Haley" to "海莉",
        "Harvey" to "哈维",
        "Jas" to "贾斯",
        "Jodi" to "乔迪",
        "Kent" to "肯特",
        "Krobus" to "科罗布斯",
        "Leah" to "莉亚",
        "Leo" to "雷欧",
        "Lewis" to "刘易斯",
        "Linus" to "莱纳斯",
        "Marnie" to "玛妮",
        "Maru" to "玛鲁",
        "Pam" to "潘姆",
        "Penny" to "潘妮",
        "Pierre" to "皮埃尔",
        "Robin" to "罗宾",
        "Sam" to "山姆",
        "Sandy" to "桑迪",
        "Sebastian" to "塞巴斯蒂安",
        "Shane" to "谢恩",
        "Vincent" to "文森特",
        "Willy" to "威利",
        "Wizard" to "法师"
    )

    val marriageCandidates: Set<String> = setOf(
        "Abigail",
        "Alex",
        "Elliott",
        "Emily",
        "Haley",
        "Harvey",
        "Leah",
        "Maru",
        "Penny",
        "Sam",
        "Sebastian",
        "Shane",
        "Krobus"
    )

    private val relationshipStatusZh = mapOf(
        "Friendly" to "友好",
        "Dating" to "约会中",
        "Engaged" to "已订婚",
        "Married" to "已婚",
        "Divorced" to "已离婚"
    )

    private val animalTypesZh = mapOf(
        "White Chicken" to "白鸡",
        "Brown Chicken" to "棕鸡",
        "Blue Chicken" to "蓝鸡",
        "Void Chicken" to "虚空鸡",
        "Golden Chicken" to "金鸡",
        "Duck" to "鸭",
        "Rabbit" to "兔子",
        "Dinosaur" to "恐龙",
        "White Cow" to "白牛",
        "Brown Cow" to "棕牛",
        "Goat" to "山羊",
        "Sheep" to "绵羊",
        "Pig" to "猪",
        "Ostrich" to "鸵鸟"
    )

    private val buildingTypesZh = mapOf(
        "Farmhouse" to "农舍",
        "FarmHouse" to "农舍",
        "Greenhouse" to "温室",
        "Cellar" to "地窖",
        "Shed" to "大棚",
        "Big Shed" to "大屋",
        "Coop" to "鸡舍",
        "Big Coop" to "大鸡舍",
        "Deluxe Coop" to "高级鸡舍",
        "Barn" to "畜棚",
        "Big Barn" to "大畜棚",
        "Deluxe Barn" to "高级畜棚",
        "Slime Hutch" to "史莱姆屋",
        "Silo" to "筒仓",
        "Well" to "水井",
        "Mill" to "磨坊",
        "Stable" to "马厩",
        "Fish Pond" to "鱼塘",
        "Shipping Bin" to "出货箱",
        "Pet Bowl" to "宠物碗",
        "Junimo Hut" to "祝尼魔屋",
        "Earth Obelisk" to "土之尖塔",
        "Water Obelisk" to "水之尖塔",
        "Desert Obelisk" to "沙漠尖塔",
        "Island Obelisk" to "姜岛尖塔",
        "Gold Clock" to "黄金时钟",
        "Cabin" to "联机小屋",
        "Stone Cabin" to "石小屋",
        "Plank Cabin" to "木小屋",
        "Log Cabin" to "圆木小屋"
    )

    private val extraMachineNamesZh = mapOf(
        "Slime Egg-Press" to "史莱姆压蛋器",
        "Wood Chipper" to "碎木机",
        "Ostrich Incubator" to "鸵鸟孵化器",
        "Incubator" to "孵化器",
        "Coffee Maker" to "咖啡机"
    )

    private val locationNamesZh = mapOf(
        "Farm" to "农场室外",
        "Greenhouse" to "温室",
        "Cellar" to "农舍地窖",
        "FarmHouse" to "农舍",
        "Forest" to "煤矿森林",
        "Town" to "鹈鹕镇",
        "Mountain" to "山区",
        "BusStop" to "巴士站",
        "Backwoods" to "深山小径",
        "Beach" to "海滩",
        "Desert" to "沙漠",
        "Railroad" to "铁路",
        "Woods" to "秘密森林",
        "Mine" to "矿井入口",
        "IslandWest" to "姜岛西部农场",
        "IslandSouth" to "姜岛南部",
        "IslandNorth" to "姜岛北部"
    )

    private val recipeNamesZh = mapOf(
        // Crafting
        "Wood Fence" to "木围栏",
        "Stone Fence" to "石围栏",
        "Iron Fence" to "铁围栏",
        "Hardwood Fence" to "硬木围栏",
        "Gate" to "大门",
        "Chest" to "宝箱",
        "Big Chest" to "大箱子",
        "Stone Chest" to "石箱",
        "Torch" to "火把",
        "Campfire" to "篝火",
        "Scarecrow" to "稻草人",
        "Deluxe Scarecrow" to "豪华稻草人",
        "Bee House" to "蜂房",
        "Keg" to "小桶",
        "Cask" to "木桶",
        "Furnace" to "熔炉",
        "Heavy Furnace" to "重型熔炉",
        "Charcoal Kiln" to "煤炭窑",
        "Seed Maker" to "种子生产器",
        "Crystalarium" to "宝石复制机",
        "Mayonnaise Machine" to "蛋黄酱机",
        "Cheese Press" to "压酪机",
        "Loom" to "织布机",
        "Oil Maker" to "产油机",
        "Preserves Jar" to "罐头瓶",
        "Dehydrator" to "烘干机",
        "Fish Smoker" to "熏鱼机",
        "Bait Maker" to "鱼饵制造机",
        "Recycling Machine" to "回收机",
        "Worm Bin" to "虫饵盒",
        "Deluxe Worm Bin" to "高级虫饵盒",
        "Lightning Rod" to "避雷针",
        "Tapper" to "树液采集器",
        "Heavy Tapper" to "重型树液采集器",
        "Sprinkler" to "洒水器",
        "Quality Sprinkler" to "优质洒水器",
        "Iridium Sprinkler" to "铱制洒水器",
        "Crab Pot" to "蟹笼",
        "Bait" to "鱼饵",
        "Wild Bait" to "万能鱼饵",
        "Cherry Bomb" to "樱桃炸弹",
        "Bomb" to "炸弹",
        "Mega Bomb" to "超级炸弹",
        "Staircase" to "楼梯",
        "Field Snack" to "工作小食",
        "Life Elixir" to "生命药水",
        "Oil of Garlic" to "蒜油",
        "Basic Fertilizer" to "初级肥料",
        "Quality Fertilizer" to "高级肥料",
        "Deluxe Fertilizer" to "顶级肥料",
        "Speed-Gro" to "生长激素",
        "Deluxe Speed-Gro" to "高级生长激素",
        "Hyper Speed-Gro" to "顶级生长激素",
        "Basic Retaining Soil" to "初级保湿土壤",
        "Quality Retaining Soil" to "高级保湿土壤",
        "Deluxe Retaining Soil" to "顶级保湿土壤",
        "Wild Seeds (Sp)" to "春季种子",
        "Wild Seeds (Su)" to "夏季种子",
        "Wild Seeds (Fa)" to "秋季种子",
        "Wild Seeds (Wi)" to "冬季种子",
        "Ancient Seeds" to "上古种子",
        "Tea Sapling" to "茶苗",
        "Grass Starter" to "草籽",
        "Blue Grass Starter" to "蓝色草籽",
        "Mushroom Log" to "蘑菇树桩",
        "Warp Totem: Farm" to "传送图腾：农场",
        "Warp Totem: Mountains" to "传送图腾：山岭",
        "Warp Totem: Beach" to "传送图腾：海滩",
        "Warp Totem: Desert" to "传送图腾：沙漠",
        "Warp Totem: Island" to "传送图腾：姜岛",
        "Rain Totem" to "雨水图腾",
        "Treasure Totem" to "宝藏图腾",
        "Wood Path" to "木头小径",
        "Gravel Path" to "砾石小径",
        "Cobblestone Path" to "鹅卵石小径",
        "Stepping Stone Path" to "垫脚石小径",
        "Crystal Path" to "水晶小径",
        "Wood Floor" to "木地板",
        "Stone Floor" to "石地板",
        "Brick Floor" to "红砖地板",
        "Crystal Floor" to "水晶地板",
        "Weathered Floor" to "风化地板",
        "Straw Floor" to "稻草地板",
        "Rustic Plank Floor" to "乡村木板地板",
        "Stone Walkway Floor" to "石制走道地板",
        "Wood Sign" to "木牌",
        "Stone Sign" to "石牌",
        "Text Sign" to "文字标牌",
        "Mini-Jukebox" to "迷你点唱机",
        "Mini-Obelisk" to "迷你图腾尖塔",
        "Farm Computer" to "农场电脑",
        "Solar Panel" to "太阳能板",
        "Bone Mill" to "碎骨机",
        "Geode Crusher" to "晶球破开器",
        "Hopper" to "加料器",
        "Cookout Kit" to "野炊工具",
        "Tent Kit" to "帐篷工具",
        "Mystic Tree Seed" to "神秘树种",
        "Anvil" to "铁砧",
        "Mini-Forge" to "迷你锻造台",
        "Statue Of Blessings" to "祝福雕像",
        "Statue Of The Dwarf King" to "矮人王雕像",
        // Cooking
        "Fried Egg" to "煎鸡蛋",
        "Omelet" to "煎蛋卷",
        "Salad" to "沙拉",
        "Cheese Cauli." to "乳酪花椰菜",
        "Cheese Cauliflower" to "乳酪花椰菜",
        "Baked Fish" to "烤鱼",
        "Parsnip Soup" to "防风草汤",
        "Vegetable Medley" to "蔬菜杂烩",
        "Complete Breakfast" to "完美早餐",
        "Fried Calamari" to "炸鱿鱼",
        "Strange Bun" to "奇怪的小面包",
        "Lucky Lunch" to "幸运午餐",
        "Fried Mushroom" to "炒蘑菇",
        "Pizza" to "披萨",
        "Bean Hotpot" to "豆类火锅",
        "Glazed Yams" to "琉璃山药",
        "Carp Surprise" to "惊喜鲤鱼",
        "Hashbrowns" to "薯饼",
        "Pancakes" to "薄煎饼",
        "Salmon Dinner" to "鲑鱼晚餐",
        "Fish Taco" to "鱼肉卷",
        "Crispy Bass" to "香酥鲈鱼",
        "Pepper Poppers" to "爆炒青椒",
        "Bread" to "面包",
        "Tom Kha Soup" to "椰汁汤",
        "Trout Soup" to "鳟鱼汤",
        "Chocolate Cake" to "巧克力蛋糕",
        "Pink Cake" to "粉红蛋糕",
        "Rhubarb Pie" to "大黄派",
        "Cookie" to "饼干",
        "Spaghetti" to "意大利面",
        "Fried Eel" to "炒鳗鱼",
        "Spicy Eel" to "香辣鳗鱼",
        "Sashimi" to "生鱼片",
        "Maki Roll" to "生鱼寿司",
        "Tortilla" to "墨西哥薄饼",
        "Red Plate" to "红之盛宴",
        "Eggplant Parm." to "帕尔玛茄子",
        "Eggplant Parmesan" to "帕尔玛茄子",
        "Rice Pudding" to "大米布丁",
        "Ice Cream" to "冰淇淋",
        "Blueberry Tart" to "蓝莓千层酥",
        "Autumn's Bounty" to "秋日恩赐",
        "Pumpkin Soup" to "南瓜汤",
        "Super Meal" to "巨无霸餐",
        "Cran. Sauce" to "蔓越莓酱",
        "Cranberry Sauce" to "蔓越莓酱",
        "Stuffing" to "塞料面包",
        "Farmer's Lunch" to "农夫午餐",
        "Survival Burger" to "救生汉堡",
        "Dish o' The Sea" to "海之菜肴",
        "Dish O' The Sea" to "海之菜肴",
        "Miner's Treat" to "矿工特供",
        "Roots Platter" to "块茎拼盘",
        "Triple Shot Espresso" to "三倍浓缩咖啡",
        "Seafoam Pudding" to "海泡布丁",
        "Algae Soup" to "海藻汤",
        "Pale Broth" to "清汤",
        "Plum Pudding" to "葡萄干布丁",
        "Artichoke Dip" to "水煮洋蓟",
        "Stir Fry" to "蔬菜什锦盖饭",
        "Roasted Hazelnuts" to "烤榛子",
        "Pumpkin Pie" to "南瓜派",
        "Radish Salad" to "萝卜沙拉",
        "Fruit Salad" to "水果沙拉",
        "Blackberry Cobbler" to "黑莓脆皮饼",
        "Cranberry Candy" to "蔓越莓糖果",
        "Bruschetta" to "意式烤面包",
        "Coleslaw" to "卷心菜沙拉",
        "Fiddlehead Risotto" to "意式蕨菜炖饭",
        "Poppyseed Muffin" to "虞美人籽松饼",
        "Chowder" to "海鲜杂烩汤",
        "Fish Stew" to "烩鱼汤",
        "Escargot" to "法式田螺",
        "Lobster Bisque" to "龙虾浓汤",
        "Maple Bar" to "枫糖棒",
        "Crab Cakes" to "蟹黄糕",
        "Shrimp Cocktail" to "虾鸡尾酒",
        "Ginger Ale" to "姜汁汽水",
        "Banana Pudding" to "香蕉布丁",
        "Mango Sticky Rice" to "芒果糯米饭",
        "Poi" to "夏威夷芋泥",
        "Tropical Curry" to "热带咖喱",
        "Squid Ink Ravioli" to "墨汁意大利饺",
        "Moss Soup" to "苔藓汤"
    )

    fun roomName(roomKey: String, isChinese: Boolean = isChineseLocale()): String =
        if (isChinese) roomNamesZh[roomKey] ?: roomKey else roomKey

    fun roomReward(roomKey: String, isChinese: Boolean = isChineseLocale()): String? =
        roomRewards[roomKey]?.let { (en, zh) -> if (isChinese) zh else en }

    fun jojaProjectName(flag: String, isChinese: Boolean = isChineseLocale()): String =
        jojaProjects[flag]?.let { (en, zh) -> if (isChinese) zh else en } ?: flag

    fun allJojaProjectFlags(): List<String> = listOf(
        "jojaPantry",
        "jojaCraftsRoom",
        "jojaFishTank",
        "jojaBoilerRoom",
        "jojaVault",
        "ccMovieTheaterJoja"
    )

    fun bundleName(rawName: String, isChinese: Boolean = isChineseLocale()): String {
        if (!isChinese) return rawName
        return bundleNamesZh[rawName]
            ?: bundleNamesZh[rawName.removeSuffix(" Bundle").trim()]
            ?: rawName
    }

    fun itemName(itemId: String, isChinese: Boolean = isChineseLocale()): String {
        val clean = itemId.removePrefix("(O)").removePrefix("(BC)").trim()
        itemById[clean]?.let { (en, zh) -> return if (isChinese) zh else en }
        StardewMuseumCatalog.byId[clean]?.let { return it.localizedName(isChinese) }
        return if (clean.all { it.isDigit() }) "#$clean" else clean
    }

    fun npcName(rawName: String, isChinese: Boolean = isChineseLocale()): String =
        if (isChinese) npcNamesZh[rawName] ?: rawName else rawName

    fun relationshipStatus(rawStatus: String, isChinese: Boolean = isChineseLocale()): String =
        if (isChinese) relationshipStatusZh[rawStatus] ?: rawStatus else rawStatus

    fun animalType(rawType: String, isChinese: Boolean = isChineseLocale()): String =
        if (isChinese) animalTypesZh[rawType] ?: rawType else rawType

    fun buildingType(rawBuilding: String, isChinese: Boolean = isChineseLocale()): String = if (isChinese) {
        buildingTypesZh[rawBuilding]
            ?: buildingTypesZh.entries.firstOrNull { it.key.equals(rawBuilding, ignoreCase = true) }?.value
            ?: rawBuilding
    } else {
        rawBuilding
    }

    fun machineName(rawName: String, isChinese: Boolean = isChineseLocale()): String {
        if (!isChinese) return rawName
        return extraMachineNamesZh[rawName]
            ?: recipeNamesZh[rawName]
            ?: StardewRecipeCatalog.localizedName(rawName, true)
            ?: rawName
    }

    fun locationDisplayName(rawName: String, kind: LocationKind, isChinese: Boolean = isChineseLocale()): String {
        if (!isChinese) return rawName.ifBlank { kind.nameEn }
        return buildingTypesZh[rawName]
            ?: locationNamesZh[rawName]
            ?: locationNamesZh.entries.firstOrNull { it.key.equals(rawName, ignoreCase = true) }?.value
            ?: kind.nameZh.takeIf { kind != LocationKind.OTHER }
            ?: rawName
    }

    fun buildingShortLabel(
        buildingType: String,
        duplicateIndex: Int? = null,
        isChinese: Boolean = isChineseLocale()
    ): String {
        val base = buildingType(buildingType, isChinese)
        return if (duplicateIndex != null) "$base#$duplicateIndex" else base
    }

    /**
     * Converts Stardew in-game remaining minutes (1 full day = 1600m overnight / 1440m clock;
     * Stardew machines count 1600m per day across sleep, so 1600m ≈ 1 game day).
     */
    fun formatInGameMinutes(minutes: Int, isChinese: Boolean = isChineseLocale()): String {
        if (minutes <= 0) return if (isChinese) "即将就绪" else "Ready soon"
        val days = minutes / 1600
        val remHours = ((minutes % 1600) + 30) / 60
        return if (isChinese) {
            when {
                days > 0 && remHours > 0 -> "约 ${days}天${remHours}小时 (${minutes}m)"
                days > 0 -> "约 ${days}天 (${minutes}m)"
                remHours > 0 -> "约 ${remHours}小时 (${minutes}m)"
                else -> "游戏内 ${minutes}m"
            }
        } else {
            when {
                days > 0 && remHours > 0 -> "~${days}d ${remHours}h (${minutes}m)"
                days > 0 -> "~${days}d (${minutes}m)"
                remHours > 0 -> "~${remHours}h (${minutes}m)"
                else -> "${minutes}m in-game"
            }
        }
    }

    fun recipeName(rawName: String, isChinese: Boolean = isChineseLocale()): String =
        StardewRecipeCatalog.localizedName(rawName, isChinese)
            ?: if (isChinese) recipeNamesZh[rawName] ?: rawName else rawName
}
