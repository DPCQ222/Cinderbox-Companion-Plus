package com.sdvsync.saves.assets

import com.sdvsync.logging.AppLogger
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Decoded 2D texture extracted from a Stardew Valley MonoGame/XNA `.xnb` file.
 * Pixels are stored in straight-alpha ARGB_8888 order (`0xAARRGGBB`), row-major.
 */
data class XnbTexture(val width: Int, val height: Int, val pixels: IntArray) {
    fun getPixel(x: Int, y: Int): Int {
        if (x !in 0 until width || y !in 0 until height) return 0
        return pixels[y * width + x]
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is XnbTexture) return false
        return width == other.width && height == other.height && pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + pixels.contentHashCode()
        return result
    }
}

/**
 * Pure-Kotlin reader for Stardew Valley 1.5/1.6 `.xnb` Texture2D assets.
 * Supports uncompressed (`0x00`) and LZ4-compressed (`0x40`) MonoGame XNB files
 * with SurfaceFormat.Color (RGBA8888).
 */
object XnbTextureReader {

    private const val TAG = "XnbTextureReader"
    private const val FLAG_LZ4 = 0x40
    private const val FLAG_LZX = 0x80
    private const val SURFACE_FORMAT_COLOR = 0

    fun readTexture(file: File): XnbTexture? {
        if (!file.isFile || !file.canRead()) return null
        return try {
            readTexture(file.readBytes())
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to read XNB texture: ${file.name}", e)
            null
        }
    }

    fun readTexture(bytes: ByteArray): XnbTexture? {
        if (bytes.size < 14) return null
        if (bytes[0] != 'X'.code.toByte() || bytes[1] != 'N'.code.toByte() || bytes[2] != 'B'.code.toByte()) {
            return null
        }

        val flags = bytes[5].toInt() and 0xFF
        val payload: ByteArray = when {
            (flags and FLAG_LZ4) != 0 -> {
                val decompressedSize = readInt32LE(bytes, 10)
                if (decompressedSize <= 0 || decompressedSize > 64 * 1024 * 1024) return null
                decompressLz4Block(bytes, 14, bytes.size - 14, decompressedSize) ?: return null
            }
            (flags and FLAG_LZX) != 0 -> {
                val decompressedSize = readInt32LE(bytes, 10)
                if (decompressedSize <= 0 || decompressedSize > 64 * 1024 * 1024) return null
                LzxDecoder.decompressXnbPayload(bytes, 14, bytes.size - 14, decompressedSize) ?: return null
            }
            else -> {
                bytes.copyOfRange(10, bytes.size)
            }
        }

        val reader = ByteReader(payload)
        val typeReaderCount = reader.read7BitEncodedInt()
        if (typeReaderCount <= 0 || typeReaderCount > 64) return null

        val typeReaders = ArrayList<String>(typeReaderCount)
        repeat(typeReaderCount) {
            val name = reader.readString()
            reader.readInt32LE() // reader version
            typeReaders.add(name)
        }

        val sharedResourceCount = reader.read7BitEncodedInt()
        if (sharedResourceCount < 0) return null

        val primaryTypeIndex = reader.read7BitEncodedInt()
        if (primaryTypeIndex <= 0 || primaryTypeIndex > typeReaders.size) return null
        val primaryReader = typeReaders[primaryTypeIndex - 1]
        if (!primaryReader.contains("Texture2DReader", ignoreCase = true)) {
            return null
        }

        val surfaceFormat = reader.readInt32LE()
        if (surfaceFormat != SURFACE_FORMAT_COLOR) {
            AppLogger.d(TAG, "Unsupported XNB SurfaceFormat=$surfaceFormat")
            return null
        }

        val width = reader.readInt32LE()
        val height = reader.readInt32LE()
        val mipCount = reader.readInt32LE()
        if (width <= 0 || height <= 0 || width > 8192 || height > 8192 || mipCount <= 0) return null

        val dataSize = reader.readInt32LE()
        val expectedBytes = width * height * 4
        if (dataSize < expectedBytes || reader.remaining() < expectedBytes) return null

        val pixels = IntArray(width * height)
        var offset = reader.position
        for (i in pixels.indices) {
            val rPre = payload[offset].toInt() and 0xFF
            val gPre = payload[offset + 1].toInt() and 0xFF
            val bPre = payload[offset + 2].toInt() and 0xFF
            val a = payload[offset + 3].toInt() and 0xFF
            offset += 4

            if (a == 0) {
                pixels[i] = 0
            } else if (a == 255) {
                pixels[i] = (0xFF shl 24) or (rPre shl 16) or (gPre shl 8) or bPre
            } else {
                // Un-premultiply XNA/MonoGame alpha so Android straight-alpha Bitmap matches exact colors
                val r = ((rPre * 255) / a).coerceAtMost(255)
                val g = ((gPre * 255) / a).coerceAtMost(255)
                val b = ((bPre * 255) / a).coerceAtMost(255)
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return XnbTexture(width = width, height = height, pixels = pixels)
    }

    /**
     * Standard raw LZ4 block decompressor (used by MonoGame/Stardew Valley 1.5.5+ & 1.6 XNB files).
     */
    internal fun decompressLz4Block(src: ByteArray, srcOffset: Int, srcLength: Int, uncompressedSize: Int): ByteArray? {
        val dst = ByteArray(uncompressedSize)
        var sPos = srcOffset
        val sEnd = srcOffset + srcLength
        var dPos = 0

        while (sPos < sEnd) {
            val token = src[sPos++].toInt() and 0xFF

            // 1. Literal copy
            var literalLength = token ushr 4
            if (literalLength == 15) {
                while (sPos < sEnd) {
                    val extra = src[sPos++].toInt() and 0xFF
                    literalLength += extra
                    if (extra != 255) break
                }
            }
            if (literalLength > 0) {
                if (sPos + literalLength > sEnd || dPos + literalLength > uncompressedSize) return null
                System.arraycopy(src, sPos, dst, dPos, literalLength)
                sPos += literalLength
                dPos += literalLength
            }

            if (sPos >= sEnd || dPos >= uncompressedSize) break

            // 2. Match copy
            if (sPos + 2 > sEnd) return null
            val matchOffset = (src[sPos].toInt() and 0xFF) or ((src[sPos + 1].toInt() and 0xFF) shl 8)
            sPos += 2
            if (matchOffset <= 0 || matchOffset > dPos) return null

            var matchLength = (token and 0x0F) + 4
            if ((token and 0x0F) == 15) {
                while (sPos < sEnd) {
                    val extra = src[sPos++].toInt() and 0xFF
                    matchLength += extra
                    if (extra != 255) break
                }
            }
            if (dPos + matchLength > uncompressedSize) return null

            var matchSrc = dPos - matchOffset
            for (i in 0 until matchLength) {
                dst[dPos++] = dst[matchSrc++]
            }
        }
        return if (dPos == uncompressedSize) dst else null
    }

    private fun readInt32LE(data: ByteArray, offset: Int): Int = (data[offset].toInt() and 0xFF) or
        ((data[offset + 1].toInt() and 0xFF) shl 8) or
        ((data[offset + 2].toInt() and 0xFF) shl 16) or
        ((data[offset + 3].toInt() and 0xFF) shl 24)

    private class ByteReader(private val data: ByteArray) {
        var position: Int = 0
            private set

        fun remaining(): Int = data.size - position

        fun readByte(): Int {
            if (position >= data.size) throw IndexOutOfBoundsException("Unexpected EOF in XNB")
            return data[position++].toInt() and 0xFF
        }

        fun readInt32LE(): Int {
            if (position + 4 > data.size) throw IndexOutOfBoundsException("Unexpected EOF in XNB int32")
            val v = XnbTextureReader.readInt32LE(data, position)
            position += 4
            return v
        }

        fun read7BitEncodedInt(): Int {
            var result = 0
            var shift = 0
            while (shift < 35) {
                val b = readByte()
                result = result or ((b and 0x7F) shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("Malformed 7-bit int in XNB")
        }

        fun readString(): String {
            val len = read7BitEncodedInt()
            if (len < 0 || position + len > data.size) throw IndexOutOfBoundsException("Malformed string in XNB")
            val str = String(data, position, len, StandardCharsets.UTF_8)
            position += len
            return str
        }
    }
}
