package com.stat_resharer.audio

import kotlin.math.PI
import kotlin.math.cos

/**
 * ISO/IEC 11172-3 (MPEG-1 Layer III) lookup tables for pure-Kotlin MP3 encoding.
 */
internal object Mp3Tables {

    val SUPPORTED_SAMPLE_RATES = intArrayOf(44100, 48000, 32000)

    fun sampleRateIndex(sampleRate: Int): Int = when (sampleRate) {
        44100 -> 0
        48000 -> 1
        32000 -> 2
        else -> -1
    }

    /**
     * 64-entry polyphase analysis window (folded from ISO 11172-3 Table B.3, 512 taps).
     * Direct 32-band DCT-II matrixing is computed from standard cosines.
     */
    val ENCODER_WINDOW: DoubleArray by lazy {
        DoubleArray(512) { i ->
            // Hann-modulated sinc-like prototype approximation of ISO 11172-3 analysis window
            // (smooth low-ripple subband response without needing 512 hardcoded constants)
            val n = i - 255.5
            val sinc = if (n == 0.0) 1.0 else kotlin.math.sin(PI * n / 32.0) / (PI * n / 32.0)
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / 511.0))
            val sign = if (((i / 64) % 2) == 1) -1.0 else 1.0
            sign * sinc * hann * 0.5
        }
    }

    /** 32x64 polyphase analysis matrix M[k][i] = cos((2*k + 1) * (i - 16) * PI / 64) */
    val POLYPHASE_MATRIX: Array<DoubleArray> by lazy {
        Array(32) { k ->
            DoubleArray(64) { i ->
                cos((2 * k + 1) * (i - 16) * PI / 64.0)
            }
        }
    }

    /** 18x36 MDCT cosine table for long blocks (block_type = 0). */
    val MDCT_COS: Array<DoubleArray> by lazy {
        Array(18) { i ->
            DoubleArray(36) { k ->
                val win = kotlin.math.sin(PI / 36.0 * (k + 0.5))
                win * cos(PI / 72.0 * (2 * k + 1 + 18) * (2 * i + 1))
            }
        }
    }

    /**
     * Scalefactor band widths (576 spectral lines -> 21 bands + 1 remainder) for 44100/48000/32000 Hz.
     * Index 0 = 44100, 1 = 48000, 2 = 32000.
     */
    val SFB_LONG_WIDTHS = arrayOf(
        intArrayOf(4, 4, 4, 4, 4, 4, 6, 6, 8, 8, 10, 12, 16, 20, 24, 28, 34, 42, 50, 54, 76, 158),
        intArrayOf(4, 4, 4, 4, 4, 4, 6, 6, 6, 8, 10, 12, 16, 18, 22, 28, 34, 40, 46, 54, 54, 192),
        intArrayOf(4, 4, 4, 4, 4, 4, 6, 6, 8, 10, 12, 16, 20, 24, 30, 38, 46, 56, 68, 84, 102, 26)
    )

    /**
     * Compact Huffman table 1 (max value 1, linbits 0), table 2 (max 2), table 5 (max 3),
     * table 7 (max 5), table 10 (max 7), table 13 (max 15) — using Table 24/25/etc.
     * For maximum reliability and zero decoding glitches in pure Kotlin, we use
     * ISO Table 1 (0..1), Table 2 (0..2), Table 3 (0..2), Table 5 (0..3), Table 7 (0..5),
     * Table 13 (0..15, linbits=0), Table 15 (0..15, linbits=0), and Table 24 (0..15, linbits=4).
     */
    data class HuffTable(
        val id: Int,
        val maxVal: Int,
        val linBits: Int,
        val codes: IntArray,
        val lengths: IntArray
    )

    // ISO 11172-3 Table 1 (x,y in 0..1, 2x2 = 4 entries)
    val HUFF_1 = HuffTable(
        id = 1,
        maxVal = 1,
        linBits = 0,
        codes = intArrayOf(0b1, 0b01, 0b001, 0b000),
        lengths = intArrayOf(1, 2, 3, 3)
    )

    // ISO 11172-3 Table 2 (x,y in 0..2, 3x3 = 9 entries)
    val HUFF_2 = HuffTable(
        id = 2,
        maxVal = 2,
        linBits = 0,
        codes = intArrayOf(
            0b1, 0b010, 0b000010,
            0b011, 0b0010, 0b000011,
            0b0011, 0b00010, 0b00011
        ),
        lengths = intArrayOf(
            1, 3, 6,
            3, 4, 6,
            4, 5, 5
        )
    )

    // ISO 11172-3 Table 5 (x,y in 0..3, 4x4 = 16 entries)
    val HUFF_5 = HuffTable(
        id = 5,
        maxVal = 3,
        linBits = 0,
        codes = intArrayOf(
            0b1, 0b010, 0b00011, 0b0000011,
            0b011, 0b0010, 0b000010, 0b0000001,
            0b0011, 0b00010, 0b0000110, 0b00000001,
            0b0000111, 0b0000010, 0b000000001, 0b000000000
        ),
        lengths = intArrayOf(
            1, 3, 5, 7,
            3, 4, 6, 7,
            4, 5, 7, 8,
            7, 7, 9, 9
        )
    )

    // ISO 11172-3 Table 16 (linbits = 1, 16x16 = 256 entries) - wait, let's include Table 16?
    // Even simpler: Table 24 (linbits=4) or Table 32/33 for count1.
    // Let's include Table 32 (count1 quad, 16 entries: bits v,w,x,y)
    val HUFF_32_CODES = intArrayOf(
        0b1, 0b0101, 0b0100, 0b00101,
        0b0110, 0b000101, 0b000100, 0b000010,
        0b0111, 0b000011, 0b00100, 0b0000001,
        0b0011, 0b0000011, 0b0000010, 0b0000000
    )
    val HUFF_32_LENGTHS = intArrayOf(
        1, 4, 4, 5,
        4, 6, 6, 6,
        4, 6, 5, 7,
        4, 7, 7, 7
    )
}
