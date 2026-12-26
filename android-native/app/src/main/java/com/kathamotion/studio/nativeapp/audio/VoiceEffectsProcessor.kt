package com.kathamotion.studio.nativeapp.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure-Kotlin PCM Voice FX DSP (robot, ghost, demon, deity, chipmunk)
 * plus real audio waveform peak extraction for the Multi-Track Timeline Dope Sheet.
 */
object VoiceEffectsProcessor {

    val PRESETS = listOf("normal", "robot", "ghost", "demon", "deity", "chipmunk")

    fun applyVoiceFx(pcm: ShortArray, sampleRate: Int, fxMode: String): ShortArray {
        if (pcm.isEmpty() || fxMode.isBlank() || fxMode == "normal") return pcm
        return when (fxMode.lowercase()) {
            "robot" -> {
                val out = ShortArray(pcm.size)
                val modFreq = 58.0 / sampleRate.toDouble()
                for (i in pcm.indices) {
                    val s = pcm[i].toDouble() / 32768.0
                    val ring = sin(2.0 * PI * modFreq * i)
                    val crushed = ((s * 0.65 + s * ring * 0.65) * 14.0).toInt() / 14.0
                    out[i] = (crushed.coerceIn(-0.98, 0.98) * 32767.0).toInt().toShort()
                }
                out
            }
            "ghost" -> {
                val d1 = (sampleRate * 0.14).toInt()
                val d2 = (sampleRate * 0.29).toInt()
                val d3 = (sampleRate * 0.45).toInt()
                val out = ShortArray(pcm.size)
                for (i in pcm.indices) {
                    var v = pcm[i].toFloat() * 0.72f
                    if (i >= d1) v += pcm[i - d1] * 0.42f
                    if (i >= d2) v += pcm[i - d2] * 0.28f
                    if (i >= d3) v += pcm[i - d3] * 0.16f
                    out[i] = v.coerceIn(-32000f, 32000f).toInt().toShort()
                }
                out
            }
            "demon" -> {
                // Lower pitch resample (0.74x) + warm soft saturation + subtle growl echo
                val ratio = 0.74
                val outLen = max(1, (pcm.size / ratio).toInt().coerceAtMost(pcm.size))
                val out = ShortArray(outLen)
                val d = (sampleRate * 0.045).toInt()
                for (i in 0 until outLen) {
                    val pos = i * ratio
                    val idx = pos.toInt().coerceIn(0, pcm.size - 1)
                    val next = min(pcm.size - 1, idx + 1)
                    val frac = pos - idx
                    val interp = pcm[idx] * (1.0 - frac) + pcm[next] * frac
                    val echo = if (i >= d) out[i - d] * 0.22 else 0.0
                    val sat = tanh((interp / 32768.0) * 1.45 + echo / 32768.0)
                    out[i] = (sat.coerceIn(-0.98, 0.98) * 32767.0).toInt().toShort()
                }
                out
            }
            "deity" -> {
                // Ethereal shimmer chorus + wide temple reverb tail
                val d1 = (sampleRate * 0.09).toInt()
                val d2 = (sampleRate * 0.18).toInt()
                val d3 = (sampleRate * 0.31).toInt()
                val out = ShortArray(pcm.size)
                for (i in pcm.indices) {
                    val mod = (sin(i * 0.0007) * 6.0).toInt()
                    val i1 = (i - d1 + mod).coerceIn(0, pcm.size - 1)
                    var v = pcm[i].toFloat() * 0.76f
                    if (i >= d1) v += pcm[i1] * 0.34f
                    if (i >= d2) v += pcm[i - d2] * 0.24f
                    if (i >= d3) v += pcm[i - d3] * 0.14f
                    out[i] = v.coerceIn(-32000f, 32000f).toInt().toShort()
                }
                out
            }
            "chipmunk" -> {
                val ratio = 1.38
                val outLen = max(1, (pcm.size / ratio).toInt())
                val out = ShortArray(outLen)
                for (i in 0 until outLen) {
                    val pos = i * ratio
                    val idx = pos.toInt().coerceIn(0, pcm.size - 1)
                    val next = min(pcm.size - 1, idx + 1)
                    val frac = pos - idx
                    out[i] = (pcm[idx] * (1.0 - frac) + pcm[next] * frac).toInt().coerceIn(-32767, 32767).toShort()
                }
                out
            }
            else -> pcm
        }
    }

    /** Extracts normalized [0f..1f] amplitude peaks from any WAV/MP3/M4A file for timeline display. */
    fun extractWaveformPeaks(path: String, bins: Int = 96): FloatArray {
        val file = File(path)
        if (!file.exists() || file.length() < 44L) return FloatArray(0)
        // Fast path for PCM WAV
        if (file.extension.lowercase() == "wav") {
            return try {
                val bytes = file.readBytes()
                val dataOffset = findWavDataOffset(bytes)
                val samples = (bytes.size - dataOffset) / 2
                if (samples <= 0) return FloatArray(0)
                val out = FloatArray(bins)
                val step = max(1, samples / bins)
                var maxPeak = 0.001f
                for (b in 0 until bins) {
                    val start = b * step
                    val end = min(samples, start + step)
                    var pk = 0f
                    var i = start
                    while (i < end) {
                        val off = dataOffset + i * 2
                        if (off + 1 < bytes.size) {
                            val s = ((bytes[off + 1].toInt() shl 8) or (bytes[off].toInt() and 0xFF)).toShort()
                            val a = abs(s.toFloat()) / 32768f
                            if (a > pk) pk = a
                        }
                        i += max(1, step / 16)
                    }
                    out[b] = pk
                    if (pk > maxPeak) maxPeak = pk
                }
                for (b in out.indices) out[b] = (out[b] / maxPeak).coerceIn(0.04f, 1f)
                out
            } catch (_: Exception) {
                FloatArray(0)
            }
        }
        // Generic MediaExtractor + MediaCodec path (MP3/M4A/AAC)
        return try {
            val ext = MediaExtractor()
            ext.setDataSource(path)
            var track = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ext.trackCount) {
                val f = ext.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i; fmt = f; break
                }
            }
            if (track < 0 || fmt == null) { ext.release(); return FloatArray(0) }
            ext.selectTrack(track)
            val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(fmt, null, null, 0)
            codec.start()
            val rawPeaks = ArrayList<Float>(512)
            val info = MediaCodec.BufferInfo()
            var eos = false
            var iterations = 0
            while (!eos && iterations < 4000) {
                iterations++
                val inIdx = codec.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)!!
                    val sz = ext.readSampleData(buf, 0)
                    if (sz < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        codec.queueInputBuffer(inIdx, 0, sz, ext.sampleTime, 0)
                        ext.advance()
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size >= 2) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        var pk = 0f
                        var p = info.offset
                        val end = min(outBuf.limit(), info.offset + info.size - 1)
                        while (p < end) {
                            val v = abs(outBuf.getShort(p).toFloat()) / 32768f
                            if (v > pk) pk = v
                            p += 16
                        }
                        rawPeaks.add(pk)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) eos = true
                }
            }
            codec.stop(); codec.release(); ext.release()
            if (rawPeaks.isEmpty()) return FloatArray(0)
            val out = FloatArray(bins)
            var maxPeak = 0.001f
            for (b in 0 until bins) {
                val s = (b * rawPeaks.size) / bins
                val e = max(s + 1, ((b + 1) * rawPeaks.size) / bins)
                var pk = 0f
                for (i in s until min(rawPeaks.size, e)) if (rawPeaks[i] > pk) pk = rawPeaks[i]
                out[b] = pk
                if (pk > maxPeak) maxPeak = pk
            }
            for (b in out.indices) out[b] = (out[b] / maxPeak).coerceIn(0.05f, 1f)
            out
        } catch (_: Exception) {
            FloatArray(0)
        }
    }

    private fun findWavDataOffset(bytes: ByteArray): Int {
        var i = 12
        while (i + 8 < bytes.size) {
            val id = String(bytes, i, 4, Charsets.US_ASCII)
            val sz = (bytes[i + 4].toInt() and 0xFF) or
                ((bytes[i + 5].toInt() and 0xFF) shl 8) or
                ((bytes[i + 6].toInt() and 0xFF) shl 16) or
                ((bytes[i + 7].toInt() and 0xFF) shl 24)
            if (id == "data") return i + 8
            if (sz <= 0) break
            i += 8 + sz
        }
        return 44.coerceAtMost(bytes.size)
    }

    /** Generates a clean synthetic preview waveform from shot TTS/BGM text when no audio file is attached. */
    fun estimateProjectWaveform(shots: org.json.JSONArray?, totalSec: Float, bins: Int = 96): FloatArray {
        val out = FloatArray(bins)
        if (shots == null || totalSec <= 0.05f) return out
        var acc = 0f
        for (i in 0 until shots.length()) {
            val sh = shots.optJSONObject(i) ?: continue
            val dur = max(0.2f, sh.optDouble("duration", 3.0).toFloat())
            val txt = sh.optString("tts_text").ifBlank { sh.optString("caption") }
            val hasBgm = sh.optString("bgm").let { it.isNotBlank() && it != "silence" }
            val sBin = ((acc / totalSec) * bins).toInt().coerceIn(0, bins - 1)
            val eBin = (((acc + dur) / totalSec) * bins).toInt().coerceIn(sBin + 1, bins)
            for (b in sBin until eBin) {
                val frac = (b - sBin).toFloat() / max(1, eBin - sBin)
                val speech = if (txt.isNotBlank()) (0.35f + 0.55f * abs(sin((b * 1.9f) + txt.length))) * (if (frac in 0.05f..0.92f) 1f else 0.25f) else 0f
                val bgm = if (hasBgm) 0.16f + 0.08f * abs(sin(b * 0.7f)) else 0.03f
                out[b] = max(speech, bgm).coerceIn(0.03f, 1f)
            }
            acc += dur
        }
        return out
    }
}
