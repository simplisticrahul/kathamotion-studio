package com.kathamotion.studio.nativeapp.data

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SavedProjectItem(
    val id: String,
    val name: String,
    val shotsCount: Int,
    val savedAt: Long,
    val json: String
)

data class VaultItem(
    val id: String,
    val name: String,
    val kind: String, // "actors" | "scenes"
    val json: String,
    val savedAt: Long
)

data class SavedCheckpoint(
    val id: String,
    val name: String,
    val shotsCount: Int,
    val savedAt: Long,
    val json: String
)

data class ShotTiming(
    val index: Int,
    val shot: JSONObject,
    val localT: Float,
    val duration: Float,
    val startTime: Float
)

object ProjectEngine {

    private const val AUTOSAVE_FILE = "autosave_project.json"
    private const val LIB_FILE = "projects_library.json"
    private const val VAULT_FILE = "preset_vault.json"
    private const val CHECKPOINTS_FILE = "restore_checkpoints.json"

    fun loadDemo(context: Context): JSONObject {
        val raw = context.assets.open("demo_project.json").bufferedReader().use { it.readText() }
        return JSONObject(raw)
    }

    fun loadPrompts(context: Context): JSONObject {
        val raw = context.assets.open("prompts.json").bufferedReader().use { it.readText() }
        return JSONObject(raw)
    }

    fun loadLibraries(context: Context): JSONObject {
        val raw = context.assets.open("libraries.json").bufferedReader().use { it.readText() }
        return JSONObject(raw)
    }

    fun loadStudioAnimations(context: Context): JSONObject {
        val raw = context.assets.open("studio_animations.json").bufferedReader().use { it.readText() }
        return JSONObject(raw)
    }

    fun cloneJson(obj: JSONObject): JSONObject = JSONObject(obj.toString())

    fun cleanRawJson(raw: String): String {
        var t = raw.trim()
        // Strip leading markdown fence (```json / ```) without backtracking regex
        if (t.startsWith("```")) {
            val nl = t.indexOf('\n')
            if (nl >= 0) t = t.substring(nl + 1).trimStart()
            else t = t.removePrefix("```").trimStart()
        }
        if (t.endsWith("```")) {
            t = t.removeSuffix("```").trimEnd()
        }
        val fb = t.indexOf('{')
        val lb = t.lastIndexOf('}')
        if (fb >= 0 && lb > fb) {
            t = t.substring(fb, lb + 1)
        }

        // Single-pass O(n) scan: strip // line comments & trailing commas ONLY outside JSON string literals
        val out = StringBuilder(t.length)
        var inString = false
        var escaped = false
        var i = 0
        val n = t.length
        while (i < n) {
            val c = t[i]
            if (inString) {
                out.append(c)
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
                i++
                continue
            }
            if (c == '"') {
                inString = true
                out.append(c)
                i++
                continue
            }
            // Strip single-line // comment outside strings
            if (c == '/' && i + 1 < n && t[i + 1] == '/') {
                i += 2
                while (i < n && t[i] != '\n' && t[i] != '\r') i++
                continue
            }
            // Strip /* ... */ block comment outside strings
            if (c == '/' && i + 1 < n && t[i + 1] == '*') {
                i += 2
                while (i + 1 < n && !(t[i] == '*' && t[i + 1] == '/')) i++
                i = (i + 2).coerceAtMost(n)
                continue
            }
            // Strip trailing comma immediately before '}' or ']' (ignoring whitespace)
            if (c == ',') {
                var j = i + 1
                while (j < n && (t[j] == ' ' || t[j] == '\t' || t[j] == '\n' || t[j] == '\r')) j++
                if (j < n && (t[j] == '}' || t[j] == ']')) {
                    i++
                    continue
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    fun autoFixAndParse(
        raw: String,
        currentProj: JSONObject
    ): Pair<JSONObject, List<String>> {
        val fixes = mutableListOf<String>()
        val cleaned = cleanRawJson(raw)
        if (cleaned != raw.trim()) fixes.add("Cleaned fences/comments/trailing commas")
        val parsed = JSONObject(cleaned)

        val validScenes = (parsed.optJSONObject("scenes") ?: currentProj.optJSONObject("scenes"))?.keys()?.asSequence()?.toList().orEmpty()
        val validPals = (parsed.optJSONObject("palettes") ?: currentProj.optJSONObject("palettes"))?.keys()?.asSequence()?.toList().orEmpty()
        val validActors = (parsed.optJSONObject("actors") ?: currentProj.optJSONObject("actors"))?.keys()?.asSequence()?.toList().orEmpty()
        val validBgms = (parsed.optJSONObject("sounds")?.optJSONObject("bgm")
            ?: currentProj.optJSONObject("sounds")?.optJSONObject("bgm"))?.keys()?.asSequence()?.toList().orEmpty()

        val shots = parsed.optJSONArray("shots")
        if (shots != null) {
            for (i in 0 until shots.length()) {
                val sh = shots.optJSONObject(i) ?: continue
                val sc = sh.optString("scene")
                if (sc.isNotEmpty() && validScenes.isNotEmpty() && sc !in validScenes) {
                    fixes.add("Shot ${i + 1}: remapped scene \"$sc\" → \"${validScenes[0]}\"")
                    sh.put("scene", validScenes[0])
                }
                val pl = sh.optString("palette")
                if (pl.isNotEmpty() && validPals.isNotEmpty() && pl !in validPals) {
                    fixes.add("Shot ${i + 1}: remapped palette \"$pl\" → \"${validPals[0]}\"")
                    sh.put("palette", validPals[0])
                }
                val bgm = sh.optString("bgm")
                if (bgm.isNotEmpty() && bgm != "silence" && validBgms.isNotEmpty() && bgm !in validBgms) {
                    fixes.add("Shot ${i + 1}: remapped bgm \"$bgm\" → \"${validBgms[0]}\"")
                    sh.put("bgm", validBgms[0])
                }
                val cast = sh.optJSONArray("cast") ?: continue
                for (j in 0 until cast.length()) {
                    val c = cast.optJSONObject(j) ?: continue
                    val aid = c.optString("actor")
                    if (aid.isNotEmpty() && validActors.isNotEmpty() && aid !in validActors) {
                        fixes.add("Shot ${i + 1}: remapped actor \"$aid\" → \"${validActors[0]}\"")
                        c.put("actor", validActors[0])
                    }
                }
            }
        }
        return parsed to fixes
    }

    fun getScopedJson(proj: JSONObject, scope: String): JSONObject {
        return when (scope) {
            "scene" -> JSONObject().apply {
                put("palettes", proj.optJSONObject("palettes") ?: JSONObject())
                put("scenes", proj.optJSONObject("scenes") ?: JSONObject())
            }
            "rig" -> JSONObject().apply {
                put("actors", proj.optJSONObject("actors") ?: JSONObject())
                put("expressions", proj.optJSONObject("expressions") ?: JSONObject())
                put("motions", proj.optJSONObject("motions") ?: JSONObject())
            }
            "audio" -> JSONObject().apply {
                put("sounds", proj.optJSONObject("sounds") ?: JSONObject())
            }
            "shots" -> JSONObject().apply {
                put("meta", proj.optJSONObject("meta") ?: JSONObject())
                put("shots", proj.optJSONArray("shots") ?: JSONArray())
            }
            else -> proj
        }
    }

    private fun mergeDict(target: JSONObject, key: String, incoming: JSONObject?) {
        if (incoming == null) return
        val dest = target.optJSONObject(key) ?: JSONObject().also { target.put(key, it) }
        val keys = incoming.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            dest.put(k, incoming.get(k))
        }
    }

    fun applyScopedMerge(
        proj: JSONObject,
        parsed: JSONObject,
        scope: String,
        appendShots: Boolean = false
    ): JSONObject {
        if (scope == "master" && !appendShots) {
            val shots = parsed.optJSONArray("shots")
            require(shots != null && shots.length() > 0) { "Missing shots[] array" }
            if (!parsed.has("meta")) parsed.put("meta", JSONObject().put("title", "Modular Story").put("aspect", "16:9"))
            if (!parsed.has("palettes")) parsed.put("palettes", JSONObject())
            if (!parsed.has("scenes")) parsed.put("scenes", JSONObject())
            if (!parsed.has("actors")) parsed.put("actors", JSONObject())
            if (!parsed.has("expressions")) {
                parsed.put("expressions", proj.optJSONObject("expressions")?.let { cloneJson(it) } ?: JSONObject())
            }
            if (!parsed.has("motions")) parsed.put("motions", JSONObject())
            if (!parsed.has("sounds")) parsed.put("sounds", JSONObject())
            return parsed
        }
        val next = cloneJson(proj)
        if (appendShots || scope == "scene") {
            mergeDict(next, "palettes", parsed.optJSONObject("palettes"))
            mergeDict(next, "scenes", parsed.optJSONObject("scenes"))
        }
        if (appendShots || scope == "rig") {
            mergeDict(next, "actors", parsed.optJSONObject("actors"))
            mergeDict(next, "expressions", parsed.optJSONObject("expressions"))
            mergeDict(next, "motions", parsed.optJSONObject("motions"))
        }
        if (appendShots || scope == "audio") {
            val snd = parsed.optJSONObject("sounds")
                ?: if (parsed.has("bgm") || parsed.has("ambience") || parsed.has("sfx")) parsed else null
            if (snd != null) {
                val dest = next.optJSONObject("sounds") ?: JSONObject().also { next.put("sounds", it) }
                mergeDict(dest, "bgm", snd.optJSONObject("bgm"))
                mergeDict(dest, "ambience", snd.optJSONObject("ambience"))
                mergeDict(dest, "sfx", snd.optJSONObject("sfx"))
            }
        }
        if (appendShots || scope == "shots") {
            parsed.optJSONObject("meta")?.let { mergeDict(next, "meta", it) }
            val inShots = parsed.optJSONArray("shots")
            if (inShots != null && inShots.length() > 0) {
                if (appendShots) {
                    val dest = next.optJSONArray("shots") ?: JSONArray().also { next.put("shots", it) }
                    val usedIds = (0 until dest.length()).mapNotNull { dest.optJSONObject(it)?.optString("id") }.toMutableSet()
                    for (i in 0 until inShots.length()) {
                        val copy = cloneJson(inShots.getJSONObject(i))
                        var id = copy.optString("id")
                        if (id.isBlank() || id in usedIds) id = "s_${dest.length() + 1}_$i"
                        usedIds.add(id)
                        copy.put("id", id)
                        dest.put(copy)
                    }
                } else {
                    next.put("shots", inShots)
                }
            }
        }
        return next
    }

    fun validateProjectRefs(proj: JSONObject): List<String> {
        val warns = mutableListOf<String>()
        val scenes = proj.optJSONObject("scenes") ?: JSONObject()
        val pals = proj.optJSONObject("palettes") ?: JSONObject()
        val actors = proj.optJSONObject("actors") ?: JSONObject()
        val motions = proj.optJSONObject("motions") ?: JSONObject()
        val exprs = proj.optJSONObject("expressions") ?: JSONObject()
        val sounds = proj.optJSONObject("sounds") ?: JSONObject()
        val bgms = sounds.optJSONObject("bgm") ?: JSONObject()
        val sfxs = sounds.optJSONObject("sfx") ?: JSONObject()
        val shots = proj.optJSONArray("shots") ?: return listOf("Missing shots[]")

        for (i in 0 until shots.length()) {
            val sh = shots.optJSONObject(i) ?: continue
            val tag = "Shot ${i + 1}"
            if (sh.optDouble("duration", 0.0) <= 0.0) warns.add("$tag: invalid duration")
            val sc = sh.optString("scene")
            if (sc.isNotEmpty() && !scenes.has(sc)) warns.add("$tag: unknown scene \"$sc\"")
            val pl = sh.optString("palette")
            if (pl.isNotEmpty() && !pals.has(pl)) warns.add("$tag: unknown palette \"$pl\"")
            val bgm = sh.optString("bgm")
            if (bgm.isNotEmpty() && bgm != "silence" && bgms.length() > 0 && !bgms.has(bgm)) {
                warns.add("$tag: unknown bgm \"$bgm\"")
            }
            val cast = sh.optJSONArray("cast") ?: JSONArray()
            for (j in 0 until cast.length()) {
                val c = cast.optJSONObject(j) ?: continue
                val aid = c.optString("actor")
                if (aid.isNotEmpty() && !actors.has(aid)) warns.add("$tag: unknown actor \"$aid\"")
                val mot = c.optString("motion")
                if (mot.isNotEmpty() && motions.length() > 0 && !motions.has(mot)) warns.add("$tag: unknown motion \"$mot\"")
                val ex = c.optString("expression")
                if (ex.isNotEmpty() && exprs.length() > 0 && !exprs.has(ex)) warns.add("$tag: unknown expression \"$ex\"")
            }
            val cues = sh.optJSONArray("sfx_cues") ?: JSONArray()
            for (k in 0 until cues.length()) {
                val cue = cues.optJSONObject(k) ?: continue
                val cid = cue.optString("id").ifEmpty { cue.optString("type") }
                if (cid.isNotEmpty() && sfxs.length() > 0 && !sfxs.has(cid)) warns.add("$tag: unknown sfx \"$cid\"")
            }
        }
        return warns
    }

    fun generateShotsFromScript(
        proj: JSONObject,
        script: String,
        sceneId: String,
        grade: String,
        replaceAll: Boolean
    ): JSONObject {
        val next = cloneJson(proj)
        val actorKeys = (next.optJSONObject("actors")?.keys()?.asSequence()?.toList()).orEmpty()
        val motionKeys = (next.optJSONObject("motions")?.keys()?.asSequence()?.toList()).orEmpty()
        val exprKeys = (next.optJSONObject("expressions")?.keys()?.asSequence()?.toList()).orEmpty()
        val palKey = next.optJSONObject("palettes")?.keys()?.asSequence()?.firstOrNull() ?: "warm_room"
        val bgmKey = next.optJSONObject("sounds")?.optJSONObject("bgm")?.keys()?.asSequence()?.firstOrNull() ?: "silence"
        val shotCycle = listOf("establishing", "two_shot", "ots", "medium", "close_up")
        val lines = script.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val newShots = JSONArray()

        lines.forEachIndexed { idx, line ->
            val parts = line.split(":", limit = 2)
            val speaker = if (parts.size == 2) parts[0].trim() else "Narrator"
            val spoken = if (parts.size == 2) parts[1].trim() else line
            val words = spoken.split(Regex("\\s+")).count { it.isNotBlank() }
            val dur = max(2.6, (words / 2.7 * 10.0).roundToInt() / 10.0)
            val shotType = shotCycle[idx % shotCycle.size]

            val cast = JSONArray()
            if (actorKeys.isNotEmpty()) {
                val speakerId = actorKeys.firstOrNull {
                    it.equals(speaker, ignoreCase = true) ||
                        next.optJSONObject("actors")?.optJSONObject(it)?.optString("name").equals(speaker, ignoreCase = true)
                } ?: actorKeys[idx % actorKeys.size]

                val defaultMotion = motionKeys.firstOrNull() ?: "idle"
                val defaultExpr = exprKeys.firstOrNull() ?: "neutral"

                if (actorKeys.size >= 2 && (shotType == "two_shot" || shotType == "establishing" || shotType == "ots")) {
                    val otherId = actorKeys.firstOrNull { it != speakerId } ?: speakerId
                    cast.put(JSONObject().apply {
                        put("actor", speakerId); put("x", 0.34); put("x1", 0.36); put("y", 0.83); put("y1", 0.83)
                        put("facing", 1); put("view", "three_quarter"); put("motion", defaultMotion); put("expression", defaultExpr)
                        put("talking", !speaker.equals("Narrator", ignoreCase = true)); put("look_at", otherId)
                    })
                    cast.put(JSONObject().apply {
                        put("actor", otherId); put("x", 0.66); put("x1", 0.66); put("y", 0.83); put("y1", 0.83)
                        put("facing", -1); put("view", "three_quarter"); put("motion", defaultMotion); put("expression", defaultExpr)
                        put("talking", false); put("look_at", speakerId)
                    })
                } else {
                    cast.put(JSONObject().apply {
                        put("actor", speakerId); put("x", 0.50); put("x1", 0.50); put("y", 0.84); put("y1", 0.84)
                        put("facing", 1); put("view", if (shotType == "close_up") "front" else "three_quarter")
                        put("motion", defaultMotion); put("expression", defaultExpr)
                        put("talking", !speaker.equals("Narrator", ignoreCase = true)); put("look_at", "camera")
                    })
                }
            }

            newShots.put(JSONObject().apply {
                put("id", "sc_${System.currentTimeMillis()}_$idx")
                put("scene", sceneId)
                put("palette", palKey)
                put("duration", dur)
                put("transition_in", if (idx == 0) "fade_black" else "cut")
                put("grade", grade)
                put("bloom", 0.20)
                put("vignette", 0.38)
                put("rim_side", "right")
                put("rim_color", "#7dd3fc")
                put("fx", JSONArray(listOf("letterbox", "dust_motes")))
                put("camera", JSONObject().apply {
                    put("shot_type", shotType)
                    put("focus", cast.optJSONObject(0)?.optString("actor") ?: "")
                    put("zoom0", 1.0); put("zoom1", 1.08); put("cam_feel", if (idx % 2 == 0) "slow_push" else "steady")
                    put("dof", if (shotType == "close_up") 3.0 else 1.5); put("tilt", 0); put("shake", 0)
                })
                put("bgm", bgmKey)
                put("bgm_volume", 0.85)
                put("speaker", speaker)
                put("tts_text", spoken)
                put("caption", spoken)
                put("cast", cast)
            })
        }

        if (replaceAll) {
            next.put("shots", newShots)
        } else {
            val existing = next.optJSONArray("shots") ?: JSONArray().also { next.put("shots", it) }
            for (i in 0 until newShots.length()) existing.put(newShots.getJSONObject(i))
        }
        return next
    }

    fun getTotalDuration(proj: JSONObject): Float {
        val shots = proj.optJSONArray("shots") ?: return 0f
        var sum = 0f
        for (i in 0 until shots.length()) {
            sum += max(0.5f, shots.optJSONObject(i)?.optDouble("duration", 3.0)?.toFloat() ?: 3f)
        }
        return max(0.5f, sum)
    }

    fun getShotStartTime(proj: JSONObject, shotIdx: Int): Float {
        val shots = proj.optJSONArray("shots") ?: return 0f
        var sum = 0f
        for (i in 0 until shotIdx.coerceAtMost(shots.length())) {
            sum += max(0.5f, shots.optJSONObject(i)?.optDouble("duration", 3.0)?.toFloat() ?: 3f)
        }
        return sum
    }

    fun getShotAtTime(proj: JSONObject, t: Float): ShotTiming? {
        val shots = proj.optJSONArray("shots") ?: return null
        if (shots.length() == 0) return null
        var acc = 0f
        val safeT = t.coerceAtLeast(0f)
        for (i in 0 until shots.length()) {
            val sh = shots.getJSONObject(i)
            val dur = max(0.5f, sh.optDouble("duration", 3.0).toFloat())
            if (safeT < acc + dur || i == shots.length() - 1) {
                return ShotTiming(i, sh, (safeT - acc).coerceIn(0f, dur), dur, acc)
            }
            acc += dur
        }
        return null
    }

    fun resolveSceneForShot(proj: JSONObject, shot: JSONObject): JSONObject {
        val scId = shot.optString("scene")
        val base = proj.optJSONObject("scenes")?.optJSONObject(scId) ?: JSONObject()
        val shotType = shot.optJSONObject("camera")?.optString("shot_type") ?: "wide"
        return base.optJSONObject("angles")?.optJSONObject(shotType) ?: base
    }

    fun useNarratedCaptions(proj: JSONObject): Boolean {
        return proj.optJSONObject("meta")?.optJSONObject("subtitle")?.optBoolean("useNarratedText", true) ?: true
    }

    fun resolveCaptionText(proj: JSONObject, shot: JSONObject): String {
        val narrated = shot.optString("tts_text").trim()
        val caption = shot.optString("caption").trim()
        return if (useNarratedCaptions(proj)) {
            narrated.ifBlank { caption }
        } else {
            caption.ifBlank { narrated }
        }
    }

    fun splitCaptionWords(text: String): List<String> {
        return text.split(Regex("\\s+")).filter { it.isNotBlank() }
    }

    /** Maps a character offset (e.g. Android TTS UtteranceProgressListener.onRangeStart) to the exact word index in [splitCaptionWords]. */
    fun wordIndexFromCharOffset(text: String, charOffset: Int): Int {
        if (text.isBlank()) return 0
        val target = charOffset.coerceIn(0, text.lastIndex)
        var i = 0
        var wordIdx = 0
        var lastStartIdx = 0
        while (i < text.length) {
            while (i < text.length && text[i].isWhitespace()) i++
            if (i >= text.length) break
            val start = i
            while (i < text.length && !text[i].isWhitespace()) i++
            val end = i
            if (target in start until end) return wordIdx
            if (target < start) return lastStartIdx
            lastStartIdx = wordIdx
            wordIdx++
        }
        return lastStartIdx
    }

    private fun wordSpeakWeight(word: String): Float {
        var w = 0f
        for (ch in word) {
            val code = ch.code
            w += when {
                ch.isLetter() && code < 0x0900 -> {
                    if (ch.lowercaseChar() in "aeiou") 1.15f else 0.88f
                }
                ch.isDigit() -> 1.65f
                code in 0x0905..0x0914 -> 1.25f // Devanagari independent vowels
                code in 0x0915..0x0939 || code in 0x0958..0x095F -> 1.08f // Devanagari consonants
                code in 0x093E..0x094C -> 0.55f // Devanagari vowel matras
                code == 0x094D -> -0.35f // Devanagari halant (virama joins consonant cluster)
                code == 0x0902 || code == 0x0901 || code == 0x0903 -> 0.35f // Anusvara / Chandrabindu / Visarga
                code in 0x0966..0x096F -> 1.6f // Devanagari digits
                ch == '\'' || ch == '-' || ch == '’' -> 0.1f
                else -> 0f
            }
        }
        return w.coerceAtLeast(0.95f)
    }

    private fun wordPauseWeight(word: String): Float {
        val trimmed = word.trimEnd('"', '\'', ')', ']', '”', '’', '»')
        return when {
            trimmed.endsWith("...") || trimmed.endsWith("…") -> 2.8f
            trimmed.endsWith("॥") || trimmed.endsWith("।") ||
                trimmed.endsWith(".") || trimmed.endsWith("?") || trimmed.endsWith("!") -> 2.15f
            trimmed.endsWith(",") || trimmed.endsWith(";") || trimmed.endsWith(":") ||
                trimmed.endsWith("—") || trimmed.endsWith("–") -> 1.1f
            else -> 0.18f
        }
    }

    /**
     * Computes exact per-word `[startSec, endSec]` timings relative to shot start (0f).
     * When [pcm] is provided, trims leading/trailing silence by RMS energy and snaps internal
     * word boundaries toward local low-energy inter-word valleys.
     */
    fun computeWordTimings(
        text: String,
        startOffsetSec: Float,
        totalAudioSec: Float,
        pcm: FloatArray? = null,
        sampleRate: Int = 22050
    ): JSONArray {
        val out = JSONArray()
        val words = splitCaptionWords(text)
        if (words.isEmpty()) return out

        val safeDur = if (totalAudioSec.isFinite()) totalAudioSec.coerceAtLeast(0.2f) else 1.0f
        val safeStart = if (startOffsetSec.isFinite()) startOffsetSec.coerceAtLeast(0f) else 0f
        var speechStart = safeStart
        var speechEnd = speechStart + safeDur
        var frameRms: FloatArray? = null
        val frameHopSec = 0.015f

        if (pcm != null && pcm.isNotEmpty() && sampleRate >= 8000) {
            val hop = max(1, (sampleRate * frameHopSec).toInt())
            val frameCount = (pcm.size + hop - 1) / hop
            val rmsArr = FloatArray(frameCount)
            var peak = 0f
            for (fi in 0 until frameCount) {
                val s0 = fi * hop
                val s1 = min(pcm.size, s0 + hop)
                var sq = 0f
                for (k in s0 until s1) {
                    val v = pcm[k]
                    if (v.isFinite()) sq += v * v
                }
                val r = sqrt((sq / max(1, s1 - s0)).coerceAtLeast(0f))
                rmsArr[fi] = r
                if (r > peak) peak = r
            }
            if (peak > 0.004f) {
                val thresh = max(peak * 0.065f, 0.0045f)
                var firstActive = 0
                while (firstActive < frameCount && rmsArr[firstActive] < thresh) firstActive++
                var lastActive = frameCount - 1
                while (lastActive > firstActive && rmsArr[lastActive] < thresh) lastActive--
                if (lastActive > firstActive + 2) {
                    val maxLead = (safeDur * 0.45f).coerceAtLeast(0f)
                    val leadTrim = (firstActive * frameHopSec).coerceIn(0f, maxLead)
                    val minTail = min(safeDur, leadTrim + 0.15f)
                    val tailEnd = ((lastActive + 1) * frameHopSec).coerceIn(minTail, safeDur)
                    speechStart = safeStart + leadTrim
                    speechEnd = safeStart + tailEnd
                    frameRms = rmsArr
                }
            }
        }

        val span = (speechEnd - speechStart).coerceAtLeast(0.18f)
        val speakWeights = FloatArray(words.size) { i -> wordSpeakWeight(words[i]) }
        val pauseWeights = FloatArray(words.size) { i ->
            if (i == words.lastIndex) 0f else wordPauseWeight(words[i])
        }
        val totalWeight = (speakWeights.sum() + pauseWeights.sum()).coerceAtLeast(1f)

        // Initial phonetic + punctuation weighted word boundaries
        val wordStarts = FloatArray(words.size)
        val wordEnds = FloatArray(words.size)
        var acc = speechStart
        for (i in words.indices) {
            val wDur = (speakWeights[i] / totalWeight) * span
            val pDur = (pauseWeights[i] / totalWeight) * span
            wordStarts[i] = acc
            wordEnds[i] = acc + wDur
            acc += wDur + pDur
        }
        wordEnds[words.lastIndex] = speechEnd

        // Snap internal boundaries slightly toward local RMS energy dips (real word gaps)
        val rms = frameRms
        if (rms != null && words.size > 1 && rms.size >= words.size * 3) {
            val minWordSec = (span / (words.size * 3.8f)).coerceIn(0.055f, 0.14f)
            val snapRadiusFrames = ((0.11f / frameHopSec).roundToInt()).coerceIn(2, 10)
            for (i in 1 until words.size) {
                val targetAbs = wordStarts[i]
                val targetRel = (targetAbs - safeStart).coerceAtLeast(0f)
                val centerF = (targetRel / frameHopSec).roundToInt().coerceIn(0, rms.lastIndex)
                val minBound = wordStarts[i - 1] + minWordSec
                val maxBound = wordEnds[i] - minWordSec
                if (!minBound.isFinite() || !maxBound.isFinite() || maxBound <= minBound) continue

                var bestF = centerF
                var bestScore = Float.MAX_VALUE
                val lo = max(0, centerF - snapRadiusFrames)
                val hi = min(rms.lastIndex, centerF + snapRadiusFrames)
                var maxLocal = 0.001f
                for (fi in lo..hi) if (rms[fi] > maxLocal) maxLocal = rms[fi]
                for (fi in lo..hi) {
                    val candAbs = safeStart + fi * frameHopSec
                    if (candAbs < minBound || candAbs > maxBound) continue
                    val energyNorm = rms[fi] / maxLocal
                    val distPenalty = abs(fi - centerF).toFloat() / max(1f, snapRadiusFrames.toFloat()) * 0.35f
                    val score = energyNorm + distPenalty
                    if (score < bestScore) {
                        bestScore = score
                        bestF = fi
                    }
                }
                val snappedAbs = (safeStart + bestF * frameHopSec).coerceIn(minBound, maxBound)
                val gap = (wordStarts[i] - wordEnds[i - 1]).coerceIn(0f, 0.18f)
                wordStarts[i] = snappedAbs
                wordEnds[i - 1] = max(wordStarts[i - 1] + minWordSec * 0.6f, snappedAbs - gap * 0.35f)
            }
        }

        for (i in words.indices) {
            val pair = JSONArray()
            val ws = if (wordStarts[i].isFinite()) wordStarts[i] else safeStart
            val we = if (wordEnds[i].isFinite()) wordEnds[i] else ws + 0.08f
            val s = ((ws * 1000f).roundToInt() / 1000f).coerceAtLeast(0f)
            val e = ((max(ws + 0.04f, we) * 1000f).roundToInt() / 1000f)
            pair.put(s.toDouble())
            pair.put(e.toDouble())
            out.put(pair)
        }
        return out
    }

    /**
     * Resolves the currently spoken word index using strict priority:
     * 1) Exact live Android TTS `onRangeStart` override
     * 2) Pre-computed RMS-aligned `word_timings` (from MP4 mixer or saved TTS WAV)
     * 3) Smart syllable + punctuation weighted timing over the shot duration
     */
    fun resolveActiveWordIndex(
        words: List<String>,
        text: String,
        localT: Float,
        dur: Float,
        shot: JSONObject,
        activeWordOverride: Int? = null,
        wordTimingsOverride: JSONArray? = null
    ): Int {
        if (words.isEmpty()) return 0
        if (activeWordOverride != null && activeWordOverride >= 0) {
            return activeWordOverride.coerceIn(0, words.lastIndex)
        }

        val savedText = shot.optString("word_timings_text")
        val savedTimings = shot.optJSONArray("word_timings")?.takeIf {
            it.length() == words.size && (savedText.isBlank() || savedText == text)
        }
        val timings = wordTimingsOverride?.takeIf { it.length() == words.size }
            ?: savedTimings
            ?: computeWordTimings(
                text = text,
                startOffsetSec = (dur * 0.05f).coerceIn(0.04f, 0.25f),
                totalAudioSec = (dur * 0.86f).coerceAtLeast(0.25f),
                pcm = null
            )

        if (timings.length() == words.size) {
            val firstPair = timings.optJSONArray(0)
            val firstStart = firstPair?.optDouble(0, 0.0)?.toFloat() ?: 0f
            if (localT < firstStart) return 0
            var candidate = 0
            for (i in 0 until timings.length()) {
                val pair = timings.optJSONArray(i) ?: continue
                val ws = pair.optDouble(0, 0.0).toFloat()
                val we = pair.optDouble(1, ws + 0.1).toFloat()
                if (localT in ws..we) return i
                if (localT >= ws) candidate = i
            }
            return candidate.coerceIn(0, words.lastIndex)
        }

        return ((localT / max(0.2f, dur)) * words.size).toInt().coerceIn(0, words.lastIndex)
    }

    fun exportSrt(proj: JSONObject): String {
        val shots = proj.optJSONArray("shots") ?: return ""
        val sb = StringBuilder()
        var acc = 0.0
        var cueNum = 1
        for (i in 0 until shots.length()) {
            val sh = shots.optJSONObject(i) ?: continue
            val dur = max(0.5, sh.optDouble("duration", 3.0))
            val txt = resolveCaptionText(proj, sh)
            if (txt.isNotEmpty()) {
                sb.append(cueNum++).append('\n')
                sb.append(fmtSrtTime(acc)).append(" --> ").append(fmtSrtTime(acc + dur - 0.05)).append('\n')
                sb.append(txt).append("\n\n")
            }
            acc += dur
        }
        return sb.toString()
    }

    private fun fmtSrtTime(sec: Double): String {
        val totalMs = (sec.coerceAtLeast(0.0) * 1000.0).roundToInt()
        val h = totalMs / 3_600_000
        val m = (totalMs % 3_600_000) / 60_000
        val s = (totalMs % 60_000) / 1000
        val ms = totalMs % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    fun parseColorSafe(raw: String?, fallback: Int): Int {
        if (raw.isNullOrBlank()) return fallback
        val s = raw.trim()
        return try {
            if (s.startsWith("rgba(", ignoreCase = true) || s.startsWith("rgb(", ignoreCase = true)) {
                val p = Pattern.compile("[\\d.]+").matcher(s)
                val nums = mutableListOf<Float>()
                while (p.find()) nums.add(p.group().toFloat())
                if (nums.size >= 3) {
                    val r = nums[0].toInt().coerceIn(0, 255)
                    val g = nums[1].toInt().coerceIn(0, 255)
                    val b = nums[2].toInt().coerceIn(0, 255)
                    val a = if (nums.size >= 4) (nums[3].coerceIn(0f, 1f) * 255f).toInt() else 255
                    Color.argb(a, r, g, b)
                } else fallback
            } else {
                val hex = if (s.startsWith("#") && s.length == 4) {
                    "#${s[1]}${s[1]}${s[2]}${s[2]}${s[3]}${s[3]}"
                } else s
                Color.parseColor(hex)
            }
        } catch (_: Exception) {
            fallback
        }
    }

    // Internal storage (zero 5MB localStorage ceiling!)
    fun saveAutosaveText(context: Context, payload: String) {
        try {
            File(context.filesDir, AUTOSAVE_FILE).writeText(payload)
        } catch (_: Throwable) {}
    }

    fun saveAutosave(context: Context, proj: JSONObject) {
        try {
            File(context.filesDir, AUTOSAVE_FILE).writeText(proj.toString())
        } catch (_: Throwable) {}
    }

    fun loadAutosave(context: Context): JSONObject? {
        return try {
            val f = File(context.filesDir, AUTOSAVE_FILE)
            if (!f.exists()) return null
            val obj = JSONObject(f.readText())
            if (obj.optJSONArray("shots")?.length() ?: 0 > 0) obj else null
        } catch (_: Throwable) {
            null
        }
    }

    fun loadLibrary(context: Context): List<SavedProjectItem> {
        return try {
            val f = File(context.filesDir, LIB_FILE)
            if (!f.exists()) return emptyList()
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SavedProjectItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    shotsCount = o.optInt("shots", 0),
                    savedAt = o.optLong("savedAt", 0L),
                    json = o.optString("data")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveLibrary(context: Context, items: List<SavedProjectItem>) {
        try {
            val arr = JSONArray()
            items.forEach {
                arr.put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("shots", it.shotsCount)
                    put("savedAt", it.savedAt); put("data", it.json)
                })
            }
            File(context.filesDir, LIB_FILE).writeText(arr.toString())
        } catch (_: Exception) {}
    }

    fun loadVault(context: Context): List<VaultItem> {
        return try {
            val f = File(context.filesDir, VAULT_FILE)
            if (!f.exists()) return emptyList()
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                VaultItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    kind = o.optString("kind", "actors"),
                    json = o.optString("json"),
                    savedAt = o.optLong("savedAt", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveVault(context: Context, items: List<VaultItem>) {
        try {
            val arr = JSONArray()
            items.forEach {
                arr.put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("kind", it.kind)
                    put("json", it.json); put("savedAt", it.savedAt)
                })
            }
            File(context.filesDir, VAULT_FILE).writeText(arr.toString())
        } catch (_: Exception) {}
    }

    fun loadCheckpoints(context: Context): List<SavedCheckpoint> {
        return try {
            val f = File(context.filesDir, CHECKPOINTS_FILE)
            if (!f.exists()) return emptyList()
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SavedCheckpoint(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    shotsCount = o.optInt("shots", 0),
                    savedAt = o.optLong("savedAt", 0L),
                    json = o.optString("data")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCheckpoints(context: Context, items: List<SavedCheckpoint>) {
        try {
            val arr = JSONArray()
            items.take(5).forEach {
                arr.put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("shots", it.shotsCount)
                    put("savedAt", it.savedAt); put("data", it.json)
                })
            }
            File(context.filesDir, CHECKPOINTS_FILE).writeText(arr.toString())
        } catch (_: Exception) {}
    }

    data class ShotTransitionSpec(
        val id: String,
        val icon: String,
        val label: String,
        val shortLabel: String,
        val hint: String
    )

    val SHOT_TRANSITIONS = listOf(
        ShotTransitionSpec("cut", "✂", "Cut", "Cut", "Instant hard cut"),
        ShotTransitionSpec("dissolve", "◐", "Dissolve", "Mix", "Smooth crossfade blend"),
        ShotTransitionSpec("fade_black", "⬛", "Fade Black", "Fade", "Dip through darkness"),
        ShotTransitionSpec("flash_white", "⚡", "Flash White", "Flash", "Bright shock / lightning cut"),
        ShotTransitionSpec("whip_left", "⇠", "Whip Left", "Whip L", "Fast motion-blur swipe left"),
        ShotTransitionSpec("whip_right", "⇢", "Whip Right", "Whip R", "Fast motion-blur swipe right"),
        ShotTransitionSpec("wipe_left", "◧", "Wipe Left", "Wipe L", "Curtain wipe from right"),
        ShotTransitionSpec("wipe_right", "◨", "Wipe Right", "Wipe R", "Curtain wipe from left"),
        ShotTransitionSpec("zoom_in", "⊕", "Zoom Smash", "Zoom", "Punch zoom into next shot"),
        ShotTransitionSpec("iris_wipe", "◎", "Iris Wipe", "Iris", "Classic cinema circle open"),
        ShotTransitionSpec("glitch_cut", "▤", "Glitch Cut", "Glitch", "Horror / tech RGB tear cut")
    )

    fun findTransitionSpec(id: String): ShotTransitionSpec {
        val clean = id.trim().ifBlank { "cut" }
        return SHOT_TRANSITIONS.firstOrNull { it.id == clean }
            ?: ShotTransitionSpec(clean, "✨", clean.replace('_', ' '), clean.take(6), "Custom transition")
    }
}
