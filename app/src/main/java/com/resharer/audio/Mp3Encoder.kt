package com.resharer.audio

import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib

/**
 * High-quality pure-JVM MP3 encoder backed by jump3r (pure-Java port of LAME 3.98.4).
 *
 * Uses the core `de.sciss.jump3r.mp3.Lame` engine directly so it has zero dependency on
 * `javax.sound.sampled` and zero native C/C++/NDK `.so` binaries.
 */
class Mp3Encoder(
    val sampleRate: Int,
    val channels: Int,
    val bitrate: Mp3Bitrate
) {
    init {
        require(sampleRate == 32000 || sampleRate == 44100 || sampleRate == 48000) {
            "Unsupported MPEG-1 sample rate: $sampleRate (expected 32000, 44100, or 48000)"
        }
        require(channels == 1 || channels == 2) {
            "Unsupported channel count: $channels (expected 1 or 2)"
        }
    }

    private val lame = Lame()
    private val gfp: LameGlobalFlags

    init {
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val psy = de.sciss.jump3r.mp3.PsyModel()
        val mpg = MPGLib()
        val common = Common()
        val intf = Interface()

        mpg.setModules(intf, common)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)

        gfp = lame.lame_init()
        id3.id3tag_init(gfp)
        gfp.num_channels = channels
        gfp.in_samplerate = sampleRate
        gfp.out_samplerate = sampleRate
        gfp.brate = bitrate.kbps
        gfp.mode = if (channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        gfp.quality = 5 // Balanced speed/quality on mobile ART
        gfp.bWriteVbrTag = false
        gfp.write_id3tag_automatic = false
        lame.lame_init_params(gfp)
    }

    fun encode(pcmSamples: ShortArray, sampleCountPerChannel: Int): ByteArray {
        if (sampleCountPerChannel <= 0) return ByteArray(0)
        val outBufSize = (1.25 * sampleCountPerChannel + 7200).toInt().coerceAtLeast(8192)
        val mp3Buf = ByteArray(outBufSize)

        // jump3r's lame_encode_buffer_int multiplies each sample by 1/65536 (1.5258789E-5f),
        // so shifting 16-bit signed PCM left by 16 places it into LAME's exact [-32768..32767] range.
        val bytesWritten = if (channels == 1) {
            val mono = IntArray(sampleCountPerChannel) { pcmSamples[it].toInt() shl 16 }
            lame.lame_encode_buffer_int(gfp, mono, mono, sampleCountPerChannel, mp3Buf, 0, mp3Buf.size)
        } else {
            val left = IntArray(sampleCountPerChannel)
            val right = IntArray(sampleCountPerChannel)
            for (i in 0 until sampleCountPerChannel) {
                left[i] = pcmSamples[i * 2].toInt() shl 16
                right[i] = pcmSamples[i * 2 + 1].toInt() shl 16
            }
            lame.lame_encode_buffer_int(gfp, left, right, sampleCountPerChannel, mp3Buf, 0, mp3Buf.size)
        }

        return if (bytesWritten > 0) mp3Buf.copyOf(bytesWritten) else ByteArray(0)
    }

    fun flush(): ByteArray {
        val mp3Buf = ByteArray(8192)
        val bytesWritten = lame.lame_encode_flush(gfp, mp3Buf, 0, mp3Buf.size)
        return if (bytesWritten > 0) mp3Buf.copyOf(bytesWritten) else ByteArray(0)
    }
}
