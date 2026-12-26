package com.sdvsync.saves

import com.sdvsync.saves.assets.OfficialFarmerRenderer
import com.sdvsync.saves.assets.XnbTexture
import com.sdvsync.saves.assets.XnbTextureReader
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class XnbTextureAndFarmerRendererTest {

    @Test
    fun decodesUncompressedAndLz4XnbTexture2D() {
        val rawPayload = buildTexture2DPayload(
            width = 2,
            height = 2,
            rgbaPixels = byteArrayOf(
                0xFF.toByte(), 0x00, 0x00, 0xFF.toByte(), // Red
                0x00, 0xFF.toByte(), 0x00, 0xFF.toByte(), // Green
                0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), // Blue
                0x40, 0x40, 0x40, 0x80.toByte() // Premultiplied 50% gray -> un-premultiplied ~0x7F
            )
        )

        // 1. Uncompressed XNB (flags = 0x00)
        val uncompressedXnb = ByteArrayOutputStream().apply {
            write("XNB".toByteArray(StandardCharsets.US_ASCII))
            write('w'.code)
            write(5)
            write(0x00)
            writeInt32LE(10 + rawPayload.size)
            write(rawPayload)
        }.toByteArray()

        val tex1 = XnbTextureReader.readTexture(uncompressedXnb)
        assertNotNull(tex1)
        tex1!!
        assertEquals(2, tex1.width)
        assertEquals(2, tex1.height)
        assertEquals(0xFFFF0000.toInt(), tex1.getPixel(0, 0))
        assertEquals(0xFF00FF00.toInt(), tex1.getPixel(1, 0))
        assertEquals(0xFF0000FF.toInt(), tex1.getPixel(0, 1))
        assertEquals(0x80, tex1.getPixel(1, 1) ushr 24)

        // 2. LZ4-compressed XNB (flags = 0x40) with literal-only LZ4 block
        val lz4Block = encodeSimpleLiteralLz4(rawPayload)
        val lz4Xnb = ByteArrayOutputStream().apply {
            write("XNB".toByteArray(StandardCharsets.US_ASCII))
            write('w'.code)
            write(5)
            write(0x40)
            writeInt32LE(14 + lz4Block.size)
            writeInt32LE(rawPayload.size)
            write(lz4Block)
        }.toByteArray()

        val tex2 = XnbTextureReader.readTexture(lz4Xnb)
        assertNotNull(tex2)
        assertEquals(tex1, tex2)

        // 3. LZX-compressed XNB (flags = 0x80) with an uncompressed LZX block (blockType = 3)
        val lzxFramedPayload = buildLzxUncompressedFrame(rawPayload)
        val lzxXnb = ByteArrayOutputStream().apply {
            write("XNB".toByteArray(StandardCharsets.US_ASCII))
            write('w'.code)
            write(5)
            write(0x80)
            writeInt32LE(14 + lzxFramedPayload.size)
            writeInt32LE(rawPayload.size)
            write(lzxFramedPayload)
        }.toByteArray()

        val tex3 = XnbTextureReader.readTexture(lzxXnb)
        assertNotNull(tex3)
        assertEquals(tex1, tex3)
    }

    @Test
    fun lz4DecompressorHandlesBackReferenceMatches() {
        // "ABCD" repeated 3 times = "ABCDABCDABCD" (12 bytes)
        // Token: 4 literals (0x40) + matchLen 8 => low nibble 4 (4+4=8) => 0x44
        val compressed = byteArrayOf(
            0x44,
            'A'.code.toByte(),
            'B'.code.toByte(),
            'C'.code.toByte(),
            'D'.code.toByte(),
            0x04,
            0x00 // offset = 4
        )
        val out = XnbTextureReader.decompressLz4Block(compressed, 0, compressed.size, 12)
        assertNotNull(out)
        assertEquals("ABCDABCDABCD", String(out!!, StandardCharsets.US_ASCII))
    }

    @Test
    fun officialFarmerRendererAppliesSkinSwapAndClothingLayers() {
        // Build minimal synthetic 288x32 farmer_base sheet with swatch pixels at 260..262
        val basePixels = IntArray(288 * 32)
        val swatchMid = 0xFFAAAAAA.toInt()
        basePixels[261] = swatchMid
        // Put a face pixel at (8, 8) using swatchMid
        basePixels[8 * 288 + 8] = swatchMid
        val baseSheet = XnbTexture(288, 32, basePixels)

        // skinColors 3x2: row 1 midtone is warm peach 0xFFF2BE91
        val skinPixels = IntArray(3 * 2) { 0xFFF2BE91.toInt() }
        val skinSheet = XnbTexture(3, 2, skinPixels)

        // pants 192x32: female half starts at x=96; place white pixel at (96+8, 24)
        val pantsPixels = IntArray(192 * 32)
        pantsPixels[24 * 192 + 96 + 8] = 0xFFFFFFFF.toInt()
        val pantsSheet = XnbTexture(192, 32, pantsPixels)

        val appearance = FarmerAppearance(
            isMale = false,
            skin = 1,
            pantsTileIndex = 0,
            pantsColorArgb = 0xFFFAFAFA.toInt(),
            pantsDyeable = true
        )
        val composed = OfficialFarmerRenderer.composeStandingFarmer(
            appearance = appearance,
            sheets = OfficialFarmerRenderer.FarmerSheetBundle(
                baseSheet = baseSheet,
                skinColors = skinSheet,
                shoeColors = null,
                pantsSheet = pantsSheet,
                shirtsSheet = null,
                accessoriesSheet = null,
                hairstylesSheet = null,
                hairstyles2Sheet = null,
                hatsSheet = null
            )
        )

        assertEquals(OfficialFarmerRenderer.CANVAS_WIDTH, composed.width)
        assertEquals(OfficialFarmerRenderer.CANVAS_HEIGHT, composed.height)
        // Face pixel at (originX+8, originY+8) = (12, 12) should be swapped to warm peach
        assertEquals(0xFFF2BE91.toInt(), composed.getPixel(12, 12))
        // Skirt pixel at (originX+8, originY+24) = (12, 28) should be white skirt tinted by 0xFAFAFA
        assertEquals(0xFFFAFAFA.toInt(), composed.getPixel(12, 28))
    }

    @Test
    fun saveMetadataParserExtractsPantsItemShirtIndexBootsAndMoney() {
        val xml = """
            <Farmer>
              <name>Sakura</name>
              <farmName>闪耀</farmName>
              <money>11411</money>
              <dayOfMonthForSaveGame>7</dayOfMonthForSaveGame>
              <seasonForSaveGame>1</seasonForSaveGame>
              <yearForSaveGame>2</yearForSaveGame>
              <isMale>false</isMale>
              <skin>1</skin>
              <hair>22</hair>
              <shirtItem>
                <ItemId>1124</ItemId>
                <indexInTileSheet>124</indexInTileSheet>
                <dyeable>true</dyeable>
                <clothesColor><R>210</R><G>110</G><B>180</B><A>255</A></clothesColor>
              </shirtItem>
              <pantsItem>
                <ItemId>1</ItemId>
                <indexInTileSheet>1</indexInTileSheet>
                <dyeable>true</dyeable>
                <clothesColor><R>255</R><G>255</G><B>255</B><A>255</A></clothesColor>
              </pantsItem>
              <hat>
                <name>Blue Ribbon</name>
                <which>112</which>
              </hat>
              <boots>
                <indexInColorSheet>9</indexInColorSheet>
              </boots>
            </Farmer>
        """.trimIndent()

        val meta = SaveMetadataParser().parseFromBytes(xml.toByteArray())
        assertNotNull(meta)
        meta!!
        assertEquals(11411, meta.money)
        assertEquals(124, meta.appearance.resolvedShirtIndex())
        assertEquals(1, meta.appearance.resolvedPantsIndex())
        assertEquals(0xFFFFFFFF.toInt(), meta.appearance.pantsColorArgb)
        assertEquals(112, meta.appearance.resolvedHatIndex())
        assertEquals(9, meta.appearance.shoes)
    }

    private fun buildTexture2DPayload(width: Int, height: Int, rgbaPixels: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(1) // typeReaderCount = 1
        val readerName = "Microsoft.Xna.Framework.Content.Texture2DReader"
        val nameBytes = readerName.toByteArray(StandardCharsets.UTF_8)
        out.write(nameBytes.size)
        out.write(nameBytes)
        out.writeInt32LE(0) // reader version
        out.write(0) // sharedResourceCount = 0
        out.write(1) // primaryTypeIndex = 1
        out.writeInt32LE(0) // SurfaceFormat.Color
        out.writeInt32LE(width)
        out.writeInt32LE(height)
        out.writeInt32LE(1) // mipCount
        out.writeInt32LE(rgbaPixels.size)
        out.write(rgbaPixels)
        return out.toByteArray()
    }

    private fun encodeSimpleLiteralLz4(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val len = data.size
        if (len < 15) {
            out.write(len shl 4)
        } else {
            out.write(0xF0)
            var rem = len - 15
            while (rem >= 255) {
                out.write(255)
                rem -= 255
            }
            out.write(rem)
        }
        out.write(data)
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeInt32LE(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 24) and 0xFF)
    }

    /**
     * Build a valid XNA 4.0 LZX chunk containing a single BLOCKTYPE_UNCOMPRESSED (3) block
     * for unit testing XNB flag 0x80 framing, 16-bit LE bit-buffer alignment, and R0/R1/R2 reads.
     */
    private fun buildLzxUncompressedFrame(raw: ByteArray): ByteArray {
        val len = raw.size
        // Bitstream before alignment (MSB-first in 16-bit LE words):
        // 1 bit: intelFlag = 0
        // 3 bits: blockType = 3 (011)
        // 24 bits: blockLength = len
        // Total = 28 bits -> 2 x 16-bit LE words (4 bytes, last 4 bits zero padding)
        val word0 = (0 shl 15) or (3 shl 12) or ((len ushr 12) and 0x0FFF)
        val word1 = (len and 0x0FFF) shl 4

        val block = ByteArrayOutputStream().apply {
            // 16-bit LE words
            write(word0 and 0xFF)
            write((word0 ushr 8) and 0xFF)
            write(word1 and 0xFF)
            write((word1 ushr 8) and 0xFF)
            // R0, R1, R2 (12 bytes)
            writeInt32LE(1)
            writeInt32LE(1)
            writeInt32LE(1)
            // Raw uncompressed bytes
            write(raw)
            if ((len and 1) != 0) write(0)
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            // XNB LZX chunk header with explicit frameSize (< 0x8000): 0xFF, frameSize (BE16), blockSize (BE16)
            write(0xFF)
            write((len ushr 8) and 0xFF)
            write(len and 0xFF)
            write((block.size ushr 8) and 0xFF)
            write(block.size and 0xFF)
            write(block)
        }.toByteArray()
    }
}
