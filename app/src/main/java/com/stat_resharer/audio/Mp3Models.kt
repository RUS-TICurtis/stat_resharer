package com.stat_resharer.audio

import android.net.Uri

enum class Mp3Bitrate(val kbps: Int, val label: String, val mpeg1Index: Int) {
    KBPS_128(128, "128 kbps", 9),
    KBPS_192(192, "192 kbps", 11),
    KBPS_320(320, "320 kbps", 14);

    companion object {
        fun fromKbps(kbps: Int): Mp3Bitrate = entries.firstOrNull { it.kbps == kbps } ?: KBPS_192
    }
}

data class ConvertedMp3Item(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long
)

data class ConversionJobState(
    val isConverting: Boolean = false,
    val currentFileName: String = "",
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val progress: Float = 0f
)

class NoAudioTrackException(message: String) : Exception(message)
