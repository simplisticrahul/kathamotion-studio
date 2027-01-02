package com.kathamotion.studio.nativeapp.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Base64
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class StudioRenderer {

    private val inkColor = Color.parseColor("#0B0D12")
    private val imageCache = mutableMapOf<String, Bitmap>()
    private val fontCache = mutableMapOf<String, Typeface>()
    var customFontsDir: java.io.File? = null
    private var bgCacheBmp: Bitmap? = null
    private var bgCacheKey: String = ""
    private var bgCacheRev: Int = 0
    private var prevFrameBmp: Bitmap? = null
    private var prevFrameRev: Int = 0
    private var lastShotId: String? = null
    private var grainBmp: Bitmap? = null
    private var grainShader: BitmapShader? = null
    private val grainMatrix = Matrix()
    private val fxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fxPath = Path()
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun ensureGrainShader(): BitmapShader {
        grainShader?.let { return it }
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = Random(4207)
        for (i in pixels.indices) {
            // Subtle neutral monochrome 35mm speckle (zero harsh slabs or colored blotches)
            val v = rng.nextInt(-18, 19)
            val alpha = if (abs(v) < 4) 0 else min(16, (abs(v) * 0.85f).toInt())
            val lum = if (v >= 0) 255 else 0
            pixels[i] = Color.argb(alpha, lum, lum, lum)
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        grainBmp = bmp
        return BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also { grainShader = it }
    }

    fun invalidateBgCache() {
        bgCacheRev++
        bgCacheKey = ""
        prevFrameRev++
    }

    fun invalidatePrevFrame() {
        prevFrameRev++
    }

    fun invalidateFontCache() {
        fontCache.clear()
    }

    fun resolveCaptionTypeface(fontKey: String): Typeface {
        if (fontKey.isBlank() || fontKey == "default" || fontKey == "sans_bold") {
            return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        fontCache[fontKey]?.let { return it }
        val tf: Typeface = when {
            fontKey == "serif_bold" -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            fontKey == "mono_bold" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            fontKey == "condensed" -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
            fontKey == "casual" -> Typeface.create("casual", Typeface.NORMAL)
            fontKey.startsWith("custom:") -> {
                val safeName = fontKey.removePrefix("custom:").substringAfterLast('/').substringAfterLast('\\')
                val dir = customFontsDir
                val file = if (dir != null && safeName.isNotBlank()) java.io.File(dir, safeName) else null
                try {
                    if (file != null && file.exists() && file.length() > 100L) {
                        Typeface.createFromFile(file)
                    } else {
                        Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                } catch (_: Exception) {
                    Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
            }
            else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        fontCache[fontKey] = tf
        return tf
    }

    fun clearCaches() {
        bgCacheBmp?.recycle(); bgCacheBmp = null; bgCacheKey = ""
        prevFrameBmp?.recycle(); prevFrameBmp = null
        grainBmp?.recycle(); grainBmp = null; grainShader = null
        imageCache.values.forEach { it.recycle() }
        imageCache.clear()
        fontCache.clear()
    }

    private fun getBitmapForAsset(proj: JSONObject, key: String): Bitmap? {
        if (key.isBlank()) return null
        imageCache[key]?.let { if (!it.isRecycled) return it }
        val dataUrl = proj.optJSONObject("assets")?.optString(key)?.ifBlank { key } ?: key
        if (!dataUrl.startsWith("data:image/")) return null
        return try {
            val comma = dataUrl.indexOf(',')
            if (comma < 0) return null
            val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { imageCache[key] = it }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasAnimRecursive(el: JSONObject?): Boolean {
        if (el == null) return false
        if (el.has("anim") || el.optBoolean("pulse_glow", false)) return true
        if (el.has("template") && hasAnimRecursive(el.optJSONObject("template"))) return true
        return false
    }

    private data class CamState(
        val zoom: Float,
        val targetX: Float,
        val targetY: Float,
        val tiltRad: Float,
        val breathX: Float,
        val breathY: Float,
        val parallax: Float,
        val horizonShiftY: Float
    )

    private fun computeCamera(
        shot: JSONObject,
        localT: Float,
        prog: Float,
        w: Float,
        h: Float
    ): CamState {
        val cam = shot.optJSONObject("camera") ?: JSONObject()
        val shotType = cam.optString("shot_type", "wide")
        val baseZoom = when (shotType) {
            "extreme_close_up" -> 2.15f
            "close_up" -> 1.62f
            "medium" -> 1.24f
            "ots" -> 1.38f
            "insert_macro" -> 1.85f
            "establishing" -> 0.96f
            "top_down_reveal" -> 0.94f
            else -> 1.0f
        }
        val z0 = cam.optDouble("zoom0", 1.0).toFloat().coerceIn(0.5f, 3.0f)
        val z1 = cam.optDouble("zoom1", z0.toDouble()).toFloat().coerceIn(0.5f, 3.0f)
        val ease = when (cam.optString("zoom_ease", "linear")) {
            "ease_in_out" -> if (prog < 0.5f) 2 * prog * prog else 1 - (-2 * prog + 2).let { it * it } / 2f
            "ease_out", "whip_out" -> 1f - (1f - prog) * (1f - prog) * (1f - prog)
            "whip_in" -> prog * prog * prog
            "overshoot" -> { val c = 1.70158f; 1f + (c + 1f) * (prog - 1f) * (prog - 1f) * (prog - 1f) + c * (prog - 1f) * (prog - 1f) }
            "snap" -> min(1f, prog * 3.5f).let { 1f - (1f - it) * (1f - it) }
            else -> prog
        }
        val feel = cam.optString("cam_feel").ifBlank { cam.optString("shake_mode", "steady") }
        val zPulse = when (feel) {
            "heartbeat_zoom" -> sin(localT * 6.5f) * 0.035f
            "whip_zoom" -> if (prog < 0.25f) (1f - prog / 0.25f) * -0.18f else 0f
            "slow_push" -> prog * 0.08f
            else -> 0f
        }
        val zoom = (baseZoom * (z0 + (z1 - z0) * ease) + zPulse).coerceIn(0.55f, 3.4f)

        // Focus target actor
        val focusId = cam.optString("focus")
        val focusEndId = cam.optString("focus_end")
        val cast = shot.optJSONArray("cast") ?: JSONArray()
        fun findActorX(id: String): Float? {
            if (id.isBlank()) return null
            for (i in 0 until cast.length()) {
                val c = cast.optJSONObject(i) ?: continue
                if (c.optString("actor") == id) {
                    val x0 = c.optDouble("x", 0.5).toFloat()
                    val x1 = c.optDouble("x1", x0.toDouble()).toFloat()
                    return x0 + (x1 - x0) * prog
                }
            }
            return null
        }

        val fx0 = findActorX(focusId) ?: 0.5f
        val fx1 = if (focusEndId.isNotBlank()) (findActorX(focusEndId) ?: fx0) else fx0
        val cx0 = cam.optDouble("x0", 0.0).toFloat()
        val cx1 = cam.optDouble("x1", cx0.toDouble()).toFloat()
        val cy0 = cam.optDouble("y0", 0.0).toFloat()
        val cy1 = cam.optDouble("y1", cy0.toDouble()).toFloat()
        val panX = (cx0 + (cx1 - cx0) * ease) * (w / 1920f)
        val panY = (cy0 + (cy1 - cy0) * ease) * (h / 1080f)
        val targetX = (fx0 + (fx1 - fx0) * prog) * w + panX
        val baseY = when (shotType) {
            "extreme_close_up" -> 0.42f
            "close_up" -> 0.47f
            "medium", "ots" -> 0.52f
            "low_angle" -> 0.58f
            "high_angle" -> 0.44f
            else -> 0.50f
        }
        val targetY = baseY * h + panY

        val baseTilt = cam.optDouble("tilt", if (shotType == "dutch") -7.0 else 0.0).toFloat()
        val tiltRad = (baseTilt * PI / 180.0).toFloat()
        val shakeAmp = cam.optDouble("shake", 0.0).toFloat() * (w / 1280f)
        val breathX = when (feel) {
            "handheld" -> sin(localT * 1.9f) * 6f + cos(localT * 3.1f) * 3f
            "impact_shake" -> if (localT < 0.45f) sin(localT * 52f) * (1f - localT / 0.45f) * 18f else 0f
            "earthquake" -> sin(localT * 38f) * 9f + cos(localT * 49f) * 7f
            "run_bounce" -> sin(localT * 6.5f) * 4f
            else -> 0f
        } + (if (shakeAmp > 0f) sin(localT * 41f) * shakeAmp else 0f)
        val breathY = when (feel) {
            "handheld" -> cos(localT * 1.6f) * 5f
            "run_bounce" -> abs(sin(localT * 6.5f)) * 9f
            "impact_shake" -> if (localT < 0.45f) cos(localT * 44f) * (1f - localT / 0.45f) * 12f else 0f
            "earthquake" -> cos(localT * 43f) * 8f
            else -> 0f
        } + (if (shakeAmp > 0f) cos(localT * 37f) * shakeAmp * 0.7f else 0f)

        val horizonShift = when (shotType) {
            "low_angle" -> 60f
            "high_angle" -> -70f
            else -> 0f
        }
        return CamState(zoom, targetX, targetY, tiltRad, breathX, breathY, cam.optDouble("parallax", 0.55).toFloat(), horizonShift)
    }

    fun renderFrame(
        canvas: Canvas,
        w: Int,
        h: Int,
        proj: JSONObject,
        playTime: Float,
        isPlaying: Boolean,
        activeShotIdx: Int,
        selectedInstIdx: Int,
        showGizmos: Boolean,
        showCamBox: Boolean,
        showGuides: Boolean,
        showCaptions: Boolean,
        fastPreview: Boolean,
        suppressOverlays: Boolean,
        freezeSelectedAtStart: Boolean = false,
        lipSyncLevel: Float? = null,
        showOnionSkin: Boolean = false,
        showSafeZones: Boolean = false,
        snapGuideX: Float? = null,
        snapGuideY: Float? = null,
        selectedPropIdx: Int = -1,
        showPoseHandles: Boolean = false,
        activeWordOverride: Int? = null,
        wordTimingsOverride: JSONArray? = null
    ) {
        val timing = ProjectEngine.getShotAtTime(proj, playTime) ?: return
        val shot = timing.shot
        val localT = timing.localT
        val dur = max(0.5f, timing.duration)
        val prog = (localT / dur).coerceIn(0f, 1f)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val sx = wf / 1920f
        val sy = hf / 1080f

        val shotId = shot.optString("id", "shot_${timing.index}")
        val transIn = shot.optString("transition_in", "cut").ifBlank { "cut" }
        val transDur = shot.optDouble("transition_dur", 0.48).toFloat().coerceIn(0.15f, min(1.5f, dur * 0.85f))
        val shouldRenderTrans = transIn != "cut" && localT < transDur && (isPlaying || (!suppressOverlays && localT >= 0.025f))
        // Pre-render real previous-shot tail frame for seamless dissolve/wipe/whip/zoom/glitch transitions!
        if (shouldRenderTrans && timing.index > 0 && lastShotId != "TRANS_GUARD") {
            val prevShot = proj.optJSONArray("shots")?.optJSONObject(timing.index - 1)
            val prevId = prevShot?.optString("id", "shot_${timing.index - 1}")
            val snapKey = "$shotId|$prevId|$prevFrameRev"
            val needSnap = prevFrameBmp == null || prevFrameBmp!!.isRecycled || prevFrameBmp!!.width != w || prevFrameBmp!!.height != h || lastShotId != snapKey
            if (prevShot != null && needSnap && w <= 1920 && h <= 1920) {
                try {
                    val prevStart = ProjectEngine.getShotStartTime(proj, timing.index - 1)
                    val prevDur = max(0.5f, prevShot.optDouble("duration", 3.0).toFloat())
                    val snap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val sc = Canvas(snap)
                    val savedId = lastShotId
                    lastShotId = "TRANS_GUARD"
                    renderFrame(
                        sc, w, h, proj, prevStart + prevDur - 0.04f,
                        isPlaying = false, activeShotIdx = timing.index - 1, selectedInstIdx = -1,
                        showGizmos = false, showCamBox = false, showGuides = false,
                        showCaptions = false, fastPreview = true, suppressOverlays = true,
                        freezeSelectedAtStart = false, lipSyncLevel = 0f,
                        showOnionSkin = false, showSafeZones = false,
                        selectedPropIdx = -1, showPoseHandles = false
                    )
                    lastShotId = savedId
                    prevFrameBmp?.recycle()
                    prevFrameBmp = snap
                } catch (_: Throwable) { /* keep graceful fallback */ }
            }
            lastShotId = snapKey
        } else if (lastShotId != "TRANS_GUARD") {
            lastShotId = shotId
        }

        val pal = proj.optJSONObject("palettes")?.optJSONObject(shot.optString("palette")) ?: JSONObject()
        val scene = ProjectEngine.resolveSceneForShot(proj, shot)
        val cam = computeCamera(shot, localT, prog, wf, hf)
        val isGreen = proj.optJSONObject("meta")?.optBoolean("greenScreen", false) == true

        canvas.drawColor(if (isGreen) Color.parseColor("#00B140") else Color.parseColor("#05070C"))

        // =====================================================================
        // PLANE 1: BACKGROUND WORLD (2.5D parallax + static bitmap cache!)
        // =====================================================================
        if (!isGreen) {
            canvas.save()
            val bgZoom = max(1.04f, 1f + (cam.zoom - 1f) * cam.parallax)
            val bgTargetX = wf * 0.5f + (cam.targetX - wf * 0.5f) * cam.parallax
            val bgTargetY = hf * 0.5f + (cam.targetY - hf * 0.5f) * cam.parallax
            canvas.translate(wf * 0.5f + cam.breathX * 0.65f, hf * 0.5f + cam.breathY * 0.65f)
            if (cam.tiltRad != 0f) canvas.rotate((cam.tiltRad * 180f / PI).toFloat())
            canvas.scale(bgZoom, bgZoom)
            canvas.translate(-bgTargetX, -bgTargetY)

            val floorY = (scene.optDouble("floorY", 860.0).toFloat() + cam.horizonShiftY) * sy
            val bgArr = scene.optJSONArray("bg") ?: JSONArray()
            var hasAnimBg = false
            for (i in 0 until bgArr.length()) {
                if (hasAnimRecursive(bgArr.optJSONObject(i))) { hasAnimBg = true; break }
            }
            val key = "$bgCacheRev|${shot.optString("scene")}|${shot.optString("palette")}|${w}x$h|${cam.horizonShiftY.toInt()}|${bgArr.length()}"
            val canCache = !hasAnimBg && fastPreview && w <= 1600 && h <= 1600
            if (canCache && bgCacheKey == key && bgCacheBmp != null && !bgCacheBmp!!.isRecycled) {
                canvas.drawBitmap(bgCacheBmp!!, 0f, 0f, null)
            } else if (canCache) {
                bgCacheBmp?.recycle()
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val bc = Canvas(bmp)
                drawBackgroundLayers(bc, wf, hf, sx, sy, floorY, pal, scene, bgArr, proj, 0f, 0f)
                bgCacheBmp = bmp
                bgCacheKey = key
                canvas.drawBitmap(bmp, 0f, 0f, null)
            } else {
                drawBackgroundLayers(canvas, wf, hf, sx, sy, floorY, pal, scene, bgArr, proj, localT, prog)
            }

            // World extras (cars, birds, dog, crowd, clouds)
            drawWorldExtras(canvas, wf, hf, floorY, shot.optString("world_extras"), localT)
            canvas.restore()
        }

        // =====================================================================
        // PLANE 2: CHARACTER STAGE (Sharp camera framing, Z-sorted cast)
        // =====================================================================
        canvas.save()
        canvas.translate(wf * 0.5f + cam.breathX, hf * 0.5f + cam.breathY)
        if (cam.tiltRad != 0f) canvas.rotate((cam.tiltRad * 180f / PI).toFloat())
        canvas.scale(cam.zoom, cam.zoom)
        canvas.translate(-cam.targetX, -cam.targetY)

        val rimColor = ProjectEngine.parseColorSafe(
            shot.optString("rim_color").ifBlank { pal.optString("rimCool", "#7DD3FC") },
            Color.parseColor("#7DD3FC")
        )
        val rimSide = shot.optString("rim_side", "right")
        val wind = shot.optDouble("wind", 0.6).toFloat()

        // Previous-shot onion skin ghost for smooth blocking continuity across cuts
        if (showOnionSkin && !suppressOverlays && timing.index > 0) {
            val prevShot = proj.optJSONArray("shots")?.optJSONObject(timing.index - 1)
            val prevCast = prevShot?.optJSONArray("cast")
            if (prevShot != null && prevCast != null && prevCast.length() > 0) {
                val prevDur = max(0.5f, prevShot.optDouble("duration", 4.0).toFloat())
                val oLayer = canvas.saveLayerAlpha(null, 58)
                for (pi in 0 until prevCast.length()) {
                    val pInst = prevCast.optJSONObject(pi) ?: continue
                    if (pInst.optBoolean("hidden", false)) continue
                    drawActorInstance(
                        canvas, wf, hf, sx, sy, proj, prevShot, pInst,
                        prevDur, 1f, rimColor, rimSide, 0f,
                        isSelected = false,
                        freezeAtStart = false,
                        lipSyncLevel = 0f
                    )
                }
                canvas.restoreToCount(oLayer)
            }
        }

        // Z-Sorted stage props BEHIND actors
        PropsAndFxRenderer.drawShotProps(
            canvas, proj, shot, "behind", wf, hf, localT,
            selectedPropIdx = selectedPropIdx, showGizmos = showGizmos && !suppressOverlays, isPlaying = isPlaying,
            getAssetBitmap = ::getBitmapForAsset
        )

        val cast = shot.optJSONArray("cast") ?: JSONArray()
        val sortedCast = (0 until cast.length()).mapNotNull { idx ->
            cast.optJSONObject(idx)?.let { idx to it }
        }.sortedBy { it.second.optDouble("z", 0.0) }

        sortedCast.forEachIndexed { sortedIdx, (origIdx, inst) ->
            if (sortedIdx == sortedCast.size / 2) {
                PropsAndFxRenderer.drawShotProps(
                    canvas, proj, shot, "mid", wf, hf, localT,
                    selectedPropIdx = selectedPropIdx, showGizmos = showGizmos && !suppressOverlays, isPlaying = isPlaying,
                    getAssetBitmap = ::getBitmapForAsset
                )
            }
            if (inst.optBoolean("hidden", false)) return@forEachIndexed
            val isSel = !isPlaying && !suppressOverlays && showGizmos && timing.index == activeShotIdx && origIdx == selectedInstIdx
            val isFrozen = freezeSelectedAtStart && timing.index == activeShotIdx && origIdx == selectedInstIdx
            drawWalkDustPuffs(canvas, wf, hf, sx, sy, inst, localT, prog, isFrozen)
            drawActorInstance(
                canvas, wf, hf, sx, sy, proj, shot, inst,
                localT, prog, rimColor, rimSide, wind,
                isSelected = isSel,
                freezeAtStart = isFrozen,
                lipSyncLevel = lipSyncLevel
            )
            // Translucent END ghost silhouette when dragging the walk arrow handle
            if (isFrozen) {
                val a = getWalkArrowAnchor(inst)
                if (a[4] > 0.5f) {
                    val ghostInst = JSONObject(inst.toString()).apply {
                        put("x", a[2].toDouble())
                        put("y", a[3].toDouble())
                        put("x1", a[2].toDouble())
                        put("y1", a[3].toDouble())
                        put("walk_mode", "auto")
                        put("autoWalk", false)
                    }
                    val gLayer = canvas.saveLayerAlpha(null, 95)
                    drawActorInstance(
                        canvas, wf, hf, sx, sy, proj, shot, ghostInst,
                        localT, 1f, rimColor, rimSide, wind,
                        isSelected = false,
                        freezeAtStart = true,
                        lipSyncLevel = 0f
                    )
                    canvas.restoreToCount(gLayer)
                }
            }
        }

        // Render any bg[] primitives flagged z >= 1.0 IN FRONT of actors (e.g. saved steering wheels / dashboards / blankets)
        val bgForFg = scene.optJSONArray("bg") ?: JSONArray()
        val fgFromBg = (0 until bgForFg.length()).mapNotNull { bgForFg.optJSONObject(it) }
            .filter { it.optDouble("z", -1.0) >= 1.0 }
            .sortedBy { it.optDouble("z", 1.0) }
        fgFromBg.forEach { drawPrimitive(canvas, it, proj, localT, prog, sx, sy) }

        // Z-Sorted stage props IN FRONT of actors
        PropsAndFxRenderer.drawShotProps(
            canvas, proj, shot, "front", wf, hf, localT,
            selectedPropIdx = selectedPropIdx, showGizmos = showGizmos && !suppressOverlays, isPlaying = isPlaying,
            getAssetBitmap = ::getBitmapForAsset
        )

        // Foreground parallax layers + preset
        val fgArr = scene.optJSONArray("fg") ?: JSONArray()
        for (i in 0 until fgArr.length()) {
            drawPrimitive(canvas, fgArr.optJSONObject(i) ?: continue, proj, localT, prog, sx, sy)
        }

        // Smart view-aware steering wheel/column/dashboard & sleeping blanket overlays
        drawSmartVehicleAndBedOverlays(canvas, wf, hf, sx, sy, shot, localT, prog)

        drawFgPreset(canvas, wf, hf, shot.optString("fg_preset"), localT)
        // Grease-Pencil / Hand-Drawn FX overlay strokes in world stage coordinates
        PropsAndFxRenderer.drawFxStrokes(canvas, shot, wf, hf, prog, isPlaying)
        canvas.restore()

        // =====================================================================
        // PLANE 3: PRACTICAL LIGHTING, GRADES, ATMOSPHERE FX & OVERLAYS
        // =====================================================================
        if (!isGreen) {
            drawGradeAndVignette(canvas, wf, hf, shot, pal, localT, prog)
            drawAtmosphereFx(canvas, wf, hf, shot, localT, prog)
            drawLightEvents(canvas, wf, hf, shot, localT, prog)
            drawBeatFx(canvas, wf, hf, shot.optString("beat_fx"), localT, prog)
            drawFrameOverlay(canvas, wf, hf, shot.optString("frame_overlay"))
            drawStoryInsert(canvas, wf, hf, shot.optJSONObject("story_insert"), prog, isPlaying)
            drawComicSfx(canvas, wf, hf, shot.optJSONObject("comic_sfx"), localT, isPlaying)
        }

        // Title card
        drawTitleCard(canvas, wf, hf, shot.optJSONObject("title_card"), prog, isPlaying)

        // Subtle Rack-Focus Depth-of-Field Bokeh edge vignette on Close-Up / Macro shots
        val shotTypeNow = shot.optJSONObject("camera")?.optString("shot_type", "wide").orEmpty()
        if (!isGreen && shotTypeNow in setOf("close_up", "extreme_close_up", "insert_macro")) {
            val dofP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    wf * 0.5f, hf * 0.45f, max(wf, hf) * 0.62f,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(if (shotTypeNow == "extreme_close_up") 135 else 82, 6, 10, 18)),
                    floatArrayOf(0f, 0.56f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, wf, hf, dofP)
        }

        // Transitions in (opening transition_dur of shot) — REAL previous-frame compositing across all transitions!
        if (shouldRenderTrans && lastShotId != "TRANS_GUARD") {
            val tp = (localT / transDur).coerceIn(0f, 1f)
            val eTp = AnimationEnhancers.evalCubicBezier(tp, AnimationEnhancers.BezierCurve.EASE_IN_OUT)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val pBmp = prevFrameBmp?.takeIf { !it.isRecycled && it.width == w && it.height == h }
            val dst = RectF(0f, 0f, wf, hf)
            when (transIn) {
                "fade_black" -> { paint.color = Color.argb(((1f - eTp) * 255).toInt(), 0, 0, 0); canvas.drawRect(dst, paint) }
                "dissolve" -> {
                    if (pBmp != null) {
                        paint.alpha = ((1f - eTp) * 255).toInt()
                        canvas.drawBitmap(pBmp, null, dst, paint)
                    } else {
                        paint.color = Color.argb(((1f - eTp) * 165).toInt(), 11, 15, 24)
                        canvas.drawRect(dst, paint)
                    }
                }
                "whip_left" -> {
                    if (pBmp != null) {
                        canvas.save(); canvas.translate(-wf * eTp, 0f); canvas.drawBitmap(pBmp, null, dst, paint); canvas.restore()
                    }
                    val alpha = ((1f - tp) * 165).toInt()
                    paint.color = Color.argb(alpha, 9, 13, 22)
                    canvas.drawRect(0f, 0f, wf * (1f - eTp), hf, paint)
                    paint.color = Color.argb((alpha * 0.55f).toInt(), 255, 255, 255)
                    for (si in 0..8) canvas.drawRect(0f, si * hf / 9f, wf * (1f - eTp * 0.9f), si * hf / 9f + 5f, paint)
                }
                "whip_right" -> {
                    if (pBmp != null) {
                        canvas.save(); canvas.translate(wf * eTp, 0f); canvas.drawBitmap(pBmp, null, dst, paint); canvas.restore()
                    }
                    val alpha = ((1f - tp) * 165).toInt()
                    paint.color = Color.argb(alpha, 9, 13, 22)
                    canvas.drawRect(wf * eTp, 0f, wf, hf, paint)
                    paint.color = Color.argb((alpha * 0.55f).toInt(), 255, 255, 255)
                    for (si in 0..8) canvas.drawRect(wf * eTp * 0.9f, si * hf / 9f, wf, si * hf / 9f + 5f, paint)
                }
                "flash_white" -> { paint.color = Color.argb(((1f - tp) * 240).toInt(), 255, 255, 255); canvas.drawRect(dst, paint) }
                "wipe_left" -> {
                    if (pBmp != null) {
                        canvas.save(); canvas.clipRect(0f, 0f, wf * (1f - eTp), hf); canvas.drawBitmap(pBmp, null, dst, paint); canvas.restore()
                    } else {
                        paint.color = Color.BLACK; canvas.drawRect(0f, 0f, wf * (1f - eTp), hf, paint)
                    }
                }
                "wipe_right" -> {
                    if (pBmp != null) {
                        canvas.save(); canvas.clipRect(wf * eTp, 0f, wf, hf); canvas.drawBitmap(pBmp, null, dst, paint); canvas.restore()
                    } else {
                        paint.color = Color.BLACK; canvas.drawRect(wf * eTp, 0f, wf, hf, paint)
                    }
                }
                "zoom_in" -> {
                    val sc = 1f + eTp * 0.85f
                    if (pBmp != null) {
                        paint.alpha = ((1f - eTp) * 255).toInt()
                        canvas.save()
                        canvas.scale(sc, sc, wf * 0.5f, hf * 0.5f)
                        canvas.drawBitmap(pBmp, null, dst, paint)
                        canvas.restore()
                    }
                    val ringAlpha = ((1f - tp) * 90).toInt()
                    paint.alpha = 255
                    paint.color = Color.argb(ringAlpha, 255, 255, 255)
                    canvas.drawRect(dst, paint)
                }
                "iris_wipe" -> {
                    val r = eTp * max(wf, hf) * 0.78f
                    val path = Path().apply {
                        addRect(0f, 0f, wf, hf, Path.Direction.CW)
                        addCircle(wf * 0.5f, hf * 0.5f, max(1f, r), Path.Direction.CCW)
                    }
                    if (pBmp != null) {
                        canvas.save(); canvas.clipPath(path); canvas.drawBitmap(pBmp, null, dst, paint); canvas.restore()
                    } else {
                        paint.color = Color.BLACK; canvas.drawPath(path, paint)
                    }
                }
                "glitch_cut" -> {
                    val strength = 1f - tp
                    val slices = 7
                    val bandH = hf / slices
                    for (bi in 0 until slices) {
                        val y0 = bi * bandH
                        val y1 = y0 + bandH
                        val jitter = sin(tp * 42f + bi * 2.1f) * wf * 0.08f * strength
                        if (pBmp != null && strength > 0.12f) {
                            paint.alpha = (strength * 220).toInt().coerceIn(0, 255)
                            canvas.save()
                            canvas.clipRect(0f, y0, wf, y1)
                            canvas.translate(jitter, 0f)
                            canvas.drawBitmap(pBmp, null, dst, paint)
                            canvas.restore()
                        }
                        if (bi % 2 == 0) {
                            paint.alpha = (strength * 140).toInt().coerceIn(0, 255)
                            paint.color = if (bi % 4 == 0) Color.argb((strength * 150).toInt(), 34, 211, 238) else Color.argb((strength * 150).toInt(), 239, 68, 68)
                            canvas.drawRect(0f, y0 + bandH * 0.25f, wf, y0 + bandH * 0.42f, paint)
                        }
                    }
                }
            }
        }

        // Letterbox bars
        val fxArr = shot.optJSONArray("fx")
        if (!isGreen && hasFx(fxArr, "letterbox") && wf > hf) {
            val barH = hf * 0.085f
            val bp = Paint().apply { color = Color.BLACK }
            canvas.drawRect(0f, 0f, wf, barH, bp)
            canvas.drawRect(0f, hf - barH, wf, hf, bp)
        }

        // Channel Watermark / Logo overlay
        drawWatermark(canvas, wf, hf, proj)

        // Karaoke subtitles (narrated TTS text by default, toggleable via meta.subtitle.useNarratedText)
        if (showCaptions) {
            val cap = ProjectEngine.resolveCaptionText(proj, shot)
            if (cap.isNotEmpty()) {
                drawSubtitles(canvas, wf, hf, proj, shot, cap, localT, dur, activeWordOverride, wordTimingsOverride)
            }
        }

        // Editor gizmos, snap alignment lines, Pose Mode pins & safe-zone guides (never baked into thumbnails or MP4!)
        if (!suppressOverlays) {
            if (snapGuideX != null || snapGuideY != null) {
                drawSnapGuides(canvas, wf, hf, snapGuideX, snapGuideY)
            }
            if (!isPlaying && timing.index == activeShotIdx) {
                drawWalkPathArrow(canvas, wf, hf, shot, selectedInstIdx, showGizmos, cam, prog, freezeSelectedAtStart)
                if (showPoseHandles && selectedInstIdx >= 0) {
                    drawPoseHandles(canvas, wf, hf, proj, shot, selectedInstIdx, cam, prog)
                }
            }
            if (!isPlaying && showCamBox && timing.index == activeShotIdx) {
                drawCamBoxGizmo(canvas, wf, hf, shot)
            }
            if (showGuides) drawSafeGuides(canvas, wf, hf)
            if (showSafeZones) drawSocialSafeZones(canvas, wf, hf)
        }
    }

    private fun hasFx(arr: JSONArray?, name: String): Boolean {
        if (arr == null) return false
        for (i in 0 until arr.length()) if (arr.optString(i) == name) return true
        return false
    }

    private fun drawBackgroundLayers(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        sx: Float,
        sy: Float,
        floorY: Float,
        pal: JSONObject,
        scene: JSONObject,
        bgArr: JSONArray,
        proj: JSONObject,
        localT: Float,
        prog: Float
    ) {
        val skyArr = pal.optJSONArray("sky")
        val skyColors = if (skyArr != null && skyArr.length() >= 2) {
            IntArray(skyArr.length()) { ProjectEngine.parseColorSafe(skyArr.optString(it), Color.parseColor("#0B1324")) }
        } else intArrayOf(Color.parseColor("#070B14"), Color.parseColor("#1E304A"))
        val skyPaint = Paint().apply {
            shader = LinearGradient(0f, -hf * 0.4f, 0f, max(1f, floorY), skyColors, null, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(-wf * 0.6f, -hf * 0.6f, wf * 1.6f, max(floorY, hf * 0.5f), skyPaint)

        val flArr = scene.optJSONArray("floorGrad")
        val flColors = if (flArr != null && flArr.length() >= 2) {
            IntArray(flArr.length()) { ProjectEngine.parseColorSafe(flArr.optString(it), Color.parseColor("#1D2026")) }
        } else intArrayOf(Color.parseColor("#1D2026"), Color.parseColor("#0D1016"))
        val flPaint = Paint().apply {
            shader = LinearGradient(0f, floorY, 0f, hf * 1.5f, flColors, null, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(-wf * 0.6f, floorY, wf * 1.6f, hf * 1.6f, flPaint)

        val bgImgKey = scene.optString("bgImage")
        if (bgImgKey.isNotBlank()) {
            getBitmapForAsset(proj, bgImgKey)?.let { bmp ->
                val p = Paint(Paint.FILTER_BITMAP_FLAG)
                val alpha = scene.optDouble("bgImageAlpha", 1.0).toFloat().coerceIn(0.05f, 1f)
                p.alpha = (alpha * 255).toInt()
                val scale = max(wf / bmp.width, hf / bmp.height)
                val dw = bmp.width * scale
                val dh = bmp.height * scale
                canvas.drawBitmap(bmp, null, RectF((wf - dw) * 0.5f, (hf - dh) * 0.5f, (wf + dw) * 0.5f, (hf + dh) * 0.5f), p)
            }
        }

        for (i in 0 until bgArr.length()) {
            val el = bgArr.optJSONObject(i) ?: continue
            if (el.optDouble("z", -1.0) >= 1.0) continue
            drawPrimitive(canvas, el, proj, localT, prog, sx, sy)
        }
    }

    private fun drawPrimitive(
        canvas: Canvas,
        el: JSONObject,
        proj: JSONObject,
        localT: Float,
        prog: Float,
        sx: Float,
        sy: Float
    ) {
        val type = el.optString("type")
        if (type == "repeat") {
            val count = el.optInt("count", 4).coerceIn(1, 60)
            val startX = el.optDouble("startX", 0.0).toFloat()
            val stepX = el.optDouble("stepX", 100.0).toFloat()
            val varY = el.optDouble("varY", 0.0).toFloat()
            val tmpl = el.optJSONObject("template") ?: return
            val anim = el.optJSONObject("anim")
            val isRain = anim?.optString("prop") == "rain"
            val speed = anim?.optDouble("speed", 640.0)?.toFloat() ?: 640f
            for (i in 0 until count) {
                canvas.save()
                val ox = startX + i * stepX
                val oy = if (isRain) ((localT * speed + i * 137f) % 1200f) - 100f else if (varY > 0f) (i * 53f) % varY else 0f
                canvas.translate(ox * sx, oy * sy)
                drawPrimitive(canvas, tmpl, proj, localT, prog, sx, sy)
                canvas.restore()
            }
            return
        }

        var alpha = el.optDouble("alpha", 1.0).toFloat().coerceIn(0f, 1f)
        val anim = el.optJSONObject("anim")
        if (anim != null) {
            val ap = anim.optString("prop")
            val freq = anim.optDouble("freq", 5.0).toFloat()
            val amp = anim.optDouble("amp", 0.06).toFloat()
            if (ap == "alpha" || ap == "flicker") {
                alpha = (alpha + sin(localT * freq) * amp).coerceIn(0.05f, 1f)
            }
        }
        val fillStr = el.optString("fill")
        val gradArr = el.optJSONArray("grad")
        val strokeStr = el.optString("stroke")
        val lw = el.optDouble("lw", 0.0).toFloat() * sx

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = ProjectEngine.parseColorSafe(strokeStr, inkColor)
            this.strokeWidth = max(1f, lw)
            this.alpha = (alpha * 255).toInt()
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }

        when (type) {
            "rect", "round_rect" -> {
                val x = el.optDouble("x", 0.0).toFloat() * sx
                val y = el.optDouble("y", 0.0).toFloat() * sy
                val rw = el.optDouble("w", 100.0).toFloat() * sx
                val rh = el.optDouble("h", 100.0).toFloat() * sy
                val r = if (type == "round_rect") el.optDouble("r", 10.0).toFloat() * sx else 0f
                val rect = RectF(x, y, x + rw, y + rh)
                if (gradArr != null && gradArr.length() >= 2) {
                    val cols = IntArray(gradArr.length()) { ProjectEngine.parseColorSafe(gradArr.optString(it), Color.DKGRAY) }
                    fillPaint.shader = LinearGradient(x, y, x, y + rh, cols, null, Shader.TileMode.CLAMP)
                    fillPaint.alpha = (alpha * 255).toInt()
                    canvas.drawRoundRect(rect, r, r, fillPaint)
                } else if (fillStr.isNotBlank()) {
                    fillPaint.color = ProjectEngine.parseColorSafe(fillStr, Color.DKGRAY)
                    fillPaint.alpha = (alpha * 255).toInt()
                    canvas.drawRoundRect(rect, r, r, fillPaint)
                }
                if (strokeStr.isNotBlank() && lw > 0f) canvas.drawRoundRect(rect, r, r, strokePaint)
            }
            "circle" -> {
                val cx = el.optDouble("x", 0.0).toFloat() * sx
                val cy = el.optDouble("y", 0.0).toFloat() * sy
                val r = el.optDouble("r", 20.0).toFloat() * min(sx, sy)
                if (fillStr.isNotBlank()) {
                    fillPaint.color = ProjectEngine.parseColorSafe(fillStr, Color.WHITE)
                    fillPaint.alpha = (alpha * 255).toInt()
                    canvas.drawCircle(cx, cy, r, fillPaint)
                }
                if (strokeStr.isNotBlank() && lw > 0f) canvas.drawCircle(cx, cy, r, strokePaint)
            }
            "ellipse" -> {
                val cx = el.optDouble("x", 0.0).toFloat() * sx
                val cy = el.optDouble("y", 0.0).toFloat() * sy
                val rx = el.optDouble("rx", 40.0).toFloat() * sx
                val ry = el.optDouble("ry", 16.0).toFloat() * sy
                val rect = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
                if (fillStr.isNotBlank()) {
                    fillPaint.color = ProjectEngine.parseColorSafe(fillStr, Color.BLACK)
                    fillPaint.alpha = (alpha * 255).toInt()
                    canvas.drawOval(rect, fillPaint)
                }
                if (strokeStr.isNotBlank() && lw > 0f) canvas.drawOval(rect, strokePaint)
            }
            "glow" -> {
                val cx = el.optDouble("x", 0.0).toFloat() * sx
                val cy = el.optDouble("y", 0.0).toFloat() * sy
                val r = max(4f, el.optDouble("r", 160.0).toFloat() * min(sx, sy))
                val c = ProjectEngine.parseColorSafe(el.optString("color", fillStr.ifBlank { "#F6C86E" }), Color.YELLOW)
                val centerCol = Color.argb((alpha * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))
                val edgeCol = Color.argb(0, Color.red(c), Color.green(c), Color.blue(c))
                fillPaint.shader = RadialGradient(cx, cy, r, centerCol, edgeCol, Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, cy, r, fillPaint)
            }
            "poly" -> {
                val pts = el.optJSONArray("pts") ?: return
                if (pts.length() < 2) return
                val path = Path()
                for (i in 0 until pts.length()) {
                    val pt = pts.optJSONArray(i) ?: continue
                    val px = pt.optDouble(0, 0.0).toFloat() * sx
                    val py = pt.optDouble(1, 0.0).toFloat() * sy
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                if (fillStr.isNotBlank()) {
                    fillPaint.color = ProjectEngine.parseColorSafe(fillStr, Color.DKGRAY)
                    fillPaint.alpha = (alpha * 255).toInt()
                    canvas.drawPath(path, fillPaint)
                }
                if (strokeStr.isNotBlank() && lw > 0f) canvas.drawPath(path, strokePaint)
            }
            "line", "dashed_line" -> {
                val x1 = el.optDouble("x1", 0.0).toFloat() * sx
                val y1 = el.optDouble("y1", 0.0).toFloat() * sy
                val x2 = el.optDouble("x2", 100.0).toFloat() * sx
                val y2 = el.optDouble("y2", 100.0).toFloat() * sy
                if (type == "dashed_line") strokePaint.pathEffect = DashPathEffect(floatArrayOf(22f * sx, 16f * sx), 0f)
                strokePaint.strokeWidth = max(1f, el.optDouble("lw", 3.0).toFloat() * sx)
                canvas.drawLine(x1, y1, x2, y2, strokePaint)
            }
            "path" -> {
                val d = el.optString("d")
                if (d.isBlank()) return
                val path = parseSvgPath(d, sx, sy)
                if (fillStr.isNotBlank()) {
                    fillPaint.color = ProjectEngine.parseColorSafe(fillStr, Color.DKGRAY)
                    fillPaint.alpha = (alpha * 255).toInt()
                    canvas.drawPath(path, fillPaint)
                }
                if (strokeStr.isNotBlank() && lw > 0f) canvas.drawPath(path, strokePaint)
            }
            "text" -> {
                val x = el.optDouble("x", 0.0).toFloat() * sx
                val y = el.optDouble("y", 0.0).toFloat() * sy
                val sz = el.optDouble("size", 28.0).toFloat() * sx
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ProjectEngine.parseColorSafe(el.optString("color", "#FFFFFF"), Color.WHITE)
                    textSize = max(8f, sz)
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    this.alpha = (alpha * 255).toInt()
                }
                canvas.drawText(el.optString("text"), x, y, tp)
            }
            "image" -> {
                val k = el.optString("asset").ifBlank { el.optString("key") }
                getBitmapForAsset(proj, k)?.let { bmp ->
                    val x = el.optDouble("x", 0.0).toFloat() * sx
                    val y = el.optDouble("y", 0.0).toFloat() * sy
                    val rw = el.optDouble("w", 200.0).toFloat() * sx
                    val rh = el.optDouble("h", 200.0).toFloat() * sy
                    val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = (alpha * 255).toInt() }
                    canvas.drawBitmap(bmp, null, RectF(x, y, x + rw, y + rh), p)
                }
            }
        }
    }

    private fun drawWalkDustPuffs(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        sx: Float,
        sy: Float,
        inst: JSONObject,
        localT: Float,
        prog: Float,
        isFrozen: Boolean
    ) {
        if (isFrozen) return
        val x0 = inst.optDouble("x", 0.5).toFloat()
        val x1 = inst.optDouble("x1", x0.toDouble()).toFloat()
        val y0 = inst.optDouble("y", 0.83).toFloat()
        val y1 = inst.optDouble("y1", y0.toDouble()).toFloat()
        val dist = kotlin.math.hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
        val walkMode = inst.optString("walk_mode", "auto")
        val autoWalk = inst.optBoolean("autoWalk", true)
        if (!autoWalk || (dist < 0.02f && walkMode != "toward" && walkMode != "away")) return
        val cx = (x0 + (x1 - x0) * prog) * wf
        val cy = (y0 + (y1 - y0) * prog) * hf
        val dir = if (x1 >= x0) -1f else 1f
        val sc = min(sx, sy) * 1.9f
        fxPaint.shader = null
        fxPaint.style = Paint.Style.FILL
        for (i in 0..3) {
            val age = ((localT * 3.8f + i * 0.25f) % 1f)
            val px = cx + dir * (10f + age * 42f + i * 6f) * sc
            val py = cy - (2f + age * 14f) * sc
            val rad = (4f + age * 10f) * sc
            fxPaint.color = Color.argb(((1f - age) * 78f).toInt(), 214, 206, 188)
            canvas.drawCircle(px, py, rad, fxPaint)
        }
    }

    private fun drawActorInstance(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        sx: Float,
        sy: Float,
        proj: JSONObject,
        shot: JSONObject,
        inst: JSONObject,
        localT: Float,
        prog: Float,
        rimColor: Int,
        rimSide: String,
        wind: Float,
        isSelected: Boolean,
        freezeAtStart: Boolean = false,
        lipSyncLevel: Float? = null
    ) {
        CharacterRenderer.drawActor(
            canvas = canvas,
            wf = wf,
            hf = hf,
            sx = sx,
            sy = sy,
            proj = proj,
            shot = shot,
            inst = inst,
            localT = localT,
            prog = prog,
            rimColor = rimColor,
            rimSide = rimSide,
            windAmt = wind,
            isSelected = isSelected,
            drawVectorItem = { c, el ->
                drawPrimitive(c, el, proj, localT, prog, 1f, 1f)
            },
            freezeAtStart = freezeAtStart,
            lipSyncLevel = lipSyncLevel
        )

        // Speech / Thought / Shout Bubble
        val bubble = inst.optString("bubble")
        val bTxt = inst.optString("bubble_text")
        if (bubble.isNotBlank() && bTxt.isNotBlank()) {
            val x0 = inst.optDouble("x", 0.5).toFloat()
            val x1 = inst.optDouble("x1", x0.toDouble()).toFloat()
            val y0 = inst.optDouble("y", 0.83).toFloat()
            val y1 = inst.optDouble("y1", y0.toDouble()).toFloat()
            val px = (x0 + (x1 - x0) * prog) * wf
            val py = (y0 + (y1 - y0) * prog) * hf
            val rig = proj.optJSONObject("actors")?.optJSONObject(inst.optString("actor"))
            val sc = (rig?.optDouble("scale", 1.0)?.toFloat() ?: 1f) * (min(sx, sy) * 2.02f)
            drawBubble(canvas, px, py - 310f * sc, bTxt, bubble, min(sx, sy))
        }
    }

    /**
     * Smart view-aware foreground overlays for Vehicle Interiors & Bed Scenes:
     * - Front / 3/4 / Back view inside car_interior_drive (or driving_seat / driving_car):
     *   draws twin glowing gauges, steering column & 3-spoke steering wheel aligned directly to the driver!
     * - Side view (`view == "side"` or `ots`/`medium` angle in car_interior_drive):
     *   draws side-profile dashboard cowl, instrument hood, angled steering column, tilted steering wheel
     *   rim directly in the driver's hands, AND diagonal seatbelt — mirrored automatically to `facing`!
     * - Any actor with `sleeping_bed` / `sleep_front` / `sleep_back` / `sleep_nightmare`:
     *   drapes a shaded duvet/blanket with folded white sheet cleanly OVER torso/legs so head rests on pillow.
     */
    private fun drawSmartVehicleAndBedOverlays(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        sx: Float,
        sy: Float,
        shot: JSONObject,
        localT: Float,
        prog: Float
    ) {
        val sceneName = shot.optString("scene").lowercase()
        val shotType = shot.optJSONObject("camera")?.optString("shot_type", "wide").orEmpty().lowercase()
        val isCarScene = sceneName.contains("car") || sceneName.contains("vehicle") || sceneName.contains("drive")
        val isBusScene = sceneName.contains("bus")
        val isBedScene = sceneName.contains("bed") || sceneName.contains("hospital") || sceneName.contains("sleep")
        val cast = shot.optJSONArray("cast") ?: return

        val u = min(sx, sy) * 1.0f
        val ink = Color.parseColor("#070A10")
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }

        // Find primary driver actor (driving_seat / driving_car OR rightmost actor in car scene)
        var driver: JSONObject? = null
        for (i in 0 until cast.length()) {
            val c = cast.optJSONObject(i) ?: continue
            if (c.optBoolean("hidden", false)) continue
            val m = c.optString("motion").lowercase()
            val spPose = c.optString("special_pose").lowercase()
            if (spPose == "driving_seat" || m.contains("driving") || m.contains("drive")) {
                driver = c; break
            }
        }
        if (driver == null && isCarScene && cast.length() > 0) {
            // In Indian RHD front view, default driver is the rightmost visible actor (or only actor)
            driver = (0 until cast.length())
                .mapNotNull { cast.optJSONObject(it) }
                .filter { !it.optBoolean("hidden", false) }
                .maxByOrNull { it.optDouble("x", 0.5) }
        }

        if (driver != null && (isCarScene || isBusScene || driver.optString("special_pose") == "driving_seat" || driver.optString("motion").lowercase().contains("driving"))) {
            val dx0 = driver.optDouble("x", 0.72).toFloat()
            val dx1 = driver.optDouble("x1", dx0.toDouble()).toFloat()
            val dy0 = driver.optDouble("y", 0.82).toFloat()
            val dy1 = driver.optDouble("y1", dy0.toDouble()).toFloat()
            val wx = (dx0 + (dx1 - dx0) * prog) * wf
            val wy = (dy0 + (dy1 - dy0) * prog) * hf
            val view = driver.optString("view", "three_quarter").lowercase()
            val facing = if (driver.optInt("facing", 1) < 0) -1f else 1f
            val isSideView = view == "side" || (isCarScene && (shotType == "ots" || shotType == "medium"))
            val steerTurn = sin(localT * 1.4f) * 8f

            if (isSideView) {
                // SIDE-VIEW: Steering wheel + angled column + dashboard cowl + seatbelt aligned directly to driver's facing!
                canvas.save()
                canvas.translate(wx, wy)
                canvas.scale(facing, 1f)

                val colBaseX = 248f * u
                val colBaseY = -125f * u
                val hubX = 148f * u
                val hubY = -205f * u

                // Side instrument cowl behind steering wheel
                fp.color = Color.parseColor("#0F172A")
                val cowl = Path().apply {
                    moveTo(205f * u, -245f * u)
                    quadTo(285f * u, -252f * u, 320f * u, -175f * u)
                    lineTo(320f * u, 40f * u)
                    lineTo(200f * u, 40f * u)
                    close()
                }
                canvas.drawPath(cowl, fp)
                sp.color = Color.parseColor("#334155"); sp.strokeWidth = 4f * u
                canvas.drawPath(cowl, sp)

                // Glowing blue/amber speedometer edge visible to driver
                fp.color = Color.argb(110, 56, 189, 248)
                canvas.drawCircle(216f * u, -214f * u, 16f * u, fp)
                sp.color = Color.parseColor("#38BDF8"); sp.strokeWidth = 3f * u
                canvas.drawArc(RectF(204f * u, -228f * u, 228f * u, -200f * u), 120f, 180f, false, sp)

                // Diagonal steering column
                sp.color = Color.parseColor("#1E293B"); sp.strokeWidth = 24f * u
                canvas.drawLine(colBaseX, colBaseY, hubX, hubY, sp)
                sp.color = Color.parseColor("#070A10"); sp.strokeWidth = 4f * u
                canvas.drawLine(colBaseX, colBaseY - 12f * u, hubX, hubY - 12f * u, sp)

                // Tilted side-profile steering wheel rim RIGHT at driver's hands!
                canvas.save()
                canvas.translate(hubX, hubY)
                canvas.rotate(-26f + steerTurn * 0.35f)
                sp.color = Color.parseColor("#0F172A"); sp.strokeWidth = 22f * u
                canvas.drawOval(RectF(-28f * u, -96f * u, 28f * u, 96f * u), sp)
                sp.color = Color.parseColor("#475569"); sp.strokeWidth = 6f * u
                canvas.drawOval(RectF(-28f * u, -96f * u, 28f * u, 96f * u), sp)
                // Side hub + spoke
                fp.color = Color.parseColor("#1F2937")
                canvas.drawRoundRect(RectF(-20f * u, -28f * u, 20f * u, 28f * u), 8f * u, 8f * u, fp)
                sp.color = ink; sp.strokeWidth = 3f * u
                canvas.drawRoundRect(RectF(-20f * u, -28f * u, 20f * u, 28f * u), 8f * u, 8f * u, sp)
                canvas.restore()

                // Diagonal seatbelt strap across driver chest
                sp.color = Color.argb(215, 30, 41, 59); sp.strokeWidth = 14f * u
                canvas.drawLine(-58f * u, -268f * u, 28f * u, -88f * u, sp)
                sp.color = Color.parseColor("#475569"); sp.strokeWidth = 2.2f * u
                canvas.drawLine(-58f * u, -268f * u, 28f * u, -88f * u, sp)

                canvas.restore()
            } else {
                // FRONT / 3-4 / BACK VIEW: Twin glowing gauges + steering column + 3-spoke wheel centered directly on driver!
                val hubX = wx
                val hubY = wy - 140f * u
                canvas.save()
                // Speedometer / RPM glowing binnacle behind wheel
                fp.color = Color.parseColor("#0B111E")
                canvas.drawRoundRect(RectF(hubX - 155f * u, hubY - 122f * u, hubX + 155f * u, hubY - 2f * u), 22f * u, 22f * u, fp)
                sp.color = Color.parseColor("#334155"); sp.strokeWidth = 4f * u
                canvas.drawRoundRect(RectF(hubX - 155f * u, hubY - 122f * u, hubX + 155f * u, hubY - 2f * u), 22f * u, 22f * u, sp)
                // Speedometer (left)
                fp.color = Color.parseColor("#0F172A")
                canvas.drawCircle(hubX - 72f * u, hubY - 62f * u, 42f * u, fp)
                sp.color = Color.parseColor("#38BDF8"); sp.strokeWidth = 3.5f * u
                canvas.drawCircle(hubX - 72f * u, hubY - 62f * u, 42f * u, sp)
                sp.color = Color.parseColor("#EF4444"); sp.strokeWidth = 3.5f * u
                canvas.drawLine(hubX - 72f * u, hubY - 62f * u, hubX - 44f * u, hubY - 86f * u, sp)
                // RPM gauge (right)
                fp.color = Color.parseColor("#0F172A")
                canvas.drawCircle(hubX + 72f * u, hubY - 62f * u, 42f * u, fp)
                sp.color = Color.parseColor("#F59E0B"); sp.strokeWidth = 3.5f * u
                canvas.drawCircle(hubX + 72f * u, hubY - 62f * u, 42f * u, sp)
                sp.color = Color.parseColor("#EF4444"); sp.strokeWidth = 3.5f * u
                canvas.drawLine(hubX + 72f * u, hubY - 62f * u, hubX + 100f * u, hubY - 76f * u, sp)

                // Steering column
                fp.color = Color.parseColor("#111827")
                canvas.drawRect(RectF(hubX - 28f * u, hubY + 12f * u, hubX + 28f * u, hubY + 155f * u), fp)

                // Steering wheel (3-spoke, turning subtly with road motion!)
                canvas.translate(hubX, hubY)
                canvas.rotate(steerTurn)
                val wr = 112f * u
                sp.color = Color.parseColor("#0A0F1A"); sp.strokeWidth = 26f * u
                canvas.drawCircle(0f, 0f, wr, sp)
                sp.color = Color.parseColor("#334155"); sp.strokeWidth = 7f * u
                canvas.drawCircle(0f, 0f, wr, sp)
                // Top center marker band
                sp.color = Color.parseColor("#EF4444"); sp.strokeWidth = 10f * u
                canvas.drawArc(RectF(-wr, -wr, wr, wr), -98f, 16f, false, sp)
                // 3 sculpted spokes
                sp.color = Color.parseColor("#1F2937"); sp.strokeWidth = 20f * u
                canvas.drawLine(-wr + 10f * u, 0f, wr - 10f * u, 0f, sp)
                canvas.drawLine(0f, 0f, 0f, wr - 10f * u, sp)
                // Airbag hub
                fp.color = Color.parseColor("#1E293B")
                canvas.drawCircle(0f, 0f, 38f * u, fp)
                sp.color = ink; sp.strokeWidth = 4f * u
                canvas.drawCircle(0f, 0f, 38f * u, sp)
                fp.color = Color.parseColor("#94A3B8")
                canvas.drawCircle(0f, 0f, 10f * u, fp)
                canvas.restore()
            }
        }

        // Cozy draped blanket OVER any sleeping actor (only if the scene doesn't already provide an explicit fg[] blanket!)
        val hasFgBlanket = (shot.optString("scene").lowercase().let { it.contains("bedroom") || it.contains("hospital") })
        if (!hasFgBlanket) {
            for (i in 0 until cast.length()) {
                val c = cast.optJSONObject(i) ?: continue
                if (c.optBoolean("hidden", false)) continue
                val spPose = c.optString("special_pose").lowercase()
                val m = c.optString("motion").lowercase()
                if (spPose == "sleeping_bed" || m.startsWith("sleep")) {
                    val sxN = c.optDouble("x", 0.5).toFloat() * wf
                    val syN = c.optDouble("y", 0.80).toFloat() * hf
                    val bCol = if (isBedScene && sceneName.contains("hospital")) Color.parseColor("#7DD3FC") else Color.parseColor("#4338CA")
                    val bStroke = if (isBedScene && sceneName.contains("hospital")) Color.parseColor("#0369A1") else Color.parseColor("#1E1B4B")
                    // Draped duvet body covering chest -> feet while leaving head & pillow clear!
                    fp.color = bCol
                    val bRect = RectF(sxN - 102f * u, syN - 118f * u, sxN + 258f * u, syN - 22f * u)
                    canvas.drawRoundRect(bRect, 26f * u, 26f * u, fp)
                    sp.color = bStroke; sp.strokeWidth = 4.5f * u
                    canvas.drawRoundRect(bRect, 26f * u, 26f * u, sp)
                    // Folded crisp white top sheet cuff
                    fp.color = Color.parseColor("#F1F5F9")
                    val cuff = RectF(sxN - 110f * u, syN - 120f * u, sxN - 66f * u, syN - 22f * u)
                    canvas.drawRoundRect(cuff, 14f * u, 14f * u, fp)
                    sp.color = Color.parseColor("#94A3B8"); sp.strokeWidth = 3f * u
                    canvas.drawRoundRect(cuff, 14f * u, 14f * u, sp)
                }
            }
        }
    }

    private fun drawWorldExtras(canvas: Canvas, wf: Float, hf: Float, floorY: Float, mode: String, localT: Float) {
        if (mode.isBlank()) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (mode) {
            "flying_birds" -> {
                p.style = Paint.Style.STROKE; p.color = Color.argb(200, 15, 23, 42); p.strokeWidth = 2.5f
                for (i in 0..6) {
                    val bx = ((localT * (60f + (i % 3) * 18f) + i * 210f) % (wf + 140f)) - 70f
                    val by = hf * (0.14f + (i % 4) * 0.055f) + sin(localT * 3f + i) * 8f
                    val flap = sin(localT * 9f + i * 1.3f) * 8f
                    val path = Path().apply {
                        moveTo(bx - 12f, by + flap); quadTo(bx - 4f, by - 5f, bx, by)
                        quadTo(bx + 4f, by - 5f, bx + 12f, by + flap)
                    }
                    canvas.drawPath(path, p)
                }
            }
            "drifting_clouds" -> {
                p.style = Paint.Style.FILL; p.color = Color.argb(32, 226, 232, 240)
                for (i in 0..4) {
                    val cx = ((localT * (14f + i * 4f) + i * 320f) % (wf + 320f)) - 160f
                    val cy = hf * (0.12f + (i % 3) * 0.08f)
                    canvas.drawOval(RectF(cx - 100f, cy - 26f, cx + 100f, cy + 26f), p)
                }
            }
            "passing_cars" -> {
                for (ci in 0..1) {
                    val dir = if (ci == 0) 1f else -1f
                    val cx = if (dir > 0) ((localT * 260f + 200f) % (wf + 380f)) - 190f else wf + 190f - ((localT * 210f + 420f) % (wf + 380f))
                    val cy = floorY + (if (ci == 0) 12f else -10f)
                    canvas.save(); canvas.translate(cx, cy); canvas.scale(dir, 1f)
                    p.style = Paint.Style.FILL; p.color = Color.parseColor("#111827")
                    canvas.drawRoundRect(RectF(-68f, -34f, 68f, 0f), 10f, 10f, p)
                    p.color = Color.parseColor("#FEF08A"); canvas.drawRect(60f, -20f, 68f, -13f, p)
                    p.color = Color.parseColor("#EF4444"); canvas.drawRect(-68f, -20f, -62f, -13f, p)
                    canvas.restore()
                }
            }
            "crowd_walkers" -> {
                p.style = Paint.Style.FILL; p.color = Color.argb(120, 15, 23, 42)
                for (wi in 0..4) {
                    val wx = ((localT * (40f + wi * 8f) + wi * 280f) % (wf + 140f)) - 70f
                    val wy = floorY - 4f
                    canvas.drawCircle(wx, wy - 96f, 10f, p)
                    canvas.drawRoundRect(RectF(wx - 12f, wy - 84f, wx + 12f, wy - 38f), 8f, 8f, p)
                    canvas.drawRect(wx - 9f, wy - 40f, wx - 2f, wy, p)
                    canvas.drawRect(wx + 2f, wy - 40f, wx + 9f, wy, p)
                }
            }
            "stray_dog" -> {
                val dx = ((localT * 58f + wf * 0.2f) % (wf + 160f)) - 80f
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#292524")
                canvas.drawOval(RectF(dx - 20f, floorY - 26f, dx + 20f, floorY - 10f), p)
                canvas.drawCircle(dx + 20f, floorY - 26f, 8f, p)
            }
        }
    }

    private fun drawGradeAndVignette(canvas: Canvas, wf: Float, hf: Float, shot: JSONObject, pal: JSONObject, localT: Float, prog: Float) {
        val gradeCol = when (shot.optString("grade")) {
            "motion_comic_teal_amber" -> Color.argb(28, 14, 116, 144)
            "warm_amber_intimate", "warm_storybook" -> Color.argb(28, 245, 158, 11)
            "golden_hour" -> Color.argb(38, 251, 146, 60)
            "midnight_thriller" -> Color.argb(46, 15, 23, 42)
            "sterile_cold" -> Color.argb(30, 56, 189, 248)
            "flashback_sepia" -> Color.argb(48, 146, 64, 14)
            "noir" -> Color.argb(72, 10, 10, 12)
            else -> ProjectEngine.parseColorSafe(pal.optString("tint"), 0)
        }
        if (Color.alpha(gradeCol) > 0) canvas.drawColor(gradeCol)

        val vig = shot.optDouble("vignette", pal.optDouble("vignette", 0.36)).toFloat().coerceIn(0f, 0.85f)
        if (vig > 0.05f) {
            val vp = Paint().apply {
                shader = RadialGradient(
                    wf * 0.5f, hf * 0.5f, max(wf, hf) * 0.72f,
                    Color.TRANSPARENT, Color.argb((vig * 235).toInt(), 0, 0, 0),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, wf, hf, vp)
        }
    }

    private fun drawAtmosphereFx(canvas: Canvas, wf: Float, hf: Float, shot: JSONObject, localT: Float, prog: Float) {
        val fx = shot.optJSONArray("fx") ?: return
        val density = shot.optDouble("fx_density", 1.0).toFloat().coerceIn(0.3f, 2.5f)
        val fxWind = shot.optDouble("fx_wind", shot.optDouble("wind", 0.6)).toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (fi in 0 until fx.length()) {
            when (fx.optString(fi)) {
                "rain" -> {
                    p.style = Paint.Style.STROKE; p.color = Color.argb(120, 186, 230, 253); p.strokeWidth = 1.6f
                    val cnt = (48 * density).toInt()
                    for (i in 0..cnt) {
                        val rx = ((i * 97f + localT * (60f + fxWind * 90f)) % (wf + 80f)) - 40f
                        val ry = ((i * 73f + localT * 760f) % (hf + 60f)) - 30f
                        canvas.drawLine(rx, ry, rx - 8f * fxWind, ry + 24f, p)
                    }
                    p.style = Paint.Style.FILL
                }
                "fog" -> {
                    p.shader = LinearGradient(0f, hf * 0.55f, 0f, hf, Color.TRANSPARENT, Color.argb((85 * min(1.5f, density)).toInt(), 203, 213, 225), Shader.TileMode.CLAMP)
                    canvas.drawRect(0f, hf * 0.55f, wf, hf, p); p.shader = null
                }
                "heat_haze" -> {
                    val a = (22 + sin(localT * 4f) * 10).toInt().coerceIn(8, 40)
                    canvas.drawColor(Color.argb(a, 251, 146, 60))
                }
                "dust_motes" -> {
                    p.style = Paint.Style.FILL; p.color = Color.argb(120, 254, 243, 199)
                    val cnt = (20 * density).toInt()
                    for (i in 0..cnt) {
                        val x = ((i * 173f + localT * 14f) % wf)
                        val y = ((i * 97f + sin(localT * 0.9f + i) * 18f) % hf)
                        canvas.drawCircle(x, y, 1.5f + (i % 3), p)
                    }
                }
                "fireflies" -> {
                    val cnt = (14 * density).toInt()
                    for (i in 0..cnt) {
                        val x = (i * 211f + sin(localT * 0.8f + i) * 35f) % wf
                        val y = (i * 127f + cos(localT * 0.7f + i) * 28f) % hf
                        val a = ((sin(localT * 3.5f + i) * 0.5f + 0.5f) * 200).toInt()
                        p.color = Color.argb(a, 253, 224, 71)
                        canvas.drawCircle(x, y, 3.2f, p)
                    }
                }
                "snow" -> {
                    p.color = Color.argb(190, 241, 245, 249)
                    val cnt = (32 * density).toInt()
                    for (i in 0..cnt) {
                        val x = ((i * 89f + sin(localT + i) * 20f + localT * fxWind * 25f) % wf)
                        val y = ((i * 71f + localT * (60f + (i % 4) * 18f)) % hf)
                        canvas.drawCircle(x, y, 2f + (i % 2), p)
                    }
                }
                "petals" -> {
                    p.color = Color.argb(180, 251, 182, 206)
                    val cnt = (14 * density).toInt()
                    for (i in 0..cnt) {
                        val x = ((i * 149f + localT * (42f + fxWind * 24f)) % wf)
                        val y = ((i * 113f + localT * 52f) % hf)
                        canvas.drawOval(RectF(x - 4f, y - 2.5f, x + 4f, y + 2.5f), p)
                    }
                }
                "sunbeams" -> {
                    p.color = Color.argb(24, 254, 240, 138)
                    val path = Path().apply {
                        moveTo(wf * 0.15f, 0f); lineTo(wf * 0.34f, 0f)
                        lineTo(wf * 0.72f, hf); lineTo(wf * 0.42f, hf); close()
                    }
                    canvas.drawPath(path, p)
                }
                "film_grain" -> {
                    val shader = ensureGrainShader()
                    val frameIdx = (localT * 12f).toInt()
                    val jx = ((frameIdx * 53) % 128).toFloat()
                    val jy = ((frameIdx * 97) % 128).toFloat()
                    val grainScale = (min(wf, hf) / 360f).coerceIn(1f, 2.5f)
                    grainMatrix.reset()
                    grainMatrix.setScale(grainScale, grainScale)
                    grainMatrix.postTranslate(jx, jy)
                    shader.setLocalMatrix(grainMatrix)
                    fxPaint.style = Paint.Style.FILL
                    fxPaint.shader = shader
                    fxPaint.isFilterBitmap = false
                    fxPaint.alpha = (180 * density.coerceIn(0.4f, 1.35f)).toInt().coerceIn(80, 220)
                    canvas.drawRect(0f, 0f, wf, hf, fxPaint)
                    fxPaint.shader = null
                    fxPaint.isFilterBitmap = true
                    fxPaint.alpha = 255
                }
                "speed_lines" -> {
                    p.style = Paint.Style.STROKE; p.color = Color.argb(70, 255, 255, 255); p.strokeWidth = 2f
                    val cx = wf * 0.5f; val cy = hf * 0.5f
                    val maxR = max(wf, hf) * 0.7f
                    for (i in 0..23) {
                        val ang = (i / 24.0) * 2 * PI + (localT * 0.5f)
                        canvas.drawLine(
                            cx + cos(ang).toFloat() * maxR * 0.48f, cy + sin(ang).toFloat() * maxR * 0.48f,
                            cx + cos(ang).toFloat() * maxR, cy + sin(ang).toFloat() * maxR, p
                        )
                    }
                }
                "lens_flare" -> {
                    val sx = wf * (0.72f + sin(localT * 0.35f) * 0.04f)
                    val sy = hf * 0.22f
                    fxPaint.style = Paint.Style.FILL
                    fxPaint.alpha = 255
                    fxPaint.shader = RadialGradient(sx, sy, wf * 0.22f, Color.argb(85, 254, 243, 199), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    canvas.drawCircle(sx, sy, wf * 0.22f, fxPaint)
                    fxPaint.shader = null
                    // Anamorphic streak + subtle bokeh ghosts along diagonal axis
                    fxPaint.color = Color.argb(46, 253, 224, 71)
                    canvas.drawOval(RectF(sx - wf * 0.26f, sy - hf * 0.012f, sx + wf * 0.26f, sy + hf * 0.012f), fxPaint)
                    val dx = wf * 0.5f - sx; val dy = hf * 0.5f - sy
                    listOf(0.55f to 22f, 1.05f to 34f, 1.45f to 16f).forEachIndexed { gi, (t, r) ->
                        fxPaint.color = if (gi % 2 == 0) Color.argb(38, 125, 211, 252) else Color.argb(34, 251, 191, 36)
                        canvas.drawCircle(sx + dx * t, sy + dy * t, r * min(wf, hf) / 720f, fxPaint)
                    }
                }
                "wet_reflections" -> {
                    val floorTop = hf * 0.78f
                    fxPaint.style = Paint.Style.FILL
                    fxPaint.alpha = 255
                    fxPaint.shader = LinearGradient(0f, floorTop, 0f, hf, Color.argb(18, 148, 224, 255), Color.argb(92, 14, 116, 144), Shader.TileMode.CLAMP)
                    canvas.drawRect(0f, floorTop, wf, hf, fxPaint)
                    fxPaint.shader = null
                    // Shimmering puddle ripple bands
                    fxPaint.style = Paint.Style.STROKE; fxPaint.strokeWidth = 1.6f
                    for (ri in 0..8) {
                        val ry = floorTop + (ri / 8f) * (hf - floorTop)
                        val rx = ((ri * 197f + sin(localT * 1.9f + ri) * 28f) % wf)
                        fxPaint.color = Color.argb(48, 186, 230, 253)
                        canvas.drawLine(rx - 44f, ry, rx + 44f, ry, fxPaint)
                    }
                }
                "lightning" -> {
                    val cycle = (localT % 3.6f)
                    if (cycle < 0.24f) {
                        val flash = if (cycle < 0.08f) 1f else if (cycle < 0.14f) 0.35f else 0.72f * (1f - (cycle - 0.14f) / 0.10f)
                        fxPaint.style = Paint.Style.FILL; fxPaint.shader = null
                        fxPaint.color = Color.argb((flash * 145).toInt(), 224, 242, 254)
                        canvas.drawRect(0f, 0f, wf, hf, fxPaint)
                        // Jagged bolt silhouette
                        fxPath.reset()
                        val bx0 = wf * (0.28f + ((localT / 3.6f).toInt() % 3) * 0.22f)
                        fxPath.moveTo(bx0, 0f)
                        fxPath.lineTo(bx0 - wf * 0.03f, hf * 0.18f)
                        fxPath.lineTo(bx0 + wf * 0.025f, hf * 0.28f)
                        fxPath.lineTo(bx0 - wf * 0.045f, hf * 0.48f)
                        fxPath.lineTo(bx0 + wf * 0.015f, hf * 0.62f)
                        fxPaint.style = Paint.Style.STROKE
                        fxPaint.color = Color.argb((flash * 240).toInt(), 255, 255, 255)
                        fxPaint.strokeWidth = 4.2f
                        canvas.drawPath(fxPath, fxPaint)
                    }
                }
            }
        }
        val bloom = shot.optDouble("bloom", 0.0).toFloat().coerceIn(0f, 1f)
        if (bloom > 0.08f) {
            fxPaint.style = Paint.Style.FILL; fxPaint.alpha = 255
            fxPaint.shader = RadialGradient(wf * 0.5f, hf * 0.35f, max(wf, hf) * 0.65f, Color.argb((bloom * 48).toInt(), 255, 247, 237), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, wf, hf, fxPaint)
            fxPaint.shader = null
        }
    }

    private fun drawLightEvents(canvas: Canvas, wf: Float, hf: Float, shot: JSONObject, localT: Float, prog: Float) {
        when (shot.optString("light_event")) {
            "lightning_flash" -> {
                if ((localT in 0.1f..0.24f) || (localT in 1.8f..1.92f)) {
                    canvas.drawColor(Color.argb(150, 224, 242, 254))
                }
            }
            "headlight_sweep" -> {
                val lx = (prog * 1.4f - 0.2f) * wf
                val gp = Paint().apply {
                    shader = RadialGradient(lx, hf * 0.55f, wf * 0.42f, Color.argb(115, 254, 249, 195), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, wf, hf, gp)
            }
            "flicker_cut" -> {
                if (sin(localT * 29f) > 0.75f) canvas.drawColor(Color.argb(110, 0, 0, 0))
            }
            "sun_flare_swell" -> {
                val a = (sin(prog * PI).toFloat() * 85).toInt()
                canvas.drawColor(Color.argb(a, 254, 215, 170))
            }
            "cold_mist_burst" -> {
                val a = ((1f - prog) * 90).toInt()
                canvas.drawColor(Color.argb(a, 207, 250, 254))
            }
        }
        when (shot.optString("practical_light")) {
            "spotlight" -> {
                val p = Paint().apply {
                    shader = RadialGradient(wf * 0.5f, hf * 0.42f, max(wf, hf) * 0.42f, Color.TRANSPARENT, Color.argb(175, 0, 0, 0), Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, wf, hf, p)
            }
            "fire_flicker" -> {
                val a = (28 + sin(localT * 17f) * 14).toInt().coerceIn(8, 60)
                val p = Paint().apply {
                    shader = RadialGradient(wf * 0.25f, hf * 0.82f, wf * 0.42f, Color.argb(a, 249, 115, 22), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, wf, hf, p)
            }
            "police_flash" -> {
                val red = sin(localT * 14f) > 0
                val p = Paint().apply {
                    shader = RadialGradient(wf * 0.22f, hf * 0.32f, wf * 0.45f, Color.argb(55, if (red) 239 else 59, if (red) 68 else 130, if (red) 68 else 246), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, wf, hf, p)
            }
            "tv_glow" -> {
                val a = (32 + sin(localT * 9f) * 12).toInt().coerceIn(10, 55)
                val p = Paint().apply {
                    shader = RadialGradient(wf * 0.72f, hf * 0.60f, wf * 0.38f, Color.argb(a, 56, 189, 248), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, wf, hf, p)
            }
        }
    }

    private fun drawBeatFx(canvas: Canvas, wf: Float, hf: Float, bf: String, localT: Float, prog: Float) {
        if (bf.isBlank()) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (bf) {
            "shock_cutin" -> {
                p.style = Paint.Style.STROKE; p.color = Color.argb(120, 254, 240, 138); p.strokeWidth = 3f
                val cx = wf * 0.5f; val cy = hf * 0.5f
                val rMax = max(wf, hf) * 0.75f
                for (i in 0..17) {
                    val a = i * 20.0 * PI / 180.0
                    canvas.drawLine(cx + cos(a).toFloat() * rMax * 0.45f, cy + sin(a).toFloat() * rMax * 0.45f, cx + cos(a).toFloat() * rMax, cy + sin(a).toFloat() * rMax, p)
                }
            }
            "romantic_bokeh" -> {
                for (i in 0..10) {
                    val bx = (i * 193f + sin(localT + i) * 20f) % wf
                    val by = (i * 131f + cos(localT * 0.7f + i) * 16f) % hf
                    p.color = Color.argb(38, 251, 113, 133)
                    canvas.drawCircle(bx, by, 18f + (i % 4) * 12f, p)
                }
            }
            "memory_dream" -> {
                p.shader = RadialGradient(wf * 0.5f, hf * 0.5f, max(wf, hf) * 0.65f, Color.TRANSPARENT, Color.argb(135, 254, 243, 199), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, p)
            }
            "tension_pulse" -> {
                val a = ((sin(localT * 7f) * 0.5f + 0.5f) * 95).toInt()
                p.shader = RadialGradient(wf * 0.5f, hf * 0.5f, max(wf, hf) * 0.68f, Color.TRANSPARENT, Color.argb(a, 185, 28, 28), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, wf, hf, p)
            }
        }
    }

    private fun drawFgPreset(canvas: Canvas, wf: Float, hf: Float, preset: String, localT: Float) {
        if (preset.isBlank()) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 8, 11, 18) }
        when (preset) {
            "indoor_table" -> canvas.drawRect(-wf * 0.2f, hf * 0.87f, wf * 1.2f, hf * 1.2f, p)
            "tree_branches" -> {
                val sway = sin(localT * 1.4f) * 6f
                canvas.drawOval(RectF(-wf * 0.14f + sway, -hf * 0.08f, wf * 0.24f + sway, hf * 0.24f), p)
                canvas.drawOval(RectF(wf * 0.78f - sway, -hf * 0.08f, wf * 1.16f - sway, hf * 0.26f), p)
            }
            "curtain_frame" -> {
                p.color = Color.argb(215, 24, 18, 30)
                canvas.drawRect(-wf * 0.1f, -hf * 0.1f, wf * 0.13f, hf * 1.1f, p)
                canvas.drawRect(wf * 0.87f, -hf * 0.1f, wf * 1.1f, hf * 1.1f, p)
            }
            "city_railing" -> {
                p.strokeWidth = 10f; p.style = Paint.Style.STROKE
                canvas.drawLine(-wf * 0.1f, hf * 0.83f, wf * 1.1f, hf * 0.83f, p)
                for (i in -1..12) canvas.drawLine(i * wf / 10f, hf * 0.83f, i * wf / 10f, hf * 1.1f, p)
            }
            "crowd_shoulders" -> {
                p.color = Color.argb(190, 9, 12, 18)
                canvas.drawOval(RectF(-wf * 0.08f, hf * 0.78f, wf * 0.24f, hf * 1.18f), p)
                canvas.drawOval(RectF(wf * 0.76f, hf * 0.80f, wf * 1.08f, hf * 1.18f), p)
            }
            "desk_monitor" -> {
                p.color = Color.argb(220, 15, 23, 42)
                canvas.drawRoundRect(RectF(wf * 0.72f, hf * 0.56f, wf * 0.98f, hf * 0.94f), 14f, 14f, p)
            }
        }
    }

    private fun drawFrameOverlay(canvas: Canvas, wf: Float, hf: Float, ov: String) {
        if (ov.isBlank()) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (ov) {
            "car_windshield" -> {
                p.color = Color.argb(230, 8, 10, 15)
                canvas.drawRect(0f, hf * 0.78f, wf, hf, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 14f; p.color = Color.parseColor("#1F2937")
                canvas.drawCircle(wf * 0.30f, hf * 0.90f, hf * 0.14f, p)
            }
            "car_backseat_pov" -> {
                p.color = Color.argb(235, 6, 8, 13)
                canvas.drawOval(RectF(-wf * 0.06f, hf * 0.45f, wf * 0.28f, hf * 1.15f), p)
                canvas.drawOval(RectF(wf * 0.72f, hf * 0.45f, wf * 1.06f, hf * 1.15f), p)
                canvas.drawRect(0f, hf * 0.88f, wf, hf, p)
            }
            "side_mirror" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 16f; p.color = Color.parseColor("#1E293B")
                canvas.drawRoundRect(RectF(wf * 0.56f, hf * 0.24f, wf * 0.94f, hf * 0.76f), 42f, 42f, p)
            }
            "first_person_walk" -> {
                p.color = Color.argb(180, 5, 7, 12)
                canvas.drawRect(0f, 0f, wf, hf * 0.09f, p)
                canvas.drawRect(0f, hf * 0.91f, wf, hf, p)
            }
            "phone_screen" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 22f; p.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(wf * 0.26f, hf * 0.05f, wf * 0.74f, hf * 0.95f), 28f, 28f, p)
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(wf * 0.43f, hf * 0.05f, wf * 0.57f, hf * 0.095f), 10f, 10f, p)
            }
            "doorway_peek" -> {
                p.style = Paint.Style.FILL; p.color = Color.argb(225, 5, 7, 12)
                canvas.drawRect(0f, 0f, wf * 0.24f, hf, p)
                canvas.drawRect(wf * 0.76f, 0f, wf, hf, p)
            }
            "window_frame" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 22f; p.color = Color.parseColor("#1E293B")
                canvas.drawRect(wf * 0.08f, hf * 0.08f, wf * 0.92f, hf * 0.92f, p)
                canvas.drawLine(wf * 0.5f, hf * 0.08f, wf * 0.5f, hf * 0.92f, p)
            }
        }
    }

    private fun drawWatermark(canvas: Canvas, wf: Float, hf: Float, proj: JSONObject) {
        val wm = proj.optJSONObject("meta")?.optJSONObject("watermark") ?: return
        val key = wm.optString("asset")
        if (key.isBlank()) return
        val bmp = getBitmapForAsset(proj, key) ?: return
        val pos = wm.optString("pos", "top_right")
        val alpha = wm.optDouble("alpha", 0.75).toFloat().coerceIn(0.1f, 1f)
        val sizeMul = wm.optDouble("size", 1.0).toFloat().coerceIn(0.4f, 2.2f)
        val marginFrac = wm.optDouble("margin", 0.03).toFloat().coerceIn(0.01f, 0.12f)
        val size = min(wf, hf) * 0.11f * sizeMul
        val ratio = bmp.width.toFloat() / max(1, bmp.height).toFloat()
        val dw = size * ratio
        val dh = size
        val pad = min(wf, hf) * marginFrac
        val x = if (pos.endsWith("left")) pad else wf - dw - pad
        val y = if (pos.startsWith("top")) pad else hf - dh - pad
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = (alpha * 255).toInt() }
        canvas.drawBitmap(bmp, null, RectF(x, y, x + dw, y + dh), p)
    }

    private fun drawStoryInsert(canvas: Canvas, wf: Float, hf: Float, ins: JSONObject?, prog: Float, isPlaying: Boolean) {
        if (ins == null) return
        val type = ins.optString("type")
        if (type.isBlank()) return
        val pw = min(320f, wf * 0.34f)
        val ph = min(340f, hf * 0.65f)
        val px = wf - pw - wf * 0.04f
        val py = (hf - ph) * 0.42f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.parseColor("#0B141A")
        canvas.drawRoundRect(RectF(px, py, px + pw, py + ph), 18f, 18f, p)
        p.style = Paint.Style.STROKE; p.color = Color.parseColor("#334155"); p.strokeWidth = 3f
        canvas.drawRoundRect(RectF(px, py, px + pw, py + ph), 18f, 18f, p)

        p.style = Paint.Style.FILL; p.color = if (type == "breaking_news") Color.parseColor("#DC2626") else Color.parseColor("#1F2C34")
        canvas.drawRoundRect(RectF(px + 2f, py + 2f, px + pw - 2f, py + 44f), 14f, 14f, p)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15f; isFakeBoldText = true }
        canvas.drawText(ins.optString("title", type.uppercase()), px + 14f, py + 28f, tp)

        val lines = ins.optString("body").split("|").map { it.trim() }.filter { it.isNotEmpty() }
        var ly = py + 72f
        lines.forEachIndexed { idx, line ->
            if (isPlaying && prog < idx.toFloat() / max(1, lines.size) * 0.7f) return@forEachIndexed
            p.color = if (idx % 2 == 0) Color.parseColor("#1E293B") else Color.parseColor("#065F46")
            canvas.drawRoundRect(RectF(px + 12f, ly - 18f, px + pw - 12f, ly + 12f), 10f, 10f, p)
            tp.textSize = 13f; tp.isFakeBoldText = false
            canvas.drawText(line.take(36), px + 20f, ly + 1f, tp)
            ly += 40f
        }
    }

    private fun drawBubble(canvas: Canvas, cx: Float, cy: Float, text: String, style: String, scale: Float) {
        val fs = max(12f, 18f * scale)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B0D12"); textSize = fs; textAlign = Paint.Align.CENTER; isFakeBoldText = style == "shout" }
        val tw = tp.measureText(text).coerceAtLeast(60f)
        val rect = RectF(cx - tw * 0.5f - 16f, cy - fs - 10f, cx + tw * 0.5f + 16f, cy + 12f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (style == "shout") Color.parseColor("#FEF08A") else Color.WHITE }
        canvas.drawRoundRect(rect, 14f, 14f, bp)
        bp.style = Paint.Style.STROKE; bp.color = inkColor; bp.strokeWidth = 2.4f
        canvas.drawRoundRect(rect, 14f, 14f, bp)
        canvas.drawText(text, cx, cy, tp)
    }

    private fun drawComicSfx(canvas: Canvas, wf: Float, hf: Float, sfx: JSONObject?, localT: Float, isPlaying: Boolean) {
        val txt = sfx?.optString("text")?.trim().orEmpty()
        if (txt.isEmpty()) return
        val at = sfx?.optDouble("at", 0.2)?.toFloat() ?: 0.2f
        if (isPlaying && (localT < at || localT > at + 1.4f)) return
        canvas.save()
        canvas.translate(wf * 0.5f, hf * 0.24f)
        canvas.rotate(-8f)
        val fs = min(wf, hf) * 0.08f
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fs; textAlign = Paint.Align.CENTER; isFakeBoldText = true; style = Paint.Style.STROKE; strokeWidth = 10f; color = inkColor
        }
        canvas.drawText(txt, 0f, 0f, sp)
        sp.style = Paint.Style.FILL; sp.color = Color.parseColor("#FACC15")
        canvas.drawText(txt, 0f, 0f, sp)
        canvas.restore()
    }

    private fun drawTitleCard(canvas: Canvas, wf: Float, hf: Float, tc: JSONObject?, prog: Float, isPlaying: Boolean) {
        val txt = tc?.optString("text")?.trim().orEmpty()
        if (txt.isEmpty()) return
        val style = tc?.optString("style", "center") ?: "center"
        val sub = tc?.optString("sub")?.trim().orEmpty()
        val cy = if (style == "lower_third") hf * 0.78f else hf * 0.48f
        if (style == "center" || style == "end_card" || style == "outro") {
            canvas.drawColor(Color.argb(120, 9, 12, 18))
        }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A"); textSize = min(wf, hf) * (if (style == "lower_third") 0.045f else 0.07f)
            textAlign = Paint.Align.CENTER; isFakeBoldText = true
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
        }
        canvas.drawText(txt, wf * 0.5f, cy, tp)
        if (sub.isNotEmpty()) {
            tp.color = Color.parseColor("#E2E8F0"); tp.textSize *= 0.48f; tp.isFakeBoldText = false
            canvas.drawText(sub, wf * 0.5f, cy + tp.textSize * 1.6f, tp)
        }
    }

    private fun drawSubtitles(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        proj: JSONObject,
        shot: JSONObject,
        text: String,
        localT: Float,
        dur: Float,
        activeWordOverride: Int? = null,
        wordTimingsOverride: JSONArray? = null
    ) {
        val subMeta = proj.optJSONObject("meta")?.optJSONObject("subtitle")
        val sizeMul = subMeta?.optDouble("size", 1.0)?.toFloat() ?: 1.0f
        val pos = subMeta?.optString("pos", "bottom") ?: "bottom"
        val theme = subMeta?.optString("theme", "classic") ?: "classic"
        val karaoke = subMeta?.optBoolean("karaoke", true) ?: true
        val fontKey = subMeta?.optString("font").orEmpty()
        val isCustomFont = fontKey.startsWith("custom:")
        val useFakeBold = subMeta?.optBoolean("bold", !isCustomFont) ?: !isCustomFont
        val strokeMul = subMeta?.optDouble("stroke", 1.0)?.toFloat()?.coerceIn(0f, 2.5f) ?: 1.0f
        val activeHex = subMeta?.optString("activeColor").orEmpty()
        val activeOverride = if (activeHex.isNotBlank()) ProjectEngine.parseColorSafe(activeHex, Color.parseColor("#FDE047")) else null
        val tf = resolveCaptionTypeface(fontKey)
        val fs = (min(wf, hf) * 0.038f * sizeMul).coerceIn(13f, 46f)
        val hasLetterbox = wf > hf &&
            proj.optJSONObject("meta")?.optBoolean("greenScreen", false) != true &&
            hasFx(shot.optJSONArray("fx"), "letterbox")
        val words = ProjectEngine.splitCaptionWords(text)
        if (words.isEmpty()) return
        val activeIdx = ProjectEngine.resolveActiveWordIndex(
            words = words,
            text = text,
            localT = localT,
            dur = dur,
            shot = shot,
            activeWordOverride = activeWordOverride,
            wordTimingsOverride = wordTimingsOverride
        )

        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fs; typeface = tf; isFakeBoldText = useFakeBold
        }
        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fs; typeface = tf; isFakeBoldText = useFakeBold
            style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
            strokeWidth = max(0f, fs * 0.18f * strokeMul); color = inkColor
        }
        val maxW = wf * 0.84f
        val lines = mutableListOf<List<Pair<Int, String>>>()
        var cur = mutableListOf<Pair<Int, String>>()
        var curW = 0f
        words.forEachIndexed { idx, w ->
            val ww = tp.measureText("$w ")
            if (cur.isNotEmpty() && curW + ww > maxW) {
                lines.add(cur); cur = mutableListOf(); curW = 0f
            }
            cur.add(idx to w); curW += ww
        }
        if (cur.isNotEmpty()) lines.add(cur)

        // Paginate long narrated lines around the currently spoken word so it never cuts off after line 3
        val pageSize = 3
        val visibleLines = if (lines.size <= pageSize) {
            lines
        } else {
            val activeLineIdx = lines.indexOfFirst { lw -> lw.any { it.first == activeIdx } }.coerceAtLeast(0)
            val pageStart = (activeLineIdx / pageSize) * pageSize
            lines.subList(pageStart, min(lines.size, pageStart + pageSize))
        }

        val lineSpacing = fs * 1.28f
        val halfBlockH = ((visibleLines.size - 1) * 0.5f) * lineSpacing
        val safeTop = (if (hasLetterbox) hf * 0.10f else hf * 0.05f) + fs + halfBlockH
        val safeBot = (if (hasLetterbox) hf * 0.90f else hf * 0.955f) - fs * 0.32f - halfBlockH
        val rawYBase = when (pos) {
            "top" -> if (hasLetterbox) hf * 0.155f else hf * 0.135f
            "mid" -> hf * 0.55f
            else -> if (hasLetterbox) hf * 0.845f else hf * 0.885f
        }
        val yBase = rawYBase.coerceIn(min(safeTop, safeBot), max(safeTop, safeBot))

        visibleLines.forEachIndexed { li, lw ->
            val lineText = lw.joinToString(" ") { it.second }
            val lineW = tp.measureText(lineText)
            var xc = (wf - lineW) * 0.5f
            val yc = yBase + (li - (visibleLines.size - 1) * 0.5f) * lineSpacing
            val bgColor = when (theme) {
                "yellow_box" -> Color.argb(235, 250, 204, 21)
                "shorts_pop" -> Color.argb(0, 0, 0, 0)
                "reels_pop" -> Color.argb(190, 15, 23, 42)
                "cinema" -> Color.argb(90, 0, 0, 0)
                else -> Color.argb(145, 9, 12, 18)
            }
            if (Color.alpha(bgColor) > 0) {
                val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
                canvas.drawRoundRect(RectF(xc - 14f, yc - fs * 0.98f, xc + lineW + 14f, yc + fs * 0.28f), 10f, 10f, bgP)
            }
            lw.forEach { (wIdx, w) ->
                val isAct = karaoke && wIdx == activeIdx
                if (theme == "yellow_box") {
                    tp.color = if (isAct) (activeOverride ?: Color.parseColor("#DC2626")) else Color.parseColor("#0B0D12")
                    canvas.drawText(w, xc, yc, tp)
                } else {
                    tp.color = when {
                        isAct && activeOverride != null -> activeOverride
                        isAct && theme == "reels_pop" -> Color.parseColor("#38BDF8")
                        isAct && theme == "shorts_pop" -> Color.parseColor("#4ADE80")
                        isAct -> Color.parseColor("#FDE047")
                        else -> if (karaoke) Color.argb(222, 248, 250, 252) else Color.parseColor("#F8FAFC")
                    }
                    if (strokeP.strokeWidth > 0.2f) canvas.drawText(w, xc, yc, strokeP)
                    canvas.drawText(w, xc, yc, tp)
                }
                xc += tp.measureText("$w ")
            }
        }
    }

    private fun worldToScreen(wx: Float, wy: Float, cam: CamState, wf: Float, hf: Float): Pair<Float, Float> {
        val dx = wx - cam.targetX
        val dy = wy - cam.targetY
        val c = cos(cam.tiltRad)
        val s = sin(cam.tiltRad)
        val rx = (dx * c - dy * s) * cam.zoom
        val ry = (dx * s + dy * c) * cam.zoom
        return (wf * 0.5f + cam.breathX + rx) to (hf * 0.5f + cam.breathY + ry)
    }

    fun screenToWorldNorm(
        proj: JSONObject,
        shotIdx: Int,
        playTime: Float,
        screenX: Float,
        screenY: Float,
        canvasW: Float,
        canvasH: Float
    ): Pair<Float, Float> {
        val shots = proj.optJSONArray("shots") ?: return (screenX / max(1f, canvasW)) to (screenY / max(1f, canvasH))
        if (shotIdx !in 0 until shots.length()) return (screenX / max(1f, canvasW)) to (screenY / max(1f, canvasH))
        val shot = shots.getJSONObject(shotIdx)
        val shotStart = ProjectEngine.getShotStartTime(proj, shotIdx)
        val dur = max(0.5f, shot.optDouble("duration", 4.0).toFloat())
        val localT = (playTime - shotStart).coerceIn(0f, dur)
        val prog = (localT / dur).coerceIn(0f, 1f)
        val cam = computeCamera(shot, localT, prog, canvasW, canvasH)
        val rx = (screenX - canvasW * 0.5f - cam.breathX) / max(0.01f, cam.zoom)
        val ry = (screenY - canvasH * 0.5f - cam.breathY) / max(0.01f, cam.zoom)
        val c = cos(-cam.tiltRad)
        val s = sin(-cam.tiltRad)
        val wx = rx * c - ry * s + cam.targetX
        val wy = rx * s + ry * c + cam.targetY
        return (wx / max(1f, canvasW)) to (wy / max(1f, canvasH))
    }

    fun findActorAtPoint(
        proj: JSONObject,
        shotIdx: Int,
        normX: Float,
        normY: Float,
        playTime: Float = 0f,
        canvasW: Float = 1000f,
        canvasH: Float = 562f
    ): Int {
        val shots = proj.optJSONArray("shots") ?: return -1
        if (shotIdx !in 0 until shots.length()) return -1
        val shot = shots.getJSONObject(shotIdx)
        val cast = shot.optJSONArray("cast") ?: return -1
        val shotStart = ProjectEngine.getShotStartTime(proj, shotIdx)
        val dur = max(0.5f, shot.optDouble("duration", 4.0).toFloat())
        val prog = ((playTime - shotStart) / dur).coerceIn(0f, 1f)
        val (wx, wy) = screenToWorldNorm(proj, shotIdx, playTime, normX * canvasW, normY * canvasH, canvasW, canvasH)
        var bestIdx = -1
        var bestDist = 0.14f
        for (i in 0 until cast.length()) {
            val c = cast.optJSONObject(i) ?: continue
            if (c.optBoolean("hidden", false)) continue
            val sx = c.optDouble("x", 0.5).toFloat()
            val ex = c.optDouble("x1", sx.toDouble()).toFloat()
            val sy = c.optDouble("y", 0.83).toFloat()
            val ey = c.optDouble("y1", sy.toDouble()).toFloat()
            val ax = sx + (ex - sx) * prog
            val ay = sy + (ey - sy) * prog - 0.18f
            val d = kotlin.math.hypot((wx - ax).toDouble(), ((wy - ay) * 0.6).toDouble()).toFloat()
            if (d < bestDist) { bestDist = d; bestIdx = i }
        }
        return bestIdx
    }

    private fun getWalkArrowAnchor(inst: JSONObject): FloatArray {
        val sx = inst.optDouble("x", 0.5).toFloat()
        val sy = inst.optDouble("y", 0.83).toFloat()
        val walkMode = inst.optString("walk_mode", "auto")
        val rawEx = inst.optDouble("x1", sx.toDouble()).toFloat()
        val rawEy = inst.optDouble("y1", sy.toDouble()).toFloat()
        val ey = when {
            walkMode == "toward" && abs(rawEy - sy) < 0.005f -> min(0.95f, sy + 0.08f)
            walkMode == "away" && abs(rawEy - sy) < 0.005f -> max(0.56f, sy - 0.08f)
            else -> rawEy
        }
        val dx = rawEx - sx
        val dy = ey - sy
        val hasPath = kotlin.math.hypot(dx.toDouble(), dy.toDouble()) > 0.015 || walkMode == "toward" || walkMode == "away"
        val hx = if (!hasPath) min(0.92f, sx + 0.09f) else rawEx
        val hy = if (!hasPath) sy else ey
        return floatArrayOf(sx, sy, hx, hy, if (hasPath) 1f else 0f)
    }

    fun hitTestEndHandle(
        proj: JSONObject,
        shotIdx: Int,
        instIdx: Int,
        normX: Float,
        normY: Float,
        canvasW: Float = 1000f,
        canvasH: Float = 562f,
        playTime: Float = 0f
    ): Boolean {
        val shots = proj.optJSONArray("shots") ?: return false
        if (shotIdx !in 0 until shots.length()) return false
        val shot = shots.getJSONObject(shotIdx)
        val cast = shot.optJSONArray("cast") ?: return false
        if (instIdx !in 0 until cast.length()) return false
        val inst = cast.optJSONObject(instIdx) ?: return false
        val a = getWalkArrowAnchor(inst)
        val shotStart = ProjectEngine.getShotStartTime(proj, shotIdx)
        val dur = max(0.5f, shot.optDouble("duration", 4.0).toFloat())
        val localT = (playTime - shotStart).coerceIn(0f, dur)
        val prog = (localT / dur).coerceIn(0f, 1f)
        val cam = computeCamera(shot, localT, prog, canvasW, canvasH)
        val yOff = 0.045f * canvasH
        val (x0, y0) = worldToScreen(a[0] * canvasW, a[1] * canvasH - yOff, cam, canvasW, canvasH)
        val (x1, y1) = worldToScreen(a[2] * canvasW, a[3] * canvasH - yOff, cam, canvasW, canvasH)
        val px = normX * canvasW
        val py = normY * canvasH
        val u = max(0.75f, min(canvasW, canvasH) / 480f)
        val hitR = max(46f, 34f * u)
        if (kotlin.math.hypot((px - x1).toDouble(), (py - y1).toDouble()) <= hitR) return true
        // Also accept taps directly on the arrowhead just behind the END circle
        val dx = x1 - x0; val dy = y1 - y0
        val len = max(1f, kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat())
        val ax = x1 - (dx / len) * (20f * u)
        val ay = y1 - (dy / len) * (20f * u)
        return kotlin.math.hypot((px - ax).toDouble(), (py - ay).toDouble()) <= hitR * 0.85f
    }

    fun hitTestCurveHandle(
        proj: JSONObject,
        shotIdx: Int,
        instIdx: Int,
        normX: Float,
        normY: Float,
        canvasW: Float = 1000f,
        canvasH: Float = 562f,
        playTime: Float = 0f
    ): Boolean {
        val shots = proj.optJSONArray("shots") ?: return false
        if (shotIdx !in 0 until shots.length()) return false
        val shot = shots.getJSONObject(shotIdx)
        val cast = shot.optJSONArray("cast") ?: return false
        if (instIdx !in 0 until cast.length()) return false
        val inst = cast.optJSONObject(instIdx) ?: return false
        val a = getWalkArrowAnchor(inst)
        if (a[4] <= 0.5f) return false
        val (cxN, cyN) = AnimationEnhancers.getPathControlPoint(inst, a[0], a[1], a[2], a[3])
        val shotStart = ProjectEngine.getShotStartTime(proj, shotIdx)
        val dur = max(0.5f, shot.optDouble("duration", 4.0).toFloat())
        val localT = (playTime - shotStart).coerceIn(0f, dur)
        val prog = (localT / dur).coerceIn(0f, 1f)
        val cam = computeCamera(shot, localT, prog, canvasW, canvasH)
        val yOff = 0.045f * canvasH
        val (sx, sy) = worldToScreen(cxN * canvasW, cyN * canvasH - yOff, cam, canvasW, canvasH)
        val u = max(0.75f, min(canvasW, canvasH) / 480f)
        val hitR = max(36f, 26f * u)
        return kotlin.math.hypot((normX * canvasW - sx).toDouble(), (normY * canvasH - sy).toDouble()) <= hitR
    }

    fun hitTestPropAtPoint(
        proj: JSONObject,
        shotIdx: Int,
        normX: Float,
        normY: Float,
        canvasW: Float = 1000f,
        canvasH: Float = 562f,
        playTime: Float = 0f
    ): Int {
        val shots = proj.optJSONArray("shots") ?: return -1
        if (shotIdx !in 0 until shots.length()) return -1
        val shot = shots.getJSONObject(shotIdx)
        val props = shot.optJSONArray("props") ?: return -1
        val shotStart = ProjectEngine.getShotStartTime(proj, shotIdx)
        val dur = max(0.5f, shot.optDouble("duration", 4.0).toFloat())
        val localT = (playTime - shotStart).coerceIn(0f, dur)
        val prog = (localT / dur).coerceIn(0f, 1f)
        val cam = computeCamera(shot, localT, prog, canvasW, canvasH)
        val (wx, wy) = screenToWorldNorm(proj, shotIdx, playTime, normX * canvasW, normY * canvasH, canvasW, canvasH)
        val px = wx * canvasW
        val py = wy * canvasH
        val unit = min(canvasW, canvasH) / 720f
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in props.length() - 1 downTo 0) {
            val p = props.optJSONObject(i) ?: continue
            if (p.optBoolean("hidden", false)) continue
            val tx = p.optDouble("x", 0.5).toFloat() * canvasW
            val ty = p.optDouble("y", 0.82).toFloat() * canvasH - 42f * unit
            val sc = p.optDouble("scale", 1.0).toFloat().coerceIn(0.3f, 3.0f) * unit
            val hitR = max(44f, 82f * sc)
            val d = kotlin.math.hypot((px - tx).toDouble(), (py - ty).toDouble()).toFloat()
            if (d <= hitR && d < bestD) { bestD = d; best = i }
        }
        return best
    }

    private fun getPoseHandleScreenPoints(
        proj: JSONObject,
        shot: JSONObject,
        inst: JSONObject,
        cam: CamState,
        wf: Float,
        hf: Float,
        prog: Float
    ): Map<String, Pair<Float, Float>> {
        val sx = inst.optDouble("x", 0.5).toFloat()
        val sy = inst.optDouble("y", 0.83).toFloat()
        val ex = inst.optDouble("x1", sx.toDouble()).toFloat()
        val ey = inst.optDouble("y1", sy.toDouble()).toFloat()
        val (cxN, cyN) = AnimationEnhancers.getPathControlPoint(inst, sx, sy, ex, ey)
        val mp = AnimationEnhancers.evalMotionPath(sx, sy, cxN, cyN, ex, ey, prog)
        val rig = proj.optJSONObject("actors")?.optJSONObject(inst.optString("actor")) ?: JSONObject()
        val sc = rig.optDouble("scale", 1.0).toFloat() * (min(wf / 1920f, hf / 1080f) * 2.02f)
        val facing = if (inst.optInt("facing", 1) < 0) -1f else 1f
        val baseX = mp.x * wf
        val baseY = mp.y * hf
        val baseLocal = mapOf(
            "head" to (0f to -195f),
            "handL" to (-48f to -95f),
            "handR" to (48f to -95f),
            "footL" to (-22f to -8f),
            "footR" to (22f to -8f)
        )
        return baseLocal.mapValues { (name, pt) ->
            val (ox, oy) = AnimationEnhancers.getPoseHandleOffset(inst, name)
            worldToScreen(baseX + (pt.first + ox) * sc * facing, baseY + (pt.second + oy) * sc, cam, wf, hf)
        }
    }

    fun hitTestPoseHandle(
        proj: JSONObject,
        shotIdx: Int,
        instIdx: Int,
        normX: Float,
        normY: Float,
        canvasW: Float,
        canvasH: Float,
        playTime: Float
    ): String? {
        val shots = proj.optJSONArray("shots") ?: return null
        if (shotIdx !in 0 until shots.length()) return null
        val shot = shots.getJSONObject(shotIdx)
        val inst = shot.optJSONArray("cast")?.optJSONObject(instIdx) ?: return null
        val shotStart = ProjectEngine.getShotStartTime(proj, shotIdx)
        val dur = max(0.5f, shot.optDouble("duration", 4.0).toFloat())
        val localT = (playTime - shotStart).coerceIn(0f, dur)
        val prog = (localT / dur).coerceIn(0f, 1f)
        val cam = computeCamera(shot, localT, prog, canvasW, canvasH)
        val pts = getPoseHandleScreenPoints(proj, shot, inst, cam, canvasW, canvasH, prog)
        val px = normX * canvasW; val py = normY * canvasH
        val u = max(0.75f, min(canvasW, canvasH) / 480f)
        val hitR = max(28f, 22f * u)
        var best: String? = null
        var bestD = hitR
        pts.forEach { (name, pos) ->
            val d = kotlin.math.hypot((px - pos.first).toDouble(), (py - pos.second).toDouble()).toFloat()
            if (d <= bestD) { bestD = d; best = name }
        }
        return best
    }

    private fun drawPoseHandles(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        proj: JSONObject,
        shot: JSONObject,
        instIdx: Int,
        cam: CamState,
        prog: Float
    ) {
        val inst = shot.optJSONArray("cast")?.optJSONObject(instIdx) ?: return
        if (inst.optBoolean("hidden", false)) return
        val pts = getPoseHandleScreenPoints(proj, shot, inst, cam, wf, hf, prog)
        val u = max(0.75f, min(wf, hf) / 480f)
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f * u; color = Color.parseColor("#0F172A") }
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.0f * u; color = Color.argb(135, 244, 114, 182) }
        val head = pts["head"]
        if (head != null) {
            pts["handL"]?.let { canvas.drawLine(head.first, head.second + 22f * u, it.first, it.second, lp) }
            pts["handR"]?.let { canvas.drawLine(head.first, head.second + 22f * u, it.first, it.second, lp) }
            pts["footL"]?.let { canvas.drawLine(head.first, head.second + 42f * u, it.first, it.second, lp) }
            pts["footR"]?.let { canvas.drawLine(head.first, head.second + 42f * u, it.first, it.second, lp) }
        }
        val po = AnimationEnhancers.getPoseOverrides(inst)
        pts.forEach { (name, pos) ->
            val pinned = (name == "footL" && po.optBoolean("pin_footL", false)) || (name == "footR" && po.optBoolean("pin_footR", false))
            fp.color = when {
                pinned -> Color.parseColor("#22C55E")
                name == "head" -> Color.parseColor("#FDE047")
                name.startsWith("hand") -> Color.parseColor("#F472B6")
                else -> Color.parseColor("#38BDF8")
            }
            val r = if (name == "head") 10f * u else 8.5f * u
            canvas.drawCircle(pos.first, pos.second, r, fp)
            canvas.drawCircle(pos.first, pos.second, r, sp)
        }
    }

    private fun drawWalkPathArrow(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        shot: JSONObject,
        selectedInstIdx: Int,
        showGizmos: Boolean,
        cam: CamState,
        prog: Float,
        freezeSelectedAtStart: Boolean
    ) {
        val cast = shot.optJSONArray("cast") ?: return
        if (selectedInstIdx !in 0 until cast.length()) return
        val inst = cast.optJSONObject(selectedInstIdx) ?: return
        if (inst.optBoolean("hidden", false)) return
        val a = getWalkArrowAnchor(inst)
        val hasPath = a[4] > 0.5f
        if (!showGizmos && !hasPath) return

        val yOff = hf * 0.045f
        val (cxN, cyN) = AnimationEnhancers.getPathControlPoint(inst, a[0], a[1], a[2], a[3])
        val (x0, y0) = worldToScreen(a[0] * wf, a[1] * hf - yOff, cam, wf, hf)
        val (xc, yc) = worldToScreen(cxN * wf, cyN * hf - yOff, cam, wf, hf)
        val (x1, y1) = worldToScreen(a[2] * wf, a[3] * hf - yOff, cam, wf, hf)
        val u = max(0.75f, min(wf, hf) / 480f)

        val curvePath = Path().apply { moveTo(x0, y0); quadTo(xc, yc, x1, y1) }
        val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3.2f * u
            color = Color.parseColor("#2DD4BF")
            pathEffect = DashPathEffect(floatArrayOf(10f * u, 6f * u), 0f)
            strokeCap = Paint.Cap.ROUND
        }
        val glowP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 6.5f * u
            color = Color.argb(65, 45, 212, 191); strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(curvePath, glowP)
        canvas.drawPath(curvePath, lineP)

        // Directional arrowhead aligned to Bezier tangent near END
        val dx = x1 - xc; val dy = y1 - yc
        val len = max(1f, kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat())
        val ux = dx / len; val uy = dy / len
        val tipBack = 15f * u
        val arrBaseX = x1 - ux * (14f * u)
        val arrBaseY = y1 - uy * (14f * u)
        val arrowP = Path().apply {
            moveTo(arrBaseX, arrBaseY)
            lineTo(arrBaseX - ux * tipBack - uy * (8f * u), arrBaseY - uy * tipBack + ux * (8f * u))
            lineTo(arrBaseX - ux * tipBack + uy * (8f * u), arrBaseY - uy * tipBack - ux * (8f * u))
            close()
        }
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#2DD4BF") }
        canvas.drawPath(arrowP, fp)

        // START amber anchor dot locked to actor's exact start feet/ankles
        fp.color = Color.parseColor("#F59E0B")
        canvas.drawCircle(x0, y0, 7.5f * u, fp)
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * u; color = Color.parseColor("#0F172A") }
        canvas.drawCircle(x0, y0, 7.5f * u, sp)

        // Draggable Bezier ARC midpoint handle (pull to curve jumps, swoops & walks!)
        if (hasPath && showGizmos) {
            fp.color = Color.parseColor("#0F172A")
            canvas.drawCircle(xc, yc, 8.8f * u, fp)
            sp.color = Color.parseColor("#38BDF8"); sp.strokeWidth = 2.0f * u
            canvas.drawCircle(xc, yc, 8.8f * u, sp)
            val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8"); textSize = 6.2f * u
                textAlign = Paint.Align.CENTER; isFakeBoldText = true
            }
            val afm = ap.fontMetrics
            canvas.drawText("ARC", xc, yc - (afm.ascent + afm.descent) * 0.5f, ap)
        }

        // Live mid-shot position dot directly on the Bezier curve when scrubbed past start
        if (hasPath && !freezeSelectedAtStart && prog > 0.03f) {
            val mp = AnimationEnhancers.evalMotionPath(a[0], a[1], cxN, cyN, a[2], a[3], prog)
            val (cx, cy) = worldToScreen(mp.x * wf, mp.y * hf - yOff, cam, wf, hf)
            fp.color = Color.WHITE
            canvas.drawCircle(cx, cy, 4.5f * u, fp)
            sp.color = Color.parseColor("#0F172A"); sp.strokeWidth = 1.6f * u
            canvas.drawCircle(cx, cy, 4.5f * u, sp)
        }

        // Draggable END circle handle
        val endR = 13.5f * u
        fp.color = Color.parseColor("#0F172A")
        canvas.drawCircle(x1, y1, endR, fp)
        sp.color = Color.parseColor("#2DD4BF"); sp.strokeWidth = 2.6f * u
        canvas.drawCircle(x1, y1, endR, sp)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2DD4BF"); textSize = 9.2f * u
            textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        val fm = tp.fontMetrics
        canvas.drawText("END", x1, y1 - (fm.ascent + fm.descent) * 0.5f, tp)
    }

    private fun drawCamBoxGizmo(canvas: Canvas, wf: Float, hf: Float, shot: JSONObject) {
        val cam = shot.optJSONObject("camera") ?: return
        val z0 = max(0.5f, cam.optDouble("zoom0", 1.0).toFloat())
        val z1 = max(0.5f, cam.optDouble("zoom1", z0.toDouble()).toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.5f; pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        }
        p.color = Color.parseColor("#22C55E")
        val w0 = wf / z0; val h0 = hf / z0
        canvas.drawRect((wf - w0) * 0.5f, (hf - h0) * 0.5f, (wf + w0) * 0.5f, (hf + h0) * 0.5f, p)
        p.color = Color.parseColor("#F59E0B")
        val w1 = wf / z1; val h1 = hf / z1
        canvas.drawRect((wf - w1) * 0.5f, (hf - h1) * 0.5f, (wf + w1) * 0.5f, (hf + h1) * 0.5f, p)
    }

    private fun drawSafeGuides(canvas: Canvas, wf: Float, hf: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(90, 56, 189, 248)
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        canvas.drawLine(wf / 3f, 0f, wf / 3f, hf, p)
        canvas.drawLine(wf * 2f / 3f, 0f, wf * 2f / 3f, hf, p)
        canvas.drawLine(0f, hf / 3f, wf, hf / 3f, p)
        canvas.drawLine(0f, hf * 2f / 3f, wf, hf * 2f / 3f, p)
        p.color = Color.argb(120, 245, 158, 11)
        canvas.drawRect(wf * 0.08f, hf * 0.08f, wf * 0.92f, hf * 0.92f, p)
    }

    private fun drawSnapGuides(canvas: Canvas, wf: Float, hf: Float, snapX: Float?, snapY: Float?) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.8f, wf / 360f)
            pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        }
        if (snapX != null) {
            val px = snapX * wf
            p.color = Color.argb(220, 45, 212, 191) // bright teal vertical center/thirds line
            canvas.drawLine(px, 0f, px, hf, p)
        }
        if (snapY != null) {
            val py = snapY * hf
            p.color = Color.argb(220, 245, 158, 11) // warm amber horizontal ground-Y snap line
            canvas.drawLine(0f, py, wf, py, p)
        }
    }

    private fun drawSocialSafeZones(canvas: Canvas, wf: Float, hf: Float) {
        val isVert = hf > wf
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(68, 239, 68, 68)
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, wf / 420f)
            color = Color.argb(185, 248, 113, 113)
            pathEffect = DashPathEffect(floatArrayOf(9f, 5f), 0f)
        }
        val labelP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 254, 202, 202)
            textSize = max(10f, min(wf, hf) * 0.032f)
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        if (isVert) {
            // Shorts / Reels / TikTok safe-zone margins
            val topH = hf * 0.11f
            val botH = hf * 0.22f
            val railW = wf * 0.16f
            val railTop = hf * 0.36f
            val railBot = hf - botH
            canvas.drawRect(0f, 0f, wf, topH, shade)
            canvas.drawRect(0f, hf - botH, wf, hf, shade)
            canvas.drawRect(wf - railW, railTop, wf, railBot, shade)
            canvas.drawRect(wf * 0.05f, topH, wf - railW, hf - botH, stroke)
            canvas.drawText("TOP UI", wf * 0.5f, topH * 0.62f, labelP)
            canvas.drawText("CAPTION / TITLE ZONE", wf * 0.5f, hf - botH * 0.45f, labelP)
            canvas.save()
            canvas.rotate(-90f, wf - railW * 0.5f, (railTop + railBot) * 0.5f)
            canvas.drawText("LIKE / SHARE", wf - railW * 0.5f, (railTop + railBot) * 0.5f + labelP.textSize * 0.35f, labelP)
            canvas.restore()
        } else {
            // 16:9 YouTube title / end-card / subtitle cover margin
            val botH = hf * 0.14f
            val sideM = wf * 0.05f
            val topM = hf * 0.05f
            canvas.drawRect(0f, hf - botH, wf, hf, shade)
            canvas.drawRect(sideM, topM, wf - sideM, hf - botH, stroke)
            canvas.drawText("CAPTION / PLAYER SCRUBBER ZONE", wf * 0.5f, hf - botH * 0.38f, labelP)
        }
    }

    fun renderCastTurnaround(proj: JSONObject, actorId: String, w: Int = 540, h: Int = 220): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#0B0F18"))
        val views = listOf("front" to 0.20f, "three_quarter" to 0.50f, "side" to 0.80f)
        val labels = listOf("FRONT", "3/4 VIEW", "SIDE")
        val fakeShot = JSONObject().apply {
            put("rim_side", "right"); put("rim_color", "#93C5FD"); put("wind", 0.0)
        }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8"); textSize = 16f; textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        views.forEachIndexed { idx, (vw, xp) ->
            val fakeInst = JSONObject().apply {
                put("actor", actorId); put("x", xp); put("x1", xp); put("y", 0.86); put("y1", 0.86)
                put("facing", 1); put("view", vw); put("talking", false)
                put("expression", proj.optJSONObject("expressions")?.keys()?.asSequence()?.firstOrNull() ?: "neutral")
                put("motion", proj.optJSONObject("motions")?.keys()?.asSequence()?.firstOrNull() ?: "idle")
            }
            drawActorInstance(
                c, w.toFloat(), h.toFloat(), w / 1920f, h / 1080f, proj, fakeShot, fakeInst,
                0f, 0f, Color.parseColor("#93C5FD"), "right", 0f, false
            )
            c.drawText(labels[idx], w * xp, h - 10f, tp)
        }
        return bmp
    }

    /**
     * Compact SVG Path Parser (M/m/L/l/H/h/V/v/Q/q/C/c/Z/z) for bespoke custom hair, outfits & props!
     */
    private fun parseSvgPath(d: String, sx: Float, sy: Float): Path {
        val path = Path()
        val tokenRe = Regex("[MmLlHhVvQqCcZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
        val tokens = tokenRe.findAll(d).map { it.value }.toList()
        var i = 0
        var cmd = 'M'
        var cx = 0f; var cy = 0f
        var startX = 0f; var startY = 0f
        fun nextF(): Float = if (i < tokens.size) tokens[i++].toFloatOrNull() ?: 0f else 0f
        fun isCmd(s: String) = s.length == 1 && s[0].isLetter()

        while (i < tokens.size) {
            if (isCmd(tokens[i])) cmd = tokens[i++][0]
            when (cmd) {
                'M' -> {
                    cx = nextF(); cy = nextF(); startX = cx; startY = cy
                    path.moveTo(cx * sx, cy * sy); cmd = 'L'
                }
                'm' -> {
                    cx += nextF(); cy += nextF(); startX = cx; startY = cy
                    path.moveTo(cx * sx, cy * sy); cmd = 'l'
                }
                'L' -> { cx = nextF(); cy = nextF(); path.lineTo(cx * sx, cy * sy) }
                'l' -> { cx += nextF(); cy += nextF(); path.lineTo(cx * sx, cy * sy) }
                'H' -> { cx = nextF(); path.lineTo(cx * sx, cy * sy) }
                'h' -> { cx += nextF(); path.lineTo(cx * sx, cy * sy) }
                'V' -> { cy = nextF(); path.lineTo(cx * sx, cy * sy) }
                'v' -> { cy += nextF(); path.lineTo(cx * sx, cy * sy) }
                'Q' -> {
                    val x1 = nextF(); val y1 = nextF(); cx = nextF(); cy = nextF()
                    path.quadTo(x1 * sx, y1 * sy, cx * sx, cy * sy)
                }
                'q' -> {
                    val x1 = cx + nextF(); val y1 = cy + nextF()
                    cx += nextF(); cy += nextF()
                    path.quadTo(x1 * sx, y1 * sy, cx * sx, cy * sy)
                }
                'C' -> {
                    val x1 = nextF(); val y1 = nextF(); val x2 = nextF(); val y2 = nextF()
                    cx = nextF(); cy = nextF()
                    path.cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, cx * sx, cy * sy)
                }
                'c' -> {
                    val x1 = cx + nextF(); val y1 = cy + nextF()
                    val x2 = cx + nextF(); val y2 = cy + nextF()
                    cx += nextF(); cy += nextF()
                    path.cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, cx * sx, cy * sy)
                }
                'Z', 'z' -> {
                    path.close(); cx = startX; cy = startY
                }
                else -> i++
            }
        }
        return path
    }
}
