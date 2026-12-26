package com.sdvsync.saves.assets

import com.sdvsync.saves.FarmerAppearance

/**
 * 1:1 pure-Kotlin pixel compositor matching Stardew Valley's `FarmerRenderer.cs`
 * for the Load-Game standing facing-down frame (`frame = 0, facingDirection = 2`).
 *
 * Reads the official sprite sheets (`farmer_base`, `farmer_girl_base`, `skinColors`,
 * `shoeColors`, `pants`, `shirts`, `accessories`, `hairstyles`, `hairstyles2`, `hats`)
 * from the user's installed Cinderbox `GameFiles/Content/Characters/Farmer/` directory.
 */
object OfficialFarmerRenderer {

    /** Output pixel canvas size (16x32 farmer centered with generous margin for tall/wide hats). */
    const val CANVAS_WIDTH = 24
    const val CANVAS_HEIGHT = 36
    private const val ORIGIN_X = 4
    private const val ORIGIN_Y = 4

    data class FarmerSheetBundle(
        val baseSheet: XnbTexture,
        val skinColors: XnbTexture?,
        val shoeColors: XnbTexture?,
        val pantsSheet: XnbTexture?,
        val shirtsSheet: XnbTexture?,
        val accessoriesSheet: XnbTexture?,
        val hairstylesSheet: XnbTexture?,
        val hairstyles2Sheet: XnbTexture?,
        val hatsSheet: XnbTexture?
    )

    /**
     * Compose the exact facing-down standing farmer sprite into a 24x36 straight-alpha ARGB array.
     */
    fun composeStandingFarmer(appearance: FarmerAppearance, sheets: FarmerSheetBundle): XnbTexture {
        val out = IntArray(CANVAS_WIDTH * CANVAS_HEIGHT)
        val base = sheets.baseSheet
        val femaleOffset = if (appearance.isMale) 0 else 1

        // 1. Build exact base-texture palette swap table (skin, shoes, eyes, sleeves)
        val swapMap = buildBaseRecolorMap(appearance, sheets)

        // 2. Draw base body frame (0, 0, 16, 32) with swapped skin/eyes/shoes/sleeves
        blitRegion(
            dst = out,
            src = base,
            srcX = 0,
            srcY = 0,
            w = 16,
            h = 32,
            dstX = ORIGIN_X,
            dstY = ORIGIN_Y,
            swapMap = swapMap
        )

        // 3. Draw pants / skirt layer (pants.xnb: 10 cols of 192x688; male=+0, female=+96)
        sheets.pantsSheet?.let { pantsTex ->
            val pantsIdx = appearance.resolvedPantsIndex().coerceAtLeast(0)
            val cols = (pantsTex.width / 192).coerceAtLeast(1)
            val blockX = (pantsIdx % cols) * 192
            val blockY = (pantsIdx / cols) * 688
            val genderShift = if (appearance.isMale) 0 else 96
            val srcX = blockX + genderShift
            val srcY = blockY
            if (srcX + 16 <= pantsTex.width && srcY + 32 <= pantsTex.height) {
                val tint = if (appearance.pantsDyeable) appearance.pantsColorArgb else null
                blitRegion(
                    dst = out,
                    src = pantsTex,
                    srcX = srcX,
                    srcY = srcY,
                    w = 16,
                    h = 32,
                    dstX = ORIGIN_X,
                    dstY = ORIGIN_Y,
                    tintArgb = tint
                )
            }
        }

        // 4. Draw shirt layer (shirts.xnb: left 128px base + right 128px dyeable overlay, 16 cols of 8x32)
        sheets.shirtsSheet?.let { shirtsTex ->
            val shirtIdx = appearance.resolvedShirtIndex()
            if (shirtIdx >= 0) {
                val halfWidth = (shirtsTex.width / 2).coerceAtLeast(128)
                val cols = (halfWidth / 8).coerceAtLeast(1)
                val srcX = (shirtIdx % cols) * 8
                val srcY = (shirtIdx / cols) * 32
                val shirtDstX = ORIGIN_X + 4
                val shirtDstY = ORIGIN_Y + 14 + femaleOffset

                if (srcX + 8 <= halfWidth && srcY + 8 <= shirtsTex.height) {
                    // Non-dyeable base shirt
                    blitRegion(
                        dst = out,
                        src = shirtsTex,
                        srcX = srcX,
                        srcY = srcY,
                        w = 8,
                        h = 8,
                        dstX = shirtDstX,
                        dstY = shirtDstY
                    )
                    // Dyeable overlay (+halfWidth) tinted by shirt clothesColor
                    val overlayX = srcX + halfWidth
                    if (overlayX + 8 <= shirtsTex.width) {
                        val tint = appearance.shirtColorArgb ?: 0xFFFFFFFF.toInt()
                        blitRegion(
                            dst = out,
                            src = shirtsTex,
                            srcX = overlayX,
                            srcY = srcY,
                            w = 8,
                            h = 8,
                            dstX = shirtDstX,
                            dstY = shirtDstY,
                            tintArgb = tint
                        )
                    }
                }
            }
        }

        // 5. Draw accessory layer (beards/glasses/earrings: accessories.xnb 8 cols of 16x32)
        if (appearance.accessory >= 0) {
            sheets.accessoriesSheet?.let { accTex ->
                val cols = (accTex.width / 16).coerceAtLeast(1)
                val srcX = (appearance.accessory % cols) * 16
                val srcY = (appearance.accessory / cols) * 32
                if (srcX + 16 <= accTex.width && srcY + 16 <= accTex.height) {
                    val tint = if (appearance.accessory < 6) appearance.hairColorArgb else null
                    blitRegion(
                        dst = out,
                        src = accTex,
                        srcX = srcX,
                        srcY = srcY,
                        w = 16,
                        h = 16,
                        dstX = ORIGIN_X,
                        dstY = ORIGIN_Y + 2 + femaleOffset,
                        tintArgb = tint
                    )
                }
            }
        }

        // 6. Draw hairstyle layer (hairstyles.xnb < 56: 8 cols of 16x96; hairstyles2.xnb >= 56: 8 cols of 16x128)
        val hairIdx = appearance.hair.coerceAtLeast(0)
        val useHair2 = hairIdx >= 56 && sheets.hairstyles2Sheet != null
        val hairTex = if (useHair2) sheets.hairstyles2Sheet else sheets.hairstylesSheet
        if (hairTex != null) {
            val localIdx = if (useHair2) hairIdx - 56 else hairIdx
            val cellH = if (useHair2) 128 else 96
            val cols = (hairTex.width / 16).coerceAtLeast(1)
            val srcX = (localIdx % cols) * 16
            val srcY = (localIdx / cols) * cellH
            if (srcX + 16 <= hairTex.width && srcY + 32 <= hairTex.height) {
                val hairGenderDelta = when {
                    appearance.isMale && hairIdx >= 16 -> -1
                    !appearance.isMale && hairIdx < 16 -> 1
                    else -> 0
                }
                blitRegion(
                    dst = out,
                    src = hairTex,
                    srcX = srcX,
                    srcY = srcY,
                    w = 16,
                    h = 32,
                    dstX = ORIGIN_X,
                    dstY = ORIGIN_Y + 1 + hairGenderDelta,
                    tintArgb = appearance.hairColorArgb
                )
            }
        }

        // 7. Draw hat / hairpin / bow layer (hats.xnb: 12 cols of 20x80, facing-down = top 20x20)
        val hatIdx = appearance.resolvedHatIndex()
        if (hatIdx >= 0) {
            sheets.hatsSheet?.let { hatsTex ->
                val cols = (hatsTex.width / 20).coerceAtLeast(1)
                val srcX = (hatIdx % cols) * 20
                val srcY = (hatIdx / cols) * 80
                if (srcX + 20 <= hatsTex.width && srcY + 20 <= hatsTex.height) {
                    blitRegion(
                        dst = out,
                        src = hatsTex,
                        srcX = srcX,
                        srcY = srcY,
                        w = 20,
                        h = 20,
                        dstX = ORIGIN_X - 2,
                        dstY = ORIGIN_Y - 3 + femaleOffset
                    )
                }
            }
        }

        // 8. Draw arms overlay LAST on top of torso/shirt/pants (frame at x=96, y=0, 16x32)
        if (base.width >= 112 && base.height >= 32) {
            blitRegion(
                dst = out,
                src = base,
                srcX = 96,
                srcY = 0,
                w = 16,
                h = 32,
                dstX = ORIGIN_X,
                dstY = ORIGIN_Y,
                swapMap = swapMap
            )
        }

        return XnbTexture(width = CANVAS_WIDTH, height = CANVAS_HEIGHT, pixels = out)
    }

    private fun buildBaseRecolorMap(appearance: FarmerAppearance, sheets: FarmerSheetBundle): Map<Int, Int> {
        val base = sheets.baseSheet
        if (base.pixels.size <= 277) return emptyMap()
        val map = HashMap<Int, Int>(16)

        // Skin tone swap: base swatch pixels 260 (dark), 261 (mid), 262 (light)
        sheets.skinColors?.let { skinTex ->
            if (skinTex.width >= 3 && skinTex.height > 0) {
                val row = appearance.skin.coerceIn(0, skinTex.height - 1)
                val dark = skinTex.getPixel(0, row)
                val mid = skinTex.getPixel(1, row)
                val light = skinTex.getPixel(2, row)
                putSwapIfOpaque(map, base.pixels[260], dark)
                putSwapIfOpaque(map, base.pixels[261], mid)
                putSwapIfOpaque(map, base.pixels[262], light)
            }
        }

        // Shoe color swap: base swatch pixels 268..271
        sheets.shoeColors?.let { shoeTex ->
            if (shoeTex.width >= 4 && shoeTex.height > 0) {
                val row = appearance.shoes.coerceIn(0, shoeTex.height - 1)
                putSwapIfOpaque(map, base.pixels[268], shoeTex.getPixel(0, row))
                putSwapIfOpaque(map, base.pixels[269], shoeTex.getPixel(1, row))
                putSwapIfOpaque(map, base.pixels[270], shoeTex.getPixel(2, row))
                putSwapIfOpaque(map, base.pixels[271], shoeTex.getPixel(3, row))
            }
        }

        // Eye color swap: base swatch pixels 276 (main eye) & 277 (eye highlight/secondary)
        val eye = appearance.eyeColorArgb
        putSwapIfOpaque(map, base.pixels[276], eye)
        putSwapIfOpaque(map, base.pixels[277], shiftBrightness(eye, 1.25f))

        // Sleeve color swap: base swatch pixels 256 (dark), 257 (mid), 258 (light)
        val sleeveSwatches = resolveSleeveSwatches(appearance, sheets.shirtsSheet)
        if (sleeveSwatches != null) {
            putSwapIfOpaque(map, base.pixels[256], sleeveSwatches.first)
            putSwapIfOpaque(map, base.pixels[257], sleeveSwatches.second)
            putSwapIfOpaque(map, base.pixels[258], sleeveSwatches.third)
        }

        return map
    }

    /**
     * Match `FarmerRenderer.ApplySleeveColor`: sample sleeve shading from the active shirt tile
     * (combining base + dyeable overlay when present).
     */
    private fun resolveSleeveSwatches(appearance: FarmerAppearance, shirtsTex: XnbTexture?): Triple<Int, Int, Int>? {
        if (shirtsTex == null) return null
        val shirtIdx = appearance.resolvedShirtIndex()
        if (shirtIdx < 0) return null
        val halfWidth = (shirtsTex.width / 2).coerceAtLeast(128)
        val cols = (halfWidth / 8).coerceAtLeast(1)
        val srcX = (shirtIdx % cols) * 8
        val srcY = (shirtIdx / cols) * 32
        if (srcX + 8 > halfWidth || srcY + 8 > shirtsTex.height) return null

        val tint = appearance.shirtColorArgb ?: 0xFFFFFFFF.toInt()
        fun sampleMerged(dx: Int, dy: Int): Int {
            val basePx = shirtsTex.getPixel(srcX + dx, srcY + dy)
            val overPx = if (srcX + halfWidth + dx < shirtsTex.width) {
                val raw = shirtsTex.getPixel(srcX + halfWidth + dx, srcY + dy)
                if ((raw ushr 24) > 0) multiplyTint(raw, tint) else 0
            } else {
                0
            }
            return alphaBlend(basePx, overPx)
        }

        // Stardew stores sleeve color cues along the bottom/left edge of the 8x8 shirt tile
        val light = sampleMerged(0, 0).takeIf { (it ushr 24) == 255 }
            ?: sampleMerged(1, 1).takeIf { (it ushr 24) == 255 }
            ?: return null
        val mid = sampleMerged(0, 2).takeIf { (it ushr 24) == 255 } ?: shiftBrightness(light, 0.85f)
        val dark = sampleMerged(0, 4).takeIf { (it ushr 24) == 255 } ?: shiftBrightness(light, 0.68f)
        return Triple(dark, mid, light)
    }

    private fun putSwapIfOpaque(map: MutableMap<Int, Int>, keyArgb: Int, replacementArgb: Int) {
        if ((keyArgb ushr 24) > 0 && (replacementArgb ushr 24) > 0) {
            map[keyArgb and 0x00FFFFFF] = replacementArgb
        }
    }

    private fun blitRegion(
        dst: IntArray,
        src: XnbTexture,
        srcX: Int,
        srcY: Int,
        w: Int,
        h: Int,
        dstX: Int,
        dstY: Int,
        swapMap: Map<Int, Int>? = null,
        tintArgb: Int? = null
    ) {
        for (y in 0 until h) {
            val dy = dstY + y
            if (dy !in 0 until CANVAS_HEIGHT) continue
            for (x in 0 until w) {
                val dx = dstX + x
                if (dx !in 0 until CANVAS_WIDTH) continue
                var px = src.getPixel(srcX + x, srcY + y)
                val alpha = px ushr 24
                if (alpha == 0) continue

                if (swapMap != null) {
                    val swapped = swapMap[px and 0x00FFFFFF]
                    if (swapped != null) {
                        px = (alpha shl 24) or (swapped and 0x00FFFFFF)
                    }
                }
                if (tintArgb != null) {
                    px = multiplyTint(px, tintArgb)
                }

                val dstIdx = dy * CANVAS_WIDTH + dx
                dst[dstIdx] = alphaBlend(dst[dstIdx], px)
            }
        }
    }

    internal fun multiplyTint(pixelArgb: Int, tintArgb: Int): Int {
        val a = pixelArgb ushr 24
        if (a == 0) return 0
        val r = (((pixelArgb ushr 16) and 0xFF) * ((tintArgb ushr 16) and 0xFF)) / 255
        val g = (((pixelArgb ushr 8) and 0xFF) * ((tintArgb ushr 8) and 0xFF)) / 255
        val b = ((pixelArgb and 0xFF) * (tintArgb and 0xFF)) / 255
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun shiftBrightness(argb: Int, factor: Float): Int {
        val a = argb ushr 24
        val r = (((argb ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun alphaBlend(dstArgb: Int, srcArgb: Int): Int {
        val sa = srcArgb ushr 24
        if (sa == 0) return dstArgb
        if (sa == 255) return srcArgb
        val da = dstArgb ushr 24
        if (da == 0) return srcArgb

        val invSa = 255 - sa
        val outA = sa + (da * invSa) / 255
        if (outA == 0) return 0
        val sr = (srcArgb ushr 16) and 0xFF
        val sg = (srcArgb ushr 8) and 0xFF
        val sb = srcArgb and 0xFF
        val dr = (dstArgb ushr 16) and 0xFF
        val dg = (dstArgb ushr 8) and 0xFF
        val db = dstArgb and 0xFF

        val r = ((sr * sa + dr * da * invSa / 255) / outA).coerceIn(0, 255)
        val g = ((sg * sa + dg * da * invSa / 255) / outA).coerceIn(0, 255)
        val b = ((sb * sa + db * da * invSa / 255) / outA).coerceIn(0, 255)
        return (outA shl 24) or (r shl 16) or (g shl 8) or b
    }
}
