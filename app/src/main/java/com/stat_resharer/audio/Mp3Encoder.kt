package com.stat_resharer.audio

import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin MPEG-1 Layer III (MP3) CBR encoder.
 *
 * Accepts 16-bit signed PCM (mono or interleaved stereo) at 32000, 44100, or 48000 Hz
 * and emits ISO/IEC 11172-3 compliant self-contained CBR MP3 frames.
 */
class Mp3Encoder(
    val sampleRate: Int,
    val channels: Int,
    val bitrate: Mp3Bitrate
) {
    init {
        require(Mp3Tables.sampleRateIndex(sampleRate) >= 0) {
            "Unsupported MPEG-1 sample rate: $sampleRate (expected 32000, 44100, or 48000)"
        }
        require(channels == 1 || channels == 2) {
            "Unsupported channel count: $channels (expected 1 or 2)"
        }
    }

    private val sampleRateIdx = Mp3Tables.sampleRateIndex(sampleRate)
    private val sfbWidths = Mp3Tables.SFB_LONG_WIDTHS[sampleRateIdx]
    private val sideInfoBytes = if (channels == 1) 17 else 32

    // 512-sample polyphase FIFO per channel
    private val fifo = Array(channels) { DoubleArray(512) }
    private val fifoOffset = IntArray(channels) { 0 }

    // Previous 18 subband samples per band per channel for 36-tap MDCT overlap
    private val prevSubband = Array(channels) { Array(32) { DoubleArray(18) } }

    // Pending PCM buffer for partial frames (up to 1152 * channels shorts)
    private val pcmBuffer = ShortArray(SAMPLES_PER_FRAME * channels)
    private var pcmBufferCount = 0

    // Padding accumulator to hit exact average CBR bitrate (e.g. 44100 Hz)
    private var paddingRemainder = 0

    private val outStream = ByteArrayOutputStream(8192)

    fun encode(pcmSamples: ShortArray, sampleCountPerChannel: Int): ByteArray {
        outStream.reset()
        var srcIdx = 0
        var remaining = sampleCountPerChannel * channels

        while (remaining > 0) {
            val space = pcmBuffer.size - pcmBufferCount
            val toCopy = minOf(space, remaining)
            System.arraycopy(pcmSamples, srcIdx, pcmBuffer, pcmBufferCount, toCopy)
            srcIdx += toCopy
            pcmBufferCount += toCopy
            remaining -= toCopy

            if (pcmBufferCount == pcmBuffer.size) {
                encodeFrame(pcmBuffer)
                pcmBufferCount = 0
            }
        }
        return outStream.toByteArray()
    }

    fun flush(): ByteArray {
        outStream.reset()
        if (pcmBufferCount > 0) {
            pcmBuffer.fill(0, pcmBufferCount, pcmBuffer.size)
            encodeFrame(pcmBuffer)
            pcmBufferCount = 0
        }
        return outStream.toByteArray()
    }

    private fun encodeFrame(interleavedPcm: ShortArray) {
        val baseFrameSize = (144 * bitrate.kbps * 1000) / sampleRate
        val mod = (144 * bitrate.kbps * 1000) % sampleRate
        paddingRemainder += mod
        val padding = if (paddingRemainder >= sampleRate) {
            paddingRemainder -= sampleRate
            1
        } else {
            0
        }
        val frameSize = baseFrameSize + padding
        val mainDataBytes = frameSize - 4 - sideInfoBytes
        val bitsPerGranuleChannel = (mainDataBytes * 8) / (2 * channels)

        // 1. Run polyphase + MDCT for 2 granules x channels
        val mdctSpec = Array(2) { Array(channels) { DoubleArray(576) } }
        for (gr in 0 until 2) {
            val grSampleStart = gr * 576
            for (ch in 0 until channels) {
                val subbands = Array(18) { DoubleArray(32) }
                for (blk in 0 until 18) {
                    val realOffset = grSampleStart + blk * 32
                    push32Samples(ch, interleavedPcm, realOffset)
                    polyphaseAnalyze(ch, subbands[blk])
                }
                mdctGranule(ch, subbands, mdctSpec[gr][ch])
            }
        }

        // 2. Quantize & Huffman-encode each granule/channel
        val encodedGrCh = Array(2) { arrayOfNulls<EncodedGranule>(channels) }
        for (gr in 0 until 2) {
            for (ch in 0 until channels) {
                encodedGrCh[gr][ch] = quantizeAndEncode(mdctSpec[gr][ch], bitsPerGranuleChannel)
            }
        }

        // 3. Write 4-byte MPEG-1 Layer III header
        val bw = BitWriter(frameSize)
        bw.writeBits(0x7FF, 11) // Syncword
        bw.writeBits(3, 2)     // MPEG-1
        bw.writeBits(1, 2)     // Layer III
        bw.writeBits(1, 1)     // No CRC
        bw.writeBits(bitrate.mpeg1Index, 4)
        bw.writeBits(sampleRateIdx, 2)
        bw.writeBits(padding, 1)
        bw.writeBits(0, 1)     // Private bit
        bw.writeBits(if (channels == 1) 3 else 0, 2) // 3 = Mono, 0 = Stereo
        bw.writeBits(0, 2)     // Mode extension
        bw.writeBits(0, 1)     // Copyright
        bw.writeBits(1, 1)     // Original
        bw.writeBits(0, 2)     // Emphasis

        // 4. Write Side Information
        bw.writeBits(0, 9) // main_data_begin = 0 (self-contained frame)
        bw.writeBits(0, if (channels == 1) 5 else 3) // private_bits
        for (ch in 0 until channels) {
            bw.writeBits(0, 4) // scfsi[0..3] = 0
        }

        for (gr in 0 until 2) {
            for (ch in 0 until channels) {
                val enc = encodedGrCh[gr][ch]!!
                bw.writeBits(enc.part2_3Length, 12)
                bw.writeBits(enc.bigValues, 9)
                bw.writeBits(enc.globalGain, 8)
                bw.writeBits(0, 4) // scalefac_compress = 0 (0 scalefactor bits)
                bw.writeBits(0, 1) // window_switching_flag = 0
                bw.writeBits(enc.tableSelect0, 5)
                bw.writeBits(enc.tableSelect1, 5)
                bw.writeBits(enc.tableSelect2, 5)
                bw.writeBits(enc.region0Count, 4)
                bw.writeBits(enc.region1Count, 3)
                bw.writeBits(0, 1) // preflag
                bw.writeBits(0, 1) // scalefac_scale
                bw.writeBits(0, 1) // count1table_select = 0 (Table 32)
            }
        }

        // 5. Write main_data (Huffman bits for each granule/channel)
        for (gr in 0 until 2) {
            for (ch in 0 until channels) {
                val enc = encodedGrCh[gr][ch]!!
                enc.bits.writeTo(bw)
            }
        }

        // 6. Pad remainder of frame with zeros
        val bytes = bw.toExactBytes(frameSize)
        outStream.write(bytes)
    }

    private fun push32Samples(ch: Int, interleavedPcm: ShortArray, sampleStart: Int) {
        val f = fifo[ch]
        var off = fifoOffset[ch]
        for (i in 0 until 32) {
            off = (off - 1) and 511
            val pcmIdx = (sampleStart + i) * channels + ch
            f[off] = interleavedPcm[pcmIdx].toDouble() / 32768.0
        }
        fifoOffset[ch] = off
    }

    private fun polyphaseAnalyze(ch: Int, outBands: DoubleArray) {
        val f = fifo[ch]
        val off = fifoOffset[ch]
        val win = Mp3Tables.ENCODER_WINDOW
        val y = DoubleArray(64)
        for (i in 0 until 64) {
            var sum = 0.0
            for (j in 0 until 8) {
                val idx = (off + i + j * 64) and 511
                sum += f[idx] * win[i + j * 64]
            }
            y[i] = sum
        }
        val m = Mp3Tables.POLYPHASE_MATRIX
        for (k in 0 until 32) {
            var s = 0.0
            val row = m[k]
            for (i in 0 until 64) {
                s += row[i] * y[i]
            }
            outBands[k] = s
        }
    }

    private fun mdctGranule(ch: Int, subbands: Array<DoubleArray>, outSpec: DoubleArray) {
        val prev = prevSubband[ch]
        val cosTable = Mp3Tables.MDCT_COS
        val block36 = DoubleArray(36)

        for (sb in 0 until 32) {
            val prevBand = prev[sb]
            for (k in 0 until 18) {
                block36[k] = prevBand[k]
                val cur = subbands[k][sb]
                // Frequency inversion for odd subbands on odd time samples (ISO 11172-3)
                block36[18 + k] = if ((sb and 1) != 0 && (k and 1) != 0) -cur else cur
            }
            for (k in 0 until 18) {
                prevBand[k] = block36[18 + k]
            }

            val base = sb * 18
            for (i in 0 until 18) {
                var sum = 0.0
                val row = cosTable[i]
                for (k in 0 until 36) {
                    sum += block36[k] * row[k]
                }
                outSpec[base + i] = sum
            }
        }
    }

    private class EncodedGranule(
        val part2_3Length: Int,
        val bigValues: Int,
        val globalGain: Int,
        val tableSelect0: Int,
        val tableSelect1: Int,
        val tableSelect2: Int,
        val region0Count: Int,
        val region1Count: Int,
        val bits: BitWriter
    )

    private fun quantizeAndEncode(spec: DoubleArray, maxBits: Int): EncodedGranule {
        // Quick silence check
        var maxAbs = 0.0
        for (v in spec) {
            val av = abs(v)
            if (av > maxAbs) maxAbs = av
        }
        if (maxAbs < 1e-7) {
            return EncodedGranule(
                part2_3Length = 0,
                bigValues = 0,
                globalGain = 210,
                tableSelect0 = 0,
                tableSelect1 = 0,
                tableSelect2 = 0,
                region0Count = 0,
                region1Count = 0,
                bits = BitWriter(0)
            )
        }

        val q = IntArray(576)
        // Binary search globalGain in [80..255] so max(|q|) <= 3 and bitCount <= maxBits
        var low = 80
        var high = 255
        var bestGain = 210
        var bestEncoded: EncodedGranule? = null

        while (low <= high) {
            val mid = (low + high) ushr 1
            val step = 2.0.pow((mid - 210) / 4.0)
            val invStep = 1.0 / step

            var peak = 0
            for (i in 0 until 576) {
                val scaled = abs(spec[i]) * invStep
                val mag = floor(scaled.pow(0.75) + 0.4054).toInt()
                if (mag > peak) peak = mag
                q[i] = if (spec[i] >= 0.0) mag else -mag
            }

            if (peak > 3) {
                // Step too small -> need larger globalGain
                low = mid + 1
                continue
            }

            val candidate = encodeQuantized(q, mid)
            if (candidate.part2_3Length <= maxBits) {
                bestGain = mid
                bestEncoded = candidate
                high = mid - 1 // Try smaller step (higher quality)
            } else {
                low = mid + 1
            }
        }

        return bestEncoded ?: run {
            val step = 2.0.pow((bestGain - 210) / 4.0)
            val invStep = 1.0 / step
            for (i in 0 until 576) {
                val mag = floor((abs(spec[i]) * invStep).pow(0.75) + 0.4054).toInt().coerceAtMost(3)
                q[i] = if (spec[i] >= 0.0) mag else -mag
            }
            encodeQuantized(q, bestGain)
        }
    }

    private fun encodeQuantized(q: IntArray, globalGain: Int): EncodedGranule {
        // Trim trailing zeros
        var end = 576
        while (end > 0 && q[end - 1] == 0) {
            end--
        }

        // Count1 region: trailing quadruples where every |q[i]| <= 1
        var count1Start = end
        while (count1Start >= 4) {
            val canQuad = (count1Start - 4 until count1Start).all { abs(q[it]) <= 1 }
            if (canQuad) count1Start -= 4 else break
        }
        // big_values must be even (pairs)
        if ((count1Start and 1) != 0) {
            count1Start++
            if (count1Start > end) count1Start = end and 1.inv()
        }

        val bigValues = count1Start / 2
        val bigCount = bigValues * 2

        // Pick smallest Huffman table that fits max(|q|) in big_values
        var bigPeak = 0
        for (i in 0 until bigCount) {
            val a = abs(q[i])
            if (a > bigPeak) bigPeak = a
        }
        val table = when {
            bigPeak <= 1 -> Mp3Tables.HUFF_1
            bigPeak <= 2 -> Mp3Tables.HUFF_2
            else -> Mp3Tables.HUFF_5
        }

        // Map all big_values into region0 (or region0 + region1 + region2 using same table)
        // Region0 covers sfb[0..region0Count]; set region0Count=7, region1Count=14 to cover all 576 lines cleanly
        val bw = BitWriter(256)
        for (i in 0 until bigCount step 2) {
            val x = q[i]
            val y = q[i + 1]
            val ax = abs(x).coerceAtMost(table.maxVal)
            val ay = abs(y).coerceAtMost(table.maxVal)
            val idx = ax * (table.maxVal + 1) + ay
            bw.writeBits(table.codes[idx], table.lengths[idx])
            if (ax > 0) bw.writeBits(if (x < 0) 1 else 0, 1)
            if (ay > 0) bw.writeBits(if (y < 0) 1 else 0, 1)
        }

        // Encode count1 quadruples up to `end`
        var i = bigCount
        while (i + 3 < end) {
            val v = q[i]
            val w = q[i + 1]
            val x = q[i + 2]
            val y = q[i + 3]
            val av = if (v != 0) 1 else 0
            val aw = if (w != 0) 1 else 0
            val ax = if (x != 0) 1 else 0
            val ay = if (y != 0) 1 else 0
            val qIdx = (av shl 3) or (aw shl 2) or (ax shl 1) or ay
            bw.writeBits(Mp3Tables.HUFF_32_CODES[qIdx], Mp3Tables.HUFF_32_LENGTHS[qIdx])
            if (av != 0) bw.writeBits(if (v < 0) 1 else 0, 1)
            if (aw != 0) bw.writeBits(if (w < 0) 1 else 0, 1)
            if (ax != 0) bw.writeBits(if (x < 0) 1 else 0, 1)
            if (ay != 0) bw.writeBits(if (y < 0) 1 else 0, 1)
            i += 4
        }

        val tId = if (bigValues > 0) table.id else 0
        return EncodedGranule(
            part2_3Length = bw.bitCount,
            bigValues = bigValues,
            globalGain = globalGain,
            tableSelect0 = tId,
            tableSelect1 = tId,
            tableSelect2 = tId,
            region0Count = 7,
            region1Count = 13,
            bits = bw
        )
    }

    private class BitWriter(initialBytes: Int) {
        private var buf = ByteArray(initialBytes.coerceAtLeast(16))
        var bitCount = 0
            private set

        fun writeBits(value: Int, numBits: Int) {
            if (numBits <= 0) return
            ensureCapacity((bitCount + numBits + 7) ushr 3)
            for (shift in numBits - 1 downTo 0) {
                val bit = (value ushr shift) and 1
                val byteIdx = bitCount ushr 3
                val bitInByte = 7 - (bitCount and 7)
                if (bit != 0) {
                    buf[byteIdx] = (buf[byteIdx].toInt() or (1 shl bitInByte)).toByte()
                }
                bitCount++
            }
        }

        fun writeTo(target: BitWriter) {
            val fullBytes = bitCount ushr 3
            for (i in 0 until fullBytes) {
                target.writeBits(buf[i].toInt() and 0xFF, 8)
            }
            val rem = bitCount and 7
            if (rem > 0) {
                val tail = (buf[fullBytes].toInt() and 0xFF) ushr (8 - rem)
                target.writeBits(tail, rem)
            }
        }

        fun toExactBytes(exactSize: Int): ByteArray {
            val out = ByteArray(exactSize)
            val copyLen = minOf(exactSize, (bitCount + 7) ushr 3)
            System.arraycopy(buf, 0, out, 0, copyLen)
            return out
        }

        private fun ensureCapacity(neededBytes: Int) {
            if (neededBytes <= buf.size) return
            val next = ByteArray(maxOf(buf.size * 2, neededBytes))
            System.arraycopy(buf, 0, next, 0, buf.size)
            buf = next
        }
    }

    companion object {
        const val SAMPLES_PER_FRAME = 1152
    }
}
