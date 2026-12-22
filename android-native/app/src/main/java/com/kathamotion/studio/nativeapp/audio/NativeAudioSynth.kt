package com.kathamotion.studio.nativeapp.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 100% Native Android PCM synthesizer (AudioTrack), TextToSpeech,
 * per-shot MediaRecorder microphone capture, and external MP3/WAV voiceover player.
 */
class NativeAudioSynth(private val context: Context) : TextToSpeech.OnInitListener {

    private val sampleRate = 22050
    @Volatile private var bgmRunning = false
    private var bgmThread: Thread? = null
    private var bgmTrack: AudioTrack? = null

    @Volatile var masterVol = 1.0f
    @Volatile var bgmVol = 0.72f
    @Volatile var ambVol = 0.55f
    @Volatile var sfxVol = 0.90f
    @Volatile var bgmEnabled = true
    @Volatile var sfxEnabled = true
    @Volatile var ttsEnabled = true
    @Volatile var autoDuck = true
    @Volatile var vuLevel = 0f

    @Volatile private var activeBgmSpec: JSONObject? = null
    @Volatile private var activeAmbSpec: JSONObject? = null

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var ttsReady = false
    private var micRecorder: MediaRecorder? = null
    private var micPlayer: MediaPlayer? = null
    private var voPlayer: MediaPlayer? = null
    var voUri: Uri? = null
        private set
    val shotMicFiles = mutableMapOf<String, File>()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            ttsReady = true
        }
    }

    fun startBgm(bgmSpec: JSONObject?, ambSpec: JSONObject?) {
        activeBgmSpec = bgmSpec
        activeAmbSpec = ambSpec
        if (bgmRunning || !bgmEnabled) return
        bgmRunning = true
        bgmThread = thread(start = true, name = "KathaMotionAudioSynth") {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufSize = max(minBuf, sampleRate / 4 * 2)
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                bgmRunning = false
                return@thread
            }
            bgmTrack = track
            track.play()

            val chunkFrames = 1024
            val pcm = ShortArray(chunkFrames)
            var t = 0.0
            val dt = 1.0 / sampleRate
            var lpState = 0f

            while (bgmRunning) {
                val bgm = activeBgmSpec
                val amb = activeAmbSpec
                val duckFactor = if (autoDuck && (isTtsSpeaking() || voPlayer?.isPlaying == true)) 0.35f else 1f
                var peak = 0f

                val tempoSec = bgm?.optDouble("tempoSec", 0.44)?.coerceIn(0.16, 1.5) ?: 0.44
                val inst = bgm?.optString("instrument", "piano") ?: "piano"
                val perc = bgm?.optString("percussion", "none") ?: "none"
                val chords = bgm?.optJSONArray("chords")
                val melody = bgm?.optJSONArray("melody")
                val ambFreq = amb?.optDouble("freq", 380.0)?.toFloat() ?: 380f
                val ambGain = amb?.optDouble("vol", 0.0)?.toFloat() ?: 0f
                val alphaLp = min(0.95f, max(0.02f, ambFreq / (sampleRate * 0.5f)))

                for (i in 0 until chunkFrames) {
                    var sample = 0f
                    if (bgm != null && bgmEnabled) {
                        val stepFloat = t / tempoSec
                        val step = stepFloat.toInt()
                        val stepPhase = (stepFloat - step).toFloat()

                        // Melody note
                        if (melody != null && melody.length() > 0) {
                            val freq = melody.optDouble(step % melody.length(), 0.0)
                            if (freq > 10.0) {
                                val env = when (inst) {
                                    "strings", "pad", "bansuri" -> sin(stepPhase * PI).toFloat() * 0.7f
                                    "santoor", "sitar" -> exp(-stepPhase * 5.2f)
                                    else -> exp(-stepPhase * 3.8f)
                                }
                                val phase = 2.0 * PI * freq * t
                                val wave = when (inst) {
                                    "santoor", "sitar" -> (sin(phase) * 0.7 + sin(phase * 2.0) * 0.25 + sin(phase * 3.0) * 0.1).toFloat()
                                    "strings", "pad" -> (sin(phase) * 0.6 + sin(phase * 1.003) * 0.4).toFloat()
                                    "guitar" -> (sin(phase) * 0.75 + sin(phase * 2.0) * 0.25).toFloat()
                                    else -> (sin(phase) * 0.8 + sin(phase * 2.0) * 0.18).toFloat()
                                }
                                sample += wave * env * 0.24f * bgmVol * duckFactor
                            }
                        }

                        // Pad chord
                        if (chords != null && chords.length() > 0) {
                            val chord = chords.optJSONArray((step / 4) % chords.length())
                            if (chord != null) {
                                var cs = 0f
                                for (cIdx in 0 until chord.length()) {
                                    val cf = chord.optDouble(cIdx, 0.0)
                                    if (cf > 10.0) cs += sin(2.0 * PI * cf * t).toFloat()
                                }
                                sample += cs * (0.06f / max(1, chord.length())) * bgmVol * duckFactor
                            }
                        }

                        // Percussion
                        when (perc) {
                            "heartbeat" -> {
                                val bp = (t % 0.9).toFloat()
                                if (bp < 0.12f) sample += sin(2.0 * PI * (72.0 - bp * 250.0) * bp).toFloat() * exp(-bp * 28f) * 0.22f * bgmVol
                                else if (bp in 0.22f..0.34f) {
                                    val p2 = bp - 0.22f
                                    sample += sin(2.0 * PI * (62.0 - p2 * 220.0) * p2).toFloat() * exp(-p2 * 30f) * 0.15f * bgmVol
                                }
                            }
                            "soft_pulse" -> {
                                if (stepPhase < 0.18f) sample += sin(2.0 * PI * 90.0 * stepPhase).toFloat() * exp(-stepPhase * 18f) * 0.12f * bgmVol
                            }
                            "tabla" -> {
                                if (step % 2 == 0 && stepPhase < 0.2f) {
                                    sample += sin(2.0 * PI * (180.0 - stepPhase * 320.0) * stepPhase).toFloat() * exp(-stepPhase * 16f) * 0.16f * bgmVol
                                }
                            }
                        }
                    }

                    // Ambience noise bed
                    if (amb != null && ambGain > 0f) {
                        val n = (Random.nextFloat() * 2f - 1f)
                        lpState += alphaLp * (n - lpState)
                        sample += lpState * ambGain * ambVol * 2.2f
                    }

                    val out = (sample * masterVol).coerceIn(-0.98f, 0.98f)
                    peak = max(peak, abs(out))
                    pcm[i] = (out * Short.MAX_VALUE).toInt().toShort()
                    t += dt
                }
                vuLevel = vuLevel * 0.7f + peak * 0.3f
                try {
                    track.write(pcm, 0, chunkFrames)
                } catch (_: Exception) {
                    break
                }
            }
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {}
            bgmTrack = null
        }
    }

    fun updateMix(bgmSpec: JSONObject?, ambSpec: JSONObject?) {
        activeBgmSpec = bgmSpec
        activeAmbSpec = ambSpec
    }

    fun stopBgm() {
        bgmRunning = false
        bgmThread?.interrupt()
        bgmThread = null
        vuLevel = 0f
    }

    fun playSfx(sfxSpec: JSONObject?) {
        if (!sfxEnabled || sfxSpec == null) return
        val layers = sfxSpec.optJSONArray("layers") ?: return
        thread(start = true, name = "KathaSfx") {
            val totalSamples = sampleRate * 2
            val mix = FloatArray(totalSamples)
            var maxUsed = 0

            for (li in 0 until layers.length()) {
                val l = layers.optJSONObject(li) ?: continue
                val kind = l.optString("kind", "tone")
                val wave = l.optString("wave", "sine")
                val f0 = l.optDouble("freq0", 420.0)
                val f1 = l.optDouble("freq1", f0)
                val dur = l.optDouble("dur", 0.25).coerceIn(0.03, 1.8)
                val vol = l.optDouble("vol", 0.25).toFloat() * sfxVol * masterVol
                val delay = l.optDouble("delay", 0.0).coerceAtLeast(0.0)
                val repeat = l.optInt("repeat", 1).coerceIn(1, 6)
                val interval = l.optDouble("interval", 0.18).coerceAtLeast(0.05)

                for (rep in 0 until repeat) {
                    val startIdx = ((delay + rep * interval) * sampleRate).toInt()
                    val len = (dur * sampleRate).toInt()
                    var phase = 0.0
                    for (k in 0 until len) {
                        val idx = startIdx + k
                        if (idx >= totalSamples) break
                        val p = k.toDouble() / max(1, len)
                        val freq = f0 + (f1 - f0) * p
                        phase += 2.0 * PI * freq / sampleRate
                        val raw = if (kind == "noise") {
                            Random.nextFloat() * 2f - 1f
                        } else {
                            when (wave) {
                                "triangle" -> (2.0 / PI * kotlin.math.asin(sin(phase))).toFloat()
                                "square" -> if (sin(phase) >= 0) 0.7f else -0.7f
                                "sawtooth" -> ((phase / PI) % 2.0 - 1.0).toFloat() * 0.6f
                                else -> sin(phase).toFloat()
                            }
                        }
                        val env = exp(-p * 3.8).toFloat() * min(1f, (k / 120f))
                        mix[idx] += raw * env * vol
                        if (idx > maxUsed) maxUsed = idx
                    }
                }
            }

            if (maxUsed <= 0) return@thread
            val pcm = ShortArray(maxUsed + 1) { i ->
                (mix[i].coerceIn(-0.98f, 0.98f) * Short.MAX_VALUE).toInt().toShort()
            }
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(max(pcm.size * 2, 2048))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(((pcm.size.toDouble() / sampleRate) * 1000).toLong() + 120)
                track.release()
            } catch (_: Exception) {}
        }
    }

    fun speak(text: String, pitch: Float = 1.0f, rate: Float = 1.0f) {
        if (!ttsEnabled || !ttsReady || text.isBlank()) return
        tts?.setPitch(pitch.coerceIn(0.6f, 1.8f))
        tts?.setSpeechRate(rate.coerceIn(0.6f, 1.6f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "km_${System.currentTimeMillis()}")
    }

    fun stopTts() {
        try { tts?.stop() } catch (_: Exception) {}
    }

    fun isTtsSpeaking(): Boolean = try { tts?.isSpeaking == true } catch (_: Exception) { false }

    // Per-shot Microphone Recording
    fun startMicRecording(shotId: String): Boolean {
        stopMicRecording()
        return try {
            val out = File(context.cacheDir, "mic_${shotId.replace(Regex("[^a-zA-Z0-9_]"), "_")}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(out.absolutePath)
                prepare()
                start()
            }
            micRecorder = rec
            shotMicFiles[shotId] = out
            true
        } catch (_: Exception) {
            micRecorder = null
            false
        }
    }

    fun stopMicRecording() {
        try {
            micRecorder?.stop()
        } catch (_: Exception) {}
        try {
            micRecorder?.release()
        } catch (_: Exception) {}
        micRecorder = null
    }

    fun playShotMic(shotId: String): Boolean {
        stopShotMic()
        val f = shotMicFiles[shotId] ?: return false
        if (!f.exists()) return false
        return try {
            micPlayer = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                setVolume(masterVol, masterVol)
                prepare()
                start()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stopShotMic() {
        try { micPlayer?.stop() } catch (_: Exception) {}
        try { micPlayer?.release() } catch (_: Exception) {}
        micPlayer = null
    }

    // External Voiceover Track (MP3/WAV)
    fun loadVoiceover(uri: Uri): Float? {
        clearVoiceover()
        return try {
            val mp = MediaPlayer().apply {
                setDataSource(context, uri)
                prepare()
            }
            voPlayer = mp
            voUri = uri
            mp.duration / 1000f
        } catch (_: Exception) {
            null
        }
    }

    fun playVoiceoverAt(sec: Float) {
        val mp = voPlayer ?: return
        try {
            mp.seekTo((sec * 1000f).toInt().coerceIn(0, mp.duration))
            mp.setVolume(masterVol, masterVol)
            if (!mp.isPlaying) mp.start()
        } catch (_: Exception) {}
    }

    fun pauseVoiceover() {
        try { if (voPlayer?.isPlaying == true) voPlayer?.pause() } catch (_: Exception) {}
    }

    fun clearVoiceover() {
        try { voPlayer?.stop() } catch (_: Exception) {}
        try { voPlayer?.release() } catch (_: Exception) {}
        voPlayer = null
        voUri = null
    }

    fun release() {
        stopBgm()
        stopTts()
        stopMicRecording()
        stopShotMic()
        clearVoiceover()
        try { tts?.shutdown() } catch (_: Exception) {}
    }
}
