package com.stat_resharer.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class Mp3EncoderTest {

    @Test
    fun encodesSineWaveToValidMpeg1Layer3Frames() {
        val sampleRate = 44100
        val channels = 2
        val totalSamplesPerCh = 44100 // 1 second
        val pcm = ShortArray(totalSamplesPerCh * channels)
        for (i in 0 until totalSamplesPerCh) {
            val v = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).toInt().toShort()
            pcm[i * 2] = v
            pcm[i * 2 + 1] = v
        }

        val encoder = Mp3Encoder(sampleRate = sampleRate, channels = channels, bitrate = Mp3Bitrate.KBPS_192)
        val encoded = encoder.encode(pcm, totalSamplesPerCh)
        val tail = encoder.flush()
        val full = encoded + tail

        assertTrue("Encoded MP3 must not be empty", full.size > 1000)
        // Check MPEG-1 Layer III syncword (0xFF 0xFB) on first frame
        assertEquals(0xFF, full[0].toInt() and 0xFF)
        assertEquals(0xFB, full[1].toInt() and 0xFF)
    }
}
