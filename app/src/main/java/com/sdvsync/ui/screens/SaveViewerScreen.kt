package com.sdvsync.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sdvsync.R
import com.sdvsync.saves.AnimalEntry
import com.sdvsync.saves.BundleEntry
import com.sdvsync.saves.BundleItemEntry
import com.sdvsync.saves.BundleProgress
import com.sdvsync.saves.BundleRoomProgress
import com.sdvsync.saves.CraftingRecipeEntry
import com.sdvsync.saves.MuseumCategory
import com.sdvsync.saves.RelationshipEntry
import com.sdvsync.saves.SaveFileData
import com.sdvsync.saves.StardewDictionary
import com.sdvsync.saves.StardewMuseumCatalog
import com.sdvsync.ui.animation.StaggeredAnimatedItem
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.OfficialAnimalSprite
import com.sdvsync.ui.components.OfficialClockIcon
import com.sdvsync.ui.components.OfficialFarmerSprite
import com.sdvsync.ui.components.OfficialGoldCoinIcon
import com.sdvsync.ui.components.OfficialItemSprite
import com.sdvsync.ui.components.OfficialNpcPortrait
import com.sdvsync.ui.components.OfficialRecipeSprite
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.PixelProgressBar
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewChip
import com.sdvsync.ui.components.StardewLoadingPlaque
import com.sdvsync.ui.components.StardewSectionPlaque
import com.sdvsync.ui.components.StardewTextField
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.pixelBorderThin
import com.sdvsync.ui.components.seasonName
import com.sdvsync.ui.theme.ForestGreen
import com.sdvsync.ui.theme.GoldAmber
import com.sdvsync.ui.theme.SdvSyncThemeExtras
import com.sdvsync.ui.viewmodels.SaveViewerTab
import com.sdvsync.ui.viewmodels.SaveViewerViewModel
import org.koin.androidx.compose.koinViewModel

private val SKILL_XP_THRESHOLDS = intArrayOf(
    0,
    100,
    380,
    770,
    1300,
    2150,
    3300,
    4800,
    6900,
    10000,
    15000
)

private enum class BundleFilter { ALL, MISSING, COMPLETED }
private enum class MuseumStatusFilter { ALL, MISSING, DONATED }
private enum class MuseumCategoryFilter { ALL, ARTIFACT, MINERAL }
private enum class RelationshipFilter { ALL, MARRIAGEABLE, MAX_HEARTS }
private enum class RecipeMode { CRAFTING, COOKING }
private enum class RecipeFilter { ALL, UNCRAFTED, CRAFTED }

@Composable
fun SaveViewerScreen(saveFolderName: String, onBack: () -> Unit, viewModel: SaveViewerViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    val isChinese = remember(locale) { StardewDictionary.isChineseLocale(locale) }

    LaunchedEffect(saveFolderName) {
        viewModel.loadSave(saveFolderName)
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            StardewTopAppBar(
                title = state.data?.farmer?.name?.ifBlank { null }
                    ?: stringResource(R.string.save_viewer_title),
                navigationIcon = {
                    PixelIconButton(
                        pixelData = ArrowLeftData,
                        onClick = onBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    StardewLoadingPlaque()
                }
            }

            state.error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            state.error!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            state.data != null -> {
                val data = state.data!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    StardewViewerTabStrip(
                        selectedTab = state.selectedTab,
                        onSelectTab = { viewModel.selectTab(it) }
                    )

                    when (state.selectedTab) {
                        SaveViewerTab.FARMER -> FarmerTab(data, isChinese)
                        SaveViewerTab.BUNDLES -> BundlesTab(data.bundles, isChinese)
                        SaveViewerTab.MUSEUM -> MuseumTab(data.museumDonated, data.museumDonatedIds, isChinese)
                        SaveViewerTab.RELATIONSHIPS -> RelationshipsTab(data.relationships, isChinese)
                        SaveViewerTab.ANIMALS -> AnimalsTab(data.animals, isChinese)
                        SaveViewerTab.CRAFTING -> CraftingTab(data.craftingRecipes, data.cookingRecipes, isChinese)
                    }
                }
            }
        }
    }
}

@Composable
private fun StardewViewerTabStrip(selectedTab: SaveViewerTab, onSelectTab: (SaveViewerTab) -> Unit) {
    val colors = SdvSyncThemeExtras.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SaveViewerTab.entries.forEach { tab ->
                StardewChip(
                    selected = selectedTab == tab,
                    onClick = { onSelectTab(tab) },
                    label = tabTitle(tab)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(colors.pixelBorderPlank)
        )
    }
}

@Composable
private fun tabTitle(tab: SaveViewerTab): String = when (tab) {
    SaveViewerTab.FARMER -> stringResource(R.string.save_viewer_tab_farmer)
    SaveViewerTab.RELATIONSHIPS -> stringResource(R.string.save_viewer_tab_relationships)
    SaveViewerTab.ANIMALS -> stringResource(R.string.save_viewer_tab_animals)
    SaveViewerTab.BUNDLES -> stringResource(R.string.save_viewer_tab_bundles)
    SaveViewerTab.MUSEUM -> stringResource(R.string.save_viewer_tab_museum)
    SaveViewerTab.CRAFTING -> stringResource(R.string.save_viewer_tab_crafting)
}

// ============================================================================
// 1. FARMER TAB (with 92dp Pixel Farmer Portrait + Skills XP + Milestones)
// ============================================================================
@Composable
private fun FarmerTab(data: SaveFileData, isChinese: Boolean) {
    val farmer = data.farmer
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .pixelBorderThin()
                            .padding(4.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        OfficialFarmerSprite(
                            appearance = farmer.appearance,
                            width = 56.dp,
                            height = 84.dp
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            farmer.name.ifBlank { "—" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (farmer.farmName.isNotEmpty()) {
                            Text(
                                stringResource(R.string.save_farm_name, farmer.farmName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            stringResource(
                                R.string.save_display_date,
                                seasonName(data.season),
                                data.dayOfMonth,
                                data.year
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (farmer.millisecondsPlayed > 0) {
                            val hours = farmer.millisecondsPlayed / 3_600_000
                            val mins = (farmer.millisecondsPlayed % 3_600_000) / 60_000
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OfficialClockIcon(size = 14.dp)
                                Text(
                                    stringResource(R.string.save_play_time, hours, mins),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (farmer.spouse.isNotEmpty()) {
                            Text(
                                stringResource(
                                    R.string.save_viewer_spouse,
                                    StardewDictionary.npcName(farmer.spouse, isChinese)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC2364A)
                            )
                        }
                        if (farmer.favoriteThing.isNotEmpty()) {
                            Text(
                                stringResource(R.string.save_viewer_favorite_thing, farmer.favoriteThing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.save_viewer_money),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OfficialGoldCoinIcon(size = 20.dp)
                        Text(
                            "%,dg".format(farmer.money),
                            style = MaterialTheme.typography.headlineSmall,
                            color = GoldAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.save_viewer_total_earned, "%,d".format(farmer.totalMoneyEarned)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.save_viewer_milestones),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatBadgeCell(
                            label = stringResource(R.string.save_viewer_stardrops),
                            value = "${farmer.stardropsFound} / 7",
                            modifier = Modifier.weight(1f)
                        )
                        StatBadgeCell(
                            label = stringResource(R.string.save_viewer_mine_level),
                            value = "Lv.${farmer.deepestMineLevel}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatBadgeCell(
                            label = stringResource(R.string.save_viewer_walnuts),
                            value = "${data.goldenWalnuts} / 130",
                            modifier = Modifier.weight(1f)
                        )
                        StatBadgeCell(
                            label = stringResource(R.string.save_viewer_energy_health),
                            value = "${farmer.maxStamina} / ${farmer.maxHealth}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.save_viewer_skills),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    SkillRow(
                        stringResource(R.string.save_viewer_skill_farming),
                        farmer.farmingLevel,
                        farmer.farmingExperience
                    )
                    SkillRow(
                        stringResource(R.string.save_viewer_skill_mining),
                        farmer.miningLevel,
                        farmer.miningExperience
                    )
                    SkillRow(
                        stringResource(R.string.save_viewer_skill_combat),
                        farmer.combatLevel,
                        farmer.combatExperience
                    )
                    SkillRow(
                        stringResource(R.string.save_viewer_skill_foraging),
                        farmer.foragingLevel,
                        farmer.foragingExperience
                    )
                    SkillRow(
                        stringResource(R.string.save_viewer_skill_fishing),
                        farmer.fishingLevel,
                        farmer.fishingExperience
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadgeCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .pixelBorderThin()
            .padding(4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun SkillRow(name: String, level: Int, xp: Int) {
    val clampedLevel = level.coerceIn(0, 10)
    val nextXpHint = if (clampedLevel >= 10) {
        stringResource(R.string.save_viewer_skill_xp_max)
    } else {
        val needed = (SKILL_XP_THRESHOLDS[clampedLevel + 1] - xp).coerceAtLeast(0)
        stringResource(R.string.save_viewer_skill_xp_next, needed, clampedLevel + 1)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                name,
                modifier = Modifier.width(68.dp),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Lv.$clampedLevel",
                modifier = Modifier.width(46.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            PixelProgressBar(
                progress = clampedLevel / 10f,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = nextXpHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 114.dp, top = 2.dp)
        )
    }
}

// ============================================================================
// 2. BUNDLES TAB (Community Center Rooms + Per-Item Donated/Missing + Quality Stars + Joja)
// ============================================================================
@Composable
private fun BundlesTab(bundles: BundleProgress, isChinese: Boolean) {
    var filter by remember { mutableStateOf(BundleFilter.ALL) }
    val expandedRooms = remember(bundles.rooms) {
        mutableStateMapOf<String, Boolean>().apply {
            // Auto-expand rooms that still have incomplete bundles so missing items are visible right away
            bundles.rooms.forEach { room ->
                put(room.roomKey, !room.isComplete)
            }
        }
    }

    val filteredRooms = remember(bundles.rooms, filter) {
        bundles.rooms.mapNotNull { room ->
            val matching = when (filter) {
                BundleFilter.ALL -> room.bundles
                BundleFilter.MISSING -> room.bundles.filter { !it.isComplete }
                BundleFilter.COMPLETED -> room.bundles.filter { it.isComplete }
            }
            if (matching.isEmpty()) null else room.copy(bundles = matching)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Overview header card
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(
                            if (bundles.isJojaMember) {
                                R.string.save_viewer_joja_route_title
                            } else {
                                R.string.save_viewer_bundles_title
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (bundles.isJojaMember) {
                        Text(
                            stringResource(R.string.save_viewer_joja_route_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        StardewDictionary.allJojaProjectFlags().forEach { flag ->
                            val done = flag in bundles.jojaProjectsCompleted
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PixelStatusMark(completed = done)
                                Text(
                                    StardewDictionary.jojaProjectName(flag, isChinese),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (done) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    } else if (bundles.totalBundles > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(
                                    R.string.save_viewer_bundles_progress,
                                    bundles.completedBundles,
                                    bundles.totalBundles
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val remaining = (bundles.totalBundles - bundles.completedBundles).coerceAtLeast(0)
                            Text(
                                if (remaining == 0) {
                                    stringResource(R.string.save_viewer_bundle_done)
                                } else {
                                    stringResource(R.string.save_viewer_bundle_remaining, remaining)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (remaining == 0) ForestGreen else GoldAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        PixelProgressBar(
                            progress = bundles.completedBundles.toFloat() / bundles.totalBundles.coerceAtLeast(1)
                        )
                    } else {
                        Text(
                            stringResource(R.string.save_viewer_bundles_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Filter chips (Community Center)
        if (!bundles.isJojaMember && bundles.rooms.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StardewChip(
                        selected = filter == BundleFilter.ALL,
                        onClick = { filter = BundleFilter.ALL },
                        label = stringResource(R.string.save_viewer_filter_all)
                    )
                    StardewChip(
                        selected = filter == BundleFilter.MISSING,
                        onClick = { filter = BundleFilter.MISSING },
                        label = stringResource(R.string.save_viewer_filter_missing)
                    )
                    StardewChip(
                        selected = filter == BundleFilter.COMPLETED,
                        onClick = { filter = BundleFilter.COMPLETED },
                        label = stringResource(R.string.save_viewer_filter_completed)
                    )
                }
            }

            if (filteredRooms.isEmpty()) {
                item {
                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (filter == BundleFilter.MISSING &&
                                bundles.completedBundles >= bundles.totalBundles
                            ) {
                                stringResource(R.string.save_viewer_bundle_all_done)
                            } else {
                                stringResource(R.string.save_viewer_no_matches)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = ForestGreen,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filteredRooms, key = { it.roomKey }) { room ->
                    val expanded = expandedRooms[room.roomKey] ?: true
                    BundleRoomCard(
                        room = room,
                        expanded = expanded,
                        isChinese = isChinese,
                        onToggleExpand = { expandedRooms[room.roomKey] = !expanded }
                    )
                }
            }
        }
    }
}

@Composable
private fun BundleRoomCard(
    room: BundleRoomProgress,
    expanded: Boolean,
    isChinese: Boolean,
    onToggleExpand: () -> Unit
) {
    val reward = StardewDictionary.roomReward(room.roomKey, isChinese)
    StardewCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Room clickable header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PixelStatusMark(completed = room.isComplete)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = StardewDictionary.roomName(room.roomKey, isChinese),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!reward.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.save_viewer_bundle_reward, reward),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = stringResource(
                        R.string.save_viewer_bundle_room_progress,
                        room.completedBundles,
                        room.totalBundles
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (room.isComplete) ForestGreen else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (expanded) "▼" else "▶",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    room.bundles.forEach { bundle ->
                        BundleDetailPanel(bundle = bundle, isChinese = isChinese)
                    }
                }
            }
        }
    }
}

@Composable
private fun BundleDetailPanel(bundle: BundleEntry, isChinese: Boolean) {
    val colors = SdvSyncThemeExtras.colors
    val accent = bundleRibbonColor(bundle.colorIndex)
    val panelBg = if (bundle.isComplete) {
        if (colors.isDark) Color(0xFF20301C) else Color(0xFFF3E7B8)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pixelBorderThin()
            .padding(4.dp)
            .background(panelBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Colored bundle ribbon square
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(accent)
            )
            Text(
                text = StardewDictionary.bundleName(bundle.name, isChinese),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (bundle.isComplete) {
                    stringResource(R.string.save_viewer_bundle_done)
                } else {
                    stringResource(R.string.save_viewer_bundle_slot_progress, bundle.donatedCount, bundle.requiredCount)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (bundle.isComplete) ForestGreen else Color(0xFFB14E05)
            )
        }

        if (!bundle.isComplete && bundle.remainingCount > 0) {
            Text(
                text = stringResource(R.string.save_viewer_bundle_remaining, bundle.remainingCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 2-column authentic Stardew wooden item slot grid inside this bundle
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            bundle.items.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEach { item ->
                        BundleItemSlotCard(
                            item = item,
                            isChinese = isChinese,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BundleItemSlotCard(item: BundleItemEntry, isChinese: Boolean, modifier: Modifier = Modifier) {
    val colors = SdvSyncThemeExtras.colors
    val isVaultGold = item.itemId == "-1"
    val itemLabel = if (isVaultGold) {
        "%,dg".format(item.quantity)
    } else {
        val base = StardewDictionary.itemName(item.itemId, isChinese)
        if (item.quantity > 1) "$base ×${item.quantity}" else base
    }
    val slotBg = if (item.donated) {
        if (colors.isDark) Color(0xFF283A22) else Color(0xFFE7DFAC)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Row(
        modifier = modifier
            .pixelBorderThin()
            .padding(3.dp)
            .background(slotBg)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isVaultGold) {
                OfficialGoldCoinIcon(size = 20.dp)
            } else {
                OfficialItemSprite(
                    itemId = item.itemId,
                    size = 24.dp,
                    dimmed = item.donated
                )
            }
            Box(
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                PixelStatusMark(completed = item.donated, size = 11.dp)
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = itemLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    textDecoration = if (item.donated) TextDecoration.LineThrough else TextDecoration.None
                ),
                fontWeight = if (item.donated) FontWeight.Normal else FontWeight.Bold,
                color = if (item.donated) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2
            )
            if (!isVaultGold && item.minQuality > 0) {
                QualityStarBadge(quality = item.minQuality)
            }
        }
    }
}

@Composable
private fun QualityStarBadge(quality: Int) {
    val (labelRes, starColor) = when (quality) {
        1 -> R.string.save_viewer_quality_silver to Color(0xFF9EA8B8)
        2 -> R.string.save_viewer_quality_gold to Color(0xFFE0A419)
        else -> R.string.save_viewer_quality_iridium to Color(0xFF9B4FD8)
    }
    Row(
        modifier = Modifier
            .background(starColor.copy(alpha = 0.18f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text("★", style = MaterialTheme.typography.labelSmall, color = starColor)
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = starColor
        )
    }
}

private fun bundleRibbonColor(colorIndex: Int): Color = when (colorIndex) {
    0 -> Color(0xFF4CA63B) // Green
    1 -> Color(0xFF9B59B6) // Purple
    2 -> Color(0xFFE67E22) // Orange
    3 -> Color(0xFFE6B82E) // Yellow
    4 -> Color(0xFFD94A3D) // Red
    5 -> Color(0xFF3E8ED0) // Blue
    6 -> Color(0xFF2AA198) // Teal
    else -> Color(0xFFB14E05)
}

// ============================================================================
// 3. MUSEUM TAB (Complete 95 Vanilla Artifacts & Minerals Checklist + Missing Filter)
// ============================================================================
@Composable
private fun MuseumTab(donatedCount: Int, donatedIds: Set<String>, isChinese: Boolean) {
    var statusFilter by remember { mutableStateOf(MuseumStatusFilter.ALL) }
    var categoryFilter by remember { mutableStateOf(MuseumCategoryFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(true) }
    var selectedItemId by remember { mutableStateOf<String?>(null) }

    val vanillaArtifactsDonated = remember(donatedIds) {
        StardewMuseumCatalog.items.count { it.category == MuseumCategory.ARTIFACT && it.id in donatedIds }
    }
    val vanillaMineralsDonated = remember(donatedIds) {
        StardewMuseumCatalog.items.count { it.category == MuseumCategory.MINERAL && it.id in donatedIds }
    }
    val vanillaTotalDonated = vanillaArtifactsDonated + vanillaMineralsDonated
    val effectiveDonated = maxOf(donatedCount, vanillaTotalDonated)

    val extraModdedIds = remember(donatedIds) {
        donatedIds.filter { it !in StardewMuseumCatalog.byId }.sorted()
    }

    val filteredItems = remember(donatedIds, statusFilter, categoryFilter, query, isChinese) {
        val q = query.trim().lowercase()
        StardewMuseumCatalog.items.filter { item ->
            val donated = item.id in donatedIds
            val matchStatus = when (statusFilter) {
                MuseumStatusFilter.ALL -> true
                MuseumStatusFilter.MISSING -> !donated
                MuseumStatusFilter.DONATED -> donated
            }
            val matchCategory = when (categoryFilter) {
                MuseumCategoryFilter.ALL -> true
                MuseumCategoryFilter.ARTIFACT -> item.category == MuseumCategory.ARTIFACT
                MuseumCategoryFilter.MINERAL -> item.category == MuseumCategory.MINERAL
            }
            val matchQuery = q.isEmpty() ||
                item.enName.lowercase().contains(q) ||
                item.zhName.lowercase().contains(q) ||
                item.id.contains(q)
            matchStatus && matchCategory && matchQuery
        }.sortedWith(
            compareBy<com.sdvsync.saves.MuseumCatalogItem> {
                it.id in donatedIds
            }.thenBy { it.category }.thenBy { it.localizedName(isChinese) }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.save_viewer_museum_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        stringResource(
                            R.string.save_viewer_museum_progress,
                            effectiveDonated,
                            StardewMuseumCatalog.TOTAL_VANILLA_ITEMS
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    PixelProgressBar(
                        progress = (effectiveDonated.toFloat() / StardewMuseumCatalog.TOTAL_VANILLA_ITEMS).coerceIn(
                            0f,
                            1f
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            stringResource(
                                R.string.save_viewer_museum_artifacts_count,
                                vanillaArtifactsDonated,
                                StardewMuseumCatalog.TOTAL_ARTIFACTS
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(
                                R.string.save_viewer_museum_minerals_count,
                                vanillaMineralsDonated,
                                StardewMuseumCatalog.TOTAL_MINERALS
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            StardewTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.save_viewer_search_museum),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StardewChip(
                        selected = statusFilter == MuseumStatusFilter.ALL,
                        onClick = { statusFilter = MuseumStatusFilter.ALL },
                        label = stringResource(R.string.save_viewer_filter_all)
                    )
                    StardewChip(
                        selected = statusFilter == MuseumStatusFilter.MISSING,
                        onClick = { statusFilter = MuseumStatusFilter.MISSING },
                        label = stringResource(R.string.save_viewer_filter_missing)
                    )
                    StardewChip(
                        selected = statusFilter == MuseumStatusFilter.DONATED,
                        onClick = { statusFilter = MuseumStatusFilter.DONATED },
                        label = stringResource(R.string.save_viewer_filter_donated)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StardewChip(
                        selected = categoryFilter == MuseumCategoryFilter.ALL,
                        onClick = { categoryFilter = MuseumCategoryFilter.ALL },
                        label = stringResource(R.string.save_viewer_filter_all)
                    )
                    StardewChip(
                        selected = categoryFilter == MuseumCategoryFilter.ARTIFACT,
                        onClick = { categoryFilter = MuseumCategoryFilter.ARTIFACT },
                        label = stringResource(R.string.save_viewer_filter_artifacts)
                    )
                    StardewChip(
                        selected = categoryFilter == MuseumCategoryFilter.MINERAL,
                        onClick = { categoryFilter = MuseumCategoryFilter.MINERAL },
                        label = stringResource(R.string.save_viewer_filter_minerals)
                    )
                    Spacer(Modifier.weight(1f))
                    StardewChip(
                        selected = isGridView,
                        onClick = { isGridView = !isGridView },
                        label = stringResource(
                            if (isGridView) R.string.save_viewer_view_grid else R.string.save_viewer_view_list
                        )
                    )
                }
            }
        }

        if (filteredItems.isEmpty() &&
            (
                statusFilter == MuseumStatusFilter.MISSING &&
                    vanillaTotalDonated >= StardewMuseumCatalog.TOTAL_VANILLA_ITEMS
                )
        ) {
            item {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.save_viewer_museum_all_done),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ForestGreen,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (filteredItems.isEmpty()) {
            item {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.save_viewer_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (isGridView) {
            val selectedItem = selectedItemId?.let { id -> filteredItems.firstOrNull { it.id == id } }
                ?: filteredItems.firstOrNull()
            if (selectedItem != null) {
                item(key = "museum_selected_detail") {
                    val donated = selectedItem.id in donatedIds
                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pixelBorderThin()
                                    .padding(3.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                OfficialItemSprite(
                                    itemId = selectedItem.id,
                                    size = 30.dp,
                                    silhouette = !donated
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedItem.localizedName(isChinese),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(
                                        if (selectedItem.category == MuseumCategory.ARTIFACT) {
                                            R.string.save_viewer_filter_artifacts
                                        } else {
                                            R.string.save_viewer_filter_minerals
                                        }
                                    ) + " · " + stringResource(R.string.save_viewer_tap_slot_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = stringResource(
                                    if (donated) {
                                        R.string.save_viewer_filter_donated
                                    } else {
                                        R.string.save_viewer_status_missing
                                    }
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (donated) ForestGreen else Color(0xFFB14E05)
                            )
                        }
                    }
                }
            }

            // Authentic 5-column Stardew Collections wooden slot grid
            itemsIndexed(
                filteredItems.chunked(5),
                key = { rowIdx, row -> "museum_row_${rowIdx}_${row.first().id}" }
            ) { _, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowItems.forEach { item ->
                        val donated = item.id in donatedIds
                        val isSelected = selectedItem?.id == item.id
                        val slotBg = when {
                            isSelected -> Color(0xFFFFE59E)
                            donated -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clickable { selectedItemId = item.id }
                                .pixelBorderThin()
                                .padding(3.dp)
                                .background(slotBg),
                            contentAlignment = Alignment.Center
                        ) {
                            OfficialItemSprite(
                                itemId = item.id,
                                size = 34.dp,
                                silhouette = !donated
                            )
                            if (donated) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                ) {
                                    PixelStatusMark(completed = true, size = 10.dp)
                                }
                            }
                        }
                    }
                    repeat(5 - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { item ->
                val donated = item.id in donatedIds
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PixelStatusMark(completed = donated)
                        OfficialItemSprite(
                            itemId = item.id,
                            size = 28.dp,
                            dimmed = !donated
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.localizedName(isChinese),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (donated) FontWeight.Normal else FontWeight.Bold,
                                color = if (donated) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = stringResource(
                                    if (item.category == MuseumCategory.ARTIFACT) {
                                        R.string.save_viewer_filter_artifacts
                                    } else {
                                        R.string.save_viewer_filter_minerals
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = stringResource(
                                if (donated) {
                                    R.string.save_viewer_filter_donated
                                } else {
                                    R.string.save_viewer_status_missing
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (donated) ForestGreen else Color(0xFFB14E05)
                        )
                    }
                }
            }
        }

        if (extraModdedIds.isNotEmpty() && statusFilter != MuseumStatusFilter.MISSING) {
            item {
                StardewSectionPlaque(stringResource(R.string.save_viewer_museum_modded))
            }
            items(extraModdedIds, key = { "mod_$it" }) { id ->
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PixelStatusMark(completed = true)
                        Text(
                            text = StardewDictionary.itemName(id, isChinese),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.save_viewer_filter_donated),
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestGreen
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 4. RELATIONSHIPS TAB (Search + Filter + Crisp Pixel Hearts)
// ============================================================================
@Composable
private fun RelationshipsTab(relationships: List<RelationshipEntry>, isChinese: Boolean) {
    if (relationships.isEmpty()) {
        EmptyTabContent(stringResource(R.string.save_viewer_no_relationships))
        return
    }

    var filter by remember { mutableStateOf(RelationshipFilter.ALL) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(relationships, filter, query, isChinese) {
        val q = query.trim().lowercase()
        relationships.filter { rel ->
            val maxHearts = if (rel.status.equals("Married", ignoreCase = true)) 14 else 10
            val matchFilter = when (filter) {
                RelationshipFilter.ALL -> true
                RelationshipFilter.MARRIAGEABLE -> rel.npcName in StardewDictionary.marriageCandidates
                RelationshipFilter.MAX_HEARTS -> rel.hearts >= maxHearts
            }
            val localized = StardewDictionary.npcName(rel.npcName, isChinese)
            val matchQuery = q.isEmpty() ||
                rel.npcName.lowercase().contains(q) ||
                localized.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.save_viewer_search_npc),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StardewChip(
                    selected = filter == RelationshipFilter.ALL,
                    onClick = { filter = RelationshipFilter.ALL },
                    label = stringResource(R.string.save_viewer_filter_all)
                )
                StardewChip(
                    selected = filter == RelationshipFilter.MARRIAGEABLE,
                    onClick = { filter = RelationshipFilter.MARRIAGEABLE },
                    label = stringResource(R.string.save_viewer_filter_marriageable)
                )
                StardewChip(
                    selected = filter == RelationshipFilter.MAX_HEARTS,
                    onClick = { filter = RelationshipFilter.MAX_HEARTS },
                    label = stringResource(R.string.save_viewer_filter_max_hearts)
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.save_viewer_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(filtered, key = { _, r -> r.npcName }) { index, rel ->
                val isMarried = rel.status.equals("Married", ignoreCase = true)
                val maxHearts = if (isMarried) 14 else 10
                StaggeredAnimatedItem(index = index) {
                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OfficialNpcPortrait(
                                npcName = rel.npcName,
                                size = 48.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            StardewDictionary.npcName(rel.npcName, isChinese),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (rel.status.isNotEmpty()) {
                                            Text(
                                                StardewDictionary.relationshipStatus(rel.status, isChinese),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isMarried) {
                                                    Color(0xFFC2364A)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                    Text(
                                        "${rel.hearts} / $maxHearts",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFC2364A)
                                    )
                                }
                                PixelHeartsRow(filled = rel.hearts, total = maxHearts)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 5. ANIMALS TAB (Summary + Localized Types/Buildings + Pixel Hearts & Mood)
// ============================================================================
@Composable
private fun AnimalsTab(animals: List<AnimalEntry>, isChinese: Boolean) {
    if (animals.isEmpty()) {
        EmptyTabContent(stringResource(R.string.save_viewer_no_animals))
        return
    }

    val buildingCount = remember(animals) {
        animals.map { it.building.ifBlank { "Farm" } }.distinct().size
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.save_viewer_animal_summary, animals.size, buildingCount),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        itemsIndexed(animals, key = { i, a -> "${a.name}_$i" }) { index, animal ->
            val happinessPct = ((animal.happiness.coerceIn(0, 255) * 100) / 255)
            StaggeredAnimatedItem(index = index) {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .pixelBorderThin()
                                .padding(3.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            OfficialAnimalSprite(
                                animalType = animal.type,
                                size = 40.dp
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        animal.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        buildString {
                                            append(StardewDictionary.animalType(animal.type, isChinese))
                                            if (animal.building.isNotEmpty()) {
                                                append(" · ")
                                                append(StardewDictionary.buildingType(animal.building, isChinese))
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    stringResource(R.string.save_viewer_animal_happiness, happinessPct),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (happinessPct >= 75) ForestGreen else GoldAmber
                                )
                            }
                            PixelHeartsRow(filled = animal.hearts, total = 5, heartSize = 14.dp)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 6. CRAFTING & COOKING TAB (Mode Switch + Crafted/Uncrafted Filter + Search)
// ============================================================================
@Composable
private fun CraftingTab(
    craftingRecipes: List<CraftingRecipeEntry>,
    cookingRecipes: List<CraftingRecipeEntry>,
    isChinese: Boolean
) {
    if (craftingRecipes.isEmpty() && cookingRecipes.isEmpty()) {
        EmptyTabContent(stringResource(R.string.save_viewer_no_recipes))
        return
    }

    var mode by remember { mutableStateOf(RecipeMode.CRAFTING) }
    var filter by remember { mutableStateOf(RecipeFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var selectedRecipeName by remember { mutableStateOf<String?>(null) }

    val activeList = if (mode == RecipeMode.CRAFTING) craftingRecipes else cookingRecipes
    val craftedCount = remember(activeList) { activeList.count { it.timesCrafted > 0 } }
    val filtered = remember(activeList, filter, query, isChinese) {
        val q = query.trim().lowercase()
        activeList.filter { recipe ->
            val matchFilter = when (filter) {
                RecipeFilter.ALL -> true
                RecipeFilter.UNCRAFTED -> recipe.timesCrafted == 0
                RecipeFilter.CRAFTED -> recipe.timesCrafted > 0
            }
            val localized = StardewDictionary.recipeName(recipe.name, isChinese)
            val matchQuery = q.isEmpty() ||
                recipe.name.lowercase().contains(q) ||
                localized.lowercase().contains(q)
            matchFilter && matchQuery
        }.sortedWith(
            compareBy<CraftingRecipeEntry> {
                it.timesCrafted > 0
            }.thenBy { StardewDictionary.recipeName(it.name, isChinese) }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StardewChip(
                            selected = mode == RecipeMode.CRAFTING,
                            onClick = { mode = RecipeMode.CRAFTING },
                            label = stringResource(R.string.save_viewer_mode_crafting) + " (${craftingRecipes.size})",
                            modifier = Modifier.weight(1f)
                        )
                        StardewChip(
                            selected = mode == RecipeMode.COOKING,
                            onClick = { mode = RecipeMode.COOKING },
                            label = stringResource(R.string.save_viewer_mode_cooking) + " (${cookingRecipes.size})",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        stringResource(
                            if (mode == RecipeMode.CRAFTING) {
                                R.string.save_viewer_recipe_summary
                            } else {
                                R.string.save_viewer_cooking_summary
                            },
                            craftedCount,
                            activeList.size
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (activeList.isNotEmpty()) {
                        PixelProgressBar(progress = craftedCount.toFloat() / activeList.size)
                    }
                }
            }
        }

        item {
            StardewTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.save_viewer_search_recipe),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StardewChip(
                    selected = filter == RecipeFilter.ALL,
                    onClick = { filter = RecipeFilter.ALL },
                    label = stringResource(R.string.save_viewer_filter_all)
                )
                StardewChip(
                    selected = filter == RecipeFilter.UNCRAFTED,
                    onClick = { filter = RecipeFilter.UNCRAFTED },
                    label = stringResource(R.string.save_viewer_filter_uncrafted)
                )
                StardewChip(
                    selected = filter == RecipeFilter.CRAFTED,
                    onClick = { filter = RecipeFilter.CRAFTED },
                    label = stringResource(R.string.save_viewer_filter_crafted)
                )
                Spacer(Modifier.weight(1f))
                StardewChip(
                    selected = isGridView,
                    onClick = { isGridView = !isGridView },
                    label = stringResource(
                        if (isGridView) R.string.save_viewer_view_grid else R.string.save_viewer_view_list
                    )
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.save_viewer_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (isGridView) {
            val selectedRecipe = selectedRecipeName?.let { n -> filtered.firstOrNull { it.name == n } }
                ?: filtered.firstOrNull()
            if (selectedRecipe != null) {
                item(key = "recipe_selected_detail") {
                    val crafted = selectedRecipe.timesCrafted > 0
                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pixelBorderThin()
                                    .padding(3.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                OfficialRecipeSprite(
                                    recipeName = selectedRecipe.name,
                                    size = 30.dp,
                                    dimmed = !crafted
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = StardewDictionary.recipeName(selectedRecipe.name, isChinese),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.save_viewer_tap_slot_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (crafted) {
                                    stringResource(R.string.save_viewer_times_crafted, selectedRecipe.timesCrafted)
                                } else {
                                    stringResource(R.string.save_viewer_not_crafted)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (crafted) ForestGreen else Color(0xFFB14E05)
                            )
                        }
                    }
                }
            }

            itemsIndexed(
                filtered.chunked(5),
                key = { rowIdx, row -> "recipe_row_${mode.name}_${rowIdx}_${row.first().name}" }
            ) { _, rowRecipes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowRecipes.forEach { recipe ->
                        val crafted = recipe.timesCrafted > 0
                        val isSelected = selectedRecipe?.name == recipe.name
                        val slotBg = when {
                            isSelected -> Color(0xFFFFE59E)
                            crafted -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clickable { selectedRecipeName = recipe.name }
                                .pixelBorderThin()
                                .padding(3.dp)
                                .background(slotBg),
                            contentAlignment = Alignment.Center
                        ) {
                            OfficialRecipeSprite(
                                recipeName = recipe.name,
                                size = 34.dp,
                                dimmed = !crafted
                            )
                            if (crafted) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                ) {
                                    PixelStatusMark(completed = true, size = 10.dp)
                                }
                            }
                        }
                    }
                    repeat(5 - rowRecipes.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(filtered, key = { "${mode.name}_${it.name}" }) { recipe ->
                val crafted = recipe.timesCrafted > 0
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PixelStatusMark(completed = crafted)
                        OfficialRecipeSprite(
                            recipeName = recipe.name,
                            size = 28.dp,
                            dimmed = !crafted
                        )
                        Text(
                            text = StardewDictionary.recipeName(recipe.name, isChinese),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (crafted) FontWeight.Normal else FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (crafted) {
                                stringResource(R.string.save_viewer_times_crafted, recipe.timesCrafted)
                            } else {
                                stringResource(R.string.save_viewer_not_crafted)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (crafted) ForestGreen else Color(0xFFB14E05)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// SHARED PIXEL SPRITE HELPERS (Pixel Checkmark / Missing Dot & Pixel Hearts)
// ============================================================================
@Composable
private fun PixelStatusMark(completed: Boolean, size: Dp = 16.dp) {
    val colors = SdvSyncThemeExtras.colors
    Canvas(modifier = Modifier.size(size)) {
        val u = this.size.width / 8f
        if (completed) {
            val fill = if (colors.isDark) Color(0xFF7EE05A) else ForestGreen
            val border = Color(0xFF224D12)
            val pixels = listOf(
                1 to 4, 2 to 5, 3 to 6, 4 to 5, 5 to 4, 6 to 3, 7 to 2,
                1 to 5, 2 to 6, 3 to 7, 4 to 6, 5 to 5, 6 to 4, 7 to 3
            )
            pixels.forEach { (gx, gy) ->
                drawRect(border, Offset(gx * u, (gy + 0.4f) * u), Size(u, u))
                drawRect(fill, Offset(gx * u, gy * u), Size(u, u))
            }
        } else {
            val outline = colors.pixelBorderDark
            val inner = if (colors.isDark) Color(0xFF3E2A1E) else Color(0xFFFFF2CE)
            drawRect(outline, Offset(1f * u, 1f * u), Size(6f * u, 6f * u))
            drawRect(inner, Offset(2f * u, 2f * u), Size(4f * u, 4f * u))
        }
    }
}

@Composable
private fun PixelHeartsRow(filled: Int, total: Int, heartSize: Dp = 13.dp) {
    val clampedFilled = filled.coerceIn(0, total)
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for (i in 0 until total) {
            PixelHeart(filled = i < clampedFilled, size = heartSize)
        }
    }
}

@Composable
private fun PixelHeart(filled: Boolean, size: Dp) {
    val outline = Color(0xFF5B2B29)
    val fill = if (filled) Color(0xFFE03C4B) else Color(0x40853605)
    val shine = if (filled) Color(0xFFFF9AA2) else Color.Transparent
    Canvas(modifier = Modifier.size(size)) {
        val u = this.size.width / 7f
        val rows = arrayOf(
            ".OO.OO.",
            "OHFOFFO",
            "OFFFFFO",
            "OFFFFFO",
            ".OFFFO.",
            "..OFO..",
            "...O..."
        )
        for (y in rows.indices) {
            val row = rows[y]
            for (x in row.indices) {
                val c = when (row[x]) {
                    'O' -> outline
                    'F' -> fill
                    'H' -> if (filled) shine else fill
                    else -> continue
                }
                drawRect(c, Offset(x * u, y * u), Size(u + 0.5f, u + 0.5f))
            }
        }
    }
}

@Composable
private fun EmptyTabContent(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        StardewCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp)
            )
        }
    }
}
