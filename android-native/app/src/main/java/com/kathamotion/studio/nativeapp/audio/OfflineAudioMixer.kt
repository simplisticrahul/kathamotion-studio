package com.kathamotion.studio.nativeapp.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Deterministic offline PCM audio mixer + AAC-LC encoder for MP4 export and TTS lip-sync envelopes.
 * Mixes BGM (melody, chords, percussion), ambience, SFX cues, recorded shot mic clips,
 * external voiceover audio, and synthesized TTS dialogue with smooth auto-ducking.
 */
object OfflineAudioMixer {

    const val SAMPLE_RATE = 22050

    data class MixedAudioResult(
        val pcm16Mono: ShortArray,
        val lipSyncByShotId: Map<String, FloatArray>,
        val voiceCount: Int,
        val notes: String,
        val wordTimingsByShotId: Map<String, JSONArray> = emptyMap()
    )

    fun readWavToMonoFloat(file: File, targetRate: Int = SAMPLE_RATE): FloatArray? {
        if (!file.exists() || file.length() < 44) return null
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 44) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val riff = String(bytes, 0, 4)
            val wave = String(bytes, 8, 4)
            if (riff != "RIFF" || wave != "WAVE") return null

            var audioFormat = 1 // 1 = PCM, 3 = IEEE float
            var channels = 1
            var srcRate = targetRate
            var bitsPerSample = 16
            var dataOffset = -1
            var dataSize = 0
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4)
                val rawChunkSize = bb.getInt(pos + 4)
                val body = pos + 8
                val avail = (bytes.size - body).coerceAtLeast(0)
                when (chunkId) {
                    "fmt " -> if (rawChunkSize >= 16 && body + 16 <= bytes.size) {
                        audioFormat = bb.getShort(body).toInt() and 0xFFFF
                        channels = (bb.getShort(body + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                        srcRate = bb.getInt(body + 4).coerceAtLeast(8000)
                        bitsPerSample = bb.getShort(body + 14).toInt() and 0xFFFF
                    }
                    "data" -> {
                        dataOffset = body
                        // Many Android TTS engines write 0 or 0xFFFFFFFF (-1) in streaming WAV headers!
                        dataSize = if (rawChunkSize <= 0 || rawChunkSize > avail) avail else rawChunkSize
                        break
                    }
                }
                if (rawChunkSize < 0) break
                val step = rawChunkSize + (rawChunkSize and 1)
                if (step <= 0) break
                pos = body + step
            }
            if (dataOffset < 0 || dataSize <= 0) return null

            val frameCount = when {
                audioFormat == 3 && bitsPerSample == 32 -> dataSize / (4 * channels)
                bitsPerSample == 16 -> dataSize / (2 * channels)
                bitsPerSample == 24 -> dataSize / (3 * channels)
                bitsPerSample == 8 -> dataSize / channels
                else -> return null
            }
            if (frameCount <= 0) return null
            val srcMono = FloatArray(frameCount)
            when {
                audioFormat == 3 && bitsPerSample == 32 -> {
                    for (i in 0 until frameCount) {
                        var sum = 0f
                        val base = dataOffset + i * channels * 4
                        for (ch in 0 until channels) sum += bb.getFloat(base + ch * 4).coerceIn(-1f, 1f)
                        srcMono[i] = sum / channels
                    }
                }
                bitsPerSample == 16 -> {
                    for (i in 0 until frameCount) {
                        var sum = 0f
                        val base = dataOffset + i * channels * 2
                        for (ch in 0 until channels) sum += bb.getShort(base + ch * 2).toFloat() / 32768f
                        srcMono[i] = sum / channels
                    }
                }
                bitsPerSample == 24 -> {
                    for (i in 0 until frameCount) {
                        var sum = 0f
                        val base = dataOffset + i * channels * 3
                        for (ch in 0 until channels) {
                            val b0 = bytes[base + ch * 3].toInt() and 0xFF
                            val b1 = bytes[base + ch * 3 + 1].toInt() and 0xFF
                            val b2 = bytes[base + ch * 3 + 2].toInt()
                            val sample = (b2 shl 16) or (b1 shl 8) or b0
                            sum += sample / 8388608f
                        }
                        srcMono[i] = sum / channels
                    }
                }
                else -> {
                    for (i in 0 until frameCount) {
                        var sum = 0f
                        val base = dataOffset + i * channels
                        for (ch in 0 until channels) sum += ((bytes[base + ch].toInt() and 0xFF) - 128) / 128f
                        srcMono[i] = sum / channels
                    }
                }
            }
            resampleLinear(srcMono, srcRate, targetRate)
        } catch (_: Exception) {
            null
        }
    }

    /** Robust reader: parses WAV directly, then falls back to MediaExtractor/MediaCodec if needed. */
    fun readAudioFileToMonoFloat(context: Context, file: File, targetRate: Int = SAMPLE_RATE): FloatArray? {
        if (!file.exists() || file.length() <= 44L) return null
        return readWavToMonoFloat(file, targetRate) ?: decodeAudioToMonoFloat(context, file = file, targetRate = targetRate)
    }

    fun getAudioDurationSec(context: Context, file: File): Double? {
        if (!file.exists() || file.length() <= 44L) return null
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(file.absolutePath)
            val ms = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            if (ms > 0L) ms / 1000.0 else null
        } catch (_: Exception) {
            null
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    /** Writes standard 16-bit mono PCM RIFF/WAVE audio to [outFile]. */
    fun writeMonoFloatToWav(samples: FloatArray, sampleRate: Int, outFile: File): Boolean {
        return try {
            outFile.parentFile?.mkdirs()
            val dataSize = samples.size * 2
            val totalSize = 36 + dataSize
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM fmt chunk size
                putShort(1) // PCM format
                putShort(1) // mono
                putInt(sampleRate)
                putInt(sampleRate * 2) // byte rate
                putShort(2) // block align
                putShort(16) // bits per sample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSize)
            }
            val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                pcmBytes.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            }
            FileOutputStream(outFile).use { fos ->
                fos.write(header.array())
                fos.write(pcmBytes.array())
            }
            outFile.exists() && outFile.length() == (44L + dataSize)
        } catch (_: Exception) {
            false
        }
    }

    fun decodeAudioToMonoFloat(context: Context, uri: Uri? = null, file: File? = null, targetRate: Int = SAMPLE_RATE): FloatArray? {
        if (file != null && file.extension.equals("wav", ignoreCase = true)) {
            readWavToMonoFloat(file, targetRate)?.let { return it }
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            if (file != null) extractor.setDataSource(file.absolutePath)
            else if (uri != null) extractor.setDataSource(context, uri, null)
            else return null

            var audioTrackIdx = -1
            var srcFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    srcFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || srcFormat == null) return null
            extractor.selectTrack(audioTrackIdx)
            val mime = srcFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val srcRate = srcFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            val channels = if (srcFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                srcFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(srcFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val outChunks = ArrayList<FloatArray>()
            var totalSamples = 0
            var inputDone = false
            var outputDone = false
            val maxSamples = srcRate * 300 // cap at 5 min safety

            while (!outputDone && totalSamples < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(8_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 8_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val shorts = ShortArray(shortBuf.remaining())
                        shortBuf.get(shorts)
                        val frames = shorts.size / channels
                        if (frames > 0) {
                            val mono = FloatArray(frames)
                            for (i in 0 until frames) {
                                var s = 0f
                                for (c in 0 until channels) s += shorts[i * channels + c] / 32768f
                                mono[i] = s / channels
                            }
                            outChunks.add(mono)
                            totalSamples += frames
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            if (totalSamples == 0) return null
            val merged = FloatArray(totalSamples)
            var off = 0
            for (ch in outChunks) {
                System.arraycopy(ch, 0, merged, off, ch.size)
                off += ch.size
            }
            resampleLinear(merged, srcRate, targetRate)
        } catch (_: Exception) {
            null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun resampleLinear(src: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (src.isEmpty() || srcRate == dstRate) return src
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstLen = max(1, (src.size / ratio).toInt())
        val out = FloatArray(dstLen)
        for (i in 0 until dstLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, src.size - 1)
            val next = min(src.size - 1, idx + 1)
            val frac = (pos - idx).toFloat()
            out[i] = src[idx] + (src[next] - src[idx]) * frac
        }
        return out
    }

    fun extractLipSyncEnvelope(pcm: FloatArray, sampleRate: Int = SAMPLE_RATE, envFps: Int = 30): FloatArray {
        if (pcm.isEmpty()) return FloatArray(0)
        val win = max(64, sampleRate / envFps)
        val n = max(1, (pcm.size + win - 1) / win)
        val raw = FloatArray(n)
        var maxRms = 0.001f
        for (i in 0 until n) {
            val s0 = i * win
            val s1 = min(pcm.size, s0 + win)
            var sumSq = 0f
            for (k in s0 until s1) sumSq += pcm[k] * pcm[k]
            val rms = sqrt(sumSq / max(1, s1 - s0))
            raw[i] = rms
            if (rms > maxRms) maxRms = rms
        }
        val out = FloatArray(n)
        var prev = 0f
        for (i in 0 until n) {
            val norm = (raw[i] / maxRms).coerceIn(0f, 1f)
            val shaped = if (norm < 0.08f) 0f else ((norm - 0.08f) / 0.92f).coerceIn(0f, 1f)
            // Fast attack, smooth close so mouth feels crisp & organic
            val cur = if (shaped > prev) prev * 0.25f + shaped * 0.75f else prev * 0.62f + shaped * 0.38f
            out[i] = cur
            prev = cur
        }
        return out
    }

    fun renderFullProjectMix(
        context: Context,
        proj: JSONObject,
        audio: NativeAudioSynth,
        totalSec: Float,
        includeTts: Boolean = true,
        onStatus: (String) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): MixedAudioResult {
        val totalSamples = max(SAMPLE_RATE / 2, (totalSec * SAMPLE_RATE).toInt())
        val mix = FloatArray(totalSamples)
        val voiceActivity = FloatArray(totalSamples)
        val lipMap = mutableMapOf<String, FloatArray>()
        val wordTimingsMap = mutableMapOf<String, JSONArray>()
        val shots = proj.optJSONArray("shots") ?: return MixedAudioResult(ShortArray(totalSamples), emptyMap(), 0, "No shots", emptyMap())
        val sounds = proj.optJSONObject("sounds")
        val actorsObj = proj.optJSONObject("actors")
        var voiceCount = 0

        // 1. Mix external voiceover track OR per-shot mic / synthesized TTS
        val globalVoUri = audio.voUri
        val globalVoPcm = if (globalVoUri != null) {
            onStatus("Decoding external voiceover...")
            decodeAudioToMonoFloat(context, uri = globalVoUri)
        } else null

        if (globalVoPcm != null) {
            val n = min(totalSamples, globalVoPcm.size)
            for (i in 0 until n) {
                mix[i] += globalVoPcm[i] * 0.95f
                voiceActivity[i] = max(voiceActivity[i], abs(globalVoPcm[i]))
            }
            voiceCount++
        }

        var cursorSec = 0.0
        for (si in 0 until shots.length()) {
            if (isCancelled()) break
            val sh = shots.optJSONObject(si) ?: continue
            val shId = sh.optString("id", "shot_$si")
            val dur = max(0.5, sh.optDouble("duration", 3.0))
            val startIdx = (cursorSec * SAMPLE_RATE).toInt().coerceIn(0, totalSamples - 1)
            val endIdx = min(totalSamples, ((cursorSec + dur) * SAMPLE_RATE).toInt())

            // Per-shot voice clip (mic > pre-generated TTS WAV > synthesized TTS) when no global voiceover overrides it
            var shotVoicePcm: FloatArray? = null
            if (globalVoPcm == null) {
                val micFile = audio.shotMicFiles[shId]
                val pregenTtsFile = audio.shotTtsFiles[shId]
                if (micFile != null && micFile.exists()) {
                    onStatus("Mixing mic clip for Shot ${si + 1}...")
                    shotVoicePcm = decodeAudioToMonoFloat(context, file = micFile)
                } else if (pregenTtsFile != null && pregenTtsFile.exists() && pregenTtsFile.length() > 44L) {
                    onStatus("Using generated TTS WAV for Shot ${si + 1}...")
                    shotVoicePcm = readAudioFileToMonoFloat(context, pregenTtsFile, SAMPLE_RATE)
                } else if (includeTts && audio.ttsReady) {
                    val sp = sh.optString("speaker")
                    val txt = sh.optString("tts_text").ifBlank { sh.optString("caption") }.trim()
                    if (txt.isNotEmpty() && !sp.equals("NONE", ignoreCase = true)) {
                        var actorVoice: String? = null
                        var actorPitch = audio.ttsPitch
                        var actorRate = audio.ttsRate
                        if (actorsObj != null && sp.isNotBlank()) {
                            for (k in actorsObj.keys()) {
                                val rig = actorsObj.optJSONObject(k) ?: continue
                                if (k.equals(sp, ignoreCase = true) || rig.optString("name").equals(sp, ignoreCase = true)) {
                                    rig.optString("tts_voice").takeIf { it.isNotBlank() }?.let { actorVoice = it }
                                    if (rig.has("voice_pitch")) actorPitch = rig.optDouble("voice_pitch", audio.ttsPitch.toDouble()).toFloat()
                                    if (rig.has("voice_rate")) actorRate = rig.optDouble("voice_rate", audio.ttsRate.toDouble()).toFloat()
                                    break
                                }
                            }
                        }
                        onStatus("Synthesizing TTS for Shot ${si + 1}/${shots.length()}...")
                        val wavFile = File(context.cacheDir, "tts_exp_${si}_${System.currentTimeMillis()}.wav")
                        val ok = audio.synthesizeLineToFile(txt, actorPitch, actorRate, actorVoice, wavFile, timeoutMs = 18_000L)
                        if (ok && wavFile.exists()) {
                            shotVoicePcm = readAudioFileToMonoFloat(context, wavFile, SAMPLE_RATE)
                        }
                        try { wavFile.delete() } catch (_: Exception) {}
                    }
                }
            }
            if (shotVoicePcm != null) {
                val dryForTiming = shotVoicePcm
                var voiceFx = sh.optString("voice_fx")
                if (voiceFx.isBlank()) {
                    val sp = sh.optString("speaker")
                    val actorsObj = proj.optJSONObject("actors")
                    if (actorsObj != null && sp.isNotBlank()) {
                        for (k in actorsObj.keys()) {
                            val rig = actorsObj.optJSONObject(k) ?: continue
                            if (k.equals(sp, ignoreCase = true) || rig.optString("name").equals(sp, ignoreCase = true)) {
                                voiceFx = rig.optString("voice_fx")
                                break
                            }
                        }
                    }
                }
                if (voiceFx.isNotBlank() && voiceFx != "normal") {
                    val srcPcm = shotVoicePcm
                    val asShort = ShortArray(srcPcm.size) { i -> (srcPcm[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
                    val fxShort = VoiceEffectsProcessor.applyVoiceFx(asShort, SAMPLE_RATE, voiceFx)
                    shotVoicePcm = FloatArray(fxShort.size) { i -> fxShort[i] / 32768f }
                }
                voiceCount++
                lipMap[shId] = extractLipSyncEnvelope(shotVoicePcm, SAMPLE_RATE, 30)
                val maxLen = min(endIdx - startIdx, shotVoicePcm.size)
                val leadPad = min(SAMPLE_RATE / 10, max(0, (endIdx - startIdx - maxLen) / 4))
                val writeLen = min(endIdx - startIdx - leadPad, shotVoicePcm.size)
                val capText = ProjectEngine.resolveCaptionText(proj, sh)
                if (capText.isNotEmpty() && writeLen > 0) {
                    wordTimingsMap[shId] = ProjectEngine.computeWordTimings(
                        text = capText,
                        startOffsetSec = leadPad.toFloat() / SAMPLE_RATE.toFloat(),
                        totalAudioSec = writeLen.toFloat() / SAMPLE_RATE.toFloat(),
                        pcm = dryForTiming,
                        sampleRate = SAMPLE_RATE
                    )
                }
                for (k in 0 until writeLen) {
                    val dst = startIdx + leadPad + k
                    if (dst >= totalSamples) break
                    mix[dst] += shotVoicePcm[k] * 0.96f
                    voiceActivity[dst] = max(voiceActivity[dst], abs(shotVoicePcm[k]))
                }
            }

            // Shot SFX cues
            if (audio.sfxEnabled) {
                val cues = sh.optJSONArray("sfx_cues")
                if (cues != null) {
                    for (ci in 0 until cues.length()) {
                        val cue = cues.optJSONObject(ci) ?: continue
                        val at = cue.optDouble("at", 0.0).coerceAtLeast(0.0)
                        val cid = cue.optString("id").ifBlank { cue.optString("type") }
                        val spec = sounds?.optJSONObject("sfx")?.optJSONObject(cid) ?: continue
                        mixSfxInto(mix, spec, ((cursorSec + at) * SAMPLE_RATE).toInt(), audio.sfxVol)
                    }
                }
            }

            // Shot BGM + ambience bed
            val bgmSpec = sh.optString("bgm").takeIf { it.isNotBlank() && it != "silence" }?.let {
                sounds?.optJSONObject("bgm")?.optJSONObject(it)
            }
            val ambSpec = sh.optString("ambience").takeIf { it.isNotBlank() && it != "none" }?.let {
                sounds?.optJSONObject("ambience")?.optJSONObject(it)
            }
            val bgmShotVol = sh.optDouble("bgm_volume", 1.0).toFloat().coerceIn(0f, 1.5f)
            val shotLen = max(1, endIdx - startIdx)
            val tempoSec = bgmSpec?.optDouble("tempoSec", 0.44)?.coerceIn(0.16, 1.5) ?: 0.44
            val inst = bgmSpec?.optString("instrument", "piano") ?: "piano"
            val padInst = bgmSpec?.optString("padInstrument", "strings") ?: "strings"
            val perc = bgmSpec?.optString("percussion", "none") ?: "none"
            val chords = bgmSpec?.optJSONArray("chords")
            val melody = bgmSpec?.optJSONArray("melody")
            val ambFreq = ambSpec?.optDouble("freq", 380.0)?.toFloat() ?: 380f
            val ambGain = ambSpec?.optDouble("vol", 0.0)?.toFloat() ?: 0f
            val alphaLp = min(0.95f, max(0.02f, ambFreq / (SAMPLE_RATE * 0.5f)))
            var lpState = 0f
            var duckEnv = 1f
            val rng = Random(17 + si * 97)
            val fadeSamples = min(SAMPLE_RATE / 8, shotLen / 6)

            for (k in 0 until shotLen) {
                val dst = startIdx + k
                val t = dst.toDouble() / SAMPLE_RATE
                val fadeIn = if (k < fadeSamples) k.toFloat() / max(1, fadeSamples) else 1f
                val fadeOut = if (k > shotLen - fadeSamples) (shotLen - k).toFloat() / max(1, fadeSamples) else 1f
                val shotFade = min(fadeIn, fadeOut)

                // Smooth auto-ducking envelope around detected speech
                val tgtDuck = if (audio.autoDuck && voiceActivity[dst] > 0.035f) 0.30f else 1.0f
                duckEnv = if (tgtDuck < duckEnv) duckEnv * 0.992f + tgtDuck * 0.008f else duckEnv * 0.9992f + tgtDuck * 0.0008f

                var bed = 0f
                if (audio.bgmEnabled && bgmSpec != null) {
                    val stepFloat = t / tempoSec
                    val step = stepFloat.toInt()
                    val stepPhase = (stepFloat - step).toFloat()
                    if (melody != null && melody.length() > 0) {
                        val freq = melody.optDouble(step % melody.length(), 0.0)
                        if (freq > 10.0) {
                            val env = when (inst) {
                                "strings", "pad", "bansuri" -> sin(stepPhase * PI).toFloat() * 0.7f
                                "santoor", "sitar" -> exp(-stepPhase * 5.2f)
                                else -> exp(-stepPhase * 3.8f)
                            }
                            val ph = 2.0 * PI * freq * t
                            val wave = when (inst) {
                                "santoor", "sitar" -> (sin(ph) * 0.7 + sin(ph * 2.0) * 0.25 + sin(ph * 3.0) * 0.1).toFloat()
                                "strings", "pad" -> (sin(ph) * 0.6 + sin(ph * 1.003) * 0.4).toFloat()
                                "guitar" -> (sin(ph) * 0.75 + sin(ph * 2.0) * 0.25).toFloat()
                                else -> (sin(ph) * 0.8 + sin(ph * 2.0) * 0.18).toFloat()
                            }
                            bed += wave * env * 0.22f * audio.bgmVol * bgmShotVol * duckEnv
                        }
                    }
                    if (chords != null && chords.length() > 0) {
                        val chord = chords.optJSONArray((step / 4) % chords.length())
                        if (chord != null) {
                            bed += evalPadChordSample(padInst, chord, stepPhase, t) * audio.bgmVol * bgmShotVol * duckEnv
                        }
                    }
                    when (perc) {
                        "heartbeat" -> {
                            val bp = (t % 0.9).toFloat()
                            if (bp < 0.12f) bed += sin(2.0 * PI * (72.0 - bp * 250.0) * bp).toFloat() * exp(-bp * 28f) * 0.20f * audio.bgmVol * duckEnv
                            else if (bp in 0.22f..0.34f) {
                                val p2 = bp - 0.22f
                                bed += sin(2.0 * PI * (62.0 - p2 * 220.0) * p2).toFloat() * exp(-p2 * 30f) * 0.14f * audio.bgmVol * duckEnv
                            }
                        }
                        "soft_pulse" -> if (stepPhase < 0.18f) bed += sin(2.0 * PI * 90.0 * stepPhase).toFloat() * exp(-stepPhase * 18f) * 0.11f * audio.bgmVol * duckEnv
                        "tabla" -> if (step % 2 == 0 && stepPhase < 0.2f) bed += sin(2.0 * PI * (180.0 - stepPhase * 320.0) * stepPhase).toFloat() * exp(-stepPhase * 16f) * 0.15f * audio.bgmVol * duckEnv
                    }
                }
                if (ambSpec != null && ambGain > 0f) {
                    val n = rng.nextFloat() * 2f - 1f
                    lpState += alphaLp * (n - lpState)
                    bed += lpState * ambGain * audio.ambVol * 2.0f * (0.6f + 0.4f * duckEnv)
                }
                mix[dst] += bed * shotFade
            }
            cursorSec += dur
        }

        val outPcm = ShortArray(totalSamples) { i ->
            val scaled = mix[i] * audio.masterVol
            val limited = tanh(scaled.toDouble() * 1.15).toFloat().coerceIn(-0.98f, 0.98f)
            (limited * Short.MAX_VALUE).toInt().toShort()
        }
        val notes = "Mixed ${String.format("%.1f", totalSec)}s PCM (${voiceCount} voice tracks, auto-duck=${audio.autoDuck})"
        return MixedAudioResult(outPcm, lipMap, voiceCount, notes, wordTimingsMap)
    }

    fun evalPadChordSample(padInst: String, chord: JSONArray, stepPhase: Float, t: Double): Float {
        val len = chord.length()
        if (len == 0) return 0f
        var cs = 0f
        when (padInst) {
            "tanpura" -> {
                val root = chord.optDouble(0, 130.81).coerceAtLeast(55.0)
                val fifth = root * 1.5
                val oct = root * 2.0
                val pluckCycle = (t % 1.8).toFloat()
                val pluckEnv = exp(-pluckCycle * 1.6f)
                cs += (sin(2.0 * PI * fifth * t) * 0.45 + sin(2.0 * PI * oct * t) * 0.55 + sin(2.0 * PI * root * t) * 0.65).toFloat() * (0.55f + 0.45f * pluckEnv)
                return cs * 0.055f
            }
            "strings", "pad" -> {
                for (ci in 0 until len) {
                    val cf = chord.optDouble(ci, 0.0)
                    if (cf > 10.0) cs += (sin(2.0 * PI * cf * t) * 0.65 + sin(2.0 * PI * (cf * 1.004) * t) * 0.35).toFloat()
                }
                return cs * (0.068f / max(1, len))
            }
            "piano", "santoor", "guitar" -> {
                val env = exp(-stepPhase * 2.1f)
                for (ci in 0 until len) {
                    val cf = chord.optDouble(ci, 0.0)
                    if (cf > 10.0) cs += (sin(2.0 * PI * cf * t) * 0.78 + sin(2.0 * PI * cf * 2.0 * t) * 0.22).toFloat()
                }
                return cs * env * (0.085f / max(1, len))
            }
            else -> {
                for (ci in 0 until len) {
                    val cf = chord.optDouble(ci, 0.0)
                    if (cf > 10.0) cs += sin(2.0 * PI * cf * t).toFloat()
                }
                return cs * (0.06f / max(1, len))
            }
        }
    }

    class SfxNoiseFilter(private val mode: String, private val sampleRate: Int) {
        private var lp = 0f
        private var hp = 0f
        private var prevIn = 0f
        fun process(input: Float, cutoffHz: Double): Float {
            val fc = cutoffHz.toFloat().coerceIn(60f, sampleRate * 0.45f)
            val aLp = (2.0 * PI * fc / (2.0 * PI * fc + sampleRate)).toFloat().coerceIn(0.01f, 0.98f)
            lp += aLp * (input - lp)
            return when (mode.lowercase()) {
                "highpass" -> {
                    val aHp = (sampleRate / (2.0 * PI * fc + sampleRate)).toFloat().coerceIn(0.01f, 0.98f)
                    hp = aHp * (hp + input - prevIn)
                    prevIn = input
                    hp
                }
                "bandpass" -> {
                    val aHp = (sampleRate / (2.0 * PI * (fc * 0.55f) + sampleRate)).toFloat().coerceIn(0.01f, 0.98f)
                    hp = aHp * (hp + lp - prevIn)
                    prevIn = lp
                    hp * 1.45f
                }
                else -> lp
            }
        }
    }

    private fun mixSfxInto(mix: FloatArray, sfxSpec: JSONObject, baseStartIdx: Int, sfxVol: Float) {
        val layers = sfxSpec.optJSONArray("layers") ?: return
        val rng = Random(baseStartIdx + 31)
        for (li in 0 until layers.length()) {
            val l = layers.optJSONObject(li) ?: continue
            val kind = l.optString("kind", "tone")
            val wave = l.optString("wave", "sine")
            val filterMode = l.optString("filter", "lowpass")
            val f0 = l.optDouble("freq0", 420.0)
            val f1 = l.optDouble("freq1", f0)
            val dur = l.optDouble("dur", 0.25).coerceIn(0.03, 1.8)
            val vol = l.optDouble("vol", 0.25).toFloat() * sfxVol
            val delay = l.optDouble("delay", 0.0).coerceAtLeast(0.0)
            val repeat = l.optInt("repeat", 1).coerceIn(1, 6)
            val interval = l.optDouble("interval", 0.18).coerceAtLeast(0.05)

            for (rep in 0 until repeat) {
                val startIdx = baseStartIdx + ((delay + rep * interval) * SAMPLE_RATE).toInt()
                if (startIdx >= mix.size) break
                val len = (dur * SAMPLE_RATE).toInt()
                var phase = 0.0
                val noiseFilter = if (kind == "noise") SfxNoiseFilter(filterMode, SAMPLE_RATE) else null
                for (k in 0 until len) {
                    val idx = startIdx + k
                    if (idx < 0) continue
                    if (idx >= mix.size) break
                    val p = k.toDouble() / max(1, len)
                    val freq = f0 + (f1 - f0) * p
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    val raw = if (kind == "noise") {
                        noiseFilter!!.process(rng.nextFloat() * 2f - 1f, freq)
                    } else {
                        when (wave) {
                            "triangle" -> (2.0 / PI * kotlin.math.asin(sin(phase))).toFloat()
                            "square" -> if (sin(phase) >= 0) 0.7f else -0.7f
                            "sawtooth" -> ((phase / PI) % 2.0 - 1.0).toFloat() * 0.6f
                            else -> sin(phase).toFloat()
                        }
                    }
                    val env = exp(-p * 3.8).toFloat() * min(1f, k / 120f)
                    mix[idx] += raw * env * vol
                }
            }
        }
    }

    /**
     * Encodes 16-bit mono PCM into an AAC-LC elementary stream inside a temporary MP4 file
     * so NativeVideoExporter can reliably remux video + audio across all Android SoCs.
     */
    fun encodePcmToAacMp4(pcm: ShortArray, outFile: File, sampleRate: Int = SAMPLE_RATE, bitrate: Int = 96_000): Boolean {
        var codec: MediaCodec? = null
        var muxer: android.media.MediaMuxer? = null
        var muxerStarted = false
        return try {
            val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = android.media.MediaMuxer(outFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIdx = -1
            val info = MediaCodec.BufferInfo()
            var sampleOffset = 0
            var inputDone = false
            var outputDone = false
            val chunkSamples = 1024

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        inBuf.clear()
                        if (sampleOffset >= pcm.size) {
                            codec.queueInputBuffer(inIdx, 0, 0, (sampleOffset.toLong() * 1_000_000L) / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val count = min(chunkSamples, min(pcm.size - sampleOffset, inBuf.remaining() / 2))
                            val ptsUs = (sampleOffset.toLong() * 1_000_000L) / sampleRate
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) inBuf.putShort(pcm[sampleOffset + i])
                            codec.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                            sampleOffset += count
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIdx = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && muxerStarted) {
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(trackIdx, outBuf, info)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                    }
                }
            }
            muxerStarted
        } catch (_: Exception) {
            false
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            if (muxerStarted) try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }
}
