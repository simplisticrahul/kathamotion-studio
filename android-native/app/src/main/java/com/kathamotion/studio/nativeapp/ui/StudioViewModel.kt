package com.kathamotion.studio.nativeapp.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kathamotion.studio.nativeapp.audio.NativeAudioSynth
import com.kathamotion.studio.nativeapp.audio.OfflineAudioMixer
import com.kathamotion.studio.nativeapp.audio.TtsEngineInfo
import com.kathamotion.studio.nativeapp.audio.TtsVoiceInfo
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.data.SavedCheckpoint
import com.kathamotion.studio.nativeapp.data.SavedProjectItem
import com.kathamotion.studio.nativeapp.data.VaultItem
import com.kathamotion.studio.nativeapp.export.NativeVideoExporter
import com.kathamotion.studio.nativeapp.render.CreatureCatalog
import com.kathamotion.studio.nativeapp.render.CreaturePreset
import com.kathamotion.studio.nativeapp.render.StudioRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class InspectorTab(val label: String) {
    SCENE("Scene"), RIG("Rig"), ANIM("Anim"), AUDIO("Audio"), JSON("JSON"), EXPORT("Export")
}

enum class StudioModal {
    NONE, PROJECTS, VAULT, STORYBOARD, SCRIPT_GEN, CAST_SHEET, PROMPT_BUILDER, SHORTCUTS, QUICK_SEARCH, NEW_WIZARD, VOICE_CAST
}

data class SavedAnimCombo(
    val id: String,
    val name: String,
    val stepsJson: String,
    val count: Int,
    val totalSec: Float
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx: Context = application.applicationContext
    private val uxPrefs = ctx.getSharedPreferences("km_ux_prefs", Context.MODE_PRIVATE)
    val renderer = StudioRenderer()
    private val thumbRenderer = StudioRenderer()
    val audio = NativeAudioSynth(ctx)

    val promptsData: JSONObject = ProjectEngine.loadPrompts(ctx)
    val librariesData: JSONObject = ProjectEngine.loadLibraries(ctx)
    val studioAnimationsData: JSONObject = ProjectEngine.loadStudioAnimations(ctx)

    var proj by mutableStateOf(ProjectEngine.loadAutosave(ctx) ?: ProjectEngine.loadDemo(ctx))
        private set
    var revision by mutableIntStateOf(0)
        private set

    var activeShotIdx by mutableIntStateOf(0)
    var activeInstIdx by mutableIntStateOf(0)
    var activeLayerIdx by mutableIntStateOf(0)
    var playTime by mutableFloatStateOf(0f)
    var isPlaying by mutableStateOf(false)
    var isSimpleMode by mutableStateOf(true)
    var showKmHub by mutableStateOf(true)
    var kmHubSubmenu by mutableStateOf("hub") // hub | layers
    var timelineCollapsed by mutableStateOf(false)
    private var _activeTab by mutableStateOf(InspectorTab.SCENE)
    var activeTab: InspectorTab
        get() = _activeTab
        set(value) {
            _activeTab = value
            showKmHub = false
        }
    var activeModal by mutableStateOf(StudioModal.NONE)

    var stageTool by mutableStateOf("select") // select | pan
    var isDraggingWalkArrow by mutableStateOf(false)
    var showGizmos by mutableStateOf(true)
    var showCamBox by mutableStateOf(false)
    var showGuides by mutableStateOf(false)
    var showCaptions by mutableStateOf(true)
    var fastPreview by mutableStateOf(true)
    var isFullscreen by mutableStateOf(false)

    // v3.3.0 Editing UX Upgrades state
    var stageSplitWeight by mutableFloatStateOf(uxPrefs.getFloat("stage_split", 0.45f).coerceIn(0.24f, 0.70f))
    var showOnionSkin by mutableStateOf(false)
    var showSafeZones by mutableStateOf(false)
    var showMultiTrack by mutableStateOf(false)
    var loopShot by mutableStateOf(false)
    var loopBeatIdx by mutableIntStateOf(-1)
    var isSaving by mutableStateOf(false)
    var lastSavedMs by mutableLongStateOf(System.currentTimeMillis())
    var quickSearchQuery by mutableStateOf("")
    var snapGuideX by mutableStateOf<Float?>(null)
    var snapGuideY by mutableStateOf<Float?>(null)
    var copiedPoseJson by mutableStateOf<String?>(null)
    var copiedQueueJson by mutableStateOf<String?>(null)
    var favoriteAnims by mutableStateOf<Set<String>>(loadFavoriteAnims())
    var recentAnims by mutableStateOf<List<String>>(loadRecentAnims())
    var savedCombos by mutableStateOf<List<SavedAnimCombo>>(loadSavedCombos())
    var checkpoints by mutableStateOf(ProjectEngine.loadCheckpoints(ctx))

    var bgmOn by mutableStateOf(true)
    var sfxOn by mutableStateOf(true)
    var ttsOn by mutableStateOf(true)
    var autoDuck by mutableStateOf(true)
    var masterVol by mutableFloatStateOf(1.0f)
    var bgmVol by mutableFloatStateOf(0.72f)
    var ambVol by mutableFloatStateOf(0.55f)
    var sfxVol by mutableFloatStateOf(0.90f)
    var vuLevel by mutableFloatStateOf(0f)
    var perfBadgeText by mutableStateOf("0 ms")

    // Multi-Engine TTS Studio State
    var ttsReady by mutableStateOf(false)
    var ttsStatusText by mutableStateOf("Initializing TTS engine…")
    var ttsEngines by mutableStateOf<List<TtsEngineInfo>>(emptyList())
    var selectedTtsEngine by mutableStateOf(audio.currentEnginePkg)
    var ttsLocales by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var selectedTtsLocale by mutableStateOf(audio.selectedLocaleTag)
    var ttsVoices by mutableStateOf<List<TtsVoiceInfo>>(emptyList())
    var selectedTtsVoice by mutableStateOf(audio.selectedVoiceName)
    var ttsPitch by mutableFloatStateOf(audio.ttsPitch)
    var ttsRate by mutableFloatStateOf(audio.ttsRate)
    var ttsSearchQuery by mutableStateOf("")
    var ttsFavoritesOnly by mutableStateOf(false)
    var favoriteVoices by mutableStateOf(audio.favoriteVoices)
    var isFittingTts by mutableStateOf(false)
    var ttsGenProgress by mutableStateOf("")
    var ttsWavCount by mutableIntStateOf(0)
    var lastMasterTtsWavPath by mutableStateOf<String?>(null)

    // Dedicated Animations & FX Sequencer Tab state
    var animSearchQuery by mutableStateOf("")
    var animCategory by mutableStateOf("All")
    var animQueueMode by mutableStateOf(true) // true = chain sequentially (+ Queue), false = Replace base
    var animDefaultHoldSec by mutableFloatStateOf(1.6f)
    var animDefaultEase by mutableStateOf("ease_in_out")

    companion object {
        const val LARGE_JSON_THRESHOLD = 16_000
        private const val CLIPBOARD_SAFE_MAX = 450_000
    }

    var jsonScope by mutableStateOf("master")
    var jsonText by mutableStateOf("")
    private var fullJsonBuffer: String = ""
    var isLargeJsonLoaded by mutableStateOf(false)
    var largeJsonSummary by mutableStateOf("")
    var isApplyingJson by mutableStateOf(false)
    var jsonStatus by mutableStateOf("Valid")
    var jsonIsError by mutableStateOf(false)
    var diagText by mutableStateOf("Zero hardcoded presets: scenes, actors, motions, BGM, ambience, SFX & TTS are all driven by this JSON.")
    var wizStep by mutableStateOf("p1")
    var wizDone by mutableStateOf(setOf<String>())

    var isExporting by mutableStateOf(false)
    var exportPct by mutableIntStateOf(0)
    var exportStatus by mutableStateOf("Ready to render native H.264 + AAC MP4.")
    var exportRes by mutableIntStateOf(720)
    var exportFps by mutableIntStateOf(30)
    var exportBitrateMbps by mutableIntStateOf(8)
    var exportFileName by mutableStateOf("kathamotion_video")
    var exportIncludeAudio by mutableStateOf(true)
    var exportBurnCaptions by mutableStateOf(true)
    var lastExportedShareFile by mutableStateOf<File?>(null)
    var historyCount by mutableIntStateOf(0)
    var redoCount by mutableIntStateOf(0)
    @Volatile private var cancelExportFlag = false

    var toastMsg by mutableStateOf<String?>(null)
    var toastShowUndo by mutableStateOf(false)
    var lastUndoLabel by mutableStateOf("")
    var activeVisualPicker by mutableStateOf<String?>(null) // hair | outfit | expression | look | room | null
    var editingTransitionShotIdx by mutableIntStateOf(-1)
    var canvasSelectionMode by mutableStateOf("actor") // actor | prop | bg
    var recentDropdownMap by mutableStateOf(loadRecentDropdowns())
    var voFileName by mutableStateOf<String?>(null)
    var isRecordingMic by mutableStateOf(false)
    var recordingShotId by mutableStateOf<String?>(null)

    // v4.0.0-native Pro Animation Studio State
    var poseMode by mutableStateOf(false)
    var fxDrawMode by mutableStateOf(false)
    var fxBrushColor by mutableStateOf("#FDE047")
    var fxBrushMode by mutableStateOf("brush") // brush | smear | spark | arrow
    var fxBrushGlow by mutableStateOf(false)
    var selectedPropIdx by mutableIntStateOf(-1)
    var proxyPreview by mutableStateOf(false)
    var greenScreenExport by mutableStateOf(false)
    var timelineZoom by mutableFloatStateOf(1f)
    var waveformPeaks by mutableStateOf(FloatArray(0))
    var stageViewScale by mutableFloatStateOf(1f)
    var stageViewPanX by mutableFloatStateOf(0f)
    var stageViewPanY by mutableFloatStateOf(0f)
    var pendingStickerImport by mutableStateOf(false)
    val customFontsDir: File = File(ctx.filesDir, "custom_fonts").apply { if (!exists()) mkdirs() }
    var customFonts by mutableStateOf<List<String>>(emptyList())

    var savedProjects by mutableStateOf(ProjectEngine.loadLibrary(ctx))
    var vaultItems by mutableStateOf(ProjectEngine.loadVault(ctx))
    val shotThumbnails = mutableStateMapOf<String, Bitmap>()

    private val historyStack = ArrayDeque<String>()
    private val historyLabels = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private val redoLabels = ArrayDeque<String>()
    private var isSliderEditing = false
    private var sliderDragBaseline: String? = null
    private var playJob: Job? = null
    private var toastJob: Job? = null
    private var autosaveJob: Job? = null
    private var thumbJob: Job? = null
    private val thumbMutex = Mutex()
    private val firedCues = mutableSetOf<String>()
    private var lastSpokenShotId: String? = null

    init {
        renderer.customFontsDir = customFontsDir
        thumbRenderer.customFontsDir = customFontsDir
        refreshCustomFonts()
        audio.onTtsReadyCallback = {
            viewModelScope.launch { refreshTtsOptions() }
        }
        pushHistorySnapshot()
        syncJsonFromScope()
        refreshExportSlug()
        relinkProjectAudio()
        refreshAllThumbnails()
        refreshTtsOptions()
    }

    private fun relinkProjectAudio() {
        audio.relinkSavedAudio(proj, exportFileName)
        audio.invalidateVoiceFxCache()
        ttsWavCount = audio.shotTtsFiles.size
        val voSaved = proj.optJSONObject("meta")?.optString("voiceover_path").orEmpty()
        voFileName = if (voSaved.isNotBlank() && File(voSaved).exists()) File(voSaved).name else null
        refreshWaveformPeaks()
    }

    private fun loadFavoriteAnims(): Set<String> =
        uxPrefs.getStringSet("fav_anims", emptySet())?.toSet() ?: emptySet()

    private fun loadRecentAnims(): List<String> {
        val raw = uxPrefs.getString("recent_anims", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").filter { it.isNotBlank() }.take(8)
    }

    private fun loadSavedCombos(): List<SavedAnimCombo> {
        return try {
            val raw = uxPrefs.getString("saved_combos", "").orEmpty()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SavedAnimCombo(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    stepsJson = o.optString("steps"),
                    count = o.optInt("count", 0),
                    totalSec = o.optDouble("totalSec", 0.0).toFloat()
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistSavedCombos(items: List<SavedAnimCombo>) {
        val arr = JSONArray()
        items.take(15).forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("name", it.name); put("steps", it.stepsJson)
                put("count", it.count); put("totalSec", it.totalSec.toDouble())
            })
        }
        uxPrefs.edit().putString("saved_combos", arr.toString()).apply()
    }

    fun updateStageSplitWeight(w: Float, persist: Boolean = false) {
        val clamped = w.coerceIn(0.24f, 0.70f)
        stageSplitWeight = clamped
        if (persist) uxPrefs.edit().putFloat("stage_split", clamped).apply()
    }

    fun refreshTtsOptions() {
        ttsReady = audio.ttsReady
        ttsEngines = audio.getInstalledEngines()
        selectedTtsEngine = audio.currentEnginePkg
        if (ttsReady) {
            val allVoices = audio.getAvailableVoices()
            ttsVoices = allVoices
            ttsLocales = audio.getAvailableLocales()
            selectedTtsLocale = audio.selectedLocaleTag
            selectedTtsVoice = audio.selectedVoiceName
            ttsStatusText = "${audio.getCurrentEngineLabel()} · ${allVoices.size} voices"
        } else {
            ttsVoices = emptyList()
            ttsLocales = listOf("" to "All Languages")
            ttsStatusText = "Loading engine…"
        }
    }

    fun selectTtsEngine(enginePkg: String) {
        selectedTtsEngine = enginePkg
        ttsReady = false
        ttsStatusText = "Switching TTS engine…"
        audio.setVoiceByName("")
        selectedTtsVoice = ""
        audio.switchEngine(enginePkg)
        showToast("Switching TTS engine…")
    }

    fun selectTtsLocale(localeTag: String) {
        selectedTtsLocale = localeTag
        audio.setLanguageFilter(localeTag)
        // If current voice doesn't match the new locale filter, clear voice selection so engine picks best match
        if (localeTag.isNotBlank() && selectedTtsVoice.isNotBlank()) {
            val cur = ttsVoices.firstOrNull { it.name == selectedTtsVoice }
            if (cur != null && !cur.localeTag.equals(localeTag, ignoreCase = true)) {
                selectedTtsVoice = ""
                audio.setVoiceByName("")
            }
        }
    }

    fun selectTtsVoice(voiceName: String) {
        selectedTtsVoice = voiceName
        audio.setVoiceByName(voiceName)
        if (voiceName.isNotBlank()) {
            val v = ttsVoices.firstOrNull { it.name == voiceName }
            showToast("Voice: ${v?.displayLabel ?: voiceName}")
        } else {
            showToast("Voice: Engine Default")
        }
    }

    fun updateTtsTuning(pitch: Float, rate: Float) {
        ttsPitch = pitch.coerceIn(0.6f, 1.8f)
        ttsRate = rate.coerceIn(0.5f, 1.8f)
        audio.saveTtsTuning(ttsPitch, ttsRate)
    }

    fun testTtsVoice(
        sampleText: String? = null,
        voiceOverride: String? = null,
        pitchOverride: Float? = null,
        rateOverride: Float? = null,
        voiceFx: String? = null
    ) {
        if (!audio.ttsReady) {
            showToast("TTS engine not ready yet")
            return
        }
        val activeVoice = if (!voiceOverride.isNullOrBlank()) voiceOverride else selectedTtsVoice
        val vInfo = ttsVoices.firstOrNull { it.name == activeVoice }
        val locTag = vInfo?.localeTag ?: selectedTtsLocale
        val fallback = if (locTag.startsWith("hi", ignoreCase = true)) {
            "नमस्ते, कथा मोशन स्टूडियो में आपका स्वागत है।"
        } else {
            "Hello! Welcome to KathaMotion Studio. This is a voice preview."
        }
        val text = sampleText?.takeIf { it.isNotBlank() } ?: fallback
        val usePitch = pitchOverride ?: ttsPitch
        val useRate = rateOverride ?: ttsRate
        val useFx = voiceFx ?: curShot()?.let { resolveActorVoiceFxForShot(it) }.orEmpty()
        audio.speak(
            text,
            pitch = usePitch,
            rate = useRate,
            voiceNameOverride = voiceOverride,
            force = true,
            voiceFx = useFx
        )
    }

    fun openTtsSettings() {
        if (!audio.openAndroidTtsSettings()) {
            showToast("Open Android Settings → System → Text-to-speech")
        }
    }

    fun toggleFavoriteVoice(voiceName: String) {
        if (voiceName.isBlank()) return
        val added = audio.toggleFavoriteVoice(voiceName)
        favoriteVoices = audio.favoriteVoices
        showToast(if (added) "Added to favorite voices" else "Removed from favorites")
    }

    private fun resolveActorVoiceForShot(shot: JSONObject): Triple<String?, Float, Float> {
        val sp = shot.optString("speaker")
        var actorVoice: String? = null
        var actorPitch = ttsPitch
        var actorRate = ttsRate
        val actorsObj = proj.optJSONObject("actors")
        if (actorsObj != null && sp.isNotBlank()) {
            for (k in actorsObj.keys()) {
                val rig = actorsObj.optJSONObject(k) ?: continue
                if (k.equals(sp, ignoreCase = true) || rig.optString("name").equals(sp, ignoreCase = true)) {
                    rig.optString("tts_voice").takeIf { it.isNotBlank() }?.let { actorVoice = it }
                    if (rig.has("voice_pitch")) actorPitch = rig.optDouble("voice_pitch", ttsPitch.toDouble()).toFloat()
                    if (rig.has("voice_rate")) actorRate = rig.optDouble("voice_rate", ttsRate.toDouble()).toFloat()
                    break
                }
            }
        }
        return Triple(actorVoice, actorPitch, actorRate)
    }

    private fun resolveActorVoiceFxForShot(sh: JSONObject): String {
        val explicit = sh.optString("voice_fx")
        if (explicit.isNotBlank()) return explicit
        val sp = sh.optString("speaker")
        val actorsObj = proj.optJSONObject("actors")
        if (actorsObj != null && sp.isNotBlank()) {
            for (k in actorsObj.keys()) {
                val rig = actorsObj.optJSONObject(k) ?: continue
                if (k.equals(sp, ignoreCase = true) || rig.optString("name").equals(sp, ignoreCase = true)) {
                    return rig.optString("voice_fx")
                }
            }
        }
        return ""
    }

    private fun ttsOutputDir(): File {
        val safeSlug = exportFileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "project" }
        return File(ctx.filesDir, "generated_tts/$safeSlug").apply { if (!exists()) mkdirs() }
    }

    fun clearGeneratedTtsWavs() {
        audio.clearShotTtsFiles()
        ttsWavCount = 0
        lastMasterTtsWavPath = null
        refreshWaveformPeaks()
        showToast("Cleared generated TTS WAVs")
    }

    fun fitShotDurationToTts(shotIdx: Int) {
        if (isFittingTts) return
        val shots = proj.optJSONArray("shots") ?: return
        if (shotIdx !in 0 until shots.length()) return
        val sh = shots.optJSONObject(shotIdx) ?: return
        val shId = sh.optString("id", "shot_$shotIdx")
        val txt = sh.optString("tts_text").ifBlank { sh.optString("caption") }.trim()
        if (txt.isEmpty()) { showToast("No dialogue text in Shot ${shotIdx + 1}"); return }
        val (voice, pitch, rate) = resolveActorVoiceForShot(sh)
        isFittingTts = true
        ttsGenProgress = "Generating WAV for Shot ${shotIdx + 1}…"
        showToast(ttsGenProgress)
        viewModelScope.launch {
            data class SingleFit(val file: File?, val rawSec: Double?, val wordTimings: JSONArray?, val err: String)
            val res = withContext(Dispatchers.Default) {
                val outFile = File(ttsOutputDir(), "${shId}.wav")
                val ok = audio.synthesizeLineToFile(txt, pitch, rate, voice, outFile, 18_000L)
                if (!ok) {
                    SingleFit(null, null, null, audio.lastSynthError.ifBlank { "TTS failed" })
                } else {
                    val sr = OfflineAudioMixer.SAMPLE_RATE
                    val pcm = OfflineAudioMixer.readAudioFileToMonoFloat(ctx, outFile, sr)
                    val sec = if (pcm != null && pcm.isNotEmpty()) {
                        pcm.size.toDouble() / sr.toDouble()
                    } else {
                        OfflineAudioMixer.getAudioDurationSec(ctx, outFile)
                    }
                    if (sec != null && sec > 0.05) {
                        val wt = ProjectEngine.computeWordTimings(txt, 0.08f, sec.toFloat(), pcm, sr)
                        SingleFit(outFile, sec, wt, "")
                    } else {
                        SingleFit(null, null, null, "Could not decode WAV duration")
                    }
                }
            }
            isFittingTts = false
            ttsGenProgress = ""
            if (res.file != null && res.rawSec != null) {
                audio.shotTtsFiles[shId] = res.file
                audio.invalidateVoiceFxCache(shId)
                ttsWavCount = audio.shotTtsFiles.size
                val fitted = (ceil((res.rawSec + 0.40) * 10.0) / 10.0).coerceIn(1.2, 30.0)
                mutateProject { p ->
                    val targetShot = p.optJSONArray("shots")?.optJSONObject(shotIdx) ?: return@mutateProject
                    targetShot.put("duration", fitted)
                    targetShot.put("tts_wav_path", res.file.absolutePath)
                    if (res.wordTimings != null) {
                        targetShot.put("word_timings", res.wordTimings)
                        targetShot.put("word_timings_text", txt)
                    }
                }
                refreshWaveformPeaks()
                refreshAllThumbnails()
                markLastHistoryLabel("Fit Shot TTS")
                showToast("Shot ${shotIdx + 1}: WAV ready & fitted to ${String.format(Locale.US, "%.1fs", fitted)}", showUndo = true)
            } else {
                showToast("Shot ${shotIdx + 1} failed: ${res.err}")
            }
        }
    }

    /**
     * 1-Click: Synthesizes every spoken shot into a persistent per-shot WAV attached directly to
     * the timeline, adjusts each shot's duration to match the exact audio length, updates live
     * waveform/playback/MP4 export, AND saves a stitched full-timeline WAV in Downloads/KathaMotion/.
     */
    fun fitAllShotDurationsToTts() {
        if (isFittingTts) return
        val shots = proj.optJSONArray("shots") ?: return
        if (shots.length() == 0) { showToast("Add at least 1 shot first"); return }
        if (isPlaying) pausePlayback()
        isFittingTts = true
        val n = shots.length()
        ttsGenProgress = "Starting TTS WAV generation (0/$n)…"
        showToast("Generating & fitting all TTS audio…")
        viewModelScope.launch {
            data class FitResult(
                val fitted: List<Pair<Int, Double>>,
                val wavPaths: Map<Int, String>,
                val wordTimingsByIdx: Map<Int, Pair<String, JSONArray>>,
                val generatedCount: Int,
                val failedCount: Int,
                val firstErr: String,
                val masterSavedPath: String?
            )
            val result = withContext(Dispatchers.Default) {
                val outDir = ttsOutputDir()
                val sr = OfflineAudioMixer.SAMPLE_RATE
                val fitted = mutableListOf<Pair<Int, Double>>()
                val wavPaths = mutableMapOf<Int, String>()
                val wordTimingsByIdx = mutableMapOf<Int, Pair<String, JSONArray>>()
                val perShotPcm = mutableMapOf<Int, FloatArray>()
                val shotDurationsFinal = DoubleArray(n) { i ->
                    max(0.5, shots.optJSONObject(i)?.optDouble("duration", 3.0) ?: 3.0)
                }
                var okCount = 0
                var failCount = 0
                var firstErr = ""

                for (i in 0 until n) {
                    val sh = shots.optJSONObject(i) ?: continue
                    val shId = sh.optString("id", "shot_$i")
                    val sp = sh.optString("speaker")
                    val txt = sh.optString("tts_text").ifBlank { sh.optString("caption") }.trim()
                    if (txt.isEmpty() || sp.equals("NONE", ignoreCase = true)) continue

                    withContext(Dispatchers.Main) {
                        ttsGenProgress = "Generating TTS WAV ${i + 1}/$n…"
                    }
                    val (voice, pitch, rate) = resolveActorVoiceForShot(sh)
                    val outFile = File(outDir, "${shId}.wav")
                    val ok = audio.synthesizeLineToFile(txt, pitch, rate, voice, outFile, 18_000L)
                    if (!ok) {
                        failCount++
                        if (firstErr.isBlank()) firstErr = "Shot ${i + 1}: ${audio.lastSynthError}"
                        continue
                    }
                    val dryPcm = OfflineAudioMixer.readAudioFileToMonoFloat(ctx, outFile, sr)
                    val rawSec = if (dryPcm != null && dryPcm.isNotEmpty()) {
                        dryPcm.size.toDouble() / sr.toDouble()
                    } else {
                        OfflineAudioMixer.getAudioDurationSec(ctx, outFile)
                    }
                    if (rawSec == null || rawSec <= 0.05) {
                        failCount++
                        if (firstErr.isBlank()) firstErr = "Shot ${i + 1}: invalid WAV"
                        continue
                    }

                    // Keep dry WAV per shot so OfflineAudioMixer never double-applies voice_fx on MP4 export
                    audio.shotTtsFiles[shId] = outFile
                    audio.invalidateVoiceFxCache(shId)
                    wavPaths[i] = outFile.absolutePath
                    val durFitted = (ceil((rawSec + 0.40) * 10.0) / 10.0).coerceIn(1.2, 30.0)
                    fitted.add(i to durFitted)
                    shotDurationsFinal[i] = durFitted
                    wordTimingsByIdx[i] = txt to ProjectEngine.computeWordTimings(txt, 0.08f, rawSec.toFloat(), dryPcm, sr)
                    okCount++

                    if (dryPcm != null) {
                        val fxName = resolveActorVoiceFxForShot(sh)
                        val fxPcm = if (fxName.isNotBlank() && fxName != "normal") {
                            val asShort = ShortArray(dryPcm.size) { k -> (dryPcm[k].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
                            val processed = com.kathamotion.studio.nativeapp.audio.VoiceEffectsProcessor.applyVoiceFx(asShort, sr, fxName)
                            FloatArray(processed.size) { k -> processed[k] / 32768f }
                        } else dryPcm
                        perShotPcm[i] = fxPcm
                    }
                }

                // Stitch all generated shots into one full-timeline master WAV saved to Downloads/KathaMotion/
                var savedMaster: String? = null
                if (perShotPcm.isNotEmpty()) {
                    val totalSec = shotDurationsFinal.sum().coerceAtLeast(0.5)
                    val totalSamples = (totalSec * sr).toInt().coerceAtLeast(1)
                    val masterMix = FloatArray(totalSamples)
                    var cursor = 0.0
                    val leadPad = (sr * 0.08).toInt()
                    for (i in 0 until n) {
                        val shDur = shotDurationsFinal[i]
                        val clip = perShotPcm[i]
                        if (clip != null) {
                            val dstStart = (cursor * sr).toInt() + leadPad
                            val avail = (totalSamples - dstStart).coerceAtLeast(0)
                            val copyLen = minOf(clip.size, avail)
                            for (k in 0 until copyLen) {
                                masterMix[dstStart + k] = (masterMix[dstStart + k] + clip[k]).coerceIn(-1f, 1f)
                            }
                        }
                        cursor += shDur
                    }
                    val safeSlug = exportFileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kathamotion" }
                    val tmpMaster = File(outDir, "${safeSlug}_tts_timeline.wav")
                    if (OfflineAudioMixer.writeMonoFloatToWav(masterMix, sr, tmpMaster)) {
                        savedMaster = try {
                            NativeVideoExporter.saveFileToDownloadsPublic(ctx, tmpMaster, "${safeSlug}_tts_timeline.wav", "audio/wav")
                        } catch (_: Exception) {
                            tmpMaster.absolutePath
                        }
                    }
                }
                FitResult(fitted, wavPaths, wordTimingsByIdx, okCount, failCount, firstErr, savedMaster)
            }

            isFittingTts = false
            ttsGenProgress = ""
            ttsWavCount = audio.shotTtsFiles.size
            if (result.masterSavedPath != null) lastMasterTtsWavPath = result.masterSavedPath

            if (result.fitted.isNotEmpty()) {
                mutateProject { p ->
                    val arr = p.optJSONArray("shots") ?: return@mutateProject
                    result.fitted.forEach { (i, d) ->
                        val target = arr.optJSONObject(i) ?: return@forEach
                        target.put("duration", d)
                        result.wavPaths[i]?.let { target.put("tts_wav_path", it) }
                        result.wordTimingsByIdx[i]?.let { (txt, wt) ->
                            target.put("word_timings", wt)
                            target.put("word_timings_text", txt)
                        }
                    }
                }
                playTime = ProjectEngine.getShotStartTime(proj, activeShotIdx)
                refreshWaveformPeaks()
                refreshAllThumbnails()
                markLastHistoryLabel("Fit All TTS WAV")
                val failNote = if (result.failedCount > 0) " (${result.failedCount} skipped)" else ""
                val wavNote = if (result.masterSavedPath != null) " · Master WAV saved" else ""
                showToast("Fitted ${result.generatedCount} shots to TTS$failNote$wavNote!", showUndo = true)
            } else {
                showToast(if (result.firstErr.isNotBlank()) "TTS failed — ${result.firstErr}" else "No spoken TTS lines found")
            }
        }
    }

    private fun loadRecentDropdowns(): Map<String, List<String>> {
        return try {
            val raw = uxPrefs.getString("recent_dropdowns", "").orEmpty()
            if (raw.isBlank()) return emptyMap()
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, List<String>>()
            obj.keys().forEach { k ->
                val arr = obj.optJSONArray(k) ?: return@forEach
                out[k] = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.take(4)
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun recordDropdownPick(label: String, value: String) {
        if (label.isBlank() || value.isBlank()) return
        val next = recentDropdownMap.toMutableMap()
        val list = (listOf(value) + (next[label] ?: emptyList()).filter { it != value }).take(4)
        next[label] = list
        recentDropdownMap = next
        val obj = JSONObject()
        next.forEach { (k, vs) -> obj.put(k, JSONArray(vs)) }
        uxPrefs.edit().putString("recent_dropdowns", obj.toString()).apply()
    }

    fun showToast(msg: String, showUndo: Boolean = false) {
        toastMsg = msg
        toastShowUndo = showUndo && historyStack.size >= 2
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(if (toastShowUndo) 4200 else 2400)
            if (toastMsg == msg) {
                toastMsg = null
                toastShowUndo = false
            }
        }
    }

    fun copyToClipboard(text: String, label: String) {
        if (text.length > CLIPBOARD_SAFE_MAX) {
            showToast("Too large for clipboard (${text.length / 1024} KB) — export to file instead")
            return
        }
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("KathaMotion", text))
            showToast(label)
        } catch (t: Throwable) {
            showToast("Copy failed: ${t.javaClass.simpleName}")
        }
    }

    fun curShot(): JSONObject? {
        val shots = proj.optJSONArray("shots") ?: return null
        if (shots.length() == 0) return null
        val idx = activeShotIdx.coerceIn(0, shots.length() - 1)
        return shots.optJSONObject(idx)
    }

    fun curScene(): JSONObject? {
        val s = curShot() ?: return null
        return ProjectEngine.resolveSceneForShot(proj, s)
    }

    fun curInst(): JSONObject? {
        val s = curShot() ?: return null
        val cast = s.optJSONArray("cast") ?: return null
        if (cast.length() == 0) return null
        return cast.optJSONObject(activeInstIdx.coerceIn(0, cast.length() - 1))
    }

    fun totalDuration(): Float = ProjectEngine.getTotalDuration(proj)

    fun beginSliderEdit() {
        if (isSliderEditing) return
        isSliderEditing = true
        try {
            val snap = proj.toString()
            sliderDragBaseline = snap
            if (historyStack.lastOrNull() != snap) {
                recordHistoryString(snap, "")
            }
        } catch (_: Throwable) {
            sliderDragBaseline = null
        }
    }

    fun commitSliderEdit() {
        if (!isSliderEditing) return
        val base = sliderDragBaseline
        isSliderEditing = false
        sliderDragBaseline = null
        val cur = try { proj.toString() } catch (_: Throwable) { null }
        if (base != null && cur != null && cur != base) {
            recordHistoryString(cur, "")
            syncJsonFromScope()
            scheduleAutosave()
        }
    }

    fun mutateProject(invalidateBg: Boolean = false, recordHistory: Boolean = true, block: (JSONObject) -> Unit) {
        if (recordHistory && !isSliderEditing) pushHistorySnapshot()
        block(proj)
        if (recordHistory && !isSliderEditing) pushHistorySnapshot()
        if (invalidateBg) renderer.invalidateBgCache() else renderer.invalidatePrevFrame()
        revision++
        syncJsonFromScope()
        scheduleAutosave()
        if (recordHistory) {
            curShot()?.let { sh ->
                val sid = sh.optString("id")
                if (sid.isNotBlank()) renderSingleThumbnail(activeShotIdx)
            }
        }
    }

    private fun syncHistoryCounts() {
        historyCount = max(0, historyStack.size - 1)
        redoCount = redoStack.size
        lastUndoLabel = if (historyLabels.size >= 2) historyLabels.lastOrNull().orEmpty() else ""
    }

    private fun pushHistorySnapshot(label: String = "") {
        val snap = try {
            proj.toString()
        } catch (_: OutOfMemoryError) {
            trimHistoryOnMemoryPressure()
            return
        } catch (_: Throwable) {
            return
        }
        recordHistoryString(snap, label)
    }

    private fun recordHistoryString(snap: String, label: String = "") {
        if (historyStack.lastOrNull() == snap) {
            if (label.isNotBlank() && historyLabels.isNotEmpty()) {
                historyLabels.removeLast()
                historyLabels.addLast(label)
                lastUndoLabel = label
            }
            return
        }
        val maxSnaps = when {
            snap.length > 1_500_000 -> 3
            snap.length > 100_000 -> 6
            else -> 30
        }
        historyStack.addLast(snap)
        historyLabels.addLast(label)
        while (historyStack.size > maxSnaps) {
            historyStack.removeFirst()
            if (historyLabels.isNotEmpty()) historyLabels.removeFirst()
        }
        redoStack.clear()
        redoLabels.clear()
        syncHistoryCounts()
    }

    private fun trimHistoryOnMemoryPressure() {
        while (historyStack.size > 1) {
            historyStack.removeFirst()
            if (historyLabels.isNotEmpty()) historyLabels.removeFirst()
        }
        redoStack.clear()
        redoLabels.clear()
        syncHistoryCounts()
    }

    fun markLastHistoryLabel(label: String) {
        if (historyLabels.isNotEmpty()) {
            historyLabels.removeLast()
            historyLabels.addLast(label)
            lastUndoLabel = label
        }
    }

    fun undo(): Boolean {
        if (historyStack.size < 2) { showToast("Nothing to undo"); return false }
        val undoneLbl = if (historyLabels.isNotEmpty()) historyLabels.removeLast() else ""
        redoStack.addLast(historyStack.removeLast())
        redoLabels.addLast(undoneLbl)
        proj = JSONObject(historyStack.last())
        activeShotIdx = activeShotIdx.coerceIn(0, max(0, (proj.optJSONArray("shots")?.length() ?: 1) - 1))
        loopBeatIdx = -1
        renderer.invalidateBgCache()
        revision++
        syncJsonFromScope()
        syncHistoryCounts()
        scheduleAutosave()
        refreshAllThumbnails()
        showToast(if (undoneLbl.isNotBlank()) "Undone: $undoneLbl" else "Undone")
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) { showToast("Nothing to redo"); return false }
        val snap = redoStack.removeLast()
        val lbl = if (redoLabels.isNotEmpty()) redoLabels.removeLast() else ""
        historyStack.addLast(snap)
        historyLabels.addLast(lbl)
        proj = JSONObject(snap)
        activeShotIdx = activeShotIdx.coerceIn(0, max(0, (proj.optJSONArray("shots")?.length() ?: 1) - 1))
        loopBeatIdx = -1
        renderer.invalidateBgCache()
        revision++
        syncJsonFromScope()
        syncHistoryCounts()
        scheduleAutosave()
        refreshAllThumbnails()
        showToast(if (lbl.isNotBlank()) "Redone: $lbl" else "Redone")
        return true
    }

    private fun scheduleAutosave() {
        isSaving = true
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(900)
            val payload = try { proj.toString() } catch (_: Throwable) { null }
            if (payload != null) {
                withContext(Dispatchers.IO) {
                    ProjectEngine.saveAutosaveText(ctx, payload)
                }
            }
            isSaving = false
            lastSavedMs = System.currentTimeMillis()
        }
    }

    fun saveCheckpoint(label: String? = null) {
        val clean = label?.trim()?.takeIf { it.isNotBlank() } ?: "Checkpoint ${checkpoints.size + 1}"
        val item = SavedCheckpoint(
            id = "cp_${System.currentTimeMillis()}",
            name = clean,
            shotsCount = proj.optJSONArray("shots")?.length() ?: 0,
            savedAt = System.currentTimeMillis(),
            json = proj.toString()
        )
        checkpoints = (listOf(item) + checkpoints).take(5)
        ProjectEngine.saveCheckpoints(ctx, checkpoints)
        showToast("Saved checkpoint: $clean")
    }

    fun restoreCheckpoint(item: SavedCheckpoint) {
        try {
            pushHistorySnapshot()
            proj = JSONObject(item.json)
            pushHistorySnapshot()
            activeShotIdx = 0; activeInstIdx = 0; activeLayerIdx = 0; playTime = 0f; loopBeatIdx = -1
            renderer.invalidateBgCache()
            revision++
            syncJsonFromScope()
            scheduleAutosave()
            refreshExportSlug()
            relinkProjectAudio()
            refreshAllThumbnails()
            activeModal = StudioModal.NONE
            showToast("Restored \"${item.name}\"")
        } catch (_: Exception) {
            showToast("Checkpoint restore failed")
        }
    }

    fun deleteCheckpoint(id: String) {
        checkpoints = checkpoints.filterNot { it.id == id }
        ProjectEngine.saveCheckpoints(ctx, checkpoints)
    }

    private fun formatJsonSummary(raw: String, shotsCount: Int? = null): String {
        var lines = 1
        for (i in raw.indices) if (raw[i] == '\n') lines++
        val kb = String.format(Locale.US, "%.1f", raw.length / 1024.0)
        return buildString {
            append("${raw.length} chars · $kb KB · $lines lines")
            if (shotsCount != null) append(" · $shotsCount shots")
        }
    }

    fun getEffectiveJsonText(): String =
        if (isLargeJsonLoaded && fullJsonBuffer.isNotEmpty()) fullJsonBuffer else jsonText

    fun getJsonHeadPreview(maxChars: Int = 1200): String {
        val src = if (fullJsonBuffer.isNotEmpty()) fullJsonBuffer else jsonText
        if (src.isEmpty()) return ""
        return if (src.length <= maxChars) src else src.substring(0, maxChars) + "\n… (preview truncated)"
    }

    fun clearJsonBufferOnly() {
        fullJsonBuffer = ""
        isLargeJsonLoaded = false
        largeJsonSummary = ""
    }

    fun clearJsonInput() {
        clearJsonBufferOnly()
        jsonText = ""
        jsonIsError = false
        jsonStatus = "Cleared"
        diagText = "Ready — paste JSON or tap Paste / Load."
    }

    fun setJsonInput(raw: String, showNotice: Boolean = false) {
        if (raw.length > LARGE_JSON_THRESHOLD) {
            fullJsonBuffer = raw
            isLargeJsonLoaded = true
            largeJsonSummary = formatJsonSummary(raw)
            jsonText = ""
            jsonIsError = false
            jsonStatus = "Buffered · ${raw.length / 1024} KB"
            diagText = "Large JSON (${raw.length / 1024} KB) buffered in background memory to prevent crashes. Tap Apply, Auto-Fix & Apply, or + Merge."
            if (showNotice) showToast("Large JSON buffered safely (${raw.length / 1024} KB)")
        } else {
            clearJsonBufferOnly()
            jsonText = raw
        }
    }

    fun pasteJsonFromClipboard(autoApply: Boolean = false, onLargeBuffered: ((String) -> Unit)? = null) {
        val raw = try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            if (clip == null || clip.itemCount == 0) "" else clip.getItemAt(0).coerceToText(ctx)?.toString().orEmpty()
        } catch (t: Throwable) {
            showToast("Clipboard read failed: ${t.javaClass.simpleName}")
            return
        }
        if (raw.isBlank()) {
            showToast("Clipboard is empty")
            return
        }
        setJsonInput(raw, showNotice = !autoApply && onLargeBuffered == null)
        if (isLargeJsonLoaded && onLargeBuffered != null) {
            onLargeBuffered(largeJsonSummary)
        } else if (!isLargeJsonLoaded && !autoApply) {
            showToast("Pasted (${raw.length} chars)")
        }
        if (autoApply) {
            applyJsonText(autoFix = true, appendMode = false)
        }
    }

    fun copyJsonToClipboard() {
        val txt = getEffectiveJsonText()
        if (txt.isBlank()) {
            showToast("Nothing to copy")
            return
        }
        if (txt.length > CLIPBOARD_SAFE_MAX) {
            showToast("JSON too large for clipboard (${txt.length / 1024} KB) — tap Save to export .json")
            return
        }
        copyToClipboard(txt, "JSON copied!")
    }

    fun syncJsonFromScope(force: Boolean = false) {
        val warns = ProjectEngine.validateProjectRefs(proj)
        val count = proj.optJSONArray("shots")?.length() ?: 0
        jsonIsError = false
        jsonStatus = if (warns.isEmpty()) "Valid · $count Shots" else "Valid · ${warns.size} Warn"
        if (warns.isNotEmpty()) {
            diagText = "Warnings (${warns.size}): ${warns.take(5).joinToString(" | ")}"
        }
        if (!force && activeTab != InspectorTab.JSON) return
        try {
            val scoped = ProjectEngine.getScopedJson(proj, jsonScope)
            val compact = scoped.toString()
            if (compact.length > LARGE_JSON_THRESHOLD) {
                fullJsonBuffer = compact
                isLargeJsonLoaded = true
                largeJsonSummary = formatJsonSummary(compact, count)
                jsonText = ""
            } else {
                clearJsonBufferOnly()
                jsonText = scoped.toString(2)
            }
        } catch (t: Throwable) {
            clearJsonBufferOnly()
            jsonText = ""
            jsonIsError = true
            jsonStatus = "Sync Err"
            diagText = "Preview skipped: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    fun selectJsonScope(scope: String) {
        jsonScope = scope
        syncJsonFromScope(force = true)
    }

    fun applyJsonText(
        autoFix: Boolean = false,
        appendMode: Boolean = false,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (isApplyingJson) {
            showToast("Already applying JSON…")
            onComplete?.invoke(false)
            return
        }
        val raw = getEffectiveJsonText()
        if (raw.isBlank()) {
            showToast("Paste JSON first")
            onComplete?.invoke(false)
            return
        }
        val scopeSnap = jsonScope
        val prevSnap = try {
            proj.toString()
        } catch (_: OutOfMemoryError) {
            trimHistoryOnMemoryPressure()
            null
        } catch (_: Throwable) {
            null
        }
        if (prevSnap != null) recordHistoryString(prevSnap)

        isApplyingJson = true
        jsonIsError = false
        jsonStatus = "Applying…"
        val syncPreview = (activeTab == InspectorTab.JSON)

        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                try {
                    val baseProj = if (prevSnap != null) JSONObject(prevSnap) else JSONObject()
                    val (parsed, fixes) = if (autoFix) {
                        ProjectEngine.autoFixAndParse(raw, baseProj)
                    } else {
                        JSONObject(ProjectEngine.cleanRawJson(raw)) to emptyList()
                    }
                    val merged = ProjectEngine.applyScopedMerge(baseProj, parsed, scopeSnap, appendShots = appendMode)
                    val mergedStr = try { merged.toString() } catch (_: Throwable) { null }
                    val warns = ProjectEngine.validateProjectRefs(merged)
                    val shotsCount = merged.optJSONArray("shots")?.length() ?: 0
                    val previewPair: Triple<Boolean, String, String>? = if (syncPreview) {
                        val scoped = ProjectEngine.getScopedJson(merged, scopeSnap)
                        val compact = scoped.toString()
                        if (compact.length > LARGE_JSON_THRESHOLD) {
                            Triple(true, compact, formatJsonSummary(compact, shotsCount))
                        } else {
                            Triple(false, scoped.toString(2), "")
                        }
                    } else null
                    Result.success(arrayOf<Any?>(merged, mergedStr, fixes, warns, shotsCount, previewPair))
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }

            isApplyingJson = false
            outcome.onSuccess { arr ->
                val merged = arr[0] as JSONObject
                val mergedStr = arr[1] as? String
                @Suppress("UNCHECKED_CAST")
                val fixes = arr[2] as List<String>
                @Suppress("UNCHECKED_CAST")
                val warns = arr[3] as List<String>
                val shotsCount = arr[4] as Int
                @Suppress("UNCHECKED_CAST")
                val preview = arr[5] as? Triple<Boolean, String, String>

                proj = merged
                if (mergedStr != null) recordHistoryString(mergedStr)
                if (scopeSnap == "master" && !appendMode) {
                    activeShotIdx = 0; activeInstIdx = 0; activeLayerIdx = 0; playTime = 0f; loopBeatIdx = -1
                }
                renderer.invalidateBgCache()
                revision++
                jsonIsError = false
                jsonStatus = if (warns.isEmpty()) "Valid · $shotsCount Shots" else "Valid · ${warns.size} Warn"
                if (preview != null) {
                    if (preview.first) {
                        fullJsonBuffer = preview.second
                        isLargeJsonLoaded = true
                        largeJsonSummary = preview.third
                        jsonText = ""
                    } else {
                        clearJsonBufferOnly()
                        jsonText = preview.second
                    }
                } else if (raw.length > LARGE_JSON_THRESHOLD) {
                    clearJsonBufferOnly()
                    jsonText = ""
                }
                scheduleAutosave()
                refreshExportSlug()
                relinkProjectAudio()
                refreshAllThumbnails()
                diagText = buildString {
                    if (appendMode) append("Merged & appended into episode!")
                    else append("Applied ${scopeSnap.uppercase()} JSON cleanly.")
                    if (fixes.isNotEmpty()) append("\nAuto-Fixed: ${fixes.take(5).joinToString(" | ")}")
                    if (warns.isNotEmpty()) append("\nWarnings: ${warns.take(5).joinToString(" | ")}")
                }
                showToast(
                    if (appendMode) "Merged & appended!"
                    else if (fixes.isNotEmpty()) "Auto-fixed ${fixes.size} & applied!"
                    else "JSON Applied!"
                )
                onComplete?.invoke(true)
            }.onFailure { t ->
                if (t is OutOfMemoryError) trimHistoryOnMemoryPressure()
                jsonIsError = true
                jsonStatus = "JSON Error"
                diagText = if (t is OutOfMemoryError) {
                    "Out of memory applying JSON (${raw.length / 1024} KB). Split shots into smaller batches and use + Merge."
                } else {
                    "Error: ${t.javaClass.simpleName}: ${t.message}"
                }
                showToast(if (t is OutOfMemoryError) "JSON too large for memory — split & Merge" else "Invalid JSON")
                onComplete?.invoke(false)
            }
        }
    }

    fun resetDemo() {
        pushHistorySnapshot()
        proj = ProjectEngine.loadDemo(ctx)
        pushHistorySnapshot()
        activeShotIdx = 0; activeInstIdx = 0; activeLayerIdx = 0; playTime = 0f; loopBeatIdx = -1
        renderer.invalidateBgCache()
        revision++
        syncJsonFromScope()
        scheduleAutosave()
        refreshExportSlug()
        relinkProjectAudio()
        refreshAllThumbnails()
        showToast("Demo project restored")
    }

    fun toggleAspect() {
        mutateProject(invalidateBg = true) { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            val next = if (meta.optString("aspect") == "9:16") "16:9" else "9:16"
            meta.put("aspect", next)
            showToast("Switched to $next")
        }
        refreshAllThumbnails()
    }

    fun toggleGreenScreen() {
        mutateProject(invalidateBg = true) { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            val next = !meta.optBoolean("greenScreen", false)
            meta.put("greenScreen", next)
            showToast("Green Screen: ${if (next) "ON" else "OFF"}")
        }
    }

    fun togglePlay() {
        if (isPlaying) pausePlayback() else startPlayback()
    }

    private fun startPlayback() {
        if (isPlaying) return
        isPlaying = true
        firedCues.clear()
        lastSpokenShotId = null
        syncAudioSettings()
        val timing = ProjectEngine.getShotAtTime(proj, playTime)
        val lockedShotIdx = activeShotIdx
        val sounds = proj.optJSONObject("sounds")
        val bgmSpec = timing?.shot?.optString("bgm")?.takeIf { it.isNotBlank() && it != "silence" }?.let {
            sounds?.optJSONObject("bgm")?.optJSONObject(it)
        }
        val ambSpec = timing?.shot?.optString("ambience")?.takeIf { it.isNotBlank() }?.let {
            sounds?.optJSONObject("ambience")?.optJSONObject(it)
        }
        audio.startBgm(bgmSpec, ambSpec)
        if (voFileName != null) audio.playVoiceoverAt(playTime)

        playJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (isPlaying) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
                lastNs = nowNs
                val total = totalDuration()
                playTime += dt
                vuLevel = audio.vuLevel

                // Loop single beat step or active shot if enabled
                val activeBeat = if (loopBeatIdx >= 0) curInst()?.optJSONArray("beats")?.optJSONObject(loopBeatIdx) else null
                if (activeBeat != null) {
                    val sStart = ProjectEngine.getShotStartTime(proj, lockedShotIdx)
                    val bStart = sStart + activeBeat.optDouble("at", 0.0).toFloat()
                    val bHold = activeBeat.optDouble("hold", 1.6).toFloat().coerceAtLeast(0.3f)
                    if (playTime >= bStart + bHold || playTime < bStart) {
                        playTime = bStart
                        firedCues.clear()
                        lastSpokenShotId = null
                    }
                } else if (loopShot) {
                    val sStart = ProjectEngine.getShotStartTime(proj, lockedShotIdx)
                    val sDur = proj.optJSONArray("shots")?.optJSONObject(lockedShotIdx)?.optDouble("duration", 4.0)?.toFloat()?.coerceAtLeast(0.5f) ?: 4f
                    if (playTime >= sStart + sDur || playTime < sStart) {
                        playTime = sStart
                        firedCues.clear()
                        lastSpokenShotId = null
                    }
                } else if (playTime >= total) {
                    playTime = 0f
                    pausePlayback()
                    break
                }

                val tInfo = ProjectEngine.getShotAtTime(proj, playTime) ?: continue
                if (!loopShot && loopBeatIdx < 0 && activeShotIdx != tInfo.index) activeShotIdx = tInfo.index
                val sh = tInfo.shot
                val shId = sh.optString("id")
                val sObj = proj.optJSONObject("sounds")
                audio.updateMix(
                    sh.optString("bgm").takeIf { it.isNotBlank() && it != "silence" }?.let { sObj?.optJSONObject("bgm")?.optJSONObject(it) },
                    sh.optString("ambience").takeIf { it.isNotBlank() }?.let { sObj?.optJSONObject("ambience")?.optJSONObject(it) }
                )
                // Fire SFX cues
                val cues = sh.optJSONArray("sfx_cues")
                if (cues != null) {
                    for (ci in 0 until cues.length()) {
                        val cue = cues.optJSONObject(ci) ?: continue
                        val k = "${shId}_$ci"
                        if (tInfo.localT >= cue.optDouble("at", 0.0).toFloat() && k !in firedCues) {
                            firedCues.add(k)
                            val cid = cue.optString("id").ifBlank { cue.optString("type") }
                            audio.playSfx(sObj?.optJSONObject("sfx")?.optJSONObject(cid))
                        }
                    }
                }
                // Fire Voice / TTS (priority: Mic clip > Generated TTS WAV > Live TTS)
                if (audio.isShotTtsPlaying()) audio.pulseShotTtsLipSync()
                if (lastSpokenShotId != shId) {
                    lastSpokenShotId = shId
                    val shotFx = resolveActorVoiceFxForShot(sh)
                    if (audio.shotMicFiles.containsKey(shId)) {
                        audio.stopTts(); audio.stopShotTts(); audio.playShotMic(shId, shotFx)
                    } else if (ttsOn && voFileName == null && audio.shotTtsFiles.containsKey(shId)) {
                        audio.stopTts(); audio.stopShotMic()
                        audio.playShotTts(shId, (tInfo.localT * 1000f).toInt().coerceAtLeast(0), shotFx)
                    } else if (ttsOn && voFileName == null) {
                        audio.stopShotTts()
                        val sp = sh.optString("speaker")
                        val txt = sh.optString("tts_text").ifBlank { sh.optString("caption") }
                        if (txt.isNotBlank() && !sp.equals("NONE", ignoreCase = true)) {
                            var actorVoice: String? = null
                            var actorPitch = ttsPitch
                            var actorRate = ttsRate
                            val actorsObj = proj.optJSONObject("actors")
                            if (actorsObj != null && sp.isNotBlank()) {
                                for (k in actorsObj.keys()) {
                                    val rig = actorsObj.optJSONObject(k) ?: continue
                                    if (k.equals(sp, ignoreCase = true) || rig.optString("name").equals(sp, ignoreCase = true)) {
                                        rig.optString("tts_voice").takeIf { it.isNotBlank() }?.let { actorVoice = it }
                                        if (rig.has("voice_pitch")) actorPitch = rig.optDouble("voice_pitch", ttsPitch.toDouble()).toFloat()
                                        if (rig.has("voice_rate")) actorRate = rig.optDouble("voice_rate", ttsRate.toDouble()).toFloat()
                                        break
                                    }
                                }
                            }
                            audio.speak(txt, pitch = actorPitch, rate = actorRate, voiceNameOverride = actorVoice, shotId = shId, voiceFx = shotFx)
                        }
                    }
                }
            }
        }
    }

    fun isUsingNarratedCaptions(): Boolean = ProjectEngine.useNarratedCaptions(proj)

    fun setUseNarratedCaptions(enabled: Boolean) {
        mutateProject { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            val sub = meta.optJSONObject("subtitle") ?: JSONObject().also { meta.put("subtitle", it) }
            sub.put("useNarratedText", enabled)
        }
        markLastHistoryLabel(if (enabled) "Narrated Captions ON" else "Narrated Captions OFF")
        refreshAllThumbnails()
        showToast(if (enabled) "Captions replaced with narrated TTS text" else "Captions switched back to custom text")
    }

    fun getLiveSpokenWordIndex(): Int? {
        val timing = ProjectEngine.getShotAtTime(proj, playTime) ?: return null
        val sh = timing.shot
        val shId = sh.optString("id")
        val displayText = ProjectEngine.resolveCaptionText(proj, sh)
        val words = ProjectEngine.splitCaptionWords(displayText)
        if (words.isEmpty()) return null

        // Tier 1: Exact Android TTS UtteranceProgressListener.onRangeStart character offset
        val spokenTxt = sh.optString("tts_text").ifBlank { sh.optString("caption") }.trim()
        val charStart = audio.getLiveSpokenCharStart(shId)
        if (charStart != null && spokenTxt == displayText) {
            return ProjectEngine.wordIndexFromCharOffset(displayText, charStart)
        }

        // Tier 2: Pre-generated TTS WAV MediaPlayer currentPosition (offset by leadPad 0.08s)
        val wavPosSec = audio.getShotTtsPositionSec(shId)
        if (wavPosSec != null) {
            return ProjectEngine.resolveActiveWordIndex(
                words = words,
                text = displayText,
                localT = wavPosSec + 0.08f,
                dur = timing.duration,
                shot = sh
            )
        }
        return null
    }

    fun pausePlayback() {
        isPlaying = false
        playJob?.cancel(); playJob = null
        audio.stopBgm()
        audio.stopTts()
        audio.stopShotMic()
        audio.stopShotTts()
        audio.pauseVoiceover()
        vuLevel = 0f
    }

    fun seekTo(sec: Float) {
        playTime = sec.coerceIn(0f, totalDuration())
        ProjectEngine.getShotAtTime(proj, playTime)?.let { activeShotIdx = it.index }
        firedCues.clear()
        lastSpokenShotId = null
        if (isPlaying && voFileName != null) audio.playVoiceoverAt(playTime)
    }

    fun stepFrame(dir: Int) {
        if (isPlaying) pausePlayback()
        val dt = 1f / exportFps.coerceIn(12, 60).toFloat()
        seekTo(playTime + dir * dt)
    }

    fun toggleLoopBeat(idx: Int) {
        if (loopBeatIdx == idx) {
            loopBeatIdx = -1
            showToast("Step loop OFF")
        } else {
            loopBeatIdx = idx
            loopShot = false
            seekToAnimBeat(idx)
            if (!isPlaying) startPlayback()
            showToast("Looping step #${idx + 1}")
        }
    }

    fun toggleLoopShot() {
        loopShot = !loopShot
        if (loopShot) loopBeatIdx = -1
        showToast(if (loopShot) "Looping active shot" else "Shot loop OFF")
    }

    fun jumpToShot(idx: Int) {
        val count = proj.optJSONArray("shots")?.length() ?: return
        if (count == 0) return
        activeShotIdx = idx.coerceIn(0, count - 1)
        activeInstIdx = 0; activeLayerIdx = 0; loopBeatIdx = -1
        playTime = ProjectEngine.getShotStartTime(proj, activeShotIdx) + if (isPlaying) 0.02f else 0.0f
        firedCues.clear(); lastSpokenShotId = null
        audio.stopTts(); audio.stopShotMic()
        if (isPlaying && voFileName != null) audio.playVoiceoverAt(playTime)
    }

    fun jumpToShotAndSelectActor(shotIdx: Int, instIdx: Int) {
        jumpToShot(shotIdx)
        val len = curShot()?.optJSONArray("cast")?.length() ?: 0
        if (len > 0) activeInstIdx = instIdx.coerceIn(0, len - 1)
    }

    fun openTransitionPicker(shotIdx: Int) {
        val count = proj.optJSONArray("shots")?.length() ?: return
        if (shotIdx in 0 until count) {
            editingTransitionShotIdx = shotIdx
        }
    }

    fun setShotTransition(shotIdx: Int, transId: String, durSec: Float? = null) {
        val shots = proj.optJSONArray("shots") ?: return
        val target = shots.optJSONObject(shotIdx) ?: return
        val cleanId = transId.trim().ifBlank { "cut" }
        mutateProject {
            target.put("transition_in", cleanId)
            if (durSec != null) {
                val rounded = (kotlin.math.round(durSec.coerceIn(0.15f, 1.50f) * 20f) / 20f).toDouble()
                target.put("transition_dur", rounded)
            }
        }
        val spec = ProjectEngine.findTransitionSpec(cleanId)
        val edgeLbl = if (shotIdx == 0) "Intro → Shot 1" else "Shot $shotIdx → Shot ${shotIdx + 1}"
        markLastHistoryLabel("Effect: ${spec.shortLabel}")
        showToast("$edgeLbl: ${spec.icon} ${spec.label}", showUndo = true)
    }

    fun applyTransitionToAllShots(transId: String, durSec: Float) {
        val shots = proj.optJSONArray("shots") ?: return
        val n = shots.length()
        if (n == 0) return
        val cleanId = transId.trim().ifBlank { "cut" }
        val rounded = (kotlin.math.round(durSec.coerceIn(0.15f, 1.50f) * 20f) / 20f).toDouble()
        val startIdx = if (n > 1) 1 else 0
        mutateProject {
            for (i in startIdx until n) {
                shots.optJSONObject(i)?.apply {
                    put("transition_in", cleanId)
                    put("transition_dur", rounded)
                }
            }
        }
        val spec = ProjectEngine.findTransitionSpec(cleanId)
        markLastHistoryLabel("Effect → All Cuts")
        showToast("Applied ${spec.icon} ${spec.label} to all shot cuts!", showUndo = true)
    }

    fun previewTransitionIntoShot(shotIdx: Int) {
        val count = proj.optJSONArray("shots")?.length() ?: return
        if (shotIdx !in 0 until count) return
        editingTransitionShotIdx = -1
        if (isPlaying) pausePlayback()
        loopShot = false
        loopBeatIdx = -1
        activeShotIdx = shotIdx
        val seamT = ProjectEngine.getShotStartTime(proj, shotIdx)
        val startT = if (shotIdx > 0) (seamT - 0.65f).coerceAtLeast(0f) else 0f
        seekTo(startT)
        startPlayback()
        val edgeLbl = if (shotIdx == 0) "Intro → Shot 1" else "Shot $shotIdx → Shot ${shotIdx + 1}"
        showToast("Previewing $edgeLbl")
    }

    fun applyTransitionSfxPreset(shotIdx: Int, transId: String) {
        val shots = proj.optJSONArray("shots") ?: return
        val target = shots.optJSONObject(shotIdx) ?: return
        val sfxId = when (transId.lowercase()) {
            "whip_left", "whip_right", "wipe_left", "slide_up" -> "whoosh"
            "dissolve", "fade_black", "zoom_in" -> "sub_boom"
            "flash_white" -> "thunder"
            "glitch", "shake_cut" -> "horror_sting"
            "iris_wipe" -> "door_creak"
            else -> "cinematic_hit"
        }
        val lib = librariesData.optJSONObject("DAILY_SFX_LIBRARY")?.optJSONObject(sfxId) ?: return
        mutateProject { p ->
            val snd = p.optJSONObject("sounds") ?: JSONObject().also { p.put("sounds", it) }
            val sfxDict = snd.optJSONObject("sfx") ?: JSONObject().also { snd.put("sfx", it) }
            if (!sfxDict.has(sfxId)) {
                sfxDict.put(sfxId, ProjectEngine.cloneJson(lib))
            }
            val cues = target.optJSONArray("sfx_cues") ?: JSONArray().also { target.put("sfx_cues", it) }
            var alreadyAtSeam = false
            for (ci in 0 until cues.length()) {
                val c = cues.optJSONObject(ci) ?: continue
                if (c.optString("id") == sfxId && c.optDouble("at", 9.0) <= 0.12) {
                    alreadyAtSeam = true
                    break
                }
            }
            if (!alreadyAtSeam) {
                cues.put(JSONObject().put("at", 0.0).put("id", sfxId))
            }
        }
        audio.playSfx(lib)
        markLastHistoryLabel("Seam SFX: $sfxId")
        showToast("Paired $sfxId SFX at seam", showUndo = true)
    }

    fun nudgeShotDuration(delta: Float) {
        val s = curShot() ?: return
        val cur = s.optDouble("duration", 3.0)
        val next = (kotlin.math.round((cur + delta) * 10.0) / 10.0).coerceIn(0.5, 60.0)
        mutateProject { _ -> s.put("duration", next) }
        showToast("Shot ${activeShotIdx + 1}: ${String.format(Locale.US, "%.1fs", next)}")
    }

    fun updateActiveShotCaption(text: String) {
        val s = curShot() ?: return
        val useNarrated = isUsingNarratedCaptions()
        mutateProject { _ ->
            if (useNarrated) {
                s.put("tts_text", text)
                s.remove("word_timings")
                s.remove("word_timings_text")
            } else {
                s.put("caption", text)
            }
        }
    }

    fun prevShot() = jumpToShot(activeShotIdx - 1)
    fun nextShot() = jumpToShot(activeShotIdx + 1)

    fun syncAudioSettings() {
        audio.masterVol = masterVol
        audio.bgmVol = bgmVol
        audio.ambVol = ambVol
        audio.sfxVol = sfxVol
        audio.bgmEnabled = bgmOn
        audio.sfxEnabled = sfxOn
        audio.ttsEnabled = ttsOn
        audio.autoDuck = autoDuck
    }

    // Shot Timeline Editing
    fun addShot() {
        val shots = proj.optJSONArray("shots") ?: return
        val base = curShot() ?: return
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: JSONArray().also { p.put("shots", it) }
            val copy = ProjectEngine.cloneJson(base).apply {
                put("id", "s_${System.currentTimeMillis()}")
                put("transition_in", "dissolve")
                put("caption", "New shot...")
                put("tts_text", "New shot...")
            }
            arr.put(copy)
            activeShotIdx = arr.length() - 1
            playTime = ProjectEngine.getShotStartTime(p, activeShotIdx)
        }
        refreshAllThumbnails()
        showToast("Added shot")
    }

    fun splitCurrentShot() {
        val s = curShot() ?: return
        val dur = s.optDouble("duration", 3.0)
        if (dur < 1.2) { showToast("Shot too short to split"); return }
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            val d1 = ((dur * 0.5) * 10).toInt() / 10.0
            val d2 = ((dur - d1) * 10).toInt() / 10.0
            s.put("duration", max(0.6, d1))
            val copy = ProjectEngine.cloneJson(s).apply {
                put("id", "s_split_${System.currentTimeMillis()}")
                put("duration", max(0.6, d2))
                put("transition_in", "cut")
            }
            val nextArr = JSONArray()
            for (i in 0 until arr.length()) {
                nextArr.put(arr.getJSONObject(i))
                if (i == activeShotIdx) nextArr.put(copy)
            }
            p.put("shots", nextArr)
            activeShotIdx++
        }
        refreshAllThumbnails()
        showToast("Split shot")
    }

    fun deleteCurrentShot() {
        val arr = proj.optJSONArray("shots") ?: return
        if (arr.length() <= 1) { showToast("Need at least 1 shot"); return }
        mutateProject { p ->
            val a = p.optJSONArray("shots") ?: return@mutateProject
            val next = JSONArray()
            for (i in 0 until a.length()) if (i != activeShotIdx) next.put(a.getJSONObject(i))
            p.put("shots", next)
            activeShotIdx = activeShotIdx.coerceIn(0, next.length() - 1)
            playTime = ProjectEngine.getShotStartTime(p, activeShotIdx)
        }
        refreshAllThumbnails()
        markLastHistoryLabel("Delete Shot")
        showToast("Deleted shot", showUndo = true)
    }

    fun moveShot(from: Int, to: Int) {
        val arr = proj.optJSONArray("shots") ?: return
        if (to !in 0 until arr.length() || from == to) return
        mutateProject { p ->
            val a = p.optJSONArray("shots") ?: return@mutateProject
            val list = (0 until a.length()).map { a.getJSONObject(it) }.toMutableList()
            val item = list.removeAt(from)
            list.add(to, item)
            p.put("shots", JSONArray(list))
            activeShotIdx = to
        }
        refreshAllThumbnails()
    }

    // Cast & Layer Editing
    fun addActorToShot() {
        val actorKeys = proj.optJSONObject("actors")?.keys()?.asSequence()?.toList().orEmpty()
        if (actorKeys.isEmpty()) { showToast("No actors defined"); return }
        val mot = proj.optJSONObject("motions")?.keys()?.asSequence()?.firstOrNull() ?: "idle"
        val ex = proj.optJSONObject("expressions")?.keys()?.asSequence()?.firstOrNull() ?: "neutral"
        mutateProject {
            val s = curShot() ?: return@mutateProject
            val cast = s.optJSONArray("cast") ?: JSONArray().also { s.put("cast", it) }
            cast.put(JSONObject().apply {
                put("actor", actorKeys.first()); put("x", 0.50); put("x1", 0.50); put("y", 0.83); put("y1", 0.83)
                put("facing", 1); put("view", "three_quarter"); put("motion", mot); put("expression", ex)
                put("hand_pose", "open"); put("talking", false)
            })
            activeInstIdx = cast.length() - 1
        }
    }

    fun deleteActiveActor() {
        mutateProject {
            val s = curShot() ?: return@mutateProject
            val cast = s.optJSONArray("cast") ?: return@mutateProject
            if (cast.length() == 0) return@mutateProject
            val next = JSONArray()
            for (i in 0 until cast.length()) if (i != activeInstIdx) next.put(cast.getJSONObject(i))
            s.put("cast", next)
            activeInstIdx = activeInstIdx.coerceIn(0, max(0, next.length() - 1))
        }
    }

    fun addBeatNow() {
        val inst = curInst() ?: return
        val timing = ProjectEngine.getShotAtTime(proj, playTime)
        val at = ((timing?.localT ?: 1.0f) * 10).toInt() / 10.0
        mutateProject {
            val beats = inst.optJSONArray("beats") ?: JSONArray().also { inst.put("beats", it) }
            beats.put(JSONObject().apply {
                put("at", at)
                put("motion", inst.optString("motion"))
                put("expression", inst.optString("expression"))
                put("view", inst.optString("view", "three_quarter"))
                put("talking", inst.optBoolean("talking", false))
            })
        }
        showToast("Added keyframe @ ${at}s")
    }

    fun dragActorTo(normX: Float, normY: Float) {
        val inst = curInst() ?: return
        if (inst.optBoolean("locked", false)) {
            snapGuideX = null
            snapGuideY = null
            return
        }
        val oldX = inst.optDouble("x", 0.5)
        val oldY = inst.optDouble("y", 0.83)
        val oldX1 = inst.optDouble("x1", oldX)
        val oldY1 = inst.optDouble("y1", oldY)
        var nx = normX.coerceIn(0.05f, 0.95f)
        var ny = normY.coerceIn(0.35f, 0.98f)

        // Smart alignment guides: center & rule-of-thirds vertical snap
        var gx: Float? = null
        val vTargets = floatArrayOf(0.5f, 1f / 3f, 2f / 3f)
        for (t in vTargets) {
            if (kotlin.math.abs(nx - t) < 0.022f) {
                nx = t
                gx = t
                break
            }
        }
        // Ground-Y snap to sibling visible actors
        var gy: Float? = null
        val cast = curShot()?.optJSONArray("cast")
        if (cast != null) {
            for (i in 0 until cast.length()) {
                if (i == activeInstIdx) continue
                val sib = cast.optJSONObject(i) ?: continue
                if (sib.optBoolean("hidden", false)) continue
                val sy = sib.optDouble("y", 0.83).toFloat()
                if (kotlin.math.abs(ny - sy) < 0.022f) {
                    ny = sy
                    gy = sy
                    break
                }
            }
        }
        snapGuideX = gx
        snapGuideY = gy

        val hasWalkOffset = kotlin.math.abs(oldX1 - oldX) > 0.015 || kotlin.math.abs(oldY1 - oldY) > 0.015
        inst.put("x", nx.toDouble())
        inst.put("y", ny.toDouble())
        if (!hasWalkOffset) {
            inst.put("x1", nx.toDouble())
            inst.put("y1", ny.toDouble())
        }
        revision++
    }

    fun toggleActorLock(idx: Int = activeInstIdx) {
        val cast = curShot()?.optJSONArray("cast") ?: return
        val inst = cast.optJSONObject(idx) ?: return
        val next = !inst.optBoolean("locked", false)
        mutateProject { _ -> inst.put("locked", next) }
        showToast(if (next) "Locked ${inst.optString("actor")}" else "Unlocked ${inst.optString("actor")}")
    }

    fun toggleActorHidden(idx: Int = activeInstIdx) {
        val cast = curShot()?.optJSONArray("cast") ?: return
        val inst = cast.optJSONObject(idx) ?: return
        val next = !inst.optBoolean("hidden", false)
        mutateProject { _ -> inst.put("hidden", next) }
        showToast(if (next) "Hidden ${inst.optString("actor")}" else "Shown ${inst.optString("actor")}")
    }

    fun copyActorPose() {
        val inst = curInst() ?: return
        val pose = JSONObject().apply {
            listOf("motion", "expression", "view", "facing", "posture", "hand_pose", "special_pose", "scale0", "talking", "look_at", "hand_prop_override", "walk_mode").forEach { k ->
                if (inst.has(k)) put(k, inst.get(k))
            }
        }
        copiedPoseJson = pose.toString()
        showToast("Copied pose from ${inst.optString("actor")}")
    }

    fun pasteActorPose() {
        val raw = copiedPoseJson ?: run { showToast("Copy a pose first"); return }
        val inst = curInst() ?: return
        try {
            val pose = JSONObject(raw)
            mutateProject { _ ->
                pose.keys().forEach { k -> inst.put(k, pose.get(k)) }
            }
            showToast("Pasted pose onto ${inst.optString("actor")}")
        } catch (_: Exception) {
            showToast("Paste pose failed")
        }
    }

    fun shiftActorZ(delta: Int) {
        val inst = curInst() ?: return
        val next = (inst.optInt("z", 0) + delta).coerceIn(-10, 20)
        mutateProject { _ -> inst.put("z", next) }
        showToast("${inst.optString("actor")} layer Z: $next")
    }

    fun duplicateActiveActor() {
        val inst = curInst() ?: return
        mutateProject {
            val s = curShot() ?: return@mutateProject
            val cast = s.optJSONArray("cast") ?: return@mutateProject
            val copy = ProjectEngine.cloneJson(inst)
            val nx = (inst.optDouble("x", 0.5) + 0.09).coerceIn(0.06, 0.94)
            copy.put("x", nx)
            copy.put("x1", (inst.optDouble("x1", inst.optDouble("x", 0.5)) + 0.09).coerceIn(0.06, 0.94))
            copy.put("locked", false)
            cast.put(copy)
            activeInstIdx = cast.length() - 1
        }
        showToast("Duplicated actor in shot")
    }

    fun dragActorEndTo(normX: Float, normY: Float) {
        val inst = curInst() ?: return
        if (inst.optBoolean("locked", false)) return
        val ex = normX.coerceIn(-0.15f, 1.15f).toDouble()
        val ey = normY.coerceIn(0.40f, 0.98f).toDouble()
        inst.put("x1", ex)
        inst.put("y1", ey)
        inst.put("autoWalk", true)
        showGizmos = true
        isDraggingWalkArrow = true
        revision++
    }

    fun walkInDirection(dir: String) {
        val inst = curInst() ?: return
        mutateProject {
            val sx = inst.optDouble("x", 0.5)
            val sy = inst.optDouble("y", 0.83)
            when (dir) {
                "left" -> {
                    val nx1 = (sx - 0.30).coerceIn(0.06, 0.94)
                    inst.put("x1", nx1); inst.put("y1", sy); inst.put("facing", -1)
                    inst.put("view", "three_quarter"); inst.put("walk_mode", "auto")
                    inst.put("autoWalk", true); inst.remove("scale1")
                    showGizmos = true
                }
                "right" -> {
                    val nx1 = (sx + 0.30).coerceIn(0.06, 0.94)
                    inst.put("x1", nx1); inst.put("y1", sy); inst.put("facing", 1)
                    inst.put("view", "three_quarter"); inst.put("walk_mode", "auto")
                    inst.put("autoWalk", true); inst.remove("scale1")
                    showGizmos = true
                }
                "toward" -> {
                    inst.put("x1", sx); inst.put("y1", (sy + 0.08).coerceAtMost(0.95))
                    inst.put("view", "front"); inst.put("walk_mode", "toward")
                    inst.put("scale1", 1.45); inst.put("autoWalk", true)
                    showGizmos = true
                }
                "away" -> {
                    inst.put("x1", sx); inst.put("y1", (sy - 0.08).coerceAtLeast(0.56))
                    inst.put("view", "back"); inst.put("walk_mode", "away")
                    inst.put("scale1", 0.72); inst.put("autoWalk", true)
                    showGizmos = true
                }
                else -> { // stop
                    inst.put("x1", sx); inst.put("y1", sy)
                    inst.put("walk_mode", "auto"); inst.put("autoWalk", false)
                    inst.remove("scale1")
                }
            }
        }
        if (dir != "stop") {
            val curMot = inst.optString("motion")
            if (curMot.isBlank() || curMot in setOf("stand_gentle", "idle", "sit_tense", "sit_creep")) {
                applyPrebuiltAction("walk")
            }
        }
        showToast(if (dir == "stop") "Walk stopped" else "Walking $dir (drag END arrow on stage!)")
    }

    fun finishDragCommit() {
        snapGuideX = null
        snapGuideY = null
        renderer.invalidatePrevFrame()
        pushHistorySnapshot()
        syncJsonFromScope()
        scheduleAutosave()
        renderSingleThumbnail(activeShotIdx)
    }

    // Apply Library Presets
    fun applyBgmPreset(presetId: String) {
        val lib = librariesData.optJSONObject("BGM_PRESET_LIBRARY")?.optJSONObject(presetId) ?: return
        mutateProject { p ->
            val snd = p.optJSONObject("sounds") ?: JSONObject().also { p.put("sounds", it) }
            val bgm = snd.optJSONObject("bgm") ?: JSONObject().also { snd.put("bgm", it) }
            bgm.put(presetId, ProjectEngine.cloneJson(lib))
            curShot()?.put("bgm", presetId)
        }
        showToast("Applied BGM: $presetId")
    }

    fun applyAmbPreset(presetId: String) {
        val lib = librariesData.optJSONObject("AMBIENCE_PRESET_LIBRARY")?.optJSONObject(presetId) ?: return
        mutateProject { p ->
            val snd = p.optJSONObject("sounds") ?: JSONObject().also { p.put("sounds", it) }
            val amb = snd.optJSONObject("ambience") ?: JSONObject().also { snd.put("ambience", it) }
            amb.put(presetId, ProjectEngine.cloneJson(lib))
            curShot()?.put("ambience", presetId)
        }
        showToast("Applied Ambience: $presetId")
    }

    fun triggerSfxPreset(presetId: String) {
        val lib = librariesData.optJSONObject("DAILY_SFX_LIBRARY")?.optJSONObject(presetId)
            ?: proj.optJSONObject("sounds")?.optJSONObject("sfx")?.optJSONObject(presetId)
            ?: return
        audio.playSfx(lib)
        showToast("SFX: $presetId")
    }

    fun addSfxCueToShot(presetId: String) {
        val lib = librariesData.optJSONObject("DAILY_SFX_LIBRARY")?.optJSONObject(presetId) ?: return
        mutateProject { p ->
            val snd = p.optJSONObject("sounds") ?: JSONObject().also { p.put("sounds", it) }
            val sfx = snd.optJSONObject("sfx") ?: JSONObject().also { snd.put("sfx", it) }
            sfx.put(presetId, ProjectEngine.cloneJson(lib))
            val s = curShot() ?: return@mutateProject
            val cues = s.optJSONArray("sfx_cues") ?: JSONArray().also { s.put("sfx_cues", it) }
            val localT = ((ProjectEngine.getShotAtTime(p, playTime)?.localT ?: 0.2f) * 10).toInt() / 10.0
            cues.put(JSONObject().put("at", localT).put("id", presetId))
        }
        audio.playSfx(lib)
        showToast("Added SFX cue: $presetId")
    }

    fun applyExpressionPreset(presetId: String) {
        val lib = librariesData.optJSONObject("EXPRESSION_PRESET_LIBRARY")?.optJSONObject(presetId) ?: return
        val inst = curInst() ?: return
        mutateProject { p ->
            val exprs = p.optJSONObject("expressions") ?: JSONObject().also { p.put("expressions", it) }
            exprs.put(presetId, ProjectEngine.cloneJson(lib))
            inst.put("expression", presetId)
        }
        showToast("Expression: $presetId")
    }

    // Projects Library & Vault
    fun saveCurrentProject(name: String) {
        val clean = name.trim().ifBlank { "Untitled Project" }
        proj.optJSONObject("meta")?.put("title", clean)
        val item = SavedProjectItem(
            id = "p_${System.currentTimeMillis()}",
            name = clean,
            shotsCount = proj.optJSONArray("shots")?.length() ?: 0,
            savedAt = System.currentTimeMillis(),
            json = proj.toString()
        )
        savedProjects = listOf(item) + savedProjects
        ProjectEngine.saveLibrary(ctx, savedProjects)
        showToast("Saved \"$clean\"")
    }

    fun loadSavedProject(item: SavedProjectItem) {
        pushHistorySnapshot()
        proj = JSONObject(item.json)
        activeShotIdx = 0; activeInstIdx = 0; activeLayerIdx = 0; playTime = 0f
        renderer.invalidateBgCache(); revision++; syncJsonFromScope(); refreshExportSlug(); relinkProjectAudio(); refreshAllThumbnails()
        activeModal = StudioModal.NONE
        showToast("Loaded \"${item.name}\"")
    }

    fun deleteSavedProject(id: String) {
        savedProjects = savedProjects.filterNot { it.id == id }
        ProjectEngine.saveLibrary(ctx, savedProjects)
    }

    fun saveActorToVault() {
        val inst = curInst() ?: run { showToast("Select an actor first"); return }
        val aid = inst.optString("actor")
        val rig = proj.optJSONObject("actors")?.optJSONObject(aid) ?: return
        val item = VaultItem("va_${System.currentTimeMillis()}", rig.optString("name", aid), "actors", rig.toString(), System.currentTimeMillis())
        vaultItems = listOf(item) + vaultItems
        ProjectEngine.saveVault(ctx, vaultItems)
        showToast("Saved actor to Vault")
    }

    fun saveSceneToVault() {
        val s = curShot() ?: return
        val sid = s.optString("scene")
        val sc = proj.optJSONObject("scenes")?.optJSONObject(sid) ?: return
        val item = VaultItem("vs_${System.currentTimeMillis()}", sid, "scenes", sc.toString(), System.currentTimeMillis())
        vaultItems = listOf(item) + vaultItems
        ProjectEngine.saveVault(ctx, vaultItems)
        showToast("Saved scene to Vault")
    }

    fun loadVaultItem(item: VaultItem) {
        mutateProject(invalidateBg = item.kind == "scenes") { p ->
            val key = item.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { item.id }
            if (item.kind == "actors") {
                val actors = p.optJSONObject("actors") ?: JSONObject().also { p.put("actors", it) }
                actors.put(key, JSONObject(item.json))
                val s = curShot() ?: return@mutateProject
                val cast = s.optJSONArray("cast") ?: JSONArray().also { s.put("cast", it) }
                cast.put(JSONObject().apply {
                    put("actor", key); put("x", 0.5); put("x1", 0.5); put("y", 0.83); put("y1", 0.83)
                    put("facing", 1); put("view", "three_quarter"); put("motion", "idle"); put("expression", "neutral")
                })
                activeInstIdx = cast.length() - 1
            } else {
                val scenes = p.optJSONObject("scenes") ?: JSONObject().also { p.put("scenes", it) }
                scenes.put(key, JSONObject(item.json))
                curShot()?.put("scene", key)
            }
        }
        activeModal = StudioModal.NONE
        showToast("Loaded ${item.name}")
    }

    fun deleteVaultItem(id: String) {
        vaultItems = vaultItems.filterNot { it.id == id }
        ProjectEngine.saveVault(ctx, vaultItems)
    }

    // Script -> Shots
    fun runScriptToShots(script: String, sceneId: String, grade: String, replaceAll: Boolean) {
        if (script.isBlank()) { showToast("Paste a script first"); return }
        mutateProject(invalidateBg = true) { p ->
            val updated = ProjectEngine.generateShotsFromScript(p, script, sceneId, grade, replaceAll)
            proj = updated
            if (replaceAll) { activeShotIdx = 0; playTime = 0f }
        }
        refreshAllThumbnails()
        activeModal = StudioModal.NONE
        showToast("Generated shots from script!")
    }

    // Import files via SAF
    fun importJsonUri(uri: Uri) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    Result.success(text)
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            loaded.onSuccess { raw ->
                if (raw.isNullOrBlank()) {
                    showToast("Selected JSON file is empty")
                    return@onSuccess
                }
                setJsonInput(raw, showNotice = true)
                applyJsonText(autoFix = true, appendMode = false)
            }.onFailure { t ->
                showToast("Failed to load JSON: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    fun importVoiceoverUri(uri: Uri) {
        val copied = audio.copyAndLoadVoiceover(uri, exportFileName)
        if (copied != null) {
            val (file, dur) = copied
            voFileName = file.name
            mutateProject { p ->
                val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
                meta.put("voiceover_path", file.absolutePath)
            }
            refreshWaveformPeaks()
            showToast("Saved & loaded voiceover (${String.format(Locale.US, "%.1f", dur)}s)")
        } else {
            showToast("Unable to decode audio file")
        }
    }

    fun clearVoiceover() {
        audio.clearVoiceover()
        voFileName = null
        mutateProject { p -> p.optJSONObject("meta")?.remove("voiceover_path") }
        refreshWaveformPeaks()
        showToast("Voiceover cleared")
    }

    fun importBgImageUri(uri: Uri) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            val key = "bg_${System.currentTimeMillis()}"
            mutateProject(invalidateBg = true) { p ->
                val assets = p.optJSONObject("assets") ?: JSONObject().also { p.put("assets", it) }
                assets.put(key, dataUrl)
                curScene()?.put("bgImage", key)
            }
            showToast("Custom background loaded")
        } catch (e: Exception) {
            showToast("Image load failed")
        }
    }

    fun toggleMicRecord() {
        val s = curShot() ?: return
        val sid = s.optString("id", "shot_$activeShotIdx")
        if (isRecordingMic) {
            audio.stopMicRecording()
            isRecordingMic = false
            recordingShotId = null
            audio.invalidateVoiceFxCache(sid)
            val micPath = audio.shotMicFiles[sid]?.absolutePath
            if (!micPath.isNullOrBlank()) {
                mutateProject(recordHistory = false) { _ -> s.put("audio_path", micPath) }
            } else {
                revision++
            }
            refreshWaveformPeaks()
            showToast("Saved shot voiceover!")
        } else {
            if (audio.startMicRecording(sid)) {
                isRecordingMic = true
                recordingShotId = sid
                showToast("Recording mic...")
            } else {
                showToast("Grant Microphone permission first")
            }
        }
    }

    // Exports
    fun refreshExportSlug() {
        val title = proj.optJSONObject("meta")?.optString("title") ?: "kathamotion_video"
        exportFileName = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "kathamotion_video" }
    }

    fun startNativeMp4Export() {
        if (isExporting) return
        pausePlayback()
        isExporting = true
        cancelExportFlag = false
        exportPct = 0
        exportStatus = if (exportIncludeAudio) "Mixing BGM, SFX & TTS audio..." else "Initializing native H.264 encoder..."
        val snap = ProjectEngine.cloneJson(proj)
        viewModelScope.launch {
            val res = NativeVideoExporter.exportMp4(
                context = ctx,
                proj = snap,
                renderer = renderer,
                audioSynth = if (exportIncludeAudio) audio else null,
                resHeight = exportRes,
                fps = exportFps,
                bitrateBps = exportBitrateMbps * 1_000_000,
                fileNameSlug = exportFileName,
                includeAudio = exportIncludeAudio,
                burnCaptions = exportBurnCaptions,
                onProgress = { pct, msg -> exportPct = pct; exportStatus = msg },
                isCancelled = { cancelExportFlag }
            )
            isExporting = false
            res.onSuccess { out ->
                lastExportedShareFile = out.shareFile
                exportStatus = "Done! ${out.savedPath} (${out.note})"
                showToast("Exported ${out.savedPath}")
            }.onFailure { err ->
                exportStatus = if (cancelExportFlag) "Export cancelled." else "Export error: ${err.message}"
                showToast(exportStatus)
            }
        }
    }

    fun shareLastExport() {
        val f = lastExportedShareFile
        if (f == null || !f.exists()) {
            showToast("Render an MP4 first to share it")
            return
        }
        if (!NativeVideoExporter.shareFile(ctx, f, "video/mp4")) {
            showToast("Unable to open Android share sheet")
        }
    }

    fun applyShorts916Preset() {
        mutateProject { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            meta.put("aspect", "9:16")
        }
        exportRes = 1080
        exportFps = 30
        exportBitrateMbps = 12
        renderer.invalidateBgCache()
        refreshAllThumbnails()
        showToast("Preset: 9:16 Shorts (1080×1920 @ 30fps)")
    }

    fun cancelExport() { cancelExportFlag = true }

    fun exportSrt() {
        try {
            val srt = ProjectEngine.exportSrt(proj)
            val path = NativeVideoExporter.saveTextToDownloads(ctx, "$exportFileName.srt", srt, "application/x-subrip")
            showToast("Saved $path")
        } catch (e: Exception) {
            showToast("SRT export failed")
        }
    }

    fun exportJsonFile() {
        val slug = exportFileName
        val snap = try {
            proj.toString()
        } catch (t: Throwable) {
            showToast("JSON export failed: ${t.javaClass.simpleName}")
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    val pretty = try {
                        if (snap.length <= 450_000) JSONObject(snap).toString(2) else snap
                    } catch (_: Throwable) {
                        snap
                    }
                    val path = NativeVideoExporter.saveTextToDownloads(ctx, "$slug.json", pretty, "application/json")
                    Result.success(path)
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            res.onSuccess { path ->
                showToast("Saved $path")
            }.onFailure { t ->
                showToast("JSON export failed: ${t.javaClass.simpleName}")
            }
        }
    }

    fun exportStoryboardPng() {
        viewModelScope.launch {
            val res = NativeVideoExporter.exportStoryboardPng(ctx, ProjectEngine.cloneJson(proj), renderer, exportFileName)
            res.onSuccess { showToast("Saved $it") }.onFailure { showToast("Storyboard export failed") }
        }
    }

    // Thumbnails (background-rendered on thumbRenderer with Mutex + stale bitmap pruning)
    fun refreshAllThumbnails() {
        val snap = ProjectEngine.cloneJson(proj)
        val shots = snap.optJSONArray("shots") ?: return
        val count = shots.length()
        val activeIds = (0 until count).map { i ->
            shots.optJSONObject(i)?.optString("id", "shot_$i").orEmpty()
        }.toSet()
        val stale = shotThumbnails.keys.filter { it !in activeIds }
        stale.forEach { k ->
            shotThumbnails.remove(k)?.let { old -> try { if (!old.isRecycled) old.recycle() } catch (_: Throwable) {} }
        }
        thumbJob?.cancel()
        thumbJob = viewModelScope.launch {
            thumbRenderer.customFontsDir = customFontsDir
            for (i in 0 until count) {
                if (!isActive) break
                val sh = shots.optJSONObject(i) ?: continue
                val sid = sh.optString("id", "shot_$i")
                val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.5f)
                val st = ProjectEngine.getShotStartTime(snap, i) + min(dur * 0.35f, 0.60f)
                val bmp = withContext(Dispatchers.Default) {
                    thumbMutex.withLock {
                        try {
                            val b = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
                            val c = Canvas(b)
                            thumbRenderer.renderFrame(
                                c, 160, 90, snap, st, false, i, -1,
                                false, false, false, false, true, true
                            )
                            b
                        } catch (_: Throwable) { null }
                    }
                }
                if (bmp != null && isActive) {
                    val prev = shotThumbnails.put(sid, bmp)
                    if (prev != null && prev != bmp) {
                        try { if (!prev.isRecycled) prev.recycle() } catch (_: Throwable) {}
                    }
                }
            }
        }
    }

    private fun renderSingleThumbnail(shotIdx: Int) {
        val snap = ProjectEngine.cloneJson(proj)
        val shots = snap.optJSONArray("shots") ?: return
        if (shotIdx !in 0 until shots.length()) return
        val sh = shots.optJSONObject(shotIdx) ?: return
        val sid = sh.optString("id", "shot_$shotIdx")
        val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.5f)
        val st = ProjectEngine.getShotStartTime(snap, shotIdx) + min(dur * 0.35f, 0.60f)
        viewModelScope.launch {
            thumbRenderer.customFontsDir = customFontsDir
            val bmp = withContext(Dispatchers.Default) {
                thumbMutex.withLock {
                    try {
                        val b = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
                        val c = Canvas(b)
                        thumbRenderer.renderFrame(
                            c, 160, 90, snap, st, false, shotIdx, -1,
                            false, false, false, false, true, true
                        )
                        b
                    } catch (_: Throwable) { null }
                }
            }
            if (bmp != null) {
                val prev = shotThumbnails.put(sid, bmp)
                if (prev != null && prev != bmp) {
                    try { if (!prev.isRecycled) prev.recycle() } catch (_: Throwable) {}
                }
            }
        }
    }

    fun fullTtsScript(): String {
        val shots = proj.optJSONArray("shots") ?: return ""
        return (0 until shots.length()).joinToString("\n\n") { i ->
            val s = shots.getJSONObject(i)
            "[Shot ${i + 1} | ${s.optString("speaker", "Narrator")}]\n${s.optString("tts_text").ifBlank { s.optString("caption") }}"
        }
    }

    // =========================================================================
    // MISSING FEATURES PORTED FROM WEB ENGINE (v2.2.0)
    // =========================================================================
    fun selectActorAtPoint(normX: Float, normY: Float, canvasW: Float = 1000f, canvasH: Float = 562f): Boolean {
        val hit = renderer.findActorAtPoint(proj, activeShotIdx, normX, normY, playTime, canvasW, canvasH)
        if (hit >= 0) {
            if (hit != activeInstIdx) activeInstIdx = hit
            canvasSelectionMode = "actor"
            return true
        }
        canvasSelectionMode = "bg"
        return false
    }

    fun panCameraBy(dxPx: Float, dyPx: Float) {
        val cam = curShot()?.optJSONObject("camera") ?: return
        val x0 = cam.optDouble("x0", 0.0) + dxPx
        val y0 = cam.optDouble("y0", 0.0) + dyPx
        cam.put("x0", x0.coerceIn(-480.0, 480.0))
        cam.put("x1", x0.coerceIn(-480.0, 480.0))
        cam.put("y0", y0.coerceIn(-300.0, 300.0))
        cam.put("y1", y0.coerceIn(-300.0, 300.0))
        revision++
    }

    fun zoomCameraBy(factor: Float) {
        if (!factor.isFinite() || factor <= 0f) return
        val cam = curShot()?.optJSONObject("camera") ?: return
        val nextZ = (cam.optDouble("zoom0", 1.0) * factor.toDouble()).coerceIn(0.6, 2.6)
        cam.put("zoom0", nextZ)
        cam.put("zoom1", nextZ)
        revision++
    }

    fun inspectStageBy(zoomFactor: Float, dxPx: Float, dyPx: Float) {
        if (!zoomFactor.isFinite() || zoomFactor <= 0f) return
        val nextScale = (stageViewScale * zoomFactor).coerceIn(1f, 3.5f)
        stageViewScale = nextScale
        if (nextScale <= 1.01f) {
            stageViewPanX = 0f
            stageViewPanY = 0f
        } else {
            val maxPan = 420f * (nextScale - 1f)
            stageViewPanX = (stageViewPanX + dxPx).coerceIn(-maxPan, maxPan)
            stageViewPanY = (stageViewPanY + dyPx).coerceIn(-maxPan, maxPan)
        }
    }

    fun resetStageInspect() {
        stageViewScale = 1f
        stageViewPanX = 0f
        stageViewPanY = 0f
    }

    fun resetCamera() {
        mutateProject {
            val s = curShot() ?: return@mutateProject
            val cam = s.optJSONObject("camera") ?: JSONObject().also { s.put("camera", it) }
            cam.put("zoom0", 1.0); cam.put("zoom1", 1.0)
            cam.put("x0", 0.0); cam.put("x1", 0.0); cam.put("y0", 0.0); cam.put("y1", 0.0)
            cam.put("tilt", 0.0); cam.put("shake", 0.0); cam.put("cam_feel", "steady")
        }
        showToast("Camera reset")
    }

    fun setCamStart() {
        mutateProject {
            val cam = curShot()?.optJSONObject("camera") ?: return@mutateProject
            cam.put("zoom0", cam.optDouble("zoom0", 1.0))
            cam.put("x0", cam.optDouble("x0", 0.0))
            cam.put("y0", cam.optDouble("y0", 0.0))
        }
        showToast("Saved Camera Start keyframe")
    }

    fun setCamEnd() {
        mutateProject {
            val cam = curShot()?.optJSONObject("camera") ?: return@mutateProject
            cam.put("zoom1", cam.optDouble("zoom0", 1.0))
            cam.put("x1", cam.optDouble("x0", 0.0))
            cam.put("y1", cam.optDouble("y0", 0.0))
        }
        showToast("Copied current framing to Camera End")
    }

    fun beatImpactJolt() {
        mutateProject {
            val cam = curShot()?.optJSONObject("camera") ?: return@mutateProject
            cam.put("cam_feel", "impact_shake")
            cam.put("shake", 9)
            cam.put("zoom1", (cam.optDouble("zoom0", 1.0) + 0.14).coerceAtMost(2.6))
        }
        showToast("Applied Beat Impact Jolt!")
    }

    fun applyQuickCamMove(moveKey: String) {
        mutateProject {
            val s = curShot() ?: return@mutateProject
            val cam = s.optJSONObject("camera") ?: JSONObject().also { s.put("camera", it) }
            val cast = s.optJSONArray("cast") ?: JSONArray()
            when (moveKey) {
                "slow_push" -> { cam.put("zoom0", 1.0); cam.put("zoom1", 1.15); cam.put("x0", 0.0); cam.put("x1", 0.0); cam.put("y0", 0.0); cam.put("y1", -10.0); cam.put("zoom_ease", "ease_in_out"); cam.put("cam_feel", "slow_push") }
                "pull_back" -> { cam.put("zoom0", 1.28); cam.put("zoom1", 0.98); cam.put("x0", 0.0); cam.put("x1", 0.0); cam.put("y0", -12.0); cam.put("y1", 0.0); cam.put("zoom_ease", "ease_in_out"); cam.put("cam_feel", "steady") }
                "pan_lr" -> { cam.put("zoom0", 1.14); cam.put("zoom1", 1.14); cam.put("x0", -85.0); cam.put("x1", 85.0); cam.put("y0", 0.0); cam.put("y1", 0.0); cam.put("zoom_ease", "ease_in_out"); cam.put("cam_feel", "steady") }
                "crash_zoom" -> { cam.put("zoom0", 1.0); cam.put("zoom1", 1.52); cam.put("zoom_ease", "whip_in"); cam.put("cam_feel", "impact_shake"); cam.put("shake", 5) }
                "crane_up" -> { cam.put("zoom0", 1.10); cam.put("zoom1", 0.94); cam.put("y0", 28.0); cam.put("y1", -52.0); cam.put("zoom_ease", "ease_in_out"); cam.put("cam_feel", "steady") }
                "focus_rack" -> {
                    cam.put("shot_type", "close_up"); cam.put("zoom_ease", "ease_in_out")
                    if (cast.length() >= 2) {
                        cam.put("focus", cast.optJSONObject(0)?.optString("actor").orEmpty())
                        cam.put("focus_end", cast.optJSONObject(1)?.optString("actor").orEmpty())
                        cam.put("zoom0", 1.0); cam.put("zoom1", 1.05)
                    } else {
                        cam.put("zoom0", 1.0); cam.put("zoom1", 1.12)
                    }
                }
            }
        }
        showToast("Camera move: ${moveKey.replace('_', ' ')}")
    }

    fun smartReframe() {
        mutateProject(invalidateBg = true) { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            val toVert = meta.optString("aspect") != "9:16"
            meta.put("aspect", if (toVert) "9:16" else "16:9")
            val factor = if (toVert) 0.62 else 1.55
            val shots = p.optJSONArray("shots") ?: return@mutateProject
            for (i in 0 until shots.length()) {
                val cast = shots.optJSONObject(i)?.optJSONArray("cast") ?: continue
                for (j in 0 until cast.length()) {
                    val c = cast.optJSONObject(j) ?: continue
                    if (c.has("x")) c.put("x", (0.5 + (c.optDouble("x", 0.5) - 0.5) * factor).coerceIn(0.14, 0.86))
                    if (c.has("x1")) c.put("x1", (0.5 + (c.optDouble("x1", 0.5) - 0.5) * factor).coerceIn(0.14, 0.86))
                }
            }
        }
        refreshAllThumbnails()
        showToast("Smart Reframed & auto-centered actors!")
    }

    fun autoDirectStory() {
        mutateProject(invalidateBg = true) { p ->
            val shots = p.optJSONArray("shots") ?: return@mutateProject
            var prevCam = ""
            var prevScene = ""
            for (i in 0 until shots.length()) {
                val s = shots.optJSONObject(i) ?: continue
                val cam = s.optJSONObject("camera") ?: JSONObject().also { s.put("camera", it) }
                val cast = s.optJSONArray("cast") ?: JSONArray()
                val scLower = s.optString("scene").lowercase()
                val nextType = when {
                    i == 0 -> "wide"
                    Regex("highway|road|car|drive").containsMatchIn(scLower) -> { s.put("frame_overlay", "car_windshield"); "pov" }
                    cast.length() >= 2 -> listOf("ots", "two_shot", "medium", "close_up").firstOrNull { it != prevCam } ?: "ots"
                    else -> listOf("close_up", "medium", "low_angle", "wide").firstOrNull { it != prevCam } ?: "close_up"
                }
                cam.put("shot_type", nextType)
                cam.put("zoom0", 1.0)
                cam.put("zoom1", if (nextType == "close_up") 1.09 else 1.06)
                cam.put("cam_feel", if (nextType == "low_angle" || nextType == "dutch") "handheld" else "slow_push")
                if (s.optString("frame_overlay").isBlank() && s.optString("fg_preset").isBlank() && (nextType == "wide" || nextType == "medium")) {
                    if (Regex("room|bedroom|house|cafe|office").containsMatchIn(scLower)) s.put("fg_preset", "curtain_frame")
                    else if (Regex("forest|park|highway|street|garden").containsMatchIn(scLower)) s.put("fg_preset", "tree_branches")
                }
                s.put("transition_in", if (i == 0) "fade_black" else if (s.optString("scene") != prevScene) "dissolve" else "cut")
                val txt = s.optString("tts_text").trim()
                if (txt.isNotEmpty()) {
                    val wc = txt.split(Regex("\\s+")).size
                    s.put("duration", max(2.2, ((wc / 2.6) * 10).toInt() / 10.0))
                }
                prevCam = nextType
                prevScene = s.optString("scene")
            }
        }
        refreshAllThumbnails()
        markLastHistoryLabel("Auto-Direct")
        showToast("Auto-Directed all shots!", showUndo = true)
    }

    /**
     * 1-tap dark folk-horror cinema auto-editor:
     * Applies 7-act color/vignette arc, alternating horror camera framing,
     * creeping slow_push zooms, silence-before-scare audio drops, hard whip_zoom + shock_cutin
     * reveals with horror stings, and mid-shot tension beats—all inside one undoable pass.
     */
    fun autoHorrorEdit() {
        val shots = proj.optJSONArray("shots")
        if (shots == null || shots.length() == 0) {
            showToast("Add at least 1 shot first")
            return
        }
        val n = shots.length()
        val scareRegex = Regex(
            "डर|भूत|खून|चीख|अचानक|साया|चिल्ला|आत्मा|चुड़ैल|राक्षस|मौत|लाश|खतरा|भयानक|डराव|पीछे|दरवाज़|दरवाज|शैतान|कंकाल|आवाज़|" +
                "ghost|blood|scream|sudden|shadow|behind|kill|dead|death|monster|demon|horror|terrified|shock|" +
                "chudail|bhoot|dar\\b|khoon|aatma|shaitan|cheekh|saaya|laash|khatra|rakshasa|nightmare|attack|reveal|3\\s*am|3:00|midnight"
        )
        val outdoorRegex = Regex("forest|jungle|highway|road|car|drive|street|well|village|courtyard|rain|night|roof|balcony|mountain|cliff|station|park|beach")
        val rainRegex = Regex("rain|monsoon|storm|highway|wet")
        val indoorRegex = Regex("room|bedroom|house|haveli|hospital|office|bpo|corridor|hall|cafe|kitchen|living")

        val scareSet = mutableSetOf<Int>()
        for (i in 1 until n) {
            val sh = shots.optJSONObject(i) ?: continue
            val text = (sh.optString("tts_text") + " " + sh.optString("caption")).lowercase(Locale.US)
            if (scareRegex.containsMatchIn(text) && (i - 1) !in scareSet) {
                scareSet.add(i)
            }
        }
        // Always include at least one climax scare on multi-shot stories
        if (scareSet.isEmpty() && n >= 3) {
            scareSet.add((n - 2).coerceAtLeast(1))
        }
        val silenceSet = mutableSetOf<Int>()
        scareSet.sorted().forEach { sIdx ->
            val pre = sIdx - 1
            if (pre > 0 && pre !in scareSet) silenceSet.add(pre)
        }

        var scareCount = 0
        var silenceCount = 0

        mutateProject(invalidateBg = true) { p ->
            // Global horror look & subtitle polish
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            meta.put("render_style", "motion_comic_cinema")
            meta.put("stepped_mode", "on_2s")
            val sub = meta.optJSONObject("subtitle") ?: JSONObject().also { meta.put("subtitle", it) }
            sub.put("theme", "cinema")
            if (sub.optString("pos").isBlank()) sub.put("pos", "bottom")
            sub.put("stroke", 1.6)
            sub.put("karaoke", true)
            sub.put("activeColor", "#DC2626")

            // Ensure verified horror audio & expression presets exist in project dictionaries
            val sounds = p.optJSONObject("sounds") ?: JSONObject().also { p.put("sounds", it) }
            fun ensureFromLib(libName: String, target: JSONObject, ids: List<String>) {
                val src = librariesData.optJSONObject(libName) ?: return
                ids.forEach { id ->
                    if (!target.has(id)) src.optJSONObject(id)?.let { target.put(id, ProjectEngine.cloneJson(it)) }
                }
            }
            val bgmDict = sounds.optJSONObject("bgm") ?: JSONObject().also { sounds.put("bgm", it) }
            val ambDict = sounds.optJSONObject("ambience") ?: JSONObject().also { sounds.put("ambience", it) }
            val sfxDict = sounds.optJSONObject("sfx") ?: JSONObject().also { sounds.put("sfx", it) }
            val exprDict = p.optJSONObject("expressions") ?: JSONObject().also { p.put("expressions", it) }
            ensureFromLib("BGM_PRESET_LIBRARY", bgmDict, listOf("dark_horror_drone", "dread_piano", "santoor_mystery", "lullaby_box", "cinema_suspense_pulse"))
            ensureFromLib("AMBIENCE_PRESET_LIBRARY", ambDict, listOf("night_forest", "quiet_room", "heavy_rain", "storm_howl"))
            ensureFromLib("DAILY_SFX_LIBRARY", sfxDict, listOf("sub_boom", "horror_sting", "violin_screech", "heartbeat_fast", "door_creak", "shiver_breath", "gasp", "cinematic_hit"))
            ensureFromLib("EXPRESSION_PRESET_LIBRARY", exprDict, listOf("fear", "surprised", "eerie", "suspicious"))

            // Ground human proportions & cinema ink style without touching custom hair/outfits
            val actors = p.optJSONObject("actors")
            actors?.keys()?.forEach { aid ->
                val rig = actors.optJSONObject(aid) ?: return@forEach
                rig.put("render_style", "motion_comic_cinema")
                val sp = rig.optString("species", "human").ifBlank { "human" }
                if (sp == "human") rig.put("proportions", "realistic_7.5")
            }

            var prevCam = ""
            var scareOrd = 0
            val dreadBgmCycle = listOf("dark_horror_drone", "santoor_mystery", "lullaby_box", "cinema_suspense_pulse")

            for (i in 0 until n) {
                val sh = shots.optJSONObject(i) ?: continue
                val cam = sh.optJSONObject("camera") ?: JSONObject().also { sh.put("camera", it) }
                val cast = sh.optJSONArray("cast") ?: JSONArray()
                val scLower = sh.optString("scene").lowercase(Locale.US)
                val isOutdoor = outdoorRegex.containsMatchIn(scLower)
                val isRain = rainRegex.containsMatchIn(scLower)
                val isIndoor = indoorRegex.containsMatchIn(scLower)
                val isScare = i in scareSet
                val isSilence = i in silenceSet
                val isFinal = (i == n - 1 && n >= 2 && !isScare)
                val isOpening = (i == 0)
                val isArrival = (i == 1 && n >= 5 && !isScare && !isSilence)

                // Always keep crisp film texture + letterbox
                val fxArr = JSONArray().apply {
                    put("letterbox")
                    put("fog")
                    put("film_grain")
                    if (isRain) { put("rain"); put("wet_reflections") }
                    if (isScare && isOutdoor) put("lightning")
                }
                sh.put("fx", fxArr)
                sh.put("fx_density", if (isScare) 1.25 else 0.95)
                sh.put("wind", if (isOutdoor) (if (isScare) 4.2 else 2.2) else 0.8)

                // Ambience matched to location
                val ambId = when {
                    isRain -> "heavy_rain"
                    isOutdoor -> if (isScare) "storm_howl" else "night_forest"
                    else -> "quiet_room"
                }
                sh.put("ambience", ambId)

                // Camera angle selection — never repeat consecutive shot_type
                val nextType = when {
                    isOpening -> "establishing"
                    isScare -> listOf("extreme_close_up", "close_up").firstOrNull { it != prevCam } ?: "close_up"
                    isSilence -> listOf("foreground_peek", "mirror_frame", "dutch", "medium").firstOrNull { it != prevCam } ?: "dutch"
                    isFinal -> listOf("wide", "high_angle", "mirror_frame").firstOrNull { it != prevCam } ?: "wide"
                    Regex("car|drive|highway|road").containsMatchIn(scLower) && i % 2 == 1 -> {
                        if (sh.optString("frame_overlay").isBlank()) sh.put("frame_overlay", "car_windshield")
                        listOf("pov", "medium", "close_up").firstOrNull { it != prevCam } ?: "pov"
                    }
                    cast.length() >= 2 -> listOf("two_shot", "ots", "low_angle", "medium", "dutch", "foreground_peek").firstOrNull { it != prevCam } ?: "ots"
                    else -> listOf("medium", "low_angle", "dutch", "high_angle", "close_up", "wide").firstOrNull { it != prevCam } ?: "medium"
                }
                cam.put("shot_type", nextType)

                // Depth framing preset for wide/medium dread shots
                if (sh.optString("frame_overlay").isBlank() && sh.optString("fg_preset").isBlank() && (nextType == "wide" || nextType == "medium" || nextType == "establishing")) {
                    if (isIndoor) sh.put("fg_preset", "curtain_frame")
                    else if (isOutdoor) sh.put("fg_preset", "tree_branches")
                }

                // Clear previous beat/light FX before applying role-specific horror beat
                val sfxCues = JSONArray()
                when {
                    isScare -> {
                        scareCount++
                        scareOrd++
                        sh.put("transition_in", if (scareOrd % 2 == 1) "flash_white" else "cut")
                        sh.put("grade", "midnight_thriller")
                        sh.put("vignette", 0.78)
                        sh.put("bloom", 0.24)
                        sh.put("rim_side", "both")
                        sh.put("rim_color", "#DC2626")
                        sh.put("beat_fx", "shock_cutin")
                        sh.put("light_event", if (isOutdoor) "lightning_flash" else "flicker_cut")
                        cam.put("zoom0", 1.0)
                        cam.put("zoom1", 1.28)
                        cam.put("zoom_ease", "whip_in")
                        cam.put("cam_feel", "whip_zoom")
                        cam.put("shake_mode", "whip_zoom")
                        cam.put("shake", 14)
                        sh.put("bgm", "dark_horror_drone")
                        sh.put("bgm_volume", 0.95)
                        sfxCues.put(JSONObject().put("at", 0.0).put("id", "sub_boom"))
                        sfxCues.put(JSONObject().put("at", 0.08).put("id", if (scareOrd % 2 == 1) "horror_sting" else "violin_screech"))
                        if (sh.optString("tts_text").isBlank()) {
                            sfxCues.put(JSONObject().put("at", 0.25).put("id", "gasp"))
                            if (sh.optDouble("duration", 0.0) < 2.0) sh.put("duration", 2.2)
                        }
                        sh.put("sfx_cues", sfxCues)
                    }
                    isSilence -> {
                        silenceCount++
                        sh.put("transition_in", "cut")
                        sh.put("grade", "midnight_thriller")
                        sh.put("vignette", 0.76)
                        sh.put("bloom", 0.14)
                        sh.put("rim_side", if (i % 2 == 0) "left" else "right")
                        sh.put("rim_color", "#7DD3FC")
                        sh.put("beat_fx", "tension_pulse")
                        sh.put("light_event", "flicker_cut")
                        cam.put("zoom0", 1.04)
                        cam.put("zoom1", 1.14)
                        cam.put("zoom_ease", "ease_in_out")
                        cam.put("cam_feel", "heartbeat_zoom")
                        cam.put("shake_mode", "heartbeat_zoom")
                        cam.put("shake", 3)
                        sh.put("bgm", "silence")
                        sh.put("bgm_volume", 0.0)
                        sfxCues.put(JSONObject().put("at", 0.1).put("id", "heartbeat_fast"))
                        sfxCues.put(JSONObject().put("at", 0.55).put("id", if (isIndoor) "door_creak" else "shiver_breath"))
                        sh.put("sfx_cues", sfxCues)
                    }
                    isFinal -> {
                        sh.put("transition_in", "dissolve")
                        sh.put("grade", "midnight_thriller")
                        sh.put("vignette", 0.80)
                        sh.put("bloom", 0.16)
                        sh.put("rim_side", "both")
                        sh.put("rim_color", "#7DD3FC")
                        sh.put("beat_fx", "")
                        sh.put("light_event", "cold_mist_burst")
                        cam.put("zoom0", 1.12)
                        cam.put("zoom1", 1.0)
                        cam.put("zoom_ease", "ease_in_out")
                        cam.put("cam_feel", "slow_push")
                        cam.put("shake_mode", "slow_push")
                        cam.put("shake", 0)
                        sh.put("bgm", "dread_piano")
                        sh.put("bgm_volume", 0.65)
                        sfxCues.put(JSONObject().put("at", 0.15).put("id", "shiver_breath"))
                        sh.put("sfx_cues", sfxCues)
                    }
                    isArrival -> {
                        sh.put("transition_in", "dissolve")
                        sh.put("grade", "warm_amber_intimate")
                        sh.put("vignette", 0.54)
                        sh.put("bloom", 0.22)
                        sh.put("rim_side", "right")
                        sh.put("rim_color", "#F59E0B")
                        sh.put("beat_fx", "")
                        sh.put("light_event", "")
                        cam.put("zoom0", 1.0)
                        cam.put("zoom1", 1.09)
                        cam.put("zoom_ease", "ease_in_out")
                        cam.put("cam_feel", "slow_push")
                        cam.put("shake_mode", "slow_push")
                        cam.put("shake", 0)
                        sh.put("bgm", "santoor_mystery")
                        sh.put("bgm_volume", 0.72)
                    }
                    else -> {
                        sh.put("transition_in", if (isOpening) "fade_black" else "cut")
                        sh.put("grade", "midnight_thriller")
                        sh.put("vignette", 0.72)
                        sh.put("bloom", 0.18)
                        sh.put("rim_side", if (i % 2 == 0) "left" else "right")
                        sh.put("rim_color", "#7DD3FC")
                        sh.put("beat_fx", if (nextType == "dutch") "tension_pulse" else "")
                        sh.put("light_event", if (isOpening && isOutdoor) "cold_mist_burst" else "")
                        val feel = if (nextType == "dutch" || nextType == "low_angle") "handheld" else "slow_push"
                        cam.put("zoom0", 1.0)
                        cam.put("zoom1", if (nextType == "close_up") 1.18 else 1.13)
                        cam.put("zoom_ease", if (feel == "handheld") "linear" else "ease_in_out")
                        cam.put("cam_feel", feel)
                        cam.put("shake_mode", feel)
                        cam.put("shake", if (feel == "handheld") 2 else 0)
                        sh.put("bgm", dreadBgmCycle[i % dreadBgmCycle.size])
                        sh.put("bgm_volume", 0.74)
                        if (isOpening) {
                            sfxCues.put(JSONObject().put("at", 0.1).put("id", "cinematic_hit"))
                            sh.put("sfx_cues", sfxCues)
                        }
                    }
                }

                // Cast reactions & mid-shot acting beats so shots >3.5s stay alive
                val dur = sh.optDouble("duration", 3.5)
                for (ci in 0 until cast.length()) {
                    val inst = cast.optJSONObject(ci) ?: continue
                    val aid = inst.optString("actor")
                    val rig = actors?.optJSONObject(aid)
                    val isSpirit = rig?.optString("species") in setOf("ghost", "demon", "zombie", "skeleton")
                    if (isScare) {
                        if (isSpirit) {
                            inst.put("expression", "eerie")
                            inst.put("look_at", "camera")
                        } else {
                            inst.put("expression", if (ci % 2 == 0) "fear" else "surprised")
                            inst.put("vfx", if (ci % 2 == 0) "shock" else "sweat_drop")
                            inst.put("look_at", "camera")
                        }
                    } else if (isSilence && !isSpirit) {
                        inst.put("expression", "suspicious")
                        inst.put("vfx", "sweat_drop")
                    }
                    val existingBeats = inst.optJSONArray("beats")
                    if (dur > 3.5 && (existingBeats == null || existingBeats.length() == 0)) {
                        val beatExpr = when {
                            isSpirit -> "eerie"
                            isScare || isSilence -> "fear"
                            else -> "suspicious"
                        }
                        val beatAt = (((dur * 0.52) * 10).toInt() / 10.0).coerceIn(0.6, (dur - 0.5).coerceAtLeast(0.6))
                        inst.put("beats", JSONArray().put(
                            JSONObject()
                                .put("at", beatAt)
                                .put("expression", beatExpr)
                                .put("look_at", "camera")
                        ))
                    }
                }
                prevCam = nextType
            }
        }
        refreshAllThumbnails()
        markLastHistoryLabel("Horror Edit")
        showToast("Horror Edit: $n shots ($scareCount scares, $silenceCount silence drops)", showUndo = true)
    }

    fun applyCinemaLook(lookKey: String, scope: String) {
        val look = librariesData.optJSONObject("CINEMA_LOOK_PRESETS")?.optJSONObject(lookKey) ?: return
        mutateProject(invalidateBg = true) { p ->
            val targets = when (scope) {
                "all" -> { val a = p.optJSONArray("shots") ?: JSONArray(); (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
                "scene" -> {
                    val scId = curShot()?.optString("scene")
                    val a = p.optJSONArray("shots") ?: JSONArray()
                    (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("scene") == scId }
                }
                else -> listOfNotNull(curShot())
            }
            targets.forEach { sh ->
                look.keys().forEach { k -> sh.put(k, look.get(k)) }
            }
        }
        refreshAllThumbnails()
        showToast("Applied Look: $lookKey ($scope)")
    }

    fun applyWeatherPreset(weatherKey: String) {
        val wp = librariesData.optJSONObject("WEATHER_PRESETS")?.optJSONObject(weatherKey) ?: return
        mutateProject {
            val s = curShot() ?: return@mutateProject
            wp.keys().forEach { k -> s.put(k, wp.get(k)) }
        }
        showToast("Weather: $weatherKey")
    }

    fun loadRoomTemplate(roomKey: String) {
        val tpl = librariesData.optJSONObject("ROOM_TEMPLATES")?.optJSONObject(roomKey) ?: return
        mutateProject(invalidateBg = true) { p ->
            val scenes = p.optJSONObject("scenes") ?: JSONObject().also { p.put("scenes", it) }
            val scId = curShot()?.optString("scene")?.ifBlank { roomKey } ?: roomKey
            scenes.put(scId, ProjectEngine.cloneJson(tpl))
            curShot()?.put("scene", scId)
        }
        refreshAllThumbnails()
        showToast("Loaded room: ${roomKey.replace('_', ' ')}")
    }

    fun insertQuickProp(propKey: String) {
        val prop = librariesData.optJSONObject("QUICK_PROPS")?.opt(propKey) ?: return
        mutateProject(invalidateBg = true) {
            val sc = curScene() ?: return@mutateProject
            val bg = sc.optJSONArray("bg") ?: JSONArray().also { sc.put("bg", it) }
            val fg = sc.optJSONArray("fg") ?: JSONArray().also { sc.put("fg", it) }
            fun route(item: JSONObject) {
                if (item.optDouble("z", -1.0) >= 1.0) fg.put(item) else bg.put(item)
            }
            if (prop is JSONArray) {
                for (i in 0 until prop.length()) prop.optJSONObject(i)?.let { route(ProjectEngine.cloneJson(it)) }
            } else if (prop is JSONObject) {
                route(ProjectEngine.cloneJson(prop))
            }
        }
        showToast("Added prop: ${propKey.replace('_', ' ')}")
    }

    fun addNewScene(name: String = "new_scene") {
        val key = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "scene_${System.currentTimeMillis()}" }
        mutateProject(invalidateBg = true) { p ->
            val scenes = p.optJSONObject("scenes") ?: JSONObject().also { p.put("scenes", it) }
            val sc = JSONObject().apply {
                put("floorY", 860)
                put("floorGrad", JSONArray(listOf("#1E293B", "#0F172A")))
                put("bg", JSONArray())
                put("fg", JSONArray())
            }
            scenes.put(key, sc)
            curShot()?.put("scene", key)
        }
        showToast("Created scene \"$key\"")
    }

    fun deleteSceneLayer(idx: Int) {
        mutateProject(invalidateBg = true) {
            val sc = curScene() ?: return@mutateProject
            val bg = sc.optJSONArray("bg") ?: return@mutateProject
            if (idx !in 0 until bg.length()) return@mutateProject
            val next = JSONArray()
            for (i in 0 until bg.length()) if (i != idx) next.put(bg.get(i))
            sc.put("bg", next)
        }
        showToast("Deleted layer")
    }

    fun clearBgImage() {
        mutateProject(invalidateBg = true) { curScene()?.remove("bgImage") }
        showToast("Cleared background image")
    }

    // WALKING & 72 PREBUILT ACTIONS + CHORE PROPS
    fun applyPrebuiltAction(actionKey: String) {
        val preset = librariesData.optJSONObject("PREBUILT_ANIMATIONS")?.optJSONObject(actionKey) ?: return
        val inst = curInst() ?: return
        mutateProject { p ->
            val motions = p.optJSONObject("motions") ?: JSONObject().also { p.put("motions", it) }
            motions.put(actionKey, ProjectEngine.cloneJson(preset))
            inst.put("motion", actionKey)
            preset.optString("hand_pose").takeIf { it.isNotBlank() }?.let { inst.put("hand_pose", it) }
            if (preset.has("posture")) inst.put("posture", preset.optString("posture"))
            else if (inst.optString("posture") == "sit") inst.put("posture", "stand")
            if (preset.has("walk_mode")) inst.put("walk_mode", preset.optString("walk_mode"))
            else if (inst.optString("walk_mode") == "inplace") inst.put("walk_mode", "auto")
            if (preset.optBoolean("talking", false)) inst.put("talking", true)
            // If user picked walk/run/jog/sneak/march, make sure autoWalk is enabled & give slight motion if static
            if (actionKey in setOf("walk", "run", "jog", "sneak_tiptoe", "march_stride", "limp_walk")) {
                inst.put("autoWalk", true)
                val x0 = inst.optDouble("x", 0.35)
                val x1 = inst.optDouble("x1", x0)
                if (kotlin.math.abs(x1 - x0) < 0.02 && inst.optString("walk_mode") != "toward" && inst.optString("walk_mode") != "away") {
                    val dir = if (inst.optInt("facing", 1) >= 0) 1.0 else -1.0
                    inst.put("x1", (x0 + dir * 0.32).coerceIn(0.08, 0.92))
                }
            }
            // Auto-attach matching chore hand prop (use high-detail smartphone hand prop for phone actions)
            val isPhoneAction = actionKey in setOf("check_phone", "phone_call_ear", "take_selfie", "talking_phone", "scrolling_phone")
            if (isPhoneAction) {
                inst.put("hand_prop_override", "smartphone")
            }
            val rig = p.optJSONObject("actors")?.optJSONObject(inst.optString("actor"))
            if (rig != null) {
                val atts = rig.optJSONArray("attachments") ?: JSONArray()
                val kept = JSONArray()
                for (i in 0 until atts.length()) {
                    val a = atts.optJSONObject(i) ?: continue
                    if (!a.optBoolean("_choreProp", false)) kept.put(a)
                }
                if (!isPhoneAction) {
                    val cProps = librariesData.optJSONObject("CHORE_PROPS")?.optJSONArray(actionKey)
                    if (cProps != null) {
                        for (i in 0 until cProps.length()) {
                            cProps.optJSONObject(i)?.let { kept.put(ProjectEngine.cloneJson(it)) }
                        }
                    }
                }
                rig.put("attachments", kept)
            }
        }
        recordRecentAnim("pb:$actionKey")
        showToast("Action: ${actionKey.replace('_', ' ')}")
    }

    fun clearChoreHandProp() {
        val inst = curInst() ?: return
        mutateProject { p ->
            inst.remove("hand_prop_override")
            val rig = p.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) ?: return@mutateProject
            val atts = rig.optJSONArray("attachments") ?: return@mutateProject
            val kept = JSONArray()
            for (i in 0 until atts.length()) {
                val a = atts.optJSONObject(i) ?: continue
                if (!a.optBoolean("_choreProp", false)) kept.put(a)
            }
            rig.put("attachments", kept)
        }
        showToast("Cleared hand prop")
    }

    fun resetHandPropTransform(forActor: Boolean = false) {
        val inst = curInst() ?: return
        mutateProject { p ->
            val target = if (forActor) p.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) else inst
            target?.apply {
                remove("hand_prop_scale")
                remove("hand_prop_rot")
                remove("hand_prop_x")
                remove("hand_prop_y")
                remove("hand_prop_hand")
                remove("hand_prop_upright")
            }
        }
        showToast("Reset hand prop size & rotation")
    }

    fun applyPosePreset(poseKey: String) {
        val preset = librariesData.optJSONObject("POSE_PRESETS")?.optJSONObject(poseKey) ?: return
        val inst = curInst() ?: return
        mutateProject { p ->
            val motObj = preset.optJSONObject("motion") ?: preset
            val motions = p.optJSONObject("motions") ?: JSONObject().also { p.put("motions", it) }
            motions.put(poseKey, ProjectEngine.cloneJson(motObj))
            inst.put("motion", poseKey)
            preset.optString("view").takeIf { it.isNotBlank() }?.let { inst.put("view", it) }
            preset.optString("posture").takeIf { it.isNotBlank() }?.let { inst.put("posture", it) }
            val hp = preset.optString("hand_pose").ifBlank { preset.optString("hand") }
            if (hp.isNotBlank()) inst.put("hand_pose", hp)
            if (preset.has("walk_mode")) inst.put("walk_mode", preset.optString("walk_mode"))
            if (preset.has("autoWalk")) inst.put("autoWalk", preset.optBoolean("autoWalk", true))
        }
        recordRecentAnim("pp:$poseKey")
        showToast("Pose: ${poseKey.replace('_', ' ')}")
    }

    // PER-CHARACTER SEQUENTIAL ANIMATION QUEUE (backed by inst["beats"])
    private fun roundTwo(v: Double): Double = kotlin.math.round(v * 20.0) / 20.0

    fun recomputeBeatTimeline(beats: JSONArray) {
        var cursor = 0.0
        for (i in 0 until beats.length()) {
            val b = beats.optJSONObject(i) ?: continue
            val hold = b.optDouble("hold", 1.6).coerceIn(0.3, 25.0)
            b.put("hold", roundTwo(hold))
            b.put("at", roundTwo(cursor))
            cursor += hold
        }
    }

    fun animQueueTotalSec(inst: JSONObject?): Float {
        val beats = inst?.optJSONArray("beats") ?: return 0f
        if (beats.length() == 0) return 0f
        var sum = 0f
        for (i in 0 until beats.length()) {
            val b = beats.optJSONObject(i) ?: continue
            sum += b.optDouble("hold", 1.6).toFloat().coerceIn(0.3f, 25f)
        }
        return sum
    }

    fun applyStudioAnimation(item: JSONObject) {
        val id = item.optString("id")
        val label = item.optString("name", id)
        val motObj = item.optJSONObject("motion") ?: return
        val inst = curInst() ?: return
        mutateProject { p ->
            val motions = p.optJSONObject("motions") ?: JSONObject().also { p.put("motions", it) }
            motions.put(id, ProjectEngine.cloneJson(motObj))
            inst.put("motion", id)
            motObj.optString("hand_pose").takeIf { it.isNotBlank() }?.let { inst.put("hand_pose", it) }
            if (motObj.has("posture")) inst.put("posture", motObj.optString("posture"))
            if (motObj.has("special_pose")) inst.put("special_pose", motObj.optString("special_pose"))
            else inst.remove("special_pose")
            if (motObj.has("walk_mode")) inst.put("walk_mode", motObj.optString("walk_mode"))
            if (motObj.has("view")) inst.put("view", motObj.optString("view"))
            if (motObj.has("talking")) inst.put("talking", motObj.optBoolean("talking", false))
            if (motObj.has("vfx")) inst.put("vfx", motObj.optString("vfx"))
            if (motObj.has("tears")) inst.put("tears", motObj.optBoolean("tears", false))
            if (motObj.has("sweat")) inst.put("sweat", motObj.optBoolean("sweat", false))
            if (motObj.optBoolean("flip_facing", false)) {
                inst.put("facing", if (inst.optInt("facing", 1) >= 0) -1 else 1)
            }
            motObj.optString("hand_prop").takeIf { it.isNotBlank() }?.let { inst.put("hand_prop_override", it) }
            if (motObj.optString("walk_mode") == "auto" || id.startsWith("walk") || id == "run_fast") {
                inst.put("autoWalk", true)
                val x0 = inst.optDouble("x", 0.35)
                val x1 = inst.optDouble("x1", x0)
                if (kotlin.math.abs(x1 - x0) < 0.02 && motObj.optString("walk_mode") != "inplace") {
                    val dir = if (inst.optInt("facing", 1) >= 0) 1.0 else -1.0
                    inst.put("x1", (x0 + dir * 0.32).coerceIn(0.08, 0.92))
                }
            }
        }
        recordRecentAnim("sa:$id")
        showToast("Applied: $label")
    }

    fun enqueueStudioAnimation(
        item: JSONObject,
        ease: String = animDefaultEase
    ) {
        val id = item.optString("id")
        val label = item.optString("name", id)
        val defaultHold = item.optDouble("duration", animDefaultHoldSec.toDouble()).toFloat().coerceIn(0.3f, 20.0f)
        val motObj = item.optJSONObject("motion") ?: return
        val inst = curInst() ?: return
        var qIndex = 1
        var totalDur = 0f
        mutateProject { p ->
            val motions = p.optJSONObject("motions") ?: JSONObject().also { p.put("motions", it) }
            motions.put(id, ProjectEngine.cloneJson(motObj))
            val beats = inst.optJSONArray("beats") ?: JSONArray().also { inst.put("beats", it) }
            val step = JSONObject().apply {
                put("motion", id)
                put("label", label)
                put("category", item.optString("category"))
                put("icon", item.optString("icon", "🎬"))
                put("hold", roundTwo(defaultHold.toDouble()))
                put("dur", roundTwo(min(0.45, defaultHold * 0.25).coerceAtLeast(0.10)))
                put("ease", ease)
                put("expression", motObj.optString("expression").ifBlank { inst.optString("expression", "neutral") })
                motObj.optString("hand_pose").takeIf { it.isNotBlank() }?.let { put("hand_pose", it) }
                motObj.optString("posture").takeIf { it.isNotBlank() }?.let { put("posture", it) }
                if (motObj.has("special_pose")) put("special_pose", motObj.optString("special_pose"))
                motObj.optString("walk_mode").takeIf { it.isNotBlank() }?.let { put("walk_mode", it) }
                motObj.optString("view").takeIf { it.isNotBlank() }?.let { put("view", it) }
                if (motObj.has("talking")) put("talking", motObj.optBoolean("talking", false))
                motObj.optString("vfx").takeIf { it.isNotBlank() }?.let { put("vfx", it) }
                motObj.optString("color_tint").takeIf { it.isNotBlank() }?.let { put("color_tint", it) }
                motObj.optString("hand_prop").takeIf { it.isNotBlank() }?.let { put("hand_prop", it) }
                if (motObj.optBoolean("tears", false)) put("tears", true)
                if (motObj.optBoolean("sweat", false)) put("sweat", true)
                if (motObj.optBoolean("flip_facing", false)) put("flip_facing", true)
            }
            beats.put(step)
            recomputeBeatTimeline(beats)
            qIndex = beats.length()
            if (qIndex == 1) inst.put("motion", id)
            if (motObj.optString("walk_mode") == "auto") {
                inst.put("autoWalk", true)
                val x0 = inst.optDouble("x", 0.35)
                val x1 = inst.optDouble("x1", x0)
                if (kotlin.math.abs(x1 - x0) < 0.02) {
                    val dir = if (inst.optInt("facing", 1) >= 0) 1.0 else -1.0
                    inst.put("x1", (x0 + dir * 0.32).coerceIn(0.08, 0.92))
                }
            }
            totalDur = animQueueTotalSec(inst)
        }
        recordRecentAnim("sa:$id")
        val shotDur = curShot()?.optDouble("duration", 4.0)?.toFloat() ?: 4f
        val hint = if (totalDur > shotDur + 0.1f) " (tap Fit: ${String.format(Locale.US, "%.1fs", totalDur)})" else ""
        showToast("Queued #$qIndex: $label (${defaultHold.toInt()}s)$hint")
    }

    fun enqueuePrebuiltAnimation(
        actionKey: String,
        holdSec: Float = animDefaultHoldSec,
        ease: String = animDefaultEase
    ) {
        val preset = librariesData.optJSONObject("PREBUILT_ANIMATIONS")?.optJSONObject(actionKey) ?: return
        val inst = curInst() ?: return
        var qIndex = 1
        var totalDur = 0f
        mutateProject { p ->
            val motions = p.optJSONObject("motions") ?: JSONObject().also { p.put("motions", it) }
            motions.put(actionKey, ProjectEngine.cloneJson(preset))
            val beats = inst.optJSONArray("beats") ?: JSONArray().also { inst.put("beats", it) }
            // Normalize legacy beats without hold so sequential timing is always clean
            for (i in 0 until beats.length()) {
                val eb = beats.optJSONObject(i) ?: continue
                if (!eb.has("hold")) {
                    val nextAt = beats.optJSONObject(i + 1)?.optDouble("at", -1.0) ?: -1.0
                    val curAt = eb.optDouble("at", 0.0)
                    val inferred = if (nextAt > curAt) (nextAt - curAt) else animDefaultHoldSec.toDouble()
                    eb.put("hold", roundTwo(inferred.coerceIn(0.4, 8.0)))
                }
            }
            val step = JSONObject().apply {
                put("motion", actionKey)
                put("expression", inst.optString("expression", "neutral"))
                put("hold", roundTwo(holdSec.toDouble().coerceIn(0.3, 12.0)))
                put("dur", roundTwo(min(0.45, holdSec * 0.35)))
                put("ease", ease)
                put("label", actionKey.replace('_', ' '))
                preset.optString("hand_pose").takeIf { it.isNotBlank() }?.let { put("hand_pose", it) }
                preset.optString("posture").takeIf { it.isNotBlank() }?.let { put("posture", it) }
                preset.optString("walk_mode").takeIf { it.isNotBlank() }?.let { put("walk_mode", it) }
                if (preset.optBoolean("talking", false)) put("talking", true)
            }
            beats.put(step)
            recomputeBeatTimeline(beats)
            qIndex = beats.length()
            if (qIndex == 1) {
                inst.put("motion", actionKey)
            }
            if (actionKey in setOf("walk", "run", "jog", "sneak_tiptoe", "march_stride", "limp_walk")) {
                inst.put("autoWalk", true)
                val x0 = inst.optDouble("x", 0.35)
                val x1 = inst.optDouble("x1", x0)
                if (kotlin.math.abs(x1 - x0) < 0.02 && inst.optString("walk_mode") != "toward" && inst.optString("walk_mode") != "away") {
                    val dir = if (inst.optInt("facing", 1) >= 0) 1.0 else -1.0
                    inst.put("x1", (x0 + dir * 0.32).coerceIn(0.08, 0.92))
                }
            }
            totalDur = animQueueTotalSec(inst)
        }
        recordRecentAnim("pb:$actionKey")
        val shotDur = curShot()?.optDouble("duration", 4.0)?.toFloat() ?: 4f
        val hint = if (totalDur > shotDur + 0.1f) " (tap Fit Shot: ${String.format(Locale.US, "%.1fs", totalDur)})" else ""
        showToast("Queued #$qIndex: ${actionKey.replace('_', ' ')}$hint")
    }

    fun enqueuePosePreset(
        poseKey: String,
        holdSec: Float = animDefaultHoldSec,
        ease: String = animDefaultEase
    ) {
        val preset = librariesData.optJSONObject("POSE_PRESETS")?.optJSONObject(poseKey) ?: return
        val inst = curInst() ?: return
        var qIndex = 1
        mutateProject { p ->
            val motObj = preset.optJSONObject("motion") ?: preset
            val motions = p.optJSONObject("motions") ?: JSONObject().also { p.put("motions", it) }
            motions.put(poseKey, ProjectEngine.cloneJson(motObj))
            val beats = inst.optJSONArray("beats") ?: JSONArray().also { inst.put("beats", it) }
            val step = JSONObject().apply {
                put("motion", poseKey)
                put("expression", inst.optString("expression", "neutral"))
                put("hold", roundTwo(holdSec.toDouble().coerceIn(0.3, 25.0)))
                put("dur", roundTwo(min(0.45, holdSec * 0.35)))
                put("ease", ease)
                put("label", "Pose: ${poseKey.replace('_', ' ')}")
                preset.optString("view").takeIf { it.isNotBlank() }?.let { put("view", it) }
                preset.optString("posture").takeIf { it.isNotBlank() }?.let { put("posture", it) }
                val hp = preset.optString("hand_pose").ifBlank { preset.optString("hand") }
                if (hp.isNotBlank()) put("hand_pose", hp)
                preset.optString("walk_mode").takeIf { it.isNotBlank() }?.let { put("walk_mode", it) }
            }
            beats.put(step)
            recomputeBeatTimeline(beats)
            qIndex = beats.length()
            if (qIndex == 1) inst.put("motion", poseKey)
        }
        recordRecentAnim("pp:$poseKey")
        showToast("Queued #$qIndex Pose: ${poseKey.replace('_', ' ')}")
    }

    fun moveAnimBeat(fromIdx: Int, toIdx: Int) {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats") ?: return
        if (fromIdx !in 0 until beats.length() || toIdx !in 0 until beats.length() || fromIdx == toIdx) return
        mutateProject { _ ->
            val items = MutableList(beats.length()) { beats.getJSONObject(it) }
            val moved = items.removeAt(fromIdx)
            items.add(toIdx, moved)
            val next = JSONArray()
            items.forEach { next.put(it) }
            recomputeBeatTimeline(next)
            inst.put("beats", next)
            val firstMot = next.optJSONObject(0)?.optString("motion").orEmpty()
            if (firstMot.isNotBlank()) inst.put("motion", firstMot)
        }
    }

    fun duplicateAnimBeat(idx: Int) {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats") ?: return
        if (idx !in 0 until beats.length()) return
        mutateProject { _ ->
            val items = MutableList(beats.length()) { beats.getJSONObject(it) }
            items.add(idx + 1, ProjectEngine.cloneJson(items[idx]))
            val next = JSONArray()
            items.forEach { next.put(it) }
            recomputeBeatTimeline(next)
            inst.put("beats", next)
        }
        showToast("Duplicated step #${idx + 1}")
    }

    fun removeAnimBeat(idx: Int) {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats") ?: return
        if (idx !in 0 until beats.length()) return
        mutateProject { _ ->
            val next = JSONArray()
            for (i in 0 until beats.length()) if (i != idx) next.put(beats.getJSONObject(i))
            recomputeBeatTimeline(next)
            inst.put("beats", next)
        }
    }

    fun updateAnimBeat(
        idx: Int,
        holdSec: Float? = null,
        blendDur: Float? = null,
        ease: String? = null,
        talking: Boolean? = null,
        view: String? = null
    ) {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats") ?: return
        if (idx !in 0 until beats.length()) return
        mutateProject { _ ->
            val b = beats.getJSONObject(idx)
            holdSec?.let { b.put("hold", roundTwo(it.toDouble().coerceIn(0.3, 25.0))) }
            blendDur?.let { b.put("dur", roundTwo(it.toDouble().coerceIn(0.05, 1.5))) }
            ease?.let { b.put("ease", it) }
            talking?.let { b.put("talking", it) }
            view?.let { if (it.isBlank()) b.remove("view") else b.put("view", it) }
            recomputeBeatTimeline(beats)
        }
    }

    fun clearAnimQueue() {
        val inst = curInst() ?: return
        mutateProject { _ -> inst.put("beats", JSONArray()) }
        loopBeatIdx = -1
        showToast("Cleared animation queue")
    }

    // Favorites & Recents (prefixed keys: sa:<id>, pb:<key>, pp:<key>)
    fun toggleFavoriteAnim(key: String) {
        if (key.isBlank()) return
        val next = favoriteAnims.toMutableSet()
        val added = if (key in next) { next.remove(key); false } else { next.add(key); true }
        favoriteAnims = next
        uxPrefs.edit().putStringSet("fav_anims", next).apply()
        showToast(if (added) "★ Added to favorites" else "Removed from favorites")
    }

    fun recordRecentAnim(key: String) {
        if (key.isBlank()) return
        val next = (listOf(key) + recentAnims.filterNot { it == key }).take(8)
        recentAnims = next
        uxPrefs.edit().putString("recent_anims", next.joinToString(",")).apply()
    }

    fun copyAnimQueue() {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats")
        if (beats == null || beats.length() == 0) {
            showToast("Queue is empty")
            return
        }
        copiedQueueJson = beats.toString()
        showToast("Copied ${beats.length()} queued steps")
    }

    fun pasteAnimQueue() {
        val raw = copiedQueueJson ?: run { showToast("Copy a queue first"); return }
        val inst = curInst() ?: return
        try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return
            mutateProject { _ ->
                val cloned = JSONArray()
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { cloned.put(ProjectEngine.cloneJson(it)) }
                recomputeBeatTimeline(cloned)
                inst.put("beats", cloned)
                val firstMot = cloned.optJSONObject(0)?.optString("motion").orEmpty()
                if (firstMot.isNotBlank()) inst.put("motion", firstMot)
            }
            loopBeatIdx = -1
            showToast("Pasted ${arr.length()} queued steps")
        } catch (_: Exception) {
            showToast("Paste queue failed")
        }
    }

    fun reverseAnimQueue() {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats") ?: return
        if (beats.length() < 2) { showToast("Need 2+ steps to reverse"); return }
        mutateProject { _ ->
            val items = (beats.length() - 1 downTo 0).mapNotNull { beats.optJSONObject(it) }
            val next = JSONArray()
            items.forEach { next.put(it) }
            recomputeBeatTimeline(next)
            inst.put("beats", next)
            val firstMot = next.optJSONObject(0)?.optString("motion").orEmpty()
            if (firstMot.isNotBlank()) inst.put("motion", firstMot)
        }
        loopBeatIdx = -1
        showToast("Reversed queue order")
    }

    fun saveCurrentQueueAsCombo(name: String) {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats")
        if (beats == null || beats.length() == 0) { showToast("Add animations to queue first"); return }
        val clean = name.trim().ifBlank { "Combo ${savedCombos.size + 1}" }
        val total = animQueueTotalSec(inst)
        val combo = SavedAnimCombo(
            id = "cmb_${System.currentTimeMillis()}",
            name = clean,
            stepsJson = beats.toString(),
            count = beats.length(),
            totalSec = total
        )
        val next = (listOf(combo) + savedCombos).take(15)
        savedCombos = next
        persistSavedCombos(next)
        showToast("Saved combo: $clean")
    }

    fun applySavedCombo(combo: SavedAnimCombo) {
        val inst = curInst() ?: return
        try {
            val incoming = JSONArray(combo.stepsJson)
            if (incoming.length() == 0) return
            mutateProject { _ ->
                val target = if (animQueueMode) {
                    (inst.optJSONArray("beats") ?: JSONArray()).also { inst.put("beats", it) }
                } else {
                    JSONArray().also { inst.put("beats", it) }
                }
                for (i in 0 until incoming.length()) {
                    incoming.optJSONObject(i)?.let { target.put(ProjectEngine.cloneJson(it)) }
                }
                recomputeBeatTimeline(target)
                val firstMot = target.optJSONObject(0)?.optString("motion").orEmpty()
                if (firstMot.isNotBlank()) inst.put("motion", firstMot)
            }
            loopBeatIdx = -1
            showToast(if (animQueueMode) "Appended combo: ${combo.name}" else "Applied combo: ${combo.name}")
        } catch (_: Exception) {
            showToast("Failed to apply combo")
        }
    }

    fun deleteSavedCombo(id: String) {
        val next = savedCombos.filterNot { it.id == id }
        savedCombos = next
        persistSavedCombos(next)
    }

    // Apply-to-All Continuity & Match Prev Camera
    fun applyLightingToAllShots() {
        val src = curShot() ?: return
        val keys = listOf("palette", "rim_color", "rim_side", "grade", "vignette", "bloom", "fx", "fx_density", "wind", "light_event", "practical_light")
        mutateProject(invalidateBg = true) { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            for (i in 0 until arr.length()) {
                val dst = arr.optJSONObject(i) ?: continue
                if (dst === src) continue
                keys.forEach { k ->
                    if (src.has(k)) {
                        val v = src.get(k)
                        dst.put(k, if (v is JSONArray) JSONArray(v.toString()) else v)
                    } else {
                        dst.remove(k)
                    }
                }
            }
        }
        refreshAllThumbnails()
        showToast("Applied lighting & grade to all shots")
    }

    fun applyCameraFeelToAllShots() {
        val srcCam = curShot()?.optJSONObject("camera") ?: return
        val keys = listOf("cam_feel", "zoom_ease", "shake", "parallax")
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            for (i in 0 until arr.length()) {
                val dst = arr.optJSONObject(i) ?: continue
                val dstCam = dst.optJSONObject("camera") ?: JSONObject().also { dst.put("camera", it) }
                keys.forEach { k ->
                    if (srcCam.has(k)) dstCam.put(k, srcCam.get(k))
                }
            }
        }
        showToast("Applied camera feel to all shots")
    }

    fun matchPrevShotCamera() {
        if (activeShotIdx <= 0) { showToast("No previous shot to match"); return }
        val prevCam = proj.optJSONArray("shots")?.optJSONObject(activeShotIdx - 1)?.optJSONObject("camera") ?: return
        mutateProject {
            val s = curShot() ?: return@mutateProject
            val cam = s.optJSONObject("camera") ?: JSONObject().also { s.put("camera", it) }
            if (prevCam.has("zoom1")) cam.put("zoom0", prevCam.getDouble("zoom1"))
            if (prevCam.has("x1")) cam.put("x0", prevCam.getDouble("x1"))
            if (prevCam.has("y1")) cam.put("y0", prevCam.getDouble("y1"))
            if (prevCam.has("tilt")) cam.put("tilt", prevCam.getDouble("tilt"))
        }
        showToast("Matched start camera to Shot $activeShotIdx end")
    }

    fun addContinueShot() {
        val src = curShot() ?: return
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            val copy = ProjectEngine.cloneJson(src).apply {
                put("id", "s_cont_${System.currentTimeMillis()}")
                put("transition_in", "cut")
                put("caption", "")
                put("tts_text", "")
                remove("sfx_cues")
                remove("title_card")
                remove("comic_sfx")
            }
            val locoSet = setOf("walk", "run", "jog", "sneak_tiptoe", "march_stride", "limp_walk")
            val cast = copy.optJSONArray("cast")
            if (cast != null) {
                for (i in 0 until cast.length()) {
                    val c = cast.optJSONObject(i) ?: continue
                    val x0 = c.optDouble("x", 0.5)
                    val y0 = c.optDouble("y", 0.83)
                    val ex = c.optDouble("x1", x0)
                    val ey = c.optDouble("y1", y0)
                    c.put("x", ex); c.put("x1", ex)
                    c.put("y", ey); c.put("y1", ey)
                    if (c.has("scale1")) {
                        c.put("scale0", c.optDouble("scale1", 1.0))
                        c.remove("scale1")
                    }
                    c.put("walk_mode", "auto")
                    c.put("autoWalk", false)
                    c.put("beats", JSONArray())
                    val m = c.optString("motion")
                    if (m in locoSet || m.startsWith("walk_")) c.put("motion", "stand_gentle")
                }
            }
            val next = JSONArray()
            for (i in 0 until arr.length()) {
                next.put(arr.get(i))
                if (i == activeShotIdx) next.put(copy)
            }
            p.put("shots", next)
            activeShotIdx++
            loopBeatIdx = -1
            playTime = ProjectEngine.getShotStartTime(p, activeShotIdx) + 0.05f
        }
        refreshAllThumbnails()
        showToast("Continued from previous end positions!")
    }

    fun fitShotDurationToQueue() {
        val shot = curShot() ?: return
        val inst = curInst() ?: return
        val total = animQueueTotalSec(inst)
        if (total < 0.3f) { showToast("Add at least 1 animation to the queue"); return }
        val clamped = total.coerceIn(1.0f, 60.0f)
        mutateProject { _ -> shot.put("duration", roundTwo(clamped.toDouble())) }
        showToast("Shot fit to ${String.format(Locale.US, "%.1fs", clamped)}")
    }

    fun previewAnimQueueFromStart() {
        val start = ProjectEngine.getShotStartTime(proj, activeShotIdx)
        seekTo(start)
        if (!isPlaying) togglePlay()
    }

    fun seekToAnimBeat(idx: Int) {
        val inst = curInst() ?: return
        val b = inst.optJSONArray("beats")?.optJSONObject(idx) ?: return
        val start = ProjectEngine.getShotStartTime(proj, activeShotIdx)
        val at = b.optDouble("at", 0.0).toFloat()
        seekTo(start + at + 0.02f)
    }

    fun setActorHairStyle(actorKey: String, style: String) {
        var clearedCustom = false
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(actorKey) ?: return@mutateProject
            if ((rig.optJSONArray("customHair")?.length() ?: 0) > 0 || (rig.optJSONArray("customBackHair")?.length() ?: 0) > 0) {
                clearedCustom = true
            }
            rig.remove("customHair")
            rig.remove("customBackHair")
            rig.put("hairStyle", style)
        }
        showToast(if (clearedCustom) "Hair: $style (replaced custom vector hair)" else "Hair: $style")
    }

    fun clearActorCustomHair(actorKey: String) {
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(actorKey) ?: return@mutateProject
            rig.remove("customHair")
            rig.remove("customBackHair")
            val cur = rig.optString("hairStyle")
            if (cur.isBlank() || cur == "custom") rig.put("hairStyle", "short_swept")
        }
        showToast("Cleared custom vector hair")
    }

    fun setActorOutfit(actorKey: String, outfit: String, clearShotOverride: Boolean = true) {
        var clearedCustom = false
        var clearedOverride = false
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(actorKey) ?: return@mutateProject
            if ((rig.optJSONArray("customOutfit")?.length() ?: 0) > 0) {
                clearedCustom = true
            }
            rig.remove("customOutfit")
            rig.remove("outfitStyle")
            rig.put("outfit", outfit)
            if (clearShotOverride) {
                val inst = curInst()
                if (inst != null && inst.optString("actor") == actorKey && inst.optString("outfit_override").isNotBlank()) {
                    inst.remove("outfit_override")
                    clearedOverride = true
                }
            }
        }
        val notes = buildList {
            if (clearedCustom) add("replaced custom outfit")
            if (clearedOverride) add("cleared shot override")
        }
        showToast(if (notes.isEmpty()) "Outfit: $outfit" else "Outfit: $outfit (${notes.joinToString(", ")})")
    }

    fun clearActorCustomOutfit(actorKey: String) {
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(actorKey) ?: return@mutateProject
            rig.remove("customOutfit")
            val fallback = rig.optString("outfit").ifBlank { rig.optString("outfitStyle", "shirt") }
            rig.remove("outfitStyle")
            rig.put("outfit", fallback)
        }
        showToast("Cleared custom vector outfit")
    }

    fun applyArchetype(archKey: String) {
        val preset = librariesData.optJSONObject("ARCHETYPES")?.optJSONObject(archKey) ?: return
        val inst = curInst() ?: return
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) ?: return@mutateProject
            if (preset.has("hairStyle")) {
                rig.remove("customHair")
                rig.remove("customBackHair")
            }
            if (preset.has("outfit") || preset.has("outfitStyle")) {
                rig.remove("customOutfit")
                rig.remove("outfitStyle")
                if (inst.optString("outfit_override").isNotBlank()) inst.remove("outfit_override")
            }
            preset.keys().forEach { k ->
                rig.put(k, when (val v = preset.get(k)) {
                    is JSONObject -> ProjectEngine.cloneJson(v)
                    is JSONArray -> JSONArray(v.toString())
                    else -> v
                })
            }
        }
        showToast("Archetype: $archKey")
    }

    fun applyChoreography(mode: String) {
        val inst = curInst() ?: return
        mutateProject {
            when (mode) {
                "walk_in_left" -> { inst.put("x", -0.10); inst.put("x1", 0.36); inst.put("facing", 1); inst.put("autoWalk", true); inst.put("view", "three_quarter"); inst.remove("entrance") }
                "walk_in_right" -> { inst.put("x", 1.10); inst.put("x1", 0.64); inst.put("facing", -1); inst.put("autoWalk", true); inst.put("view", "three_quarter"); inst.remove("entrance") }
                "walk_out_left" -> { inst.put("x1", -0.14); inst.put("facing", -1); inst.put("autoWalk", true); inst.put("view", "three_quarter"); inst.remove("entrance") }
                "walk_out_right" -> { inst.put("x1", 1.14); inst.put("facing", 1); inst.put("autoWalk", true); inst.put("view", "three_quarter"); inst.remove("entrance") }
                "fade_in" -> inst.put("entrance", "fade_in")
                "pop_in" -> inst.put("entrance", "pop_in")
                else -> inst.remove("entrance")
            }
        }
        showToast("Choreo: ${mode.replace('_', ' ')}")
    }

    fun applyPairStaging(mode: String) {
        val cast = curShot()?.optJSONArray("cast") ?: return
        if (cast.length() < 2) { showToast("Need 2+ actors in shot"); return }
        mutateProject {
            val a = cast.getJSONObject(0)
            val b = cast.getJSONObject(1)
            a.put("x", 0.42); a.put("x1", 0.42); a.put("facing", 1); a.put("view", "three_quarter"); a.put("look_at", b.optString("actor"))
            b.put("x", if (mode == "hug" || mode == "whisper_ear") 0.50 else 0.58)
            b.put("x1", b.optDouble("x"))
            b.put("facing", -1); b.put("view", "three_quarter"); b.put("look_at", a.optString("actor"))
            if (mode == "share_umbrella") a.put("hand_prop_override", "umbrella")
            if (mode == "handshake" || mode == "hold_hands") { a.put("hand_pose", "hold_grip"); b.put("hand_pose", "hold_grip") }
            if (mode == "confront_push") { a.put("hand_pose", "open"); a.put("vfx", "anger") }
        }
        showToast("Pair staged: ${mode.replace('_', ' ')}")
    }

    fun applyStyleToAllCast() {
        val inst = curInst() ?: return
        val srcRig = proj.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) ?: return
        mutateProject { p ->
            val actors = p.optJSONObject("actors") ?: return@mutateProject
            actors.keys().forEach { k ->
                val r = actors.optJSONObject(k) ?: return@forEach
                listOf("render_style", "proportions", "eye_style", "nose_style").forEach { prop ->
                    if (srcRig.has(prop)) r.put(prop, srcRig.get(prop))
                }
            }
        }
        showToast("Applied art style to all cast!")
    }

    fun resetMorph() {
        val inst = curInst() ?: return
        mutateProject { p ->
            p.optJSONObject("actors")?.optJSONObject(inst.optString("actor"))?.remove("morph")
        }
        showToast("Reset morph sliders")
    }

    fun addNewActor(name: String) {
        val clean = name.trim().ifBlank { "Hero" }
        val key = clean.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "actor_${System.currentTimeMillis()}" }
        mutateProject { p ->
            val actors = p.optJSONObject("actors") ?: JSONObject().also { p.put("actors", it) }
            val rig = JSONObject().apply {
                put("name", clean); put("build", "athletic"); put("hairStyle", "pompadour"); put("outfit", "shirt")
                put("skin", "#DCA27C"); put("hair", "#1A1412"); put("primary", "#335482"); put("secondary", "#1E2533"); put("accent", "#E2E8F0")
                put("shoeColor", "#14161A"); put("footwear", "boots"); put("render_style", "motion_comic_cinema")
            }
            actors.put(key, rig)
            val s = curShot() ?: return@mutateProject
            val cast = s.optJSONArray("cast") ?: JSONArray().also { s.put("cast", it) }
            cast.put(JSONObject().apply {
                put("actor", key); put("x", 0.5); put("x1", 0.5); put("y", 0.83); put("y1", 0.83)
                put("facing", 1); put("view", "three_quarter"); put("motion", "stand_gentle"); put("expression", "neutral")
                put("autoWalk", true)
            })
            activeInstIdx = cast.length() - 1
        }
        showToast("Created actor \"$clean\"")
    }

    fun spawnCreature(preset: CreaturePreset) {
        mutateProject { p ->
            val actors = p.optJSONObject("actors") ?: JSONObject().also { p.put("actors", it) }
            var key = preset.id
            var n = 2
            while (actors.has(key)) { key = "${preset.id}_$n"; n++ }
            val rig = JSONObject().apply {
                put("name", preset.name)
                put("species", preset.id)
                put("species_family", preset.family)
                put("species_trait", "auto")
                put("creature_size", 1.0)
                put("scale", preset.scale)
                put("primary", preset.primary)
                put("secondary", preset.secondary)
                put("accent", preset.accent)
                put("irisColor", preset.irisColor)
                put("render_style", "motion_comic_cinema")
            }
            actors.put(key, rig)
            val s = curShot() ?: return@mutateProject
            val cast = s.optJSONArray("cast") ?: JSONArray().also { s.put("cast", it) }
            val offsetX = (0.34 + (cast.length() % 4) * 0.16).coerceIn(0.18, 0.84)
            cast.put(JSONObject().apply {
                put("actor", key)
                put("x", offsetX); put("x1", offsetX)
                put("y", 0.84); put("y1", 0.84)
                put("facing", 1); put("view", "three_quarter")
                put("motion", "idle"); put("expression", "neutral")
                put("autoWalk", true)
            })
            activeInstIdx = cast.length() - 1
        }
        showToast("Spawned ${preset.icon} ${preset.name}!")
    }

    fun changeActiveActorSpecies(speciesId: String) {
        val inst = curInst() ?: return
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) ?: return@mutateProject
            if (speciesId == "human") {
                rig.put("species", "human")
                rig.remove("species_family")
                rig.remove("species_trait")
                rig.remove("creature_size")
                rig.put("scale", 1.0)
            } else {
                val preset = CreatureCatalog.find(speciesId) ?: return@mutateProject
                rig.put("species", preset.id)
                rig.put("species_family", preset.family)
                rig.put("species_trait", "auto")
                rig.put("scale", preset.scale)
                rig.put("primary", preset.primary)
                rig.put("secondary", preset.secondary)
                rig.put("accent", preset.accent)
                rig.put("irisColor", preset.irisColor)
            }
        }
        showToast(if (speciesId == "human") "Switched to Human" else "Species: ${CreatureCatalog.find(speciesId)?.name ?: speciesId}")
    }

    // TIMELINE EXTRA ACTIONS
    fun addReactionShot() {
        val src = curShot() ?: return
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            val copy = ProjectEngine.cloneJson(src).apply {
                put("id", "s_react_${System.currentTimeMillis()}")
                put("duration", 1.5); put("transition_in", "cut"); put("tts_text", ""); put("caption", "")
            }
            val cast = copy.optJSONArray("cast") ?: JSONArray()
            var listener = ""
            for (i in 0 until cast.length()) {
                val c = cast.optJSONObject(i) ?: continue
                if (listener.isEmpty() && !c.optBoolean("talking", false)) listener = c.optString("actor")
                c.put("talking", false)
            }
            val cam = copy.optJSONObject("camera") ?: JSONObject().also { copy.put("camera", it) }
            cam.put("shot_type", "close_up"); cam.put("focus", listener); cam.put("zoom0", 1.0); cam.put("zoom1", 1.09); cam.put("cam_feel", "slow_push")
            val next = JSONArray()
            for (i in 0 until arr.length()) { next.put(arr.get(i)); if (i == activeShotIdx) next.put(copy) }
            p.put("shots", next); activeShotIdx++
        }
        refreshAllThumbnails()
        showToast("Added 1.5s silent reaction close-up!")
    }

    fun addReverseShot() {
        val src = curShot() ?: return
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            val copy = ProjectEngine.cloneJson(src).apply {
                put("id", "s_rev_${System.currentTimeMillis()}"); put("transition_in", "cut")
                put("caption", "Reply dialogue..."); put("tts_text", "Reply dialogue...")
            }
            val cast = copy.optJSONArray("cast") ?: JSONArray()
            if (cast.length() >= 2) {
                val cam = copy.optJSONObject("camera") ?: JSONObject().also { copy.put("camera", it) }
                val curFocus = cam.optString("focus").ifBlank { cast.optJSONObject(0)?.optString("actor").orEmpty() }
                var other = cast.optJSONObject(1)?.optString("actor").orEmpty()
                for (i in 0 until cast.length()) {
                    val aid = cast.optJSONObject(i)?.optString("actor").orEmpty()
                    if (aid != curFocus) { other = aid; break }
                }
                if (cam.optString("shot_type") == "wide" || cam.optString("shot_type") == "establishing") cam.put("shot_type", "ots")
                cam.put("focus", other); cam.remove("focus_end")
                for (i in 0 until cast.length()) {
                    val c = cast.optJSONObject(i) ?: continue
                    val isO = c.optString("actor") == other
                    c.put("talking", isO); c.put("look_at", if (isO) curFocus else other)
                }
                copy.put("speaker", p.optJSONObject("actors")?.optJSONObject(other)?.optString("name", other) ?: other)
            }
            val next = JSONArray()
            for (i in 0 until arr.length()) { next.put(arr.get(i)); if (i == activeShotIdx) next.put(copy) }
            p.put("shots", next); activeShotIdx++
        }
        refreshAllThumbnails()
        showToast("Added Reverse OTS Shot!")
    }

    fun duplicateCurrentShot() {
        val src = curShot() ?: return
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            val copy = ProjectEngine.cloneJson(src).apply { put("id", "s_dup_${System.currentTimeMillis()}") }
            val next = JSONArray()
            for (i in 0 until arr.length()) { next.put(arr.get(i)); if (i == activeShotIdx) next.put(copy) }
            p.put("shots", next); activeShotIdx++
        }
        refreshAllThumbnails()
        showToast("Duplicated shot")
    }

    fun applyBgmToAll() {
        val bgm = curShot()?.optString("bgm") ?: return
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.put("bgm", bgm)
        }
        showToast("Applied BGM \"$bgm\" to all shots")
    }

    fun applyVoicePreset(presetKey: String) {
        val vp = librariesData.optJSONObject("VOICE_PRESETS")?.optJSONObject(presetKey) ?: return
        val inst = curInst() ?: return
        mutateProject { p ->
            val rig = p.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) ?: return@mutateProject
            rig.put("voice_preset", presetKey)
            vp.optDouble("pitch", 1.0).let { rig.put("voice_pitch", it) }
            vp.optDouble("rate", 1.0).let { rig.put("voice_rate", it) }
        }
        showToast("Voice: $presetKey")
    }

    fun importWatermarkUri(uri: Uri) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            val dataUrl = "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            val key = "wm_${System.currentTimeMillis()}"
            mutateProject { p ->
                val assets = p.optJSONObject("assets") ?: JSONObject().also { p.put("assets", it) }
                assets.put(key, dataUrl)
                val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
                val wm = meta.optJSONObject("watermark") ?: JSONObject().also { meta.put("watermark", it) }
                wm.put("asset", key); if (!wm.has("pos")) wm.put("pos", "top_right"); if (!wm.has("alpha")) wm.put("alpha", 0.78)
            }
            showToast("Channel watermark loaded!")
        } catch (_: Exception) { showToast("Watermark load failed") }
    }

    fun clearWatermark() {
        mutateProject { p -> p.optJSONObject("meta")?.remove("watermark") }
        showToast("Watermark cleared")
    }

    fun setWatermarkSize(size: Float) {
        mutateProject { p ->
            p.optJSONObject("meta")?.optJSONObject("watermark")
                ?.put("size", size.coerceIn(0.4f, 2.2f).toDouble())
        }
    }

    fun setWatermarkMargin(margin: Float) {
        mutateProject { p ->
            p.optJSONObject("meta")?.optJSONObject("watermark")
                ?.put("margin", margin.coerceIn(0.01f, 0.12f).toDouble())
        }
    }

    fun exportDualAspectMp4() {
        if (isExporting) return
        pausePlayback()
        isExporting = true
        cancelExportFlag = false
        exportPct = 0
        exportStatus = "Preparing 16:9 + 9:16 Dual Export..."
        val base16 = ProjectEngine.cloneJson(proj).apply {
            (optJSONObject("meta") ?: JSONObject().also { put("meta", it) }).put("aspect", "16:9")
        }
        val base9 = ProjectEngine.cloneJson(proj).apply {
            (optJSONObject("meta") ?: JSONObject().also { put("meta", it) }).put("aspect", "9:16")
        }
        viewModelScope.launch {
            val res16 = NativeVideoExporter.exportMp4(
                context = ctx,
                proj = base16,
                renderer = renderer,
                audioSynth = if (exportIncludeAudio) audio else null,
                resHeight = exportRes,
                fps = exportFps,
                bitrateBps = exportBitrateMbps * 1_000_000,
                fileNameSlug = "${exportFileName}_16x9",
                includeAudio = exportIncludeAudio,
                burnCaptions = exportBurnCaptions,
                onProgress = { pct, msg -> exportPct = pct / 2; exportStatus = "16:9 ($pct%): $msg" },
                isCancelled = { cancelExportFlag }
            )
            if (cancelExportFlag) {
                isExporting = false
                exportStatus = "Dual export cancelled."
                showToast(exportStatus)
                return@launch
            }
            res16.onFailure { err ->
                isExporting = false
                exportStatus = "16:9 failed: ${err.message}"
                showToast(exportStatus)
                return@launch
            }
            val out16 = res16.getOrNull()
            val res9 = NativeVideoExporter.exportMp4(
                context = ctx,
                proj = base9,
                renderer = renderer,
                audioSynth = if (exportIncludeAudio) audio else null,
                resHeight = exportRes,
                fps = exportFps,
                bitrateBps = exportBitrateMbps * 1_000_000,
                fileNameSlug = "${exportFileName}_9x16",
                includeAudio = exportIncludeAudio,
                burnCaptions = exportBurnCaptions,
                onProgress = { pct, msg -> exportPct = 50 + pct / 2; exportStatus = "9:16 ($pct%): $msg" },
                isCancelled = { cancelExportFlag }
            )
            isExporting = false
            res9.onSuccess { out9 ->
                lastExportedShareFile = out9.shareFile
                exportPct = 100
                exportStatus = "Dual Export Done! 16:9 (${out16?.savedPath.orEmpty()}) + 9:16 (${out9.savedPath})"
                showToast("Saved BOTH 16:9 & 9:16 MP4s!")
            }.onFailure { err ->
                exportStatus = if (cancelExportFlag) "16:9 saved; 9:16 cancelled." else "16:9 saved, 9:16 failed: ${err.message}"
                showToast(exportStatus)
            }
        }
    }

    fun setExportPreset(res: Int, fps: Int, bitrateMbps: Int, label: String) {
        exportRes = res; exportFps = fps; exportBitrateMbps = bitrateMbps
        showToast("Preset: $label")
    }

    fun exportTtsScriptTxt() {
        try {
            val path = NativeVideoExporter.saveTextToDownloads(ctx, "${exportFileName}_tts_script.txt", fullTtsScript(), "text/plain")
            showToast("Saved $path")
        } catch (_: Exception) { showToast("TXT export failed") }
    }

    fun exportThumbnailPng() {
        viewModelScope.launch {
            val bmp = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val st = ProjectEngine.getShotStartTime(proj, activeShotIdx) + 0.1f
            renderer.renderFrame(c, 1280, 720, proj, st, false, activeShotIdx, -1, false, false, false, true, false, true)
            val f = java.io.File(ctx.cacheDir, "thumb_${System.currentTimeMillis()}.png")
            java.io.FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            bmp.recycle()
            val saved = NativeVideoExporter.saveFileToDownloadsPublic(ctx, f, "${exportFileName}_thumb.png", "image/png")
            f.delete()
            showToast("Saved $saved")
        }
    }

    fun copyFfmpegCmd() {
        val cmd = "ffmpeg -i \"${exportFileName}.mp4\" -i \"voiceover.mp3\" -c:v copy -c:a aac -shortest \"${exportFileName}_final.mp4\""
        copyToClipboard(cmd, "FFmpeg command copied!")
    }

    // =========================================================================
    // v4.0.0-native Pro Animation Studio Actions
    // =========================================================================
    fun bumpRev() {
        revision++
    }

    fun setGlobalBezierCurve(x1: Float, y1: Float, x2: Float, y2: Float) {
        mutateProject(recordHistory = !isSliderEditing) { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            meta.put("ease_bezier", JSONArray().apply {
                put((x1 * 100f).toInt() / 100.0)
                put((y1 * 100f).toInt() / 100.0)
                put((x2 * 100f).toInt() / 100.0)
                put((y2 * 100f).toInt() / 100.0)
            })
        }
    }

    fun setSteppedMode(mode: String) {
        mutateProject { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            meta.put("stepped_mode", mode)
        }
        showToast(when (mode) { "on_2s" -> "Stepped On 2s (12fps anime feel)"; "on_3s" -> "Stepped On 3s (8fps comic feel)"; else -> "Smooth timing enabled" })
    }

    fun toggleFootPin(side: String) {
        val inst = curInst() ?: return
        mutateProject { _ ->
            val po = inst.optJSONObject("pose_override") ?: JSONObject().also { inst.put("pose_override", it) }
            val key = if (side == "L") "pin_footL" else "pin_footR"
            po.put(key, !po.optBoolean(key, false))
        }
    }

    fun updatePoseHandleDrag(handle: String, dxLocal: Float, dyLocal: Float) {
        val inst = curInst() ?: return
        val po = inst.optJSONObject("pose_override") ?: JSONObject().also { inst.put("pose_override", it) }
        if (handle == "footL" && po.optBoolean("pin_footL", false)) return
        if (handle == "footR" && po.optBoolean("pin_footR", false)) return
        mutateProject(recordHistory = false) { _ ->
            com.kathamotion.studio.nativeapp.render.AnimationEnhancers.setPoseHandleOffset(inst, handle, dxLocal, dyLocal)
        }
    }

    fun resetPoseOverrides() {
        val inst = curInst() ?: return
        mutateProject { _ -> inst.remove("pose_override") }
        showToast("IK pose pins reset")
    }

    fun saveCurrentPoseAsCustomAnim() {
        val inst = curInst() ?: return
        val name = "Pose_${(System.currentTimeMillis() % 10000)}"
        val po = inst.optJSONObject("pose_override")?.toString() ?: "{}"
        val step = JSONArray().put(JSONObject().apply {
            put("motion", inst.optString("motion", "idle"))
            put("expression", inst.optString("expression", "neutral"))
            put("hold", 1.5)
            put("ease", "ease_in_out")
            put("label", name)
            put("icon", "🦴")
            put("pose_override", JSONObject(po))
        })
        val combo = SavedAnimCombo("pose_${System.currentTimeMillis()}", name, step.toString(), 1, 1.5f)
        savedCombos = listOf(combo) + savedCombos.take(19)
        uxPrefs.edit().putString("saved_combos", org.json.JSONArray().apply {
            savedCombos.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("name", c.name); put("stepsJson", c.stepsJson); put("count", c.count); put("totalSec", c.totalSec.toDouble())
                })
            }
        }.toString()).apply()
        showToast("Saved \"$name\" to Anim Combos!")
    }

    fun applyInteractionPreset(kind: String) {
        val shot = curShot() ?: return
        val cast = shot.optJSONArray("cast") ?: return
        if (cast.length() < 2) { showToast("Add a 2nd actor to this shot first"); return }
        val a = cast.optJSONObject(0) ?: return
        val b = cast.optJSONObject(1) ?: return
        val midX = 0.50
        mutateProject { _ ->
            when (kind) {
                "hug" -> {
                    a.put("x", midX - 0.045); a.put("x1", midX - 0.045); a.put("facing", 1); a.put("motion", "hugging")
                    b.put("x", midX + 0.045); b.put("x1", midX + 0.045); b.put("facing", -1); b.put("motion", "hugging")
                }
                "handshake" -> {
                    a.put("x", midX - 0.09); a.put("x1", midX - 0.09); a.put("facing", 1); a.put("motion", "shaking_hands")
                    b.put("x", midX + 0.09); b.put("x1", midX + 0.09); b.put("facing", -1); b.put("motion", "shaking_hands")
                }
                "sword_clash" -> {
                    a.put("x", midX - 0.13); a.put("x1", midX - 0.10); a.put("facing", 1); a.put("motion", "attack_with_knife"); a.put("hand_prop_override", "sword")
                    b.put("x", midX + 0.13); b.put("x1", midX + 0.10); b.put("facing", -1); b.put("motion", "blocking_defending"); b.put("hand_prop_override", "sword")
                }
                "give_take" -> {
                    a.put("x", midX - 0.10); a.put("x1", midX - 0.10); a.put("facing", 1); a.put("motion", "giving_object"); a.put("hand_prop_override", "gift_box")
                    b.put("x", midX + 0.10); b.put("x1", midX + 0.10); b.put("facing", -1); b.put("motion", "receiving_object")
                }
            }
        }
        showToast("Applied pair interaction: $kind")
    }

    fun mountActiveActorToPartner() {
        val shot = curShot() ?: return
        val cast = shot.optJSONArray("cast") ?: return
        val inst = curInst() ?: return
        if (cast.length() < 2) { showToast("Spawn a horse/creature or 2nd actor first"); return }
        val partnerIdx = if (activeInstIdx == 0) 1 else 0
        val partnerId = cast.optJSONObject(partnerIdx)?.optString("actor").orEmpty()
        if (partnerId.isBlank()) return
        mutateProject { _ ->
            inst.put("mount_actor", partnerId)
            inst.put("mount_y_offset", 0.085)
            inst.put("posture", "sit")
        }
        showToast("Mounted onto $partnerId")
    }

    fun addPropToShot(preset: com.kathamotion.studio.nativeapp.render.PropPreset) {
        val shot = curShot() ?: return
        mutateProject { _ ->
            val arr = shot.optJSONArray("props") ?: JSONArray().also { shot.put("props", it) }
            val count = arr.length()
            val obj = JSONObject().apply {
                put("kind", preset.id)
                put("label", preset.name)
                put("x", (0.28 + (count * 0.11) % 0.44))
                put("y", if (preset.id == "cloud") 0.24 else if (preset.id == "window") 0.48 else 0.84)
                put("scale", preset.defaultScale)
                put("rotation", 0.0)
                put("z_layer", preset.defaultZ)
                put("color", preset.primary)
                put("color2", preset.secondary)
                put("flipX", false)
            }
            arr.put(obj)
            selectedPropIdx = arr.length() - 1
        }
        showToast("Added ${preset.name} to Shot ${activeShotIdx + 1}")
    }

    fun duplicateSelectedProp() {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("props") ?: return
        if (selectedPropIdx !in 0 until arr.length()) return
        mutateProject { _ ->
            val copy = JSONObject(arr.getJSONObject(selectedPropIdx).toString())
            copy.put("x", (copy.optDouble("x", 0.5) + 0.06).coerceIn(0.08, 0.92))
            arr.put(copy)
            selectedPropIdx = arr.length() - 1
        }
    }

    fun deleteSelectedProp() {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("props") ?: return
        if (selectedPropIdx !in 0 until arr.length()) return
        mutateProject { _ ->
            val next = JSONArray()
            for (i in 0 until arr.length()) if (i != selectedPropIdx) next.put(arr.get(i))
            shot.put("props", next)
            selectedPropIdx = (selectedPropIdx - 1).coerceAtLeast(-1)
        }
    }

    fun moveSelectedProp(nx: Float, ny: Float) {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("props") ?: return
        if (selectedPropIdx !in 0 until arr.length()) return
        val obj = arr.optJSONObject(selectedPropIdx) ?: return
        mutateProject(recordHistory = false) { _ ->
            obj.put("x", nx.coerceIn(0.04f, 0.96f).toDouble())
            obj.put("y", ny.coerceIn(0.10f, 0.98f).toDouble())
        }
    }

    fun importStickerUri(uri: Uri) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            val mime = ctx.contentResolver.getType(uri) ?: "image/png"
            val dataUrl = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            val key = "stk_${System.currentTimeMillis()}"
            val shot = curShot() ?: return
            mutateProject { p ->
                val assets = p.optJSONObject("assets") ?: JSONObject().also { p.put("assets", it) }
                assets.put(key, dataUrl)
                val arr = shot.optJSONArray("props") ?: JSONArray().also { shot.put("props", it) }
                arr.put(JSONObject().apply {
                    put("kind", "sticker"); put("label", "Sticker"); put("asset_key", key)
                    put("x", 0.5); put("y", 0.72); put("scale", 1.0); put("z_layer", "front")
                })
                selectedPropIdx = arr.length() - 1
            }
            showToast("Custom sticker added to stage!")
        } catch (_: Exception) { showToast("Sticker import failed") }
    }

    fun beginFxStroke(nx: Float, ny: Float) {
        val shot = curShot() ?: return
        val dur = max(0.5f, shot.optDouble("duration", 3.0).toFloat())
        val start = ProjectEngine.getShotStartTime(proj, activeShotIdx)
        val pNow = ((playTime - start) / dur).coerceIn(0f, 1f)
        mutateProject(recordHistory = true) { _ ->
            val arr = shot.optJSONArray("fx_strokes") ?: JSONArray().also { shot.put("fx_strokes", it) }
            val stroke = JSONObject().apply {
                put("color", fxBrushColor)
                put("mode", fxBrushMode)
                put("glow", fxBrushGlow)
                put("width", if (fxBrushMode == "smear") 7.0 else 4.2)
                put("t0", max(0f, pNow - 0.12f).toDouble())
                put("t1", min(1f, pNow + 0.35f).toDouble())
                put("pts", JSONArray().put(JSONArray().put(nx.toDouble()).put(ny.toDouble())))
            }
            arr.put(stroke)
        }
    }

    fun appendFxStroke(nx: Float, ny: Float) {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("fx_strokes") ?: return
        if (arr.length() == 0) return
        val pts = arr.optJSONObject(arr.length() - 1)?.optJSONArray("pts") ?: return
        pts.put(JSONArray().put(nx.toDouble()).put(ny.toDouble()))
        revision++
    }

    fun undoFxStroke() {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("fx_strokes") ?: return
        if (arr.length() == 0) return
        mutateProject { _ ->
            val next = JSONArray()
            for (i in 0 until arr.length() - 1) next.put(arr.get(i))
            shot.put("fx_strokes", next)
        }
    }

    fun clearShotFxStrokes() {
        val shot = curShot() ?: return
        mutateProject { _ -> shot.remove("fx_strokes") }
        showToast("Cleared FX strokes for shot")
    }

    fun retimeBeatKeyframe(beatIdx: Int, newAt: Float) {
        val inst = curInst() ?: return
        val beats = inst.optJSONArray("beats") ?: return
        val b = beats.optJSONObject(beatIdx) ?: return
        mutateProject(recordHistory = false) { _ ->
            b.put("at", ((newAt * 100f).toInt() / 100.0))
        }
    }

    fun refreshWaveformPeaks() {
        viewModelScope.launch(Dispatchers.Default) {
            val voPath = proj.optJSONObject("meta")?.optString("voiceover_path").orEmpty()
            var peaks = if (voPath.isNotBlank()) {
                com.kathamotion.studio.nativeapp.audio.VoiceEffectsProcessor.extractWaveformPeaks(voPath, 96)
            } else {
                FloatArray(0)
            }
            if (peaks.isEmpty() && audio.shotTtsFiles.isNotEmpty()) {
                val shots = proj.optJSONArray("shots")
                val totalSec = ProjectEngine.getTotalDuration(proj).coerceAtLeast(0.5f)
                if (shots != null && shots.length() > 0) {
                    val bins = 96
                    val out = FloatArray(bins)
                    var cursor = 0.0
                    for (si in 0 until shots.length()) {
                        val sh = shots.optJSONObject(si) ?: continue
                        val shId = sh.optString("id", "shot_$si")
                        val dur = max(0.5, sh.optDouble("duration", 3.0))
                        val f = audio.shotTtsFiles[shId]
                        if (f != null && f.exists()) {
                            val pcm = OfflineAudioMixer.readAudioFileToMonoFloat(ctx, f, OfflineAudioMixer.SAMPLE_RATE)
                            if (pcm != null && pcm.isNotEmpty()) {
                                val startBin = ((cursor / totalSec) * bins).toInt().coerceIn(0, bins - 1)
                                val endBin = (((cursor + dur) / totalSec) * bins).toInt().coerceIn(startBin + 1, bins)
                                val span = (endBin - startBin).coerceAtLeast(1)
                                for (b in startBin until endBin) {
                                    val frac0 = (b - startBin).toFloat() / span
                                    val frac1 = (b - startBin + 1).toFloat() / span
                                    val i0 = (frac0 * pcm.size).toInt().coerceIn(0, pcm.size - 1)
                                    val i1 = (frac1 * pcm.size).toInt().coerceIn(i0 + 1, pcm.size)
                                    var pk = 0f
                                    var idx = i0
                                    val step = max(1, (i1 - i0) / 64)
                                    while (idx < i1) {
                                        val v = kotlin.math.abs(pcm[idx])
                                        if (v > pk) pk = v
                                        idx += step
                                    }
                                    out[b] = max(out[b], pk)
                                }
                            }
                        }
                        cursor += dur
                    }
                    val mx = out.maxOrNull() ?: 0f
                    if (mx > 0.01f) peaks = FloatArray(bins) { (out[it] / mx).coerceIn(0.04f, 1f) }
                }
            }
            val finalPeaks = if (peaks.isNotEmpty()) peaks else {
                com.kathamotion.studio.nativeapp.audio.VoiceEffectsProcessor.estimateProjectWaveform(
                    proj.optJSONArray("shots"),
                    ProjectEngine.getTotalDuration(proj),
                    96
                )
            }
            withContext(Dispatchers.Main) { waveformPeaks = finalPeaks }
        }
    }

    fun autoCutToSpeakers() {
        val shots = proj.optJSONArray("shots") ?: return
        var cuts = 0
        mutateProject { _ ->
            for (i in 0 until shots.length()) {
                val sh = shots.optJSONObject(i) ?: continue
                val speaker = sh.optString("speaker")
                if (speaker.isBlank()) continue
                val cam = sh.optJSONObject("camera") ?: JSONObject().also { sh.put("camera", it) }
                cam.put("focus", speaker)
                cam.put("shot_type", if (i % 2 == 0) "medium" else "close_up")
                cam.put("zoom0", if (i % 2 == 0) 1.12 else 1.28)
                cam.put("zoom1", if (i % 2 == 0) 1.22 else 1.38)
                val cast = sh.optJSONArray("cast")
                if (cast != null) {
                    for (ci in 0 until cast.length()) {
                        val c = cast.optJSONObject(ci) ?: continue
                        c.put("talking", c.optString("actor").equals(speaker, ignoreCase = true))
                    }
                }
                cuts++
            }
        }
        showToast("Auto-framed $cuts speaker shots!")
    }

    fun setActorVoiceFx(fx: String) {
        val aid = curInst()?.optString("actor").orEmpty()
        val rig = if (aid.isNotBlank()) proj.optJSONObject("actors")?.optJSONObject(aid) else null
        if (rig == null) return
        mutateProject { _ -> rig.put("voice_fx", fx) }
        audio.invalidateVoiceFxCache()
        showToast("Voice FX for $aid: $fx")
    }

    fun setActorVoiceSettings(
        actorId: String,
        voiceName: String? = null,
        presetKey: String? = null,
        pitch: Float? = null,
        rate: Float? = null,
        voiceFx: String? = null
    ) {
        val rig = proj.optJSONObject("actors")?.optJSONObject(actorId) ?: return
        mutateProject { _ ->
            if (voiceName != null) {
                rig.put("tts_voice", voiceName)
            }
            if (presetKey != null) {
                val vp = librariesData.optJSONObject("VOICE_PRESETS")?.optJSONObject(presetKey)
                rig.put("voice_preset", presetKey)
                vp?.optDouble("pitch", 1.0)?.let { rig.put("voice_pitch", it) }
                vp?.optDouble("rate", 1.0)?.let { rig.put("voice_rate", it) }
            }
            if (pitch != null) {
                rig.put("voice_pitch", pitch.coerceIn(0.6f, 1.8f).toDouble())
            }
            if (rate != null) {
                rig.put("voice_rate", rate.coerceIn(0.5f, 1.8f).toDouble())
            }
            if (voiceFx != null) {
                rig.put("voice_fx", voiceFx)
            }
        }
        if (voiceFx != null || pitch != null || rate != null || voiceName != null || presetKey != null) {
            audio.invalidateVoiceFxCache()
        }
    }

    fun exportGifNow() {
        if (isExporting) return
        isExporting = true; cancelExportFlag = false; exportPct = 0; exportStatus = "Starting GIF export..."
        viewModelScope.launch {
            val res = NativeVideoExporter.exportGif(
                ctx, proj, renderer, exportFileName, fps = 10,
                shotIdxOnly = if (loopShot) activeShotIdx else -1,
                greenScreen = greenScreenExport,
                onProgress = { pct, msg -> exportPct = pct; exportStatus = msg },
                isCancelled = { cancelExportFlag }
            )
            isExporting = false
            res.onSuccess { r -> lastExportedShareFile = r.shareFile; exportStatus = "GIF saved: ${r.savedPath}"; showToast("Saved GIF!") }
                .onFailure { exportStatus = "GIF failed: ${it.message}" }
        }
    }

    fun exportPngSeqNow() {
        if (isExporting) return
        isExporting = true; cancelExportFlag = false; exportPct = 0; exportStatus = "Packing PNG sequence..."
        viewModelScope.launch {
            val res = NativeVideoExporter.exportPngSequenceZip(
                ctx, proj, renderer, exportFileName, shotIdxOnly = activeShotIdx,
                fps = 12, greenScreen = greenScreenExport,
                onProgress = { pct, msg -> exportPct = pct; exportStatus = msg },
                isCancelled = { cancelExportFlag }
            )
            isExporting = false
            res.onSuccess { r -> lastExportedShareFile = r.shareFile; exportStatus = "PNG ZIP saved: ${r.savedPath}"; showToast("Saved PNG Sequence!") }
                .onFailure { exportStatus = "PNG ZIP failed: ${it.message}" }
        }
    }

    fun exportSingleShotNow() {
        if (isExporting) return
        isExporting = true; cancelExportFlag = false; exportPct = 0; exportStatus = "Rendering Shot ${activeShotIdx + 1}..."
        viewModelScope.launch {
            val res = NativeVideoExporter.exportSingleShotMp4(
                ctx, proj, renderer, audio, shotIdx = activeShotIdx,
                resHeight = exportRes, fps = exportFps, bitrateBps = exportBitrateMbps * 1_000_000,
                slug = exportFileName, greenScreen = greenScreenExport, burnCaptions = exportBurnCaptions,
                onProgress = { pct, msg -> exportPct = pct; exportStatus = msg },
                isCancelled = { cancelExportFlag }
            )
            isExporting = false
            res.onSuccess { r -> lastExportedShareFile = r.shareFile; exportStatus = "Shot MP4 saved: ${r.savedPath}"; showToast("Saved Shot ${activeShotIdx + 1}!") }
                .onFailure { exportStatus = "Shot render failed: ${it.message}" }
        }
    }

    fun exportKmprojBundle() {
        val res = com.kathamotion.studio.nativeapp.data.ProjectBundleIO.exportKmproj(ctx, proj, exportFileName)
        res.onSuccess { f ->
            val saved = NativeVideoExporter.saveFileToDownloadsPublic(ctx, f, f.name, "application/zip")
            lastExportedShareFile = f
            showToast("Backup saved: $saved")
        }.onFailure { showToast("Backup failed: ${it.message}") }
    }

    fun importKmprojBundle(uri: Uri) {
        val res = com.kathamotion.studio.nativeapp.data.ProjectBundleIO.importKmproj(ctx, uri)
        res.onSuccess { imported ->
            proj = imported
            activeShotIdx = 0; activeInstIdx = 0; activeLayerIdx = 0; playTime = 0f; loopBeatIdx = -1
            renderer.invalidateBgCache()
            renderer.invalidateFontCache()
            refreshCustomFonts()
            revision++
            syncJsonFromScope()
            scheduleAutosave()
            refreshExportSlug()
            relinkProjectAudio()
            refreshAllThumbnails()
            showToast("Imported .kmproj project bundle!")
        }.onFailure { showToast("Import failed: ${it.message}") }
    }

    fun refreshCustomFonts() {
        customFonts = customFontsDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in setOf("ttf", "otf", "ttc") }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
    }

    fun importCaptionFontUri(uri: Uri) {
        try {
            // Query display filename from ContentResolver so uploaded font keeps a clean readable name
            var displayName = "custom_font.ttf"
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx) ?: displayName
                }
            }
            val ext = displayName.substringAfterLast('.', "ttf").lowercase()
            val safeExt = if (ext in setOf("ttf", "otf", "ttc")) ext else "ttf"
            val base = displayName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9_-]+"), "_").trim('_').ifBlank { "font_${System.currentTimeMillis()}" }
            val safeName = "$base.$safeExt"

            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.size < 128) {
                showToast("Font file is empty or unreadable")
                return
            }
            val target = File(customFontsDir, safeName)
            target.writeBytes(bytes)
            // Validate font parses cleanly with Android Typeface before keeping it!
            val parsed = try {
                android.graphics.Typeface.createFromFile(target)
            } catch (_: Exception) {
                null
            }
            if (parsed == null) {
                target.delete()
                showToast("Invalid font file — please select a valid .ttf or .otf")
                return
            }
            renderer.invalidateFontCache()
            refreshCustomFonts()
            selectCaptionFont("custom:$safeName", autoDisableFakeBold = true)
            showToast("Uploaded caption font: $base")
        } catch (e: Exception) {
            showToast("Font upload failed: ${e.message}")
        }
    }

    fun selectCaptionFont(fontKey: String, autoDisableFakeBold: Boolean = false) {
        mutateProject { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            val sub = meta.optJSONObject("subtitle") ?: JSONObject().also { meta.put("subtitle", it) }
            sub.put("font", fontKey)
            if (autoDisableFakeBold && fontKey.startsWith("custom:")) {
                sub.put("bold", false)
            }
        }
        renderer.invalidateFontCache()
    }

    fun deleteCaptionFont(filename: String) {
        val safe = File(filename).name
        val f = File(customFontsDir, safe)
        if (f.exists()) f.delete()
        renderer.invalidateFontCache()
        refreshCustomFonts()
        val cur = proj.optJSONObject("meta")?.optJSONObject("subtitle")?.optString("font").orEmpty()
        if (cur == "custom:$safe") {
            selectCaptionFont("sans_bold")
        }
        showToast("Removed font: $safe")
    }

    // =========================================================================
    // v4.4.0-native EASE-OF-USE SUITE
    // =========================================================================

    fun autoGenreEdit(genre: String) {
        if (genre == "horror") {
            autoHorrorEdit()
            return
        }
        val shots = proj.optJSONArray("shots")
        if (shots == null || shots.length() == 0) {
            showToast("Add at least 1 shot first")
            return
        }
        val n = shots.length()
        mutateProject(invalidateBg = true) { p ->
            val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
            meta.put("render_style", "motion_comic_cinema")
            val sub = meta.optJSONObject("subtitle") ?: JSONObject().also { meta.put("subtitle", it) }
            sub.put("karaoke", true)

            val sounds = p.optJSONObject("sounds") ?: JSONObject().also { p.put("sounds", it) }
            fun ensureFromLib(libName: String, target: JSONObject, ids: List<String>) {
                val src = librariesData.optJSONObject(libName) ?: return
                ids.forEach { id -> if (!target.has(id)) src.optJSONObject(id)?.let { target.put(id, ProjectEngine.cloneJson(it)) } }
            }
            val bgmDict = sounds.optJSONObject("bgm") ?: JSONObject().also { sounds.put("bgm", it) }
            val ambDict = sounds.optJSONObject("ambience") ?: JSONObject().also { sounds.put("ambience", it) }
            val sfxDict = sounds.optJSONObject("sfx") ?: JSONObject().also { sounds.put("sfx", it) }
            val exprDict = p.optJSONObject("expressions") ?: JSONObject().also { p.put("expressions", it) }

            val cfgBgm: List<String>
            val cfgAmb: String
            val cfgSfx: String
            val cfgGrades: List<String>
            val cfgFx: List<String>
            val cfgRim: String
            val cfgShots: List<String>
            val cfgFeel: String
            val cfgEase: String
            val cfgTrans: String
            val cfgExprs: List<String>

            when (genre) {
                "drama" -> {
                    meta.put("stepped_mode", "smooth")
                    sub.put("activeColor", "#FDE047")
                    cfgBgm = listOf("emotional_drama_strings", "sad_solo_piano", "bansuri_emotional", "romantic_guitar")
                    cfgAmb = "quiet_room"; cfgSfx = "emotional_swell"
                    cfgGrades = listOf("warm_amber_intimate", "golden_hour", "warm_storybook")
                    cfgFx = listOf("letterbox", "dust_motes", "sunbeams")
                    cfgRim = "#FBBF24"; cfgShots = listOf("wide", "medium", "ots", "close_up", "two_shot")
                    cfgFeel = "slow_push"; cfgEase = "ease_in_out"; cfgTrans = "dissolve"
                    cfgExprs = listOf("loving", "sad", "neutral", "tired")
                }
                "comedy" -> {
                    meta.put("stepped_mode", "on_2s")
                    sub.put("theme", "shorts_pop"); sub.put("activeColor", "#FDE047")
                    cfgBgm = listOf("comedy_pluck", "happy_morning", "lofi_study")
                    cfgAmb = "cafe_chatter"; cfgSfx = "pop_bubble"
                    cfgGrades = listOf("warm_storybook", "golden_hour")
                    cfgFx = listOf("dust_motes")
                    cfgRim = "#FDE047"; cfgShots = listOf("wide", "two_shot", "medium", "close_up", "low_angle")
                    cfgFeel = "steady"; cfgEase = "overshoot"; cfgTrans = "whip_left"
                    cfgExprs = listOf("amused", "laughing", "surprised", "excited")
                }
                "crime" -> {
                    meta.put("stepped_mode", "on_2s")
                    sub.put("theme", "cinema"); sub.put("activeColor", "#38BDF8")
                    cfgBgm = listOf("detective_noir", "cinema_suspense_pulse", "tense_chase")
                    cfgAmb = "office_hum"; cfgSfx = "cinematic_hit"
                    cfgGrades = listOf("noir", "midnight_thriller", "sterile_cold")
                    cfgFx = listOf("letterbox", "film_grain", "fog")
                    cfgRim = "#7DD3FC"; cfgShots = listOf("establishing", "dutch", "ots", "insert_macro", "close_up", "medium")
                    cfgFeel = "handheld"; cfgEase = "linear"; cfgTrans = "cut"
                    cfgExprs = listOf("suspicious", "determined", "confused", "angry")
                }
                else -> { // mythology
                    meta.put("stepped_mode", "smooth")
                    sub.put("theme", "cinema"); sub.put("activeColor", "#FDE047")
                    cfgBgm = listOf("meditation_tanpura", "epic_heroic", "village_folk", "victory_fanfare")
                    cfgAmb = "park_breeze"; cfgSfx = "temple_bell"
                    cfgGrades = listOf("golden_hour", "warm_amber_intimate")
                    cfgFx = listOf("letterbox", "sunbeams", "dust_motes", "fireflies")
                    cfgRim = "#F59E0B"; cfgShots = listOf("establishing", "low_angle", "wide", "medium", "close_up")
                    cfgFeel = "slow_push"; cfgEase = "ease_in_out"; cfgTrans = "dissolve"
                    cfgExprs = listOf("determined", "excited", "neutral", "happy")
                }
            }
            ensureFromLib("BGM_PRESET_LIBRARY", bgmDict, cfgBgm)
            ensureFromLib("AMBIENCE_PRESET_LIBRARY", ambDict, listOf(cfgAmb))
            ensureFromLib("DAILY_SFX_LIBRARY", sfxDict, listOf(cfgSfx, "idea_ding", "boing_spring"))
            ensureFromLib("EXPRESSION_PRESET_LIBRARY", exprDict, cfgExprs)

            var prevCam = ""
            for (i in 0 until n) {
                val sh = shots.optJSONObject(i) ?: continue
                val cam = sh.optJSONObject("camera") ?: JSONObject().also { sh.put("camera", it) }
                val nextType = cfgShots.drop(i % cfgShots.size).firstOrNull { it != prevCam } ?: cfgShots.first { it != prevCam }
                cam.put("shot_type", nextType)
                cam.put("cam_feel", if (genre == "crime" && i % 2 == 1) "heartbeat_zoom" else cfgFeel)
                cam.put("shake_mode", cam.optString("cam_feel"))
                cam.put("zoom_ease", cfgEase)
                cam.put("zoom0", 1.0)
                cam.put("zoom1", if (nextType == "close_up") 1.15 else 1.08)
                sh.put("grade", cfgGrades[i % cfgGrades.size])
                sh.put("rim_color", cfgRim)
                sh.put("rim_side", if (i % 2 == 0) "left" else "right")
                sh.put("vignette", if (genre == "crime") 0.62 else if (genre == "comedy") 0.20 else 0.42)
                sh.put("fx", JSONArray(cfgFx))
                sh.put("bgm", cfgBgm[i % cfgBgm.size])
                sh.put("bgm_volume", if (genre == "comedy") 0.55 else 0.72)
                sh.put("ambience", cfgAmb)
                sh.put("transition_in", if (i == 0) "fade_black" else if (genre == "comedy" && i % 2 == 1) "whip_right" else cfgTrans)
                if (i == 0 || (genre == "comedy" && i % 2 == 1) || (genre == "mythology" && i == n - 1)) {
                    sh.put("sfx_cues", JSONArray().put(JSONObject().put("at", 0.12).put("id", if (genre == "comedy" && i > 0) "idea_ding" else cfgSfx)))
                }
                prevCam = nextType
            }
        }
        refreshAllThumbnails()
        val lbl = "${humanizeId(genre)} Edit"
        markLastHistoryLabel(lbl)
        showToast("$lbl applied to $n shots", showUndo = true)
    }

    fun applyShotLookToAll() = copyShotLookScope(sameSceneOnly = false)
    fun applyShotLookToSameScene() = copyShotLookScope(sameSceneOnly = true)

    private fun copyShotLookScope(sameSceneOnly: Boolean) {
        val src = curShot() ?: return
        val srcScene = src.optString("scene")
        val keys = listOf("grade", "vignette", "bloom", "rim_side", "rim_color", "fx_density", "wind", "fg_preset", "frame_overlay", "practical_light")
        var count = 0
        mutateProject(invalidateBg = true) { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            for (i in 0 until arr.length()) {
                val dst = arr.optJSONObject(i) ?: continue
                if (sameSceneOnly && dst.optString("scene") != srcScene) continue
                keys.forEach { k -> if (src.has(k)) dst.put(k, src.get(k)) }
                src.optJSONArray("fx")?.let { dst.put("fx", JSONArray(it.toString())) }
                count++
            }
        }
        refreshAllThumbnails()
        val scope = if (sameSceneOnly) "same-scene" else "all"
        markLastHistoryLabel("Copy Look → $scope")
        showToast("Copied look/FX to $count $scope shots", showUndo = true)
    }

    fun applyShotAudioToAll() {
        val src = curShot() ?: return
        val bgm = src.optString("bgm", "silence")
        val bgmVol = src.optDouble("bgm_volume", 0.7)
        val amb = src.optString("ambience")
        var count = 0
        mutateProject { p ->
            val arr = p.optJSONArray("shots") ?: return@mutateProject
            for (i in 0 until arr.length()) {
                val dst = arr.optJSONObject(i) ?: continue
                dst.put("bgm", bgm)
                dst.put("bgm_volume", bgmVol)
                if (amb.isNotBlank()) dst.put("ambience", amb)
                count++
            }
        }
        markLastHistoryLabel("Copy Audio → All")
        showToast("Applied BGM & Ambience to $count shots", showUndo = true)
    }

    fun shiftSelectedPropLayer() {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("props") ?: return
        if (selectedPropIdx !in 0 until arr.length()) return
        val obj = arr.optJSONObject(selectedPropIdx) ?: return
        val order = listOf("behind", "mid", "front")
        val cur = obj.optString("z_layer", "behind").ifBlank { "behind" }
        val next = order[(order.indexOf(cur) + 1) % order.size]
        mutateProject { _ -> obj.put("z_layer", next) }
        showToast("Prop layer: ${humanizeId(next)}")
    }

    fun flipSelectedProp() {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("props") ?: return
        if (selectedPropIdx !in 0 until arr.length()) return
        val obj = arr.optJSONObject(selectedPropIdx) ?: return
        mutateProject { _ -> obj.put("flipX", !obj.optBoolean("flipX", false)) }
    }

    fun scaleSelectedProp(delta: Float) {
        val shot = curShot() ?: return
        val arr = shot.optJSONArray("props") ?: return
        if (selectedPropIdx !in 0 until arr.length()) return
        val obj = arr.optJSONObject(selectedPropIdx) ?: return
        val next = (obj.optDouble("scale", 1.0).toFloat() + delta).coerceIn(0.3f, 2.8f)
        mutateProject { _ -> obj.put("scale", next.toDouble()) }
    }

    fun previewActiveShotWithAudio() {
        bgmOn = true
        sfxOn = true
        ttsOn = true
        loopShot = true
        val start = ProjectEngine.getShotStartTime(proj, activeShotIdx)
        seekTo(start)
        if (!isPlaying) startPlayback()
        showToast("Previewing Shot ${activeShotIdx + 1} w/ Audio")
    }

    fun createProjectFromWizard(
        title: String,
        genre: String,
        aspect: String,
        inputMode: String,
        rawScript: String,
        rawJson: String,
        templateKey: String,
        autoEdit: Boolean,
        fitTts: Boolean,
        karaoke: Boolean
    ) {
        val cleanTitle = title.trim().ifBlank { "New KathaMotion Story" }
        val defaultSceneId = curShot()?.optString("scene")?.takeIf { it.isNotBlank() }
            ?: proj.optJSONObject("scenes")?.keys()?.let { if (it.hasNext()) it.next() else "" }.orEmpty()
        val defaultGrade = when (genre) {
            "horror" -> "midnight_thriller"
            "drama" -> "warm_amber_intimate"
            "comedy" -> "warm_storybook"
            "crime" -> "noir"
            "mythology" -> "golden_hour"
            else -> "motion_comic_teal_amber"
        }
        val finalizeWizard = {
            mutateProject(invalidateBg = true) { p ->
                val meta = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
                meta.put("title", cleanTitle)
                meta.put("aspect", aspect)
                val sub = meta.optJSONObject("subtitle") ?: JSONObject().also { p.put("subtitle", it) }
                sub.put("karaoke", karaoke)
            }
            if (autoEdit && genre != "custom") {
                autoGenreEdit(genre)
            }
            if (fitTts) {
                fitAllShotDurationsToTts()
            }
            activeModal = StudioModal.NONE
            activeShotIdx = 0
            playTime = 0f
            refreshExportSlug()
            refreshAllThumbnails()
            markLastHistoryLabel("New Video Wizard")
            showToast("Created \"$cleanTitle\"!", showUndo = true)
        }
        when (inputMode) {
            "json" -> {
                if (rawJson.isBlank()) { showToast("Paste JSON first"); return }
                jsonScope = "master"
                setJsonInput(rawJson)
                applyJsonText(autoFix = true, appendMode = false) { ok ->
                    if (ok) finalizeWizard()
                }
                return
            }
            "script" -> {
                if (rawScript.isBlank()) { showToast("Paste at least 1 script line"); return }
                runScriptToShots(rawScript, defaultSceneId, defaultGrade, replaceAll = true)
            }
            else -> {
                val baseLines = when (templateKey) {
                    "rainy_cafe_drama" -> """
                        Narrator: बारिश की एक शांत शाम को वो दोनों फिर उसी कैफे में मिले।
                        Meera: इतने साल हो गए... मुझे लगा तुम लौट कर नहीं आओगे।
                        Aditya: मैंने हर शहर में तुम्हें ढूँढा, पर सुकून यहीं मिला।
                        Narrator: और खिड़की के बाहर बारिश ने मानो पुराने ज़ख्म धो दिए।
                    """.trimIndent()
                    "chai_shop_comedy" -> """
                        Narrator: सुबह-सुबह शर्मा जी की चाय दुकान पर बड़ा बवाल मच गया।
                        Aditya: भैया, बिना चीनी की चाय बोली थी, ये तो शरबत है!
                        Meera: अरे रुको, वो मेरा कप था, तुमने गलती से उठा लिया!
                        Narrator: और उस दिन पूरे मोहल्ले ने हँसते-हँसते चाय पी।
                    """.trimIndent()
                    else -> """
                        Narrator: रात के ठीक तीन बज रहे थे और पुरानी हवेली का दरवाज़ा अपने आप खुल गया।
                        Aditya: कौन है वहाँ? बाहर आओ!
                        Narrator: अंधेरे में अचानक किसी की ठंडी साँस उसकी गर्दन के पास महसूस हुई।
                        Meera: भागो यहाँ से... पीछे मुड़कर बिल्कुल मत देखना!
                        Narrator: और अगले ही पल खिड़की के शीशे में एक लाल आँखों वाला साया दिख गया।
                    """.trimIndent()
                }
                val roomId = when (templateKey) {
                    "rainy_cafe_drama" -> "rainy_cafe_window"
                    "chai_shop_comedy" -> "cafe_table"
                    else -> "haunted_mansion"
                }
                val targetScene = if (librariesData.optJSONObject("ROOM_TEMPLATES")?.has(roomId) == true) {
                    loadRoomTemplate(roomId)
                    curShot()?.optString("scene").orEmpty().ifBlank { defaultSceneId }
                } else defaultSceneId
                runScriptToShots(baseLines, targetScene, defaultGrade, replaceAll = true)
            }
        }
        finalizeWizard()
    }

    override fun onCleared() {
        super.onCleared()
        audio.release()
        renderer.clearCaches()
    }
}
