package com.resharer.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder

/**
 * Decodes the audio track of an MP4/video Uri to PCM using Android's MediaExtractor + MediaCodec
 * and encodes it to a standard .mp3 file using the pure-Kotlin [Mp3Encoder].
 */
object VideoToMp3Converter {

    suspend fun convertToTempFile(
        context: Context,
        sourceUri: Uri,
        bitrate: Mp3Bitrate,
        outputTempFile: File,
        onProgress: (Float) -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var fos: FileOutputStream? = null

        try {
            extractor.setDataSource(context, sourceUri, null)
            val audioTrackIndex = findAudioTrackIndex(extractor)
            if (audioTrackIndex < 0) {
                throw NoAudioTrackException("This video has no audio track")
            }

            extractor.selectTrack(audioTrackIndex)
            val inputFormat = extractor.getTrackFormat(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw NoAudioTrackException("Unsupported audio track format")
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                1L
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            fos = FileOutputStream(outputTempFile)

            var inputSampleRate = inputFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var inputChannels = inputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var encoder: Mp3Encoder? = null

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        inputSampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, inputSampleRate)
                        inputChannels = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, inputChannels)
                        encoder = createEncoderForInput(inputSampleRate, inputChannels, bitrate)
                    }

                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            if (encoder == null) {
                                encoder = createEncoderForInput(inputSampleRate, inputChannels, bitrate)
                            }
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val rawShorts = ShortArray(shortBuf.remaining())
                            shortBuf.get(rawShorts)

                            val (normalizedShorts, samplesPerCh) = normalizePcm(
                                raw = rawShorts,
                                inSampleRate = inputSampleRate,
                                inChannels = inputChannels,
                                targetSampleRate = encoder.sampleRate,
                                targetChannels = encoder.channels
                            )
                            val encoded = encoder.encode(normalizedShorts, samplesPerCh)
                            if (encoded.isNotEmpty()) {
                                fos.write(encoded)
                            }

                            if (durationUs > 1L && bufferInfo.presentationTimeUs > 0L) {
                                onProgress((bufferInfo.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 0.99f))
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            encoder?.let {
                val tail = it.flush()
                if (tail.isNotEmpty()) fos.write(tail)
            }
            fos.flush()
            onProgress(1f)
        } catch (t: Throwable) {
            runCatching { outputTempFile.delete() }
            throw t
        } finally {
            runCatching { fos?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun createEncoderForInput(
        inSampleRate: Int,
        inChannels: Int,
        bitrate: Mp3Bitrate
    ): Mp3Encoder {
        val targetRate = if (inSampleRate == 32000 || inSampleRate == 44100 || inSampleRate == 48000) inSampleRate else 44100
        val targetCh = if (inChannels <= 1) 1 else 2
        return Mp3Encoder(sampleRate = targetRate, channels = targetCh, bitrate = bitrate)
    }

    private fun normalizePcm(
        raw: ShortArray,
        inSampleRate: Int,
        inChannels: Int,
        targetSampleRate: Int,
        targetChannels: Int
    ): Pair<ShortArray, Int> {
        val inSamples = raw.size / inChannels.coerceAtLeast(1)
        if (inSamples == 0) return ShortArray(0) to 0

        // Downmix >2 channels to stereo if needed
        val chNormalized = if (inChannels == targetChannels) {
            raw
        } else {
            ShortArray(inSamples * targetChannels).also { out ->
                for (i in 0 until inSamples) {
                    val base = i * inChannels
                    if (targetChannels == 1) {
                        out[i] = raw[base]
                    } else {
                        out[i * 2] = raw[base]
                        out[i * 2 + 1] = if (inChannels > 1) raw[base + 1] else raw[base]
                    }
                }
            }
        }

        if (inSampleRate == targetSampleRate) {
            return chNormalized to inSamples
        }

        // Linear resample to 44100 Hz
        val ratio = inSampleRate.toDouble() / targetSampleRate.toDouble()
        val outSamples = ((inSamples * targetSampleRate.toLong()) / inSampleRate).toInt().coerceAtLeast(1)
        val resampled = ShortArray(outSamples * targetChannels)
        for (i in 0 until outSamples) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inSamples - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inSamples - 1)
            val frac = srcPos - idx0
            for (ch in 0 until targetChannels) {
                val s0 = chNormalized[idx0 * targetChannels + ch].toDouble()
                val s1 = chNormalized[idx1 * targetChannels + ch].toDouble()
                resampled[i * targetChannels + ch] = (s0 + (s1 - s0) * frac).toInt().toShort()
            }
        }
        return resampled to outSamples
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultValue: Int): Int {
        return if (containsKey(key)) getInteger(key) else defaultValue
    }

    private const val TIMEOUT_US = 10_000L
}
