package com.sdvsync.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.sdvsync.saves.CropStatus
import com.sdvsync.saves.FarmBuildingSnapshot
import com.sdvsync.saves.FarmSnapshot
import com.sdvsync.saves.FarmType
import com.sdvsync.saves.LocationKind
import java.util.Locale
import kotlin.math.max

data class FarmMapLayerFlags(
    val showBuildings: Boolean = true,
    val showAnimalBuildings: Boolean = true,
    val showCrops: Boolean = true,
    val showTrees: Boolean = true,
    val showMachines: Boolean = true
) {
    val mask: Int
        get() = (if (showBuildings) 1 else 0) or
            (if (showAnimalBuildings) 2 else 0) or
            (if (showCrops) 4 else 0) or
            (if (showTrees) 8 else 0) or
            (if (showMachines) 16 else 0)
}

data class RenderedFarmPixelBuffer(
    val pixels: IntArray,
    val widthPx: Int,
    val heightPx: Int,
    val mapCols: Int,
    val mapRows: Int,
    val tilePx: Int
)

/**
 * Pure-Kotlin offscreen Stardew Valley pixel-art farm map renderer.
 * Renders seasonal terrain, vanilla water landmarks (strictly background only),
 * tiled tilled soil + crop sprouts/harvest crowns, fruit trees, outdoor machines,
 * and architectural pixel-art farm buildings into a single cached pixel buffer.
 */
object FarmPixelMapRenderer {

    const val TILE_PX = 8
    private val renderedMapCache = LruCache<String, Pair<RenderedFarmPixelBuffer, ImageBitmap>>(6)

    fun clearRenderCache() {
        renderedMapCache.evictAll()
    }

    fun computeDimensions(snapshot: FarmSnapshot): Pair<Int, Int> {
        val farmLoc = snapshot.farmLocation
        val crops = farmLoc?.crops.orEmpty()
        val trees = farmLoc?.fruitTrees.orEmpty()
        val machines = farmLoc?.machines.orEmpty()
        val maxBCol = snapshot.buildings.maxOfOrNull { it.tileX + it.tilesWide } ?: 0
        val maxCCol = crops.maxOfOrNull { it.x + 1 } ?: 0
        val maxTCol = trees.maxOfOrNull { it.x + 1 } ?: 0
        val maxMCol = machines.maxOfOrNull { it.x + 1 } ?: 0
        val cols = max(snapshot.farmType.mapWidth, max(max(maxBCol, maxCCol), max(maxTCol, maxMCol)) + 2)
            .coerceIn(60, 140)

        val maxBRow = snapshot.buildings.maxOfOrNull { it.tileY + it.tilesHigh } ?: 0
        val maxCRow = crops.maxOfOrNull { it.y + 1 } ?: 0
        val maxTRow = trees.maxOfOrNull { it.y + 1 } ?: 0
        val maxMRow = machines.maxOfOrNull { it.y + 1 } ?: 0
        val rows = max(snapshot.farmType.mapHeight, max(max(maxBRow, maxCRow), max(maxTRow, maxMRow)) + 2)
            .coerceIn(50, 120)

        return cols to rows
    }

    fun renderPixelBuffer(
        snapshot: FarmSnapshot,
        layers: FarmMapLayerFlags = FarmMapLayerFlags()
    ): RenderedFarmPixelBuffer {
        val (cols, rows) = computeDimensions(snapshot)
        val w = cols * TILE_PX
        val h = rows * TILE_PX
        val buf = IntArray(w * h)

        val canvas = PixelCanvas(buf, w, h)
        drawTerrainBackground(canvas, snapshot, cols, rows)

        val farmLoc = snapshot.farmLocation
        if (farmLoc != null) {
            if (layers.showCrops) {
                for (crop in farmLoc.crops) {
                    if (crop.x in 0 until cols && crop.y in 0 until rows) {
                        drawCropTile(canvas, crop.x * TILE_PX, crop.y * TILE_PX, crop.status)
                    }
                }
            }
            if (layers.showTrees) {
                for (tree in farmLoc.fruitTrees) {
                    if (tree.x in 0 until cols && tree.y in 0 until rows) {
                        drawFruitTree(
                            canvas,
                            tree.x * TILE_PX,
                            tree.y * TILE_PX,
                            snapshot.season,
                            tree.fruitsOnTree > 0
                        )
                    }
                }
            }
            if (layers.showMachines) {
                for (m in farmLoc.machines) {
                    if (m.x in 0 until cols && m.y in 0 until rows) {
                        drawOutdoorMachine(
                            canvas,
                            m.x * TILE_PX,
                            m.y * TILE_PX,
                            m.machineName,
                            m.readyForHarvest == true,
                            m.isStateUnknown
                        )
                    }
                }
            }
        }

        // Draw buildings sorted top-to-bottom for authentic Stardew overlap depth
        val sortedBuildings = snapshot.buildings.sortedBy { it.tileY + it.tilesHigh }
        for (b in sortedBuildings) {
            val visible = if (b.isAnimalBuilding) layers.showAnimalBuildings else layers.showBuildings
            if (!visible) continue
            val interiorReady = snapshot.locationById(b.interiorLocationId)?.machines
                ?.any { it.readyForHarvest == true } == true
            drawBuilding(canvas, b, interiorReady)
        }

        return RenderedFarmPixelBuffer(
            pixels = buf,
            widthPx = w,
            heightPx = h,
            mapCols = cols,
            mapRows = rows,
            tilePx = TILE_PX
        )
    }

    fun renderImageBitmap(
        snapshot: FarmSnapshot,
        layers: FarmMapLayerFlags = FarmMapLayerFlags()
    ): Pair<RenderedFarmPixelBuffer, ImageBitmap> {
        val cacheKey = "${snapshot.sourceSha256}:${snapshot.farmType}:${snapshot.season}:${layers.mask}"
        renderedMapCache.get(cacheKey)?.let { return it }
        val rendered = renderPixelBuffer(snapshot, layers)
        val bmp = Bitmap.createBitmap(rendered.widthPx, rendered.heightPx, Bitmap.Config.ARGB_8888)
        bmp.setPixels(rendered.pixels, 0, rendered.widthPx, 0, 0, rendered.widthPx, rendered.heightPx)
        val pair = rendered to bmp.asImageBitmap()
        renderedMapCache.put(cacheKey, pair)
        return pair
    }

    private class PixelCanvas(val pixels: IntArray, val w: Int, val h: Int) {
        fun set(x: Int, y: Int, argb: Int) {
            if (x in 0 until w && y in 0 until h) {
                pixels[y * w + x] = argb
            }
        }

        fun fillRect(x: Int, y: Int, rw: Int, rh: Int, argb: Int) {
            val x0 = x.coerceIn(0, w)
            val y0 = y.coerceIn(0, h)
            val x1 = (x + rw).coerceIn(0, w)
            val y1 = (y + rh).coerceIn(0, h)
            for (py in y0 until y1) {
                val rowStart = py * w
                for (px in x0 until x1) {
                    pixels[rowStart + px] = argb
                }
            }
        }

        fun strokeRect(x: Int, y: Int, rw: Int, rh: Int, argb: Int) {
            if (rw <= 0 || rh <= 0) return
            fillRect(x, y, rw, 1, argb)
            fillRect(x, y + rh - 1, rw, 1, argb)
            fillRect(x, y, 1, rh, argb)
            fillRect(x + rw - 1, y, 1, rh, argb)
        }
    }

    private fun drawTerrainBackground(c: PixelCanvas, snap: FarmSnapshot, cols: Int, rows: Int) {
        if (!snap.farmType.isVanillaTemplate) {
            // Generic coordinate sandbox for custom/unknown farms (no fake vanilla landmarks!)
            c.fillRect(0, 0, c.w, c.h, 0xFFE5D4A8.toInt())
            for (ty in 0 until rows) {
                for (tx in 0 until cols) {
                    val checker = if ((tx + ty) % 2 == 0) 0xFFE8D8AE.toInt() else 0xFFDFCC9E.toInt()
                    c.fillRect(tx * TILE_PX, ty * TILE_PX, TILE_PX, TILE_PX, checker)
                }
            }
            for (gx in 0..cols step 10) c.fillRect(gx * TILE_PX, 0, 1, c.h, 0xFFBEA776.toInt())
            for (gy in 0..rows step 10) c.fillRect(0, gy * TILE_PX, c.w, 1, 0xFFBEA776.toInt())
            return
        }

        // Seasonal Stardew grass/dirt/snow base palette
        val (baseGround, altGround, tuftColor, accentDot) = when (snap.season) {
            0 -> intArrayOf(0xFF7CB848.toInt(), 0xFF74AF42.toInt(), 0xFF609A34.toInt(), 0xFFFFD4E5.toInt())
            1 -> intArrayOf(0xFF88BA44.toInt(), 0xFF7EB03D.toInt(), 0xFF689830.toInt(), 0xFFFFE56B.toInt())
            2 -> intArrayOf(0xFFC88B3A.toInt(), 0xFFBE8134.toInt(), 0xFFA46825.toInt(), 0xFFE65C2E.toInt())
            else -> intArrayOf(0xFFE4EEF5.toInt(), 0xFFD9E6F0.toInt(), 0xFFB8CCE0.toInt(), 0xFFFFFFFF.toInt())
        }
        val dirtGround = when (snap.season) {
            3 -> 0xFFC5D5E2.toInt()
            2 -> 0xFFD29B4D.toInt()
            else -> 0xFFD9A95B.toInt()
        }

        // Fill meadow base with organic Stardew-style tiled grass texture
        c.fillRect(0, 0, c.w, c.h, baseGround)
        for (ty in 0 until rows) {
            for (tx in 0 until cols) {
                val hash = (tx * 73 + ty * 151 + tx * ty * 7) and 31
                val px = tx * TILE_PX
                val py = ty * TILE_PX
                if (hash < 10) {
                    c.fillRect(px, py, TILE_PX, TILE_PX, altGround)
                }
                if (hash == 2 || hash == 17) {
                    // Subtle 2px grass tuft
                    c.set(px + 2, py + 4, tuftColor)
                    c.set(px + 3, py + 3, tuftColor)
                    c.set(px + 4, py + 4, tuftColor)
                } else if (hash == 29) {
                    // Occasional seasonal blossom/leaf/snow sparkle
                    c.fillRect(px + 3, py + 3, 2, 2, accentDot)
                }
            }
        }

        // Beach farm sandy central terrain
        if (snap.farmType == FarmType.BEACH) {
            c.fillRect(6 * TILE_PX, 10 * TILE_PX, (cols - 12) * TILE_PX, (rows - 16) * TILE_PX, dirtGround)
        }

        // Subtle perimeter woodland border
        val borderTree = when (snap.season) {
            2 -> 0xFF8C461A.toInt()
            3 -> 0xFF7B95AB.toInt()
            else -> 0xFF3E7026.toInt()
        }
        c.fillRect(0, 0, c.w, TILE_PX * 2, borderTree)
        c.fillRect(0, c.h - TILE_PX * 2, c.w, TILE_PX * 2, borderTree)
        c.fillRect(0, 0, TILE_PX * 2, c.h, borderTree)
        c.fillRect(c.w - TILE_PX * 2, 0, TILE_PX * 2, c.h, borderTree)

        // Authentic vanilla farm water landmarks (background silhouettes only)
        val waterRim = 0xFF8A673D.toInt()
        val waterDeep = if (snap.season == 3) 0xFF5D9AC2.toInt() else 0xFF3182B8.toInt()
        val waterLight = if (snap.season == 3) 0xFF9AC9E8.toInt() else 0xFF5FB4E8.toInt()

        fun drawWaterBasin(tx: Int, ty: Int, tw: Int, th: Int) {
            val x = tx * TILE_PX
            val y = ty * TILE_PX
            val rw = tw * TILE_PX
            val rh = th * TILE_PX
            c.fillRect(x - 2, y - 2, rw + 4, rh + 4, waterRim)
            c.fillRect(x, y, rw, rh, waterDeep)
            c.fillRect(x + 2, y + 2, rw - 4, 2, waterLight)
            // Pixel water ripples
            var ry = y + 6
            while (ry < y + rh - 4) {
                var rx = x + 4 + ((ry * 3) % 10)
                while (rx < x + rw - 8) {
                    c.fillRect(rx, ry, 4, 1, waterLight)
                    rx += 14
                }
                ry += 7
            }
        }

        when (snap.farmType) {
            FarmType.STANDARD -> {
                drawWaterBasin(70, 29, 6, 6) // Small northeast pond
                drawWaterBasin(28, 51, 17, 10) // Iconic south lake
            }
            FarmType.FOREST -> {
                drawWaterBasin(22, 46, 13, 11)
                drawWaterBasin(52, 49, 10, 7)
            }
            FarmType.RIVERLAND -> {
                drawWaterBasin(14, 18, 8, 36)
                drawWaterBasin(36, 22, 9, 32)
                drawWaterBasin(20, 42, 34, 8)
            }
            FarmType.HILL_TOP -> {
                drawWaterBasin(10, 44, 28, 7)
                drawWaterBasin(32, 32, 6, 24)
            }
            FarmType.BEACH -> {
                drawWaterBasin(2, 2, cols - 4, 5)
                drawWaterBasin(2, rows - 7, cols - 4, 5)
                drawWaterBasin(2, 2, 5, rows - 4)
            }
            FarmType.FOUR_CORNERS -> {
                drawWaterBasin(52, 48, 12, 9)
                drawWaterBasin(10, 24, 6, 5)
            }
            FarmType.MEADOWLANDS -> {
                drawWaterBasin(12, 20, 6, 28)
                drawWaterBasin(12, 46, 22, 6)
            }
            FarmType.WILDERNESS -> {
                drawWaterBasin(24, 34, 14, 11)
            }
            FarmType.CUSTOM_OR_UNKNOWN -> Unit
        }
    }

    private fun drawCropTile(c: PixelCanvas, x: Int, y: Int, status: CropStatus) {
        val soilRim = 0xFF6B4726.toInt()
        val soilFill = when (status) {
            CropStatus.GROWING_WATERED -> 0xFF7A4B28.toInt()
            CropStatus.READY -> 0xFF8C5A2E.toInt()
            CropStatus.DEAD -> 0xFF69594A.toInt()
            else -> 0xFFB07E4A.toInt()
        }
        val furrow = when (status) {
            CropStatus.GROWING_WATERED -> 0xFF5D371B.toInt()
            else -> 0xFF8C6034.toInt()
        }
        // 8x8 tilled plot with crisp soil rim & horizontal furrows
        c.fillRect(x, y, TILE_PX, TILE_PX, soilFill)
        c.strokeRect(x, y, TILE_PX, TILE_PX, soilRim)
        c.fillRect(x + 1, y + 2, TILE_PX - 2, 1, furrow)
        c.fillRect(x + 1, y + 5, TILE_PX - 2, 1, furrow)

        when (status) {
            CropStatus.READY -> {
                // Lush green base + bright golden harvest crown
                c.fillRect(x + 2, y + 4, 4, 2, 0xFF3E8E28.toInt())
                c.fillRect(x + 2, y + 1, 4, 3, 0xFFFFD83B.toInt())
                c.fillRect(x + 3, y + 2, 2, 1, 0xFFFFF8B0.toInt())
            }
            CropStatus.GROWING_WATERED -> {
                // Healthy bright green sprout
                c.fillRect(x + 2, y + 2, 4, 4, 0xFF3AA636.toInt())
                c.fillRect(x + 3, y + 2, 2, 2, 0xFF7BE05A.toInt())
            }
            CropStatus.GROWING_DRY -> {
                // Smaller olive-green sprout over dry tilled soil
                c.fillRect(x + 3, y + 3, 2, 2, 0xFF5E9C3A.toInt())
                c.set(x + 2, y + 4, 0xFF457A28.toInt())
                c.set(x + 5, y + 4, 0xFF457A28.toInt())
            }
            CropStatus.DEAD -> {
                // Withered gray-brown twig
                c.set(x + 3, y + 5, 0xFF3A302A.toInt())
                c.set(x + 4, y + 4, 0xFF3A302A.toInt())
                c.set(x + 2, y + 3, 0xFF4F433C.toInt())
                c.set(x + 5, y + 3, 0xFF4F433C.toInt())
            }
            CropStatus.UNKNOWN -> {
                c.fillRect(x + 2, y + 2, 4, 4, 0xFF9E5CC4.toInt())
                c.fillRect(x + 3, y + 3, 2, 2, 0xFFE5C4FF.toInt())
            }
        }
    }

    private fun drawFruitTree(c: PixelCanvas, x: Int, y: Int, season: Int, hasFruit: Boolean) {
        val canopyDark = when (season) {
            2 -> 0xFF9E3B16.toInt()
            3 -> 0xFF7090A8.toInt()
            else -> 0xFF28641F.toInt()
        }
        val canopyMid = when (season) {
            2 -> 0xFFD96420.toInt()
            3 -> 0xFFA2C2D8.toInt()
            else -> 0xFF439432.toInt()
        }
        val canopyLight = when (season) {
            2 -> 0xFFF59D3B.toInt()
            3 -> 0xFFD8ECF8.toInt()
            else -> 0xFF78C850.toInt()
        }
        // Trunk & shadow
        c.fillRect(x + 2, y + 6, 4, 3, 0xFF5B3618.toInt())
        // Rounded pixel canopy
        c.fillRect(x, y - 1, 8, 7, canopyDark)
        c.fillRect(x + 1, y - 2, 6, 7, canopyMid)
        c.fillRect(x + 2, y - 1, 3, 3, canopyLight)
        if (hasFruit) {
            c.fillRect(x + 1, y + 2, 2, 2, 0xFFFF5238.toInt())
            c.fillRect(x + 5, y + 1, 2, 2, 0xFFFF8C24.toInt())
        }
    }

    private fun drawOutdoorMachine(
        c: PixelCanvas,
        x: Int,
        y: Int,
        machineName: String,
        ready: Boolean,
        unknown: Boolean
    ) {
        val lower = machineName.lowercase(Locale.ROOT)
        val outline = 0xFF3D1A08.toInt()
        val body = when {
            unknown -> 0xFF8C52B5.toInt()
            lower.contains("furnace") -> 0xFFB85432.toInt()
            lower.contains("tapper") -> 0xFF966238.toInt()
            lower.contains("keg") || lower.contains("cask") -> 0xFFC27C36.toInt()
            lower.contains("lightning") -> 0xFF6B8599.toInt()
            lower.contains("bee") -> 0xFFE6B538.toInt()
            lower.contains("crystal") -> 0xFF4B9CE0.toInt()
            else -> 0xFFB8743B.toInt()
        }
        val topHighlight = when {
            ready -> 0xFFFFEE4A.toInt()
            lower.contains("furnace") -> 0xFFFF9638.toInt()
            else -> 0xFFE8B46E.toInt()
        }
        c.fillRect(x + 1, y + 1, 6, 6, body)
        c.strokeRect(x + 1, y + 1, 6, 6, outline)
        c.fillRect(x + 2, y + 2, 4, 2, topHighlight)
        if (ready) {
            // Bright floating gold ready glint above machine
            c.fillRect(x + 2, y - 2, 4, 3, 0xFFFFE03B.toInt())
            c.set(x + 3, y - 1, 0xFFFFFFFF.toInt())
        }
    }

    private fun drawBuilding(c: PixelCanvas, b: FarmBuildingSnapshot, interiorHasReady: Boolean) {
        val x = b.tileX * TILE_PX
        val y = b.tileY * TILE_PX
        val w = b.tilesWide * TILE_PX
        val h = b.tilesHigh * TILE_PX
        val lower = b.buildingType.lowercase(Locale.ROOT)
        val outline = 0xFF3D1A08.toInt()
        val shadow = 0x55241208

        // Soft pixel drop shadow beneath building
        c.fillRect(x + 2, y + h, w - 1, 2, shadow)

        when {
            lower.contains("farmhouse") -> {
                drawPitchedRoofBuilding(
                    c, x, y, w, h,
                    roofMain = 0xFFB84428.toInt(),
                    roofLight = 0xFFD9643C.toInt(),
                    roofTrim = 0xFF7D2A16.toInt(),
                    wallColor = 0xFFF4D59E.toInt(),
                    doorColor = 0xFF7A421E.toInt(),
                    windowColor = 0xFF72C6E8.toInt()
                )
                // Chimney on upper-right roof
                c.fillRect(x + w - 12, y - 3, 6, 8, 0xFF9C543A.toInt())
                c.strokeRect(x + w - 12, y - 3, 6, 8, outline)
            }

            b.locationKind == LocationKind.GREENHOUSE || lower.contains("greenhouse") -> {
                // Iconic glass-paned greenhouse
                val roofH = (h * 5) / 9
                c.fillRect(x, y, w, h, 0xFF9E6B3B.toInt())
                c.fillRect(x + 1, y + 1, w - 2, roofH, 0xFF5DC4D9.toInt())
                c.fillRect(x + 2, y + 2, w - 4, 3, 0xFFAEEBF7.toInt())
                // Diagonal glass shine + vertical white mullions
                var mx = x + 6
                while (mx < x + w - 4) {
                    c.fillRect(mx, y + 1, 1, roofH + 4, 0xFFE6FAFF.toInt())
                    mx += 8
                }
                c.fillRect(x + 1, y + roofH / 2, w - 2, 1, 0xFFE6FAFF.toInt())
                c.fillRect(x + 2, y + roofH + 2, w - 4, h - roofH - 3, 0xFFD8B078.toInt())
                // Glass entrance door
                val dw = 8.coerceAtMost(w / 3)
                c.fillRect(x + (w - dw) / 2, y + h - 9, dw, 8, 0xFF4298AD.toInt())
                c.strokeRect(x, y, w, h, outline)
            }

            b.locationKind == LocationKind.COOP || b.locationKind == LocationKind.BARN -> {
                // Iconic Stardew crimson red barn / coop with cream trim
                drawPitchedRoofBuilding(
                    c, x, y, w, h,
                    roofMain = 0xFF9C2E28.toInt(),
                    roofLight = 0xFFC84638.toInt(),
                    roofTrim = 0xFFFFEBC2.toInt(),
                    wallColor = 0xFFB83E30.toInt(),
                    doorColor = 0xFF6B2A18.toInt(),
                    windowColor = 0xFFFFE8A3.toInt()
                )
            }

            b.locationKind == LocationKind.SHED || b.locationKind == LocationKind.BIG_SHED -> {
                drawPitchedRoofBuilding(
                    c, x, y, w, h,
                    roofMain = 0xFF7D5233.toInt(),
                    roofLight = 0xFFA87248.toInt(),
                    roofTrim = 0xFF59341C.toInt(),
                    wallColor = 0xFFD49A5E.toInt(),
                    doorColor = 0xFF6E3F1C.toInt(),
                    windowColor = 0xFF88CCE0.toInt()
                )
            }

            b.locationKind == LocationKind.FISH_POND -> {
                // Stone-rimmed sparkling fish pond
                c.fillRect(x, y, w, h, 0xFF8C857A.toInt())
                c.strokeRect(x, y, w, h, outline)
                c.fillRect(x + 4, y + 4, w - 8, h - 8, 0xFF287AB5.toInt())
                c.fillRect(x + 6, y + 6, w - 12, 2, 0xFF70C8F5.toInt())
                c.fillRect(x + w / 2 - 3, y + h / 2, 6, 2, 0xFFB8E8FF.toInt())
            }

            lower.contains("silo") -> {
                c.fillRect(x + 2, y + 6, w - 4, h - 6, 0xFFB04A36.toInt())
                c.fillRect(x + 1, y, w - 2, 7, 0xFF4D7EA8.toInt())
                c.fillRect(x + 3, y + 1, w - 8, 2, 0xFF88BCE6.toInt())
                c.strokeRect(x + 1, y, w - 2, h, outline)
            }

            lower.contains("gold clock") -> {
                c.fillRect(x + 1, y, w - 2, h, 0xFFE6B428.toInt())
                c.fillRect(x + 4, y + 4, w - 8, (h / 2).coerceAtLeast(6), 0xFFFFF5D0.toInt())
                c.strokeRect(x + 1, y, w - 2, h, outline)
            }

            lower.contains("obelisk") -> {
                val spireColor = when {
                    lower.contains("earth") -> 0xFF4D8A46.toInt()
                    lower.contains("water") -> 0xFF3B85BA.toInt()
                    lower.contains("desert") -> 0xFFD99A3B.toInt()
                    else -> 0xFF8A4DB8.toInt()
                }
                c.fillRect(x + 2, y, w - 4, h, spireColor)
                c.fillRect(x + 4, y + 2, 2, h - 4, 0x80FFFFFF.toInt())
                c.strokeRect(x + 2, y, w - 4, h, outline)
            }

            lower.contains("shipping bin") -> {
                c.fillRect(x, y, w, h, 0xFFA86428.toInt())
                c.fillRect(x + 1, y + 1, w - 2, 2, 0xFFE09A4A.toInt())
                c.strokeRect(x, y, w, h, outline)
            }

            lower.contains("pet bowl") -> {
                c.fillRect(x + 2, y + 2, w - 4, h - 4, 0xFF9E6B3B.toInt())
                c.fillRect(x + 4, y + 4, w - 8, h - 8, 0xFF48A4D8.toInt())
                c.strokeRect(x + 2, y + 2, w - 4, h - 4, outline)
            }

            else -> {
                drawPitchedRoofBuilding(
                    c, x, y, w, h,
                    roofMain = 0xFF8C6239.toInt(),
                    roofLight = 0xFFB88856.toInt(),
                    roofTrim = 0xFF5B3A1E.toInt(),
                    wallColor = 0xFFE3C288.toInt(),
                    doorColor = 0xFF6B3D1C.toInt(),
                    windowColor = 0xFF8CCAE0.toInt()
                )
            }
        }

        // Bright golden indicator dot on top-right corner if interior machines are ready!
        if (interiorHasReady) {
            c.fillRect(x + w - 7, y - 2, 6, 6, 0xFF3D1A08.toInt())
            c.fillRect(x + w - 6, y - 1, 4, 4, 0xFFFFE440.toInt())
        }
    }

    private fun drawPitchedRoofBuilding(
        c: PixelCanvas,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        roofMain: Int,
        roofLight: Int,
        roofTrim: Int,
        wallColor: Int,
        doorColor: Int,
        windowColor: Int
    ) {
        val outline = 0xFF3D1A08.toInt()
        val roofH = ((h * 5) / 9).coerceAtLeast(6)
        // Lower wall
        c.fillRect(x + 1, y + roofH, w - 2, h - roofH, wallColor)
        // Upper roof with shingle bands
        c.fillRect(x, y, w, roofH, roofMain)
        c.fillRect(x + 2, y + 1, w - 4, 2, roofLight)
        var sy = y + 4
        while (sy < y + roofH - 2) {
            c.fillRect(x + 1, sy, w - 2, 1, roofTrim)
            sy += 3
        }
        // Eave trim line
        c.fillRect(x, y + roofH - 1, w, 2, roofTrim)

        // Door + optional windows if wide enough
        val doorW = (w / 5).coerceIn(4, 10)
        val doorH = (h - roofH - 2).coerceIn(4, 10)
        val doorX = x + (w - doorW) / 2
        val doorY = y + h - doorH - 1
        c.fillRect(doorX, doorY, doorW, doorH, doorColor)
        if (w >= 32 && h - roofH >= 8) {
            val winY = y + roofH + 2
            c.fillRect(x + 5, winY, 5, 5, windowColor)
            c.strokeRect(x + 5, winY, 5, 5, outline)
            c.fillRect(x + w - 10, winY, 5, 5, windowColor)
            c.strokeRect(x + w - 10, winY, 5, 5, outline)
        }
        c.strokeRect(x, y, w, h, outline)
    }
}
