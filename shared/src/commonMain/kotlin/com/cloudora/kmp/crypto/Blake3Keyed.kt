package com.cloudora.kmp.crypto

/**
 * Pure Kotlin Multiplatform implementation of standard BLAKE3 keyed hash,
 * supporting arbitrary multi-block and multi-chunk Merkle trees.
 *
 * Returns the first 16 bytes (first 4 little-endian uint32 words) encoded as a
 * 32-character lowercase hexadecimal string.
 */
object Blake3Keyed {

    private const val BLOCK_LEN = 64
    private const val CHUNK_LEN = 1024

    private const val CHUNK_START = 1
    private const val CHUNK_END = 2
    private const val PARENT = 4
    private const val ROOT = 8
    private const val KEYED_HASH = 16

    private val IV = intArrayOf(
        0x6A09E667,
        0xBB67AE85.toInt(),
        0x3C6EF372,
        0xA54FF53A.toInt(),
        0x510E527F,
        0x9B05688C.toInt(),
        0x1F83D9AB,
        0x5BE0CD19,
    )

    private val PERM = intArrayOf(
        2, 6, 3, 10, 7, 0, 4, 13,
        1, 11, 12, 5, 9, 14, 15, 8,
    )

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun hash16Hex(key32: ByteArray, data: ByteArray): String {
        require(key32.size == 32) { "BLAKE3 keyed hash requires a 32-byte key, got ${key32.size}" }
        val keyWords = IntArray(8) { i -> readLeInt(key32, i * 4) }
        val hasher = Hasher(keyWords, KEYED_HASH)
        hasher.update(data)
        val outWords = hasher.finalizeRootWords()
        return wordsToHex16(outWords)
    }

    private fun g(state: IntArray, a: Int, b: Int, c: Int, d: Int, mx: Int, my: Int) {
        state[a] = state[a] + state[b] + mx
        state[d] = (state[d] xor state[a]).rotateRight(16)
        state[c] = state[c] + state[d]
        state[b] = (state[b] xor state[c]).rotateRight(12)
        state[a] = state[a] + state[b] + my
        state[d] = (state[d] xor state[a]).rotateRight(8)
        state[c] = state[c] + state[d]
        state[b] = (state[b] xor state[c]).rotateRight(7)
    }

    private fun round(state: IntArray, m: IntArray) {
        // Columns
        g(state, 0, 4, 8, 12, m[0], m[1])
        g(state, 1, 5, 9, 13, m[2], m[3])
        g(state, 2, 6, 10, 14, m[4], m[5])
        g(state, 3, 7, 11, 15, m[6], m[7])
        // Diagonals
        g(state, 0, 5, 10, 15, m[8], m[9])
        g(state, 1, 6, 11, 12, m[10], m[11])
        g(state, 2, 7, 8, 13, m[12], m[13])
        g(state, 3, 4, 9, 14, m[14], m[15])
    }

    private fun permute(m: IntArray) {
        val copy = m.copyOf()
        for (i in 0 until 16) {
            m[i] = copy[PERM[i]]
        }
    }

    private fun compress(
        chainingValue: IntArray,
        blockWords: IntArray,
        counter: Long,
        blockLen: Int,
        flags: Int,
    ): IntArray {
        val state = intArrayOf(
            chainingValue[0], chainingValue[1], chainingValue[2], chainingValue[3],
            chainingValue[4], chainingValue[5], chainingValue[6], chainingValue[7],
            IV[0], IV[1], IV[2], IV[3],
            counter.toInt(),
            (counter ushr 32).toInt(),
            blockLen,
            flags,
        )
        val m = blockWords.copyOf()
        for (r in 0 until 7) {
            round(state, m)
            if (r < 6) {
                permute(m)
            }
        }
        for (i in 0 until 8) {
            state[i] = state[i] xor state[i + 8]
            state[i + 8] = state[i + 8] xor chainingValue[i]
        }
        return state
    }

    private fun first8Words(state: IntArray): IntArray = IntArray(8) { state[it] }

    private fun bytesToBlockWords(block: ByteArray): IntArray =
        IntArray(16) { i -> readLeInt(block, i * 4) }

    private fun readLeInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun wordsToHex16(words: IntArray): String {
        val chars = CharArray(32)
        var pos = 0
        for (wIndex in 0 until 4) {
            val w = words[wIndex]
            for (byteIndex in 0 until 4) {
                val b = (w ushr (byteIndex * 8)) and 0xFF
                chars[pos++] = HEX_CHARS[b ushr 4]
                chars[pos++] = HEX_CHARS[b and 0x0F]
            }
        }
        return chars.concatToString()
    }

    private class Output(
        val inputChainingValue: IntArray,
        val blockWords: IntArray,
        val counter: Long,
        val blockLen: Int,
        val flags: Int,
    ) {
        fun chainingValue(): IntArray =
            first8Words(compress(inputChainingValue, blockWords, counter, blockLen, flags))

        fun rootWords(): IntArray =
            compress(inputChainingValue, blockWords, 0L, blockLen, flags or ROOT)
    }

    private fun parentOutput(
        leftChildCv: IntArray,
        rightChildCv: IntArray,
        keyWords: IntArray,
        flags: Int,
    ): Output {
        val blockWords = IntArray(16)
        leftChildCv.copyInto(blockWords, destinationOffset = 0, startIndex = 0, endIndex = 8)
        rightChildCv.copyInto(blockWords, destinationOffset = 8, startIndex = 0, endIndex = 8)
        return Output(
            inputChainingValue = keyWords,
            blockWords = blockWords,
            counter = 0L,
            blockLen = BLOCK_LEN,
            flags = flags or PARENT,
        )
    }

    private fun parentCv(
        leftChildCv: IntArray,
        rightChildCv: IntArray,
        keyWords: IntArray,
        flags: Int,
    ): IntArray = parentOutput(leftChildCv, rightChildCv, keyWords, flags).chainingValue()

    private class ChunkState(
        keyWords: IntArray,
        val chunkCounter: Long,
        val flags: Int,
    ) {
        private var chainingValue: IntArray = keyWords.copyOf()
        private val block = ByteArray(BLOCK_LEN)
        private var blockLen: Int = 0
        private var blocksCompressed: Int = 0

        fun len(): Int = BLOCK_LEN * blocksCompressed + blockLen

        private fun startFlag(): Int = if (blocksCompressed == 0) CHUNK_START else 0

        fun update(input: ByteArray, startOffset: Int, length: Int) {
            var offset = startOffset
            var remaining = length
            while (remaining > 0) {
                if (blockLen == BLOCK_LEN) {
                    val blockWords = bytesToBlockWords(block)
                    chainingValue = first8Words(
                        compress(
                            chainingValue = chainingValue,
                            blockWords = blockWords,
                            counter = chunkCounter,
                            blockLen = BLOCK_LEN,
                            flags = flags or startFlag(),
                        ),
                    )
                    blocksCompressed++
                    block.fill(0)
                    blockLen = 0
                }
                val want = BLOCK_LEN - blockLen
                val take = minOf(want, remaining)
                input.copyInto(block, destinationOffset = blockLen, startIndex = offset, endIndex = offset + take)
                blockLen += take
                offset += take
                remaining -= take
            }
        }

        fun output(): Output = Output(
            inputChainingValue = chainingValue,
            blockWords = bytesToBlockWords(block),
            counter = chunkCounter,
            blockLen = blockLen,
            flags = flags or startFlag() or CHUNK_END,
        )
    }

    private class Hasher(
        private val keyWords: IntArray,
        private val flags: Int,
    ) {
        private var chunkState = ChunkState(keyWords, 0L, flags)
        private val cvStack = ArrayList<IntArray>(54)

        private fun addChunkChainingValue(newCv: IntArray, totalChunks: Long) {
            var cv = newCv
            var tc = totalChunks
            while ((tc and 1L) == 0L) {
                val leftCv = cvStack.removeAt(cvStack.lastIndex)
                cv = parentCv(leftCv, cv, keyWords, flags)
                tc = tc ushr 1
            }
            cvStack.add(cv)
        }

        fun update(input: ByteArray) {
            var offset = 0
            while (offset < input.size) {
                if (chunkState.len() == CHUNK_LEN) {
                    val chunkCv = chunkState.output().chainingValue()
                    val totalChunks = chunkState.chunkCounter + 1L
                    addChunkChainingValue(chunkCv, totalChunks)
                    chunkState = ChunkState(keyWords, totalChunks, flags)
                }
                val want = CHUNK_LEN - chunkState.len()
                val take = minOf(want, input.size - offset)
                chunkState.update(input, offset, take)
                offset += take
            }
        }

        fun finalizeRootWords(): IntArray {
            var output = chunkState.output()
            var stackIndex = cvStack.size
            while (stackIndex > 0) {
                stackIndex--
                output = parentOutput(cvStack[stackIndex], output.chainingValue(), keyWords, flags)
            }
            return output.rootWords()
        }
    }
}
