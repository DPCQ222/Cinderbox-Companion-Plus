package com.sdvsync.saves.assets

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.logging.AppLogger
import com.sdvsync.saves.FarmerAppearance
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

/**
 * Runtime loader and in-memory cache for official Stardew Valley `.xnb` textures
 * located in the user's own installed Cinderbox `GameFiles/Content/` directory.
 *
 * Zero copyrighted assets are bundled in the APK; when game files are absent,
 * every loader returns `null` so callers cleanly fall back to built-in vector/pixel art.
 */
object OfficialGameAssets {

    private val rawTextureCache = LruCache<String, XnbTexture>(12)
    private val missingPaths = ConcurrentHashMap.newKeySet<String>()
    private val farmerBitmapCache = ConcurrentHashMap<FarmerAppearance, ImageBitmap>()
    private val itemBitmapCache = ConcurrentHashMap<String, ImageBitmap>()
    private val craftableBitmapCache = ConcurrentHashMap<Int, ImageBitmap>()
    private val animalBitmapCache = ConcurrentHashMap<String, ImageBitmap>()
    private val portraitBitmapCache = ConcurrentHashMap<String, ImageBitmap>()
    private val junimoBitmapCache = ConcurrentHashMap<Long, ImageBitmap>()

    private val OFFICIAL_SDV_PACKAGES = listOf(
        "com.chucklefish.stardewvalley",
        "com.chucklefish.stardewvalleysamsung"
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedContentDir: File? = null

    @Volatile
    private var cachedContentApkPath: String? = null

    @Volatile
    private var probedContentApk: Boolean = false

    @Volatile
    private var cachedGoldCoin: ImageBitmap? = null

    @Volatile
    private var cachedClock: ImageBitmap? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun resolveContentDir(): File? {
        cachedContentDir?.takeIf { it.isDirectory }?.let { return it }
        val candidates = listOf(
            File(CinderboxPaths.GAME_FILES_DIR, "Content"),
            File(CinderboxPaths.LEGACY_GAME_FILES_DIR, "Content"),
            File(CinderboxPaths.ROOT_DIR, "Content")
        )
        val found = candidates.firstOrNull { it.isDirectory && File(it, "Characters").isDirectory }
        if (found != null) {
            cachedContentDir = found
            AppLogger.d("OfficialGameAssets", "Resolved Stardew Content dir: ${found.absolutePath}")
        }
        return found
    }

    /**
     * Locate the installed official Android Stardew Valley APK (including Play Store
     * `split_content.apk`) that contains `assets/Content/` for read-only `.xnb` sprite loading.
     */
    private fun resolveContentApkPath(): String? {
        cachedContentApkPath?.let { path ->
            if (File(path).isFile) return path
        }
        if (probedContentApk) return null
        val ctx = appContext ?: return null
        probedContentApk = true
        return try {
            val appInfo = OFFICIAL_SDV_PACKAGES.firstNotNullOfOrNull { pkg ->
                runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
            } ?: return null
            val candidates = buildList {
                appInfo.splitSourceDirs?.let { splits ->
                    // Prefer split_content.apk first so we find assets/Content immediately
                    addAll(splits.sortedByDescending { it.contains("content", ignoreCase = true) })
                }
                if (!appInfo.sourceDir.isNullOrBlank()) {
                    add(appInfo.sourceDir)
                }
            }
            for (apkPath in candidates) {
                val apkFile = File(apkPath)
                if (!apkFile.isFile || !apkFile.canRead()) continue
                val hasContent = try {
                    ZipFile(apkFile).use { zip ->
                        zip.getEntry("assets/Content/Characters/Junimo.xnb") != null ||
                            zip.getEntry("assets/Content/Maps/springobjects.xnb") != null
                    }
                } catch (_: Exception) {
                    false
                }
                if (hasContent) {
                    cachedContentApkPath = apkPath
                    AppLogger.i("OfficialGameAssets", "Resolved official Stardew APK assets: $apkPath")
                    return apkPath
                }
            }
            null
        } catch (e: Exception) {
            AppLogger.d("OfficialGameAssets", "Official Stardew Valley APK not found: ${e.message}")
            null
        }
    }

    fun clearCache() {
        cachedContentDir = null
        cachedContentApkPath = null
        probedContentApk = false
        rawTextureCache.evictAll()
        missingPaths.clear()
        farmerBitmapCache.clear()
        itemBitmapCache.clear()
        craftableBitmapCache.clear()
        animalBitmapCache.clear()
        portraitBitmapCache.clear()
        junimoBitmapCache.clear()
        cachedGoldCoin = null
        cachedClock = null
    }

    /**
     * Release heavy raw RGBA sprite-sheet caches under memory pressure or when :game starts.
     */
    fun trimMemory() {
        rawTextureCache.evictAll()
        if (itemBitmapCache.size > 128) itemBitmapCache.clear()
        if (craftableBitmapCache.size > 128) craftableBitmapCache.clear()
        if (portraitBitmapCache.size > 48) portraitBitmapCache.clear()
    }

    private fun loadRawTexture(relativePath: String): XnbTexture? {
        rawTextureCache.get(relativePath)?.let { return it }
        if (relativePath in missingPaths) return null

        val normalized = relativePath.replace('\\', '/').trimStart('/')
        var decoded: XnbTexture? = resolveContentDir()?.let { contentDir ->
            XnbTextureReader.readTexture(File(contentDir, normalized))
        }

        if (decoded == null) {
            val apkPath = resolveContentApkPath()
            if (apkPath != null) {
                decoded = try {
                    ZipFile(apkPath).use { zip ->
                        val entry = zip.getEntry("assets/Content/$normalized")
                        if (entry != null) {
                            zip.getInputStream(entry).use { input ->
                                XnbTextureReader.readTexture(input.readBytes())
                            }
                        } else {
                            null
                        }
                    }
                } catch (e: Exception) {
                    AppLogger.w("OfficialGameAssets", "Failed to read $normalized from APK", e)
                    null
                }
            }
        }

        if (decoded != null) {
            rawTextureCache.put(relativePath, decoded)
        } else {
            missingPaths.add(relativePath)
        }
        return decoded
    }

    fun getCachedFarmerSprite(appearance: FarmerAppearance): ImageBitmap? = farmerBitmapCache[appearance]

    fun getCachedGoldCoin(): ImageBitmap? = cachedGoldCoin

    fun getCachedClock(): ImageBitmap? = cachedClock

    fun getCachedItemSprite(rawItemId: String): ImageBitmap? {
        val clean = rawItemId.trim().removePrefix("(O)").trim()
        return if (clean.isEmpty()) null else itemBitmapCache[clean]
    }

    fun getCachedCraftableSprite(tileIndex: Int): ImageBitmap? =
        if (tileIndex < 0) null else craftableBitmapCache[tileIndex]

    fun getCachedAnimalSprite(rawAnimalType: String): ImageBitmap? {
        val clean = rawAnimalType.trim()
        return if (clean.isEmpty()) null else animalBitmapCache[clean]
    }

    fun getCachedNpcPortrait(npcName: String): ImageBitmap? {
        val clean = npcName.trim()
        return if (clean.isEmpty()) null else portraitBitmapCache[clean]
    }

    /**
     * Compose the exact 1:1 official 16x32 standing farmer sprite (padded to 24x36 for hats).
     */
    fun loadFarmerSprite(appearance: FarmerAppearance): ImageBitmap? {
        farmerBitmapCache[appearance]?.let { return it }
        val basePath = if (appearance.isMale) {
            "Characters/Farmer/farmer_base.xnb"
        } else {
            "Characters/Farmer/farmer_girl_base.xnb"
        }
        val baseTex = loadRawTexture(basePath) ?: return null

        val bundle = OfficialFarmerRenderer.FarmerSheetBundle(
            baseSheet = baseTex,
            skinColors = loadRawTexture("Characters/Farmer/skinColors.xnb"),
            shoeColors = loadRawTexture("Characters/Farmer/shoeColors.xnb"),
            pantsSheet = loadRawTexture("Characters/Farmer/pants.xnb"),
            shirtsSheet = loadRawTexture("Characters/Farmer/shirts.xnb"),
            accessoriesSheet = loadRawTexture("Characters/Farmer/accessories.xnb"),
            hairstylesSheet = loadRawTexture("Characters/Farmer/hairstyles.xnb"),
            hairstyles2Sheet = loadRawTexture("Characters/Farmer/hairstyles2.xnb"),
            hatsSheet = loadRawTexture("Characters/Farmer/hats.xnb")
        )
        val composed = OfficialFarmerRenderer.composeStandingFarmer(appearance, bundle)
        val img = toImageBitmap(composed.pixels, composed.width, composed.height)
        farmerBitmapCache[appearance] = img
        return img
    }

    /**
     * Load the official Stardew Valley Junimo sprite (`Characters/Junimo.xnb`, frame 0, 16x16),
     * tinted with the requested seasonal Junimo color.
     */
    fun getCachedJunimoSprite(tintArgb: Int = 0xFF6CD645.toInt(), frameIndex: Int = 0): ImageBitmap? {
        val safeFrame = frameIndex.coerceIn(0, 7)
        val cacheKey = (tintArgb.toLong() shl 4) or safeFrame.toLong()
        return junimoBitmapCache[cacheKey]
    }

    fun loadJunimoSprite(tintArgb: Int = 0xFF6CD645.toInt(), frameIndex: Int = 0): ImageBitmap? {
        val safeFrame = frameIndex.coerceIn(0, 7)
        val cacheKey = (tintArgb.toLong() shl 4) or safeFrame.toLong()
        junimoBitmapCache[cacheKey]?.let { return it }
        val tex = loadRawTexture("Characters/Junimo.xnb") ?: return null
        val srcX = (safeFrame * 16).takeIf { it + 16 <= tex.width } ?: 0
        val crop = cropPixels(tex, srcX, 0, 16, 16, tintArgb) ?: return null
        val img = toImageBitmap(crop, 16, 16)
        junimoBitmapCache[cacheKey] = img
        return img
    }

    /**
     * Load an official 16x16 item sprite from `Maps/springobjects.xnb` by numeric object ID.
     */
    fun loadItemSprite(rawItemId: String): ImageBitmap? {
        val clean = rawItemId.trim().removePrefix("(O)").trim()
        if (clean.isEmpty()) return null
        itemBitmapCache[clean]?.let { return it }
        val id = clean.toIntOrNull() ?: return null
        if (id < 0) return null

        val sheet = loadRawTexture("Maps/springobjects.xnb") ?: return null
        val cols = (sheet.width / 16).coerceAtLeast(1)
        val sx = (id % cols) * 16
        val sy = (id / cols) * 16
        val crop = cropPixels(sheet, sx, sy, 16, 16) ?: return null
        val img = toImageBitmap(crop, 16, 16)
        itemBitmapCache[clean] = img
        return img
    }

    /**
     * Load an official 16x32 big-craftable sprite from `TileSheets/Craftables.xnb` by tile index.
     */
    fun loadCraftableSprite(tileIndex: Int): ImageBitmap? {
        if (tileIndex < 0) return null
        craftableBitmapCache[tileIndex]?.let { return it }
        val sheet = loadRawTexture("TileSheets/Craftables.xnb") ?: return null
        val cols = (sheet.width / 16).coerceAtLeast(1)
        val sx = (tileIndex % cols) * 16
        val sy = (tileIndex / cols) * 32
        val crop = cropPixels(sheet, sx, sy, 16, 32) ?: return null
        val img = toImageBitmap(crop, 16, 32)
        craftableBitmapCache[tileIndex] = img
        return img
    }

    /**
     * Load an official farm animal sprite from `Animals/<AnimalType>.xnb` (facing-down idle frame).
     */
    fun loadAnimalSprite(rawAnimalType: String): ImageBitmap? {
        val clean = rawAnimalType.trim()
        if (clean.isEmpty()) return null
        animalBitmapCache[clean]?.let { return it }
        val tex = loadRawTexture("Animals/$clean.xnb")
            ?: loadRawTexture("Animals/${clean.replace(" ", "")}.xnb")
            ?: return null
        // Large barn animals (Cow/Goat/Sheep/Pig/Ostrich) are 32x32 cells (128px wide);
        // Coop animals (Chicken/Duck/Rabbit/Dinosaur) are 16x16 cells (64px wide).
        val cellSize = if (tex.width >= 128) 32 else 16
        val crop = cropPixels(tex, 0, 0, cellSize, cellSize) ?: return null
        val img = toImageBitmap(crop, cellSize, cellSize)
        animalBitmapCache[clean] = img
        return img
    }

    /**
     * Load an official 64x64 neutral villager portrait from `Portraits/<NpcName>.xnb`.
     */
    fun loadNpcPortrait(npcName: String): ImageBitmap? {
        val clean = npcName.trim()
        if (clean.isEmpty()) return null
        portraitBitmapCache[clean]?.let { return it }
        val sheet = loadRawTexture("Portraits/$clean.xnb") ?: return null
        val size = minOf(64, sheet.width, sheet.height)
        if (size <= 0) return null
        val crop = cropPixels(sheet, 0, 0, size, size) ?: return null
        val img = toImageBitmap(crop, size, size)
        portraitBitmapCache[clean] = img
        return img
    }

    /**
     * Official Stardew LoadGameMenu gold coin icon (`LooseSprites/Cursors.xnb`, rect 193,373,9,9).
     */
    fun loadGoldCoinIcon(): ImageBitmap? {
        cachedGoldCoin?.let { return it }
        val cursors = loadRawTexture("LooseSprites/Cursors.xnb") ?: return null
        val crop = cropPixels(cursors, 193, 373, 9, 9) ?: return null
        return toImageBitmap(crop, 9, 9).also { cachedGoldCoin = it }
    }

    /**
     * Official Stardew LoadGameMenu playtime stopwatch icon (`LooseSprites/Cursors.xnb`, rect 434,475,9,9).
     */
    fun loadClockIcon(): ImageBitmap? {
        cachedClock?.let { return it }
        val cursors = loadRawTexture("LooseSprites/Cursors.xnb") ?: return null
        val crop = cropPixels(cursors, 434, 475, 9, 9) ?: return null
        return toImageBitmap(crop, 9, 9).also { cachedClock = it }
    }

    private fun cropPixels(src: XnbTexture, srcX: Int, srcY: Int, w: Int, h: Int, tintArgb: Int? = null): IntArray? {
        if (srcX < 0 || srcY < 0 || srcX + w > src.width || srcY + h > src.height) return null
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val rowOff = (srcY + y) * src.width + srcX
            val dstOff = y * w
            for (x in 0 until w) {
                val px = src.pixels[rowOff + x]
                out[dstOff + x] = if (tintArgb != null) {
                    OfficialFarmerRenderer.multiplyTint(px, tintArgb)
                } else {
                    px
                }
            }
        }
        return out
    }

    private fun toImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp.asImageBitmap()
    }
}
