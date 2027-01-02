package com.kathamotion.studio.nativeapp.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class TtsEngineInfo(
    val packageName: String,
    val label: String
)

data class TtsVoiceInfo(
    val name: String,
    val localeTag: String,
    val languageLabel: String,
    val displayLabel: String,
    val isNetwork: Boolean,
    val quality: Int
)

/**
 * 100% Native Android PCM synthesizer (AudioTrack), multi-engine TextToSpeech with full voice picker,
 * favorites, search, offline WAV synthesis, live range-start lip-sync pulse,
 * per-shot MediaRecorder microphone capture, and external MP3/WAV voiceover player.
 */
class NativeAudioSynth(private val context: Context) : TextToSpeech.OnInitListener {

    private val prefs = context.getSharedPreferences("kathamotion_tts_prefs", Context.MODE_PRIVATE)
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

    @Volatile var ttsReady = false
        private set
    @Volatile var currentEnginePkg: String = prefs.getString("engine_pkg", "") ?: ""
        private set
    @Volatile var selectedVoiceName: String = prefs.getString("voice_name", "") ?: ""
        private set
    @Volatile var selectedLocaleTag: String = prefs.getString("locale_tag", "") ?: ""
        private set
    @Volatile var ttsPitch: Float = prefs.getFloat("pitch", 1.0f).coerceIn(0.6f, 1.8f)
    @Volatile var ttsRate: Float = prefs.getFloat("rate", 1.0f).coerceIn(0.5f, 1.8f)
    @Volatile var favoriteVoices: Set<String> = prefs.getStringSet("fav_voices", emptySet())?.toSet() ?: emptySet()
        private set
    @Volatile var liveTtsPulse: Float = 0f
        private set
    @Volatile var liveTtsPulseAtMs: Long = 0L
        private set
    @Volatile var onTtsReadyCallback: (() -> Unit)? = null

    private val synthLatches = ConcurrentHashMap<String, Pair<CountDownLatch, BooleanArray>>()
    private val utteranceShotMap = ConcurrentHashMap<String, String>()
    private val ttsSynthLock = Any()
    @Volatile var lastSynthError: String = ""
        private set
    @Volatile var liveSpokenShotId: String = ""
        private set
    @Volatile var liveSpokenCharStart: Int = -1
        private set
    @Volatile var liveSpokenCharEnd: Int = -1
        private set
    @Volatile private var shotTtsPlayingId: String = ""

    private var tts: TextToSpeech? = createTtsInstance(currentEnginePkg)
    private var micRecorder: MediaRecorder? = null
    private var micPlayer: MediaPlayer? = null
    private var shotTtsPlayer: MediaPlayer? = null
    private var voPlayer: MediaPlayer? = null
    var voUri: Uri? = null
        private set
    val shotMicFiles = mutableMapOf<String, File>()
    val shotTtsFiles = ConcurrentHashMap<String, File>()

    private fun createTtsInstance(enginePkg: String): TextToSpeech {
        return if (enginePkg.isNotBlank()) {
            TextToSpeech(context, this, enginePkg)
        } else {
            TextToSpeech(context, this)
        }
    }

    private fun installProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId?.startsWith("km_") == true) {
                    val mapped = utteranceShotMap[utteranceId]
                    if (mapped != null) {
                        liveSpokenShotId = mapped
                        liveSpokenCharStart = 0
                        liveSpokenCharEnd = 0
                    }
                    liveTtsPulse = 0.78f
                    liveTtsPulseAtMs = System.currentTimeMillis()
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId?.startsWith("km_") == true) {
                    val mapped = utteranceShotMap[utteranceId]
                    if (mapped != null) liveSpokenShotId = mapped
                    liveSpokenCharStart = start.coerceAtLeast(0)
                    liveSpokenCharEnd = end.coerceAtLeast(liveSpokenCharStart)
                    val wordLen = max(1, end - start)
                    liveTtsPulse = (0.48f + min(0.52f, wordLen * 0.08f)).coerceIn(0.45f, 1f)
                    liveTtsPulseAtMs = System.currentTimeMillis()
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) {
                    synthLatches.remove(utteranceId)?.let { (latch, ok) ->
                        ok[0] = true
                        latch.countDown()
                    }
                    val mapped = utteranceShotMap.remove(utteranceId)
                    if (utteranceId.startsWith("km_") && (mapped == null || mapped == liveSpokenShotId)) {
                        liveTtsPulse = 0f
                        clearLiveSpokenRange()
                    }
                }
            }

            @Deprecated("Deprecated in API 21")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) {
                    synthLatches.remove(utteranceId)?.let { (latch, ok) ->
                        ok[0] = false
                        latch.countDown()
                    }
                    val mapped = utteranceShotMap.remove(utteranceId)
                    if (utteranceId.startsWith("km_") && (mapped == null || mapped == liveSpokenShotId)) {
                        liveTtsPulse = 0f
                        clearLiveSpokenRange()
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != null) {
                    synthLatches.remove(utteranceId)?.let { (latch, ok) ->
                        ok[0] = false
                        latch.countDown()
                    }
                    val mapped = utteranceShotMap.remove(utteranceId)
                    if (utteranceId.startsWith("km_") && (mapped == null || mapped == liveSpokenShotId)) {
                        liveTtsPulse = 0f
                        clearLiveSpokenRange()
                    }
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId != null) {
                    synthLatches.remove(utteranceId)?.let { (latch, ok) ->
                        ok[0] = false
                        latch.countDown()
                    }
                    val mapped = utteranceShotMap.remove(utteranceId)
                    if (utteranceId.startsWith("km_") && (mapped == null || mapped == liveSpokenShotId)) {
                        liveTtsPulse = 0f
                        clearLiveSpokenRange()
                    }
                }
            }
        })
    }

    fun clearLiveSpokenRange() {
        liveSpokenShotId = ""
        liveSpokenCharStart = -1
        liveSpokenCharEnd = -1
    }

    fun getLiveSpokenCharStart(shotId: String): Int? {
        if (shotId.isBlank()) return null
        val start = liveSpokenCharStart
        if (start < 0 || liveSpokenShotId != shotId) return null
        return if (isTtsSpeaking()) start else null
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            installProgressListener()
            try {
                if (selectedVoiceName.isNotBlank()) {
                    applyVoiceInternal(selectedVoiceName)
                } else if (selectedLocaleTag.isNotBlank()) {
                    tts?.language = Locale.forLanguageTag(selectedLocaleTag)
                } else {
                    tts?.language = Locale.getDefault()
                }
            } catch (_: Exception) {
                try { tts?.language = Locale.getDefault() } catch (_: Exception) {}
            }
        } else {
            ttsReady = false
        }
        onTtsReadyCallback?.invoke()
    }

    fun getInstalledEngines(): List<TtsEngineInfo> {
        val list = mutableListOf(TtsEngineInfo("", "System Default Engine"))
        return try {
            val engs = tts?.engines.orEmpty()
            val seen = mutableSetOf<String>()
            engs.forEach { info ->
                if (info.name.isNotBlank() && seen.add(info.name)) {
                    list.add(TtsEngineInfo(info.name, info.label.ifBlank { info.name }))
                }
            }
            list
        } catch (_: Exception) {
            list
        }
    }

    fun switchEngine(enginePkg: String) {
        val pkg = enginePkg.trim()
        currentEnginePkg = pkg
        ttsReady = false
        prefs.edit().putString("engine_pkg", pkg).apply()
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        tts = try {
            createTtsInstance(pkg)
        } catch (_: Exception) {
            currentEnginePkg = ""
            prefs.edit().putString("engine_pkg", "").apply()
            createTtsInstance("")
        }
    }

    fun getAvailableVoices(): List<TtsVoiceInfo> {
        if (!ttsReady) return emptyList()
        return try {
            val rawVoices = tts?.voices.orEmpty()
            rawVoices.mapNotNull { v ->
                val loc = v.locale ?: return@mapNotNull null
                val tag = loc.toLanguageTag()
                val langLabel = buildString {
                    append(loc.displayLanguage.ifBlank { tag })
                    if (loc.displayCountry.isNotBlank()) append(" (${loc.displayCountry})")
                }
                val qLabel = when {
                    v.quality >= Voice.QUALITY_VERY_HIGH -> "HD+"
                    v.quality >= Voice.QUALITY_HIGH -> "HD"
                    v.quality <= Voice.QUALITY_LOW -> "Lite"
                    else -> "Std"
                }
                val netLabel = if (v.isNetworkConnectionRequired) "Online" else "Offline"
                val shortCode = v.name
                    .removePrefix("$tag-")
                    .removePrefix(tag.lowercase() + "-")
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                    .ifBlank { v.name }
                TtsVoiceInfo(
                    name = v.name,
                    localeTag = tag,
                    languageLabel = langLabel,
                    displayLabel = "$langLabel · $shortCode [$qLabel · $netLabel]",
                    isNetwork = v.isNetworkConnectionRequired,
                    quality = v.quality
                )
            }.sortedWith(
                compareBy<TtsVoiceInfo>(
                    { !(it.localeTag.startsWith("hi", true) || it.localeTag.equals("en-IN", true)) },
                    { it.languageLabel.lowercase() },
                    { it.isNetwork },
                    { -it.quality },
                    { it.name.lowercase() }
                )
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getAvailableLocales(): List<Pair<String, String>> {
        val voices = getAvailableVoices()
        val seen = linkedMapOf<String, String>()
        voices.forEach { v -> if (!seen.containsKey(v.localeTag)) seen[v.localeTag] = v.languageLabel }
        return listOf("" to "All Languages") + seen.entries.map { it.key to it.value }
    }

    private fun applyVoiceInternal(voiceName: String): Boolean {
        val eng = tts ?: return false
        val target = eng.voices?.firstOrNull { it.name == voiceName } ?: return false
        return try {
            eng.voice = target
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setVoiceByName(voiceName: String): Boolean {
        selectedVoiceName = voiceName
        prefs.edit().putString("voice_name", voiceName).apply()
        if (voiceName.isBlank()) {
            if (selectedLocaleTag.isNotBlank()) {
                try { tts?.language = Locale.forLanguageTag(selectedLocaleTag) } catch (_: Exception) {}
            }
            return true
        }
        return applyVoiceInternal(voiceName)
    }

    fun setLanguageFilter(localeTag: String) {
        selectedLocaleTag = localeTag
        prefs.edit().putString("locale_tag", localeTag).apply()
        if (localeTag.isNotBlank() && selectedVoiceName.isBlank()) {
            try { tts?.language = Locale.forLanguageTag(localeTag) } catch (_: Exception) {}
        }
    }

    fun saveTtsTuning(pitch: Float, rate: Float) {
        ttsPitch = pitch.coerceIn(0.6f, 1.8f)
        ttsRate = rate.coerceIn(0.5f, 1.8f)
        prefs.edit().putFloat("pitch", ttsPitch).putFloat("rate", ttsRate).apply()
    }

    fun toggleFavoriteVoice(voiceName: String): Boolean {
        if (voiceName.isBlank()) return false
        val next = favoriteVoices.toMutableSet()
        val added = if (voiceName in next) { next.remove(voiceName); false } else { next.add(voiceName); true }
        favoriteVoices = next
        prefs.edit().putStringSet("fav_voices", next).apply()
        return added
    }

    fun getLiveLipSyncLevel(): Float? {
        if (!isTtsSpeaking() && !isShotTtsPlaying()) return null
        val elapsedMs = (System.currentTimeMillis() - liveTtsPulseAtMs).coerceAtLeast(0L)
        val decay = exp(-elapsedMs / 240.0).toFloat()
        return (liveTtsPulse * decay + 0.14f).coerceIn(0f, 1f)
    }

    private fun findBestOfflineVoiceForLang(langPrefix: String): Voice? {
        val eng = tts ?: return null
        return try {
            val all = eng.voices.orEmpty()
            val matches = all.filter { it.locale?.language?.equals(langPrefix, ignoreCase = true) == true }
            matches.firstOrNull { !it.isNetworkConnectionRequired && it.locale.country.equals("IN", ignoreCase = true) }
                ?: matches.firstOrNull { !it.isNetworkConnectionRequired }
                ?: matches.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Synthesizes a single dialogue line to a WAV file synchronously (call from a background dispatcher!).
     * Serialized via ttsSynthLock, auto-selects Hindi voice for Devanagari text, retries with an
     * offline voice if needed, and records clear diagnostics in [lastSynthError].
     */
    fun synthesizeLineToFile(
        text: String,
        pitch: Float = ttsPitch,
        rate: Float = ttsRate,
        voiceNameOverride: String? = null,
        outFile: File,
        timeoutMs: Long = 18_000L
    ): Boolean {
        lastSynthError = ""
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            lastSynthError = "Empty dialogue text"
            return false
        }
        // Wait briefly if engine is still initializing
        val waitStart = System.currentTimeMillis()
        while (!ttsReady && System.currentTimeMillis() - waitStart < 3_000L) {
            try { Thread.sleep(80) } catch (_: Exception) { break }
        }
        if (!ttsReady) {
            lastSynthError = "TTS engine not ready yet"
            return false
        }
        val eng = tts ?: run {
            lastSynthError = "TTS engine unavailable"
            return false
        }

        val hasDevanagari = cleanText.any { it in '\u0900'..'\u097F' }
        val targetLang = if (hasDevanagari) "hi" else ""

        synchronized(ttsSynthLock) {
            return try {
                outFile.parentFile?.mkdirs()
                if (outFile.exists()) try { outFile.delete() } catch (_: Exception) {}
                try { eng.stop() } catch (_: Exception) {}
                installProgressListener()

                fun applyVoiceAttempt(voiceName: String, langFallback: String): Boolean {
                    if (voiceName.isNotBlank()) {
                        val applied = applyVoiceInternal(voiceName)
                        if (applied) return true
                    }
                    if (langFallback.isNotBlank()) {
                        val offV = findBestOfflineVoiceForLang(langFallback)
                        if (offV != null) {
                            try { eng.voice = offV; return true } catch (_: Exception) {}
                        }
                        try {
                            val r = eng.setLanguage(if (langFallback == "hi") Locale("hi", "IN") else Locale.forLanguageTag(langFallback))
                            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) return true
                        } catch (_: Exception) {}
                    }
                    return false
                }

                fun runOnce(useVoice: String, langFallback: String): Boolean {
                    applyVoiceAttempt(useVoice, langFallback)
                    eng.setPitch(pitch.coerceIn(0.6f, 1.8f))
                    eng.setSpeechRate(rate.coerceIn(0.5f, 1.8f))
                    if (outFile.exists()) try { outFile.delete() } catch (_: Exception) {}

                    val uid = "kmsynth_${System.nanoTime()}"
                    val latch = CountDownLatch(1)
                    val okFlag = booleanArrayOf(false)
                    synthLatches[uid] = latch to okFlag
                    val params = Bundle().apply {
                        putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, uid)
                    }
                    val res = eng.synthesizeToFile(cleanText, params, outFile, uid)
                    if (res != TextToSpeech.SUCCESS) {
                        synthLatches.remove(uid)
                        lastSynthError = "synthesizeToFile error ($res)"
                        return false
                    }
                    val completed = latch.await(timeoutMs, TimeUnit.MILLISECONDS)
                    synthLatches.remove(uid)
                    if (!completed) {
                        try { eng.stop() } catch (_: Exception) {}
                        lastSynthError = "TTS timed out (${timeoutMs / 1000}s)"
                        return false
                    }
                    val size = if (outFile.exists()) outFile.length() else 0L
                    if (!okFlag[0] || size <= 44L) {
                        lastSynthError = if (size <= 44L) "Engine produced empty audio ($size bytes)" else "TTS engine reported synthesis error"
                        return false
                    }
                    return true
                }

                val requestedVoice = if (!voiceNameOverride.isNullOrBlank()) voiceNameOverride else selectedVoiceName
                val reqIsHindi = requestedVoice.contains("hi", ignoreCase = true) || selectedLocaleTag.startsWith("hi", ignoreCase = true)
                val firstVoice = if (hasDevanagari && !reqIsHindi) "" else requestedVoice
                val firstLang = if (hasDevanagari) "hi" else selectedLocaleTag

                if (runOnce(firstVoice, firstLang)) {
                    lastSynthError = ""
                    return true
                }

                // Retry once with an installed offline local voice matching language (handles offline HD voices)
                val fallbackLang = if (hasDevanagari) "hi" else (Locale.getDefault().language.ifBlank { "en" })
                val offVoice = findBestOfflineVoiceForLang(fallbackLang)
                if (offVoice != null && offVoice.name != firstVoice) {
                    if (runOnce(offVoice.name, fallbackLang)) {
                        lastSynthError = ""
                        return true
                    }
                }
                false
            } catch (e: Exception) {
                lastSynthError = e.message ?: "TTS exception"
                false
            }
        }
    }

    fun openAndroidTtsSettings(): Boolean {
        return try {
            val intent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getCurrentEngineLabel(): String {
        if (currentEnginePkg.isBlank()) return tts?.defaultEngine ?: "System Default"
        return getInstalledEngines().firstOrNull { it.packageName == currentEnginePkg }?.label ?: currentEnginePkg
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
                val padInst = bgm?.optString("padInstrument", "strings") ?: "strings"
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

                        // Pad / Tanpura drone chord
                        if (chords != null && chords.length() > 0) {
                            val chord = chords.optJSONArray((step / 4) % chords.length())
                            if (chord != null) {
                                sample += OfflineAudioMixer.evalPadChordSample(padInst, chord, stepPhase, t) * bgmVol * duckFactor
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
                val filterMode = l.optString("filter", "lowpass")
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
                    val noiseFilter = if (kind == "noise") OfflineAudioMixer.SfxNoiseFilter(filterMode, sampleRate) else null
                    for (k in 0 until len) {
                        val idx = startIdx + k
                        if (idx >= totalSamples) break
                        val p = k.toDouble() / max(1, len)
                        val freq = f0 + (f1 - f0) * p
                        phase += 2.0 * PI * freq / sampleRate
                        val raw = if (kind == "noise") {
                            noiseFilter!!.process(Random.nextFloat() * 2f - 1f, freq)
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

    var voFilePath: String? = null
        private set

    fun speak(
        text: String,
        pitch: Float = ttsPitch,
        rate: Float = ttsRate,
        voiceNameOverride: String? = null,
        force: Boolean = false,
        shotId: String? = null,
        voiceFx: String? = null
    ) {
        if ((!ttsEnabled && !force) || !ttsReady || text.isBlank()) return
        val cleanFx = voiceFx?.trim().orEmpty()
        if (cleanFx.isNotBlank() && cleanFx != "normal") {
            stopTts()
            stopShotTts()
            val playToken = System.currentTimeMillis()
            shotTtsPlayingId = shotId ?: "__preview__$playToken"
            thread(start = true, name = "KathaLiveFxTts") {
                try {
                    val tmpDry = File(context.cacheDir, "live_fx_dry.wav")
                    val ok = synthesizeLineToFile(text, pitch, rate, voiceNameOverride, tmpDry, 14_000L)
                    if (ok && tmpDry.exists() && shotTtsPlayingId.isNotBlank()) {
                        val processed = renderFxWav(tmpDry, File(context.cacheDir, "live_fx_out.wav"), cleanFx)
                        if (processed != null && processed.exists() && shotTtsPlayingId.isNotBlank()) {
                            playMediaFileAsShotTts(processed, shotId ?: "__preview__", 0)
                            return@thread
                        }
                    }
                    // Fallback to normal TTS if offline file synth fails
                    speakDryInternal(text, pitch, rate, voiceNameOverride, shotId)
                } catch (_: Throwable) {
                    speakDryInternal(text, pitch, rate, voiceNameOverride, shotId)
                }
            }
            return
        }
        speakDryInternal(text, pitch, rate, voiceNameOverride, shotId)
    }

    private fun speakDryInternal(
        text: String,
        pitch: Float,
        rate: Float,
        voiceNameOverride: String?,
        shotId: String?
    ) {
        val eng = tts ?: return
        val chosenVoice = if (!voiceNameOverride.isNullOrBlank()) voiceNameOverride else selectedVoiceName
        if (chosenVoice.isNotBlank()) {
            applyVoiceInternal(chosenVoice)
        } else if (selectedLocaleTag.isNotBlank()) {
            try { eng.language = Locale.forLanguageTag(selectedLocaleTag) } catch (_: Exception) {}
        }
        eng.setPitch(pitch.coerceIn(0.6f, 1.8f))
        eng.setSpeechRate(rate.coerceIn(0.5f, 1.8f))
        val uttId = "km_${System.currentTimeMillis()}_${(Math.random() * 9999).toInt()}"
        clearLiveSpokenRange()
        if (!shotId.isNullOrBlank()) {
            utteranceShotMap[uttId] = shotId
            liveSpokenShotId = shotId
            liveSpokenCharStart = 0
            liveSpokenCharEnd = 0
        }
        eng.speak(text, TextToSpeech.QUEUE_FLUSH, null, uttId)
    }

    fun stopTts() {
        clearLiveSpokenRange()
        utteranceShotMap.clear()
        try { tts?.stop() } catch (_: Exception) {}
    }

    fun isTtsSpeaking(): Boolean = try {
        tts?.isSpeaking == true || shotTtsPlayer?.isPlaying == true || micPlayer?.isPlaying == true
    } catch (_: Exception) { false }

    private fun fxCacheDir(): File = File(context.filesDir, "fx_cache").apply { if (!exists()) mkdirs() }

    fun invalidateVoiceFxCache(shotId: String? = null) {
        try {
            val dir = fxCacheDir()
            val files = dir.listFiles() ?: return
            if (shotId.isNullOrBlank()) {
                files.forEach { it.delete() }
            } else {
                val safe = shotId.replace(Regex("[^a-zA-Z0-9_]"), "_")
                files.filter { it.name.startsWith("${safe}_") }.forEach { it.delete() }
            }
        } catch (_: Throwable) {}
    }

    private fun renderFxWav(srcFile: File, dstFile: File, fxMode: String): File? {
        val dry = OfflineAudioMixer.readAudioFileToMonoFloat(context, srcFile, OfflineAudioMixer.SAMPLE_RATE) ?: return null
        if (dry.isEmpty()) return null
        val asShort = ShortArray(dry.size) { i -> (dry[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
        val fxShort = VoiceEffectsProcessor.applyVoiceFx(asShort, OfflineAudioMixer.SAMPLE_RATE, fxMode)
        val fxFloat = FloatArray(fxShort.size) { i -> fxShort[i] / 32768f }
        return if (OfflineAudioMixer.writeMonoFloatToWav(fxFloat, OfflineAudioMixer.SAMPLE_RATE, dstFile)) dstFile else null
    }

    private fun resolveFxCachedFile(srcFile: File, shotId: String, kind: String, fxMode: String): File? {
        val safe = shotId.replace(Regex("[^a-zA-Z0-9_]"), "_")
        val safeFx = fxMode.replace(Regex("[^a-zA-Z0-9_]"), "_")
        val cached = File(fxCacheDir(), "${safe}_${kind}_${safeFx}.wav")
        if (cached.exists() && cached.length() > 44L && cached.lastModified() >= srcFile.lastModified()) {
            return cached
        }
        return renderFxWav(srcFile, cached, fxMode)
    }

    // Per-shot Microphone Recording (persisted in filesDir/mic_clips/)
    fun startMicRecording(shotId: String): Boolean {
        stopMicRecording()
        invalidateVoiceFxCache(shotId)
        return try {
            val dir = File(context.filesDir, "mic_clips").apply { if (!exists()) mkdirs() }
            val out = File(dir, "mic_${shotId.replace(Regex("[^a-zA-Z0-9_]"), "_")}.m4a")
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

    fun playShotMic(shotId: String, voiceFx: String = ""): Boolean {
        stopShotMic()
        val f = shotMicFiles[shotId] ?: return false
        if (!f.exists()) return false
        val cleanFx = voiceFx.trim()
        if (cleanFx.isNotBlank() && cleanFx != "normal") {
            val safe = shotId.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val safeFx = cleanFx.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val cached = File(fxCacheDir(), "${safe}_mic_${safeFx}.wav")
            if (cached.exists() && cached.length() > 44L && cached.lastModified() >= f.lastModified()) {
                return playMicFileInternal(cached)
            }
            thread(start = true, name = "KathaMicFx") {
                val fxFile = resolveFxCachedFile(f, shotId, "mic", cleanFx) ?: f
                playMicFileInternal(fxFile)
            }
            return true
        }
        return playMicFileInternal(f)
    }

    private fun playMicFileInternal(f: File): Boolean = try {
        stopShotMic()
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

    fun stopShotMic() {
        try { micPlayer?.stop() } catch (_: Exception) {}
        try { micPlayer?.release() } catch (_: Exception) {}
        micPlayer = null
    }

    private fun playMediaFileAsShotTts(f: File, shotId: String, seekMs: Int): Boolean = try {
        stopShotTts()
        val mp = MediaPlayer().apply {
            setDataSource(f.absolutePath)
            setVolume(masterVol, masterVol)
            prepare()
            if (seekMs in 1 until duration) seekTo(seekMs)
            start()
        }
        shotTtsPlayer = mp
        shotTtsPlayingId = shotId
        liveTtsPulse = 0.72f
        liveTtsPulseAtMs = System.currentTimeMillis()
        true
    } catch (_: Exception) {
        false
    }

    // Per-shot generated TTS WAV playback (exact timeline sync + live Voice FX parity!)
    fun playShotTts(shotId: String, seekMs: Int = 0, voiceFx: String = ""): Boolean {
        stopShotTts()
        val f = shotTtsFiles[shotId] ?: return false
        if (!f.exists() || f.length() <= 44L) return false
        val cleanFx = voiceFx.trim()
        if (cleanFx.isNotBlank() && cleanFx != "normal") {
            val safe = shotId.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val safeFx = cleanFx.replace(Regex("[^a-zA-Z0-9_]"), "_")
            val cached = File(fxCacheDir(), "${safe}_tts_${safeFx}.wav")
            if (cached.exists() && cached.length() > 44L && cached.lastModified() >= f.lastModified()) {
                return playMediaFileAsShotTts(cached, shotId, seekMs)
            }
            shotTtsPlayingId = shotId
            thread(start = true, name = "KathaTtsFx") {
                val fxFile = resolveFxCachedFile(f, shotId, "tts", cleanFx) ?: f
                if (shotTtsPlayingId == shotId) {
                    playMediaFileAsShotTts(fxFile, shotId, seekMs)
                }
            }
            return true
        }
        return playMediaFileAsShotTts(f, shotId, seekMs)
    }

    fun isShotTtsPlaying(): Boolean = try { shotTtsPlayer?.isPlaying == true } catch (_: Exception) { false }

    fun getShotTtsPositionSec(shotId: String): Float? {
        if (shotId.isBlank() || shotTtsPlayingId != shotId) return null
        return try {
            val mp = shotTtsPlayer ?: return null
            if (!mp.isPlaying) null else mp.currentPosition / 1000f
        } catch (_: Exception) {
            null
        }
    }

    fun pulseShotTtsLipSync() {
        if (isShotTtsPlaying()) {
            liveTtsPulse = 0.45f + abs(sin(System.currentTimeMillis() / 90.0)).toFloat() * 0.45f
            liveTtsPulseAtMs = System.currentTimeMillis()
        }
    }

    fun stopShotTts() {
        shotTtsPlayingId = ""
        try { shotTtsPlayer?.stop() } catch (_: Exception) {}
        try { shotTtsPlayer?.release() } catch (_: Exception) {}
        shotTtsPlayer = null
    }

    fun clearShotTtsFiles() {
        stopShotTts()
        shotTtsFiles.values.forEach { f -> try { if (f.exists()) f.delete() } catch (_: Exception) {} }
        shotTtsFiles.clear()
        invalidateVoiceFxCache()
    }

    // Persistent External Voiceover Track (MP3/WAV)
    fun copyAndLoadVoiceover(uri: Uri, slug: String): Pair<File, Float>? {
        clearVoiceover()
        return try {
            var ext = "m4a"
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val dn = c.getString(idx).orEmpty()
                        val e = dn.substringAfterLast('.', "").lowercase()
                        if (e in setOf("mp3", "wav", "m4a", "aac", "ogg")) ext = e
                    }
                }
            }
            val safeSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "project" }
            val dir = File(context.filesDir, "voiceovers").apply { if (!exists()) mkdirs() }
            val dst = File(dir, "${safeSlug}_vo.$ext")
            context.contentResolver.openInputStream(uri)?.use { src ->
                dst.outputStream().use { out -> src.copyTo(out) }
            } ?: return null
            val dur = loadVoiceoverFromFile(dst) ?: return null
            dst to dur
        } catch (_: Exception) {
            null
        }
    }

    fun loadVoiceoverFromFile(file: File): Float? {
        if (!file.exists() || file.length() <= 0L) return null
        clearVoiceover()
        return try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
            }
            voPlayer = mp
            voUri = Uri.fromFile(file)
            voFilePath = file.absolutePath
            mp.duration / 1000f
        } catch (_: Exception) {
            null
        }
    }

    fun loadVoiceover(uri: Uri): Float? {
        clearVoiceover()
        return try {
            val mp = MediaPlayer().apply {
                setDataSource(context, uri)
                prepare()
            }
            voPlayer = mp
            voUri = uri
            voFilePath = null
            mp.duration / 1000f
        } catch (_: Exception) {
            null
        }
    }

    fun relinkSavedAudio(proj: JSONObject, slug: String): Int {
        var linked = 0
        shotMicFiles.clear()
        shotTtsFiles.clear()
        val safeSlug = slug.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "project" }
        val ttsDir = File(context.filesDir, "generated_tts/$safeSlug")
        val micDir = File(context.filesDir, "mic_clips")
        val shots = proj.optJSONArray("shots")
        if (shots != null) {
            for (i in 0 until shots.length()) {
                val sh = shots.optJSONObject(i) ?: continue
                val shId = sh.optString("id", "shot_$i")
                val safeId = shId.replace(Regex("[^a-zA-Z0-9_]"), "_")
                // Relink mic recording
                val micPath = sh.optString("audio_path").ifBlank { sh.optString("vo_path") }
                val micCand = when {
                    micPath.isNotBlank() && File(micPath).exists() -> File(micPath)
                    File(micDir, "mic_$safeId.m4a").exists() -> File(micDir, "mic_$safeId.m4a")
                    else -> null
                }
                if (micCand != null && micCand.length() > 64L) {
                    shotMicFiles[shId] = micCand
                    linked++
                }
                // Relink generated TTS WAV
                val wavPath = sh.optString("tts_wav_path")
                val wavCand = when {
                    wavPath.isNotBlank() && File(wavPath).exists() -> File(wavPath)
                    File(ttsDir, "$shId.wav").exists() -> File(ttsDir, "$shId.wav")
                    else -> null
                }
                if (wavCand != null && wavCand.length() > 44L) {
                    shotTtsFiles[shId] = wavCand
                    linked++
                }
            }
        }
        // Relink project external voiceover if saved in meta
        val voSaved = proj.optJSONObject("meta")?.optString("voiceover_path").orEmpty()
        if (voSaved.isNotBlank() && File(voSaved).exists()) {
            loadVoiceoverFromFile(File(voSaved))?.let { linked++ }
        } else {
            clearVoiceover()
        }
        return linked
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
        voFilePath = null
    }

    fun release() {
        stopBgm()
        stopTts()
        stopMicRecording()
        stopShotMic()
        stopShotTts()
        clearVoiceover()
        try { tts?.shutdown() } catch (_: Exception) {}
    }
}
