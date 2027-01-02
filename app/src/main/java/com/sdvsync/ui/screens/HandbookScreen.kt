package com.sdvsync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sdvsync.saves.CropFertilizer
import com.sdvsync.saves.CropProfitCalculator
import com.sdvsync.saves.FishCatalogEntry
import com.sdvsync.saves.FishWeather
import com.sdvsync.saves.NpcCatalogEntry
import com.sdvsync.saves.PerfectionReport
import com.sdvsync.saves.SaveFileData
import com.sdvsync.saves.ShippingCatalogEntry
import com.sdvsync.saves.StardewFishCatalog
import com.sdvsync.saves.StardewNpcCatalog
import com.sdvsync.saves.StardewShippingCatalog
import com.sdvsync.ui.audio.StardewSfx
import com.sdvsync.ui.audio.StardewSoundManager
import com.sdvsync.ui.components.OfficialItemSprite
import com.sdvsync.ui.components.OfficialNpcPortrait
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.RefreshData
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewChip
import com.sdvsync.ui.components.StardewLoadingPlaque
import com.sdvsync.ui.components.StardewProgressBar
import com.sdvsync.ui.components.StardewSwitch
import com.sdvsync.ui.components.StardewTextField
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.pixelBorderThin
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.viewmodels.HandbookViewModel
import java.text.NumberFormat
import java.util.Locale
import org.koin.androidx.compose.koinViewModel

private enum class HandbookMainTab { COLLECTIONS, LEDGER }
private enum class CollectionSubTab { FISH, SHIPPING, NPCS }
private enum class LedgerSubTab { PERFECTION, CROPS }
private enum class CollectionFilter { ALL, MISSING, COLLECTED }

@Composable
fun HandbookScreen(viewModel: HandbookViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"

    var mainTab by remember { mutableStateOf(HandbookMainTab.COLLECTIONS) }
    var collectionSub by remember { mutableStateOf(CollectionSubTab.FISH) }
    var ledgerSub by remember { mutableStateOf(LedgerSubTab.PERFECTION) }

    LaunchedEffect(Unit) {
        viewModel.loadIfNeeded()
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = if (isZh) "农场手册" else "Farm Handbook",
                actions = {
                    PixelIconButton(
                        pixelData = RefreshData,
                        onClick = { viewModel.reload() },
                        contentDescription = if (isZh) "刷新" else "Refresh"
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Top 2-space switcher: 收藏手册 vs 农场账本
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HandbookTabPill(
                    label = if (isZh) "收藏手册" else "Collections",
                    selected = mainTab == HandbookMainTab.COLLECTIONS,
                    onClick = { mainTab = HandbookMainTab.COLLECTIONS },
                    modifier = Modifier.weight(1f)
                )
                HandbookTabPill(
                    label = if (isZh) "农场账本" else "Farm Ledger",
                    selected = mainTab == HandbookMainTab.LEDGER,
                    onClick = { mainTab = HandbookMainTab.LEDGER },
                    modifier = Modifier.weight(1f)
                )
            }

            // Active save binding strip (authentic wooden chips)
            if (state.availableSaves.isNotEmpty()) {
                val activeSave = state.availableSaves.find { it.folderName == state.selectedFolderName }
                if (activeSave != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.availableSaves.forEach { option ->
                            val isSelected = option.folderName == state.selectedFolderName
                            StardewChip(
                                selected = isSelected,
                                onClick = { viewModel.selectSave(option.folderName) },
                                label = "${option.metadata.farmerName} · Y${option.metadata.year}"
                            )
                        }
                    }
                }
            }

            if (state.isLoading && state.saveData == null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    StardewLoadingPlaque(modifier = Modifier.align(Alignment.Center))
                }
            } else {
                when (mainTab) {
                    HandbookMainTab.COLLECTIONS -> {
                        // Sub-tabs: 鱼类 / 出货 / 村民礼物
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StardewChip(
                                selected = collectionSub == CollectionSubTab.FISH,
                                onClick = { collectionSub = CollectionSubTab.FISH },
                                label = if (isZh) "鱼类图鉴" else "Fish",
                                modifier = Modifier.weight(1f)
                            )
                            StardewChip(
                                selected = collectionSub == CollectionSubTab.SHIPPING,
                                onClick = { collectionSub = CollectionSubTab.SHIPPING },
                                label = if (isZh) "出货图鉴" else "Shipped",
                                modifier = Modifier.weight(1f)
                            )
                            StardewChip(
                                selected = collectionSub == CollectionSubTab.NPCS,
                                onClick = { collectionSub = CollectionSubTab.NPCS },
                                label = if (isZh) "村民与礼物" else "Villagers",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        when (collectionSub) {
                            CollectionSubTab.FISH -> FishCollectionSection(
                                saveData = state.saveData,
                                isZh = isZh
                            )
                            CollectionSubTab.SHIPPING -> ShippingCollectionSection(
                                saveData = state.saveData,
                                isZh = isZh
                            )
                            CollectionSubTab.NPCS -> NpcGiftsSection(
                                saveData = state.saveData,
                                isZh = isZh
                            )
                        }
                    }

                    HandbookMainTab.LEDGER -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StardewChip(
                                selected = ledgerSub == LedgerSubTab.PERFECTION,
                                onClick = { ledgerSub = LedgerSubTab.PERFECTION },
                                label = if (isZh) "100% 完美度" else "Perfection",
                                modifier = Modifier.weight(1f)
                            )
                            StardewChip(
                                selected = ledgerSub == LedgerSubTab.CROPS,
                                onClick = { ledgerSub = LedgerSubTab.CROPS },
                                label = if (isZh) "作物收益计算" else "Crop Profit",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        when (ledgerSub) {
                            LedgerSubTab.PERFECTION -> PerfectionLedgerSection(
                                report = state.perfectionReport,
                                isZh = isZh
                            )
                            LedgerSubTab.CROPS -> CropProfitSection(
                                saveData = state.saveData,
                                isZh = isZh
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandbookTabPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val extras = SdvSyncThemeExtras.colors
    val bg = if (selected) {
        if (extras.isDark) Color(0xFF4F341D) else Color(0xFFFFE59E)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .pixelBorderThin()
            .padding(4.dp)
            .background(bg)
            .clickable {
                StardewSoundManager.play(StardewSfx.TAB)
                onClick()
            }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor
        )
    }
}

@Composable
private fun FishCollectionSection(saveData: SaveFileData?, isZh: Boolean) {
    val caughtMap = saveData?.fishCaught.orEmpty()
    var filter by remember { mutableStateOf(CollectionFilter.ALL) }
    var seasonFilter by remember { mutableStateOf(-1) } // -1 = All
    var selectedFish by remember { mutableStateOf<FishCatalogEntry?>(StardewFishCatalog.ALL.first()) }

    val filtered = remember(caughtMap, filter, seasonFilter) {
        StardewFishCatalog.ALL.filter { fish ->
            val caught = fish.itemId in caughtMap
            val passStatus = when (filter) {
                CollectionFilter.ALL -> true
                CollectionFilter.MISSING -> !caught
                CollectionFilter.COLLECTED -> caught
            }
            val passSeason = seasonFilter == -1 || seasonFilter in fish.seasons
            passStatus && passSeason
        }
    }
    val caughtCount = remember(caughtMap) { StardewFishCatalog.ALL.count { it.itemId in caughtMap } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isZh) {
                                "已捕获 $caughtCount / ${StardewFishCatalog.ALL.size}"
                            } else {
                                "Caught $caughtCount / ${StardewFishCatalog.ALL.size}"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CollectionFilterChip(if (isZh) "全部" else "All", filter == CollectionFilter.ALL) {
                                filter = CollectionFilter.ALL
                            }
                            CollectionFilterChip(if (isZh) "缺失" else "Missing", filter == CollectionFilter.MISSING) {
                                filter = CollectionFilter.MISSING
                            }
                            CollectionFilterChip(if (isZh) "已收" else "Done", filter == CollectionFilter.COLLECTED) {
                                filter = CollectionFilter.COLLECTED
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val labels = if (isZh) {
                            listOf("四季", "春", "夏", "秋", "冬")
                        } else {
                            listOf("All", "Spring", "Summer", "Fall", "Winter")
                        }
                        labels.forEachIndexed { idx, label ->
                            val targetSeason = idx - 1
                            CollectionFilterChip(label, seasonFilter == targetSeason) {
                                seasonFilter = targetSeason
                            }
                        }
                    }
                }
            }
        }

        selectedFish?.let { fish ->
            item {
                val caughtTimes = caughtMap[fish.itemId] ?: 0
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OfficialItemSprite(itemId = fish.itemId, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isZh) "${fish.nameZh} (${fish.nameEn})" else fish.nameEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val seasonText = fish.seasons.sorted().joinToString(" / ") { seasonLabel(it, isZh) }
                            val weatherText = when (fish.weather) {
                                FishWeather.ANY -> if (isZh) "任意天气" else "Any weather"
                                FishWeather.SUN -> if (isZh) "晴天" else "Sunny"
                                FishWeather.RAIN -> if (isZh) "雨天" else "Rainy"
                            }
                            Text(
                                text = "$seasonText · $weatherText · ${fish.timeRange}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = (if (isZh) "地点：${fish.locationZh}" else "Location: ${fish.locationEn}") +
                                    if (caughtTimes > 0) {
                                        if (isZh) " · 已钓 $caughtTimes 条" else " · Caught $caughtTimes"
                                    } else {
                                        if (isZh) " · 未捕获" else " · Not caught"
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (caughtTimes >
                                    0
                                ) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                }
                            )
                        }
                    }
                }
            }
        }

        // Authentic 5-column Stardew Collections grid
        val rows = filtered.chunked(5)
        items(rows) { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { fish ->
                    val collected = fish.itemId in caughtMap
                    val isSelected = selectedFish?.itemId == fish.itemId
                    CollectionSlotCell(
                        itemId = fish.itemId,
                        collected = collected,
                        selected = isSelected,
                        onClick = { selectedFish = fish },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(5 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ShippingCollectionSection(saveData: SaveFileData?, isZh: Boolean) {
    val shippedMap = saveData?.basicShipped.orEmpty()
    var filter by remember { mutableStateOf(CollectionFilter.ALL) }
    var selectedItem by remember { mutableStateOf<ShippingCatalogEntry?>(StardewShippingCatalog.ALL.first()) }

    val filtered = remember(shippedMap, filter) {
        StardewShippingCatalog.ALL.filter { item ->
            val shipped = item.itemId in shippedMap
            when (filter) {
                CollectionFilter.ALL -> true
                CollectionFilter.MISSING -> !shipped
                CollectionFilter.COLLECTED -> shipped
            }
        }
    }
    val shippedCount = remember(shippedMap) { StardewShippingCatalog.ALL.count { it.itemId in shippedMap } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) {
                            "已出货 $shippedCount / ${StardewShippingCatalog.ALL.size}"
                        } else {
                            "Shipped $shippedCount / ${StardewShippingCatalog.ALL.size}"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CollectionFilterChip(if (isZh) "全部" else "All", filter == CollectionFilter.ALL) {
                            filter = CollectionFilter.ALL
                        }
                        CollectionFilterChip(if (isZh) "缺失" else "Missing", filter == CollectionFilter.MISSING) {
                            filter = CollectionFilter.MISSING
                        }
                        CollectionFilterChip(if (isZh) "已收" else "Done", filter == CollectionFilter.COLLECTED) {
                            filter = CollectionFilter.COLLECTED
                        }
                    }
                }
            }
        }

        selectedItem?.let { item ->
            item {
                val count = shippedMap[item.itemId] ?: 0
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OfficialItemSprite(itemId = item.itemId, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isZh) "${item.nameZh} (${item.nameEn})" else item.nameEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (count > 0) {
                                    if (isZh) "已出货 $count 个" else "Shipped: $count"
                                } else {
                                    if (isZh) "尚未出货" else "Not yet shipped"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (count >
                                    0
                                ) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                }
                            )
                        }
                    }
                }
            }
        }

        val rows = filtered.chunked(5)
        items(rows) { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { entry ->
                    val collected = entry.itemId in shippedMap
                    val isSelected = selectedItem?.itemId == entry.itemId
                    CollectionSlotCell(
                        itemId = entry.itemId,
                        collected = collected,
                        selected = isSelected,
                        onClick = { selectedItem = entry },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(5 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CollectionSlotCell(
    itemId: String,
    collected: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = SdvSyncThemeExtras.colors
    val bgColor = when {
        selected && collected -> if (extras.isDark) Color(0xFF4F3822) else Color(0xFFFFECB3)
        collected -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> if (extras.isDark) Color(0xCC261B15) else Color(0xFFDDC088)
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .drawBehind {
                val px = 2.dp.toPx()
                val w = size.width
                val h = size.height
                val outer = if (selected) extras.pixelBorderDark else extras.pixelBorderShadow
                val topBevel = if (selected) Color(0xFFFFDC5E) else extras.pixelBorderPlank
                val bottomBevel = if (selected) extras.pixelBorderMidPlank else extras.pixelBorderHighlight

                drawRect(bgColor, Offset(px, px), Size(w - 2 * px, h - 2 * px))
                drawRect(outer, Offset(px, 0f), Size(w - 2 * px, px))
                drawRect(outer, Offset(px, h - px), Size(w - 2 * px, px))
                drawRect(outer, Offset(0f, px), Size(px, h - 2 * px))
                drawRect(outer, Offset(w - px, px), Size(px, h - 2 * px))
                drawRect(topBevel, Offset(px, px), Size(w - 2 * px, px))
                drawRect(topBevel, Offset(px, px), Size(px, h - 2 * px))
                drawRect(bottomBevel, Offset(px, h - 2 * px), Size(w - 2 * px, px))
                drawRect(bottomBevel, Offset(w - 2 * px, px), Size(px, h - 2 * px))
            }
            .clickable {
                StardewSoundManager.play(StardewSfx.SLOT)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        OfficialItemSprite(
            itemId = itemId,
            size = 34.dp,
            silhouette = !collected
        )
        if (collected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(7.dp)
                    .background(Color(0xFF3E8E2E))
            )
        }
    }
}

@Composable
private fun NpcGiftsSection(saveData: SaveFileData?, isZh: Boolean) {
    var query by remember { mutableStateOf("") }
    var seasonFilter by remember { mutableStateOf(-1) }
    val relMap = remember(saveData) {
        saveData?.relationships?.associateBy { it.npcName.lowercase() }.orEmpty()
    }

    val filtered = remember(query, seasonFilter) {
        StardewNpcCatalog.ALL.filter { npc ->
            val passSeason = seasonFilter == -1 || npc.birthdaySeason == seasonFilter
            val passQuery = query.isBlank() ||
                npc.nameZh.contains(query, ignoreCase = true) ||
                npc.npcId.contains(query, ignoreCase = true)
            passSeason && passQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StardewTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = if (isZh) "搜索村民名称…" else "Search villagers…",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val labels = if (isZh) {
                        listOf("全部", "春季生日", "夏季生日", "秋季生日", "冬季生日")
                    } else {
                        listOf("All", "Spring", "Summer", "Fall", "Winter")
                    }
                    labels.forEachIndexed { idx, label ->
                        CollectionFilterChip(label, seasonFilter == idx - 1) { seasonFilter = idx - 1 }
                    }
                }
            }
        }

        items(filtered, key = { it.npcId }) { npc ->
            val rel = relMap[npc.npcId.lowercase()]
            NpcGiftCard(npc = npc, hearts = rel?.hearts, isZh = isZh)
        }
    }
}

@Composable
private fun NpcGiftCard(npc: NpcCatalogEntry, hearts: Int?, isZh: Boolean) {
    StardewCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OfficialNpcPortrait(npcName = npc.npcId, size = 54.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "${npc.nameZh} (${npc.npcId})" else npc.npcId,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${seasonLabel(npc.birthdaySeason, isZh)} ${npc.birthdayDay}${if (isZh) "日" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (hearts != null) {
                    val maxHearts = if (npc.marriageable) 8 else 10
                    Text(
                        text = "♥ $hearts / $maxHearts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "最爱：" else "Loves:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    npc.lovedGiftIds.take(6).forEach { giftId ->
                        OfficialItemSprite(itemId = giftId, size = 24.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PerfectionLedgerSection(report: PerfectionReport?, isZh: Boolean) {
    if (report == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isZh) {
                        "暂未检测到本地存档，同步或授权存储后即可自动核算 100% 完美度账本。"
                    } else {
                        "No local save detected yet. Pull a save or grant storage access to track 100% Perfection."
                    },
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isZh) "齐先生核桃房 · 完美度总账" else "Qi's Walnut Room Perfection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isZh) {
                                    "按星露谷 1.6 官方 11 项权重实时核算"
                                } else {
                                    "Official Stardew 1.6 Perfection Tracker"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${report.totalPercent}%",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    StardewProgressBar(
                        progress = (report.exactPercent / 100.0).toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        items(report.categories, key = { it.key }) { cat ->
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OfficialItemSprite(itemId = cat.iconItemId, size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isZh) cat.titleZh else cat.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${cat.current} / ${cat.target} (${cat.weightPercent}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (cat.isComplete) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        StardewProgressBar(
                            progress = cat.ratio,
                            modifier = Modifier.fillMaxWidth(),
                            height = 12.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CropProfitSection(saveData: SaveFileData?, isZh: Boolean) {
    val defaultSeason = (saveData?.season ?: 0).coerceIn(0, 2)
    val defaultRemaining = if (saveData != null && saveData.season in 0..2) {
        (29 - saveData.dayOfMonth).coerceIn(1, 28)
    } else {
        28
    }

    var selectedSeason by remember(saveData) { mutableStateOf(defaultSeason) }
    var remainingDays by remember(saveData) { mutableStateOf(defaultRemaining) }
    var fertilizer by remember { mutableStateOf(CropFertilizer.NONE) }
    var tillerBonus by remember { mutableStateOf(false) }

    val results = remember(selectedSeason, remainingDays, fertilizer, tillerBonus) {
        CropProfitCalculator.calculateForSeason(
            season = selectedSeason,
            remainingDays = remainingDays,
            fertilizer = fertilizer,
            tillerBonus = tillerBonus
        )
    }
    val numFmt = remember { NumberFormat.getIntegerInstance() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isZh) "种植条件设置" else "Planting Parameters",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    // Season picker
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val sLabels = if (isZh) {
                            listOf("春季", "夏季", "秋季", "温室")
                        } else {
                            listOf("Spring", "Summer", "Fall", "Greenhouse")
                        }
                        sLabels.forEachIndexed { idx, label ->
                            CollectionFilterChip(label, selectedSeason == idx) { selectedSeason = idx }
                        }
                    }
                    // Remaining days slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isZh) "本季剩余天数：$remainingDays 天" else "Days remaining: $remainingDays",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(28, 21, 14, 7).forEach { preset ->
                                CollectionFilterChip("${preset}d", remainingDays == preset) { remainingDays = preset }
                            }
                        }
                    }
                    com.sdvsync.ui.components.StardewSlider(
                        value = remainingDays.toFloat(),
                        onValueChange = { remainingDays = it.toInt().coerceIn(1, 28) },
                        valueRange = 1f..28f
                    )
                    // Fertilizer selector
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CropFertilizer.entries.forEach { fert ->
                            CollectionFilterChip(
                                label = if (isZh) fert.nameZh else fert.nameEn,
                                selected = fertilizer == fert
                            ) { fertilizer = fert }
                        }
                    }
                    // Tiller +10%
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isZh) "耕种者职业加成（作物售价 +10%）" else "Tiller Profession (+10% sell price)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        StardewSwitch(checked = tillerBonus, onCheckedChange = { tillerBonus = it })
                    }
                }
            }
        }

        items(results, key = { it.crop.cropId }) { res ->
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OfficialItemSprite(itemId = res.crop.cropId, size = 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isZh) res.crop.nameZh else res.crop.nameEn,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isZh) {
                                "可收 ${res.harvests} 次 · 种子 ${numFmt.format(
                                    res.totalSeedCost
                                )}g · 净赚 ${numFmt.format(res.netProfit)}g"
                            } else {
                                "${res.harvests} harvests · Cost ${numFmt.format(
                                    res.totalSeedCost
                                )}g · Net ${numFmt.format(res.netProfit)}g"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.1fg/%s", res.goldPerDay, if (isZh) "天" else "d"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (res.goldPerDay >=
                            0
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    StardewChip(
        selected = selected,
        onClick = onClick,
        label = label
    )
}

private fun seasonLabel(season: Int, isZh: Boolean): String = when (season) {
    0 -> if (isZh) "春" else "Spring"
    1 -> if (isZh) "夏" else "Summer"
    2 -> if (isZh) "秋" else "Fall"
    3 -> if (isZh) "冬" else "Winter"
    else -> "?"
}
