package com.resharer.audio

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

data class Id3Metadata(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val coverBytes: ByteArray? = null,
    val coverMimeType: String = "image/jpeg"
)

/**
 * Pure-Kotlin ID3v2.3 reader and writer supporting Title (TIT2), Artist (TPE1),
 * Album (TALB), and embedded Cover Art (APIC).
 *
 * Strips any existing ID3v2 header when writing so audio frames remain untouched.
 */
object Id3TagEditor {

    private val UTF16_LE = Charset.forName("UTF-16LE")
    private val ISO_8859_1 = Charsets.ISO_8859_1

    fun readTags(mp3Bytes: ByteArray): Id3Metadata {
        val tagSize = findId3v2TotalSize(mp3Bytes)
        if (tagSize <= 10) return Id3Metadata()

        var title = ""
        var artist = ""
        var album = ""
        var coverBytes: ByteArray? = null
        var coverMime = "image/jpeg"

        var pos = 10
        val end = minOf(tagSize, mp3Bytes.size)
        while (pos + 10 <= end) {
            val id = String(mp3Bytes, pos, 4, ISO_8859_1)
            if (id[0].code == 0) break // Padding
            val frameSize = readBigEndianInt(mp3Bytes, pos + 4)
            if (frameSize <= 0 || pos + 10 + frameSize > end) break

            val payloadStart = pos + 10
            when (id) {
                "TIT2" -> title = decodeTextFrame(mp3Bytes, payloadStart, frameSize)
                "TPE1" -> artist = decodeTextFrame(mp3Bytes, payloadStart, frameSize)
                "TALB" -> album = decodeTextFrame(mp3Bytes, payloadStart, frameSize)
                "APIC" -> {
                    val apic = decodeApicFrame(mp3Bytes, payloadStart, frameSize)
                    if (apic != null) {
                        coverMime = apic.first
                        coverBytes = apic.second
                    }
                }
            }
            pos += 10 + frameSize
        }

        return Id3Metadata(
            title = title,
            artist = artist,
            album = album,
            coverBytes = coverBytes,
            coverMimeType = coverMime
        )
    }

    fun writeTags(mp3Bytes: ByteArray, metadata: Id3Metadata): ByteArray {
        val existingTagSize = findId3v2TotalSize(mp3Bytes)
        val audioStart = existingTagSize.coerceIn(0, mp3Bytes.size)

        val body = ByteArrayOutputStream()
        if (metadata.title.isNotBlank()) writeTextFrame(body, "TIT2", metadata.title.trim())
        if (metadata.artist.isNotBlank()) writeTextFrame(body, "TPE1", metadata.artist.trim())
        if (metadata.album.isNotBlank()) writeTextFrame(body, "TALB", metadata.album.trim())
        val cover = metadata.coverBytes
        if (cover != null && cover.isNotEmpty()) {
            writeApicFrame(body, metadata.coverMimeType, cover)
        }

        val tagBody = body.toByteArray()
        val out = ByteArrayOutputStream(10 + tagBody.size + (mp3Bytes.size - audioStart))
        if (tagBody.isNotEmpty()) {
            // ID3v2.3 header: "ID3", version 3.0, flags 0, syncsafe size
            out.write('I'.code)
            out.write('D'.code)
            out.write('3'.code)
            out.write(0x03)
            out.write(0x00)
            out.write(0x00)
            out.write(encodeSyncSafeInt(tagBody.size))
            out.write(tagBody)
        }
        out.write(mp3Bytes, audioStart, mp3Bytes.size - audioStart)
        return out.toByteArray()
    }

    private fun writeTextFrame(out: ByteArrayOutputStream, frameId: String, text: String) {
        val encoded = text.toByteArray(UTF16_LE)
        val payloadSize = 1 + 2 + encoded.size // encoding (0x01) + BOM (FF FE) + UTF-16LE bytes
        out.write(frameId.toByteArray(ISO_8859_1))
        out.write(encodeBigEndianInt(payloadSize))
        out.write(0x00) // Flags byte 1
        out.write(0x00) // Flags byte 2
        out.write(0x01) // UTF-16 with BOM
        out.write(0xFF)
        out.write(0xFE)
        out.write(encoded)
    }

    private fun writeApicFrame(out: ByteArrayOutputStream, mimeType: String, imageBytes: ByteArray) {
        val mimeBytes = mimeType.toByteArray(ISO_8859_1)
        // encoding (0x00) + mime + 0x00 + pictureType (0x03 front cover) + description (0x00) + imageBytes
        val payloadSize = 1 + mimeBytes.size + 1 + 1 + 1 + imageBytes.size
        out.write("APIC".toByteArray(ISO_8859_1))
        out.write(encodeBigEndianInt(payloadSize))
        out.write(0x00)
        out.write(0x00)
        out.write(0x00) // ISO-8859-1 for mime/description
        out.write(mimeBytes)
        out.write(0x00)
        out.write(0x03) // Front cover
        out.write(0x00) // Empty description terminator
        out.write(imageBytes)
    }

    private fun decodeTextFrame(bytes: ByteArray, start: Int, size: Int): String {
        if (size <= 1) return ""
        val encoding = bytes[start].toInt() and 0xFF
        val dataStart = start + 1
        val dataLen = size - 1
        return when (encoding) {
            0 -> String(bytes, dataStart, dataLen, ISO_8859_1).trim('\u0000', ' ')
            1 -> {
                if (dataLen >= 2 && bytes[dataStart] == 0xFF.toByte() && bytes[dataStart + 1] == 0xFE.toByte()) {
                    String(bytes, dataStart + 2, dataLen - 2, UTF16_LE).trim('\u0000', ' ')
                } else {
                    String(bytes, dataStart, dataLen, Charsets.UTF_16).trim('\u0000', ' ')
                }
            }
            3 -> String(bytes, dataStart, dataLen, Charsets.UTF_8).trim('\u0000', ' ')
            else -> ""
        }
    }

    private fun decodeApicFrame(bytes: ByteArray, start: Int, size: Int): Pair<String, ByteArray>? {
        if (size <= 4) return null
        val encoding = bytes[start].toInt() and 0xFF
        var pos = start + 1
        val end = start + size
        val mimeEnd = indexOfZero(bytes, pos, end)
        if (mimeEnd < 0) return null
        val mime = String(bytes, pos, mimeEnd - pos, ISO_8859_1).ifBlank { "image/jpeg" }
        pos = mimeEnd + 1 // skip null
        if (pos >= end) return null
        pos += 1 // skip picture type byte
        // skip description terminator (1 byte for ISO-8859-1/UTF-8, 2 bytes for UTF-16)
        pos = if (encoding == 1 || encoding == 2) {
            var p = pos
            while (p + 1 < end && !(bytes[p].toInt() == 0 && bytes[p + 1].toInt() == 0)) {
                p += 2
            }
            p + 2
        } else {
            val descEnd = indexOfZero(bytes, pos, end)
            if (descEnd < 0) end else descEnd + 1
        }
        if (pos >= end) return null
        return mime to bytes.copyOfRange(pos, end)
    }

    private fun indexOfZero(bytes: ByteArray, from: Int, to: Int): Int {
        for (i in from until to) {
            if (bytes[i].toInt() == 0) return i
        }
        return -1
    }

    internal fun findId3v2TotalSize(bytes: ByteArray): Int {
        if (bytes.size < 10) return 0
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return 0
        }
        val bodySize = decodeSyncSafeInt(bytes, 6)
        return 10 + bodySize
    }

    private fun encodeSyncSafeInt(value: Int): ByteArray = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun decodeSyncSafeInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)

    private fun encodeBigEndianInt(value: Int): ByteArray = byteArrayOf(
        ((value ushr 24) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
