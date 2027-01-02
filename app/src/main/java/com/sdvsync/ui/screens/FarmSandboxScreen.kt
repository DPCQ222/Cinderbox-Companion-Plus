package com.sdvsync.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sdvsync.saves.CropStatus
import com.sdvsync.saves.DataIntegrity
import com.sdvsync.saves.FarmBuildingSnapshot
import com.sdvsync.saves.FarmSnapshot
import com.sdvsync.saves.LocationKind
import com.sdvsync.saves.LocationSnapshot
import com.sdvsync.saves.MachineSnapshot
import com.sdvsync.saves.StardewDictionary
import com.sdvsync.ui.audio.StardewSfx
import com.sdvsync.ui.audio.StardewSoundManager
import com.sdvsync.ui.components.ArrowLeftData
import com.sdvsync.ui.components.FarmMapLayerFlags
import com.sdvsync.ui.components.FarmPixelMapRenderer
import com.sdvsync.ui.components.OfficialAnimalSprite
import com.sdvsync.ui.components.OfficialItemSprite
import com.sdvsync.ui.components.OfficialRecipeSprite
import com.sdvsync.ui.components.PixelIconButton
import com.sdvsync.ui.components.RefreshData
import com.sdvsync.ui.components.RenderedFarmPixelBuffer
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewChip
import com.sdvsync.ui.components.StardewLoadingPlaque
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewSectionPlaque
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.components.pixelBorder
import com.sdvsync.ui.components.pixelBorderThin
import com.sdvsync.ui.viewmodels.FarmCommandViewModel
import com.sdvsync.ui.viewmodels.FarmDataStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

private enum class SandboxTab { MAIN_MAP, GREENHOUSE, MACHINES, ANIMALS }

private sealed interface SelectedMapTarget {
    data class Building(val building: FarmBuildingSnapshot) : SelectedMapTarget
    data class Machine(val machine: MachineSnapshot) : SelectedMapTarget
}

/**
 * Builds consistent numbered labels for duplicate buildings of the same type
 * (e.g. 3 Sheds -> "大棚#1", "大棚#2", "大棚#3") sorted cleanly left-to-right, top-to-bottom.
 */
private fun buildNumberedBuildingLabels(buildings: List<FarmBuildingSnapshot>, isZh: Boolean): Map<String, String> {
    val result = linkedMapOf<String, String>()
    val byType = buildings.groupBy { it.buildingType }
    for ((type, list) in byType) {
        val ordered = list.sortedWith(compareBy<FarmBuildingSnapshot> { it.tileY }.thenBy { it.tileX })
        if (ordered.size == 1) {
            result[ordered[0].id] = StardewDictionary.buildingShortLabel(type, null, isZh)
        } else {
            ordered.forEachIndexed { idx, b ->
                result[b.id] = StardewDictionary.buildingShortLabel(type, idx + 1, isZh)
            }
        }
    }
    return result
}

@Composable
fun FarmSandboxScreen(saveFolderName: String, onBack: () -> Unit, viewModel: FarmCommandViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val isZh = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
    var activeTab by remember { mutableStateOf(SandboxTab.MAIN_MAP) }
    var focusedBuildingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(saveFolderName) {
        viewModel.loadForSave(saveFolderName)
    }

    Scaffold(
        topBar = {
            StardewTopAppBar(
                title = if (isZh) "像素农场沙盘" else "Pixel Farm Sandbox",
                navigationIcon = {
                    PixelIconButton(
                        pixelData = ArrowLeftData,
                        onClick = onBack,
                        contentDescription = if (isZh) "返回" else "Back",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    PixelIconButton(
                        pixelData = RefreshData,
                        onClick = { viewModel.loadForSave(saveFolderName, forceRefresh = true) },
                        contentDescription = if (isZh) "重新解析" else "Refresh"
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
            // Top 4 sandbox view tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StardewChip(
                    selected = activeTab == SandboxTab.MAIN_MAP,
                    onClick = { activeTab = SandboxTab.MAIN_MAP },
                    label = if (isZh) "主农场地图" else "Farm Map"
                )
                StardewChip(
                    selected = activeTab == SandboxTab.GREENHOUSE,
                    onClick = { activeTab = SandboxTab.GREENHOUSE },
                    label = if (isZh) "温室透视" else "Greenhouse"
                )
                StardewChip(
                    selected = activeTab == SandboxTab.MACHINES,
                    onClick = { activeTab = SandboxTab.MACHINES },
                    label = if (isZh) "机器总账" else "Machines"
                )
                StardewChip(
                    selected = activeTab == SandboxTab.ANIMALS,
                    onClick = { activeTab = SandboxTab.ANIMALS },
                    label = if (isZh) "动物点名" else "Animals"
                )
            }

            val snapshot = state.snapshot
            when {
                state.status == FarmDataStatus.PARSING && snapshot == null -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        StardewLoadingPlaque(modifier = Modifier.align(Alignment.Center))
                    }
                }
                snapshot == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        StardewCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isZh) "未能加载农场沙盘数据" else "Unable to load farm sandbox data",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                state.errorMessage?.let {
                                    Text(text = it, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                else -> {
                    val buildingLabels = remember(snapshot.buildings, isZh) {
                        buildNumberedBuildingLabels(snapshot.buildings, isZh)
                    }

                    if (state.status == FarmDataStatus.CACHED) {
                        StardewCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isZh) {
                                    "当前展示的是上次成功解析的缓存数据（最新解析失败：${state.errorMessage.orEmpty()}）"
                                } else {
                                    "Showing cached snapshot (latest parse failed: ${state.errorMessage.orEmpty()})"
                                },
                                modifier = Modifier.padding(8.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    when (activeTab) {
                        SandboxTab.MAIN_MAP -> MainFarmMapView(
                            snapshot = snapshot,
                            buildingLabels = buildingLabels,
                            focusedBuildingId = focusedBuildingId,
                            onClearFocus = { focusedBuildingId = null },
                            isZh = isZh,
                            onJumpGreenhouse = { activeTab = SandboxTab.GREENHOUSE }
                        )
                        SandboxTab.GREENHOUSE -> GreenhouseView(snapshot = snapshot, isZh = isZh)
                        SandboxTab.MACHINES -> MachineLedgerView(
                            snapshot = snapshot,
                            buildingLabels = buildingLabels,
                            isZh = isZh,
                            onLocateBuilding = { buildingId ->
                                focusedBuildingId = buildingId
                                activeTab = SandboxTab.MAIN_MAP
                            }
                        )
                        SandboxTab.ANIMALS -> AnimalRollCallView(
                            snapshot = snapshot,
                            buildingLabels = buildingLabels,
                            isZh = isZh
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainFarmMapView(
    snapshot: FarmSnapshot,
    buildingLabels: Map<String, String>,
    focusedBuildingId: String?,
    onClearFocus: () -> Unit,
    isZh: Boolean,
    onJumpGreenhouse: () -> Unit
) {
    var layers by remember { mutableStateOf(FarmMapLayerFlags()) }
    var showLayerMenu by remember { mutableStateOf(false) }

    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedTarget by remember { mutableStateOf<SelectedMapTarget?>(null) }

    // Offscreen pixel-art farm map bitmap rendered on Dispatchers.Default (rebuilt only on snapshot/layer changes)
    val renderedPair by produceState<Pair<RenderedFarmPixelBuffer, ImageBitmap>?>(
        initialValue = null,
        key1 = snapshot.sourceSha256,
        key2 = layers.mask
    ) {
        value = withContext(Dispatchers.Default) {
            FarmPixelMapRenderer.renderImageBitmap(snapshot, layers)
        }
    }

    val farmLoc = snapshot.farmLocation
    val crops = farmLoc?.crops.orEmpty()
    val machines = farmLoc?.machines.orEmpty()
    val (mapCols, mapRows) = remember(snapshot) { FarmPixelMapRenderer.computeDimensions(snapshot) }

    // Focus a building when jumped from Machine Ledger
    LaunchedEffect(focusedBuildingId, viewportSize) {
        val targetId = focusedBuildingId ?: return@LaunchedEffect
        val targetBuilding = snapshot.buildings.firstOrNull { it.id == targetId } ?: return@LaunchedEffect
        selectedTarget = SelectedMapTarget.Building(targetBuilding)
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            val focusZoom = 2.0f
            zoom = focusZoom
            val baseTile = minOf(viewportSize.width / mapCols.toFloat(), viewportSize.height / mapRows.toFloat())
            val mapW = mapCols * baseTile
            val mapH = mapRows * baseTile
            val bx =
                (viewportSize.width - mapW) / 2f + (targetBuilding.tileX + targetBuilding.tilesWide / 2f) * baseTile
            val by =
                (viewportSize.height - mapH) / 2f + (targetBuilding.tileY + targetBuilding.tilesHigh / 2f) * baseTile
            val dx = (viewportSize.width / 2f - bx) * focusZoom
            val dy = (viewportSize.height / 2f - by) * focusZoom
            val maxPanX = viewportSize.width * (focusZoom - 1f) * 0.55f
            val maxPanY = viewportSize.height * (focusZoom - 1f) * 0.55f
            pan = Offset(dx.coerceIn(-maxPanX, maxPanX), dy.coerceIn(-maxPanY, maxPanY))
        }
        onClearFocus()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Custom/unknown farm alert plaque (only shown when non-vanilla)
        if (!snapshot.farmType.isVanillaTemplate) {
            item(key = "custom_farm_notice") {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isZh) {
                            "自定义/未知地图（${snapshot.rawFarmType.ifBlank { "未知" }}）：已使用通用真实坐标沙盘，仅绘制可可靠识别对象。"
                        } else {
                            "Custom/Unknown farm (${snapshot.rawFarmType.ifBlank {
                                "unknown"
                            }}): generic coordinate sandbox with verified objects only."
                        },
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        // Large map-first interactive viewport with floating Stardew plaques
        item(key = "pixel_map_viewport") {
            val density = LocalDensity.current
            val plaqueBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .pixelBorder()
                    .padding(6.dp)
                    .clipToBounds()
                    .background(Color(0xFF3E6828))
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(mapCols, mapRows) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            val newZoom = (zoom * zoomChange).coerceIn(1f, 4f)
                            zoom = newZoom
                            val maxPanX = size.width * (newZoom - 1f) * 0.55f
                            val maxPanY = size.height * (newZoom - 1f) * 0.55f
                            pan = Offset(
                                x = (pan.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                y = (pan.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                            )
                        }
                    }
                    .pointerInput(snapshot, layers, zoom, pan) {
                        detectTapGestures { tapOffset ->
                            if (showLayerMenu) {
                                showLayerMenu = false
                                return@detectTapGestures
                            }
                            val baseTile = minOf(size.width / mapCols.toFloat(), size.height / mapRows.toFloat())
                            val mapW = mapCols * baseTile
                            val mapH = mapRows * baseTile
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            // Invert graphicsLayer transform (centered scale + translation)
                            val unscaledX = (tapOffset.x - cx - pan.x) / zoom + cx
                            val unscaledY = (tapOffset.y - cy - pan.y) / zoom + cy
                            val originX = (size.width - mapW) / 2f
                            val originY = (size.height - mapH) / 2f
                            val tx = (unscaledX - originX) / baseTile
                            val ty = (unscaledY - originY) / baseTile

                            val hitBuilding = snapshot.buildings.firstOrNull { b ->
                                val visible = if (b.isAnimalBuilding) {
                                    layers.showAnimalBuildings
                                } else {
                                    layers.showBuildings
                                }
                                visible &&
                                    tx >= b.tileX - 0.6f &&
                                    tx <= b.tileX + b.tilesWide + 0.6f &&
                                    ty >= b.tileY - 0.6f &&
                                    ty <= b.tileY + b.tilesHigh + 0.6f
                            }
                            if (hitBuilding != null) {
                                StardewSoundManager.play(StardewSfx.SLOT)
                                selectedTarget = SelectedMapTarget.Building(hitBuilding)
                                return@detectTapGestures
                            }

                            if (layers.showMachines) {
                                val hitMachine = machines.minByOrNull { m ->
                                    abs(m.x + 0.5f - tx) + abs(m.y + 0.5f - ty)
                                }?.takeIf { m ->
                                    abs(m.x + 0.5f - tx) <= 1.8f && abs(m.y + 0.5f - ty) <= 1.8f
                                }
                                if (hitMachine != null) {
                                    StardewSoundManager.play(StardewSfx.SLOT)
                                    selectedTarget = SelectedMapTarget.Machine(hitMachine)
                                    return@detectTapGestures
                                }
                            }
                            selectedTarget = null
                        }
                    }
            ) {
                // GPU-accelerated single-quad pixel map layer
                val mapBitmap = renderedPair?.second
                if (mapBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = pan.x
                                translationY = pan.y
                            }
                    ) {
                        Image(
                            bitmap = mapBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Selection highlight outline (single tiny draw)
                        selectedTarget?.let { target ->
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val baseTile = minOf(size.width / mapCols.toFloat(), size.height / mapRows.toFloat())
                                val ox = (size.width - mapCols * baseTile) / 2f
                                val oy = (size.height - mapRows * baseTile) / 2f
                                when (target) {
                                    is SelectedMapTarget.Building -> {
                                        val b = target.building
                                        drawRect(
                                            color = Color(0xFFFFF157),
                                            topLeft = Offset(
                                                ox + b.tileX * baseTile - 2f,
                                                oy + b.tileY * baseTile - 2f
                                            ),
                                            size = Size(b.tilesWide * baseTile + 4f, b.tilesHigh * baseTile + 4f),
                                            style = Stroke(width = 3f)
                                        )
                                    }
                                    is SelectedMapTarget.Machine -> {
                                        val m = target.machine
                                        drawRect(
                                            color = Color(0xFFFFF157),
                                            topLeft = Offset(ox + m.x * baseTile - 2f, oy + m.y * baseTile - 2f),
                                            size = Size(baseTile + 4f, baseTile + 4f),
                                            style = Stroke(width = 3f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Crisp screen-space building nameplates (remain sharp at any zoom!)
                    if (viewportSize.width > 0 && viewportSize.height > 0) {
                        val baseTile = minOf(
                            viewportSize.width / mapCols.toFloat(),
                            viewportSize.height / mapRows.toFloat()
                        )
                        val ox = (viewportSize.width - mapCols * baseTile) / 2f
                        val oy = (viewportSize.height - mapRows * baseTile) / 2f
                        val cx = viewportSize.width / 2f
                        val cy = viewportSize.height / 2f

                        snapshot.buildings.forEach { b ->
                            val visible = if (b.isAnimalBuilding) layers.showAnimalBuildings else layers.showBuildings
                            if (!visible || b.tilesWide < 3) return@forEach
                            val label = buildingLabels[b.id] ?: return@forEach
                            val unscaledX = ox + (b.tileX + b.tilesWide / 2f) * baseTile
                            val unscaledY = oy + (b.tileY + b.tilesHigh) * baseTile
                            val sx = (unscaledX - cx) * zoom + cx + pan.x
                            val sy = (unscaledY - cy) * zoom + cy + pan.y
                            if (sx in -20f..(viewportSize.width + 20f) && sy in 28f..(viewportSize.height - 16f)) {
                                val halfW = with(density) { (label.length * 4.5f + 6f).dp.toPx() }
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset((sx - halfW).roundToInt(), (sy + 2f).roundToInt()) }
                                        .background(Color(0xD83A1C0C))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = Color(0xFFFFF1C7),
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                } else {
                    StardewLoadingPlaque(modifier = Modifier.align(Alignment.Center))
                }

                // Floating top-left compact status plaque
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .pixelBorderThin()
                        .padding(3.dp)
                        .background(plaqueBg)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isZh) {
                            "${snapshot.farmType.nameZh} · ${snapshot.buildings.size}建筑 · ${crops.size}作物"
                        } else {
                            "${snapshot.farmType.nameEn} · ${snapshot.buildings.size}B · ${crops.size}C"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Floating top-right collapsible "图层" + "复位" buttons
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MapCornerButton(
                            label = if (isZh) "图层" else "Layers",
                            active = showLayerMenu,
                            onClick = { showLayerMenu = !showLayerMenu }
                        )
                        MapCornerButton(
                            label = if (isZh) "复位" else "Reset",
                            active = false,
                            onClick = {
                                zoom = 1f
                                pan = Offset.Zero
                            }
                        )
                    }

                    AnimatedVisibility(visible = showLayerMenu) {
                        Column(
                            modifier = Modifier
                                .pixelBorderThin()
                                .padding(4.dp)
                                .background(plaqueBg)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StardewChip(
                                selected = layers.showBuildings,
                                onClick = { layers = layers.copy(showBuildings = !layers.showBuildings) },
                                label = if (isZh) "建筑" else "Buildings"
                            )
                            StardewChip(
                                selected = layers.showAnimalBuildings,
                                onClick = { layers = layers.copy(showAnimalBuildings = !layers.showAnimalBuildings) },
                                label = if (isZh) "动物建筑" else "Coop/Barn"
                            )
                            StardewChip(
                                selected = layers.showCrops,
                                onClick = { layers = layers.copy(showCrops = !layers.showCrops) },
                                label = if (isZh) "作物" else "Crops"
                            )
                            StardewChip(
                                selected = layers.showTrees,
                                onClick = { layers = layers.copy(showTrees = !layers.showTrees) },
                                label = if (isZh) "果树" else "Trees"
                            )
                            StardewChip(
                                selected = layers.showMachines,
                                onClick = { layers = layers.copy(showMachines = !layers.showMachines) },
                                label = if (isZh) "户外机器" else "Machines"
                            )
                        }
                    }
                }
            }
        }

        // High-contrast Stardew parchment legend plaque (ZERO floating text over dark valley trees!)
        item(key = "legend_plaque") {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(Color(0xFFFFD83B), if (isZh) "成熟/就绪" else "Ready")
                    LegendDot(Color(0xFF3AA636), if (isZh) "已浇水" else "Watered")
                    LegendDot(Color(0xFFB07E4A), if (isZh) "未浇水" else "Dry")
                    LegendDot(Color(0xFF5A524C), if (isZh) "枯萎" else "Dead")
                    LegendDot(Color(0xFF9E5CC4), if (isZh) "未知" else "Unknown")
                    Text(
                        text = if (isZh) "· 双指缩放 / 点击建筑看内部" else "· Pinch / Tap buildings",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Selected Building / Machine Provenance & Interior Card
        selectedTarget?.let { target ->
            item(key = "selected_detail") {
                SelectedObjectDetailCard(
                    target = target,
                    snapshot = snapshot,
                    buildingLabels = buildingLabels,
                    isZh = isZh,
                    onJumpGreenhouse = onJumpGreenhouse
                )
            }
        }
    }
}

@Composable
private fun MapCornerButton(label: String, active: Boolean, onClick: () -> Unit) {
    val bg = if (active) {
        Color(0xFFFFDE8A)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    }
    Box(
        modifier = Modifier
            .pixelBorderThin()
            .padding(3.dp)
            .background(bg)
            .clickable {
                StardewSoundManager.play(StardewSfx.CLICK)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(Color(0xFF3D1A08))
                .padding(1.dp)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SelectedObjectDetailCard(
    target: SelectedMapTarget,
    snapshot: FarmSnapshot,
    buildingLabels: Map<String, String>,
    isZh: Boolean,
    onJumpGreenhouse: () -> Unit
) {
    val timeStr = remember(snapshot.parsedAtEpochMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(snapshot.parsedAtEpochMs))
    }

    StardewCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (target) {
                is SelectedMapTarget.Building -> {
                    val b = target.building
                    val interior = snapshot.locationById(b.interiorLocationId)
                    val displayTitle = buildingLabels[b.id] ?: StardewDictionary.buildingType(b.buildingType, isZh)
                    Text(
                        text = "$displayTitle (${b.buildingType})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    ProvenanceMetaBlock(
                        locationText = interior?.let {
                            "${StardewDictionary.locationDisplayName(it.name, it.kind, isZh)} (${it.id})"
                        } ?: if (isZh) "农场室外 (Farm)" else "Farm",
                        coordsText = "(${b.tileX}, ${b.tileY}) · ${b.tilesWide}×${b.tilesHigh}",
                        integrity = b.integrity,
                        updatedAt = timeStr,
                        isZh = isZh
                    )

                    if (b.locationKind == LocationKind.FISH_POND) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            b.fishTypeId?.let { OfficialItemSprite(itemId = it, size = 28.dp) }
                            val fishName = b.fishTypeId?.let { StardewDictionary.itemName(it, isZh) }.orEmpty()
                            Text(
                                text = if (isZh) {
                                    "鱼塘 $fishName：${b.currentOccupants ?: "?"} / ${b.maxOccupants ?: "?"}"
                                } else {
                                    "Fish Pond $fishName: ${b.currentOccupants ?: "?"} / ${b.maxOccupants ?: "?"}"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (b.locationKind == LocationKind.GREENHOUSE) {
                        StardewOutlinedButton(onClick = onJumpGreenhouse) {
                            Text(if (isZh) "进入温室透视图" else "Open Greenhouse View")
                        }
                    }

                    if (interior != null && interior.machines.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text(
                            text = if (isZh) {
                                "内部机器（共 ${interior.machines.size} 台 · 游戏内时间）"
                            } else {
                                "Interior Machines (${interior.machines.size} · in-game time)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        interior.machines.groupBy { it.machineName }.forEach { (mName, list) ->
                            MachineSummaryRow(machineName = mName, machines = list, isZh = isZh)
                        }
                    }

                    if (interior != null && interior.animals.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        val animalHdr = if (isZh) {
                            "内部动物（${interior.animals.size} 只）"
                        } else {
                            "Interior Animals (${interior.animals.size})"
                        }
                        Text(
                            text = animalHdr,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        interior.animals.forEach { a ->
                            val petLabel = petStatusLabel(a.wasPet, a.wasAutoPet, isZh)
                            val typeLabel = StardewDictionary.animalType(a.type, isZh)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OfficialAnimalSprite(animalType = a.type, size = 28.dp)
                                Text(
                                    text = "${a.name} ($typeLabel) · ♥${a.hearts} · $petLabel",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                is SelectedMapTarget.Machine -> {
                    val m = target.machine
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OfficialRecipeSprite(recipeName = m.machineName, size = 28.dp)
                        Text(
                            text = StardewDictionary.machineName(m.machineName, isZh),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ProvenanceMetaBlock(
                        locationText = "${m.locationName} (${m.locationId})",
                        coordsText = "(${m.x}, ${m.y})",
                        integrity = m.integrity,
                        updatedAt = timeStr,
                        isZh = isZh
                    )
                    val stateLine = when {
                        m.isStateUnknown -> if (isZh) "状态：未知（原始字段不足）" else "State: UNKNOWN"
                        m.readyForHarvest == true -> if (isZh) "状态：已就绪可收获" else "State: Ready to harvest"
                        m.isRemainingTimeReliable && (m.minutesUntilReady ?: 0) > 0 -> {
                            val t = StardewDictionary.formatInGameMinutes(m.minutesUntilReady!!, isZh)
                            if (isZh) "状态：制作中（剩余 $t）" else "State: Active ($t)"
                        }
                        else -> if (isZh) "状态：空闲" else "State: Idle"
                    }
                    Text(text = stateLine, style = MaterialTheme.typography.bodySmall)
                    if (m.outputName.isNotBlank()) {
                        val outLabel = if (m.outputItemId.isNotBlank()) {
                            StardewDictionary.itemName(m.outputItemId, isZh)
                        } else {
                            m.outputName
                        }
                        Text(
                            text = if (isZh) "当前产出：$outLabel" else "Output: $outLabel",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MachineSummaryRow(machineName: String, machines: List<MachineSnapshot>, isZh: Boolean) {
    val zhName = StardewDictionary.machineName(machineName, isZh)
    val ready = machines.count { it.readyForHarvest == true }
    val active = machines.count { it.readyForHarvest == false && (it.minutesUntilReady ?: 0) > 0 }
    val minRemaining = machines.mapNotNull {
        if (it.isRemainingTimeReliable && (it.minutesUntilReady ?: 0) > 0) it.minutesUntilReady else null
    }.minOrNull()
    val unk = machines.count { it.isStateUnknown }
    val detail = buildString {
        if (isZh) {
            append("共 ${machines.size} · 就绪 $ready · 制作 $active")
            if (minRemaining != null) append(" · 最快 ${StardewDictionary.formatInGameMinutes(minRemaining, true)}")
            if (unk > 0) append(" · 未知 $unk")
        } else {
            append("${machines.size} total · Ready $ready · Active $active")
            if (minRemaining != null) append(" · Min ${StardewDictionary.formatInGameMinutes(minRemaining, false)}")
            if (unk > 0) append(" · Unk $unk")
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OfficialRecipeSprite(recipeName = machineName, size = 24.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = zhName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (ready > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProvenanceMetaBlock(
    locationText: String,
    coordsText: String,
    integrity: DataIntegrity,
    updatedAt: String,
    isZh: Boolean
) {
    val integrityText = when (integrity) {
        DataIntegrity.VERIFIED -> if (isZh) "已验证 · 完整数据" else "VERIFIED · Complete"
        DataIntegrity.PARTIAL -> if (isZh) "部分验证 · 部分数据" else "PARTIAL · Partial data"
        DataIntegrity.UNKNOWN -> if (isZh) "未知" else "UNKNOWN"
        DataIntegrity.ERROR -> if (isZh) "解析错误" else "ERROR"
    }
    Text(
        text = if (isZh) {
            "位置：$locationText  |  坐标：$coordsText\n解析状态：$integrityText  |  更新：$updatedAt"
        } else {
            "Location: $locationText  |  Coords: $coordsText\nStatus: $integrityText  |  Updated: $updatedAt"
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun GreenhouseView(snapshot: FarmSnapshot, isZh: Boolean) {
    val gh = snapshot.greenhouseLocation
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isZh) "温室独立位置透视" else "Greenhouse Interior",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (gh == null) {
                        Text(
                            text = if (isZh) "当前存档中未检测到温室位置数据。" else "No Greenhouse location found in save.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        val ready = gh.crops.count { it.status == CropStatus.READY }
                        val growing = gh.crops.count {
                            it.status == CropStatus.GROWING_WATERED || it.status == CropStatus.GROWING_DRY
                        }
                        val unk = gh.crops.count { it.status == CropStatus.UNKNOWN }
                        Text(
                            text = if (isZh) {
                                "作物总数 ${gh.crops.size}（成熟 $ready · 生长中 $growing · 未知 $unk）· 果树 ${gh.fruitTrees.size} 棵 · 机器 ${gh.machines.size} 台"
                            } else {
                                "Crops ${gh.crops.size} (Ready $ready · Growing $growing · Unk $unk) · Fruit Trees ${gh.fruitTrees.size} · Machines ${gh.machines.size}"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        if (gh != null && (gh.crops.isNotEmpty() || gh.fruitTrees.isNotEmpty())) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .pixelBorder()
                        .padding(6.dp)
                        .background(Color(0xFF4B7D44))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cols = 22
                        val rows = 24
                        val tile = minOf(size.width / cols, size.height / rows)
                        val ox = (size.width - cols * tile) / 2f
                        val oy = (size.height - rows * tile) / 2f
                        gh.crops.forEach { c ->
                            val color = when (c.status) {
                                CropStatus.READY -> Color(0xFFFFD83B)
                                CropStatus.GROWING_WATERED -> Color(0xFF2E7D32)
                                CropStatus.GROWING_DRY -> Color(0xFF9C7248)
                                CropStatus.DEAD -> Color(0xFF5A524C)
                                CropStatus.UNKNOWN -> Color(0xFF9E5CC4)
                            }
                            drawRect(color, Offset(ox + c.x * tile, oy + c.y * tile), Size(tile, tile))
                        }
                        gh.fruitTrees.forEach { t ->
                            val color = if (t.fruitsOnTree > 0) Color(0xFFFF6D3B) else Color(0xFF21521F)
                            drawRect(color, Offset(ox + t.x * tile, oy + t.y * tile), Size(tile * 1.2f, tile * 1.2f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MachineLedgerView(
    snapshot: FarmSnapshot,
    buildingLabels: Map<String, String>,
    isZh: Boolean,
    onLocateBuilding: (String) -> Unit
) {
    val locationsWithMachines = remember(snapshot) {
        snapshot.locations.filter { it.machines.isNotEmpty() }
    }
    val buildingById = remember(snapshot.buildings) {
        snapshot.buildings.associateBy { it.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // High-contrast parchment info banner (no floating unreadable text over clouds!)
        item(key = "machine_banner") {
            StardewCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isZh) {
                        "按真实位置独立统计（地窖、各编号大棚与农场室外严格隔离；剩余时间为游戏内时间折算）"
                    } else {
                        "Grouped strictly by independent LocationSnapshot (Cellar, Sheds & Farm isolated; in-game time)"
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (locationsWithMachines.isEmpty()) {
            item {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isZh) "未检测到加工机器。" else "No processing machines detected.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(locationsWithMachines, key = { it.id }) { loc ->
                val parentBuilding = loc.parentBuildingId?.let { buildingById[it] }
                val title = if (parentBuilding != null) {
                    val numbered = buildingLabels[parentBuilding.id]
                        ?: StardewDictionary.buildingType(parentBuilding.buildingType, isZh)
                    "$numbered · (${parentBuilding.tileX}, ${parentBuilding.tileY})"
                } else {
                    StardewDictionary.locationDisplayName(loc.name, loc.kind, isZh)
                }
                LocationMachineCard(
                    title = title,
                    loc = loc,
                    isZh = isZh,
                    onLocate = parentBuilding?.let { b -> { onLocateBuilding(b.id) } }
                )
            }
        }
    }
}

@Composable
private fun LocationMachineCard(title: String, loc: LocationSnapshot, isZh: Boolean, onLocate: (() -> Unit)?) {
    StardewCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$title (${loc.machines.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (onLocate != null) {
                    StardewChip(
                        selected = false,
                        onClick = onLocate,
                        label = if (isZh) "地图定位" else "Locate"
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            loc.machines.groupBy { it.machineName }.forEach { (machineName, list) ->
                MachineSummaryRow(machineName = machineName, machines = list, isZh = isZh)
            }
        }
    }
}

@Composable
private fun AnimalRollCallView(snapshot: FarmSnapshot, buildingLabels: Map<String, String>, isZh: Boolean) {
    val locationsWithAnimals = remember(snapshot) {
        snapshot.locations.filter { it.animals.isNotEmpty() }
    }
    val buildingById = remember(snapshot.buildings) {
        snapshot.buildings.associateBy { it.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (locationsWithAnimals.isEmpty()) {
            item {
                StardewCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isZh) "当前存档暂无农场动物。" else "No farm animals in this save.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            locationsWithAnimals.forEach { loc ->
                val parentBuilding = loc.parentBuildingId?.let { buildingById[it] }
                val locTitle = if (parentBuilding != null) {
                    buildingLabels[parentBuilding.id]
                        ?: StardewDictionary.buildingType(parentBuilding.buildingType, isZh)
                } else {
                    StardewDictionary.locationDisplayName(loc.name, loc.kind, isZh)
                }
                item(key = "hdr_${loc.id}") {
                    StardewSectionPlaque("$locTitle (${loc.animals.size})")
                }
                items(loc.animals, key = { "${loc.id}_${it.name}_${it.type}" }) { animal ->
                    val typeLabel = StardewDictionary.animalType(animal.type, isZh)
                    val moodLabel = if (isZh) "心情" else "Mood"
                    val petLabel = petStatusLabel(animal.wasPet, animal.wasAutoPet, isZh)
                    StardewCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OfficialAnimalSprite(animalType = animal.type, size = 36.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${animal.name} ($typeLabel)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "♥ ${animal.hearts}/5 · $moodLabel ${animal.happiness} · $petLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun petStatusLabel(wasPet: Boolean?, wasAutoPet: Boolean?, isZh: Boolean): String = when {
    wasPet == true && wasAutoPet == true -> if (isZh) "已手摸+自动摸" else "Pet + Auto-Pet"
    wasPet == true -> if (isZh) "今日已手摸" else "Petted"
    wasAutoPet == true -> if (isZh) "已自动抚摸" else "Auto-Petted"
    wasPet == false -> if (isZh) "今日未抚摸" else "Not petted"
    else -> if (isZh) "抚摸状态未知" else "Pet status UNKNOWN"
}
