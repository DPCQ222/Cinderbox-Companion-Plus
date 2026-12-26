package com.sdvsync.saves.assets

/**
 * Pure-Kotlin MS-LZX decompressor matching XNA 4.0 / MonoGame `LzxDecoder`
 * for Stardew Valley `.xnb` files compressed with flag `0x80` (windowBits = 16).
 */
internal class LzxDecoder(windowBits: Int = 16) {

    companion object {
        private const val MIN_MATCH = 2
        private const val NUM_CHARS = 256
        private const val BLOCKTYPE_VERBATIM = 1
        private const val BLOCKTYPE_ALIGNED = 2
        private const val BLOCKTYPE_UNCOMPRESSED = 3

        private const val PRETREE_NUM_ELEMENTS = 20
        private const val ALIGNED_NUM_ELEMENTS = 8
        private const val NUM_PRIMARY_LENGTHS = 7
        private const val NUM_SECONDARY_LENGTHS = 249

        private const val PRETREE_TABLEBITS = 6
        private const val MAINTREE_TABLEBITS = 12
        private const val LENGTH_TABLEBITS = 12
        private const val ALIGNED_TABLEBITS = 7

        private val EXTRA_BITS = intArrayOf(
            0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6,
            7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13, 14, 14,
            15, 15, 16, 16, 17, 17, 17, 17, 17, 17, 17, 17, 17, 17, 17, 17,
            17, 17, 17
        )

        private val POSITION_BASE = IntArray(51).also { base ->
            var sum = 0
            for (i in 0 until 51) {
                base[i] = sum
                sum += 1 shl EXTRA_BITS[i]
            }
        }

        /**
         * Decompress an XNA 4.0 LZX-framed XNB payload (`flags & 0x80 != 0`).
         */
        fun decompressXnbPayload(src: ByteArray, srcOffset: Int, srcLength: Int, uncompressedSize: Int): ByteArray? {
            val decoder = LzxDecoder(16)
            val dst = ByteArray(uncompressedSize)
            var inPos = srcOffset
            val inEnd = srcOffset + srcLength
            var outPos = 0

            while (outPos < uncompressedSize && inPos + 2 <= inEnd) {
                val hi = src[inPos++].toInt() and 0xFF
                val lo = src[inPos++].toInt() and 0xFF
                var frameSize = 0x8000
                val blockSize: Int
                if (hi == 0xFF) {
                    if (inPos + 3 > inEnd) return null
                    frameSize = (lo shl 8) or (src[inPos++].toInt() and 0xFF)
                    val bHi = src[inPos++].toInt() and 0xFF
                    val bLo = src[inPos++].toInt() and 0xFF
                    blockSize = (bHi shl 8) or bLo
                } else {
                    blockSize = (hi shl 8) or lo
                }
                if (blockSize == 0 || frameSize == 0) break
                if (inPos + blockSize > inEnd || outPos + frameSize > uncompressedSize) return null

                if (!decoder.decompressFrame(src, inPos, blockSize, dst, outPos, frameSize)) {
                    return null
                }
                inPos += blockSize
                outPos += frameSize
            }
            return if (outPos == uncompressedSize) dst else null
        }
    }

    private val windowSize = 1 shl windowBits
    private val windowMask = windowSize - 1
    private val window = ByteArray(windowSize)
    private var windowPos = 0

    private val numPositionSlots = when (windowBits) {
        20 -> 42
        21 -> 50
        else -> windowBits shl 1
    }
    private val mainTreeElements = NUM_CHARS + (numPositionSlots shl 3)

    private var r0 = 1
    private var r1 = 1
    private var r2 = 1

    private var headerRead = false
    private var blockType = 0
    private var blockLength = 0
    private var blockRemaining = 0

    private val pretreeLen = IntArray(PRETREE_NUM_ELEMENTS)
    private val pretreeTable = IntArray((1 shl PRETREE_TABLEBITS) + (PRETREE_NUM_ELEMENTS shl 1))

    private val mainTreeLen = IntArray(mainTreeElements)
    private val mainTreeTable = IntArray((1 shl MAINTREE_TABLEBITS) + (mainTreeElements shl 1))

    private val lengthTreeLen = IntArray(NUM_SECONDARY_LENGTHS)
    private val lengthTreeTable = IntArray((1 shl LENGTH_TABLEBITS) + (NUM_SECONDARY_LENGTHS shl 1))

    private val alignedLen = IntArray(ALIGNED_NUM_ELEMENTS)
    private val alignedTable = IntArray((1 shl ALIGNED_TABLEBITS) + (ALIGNED_NUM_ELEMENTS shl 1))

    private class BitBuffer(private val src: ByteArray, var pos: Int, private val end: Int) {
        var buffer: Int = 0
            private set
        var bitsLeft: Int = 0
            private set

        fun reset() {
            buffer = 0
            bitsLeft = 0
        }

        fun ensureBits(n: Int) {
            while (bitsLeft < n) {
                val lo = if (pos < end) src[pos++].toInt() and 0xFF else 0
                val hi = if (pos < end) src[pos++].toInt() and 0xFF else 0
                val word = (hi shl 8) or lo
                buffer = buffer or (word shl (16 - bitsLeft))
                bitsLeft += 16
            }
        }

        fun peekBits(n: Int): Int = if (n == 0) 0 else buffer ushr (32 - n)

        fun removeBits(n: Int) {
            buffer = buffer shl n
            bitsLeft -= n
        }

        fun readBits(n: Int): Int {
            if (n == 0) return 0
            ensureBits(n)
            val v = peekBits(n)
            removeBits(n)
            return v
        }

        fun readInt32LE(): Int {
            val b0 = if (pos < end) src[pos++].toInt() and 0xFF else 0
            val b1 = if (pos < end) src[pos++].toInt() and 0xFF else 0
            val b2 = if (pos < end) src[pos++].toInt() and 0xFF else 0
            val b3 = if (pos < end) src[pos++].toInt() and 0xFF else 0
            return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        }
    }

    private fun decompressFrame(
        src: ByteArray,
        inOffset: Int,
        inLen: Int,
        dst: ByteArray,
        outOffset: Int,
        outLen: Int
    ): Boolean {
        val bits = BitBuffer(src, inOffset, inOffset + inLen)
        val startWindowPos = windowPos

        if (!headerRead) {
            headerRead = true
            val intelFlag = bits.readBits(1)
            if (intelFlag != 0) {
                // Consume 32-bit Intel E8 file size header
                bits.readBits(16)
                bits.readBits(16)
            }
        }

        var toGo = outLen
        while (toGo > 0) {
            if (blockRemaining == 0) {
                if (blockType == BLOCKTYPE_UNCOMPRESSED) {
                    if ((blockLength and 1) != 0) bits.pos++
                    bits.reset()
                }
                blockType = bits.readBits(3)
                val hi = bits.readBits(16)
                val lo = bits.readBits(8)
                blockLength = (hi shl 8) or lo
                blockRemaining = blockLength

                when (blockType) {
                    BLOCKTYPE_ALIGNED -> {
                        for (i in 0 until ALIGNED_NUM_ELEMENTS) {
                            alignedLen[i] = bits.readBits(3)
                        }
                        if (!makeDecodeTable(ALIGNED_NUM_ELEMENTS, ALIGNED_TABLEBITS, alignedLen, alignedTable)) {
                            return false
                        }
                        if (!readMainAndLengthTrees(bits)) return false
                    }
                    BLOCKTYPE_VERBATIM -> {
                        if (!readMainAndLengthTrees(bits)) return false
                    }
                    BLOCKTYPE_UNCOMPRESSED -> {
                        val rewindBytes = (bits.bitsLeft / 16) * 2
                        bits.pos -= rewindBytes
                        bits.reset()
                        r0 = bits.readInt32LE()
                        r1 = bits.readInt32LE()
                        r2 = bits.readInt32LE()
                    }
                    else -> return false
                }
            }

            var thisRun = minOf(blockRemaining, toGo)
            toGo -= thisRun
            blockRemaining -= thisRun

            when (blockType) {
                BLOCKTYPE_VERBATIM -> {
                    while (thisRun > 0) {
                        val mainElement = readHuffSym(
                            mainTreeTable,
                            mainTreeLen,
                            mainTreeElements,
                            MAINTREE_TABLEBITS,
                            bits
                        )
                        if (mainElement < 0) return false
                        if (mainElement < NUM_CHARS) {
                            window[windowPos] = mainElement.toByte()
                            windowPos = (windowPos + 1) and windowMask
                            thisRun--
                        } else {
                            val elem = mainElement - NUM_CHARS
                            var matchLength = elem and NUM_PRIMARY_LENGTHS
                            if (matchLength == NUM_PRIMARY_LENGTHS) {
                                val extraLen = readHuffSym(
                                    lengthTreeTable,
                                    lengthTreeLen,
                                    NUM_SECONDARY_LENGTHS,
                                    LENGTH_TABLEBITS,
                                    bits
                                )
                                if (extraLen < 0) return false
                                matchLength += extraLen
                            }
                            matchLength += MIN_MATCH

                            var matchOffset = elem ushr 3
                            if (matchOffset > 2) {
                                if (matchOffset != 3) {
                                    val extra = EXTRA_BITS[matchOffset]
                                    val verbatimBits = bits.readBits(extra)
                                    matchOffset = POSITION_BASE[matchOffset] - 2 + verbatimBits
                                } else {
                                    matchOffset = 1
                                }
                                r2 = r1
                                r1 = r0
                                r0 = matchOffset
                            } else if (matchOffset == 0) {
                                matchOffset = r0
                            } else if (matchOffset == 1) {
                                matchOffset = r1
                                r1 = r0
                                r0 = matchOffset
                            } else {
                                matchOffset = r2
                                r2 = r0
                                r0 = matchOffset
                            }

                            thisRun -= matchLength
                            var runSrc = (windowPos - matchOffset) and windowMask
                            for (i in 0 until matchLength) {
                                window[windowPos] = window[runSrc]
                                windowPos = (windowPos + 1) and windowMask
                                runSrc = (runSrc + 1) and windowMask
                            }
                        }
                    }
                }

                BLOCKTYPE_ALIGNED -> {
                    while (thisRun > 0) {
                        val mainElement = readHuffSym(
                            mainTreeTable,
                            mainTreeLen,
                            mainTreeElements,
                            MAINTREE_TABLEBITS,
                            bits
                        )
                        if (mainElement < 0) return false
                        if (mainElement < NUM_CHARS) {
                            window[windowPos] = mainElement.toByte()
                            windowPos = (windowPos + 1) and windowMask
                            thisRun--
                        } else {
                            val elem = mainElement - NUM_CHARS
                            var matchLength = elem and NUM_PRIMARY_LENGTHS
                            if (matchLength == NUM_PRIMARY_LENGTHS) {
                                val extraLen = readHuffSym(
                                    lengthTreeTable,
                                    lengthTreeLen,
                                    NUM_SECONDARY_LENGTHS,
                                    LENGTH_TABLEBITS,
                                    bits
                                )
                                if (extraLen < 0) return false
                                matchLength += extraLen
                            }
                            matchLength += MIN_MATCH

                            var matchOffset = elem ushr 3
                            if (matchOffset > 2) {
                                val extra = EXTRA_BITS[matchOffset]
                                matchOffset = POSITION_BASE[matchOffset] - 2
                                if (extra > 3) {
                                    val verbatimBits = bits.readBits(extra - 3) shl 3
                                    val alignedBits = readHuffSym(
                                        alignedTable,
                                        alignedLen,
                                        ALIGNED_NUM_ELEMENTS,
                                        ALIGNED_TABLEBITS,
                                        bits
                                    )
                                    if (alignedBits < 0) return false
                                    matchOffset += verbatimBits + alignedBits
                                } else if (extra == 3) {
                                    val alignedBits = readHuffSym(
                                        alignedTable,
                                        alignedLen,
                                        ALIGNED_NUM_ELEMENTS,
                                        ALIGNED_TABLEBITS,
                                        bits
                                    )
                                    if (alignedBits < 0) return false
                                    matchOffset += alignedBits
                                } else if (extra > 0) {
                                    matchOffset += bits.readBits(extra)
                                } else {
                                    matchOffset = 1
                                }
                                r2 = r1
                                r1 = r0
                                r0 = matchOffset
                            } else if (matchOffset == 0) {
                                matchOffset = r0
                            } else if (matchOffset == 1) {
                                matchOffset = r1
                                r1 = r0
                                r0 = matchOffset
                            } else {
                                matchOffset = r2
                                r2 = r0
                                r0 = matchOffset
                            }

                            thisRun -= matchLength
                            var runSrc = (windowPos - matchOffset) and windowMask
                            for (i in 0 until matchLength) {
                                window[windowPos] = window[runSrc]
                                windowPos = (windowPos + 1) and windowMask
                                runSrc = (runSrc + 1) and windowMask
                            }
                        }
                    }
                }

                BLOCKTYPE_UNCOMPRESSED -> {
                    val endPos = inOffset + inLen
                    if (bits.pos + thisRun > endPos) return false
                    for (i in 0 until thisRun) {
                        window[windowPos] = src[bits.pos++]
                        windowPos = (windowPos + 1) and windowMask
                    }
                }

                else -> return false
            }

            if (thisRun < 0) {
                // Match slightly overran thisRun into next slice of same block
                val overrun = -thisRun
                blockRemaining -= overrun
                toGo -= overrun
            }
        }

        // Copy decoded frame out of circular window into destination buffer
        var srcIdx = startWindowPos
        for (i in 0 until outLen) {
            dst[outOffset + i] = window[srcIdx]
            srcIdx = (srcIdx + 1) and windowMask
        }
        return true
    }

    private fun readMainAndLengthTrees(bits: BitBuffer): Boolean {
        if (!readLengths(mainTreeLen, 0, NUM_CHARS, bits)) return false
        if (!readLengths(mainTreeLen, NUM_CHARS, mainTreeElements, bits)) return false
        if (!makeDecodeTable(mainTreeElements, MAINTREE_TABLEBITS, mainTreeLen, mainTreeTable)) return false
        if (!readLengths(lengthTreeLen, 0, NUM_SECONDARY_LENGTHS, bits)) return false
        if (!makeDecodeTable(NUM_SECONDARY_LENGTHS, LENGTH_TABLEBITS, lengthTreeLen, lengthTreeTable)) return false
        return true
    }

    private fun readLengths(lens: IntArray, first: Int, last: Int, bits: BitBuffer): Boolean {
        for (i in 0 until PRETREE_NUM_ELEMENTS) {
            pretreeLen[i] = bits.readBits(4)
        }
        if (!makeDecodeTable(PRETREE_NUM_ELEMENTS, PRETREE_TABLEBITS, pretreeLen, pretreeTable)) {
            return false
        }

        var x = first
        while (x < last) {
            val z = readHuffSym(pretreeTable, pretreeLen, PRETREE_NUM_ELEMENTS, PRETREE_TABLEBITS, bits)
            if (z < 0) return false
            when (z) {
                17 -> {
                    var y = bits.readBits(4) + 4
                    while (y-- > 0 && x < last) lens[x++] = 0
                }
                18 -> {
                    var y = bits.readBits(5) + 20
                    while (y-- > 0 && x < last) lens[x++] = 0
                }
                19 -> {
                    var y = bits.readBits(1) + 4
                    val sym = readHuffSym(pretreeTable, pretreeLen, PRETREE_NUM_ELEMENTS, PRETREE_TABLEBITS, bits)
                    if (sym < 0) return false
                    var v = lens[x] - sym
                    if (v < 0) v += 17
                    while (y-- > 0 && x < last) lens[x++] = v
                }
                else -> {
                    var v = lens[x] - z
                    if (v < 0) v += 17
                    lens[x++] = v
                }
            }
        }
        return true
    }

    private fun makeDecodeTable(nsyms: Int, nbits: Int, length: IntArray, table: IntArray): Boolean {
        val tableMask = 1 shl nbits
        var bitMask = tableMask ushr 1
        var pos = 0
        var bitNum = 1
        var nextSymbol = bitMask

        while (bitNum <= nbits) {
            for (sym in 0 until nsyms) {
                if (length[sym] == bitNum) {
                    var leaf = pos
                    pos += bitMask
                    if (pos > tableMask) return false
                    var fill = bitMask
                    while (fill-- > 0) table[leaf++] = sym
                }
            }
            bitMask = bitMask ushr 1
            bitNum++
        }

        if (pos != tableMask) {
            for (sym in pos until tableMask) table[sym] = 0
            pos = pos shl 16
            var tableMask16 = tableMask shl 16
            var bitMask16 = 1 shl 15

            while (bitNum <= 16) {
                for (sym in 0 until nsyms) {
                    if (length[sym] == bitNum) {
                        var leaf = pos ushr 16
                        for (fill in 0 until (bitNum - nbits)) {
                            if (table[leaf] == 0) {
                                table[nextSymbol shl 1] = 0
                                table[(nextSymbol shl 1) + 1] = 0
                                table[leaf] = nextSymbol++
                            }
                            leaf = table[leaf] shl 1
                            if (((pos ushr (15 - fill)) and 1) != 0) leaf++
                        }
                        table[leaf] = sym
                        pos += bitMask16
                        if (pos > tableMask16) return false
                    }
                }
                bitMask16 = bitMask16 ushr 1
                bitNum++
            }
        }

        if (pos == tableMask || pos == (tableMask shl 16)) return true

        // Allow empty (all-zero) trees such as unused length trees
        for (sym in 0 until nsyms) {
            if (length[sym] != 0) return false
        }
        return true
    }

    private fun readHuffSym(table: IntArray, lengths: IntArray, maxSymbols: Int, tableBits: Int, bits: BitBuffer): Int {
        bits.ensureBits(16)
        var i = table[bits.peekBits(tableBits)]
        if (i >= maxSymbols) {
            var j = 1 shl (32 - tableBits)
            do {
                j = j ushr 1
                i = i shl 1
                if ((bits.buffer and j) != 0) i = i or 1
                if (j == 0) return -1
                i = table[i]
            } while (i >= maxSymbols)
        }
        val symLen = lengths[i]
        bits.removeBits(symLen)
        return i
    }
}
