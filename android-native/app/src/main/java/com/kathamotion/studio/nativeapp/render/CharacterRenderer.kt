package com.kathamotion.studio.nativeapp.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Faithful Kotlin Canvas port of KathaMotion's graphic-novel / motion-comic cinema character engine.
 * Includes seamless two-bone limbs, sculpted torso/waist/outfits (saree, hoodie, shirt, kurta, suit,
 * lehenga, salwar_suit, jacket, etc.), view-aware heads (front, 3/4, side, back), almond eyes with
 * multi-stop irises & winged lashes, sculpted lips/nose, beards/stubble, bindi/jhumka/eyewear/hats,
 * layered hairstyles (pompadour, sleek_straight, hooded, ponytail, braids, afro, fade, etc.),
 * footwear (boots, heels, sandals, sneakers, dress_shoes), and custom SVG vector layers.
 */
object CharacterRenderer {

    private fun shadeColor(c: Int, amt: Int): Int = CharacterLimbs.shadeColor(c, amt)

    private fun alphaColor(c: Int, a: Float): Int = CharacterLimbs.alphaColor(c, a)

    private fun drawSeamlessTwoBoneLimb(
        canvas: Canvas,
        uTop: Float, uMid: Float, uBot: Float, uLen: Float,
        jOverlap: Float, jAngRad: Float,
        lTop: Float, lMid: Float, lBot: Float, lLen: Float,
        fillBase: Int, fillShadow: Int, rimCol: Int?, ink: Int, lw: Float, openTop: Boolean,
        seamMode: String = if (openTop) "leg" else "closed",
        socketBridgeColor: Int? = null,
        socketBridgeSide: Float = 0f,
        flipGrad: Boolean = false
    ) = CharacterLimbs.drawSeamlessTwoBoneLimb(
        canvas, uTop, uMid, uBot, uLen, jOverlap, jAngRad,
        lTop, lMid, lBot, lLen, fillBase, fillShadow, rimCol, ink, lw,
        openTop, seamMode, socketBridgeColor, socketBridgeSide, flipGrad
    )

    private fun drawHand(
        canvas: Canvas, skin: Int, skinSh: Int, ink: Int,
        isBackLimb: Boolean, thumbDir: Float, pose: String, isBackView: Boolean = false
    ) = CharacterLimbs.drawHand(canvas, skin, skinSh, ink, isBackLimb, thumbDir, pose, isBackView)

    private fun drawShoe(
        canvas: Canvas, shoeCol: Int, ink: Int, isBack: Boolean,
        view: String, footwear: String, skinCol: Int
    ) = CharacterLimbs.drawShoe(canvas, shoeCol, ink, isBack, view, footwear, skinCol)

    fun drawActor(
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
        windAmt: Float,
        isSelected: Boolean,
        drawVectorItem: (Canvas, JSONObject) -> Unit,
        freezeAtStart: Boolean = false,
        lipSyncLevel: Float? = null
    ) {
        val aid = inst.optString("actor")
        val rig = proj.optJSONObject("actors")?.optJSONObject(aid) ?: return

        // Evaluate active acting beat with smooth easing interpolation
        fun applyEase(t: Float, ease: String): Float {
            val x = t.coerceIn(0f, 1f)
            return when (ease) {
                "ease_in_out" -> if (x < 0.5f) 2f * x * x else 1f - (-2f * x + 2f).pow(2) / 2f
                "ease_out" -> 1f - (1f - x) * (1f - x)
                "whip_in" -> x * x * x
                "whip_out" -> 1f - (1f - x).pow(3)
                "bounce" -> if (x < 1f / 2.75f) 7.5625f * x * x
                    else if (x < 2f / 2.75f) (x - 1.5f / 2.75f).let { 7.5625f * it * it + 0.75f }
                    else if (x < 2.5f / 2.75f) (x - 2.25f / 2.75f).let { 7.5625f * it * it + 0.9375f }
                    else (x - 2.625f / 2.75f).let { 7.5625f * it * it + 0.984375f }
                "overshoot" -> { val c = 1.70158f; 1f + (c + 1f) * (x - 1f).pow(3) + c * (x - 1f).pow(2) }
                "snap_back" -> { val c = 2.5949f; if (x < 0.5f) ((2f * x).pow(2) * ((c + 1f) * 2f * x - c)) / 2f else ((2f * x - 2f).pow(2) * ((c + 1f) * (x * 2f - 2f) + c) + 2f) / 2f }
                else -> x
            }
        }

        fun getMot(id: String): JSONObject = proj.optJSONObject("motions")?.optJSONObject(id) ?: JSONObject()
        fun getEx(id: String): JSONObject = proj.optJSONObject("expressions")?.optJSONObject(id) ?: JSONObject()
        fun lerpJson(a: JSONObject, b: JSONObject, t: Float, ease: String): JSONObject {
            val k = applyEase(t, ease)
            val out = JSONObject()
            val keys = (a.keys().asSequence().toSet() + b.keys().asSequence().toSet())
            for (key in keys) {
                val va = a.opt(key)
                val vb = b.opt(key)
                if (va is Number && vb is Number) {
                    out.put(key, va.toDouble() + (vb.toDouble() - va.toDouble()) * k)
                } else if (va == null && vb is Number) {
                    out.put(key, vb.toDouble() * k)
                } else if (vb == null && va is Number) {
                    out.put(key, va.toDouble() * (1f - k))
                } else if (vb != null) {
                    out.put(key, vb)
                } else if (va != null) {
                    out.put(key, va)
                }
            }
            return out
        }

        val baseMotId = inst.optString("motion", "idle")
        val baseExprId = inst.optString("expression", "neutral")
        var prevM = getMot(baseMotId)
        var curM = prevM
        var prevE = getEx(baseExprId)
        var curE = prevE
        var view = inst.optString("view", "three_quarter")
        var talking = inst.optBoolean("talking", false)
        var handPose = inst.optString("hand_pose").ifBlank { curM.optString("hand_pose", "open") }
        var curVfx = inst.optString("vfx")
        var lookAt = inst.optString("look_at")
        var posture = inst.optString("posture").ifBlank { curM.optString("posture", "stand") }
        var walkMode = inst.optString("walk_mode", "auto")
        var blendT = 1f
        var activeEase = "ease_in_out"
        var beatTears = inst.optBoolean("tears", false)
        var beatSweat = inst.optBoolean("sweat", false)
        var beatHandProp: String? = null
        var beatSpPose: String? = null
        var beatColorTint = ""
        var beatFlipFacing = false
        var activeMotionId = inst.optString("motion", "idle")

        val beats = inst.optJSONArray("beats")
        val hasBeats = beats != null && beats.length() > 0
        if (beats != null && beats.length() > 0) {
            val sortedBeats = ArrayList<JSONObject>(beats.length())
            for (i in 0 until beats.length()) beats.optJSONObject(i)?.let { sortedBeats.add(it) }
            sortedBeats.sortBy { it.optDouble("at", 0.0) }
            for (b in sortedBeats) {
                val at = b.optDouble("at", 0.0).toFloat()
                if (localT >= at) {
                    prevM = curM; prevE = curE
                    val nextMotId = b.optString("motion")
                    val motChanged = nextMotId.isNotBlank()
                    if (motChanged) {
                        activeMotionId = nextMotId
                        curM = getMot(nextMotId)
                        if (!b.has("posture")) posture = curM.optString("posture", "stand")
                        if (!b.has("hand_pose")) handPose = curM.optString("hand_pose", "open")
                        if (!b.has("walk_mode")) {
                            val wm = curM.optString("walk_mode")
                            if (wm.isNotBlank()) walkMode = wm
                        }
                        if (!b.has("special_pose")) {
                            beatSpPose = if (curM.has("special_pose")) curM.optString("special_pose") else ""
                        }
                        if (curM.optBoolean("tears", false)) beatTears = true
                        if (curM.optBoolean("sweat", false)) beatSweat = true
                        curM.optString("color_tint").takeIf { it.isNotBlank() }?.let { beatColorTint = it }
                        if (curM.optBoolean("flip_facing", false)) beatFlipFacing = true
                        curM.optString("vfx").takeIf { it.isNotBlank() }?.let { curVfx = it }
                        curM.optString("expression").takeIf { it.isNotBlank() && !b.has("expression") }?.let { curE = getEx(it) }
                    }
                    if (b.has("special_pose")) beatSpPose = b.optString("special_pose")
                    b.optString("color_tint").takeIf { it.isNotBlank() }?.let { beatColorTint = it }
                    if (b.optBoolean("flip_facing", false)) beatFlipFacing = true
                    b.optString("expression").takeIf { it.isNotBlank() }?.let { curE = getEx(it) }
                    b.optString("view").takeIf { it.isNotBlank() }?.let { view = it }
                    if (b.has("talking")) talking = b.optBoolean("talking", talking)
                    b.optString("hand_pose").takeIf { it.isNotBlank() }?.let { handPose = it }
                    if (b.has("hand_prop")) beatHandProp = b.optString("hand_prop")
                    b.optString("vfx").takeIf { it.isNotBlank() }?.let { curVfx = it }
                    if (b.has("look_at")) lookAt = b.optString("look_at")
                    b.optString("posture").takeIf { it.isNotBlank() }?.let { posture = it }
                    b.optString("walk_mode").takeIf { it.isNotBlank() }?.let { walkMode = it }
                    if (b.optBoolean("tears", false)) beatTears = true
                    if (b.optBoolean("sweat", false)) beatSweat = true
                    activeEase = b.optString("ease", "ease_in_out")
                    val bDur = max(0.05f, b.optDouble("dur", 0.35).toFloat())
                    blendT = if (activeEase == "snap") 1f else ((localT - at) / bDur).coerceIn(0f, 1f)
                }
            }
        }

        var mot = if (blendT < 1f) lerpJson(prevM, curM, blendT, activeEase) else curM
        val motionEndId = inst.optString("motion_end")
        if (motionEndId.isNotBlank() && motionEndId != baseMotId && !hasBeats) {
            mot = lerpJson(curM, getMot(motionEndId), prog, inst.optString("ease", "ease_in_out"))
        }
        val expr = if (blendT < 1f) lerpJson(prevE, curE, blendT, activeEase) else JSONObject(curE.toString())
        if (beatTears) expr.put("tears", true)
        if (beatSweat) expr.put("sweat", true)
        if (inst.optBoolean("teeth", false)) expr.put("teeth", true)
        val morph = rig.optJSONObject("morph") ?: JSONObject()

        val renderStyle = rig.optString("render_style").ifBlank { rig.optString("renderStyle").ifBlank { proj.optJSONObject("meta")?.optString("render_style", "motion_comic_cinema") ?: "motion_comic_cinema" } }
        val isMotionComic = renderStyle.startsWith("motion_comic") || renderStyle == "graphic_novel"
        val isSil = renderStyle == "silhouette"
        val isNoir = renderStyle == "noir_ink"
        val isLineless = renderStyle == "lineless_painterly" || renderStyle == "explainer_flat"
        val propPreset = rig.optString("proportions").ifBlank {
            when (renderStyle) {
                "motion_comic_cinema", "semi_realistic", "youtube_portrait", "explainer_flat" -> "realistic_7.5"
                "anime_cel" -> "anime_6.8"
                else -> "graphic_6.5"
            }
        }

        val isFront = view == "front"
        val isBack = view == "back"
        val isSide = view == "side"
        val build = rig.optString("build", "athletic")
        val isFem = build == "feminine"
        val faceShape = rig.optString("face_shape").ifBlank { rig.optString("faceShape", "oval") }
        val eyeStyle = rig.optString("eye_style").ifBlank { rig.optString("eyeStyle", "almond") }
        val noseStyle = rig.optString("nose_style").ifBlank { rig.optString("noseStyle", "sculpted") }
        val earStyle = rig.optString("ear_style").ifBlank { rig.optString("earStyle", "normal") }
        val browStyle = rig.optString("brow_style").ifBlank { rig.optString("browStyle", "classic") }
        val lipStyle = rig.optString("lip_style").ifBlank { rig.optString("lipStyle", "natural") }
        val faceMark = rig.optString("face_mark").ifBlank { rig.optString("faceMark", "") }
        val footwear = rig.optString("footwear", "dress_shoes")
        val outfitOverride = inst.optString("outfit_override")
        val outfit = outfitOverride.ifBlank { rig.optString("outfit").ifBlank { rig.optString("outfitStyle", "shirt") } }
        val pattern = rig.optString("pattern")
        val hatStyle = rig.optString("hat")
        val mustacheKind = rig.optString("mustacheStyle").ifBlank { rig.optString("mustache") }
        val eyewearKind = rig.optString("eyewear")
        val handPropKind = beatHandProp ?: inst.optString("hand_prop_override").ifBlank { rig.optString("hand_prop") }
        val handPropScale = (if (inst.has("hand_prop_scale")) inst.optDouble("hand_prop_scale", 1.0)
            else rig.optDouble("hand_prop_scale", 1.0)).toFloat().coerceIn(0.25f, 3.5f)
        val handPropRot = (if (inst.has("hand_prop_rot")) inst.optDouble("hand_prop_rot", 0.0)
            else rig.optDouble("hand_prop_rot", 0.0)).toFloat()
        val handPropOffX = (if (inst.has("hand_prop_x")) inst.optDouble("hand_prop_x", 0.0)
            else rig.optDouble("hand_prop_x", 0.0)).toFloat().coerceIn(-80f, 80f)
        val handPropOffY = (if (inst.has("hand_prop_y")) inst.optDouble("hand_prop_y", 0.0)
            else rig.optDouble("hand_prop_y", 0.0)).toFloat().coerceIn(-80f, 80f)
        val handPropHand = inst.optString("hand_prop_hand").ifBlank { rig.optString("hand_prop_hand", "R") }.uppercase()
        val handPropUpright = if (inst.has("hand_prop_upright")) inst.optBoolean("hand_prop_upright", true)
            else rig.optBoolean("hand_prop_upright", true)
        val targetHandBone = if (handPropHand == "L") "handL" else "handR"
        val condition = inst.optString("condition")
        val customHair = rig.optJSONArray("customHair")
        val hasCustomHair = customHair != null && customHair.length() > 0
        val customBackHair = rig.optJSONArray("customBackHair")
        val customFace = rig.optJSONArray("customFace")
        val customOutfit = rig.optJSONArray("customOutfit")
        val hasCustomOutfit = outfitOverride.isBlank() && customOutfit != null && customOutfit.length() > 0
        val hStyle = if (hasCustomHair) "custom" else rig.optString("hairStyle").ifBlank { "short_swept" }

        // Age tier & face shape proportion multipliers matching web engine
        val ageStr = rig.optString("age", "young_adult").lowercase()
        val ageNum = ageStr.toIntOrNull()
        val ageTier = when {
            ageNum != null -> if (ageNum <= 12) "child" else if (ageNum <= 19) "teen" else if (ageNum >= 63) "elderly" else if (ageNum >= 45) "middle_aged" else "young_adult"
            ageStr.contains("child") || ageStr.contains("kid") -> "child"
            ageStr.contains("teen") -> "teen"
            ageStr.contains("elder") || ageStr.contains("old") || ageStr.contains("grand") -> "elderly"
            ageStr.contains("mid") -> "middle_aged"
            else -> "young_adult"
        }
        val ageH = when (ageTier) { "child" -> 0.72f; "teen" -> 0.90f; "elderly" -> 0.93f; else -> 1.0f }
        val ageHead = when (ageTier) { "child" -> 1.24f; "teen" -> 1.07f; else -> 1.0f }
        val ageEye = when (ageTier) { "child" -> 1.20f; "teen" -> 1.07f; "elderly" -> 0.90f; else -> 1.0f }
        val ageSh = when (ageTier) { "child" -> 0.84f; "teen" -> 0.90f; "elderly" -> 0.94f; else -> 1.0f }
        val fsW = when (faceShape) { "round" -> 1.14f; "square" -> 1.08f; "heart" -> 1.06f; "long" -> 0.88f; "chubby" -> 1.22f; else -> 1.0f }
        val fsJaw = when (faceShape) { "round" -> 1.12f; "square" -> 1.22f; "heart" -> 0.82f; "long" -> 0.92f; "chubby" -> 1.22f; else -> 1.0f }

        val mHeight = (morph.optDouble("height", 1.0).toFloat() * ageH).coerceIn(0.65f, 1.28f)
        val mBodyW = morph.optDouble("body_w", 1.0).toFloat().coerceIn(0.72f, 1.35f)
        val mShoulders = (morph.optDouble("shoulders", 1.0).toFloat() * ageSh).coerceIn(0.68f, 1.42f)
        val mWaist = morph.optDouble("waist", 1.0).toFloat().coerceIn(0.70f, 1.42f)
        val mLimbs = morph.optDouble("limbs", 1.0).toFloat().coerceIn(0.70f, 1.35f)
        val mHeadSz = (morph.optDouble("head_size", 1.0).toFloat() * ageHead).coerceIn(0.75f, 1.42f)
        val mFaceW = (morph.optDouble("face_w", 1.0).toFloat() * fsW * (if (ageTier == "child") 1.06f else 1f)).coerceIn(0.78f, 1.32f)
        val mJaw = (morph.optDouble("jaw", 1.0).toFloat() * fsJaw * (if (ageTier == "child") 0.88f else 1f)).coerceIn(0.72f, 1.36f)
        val mEyeSize = (morph.optDouble("eye_size", 1.0).toFloat() * ageEye).coerceIn(0.65f, 1.50f)
        val mEyeSpace = morph.optDouble("eye_space", 1.0).toFloat().coerceIn(0.80f, 1.25f)
        val mNoseSize = morph.optDouble("nose_size", 1.0).toFloat().coerceIn(0.65f, 1.45f)
        val mMouthW = morph.optDouble("mouth_w", 1.0).toFloat().coerceIn(0.70f, 1.40f)
        val mEarSize = morph.optDouble("ear_size", 1.0).toFloat().coerceIn(0.65f, 1.45f)

        val baseHeadScale = when {
            renderStyle == "motion_comic_cinema" -> 0.84f
            propPreset == "realistic_7.5" -> 0.88f
            propPreset == "anime_6.8" -> 0.92f
            propPreset == "stylized_5.5" -> 1.08f
            propPreset == "chibi_4.0" -> 1.26f
            else -> 0.96f
        }
        val headScale = baseHeadScale * mHeadSz
        val headScaleX = (headScale * mFaceW) / max(0.5f, mBodyW)
        val headScaleY = headScale / max(0.5f, mHeight)

        val rawSkin = ProjectEngine.parseColorSafe(rig.optString("skin", "#DCA27C"), Color.parseColor("#DCA27C"))
        val skin = if (isSil) Color.parseColor("#0C101A") else if (isNoir) Color.parseColor("#D6D9E0") else rawSkin
        val skinSh = if (isSil) Color.parseColor("#070A12") else if (isNoir) Color.parseColor("#2A303C") else shadeColor(skin, -26)
        val skinDeep = if (isSil) Color.parseColor("#04060B") else if (isNoir) Color.parseColor("#0B0D12") else shadeColor(skin, -48)
        val ink = if (isLineless) Color.TRANSPARENT else if (isSil) Color.parseColor("#05070C") else Color.parseColor("#0C0E14")
        val skinLine = if (isLineless) Color.TRANSPARENT else if (isSil) Color.parseColor("#05070C") else Color.parseColor("#0E1118")

        val primary = if (isSil) Color.parseColor("#0A0E17") else if (isNoir) Color.parseColor("#252B36") else ProjectEngine.parseColorSafe(rig.optString("primary", "#335482"), Color.parseColor("#335482"))
        val primarySh = if (isSil) Color.parseColor("#05070C") else if (isNoir) Color.parseColor("#0D1017") else shadeColor(primary, -26)
        val secondary = if (isSil) Color.parseColor("#080B12") else if (isNoir) Color.parseColor("#161A22") else ProjectEngine.parseColorSafe(rig.optString("secondary", "#1E2533"), Color.parseColor("#1E2533"))
        val secondarySh = if (isSil) Color.parseColor("#04060A") else shadeColor(secondary, -22)
        val accent = if (isSil) Color.parseColor("#141A26") else ProjectEngine.parseColorSafe(rig.optString("accent", "#E2E8F0"), Color.parseColor("#E2E8F0"))
        val hairCol = if (isSil) Color.parseColor("#070910") else if (isNoir) Color.parseColor("#090B10") else ProjectEngine.parseColorSafe(rig.optString("hair", "#1A1412"), Color.parseColor("#1A1412"))
        val hairHi = if (isSil) Color.parseColor("#1E293B") else shadeColor(hairCol, 42)
        val shoeCol = if (isSil) Color.parseColor("#05070C") else ProjectEngine.parseColorSafe(rig.optString("shoeColor", "#14161A"), Color.parseColor("#14161A"))
        val lipCol = ProjectEngine.parseColorSafe(rig.optString("lipColor", "#B56A5A"), Color.parseColor("#B56A5A"))
        val irisCol = ProjectEngine.parseColorSafe(rig.optString("irisColor", "#4A2E1B"), Color.parseColor("#4A2E1B"))
        val pupilCol = ProjectEngine.parseColorSafe(rig.optString("pupilColor", "#0D0A09"), Color.parseColor("#0D0A09"))
        val eyeCol = ProjectEngine.parseColorSafe(rig.optString("eyeColor", "#FFFFFF"), Color.WHITE)
        val rimCol: Int? = if (rimSide == "none") null else rimColor

        val accList = mutableSetOf<String>()
        rig.optJSONArray("accessories")?.let { a -> for (i in 0 until a.length()) accList.add(a.optString(i)) }

        // Body dimensions matching web engine 1:1
        val wMul = if (isSide) 0.62f else if (isFront || isBack) 1.04f else 1.0f
        val mcW = if (isMotionComic) (if (isFem) 1.08f else 1.18f) else 1.0f
        val mcLimb = if (isMotionComic) (if (isFem) 1.06f else 1.15f) else 1.0f
        val shW = (when (build) { "broad" -> 31f; "athletic" -> 27f; "slim" -> 23f; else -> 21f }) * wMul * mShoulders * mcW
        val waistW = (when (build) { "broad" -> 24f; "athletic" -> 20f; "slim" -> 17f; else -> 14.5f }) * wMul * mWaist * (if (isMotionComic) 1.22f else 1.0f)
        val hipW = (when (build) { "broad" -> 26f; "athletic" -> 22f; "slim" -> 19f; else -> 23f }) * wMul * mWaist * (if (isMotionComic) 1.18f else 1.0f)
        val armScale = (when (build) { "broad" -> 1.15f; "feminine" -> 0.82f; "slim" -> 0.90f; else -> 1.0f }) * mLimbs * mcLimb
        val legScale = (when (build) { "broad" -> 1.14f; "feminine" -> 0.94f; "slim" -> 0.90f; else -> 1.0f }) * mLimbs * (if (isMotionComic) 1.20f else 1.0f)

        // =====================================================================
        // FULL WALKING, LOCOMOTION, DEPTH SCALING, GAZE & ENTRANCE KINEMATICS
        // =====================================================================
        val startX = inst.optDouble("x", 0.5).toFloat()
        val endX = inst.optDouble("x1", inst.optDouble("x_end", startX.toDouble())).toFloat()
        val startY = inst.optDouble("y", 0.83).toFloat()
        val rawEndY = inst.optDouble("y1", inst.optDouble("y_end", startY.toDouble())).toFloat()
        val endY = when {
            walkMode == "toward" && abs(rawEndY - startY) < 0.005f -> min(0.95f, startY + 0.07f)
            walkMode == "away" && abs(rawEndY - startY) < 0.005f -> max(0.58f, startY - 0.07f)
            else -> rawEndY
        }
        val steppedMode = inst.optString("stepped_mode").ifBlank { proj.optJSONObject("meta")?.optString("stepped_mode").orEmpty() }
        val qLocalT = AnimationEnhancers.quantizeTime(localT, steppedMode)
        val rawEaseName = inst.optString("ease", "linear")
        val customCurve = AnimationEnhancers.BezierCurve.fromShotOrProj(proj, inst)
        val moveProg = if (freezeAtStart) 0f else if (customCurve != null) {
            AnimationEnhancers.evalCubicBezier(prog, customCurve)
        } else {
            applyEase(prog, rawEaseName)
        }
        val (pathCx, pathCy) = AnimationEnhancers.getPathControlPoint(inst, startX, startY, endX, endY)
        val pathSample = AnimationEnhancers.evalMotionPath(startX, startY, pathCx, pathCy, endX, endY, moveProg)
        var curX = pathSample.x
        var curY = pathSample.y
        // Mount / Rider Link: snap rider cleanly onto a mounted creature/actor or prop (e.g. horse, bike, car, chair)
        val mountActorId = inst.optString("mount_actor")
        if (mountActorId.isNotBlank()) {
            val shCast = shot.optJSONArray("cast")
            if (shCast != null) {
                for (mi in 0 until shCast.length()) {
                    val mc = shCast.optJSONObject(mi) ?: continue
                    if (mc.optString("actor") == mountActorId) {
                        val mx0 = mc.optDouble("x", 0.5).toFloat(); val mx1 = mc.optDouble("x1", mx0.toDouble()).toFloat()
                        val my0 = mc.optDouble("y", 0.83).toFloat(); val my1 = mc.optDouble("y1", my0.toDouble()).toFloat()
                        val (mcx, mcy) = AnimationEnhancers.getPathControlPoint(mc, mx0, my0, mx1, my1)
                        val mPos = AnimationEnhancers.evalMotionPath(mx0, my0, mcx, mcy, mx1, my1, moveProg)
                        curX = mPos.x
                        curY = mPos.y - inst.optDouble("mount_y_offset", 0.085).toFloat()
                        break
                    }
                }
            }
        }
        val cx = curX * wf
        val cy = curY * hf

        val scale0 = inst.optDouble("scale0", 1.0).toFloat()
        val autoDepthScale1 = if ((isFront || isBack) && abs(endY - startY) > 0.015f) {
            (scale0 + (endY - startY) * 2.4f).coerceIn(0.55f, 1.85f)
        } else scale0
        val scale1 = if (inst.has("scale1")) inst.optDouble("scale1", 1.0).toFloat()
            else when (walkMode) {
                "toward" -> max(1.45f, scale0 * 1.45f)
                "away" -> min(0.72f, scale0 * 0.72f)
                else -> autoDepthScale1
            }
        val depthScale = if (freezeAtStart) scale0 else scale0 + (scale1 - scale0) * prog

        // Entrance choreography (fade_in / pop_in)
        val entrance = inst.optString("entrance")
        val entDur = 0.65f
        val entT = if (entrance.isNotBlank() && localT < entDur) (localT / entDur).coerceIn(0f, 1f) else 1f
        val entAlpha = if (entrance == "fade_in") entT else 1f
        val entScale = if (entrance == "pop_in") applyEase(entT, "overshoot").coerceIn(0.05f, 1.25f) else 1f
        val baseScale = rig.optDouble("scale", 1.0).toFloat() * depthScale * entScale * (min(sx, sy) * 2.02f)

        val moveDist = kotlin.math.hypot((endX - startX).toDouble(), (endY - startY).toDouble()).toFloat()
        val scaleDist = abs(scale1 - scale0)
        val spPoseEarly = beatSpPose ?: inst.optString("special_pose")
        val poseType = mot.optString("pose_type", "auto")
        val isHorizontalPose = poseType == "horizontal" ||
            spPoseEarly in setOf("sleeping_bed", "lying_floor", "curled_fetal", "crawling_floor") ||
            abs(mot.optDouble("body_rot", 0.0)) > 20.0
        val isSitting = posture == "sit" || (!isHorizontalPose && abs(mot.optDouble("hipL", 0.0).toFloat()) > 0.75f && abs(mot.optDouble("hipR", 0.0).toFloat()) > 0.75f)
        val isKneeling = posture == "kneel"
        val freq = mot.optDouble("freq", 2.2).toFloat().coerceIn(0.6f, 12.0f)
        val ampLegL = mot.optDouble("ampLegL", 0.0).toFloat()
        val ampLegR = mot.optDouble("ampLegR", 0.0).toFloat()
        val hasMotionLegCycle = abs(ampLegL) > 0.08f && !isSitting && !isKneeling && !isHorizontalPose
        val isMovingOnStage = walkMode != "inplace" && (moveDist > 0.015f || scaleDist > 0.05f)
        val wantsWalk = !isSitting && !isKneeling && !isHorizontalPose && (
            hasMotionLegCycle ||
            walkMode == "walk_inplace" ||
            walkMode == "toward" ||
            walkMode == "away" ||
            isMovingOnStage
        )
        val isWalking = (hasMotionLegCycle || (inst.optBoolean("autoWalk", true) && wantsWalk)) && !isSitting && !isKneeling && !isHorizontalPose
        val isStepping = isWalking
        val isFrontBackWalk = isStepping && (isFront || isBack)
        val walkSpeed = inst.optDouble("walkSpeed", if (isFrontBackWalk) 5.0 else 5.4).toFloat()
        val walkPhase = qLocalT * (if (hasMotionLegCycle) freq else walkSpeed)
        val animPhase = qLocalT * freq
        val walkStride = if (isStepping) sin(walkPhase) else 0f
        val frontStepL = if (isFrontBackWalk) max(0f, sin(walkPhase)) else 0f
        val frontStepR = if (isFrontBackWalk) max(0f, -sin(walkPhase)) else 0f
        val walkSwayX = if (isFrontBackWalk) cos(walkPhase) * 3.0f else 0f
        val walkRoll = if (isFrontBackWalk) cos(walkPhase) * 0.022f else 0f

        var facing = if (inst.optInt("facing", 1) < 0) -1f else 1f
        if (beatFlipFacing) facing = -facing
        if (isWalking && inst.optBoolean("autoFace", true) && (abs(endX - startX) > 0.02f || abs(pathSample.tx) > 0.02f) && !isFront && !isBack) {
            facing = if (abs(pathSample.tx) > 0.01f) (if (pathSample.tx >= 0f) 1f else -1f) else (if (endX >= startX) 1f else -1f)
        }

        val species = rig.optString("species", "human")
        if (CreatureCatalog.isCreature(species)) {
            CreatureRenderer.drawCreature(
                canvas = canvas,
                proj = proj,
                shot = shot,
                inst = inst,
                rig = rig,
                mot = mot,
                expr = expr,
                speciesRaw = species,
                view = view,
                cx = cx,
                cy = cy,
                baseScaleRaw = baseScale,
                facing = facing,
                entAlpha = entAlpha,
                rimColor = rimColor,
                rimSide = rimSide,
                windAmt = windAmt,
                isSelected = isSelected,
                isWalking = isWalking,
                walkPhase = walkPhase,
                localT = localT,
                talking = talking,
                lipSyncLevel = lipSyncLevel,
                curVfx = curVfx,
                beatColorTint = beatColorTint,
                renderStyle = renderStyle
            )
            return
        }

        // Reactive gaze (explicit look_at OR automatic listener gaze toward active speaker)
        var gazeX = 0f
        var gazeY = 0f
        val shotCast = shot.optJSONArray("cast")
        when (lookAt) {
            "camera" -> gazeX = if (isFront) 0f else -1.2f
            "left" -> gazeX = -2.5f * facing
            "right" -> gazeX = 2.5f * facing
            "up" -> gazeY = -1.8f
            "down" -> gazeY = 1.8f
            else -> if (shotCast != null) {
                var tgt: JSONObject? = null
                for (i in 0 until shotCast.length()) {
                    val c = shotCast.optJSONObject(i) ?: continue
                    if (c === inst) continue
                    if (lookAt.isNotBlank() && c.optString("actor") == lookAt) { tgt = c; break }
                    if (lookAt.isBlank() && !talking && c.optBoolean("talking", false)) { tgt = c; break }
                }
                if (tgt != null) {
                    val tx0 = tgt.optDouble("x", 0.5).toFloat()
                    val tx1 = tgt.optDouble("x1", tx0.toDouble()).toFloat()
                    val ty0 = tgt.optDouble("y", 0.83).toFloat()
                    val ty1 = tgt.optDouble("y1", ty0.toDouble()).toFloat()
                    val ddx = (tx0 + (tx1 - tx0) * prog) - curX
                    val ddy = (ty0 + (ty1 - ty0) * prog) - curY
                    gazeX = (ddx * 7.5f * facing).coerceIn(-2.6f, 2.6f)
                    gazeY = (ddy * 6.0f).coerceIn(-1.6f, 1.6f)
                }
            }
        }

        val walkBounce = when {
            isFrontBackWalk -> -abs(sin(walkPhase)) * 5.8f
            isStepping -> abs(walkStride) * 4.2f - 2.1f
            else -> 0f
        }
        val bobAmp = mot.optDouble("bobAmp", 1.8).toFloat().coerceIn(0f, 14.0f)
        val bob = mot.optDouble("bobY", 0.0).toFloat() + sin(animPhase) * bobAmp + walkBounce
        val shiver = mot.optDouble("shiver", 0.0).toFloat()
        val shiv = if (shiver > 0f) sin(localT * 42f) * shiver * 0.8f else 0f

        val spPose = beatSpPose ?: inst.optString("special_pose")
        val hipShiftY = when {
            spPose == "curled_fetal" -> 64f
            spPose == "crawling_floor" -> 76f
            spPose == "praying_kneel" || posture == "kneel" -> 46f
            spPose == "driving_seat" || posture == "sit" -> 34f
            spPose == "lounging_recline" -> 44f
            else -> 0f
        }

        // Directional grounded contact shadow (skip standing dot when lying/sleeping horizontally)
        val shadowLift = max(0f, -bob * 0.015f).coerceAtMost(0.45f)
        val shDirX = when (rimSide) { "left" -> 10f; "right" -> -10f; else -> 0f } * baseScale
        val shadowRadX = 42f * baseScale * (1f - shadowLift * 0.48f)
        val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(((48 * (1f - shadowLift)) * entAlpha).toInt(), 0, 0, 0)
        }
        if (spPose == "sleeping_bed" || spPose == "lying_floor") {
            shPaint.color = Color.argb((64 * entAlpha).toInt(), 0, 0, 0)
            val shOffY = if (spPose == "sleeping_bed") -94f else -16f
            canvas.drawOval(RectF(cx - 125f * baseScale, cy + (shOffY - 12f) * baseScale, cx + 195f * baseScale, cy + (shOffY + 14f) * baseScale), shPaint)
        } else {
            canvas.drawOval(
                RectF(cx + shDirX * 1.15f - shadowRadX * 1.24f, cy - 10f * baseScale, cx + shDirX * 1.15f + shadowRadX * 1.24f, cy + 14.5f * baseScale),
                shPaint
            )
            shPaint.color = Color.argb(((108 * (1f - shadowLift)) * entAlpha).toInt(), 0, 0, 0)
            canvas.drawOval(
                RectF(cx + shDirX * 0.65f - shadowRadX * 0.94f, cy - 7.5f * baseScale, cx + shDirX * 0.65f + shadowRadX * 0.94f, cy + 11.2f * baseScale),
                shPaint
            )
        }

        val po = AnimationEnhancers.getPoseOverrides(inst)
        val sq = AnimationEnhancers.computeSquashStretch(
            motId = inst.optString("motion", "idle"),
            walkPhase = walkPhase,
            localT = qLocalT,
            isWalking = isWalking,
            isHorizontalPose = isHorizontalPose,
            manualSquash = po.optDouble("squash", 0.0).toFloat()
        )
        val (headOffX, headOffY) = AnimationEnhancers.getPoseHandleOffset(inst, "head")
        val isSleepingPose = spPose == "sleeping_bed" || spPose == "lying_floor"
        val isNightmare = inst.optString("motion").lowercase().contains("nightmare") || inst.optString("expression").lowercase() == "fear"
        val isDrivingPose = spPose == "driving_seat" || inst.optString("motion").lowercase().contains("driving")
        val driveRumble = if (isDrivingPose) sin(localT * 19f) * 1.1f else 0f

        val layerAlpha = if (entAlpha < 0.99f) canvas.saveLayerAlpha(null, (entAlpha * 255).toInt()) else canvas.save()
        canvas.translate(cx + (shiv + walkSwayX) * baseScale, cy + driveRumble * baseScale)
        // Keep sleeping orientation consistent so head rests cleanly on the LEFT pillow matching bedroom/hospital_bed!
        val effFacing = if (isSleepingPose) 1f else facing
        canvas.scale(effFacing * baseScale * mBodyW * sq.scaleX, baseScale * mHeight * sq.scaleY)
        if (headOffX != 0f || headOffY != 0f) {
            canvas.rotate((headOffX * 0.18f).coerceIn(-22f, 22f))
        }
        if (walkRoll != 0f && !isSleepingPose) canvas.rotate((walkRoll * 180.0 / PI).toFloat())
        when (spPose) {
            "sleeping_bed" -> {
                // Pivot around torso center: at y=0.81, head lands dead-center on LEFT pillow & body lies flat on mattress under duvet!
                canvas.translate(92f, -102f)
                canvas.rotate(-90f)
            }
            "lying_floor" -> {
                canvas.translate(92f, -24f)
                canvas.rotate(-90f)
            }
            "falling_air" -> canvas.rotate(sin(localT * 3f) * 18f - 32f)
            "crawling_floor" -> canvas.rotate(62f)
            "lounging_recline" -> canvas.rotate(-22f)
            "peeking_corner" -> canvas.rotate(12f)
        }
        val bodyRot = inst.optDouble("body_rot", 0.0).toFloat() + mot.optDouble("body_rot", 0.0).toFloat()
        if (bodyRot != 0f) canvas.rotate(bodyRot)

        // Deterministic blink seed per actor (force peacefully closed eyes when sleeping!)
        var actorSeed = 0
        for (ch in aid) actorSeed = (actorSeed * 31 + ch.code) % 997
        val blinkInt = 2.4f + (actorSeed % 7) * 0.16f
        val blinkOff = 0.75f + (actorSeed % 5) * 0.22f
        val blinkFactor = if (spPose == "sleeping_bed" && !isNightmare) {
            0f
        } else if (localT > 0.35f) {
            val cT = (localT + blinkOff) % blinkInt
            when {
                cT < 0.065f -> 1f - cT / 0.065f
                cT < 0.13f -> 0f
                cT < 0.22f -> (cT - 0.13f) / 0.09f
                else -> 1f
            }
        } else 1f

        val inkStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = ink; strokeWidth = 2.0f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        // =====================================================================
        // 1. ARTICULATED LEGS + SHOES / BOOTS / HEELS (FULL WALK + RUN CYCLE!)
        // =====================================================================
        val legOff = if (isSide) 3f else if (isFront || isBack) 12f else 7f
        val strideAmp = if (hasMotionLegCycle) min(0.54f, abs(ampLegL)) else if (isWalking) 0.40f else 0f
        val legSwingL = if (isStepping && !isFrontBackWalk) sin(walkPhase) * strideAmp else 0f
        val legSwingR = if (isStepping && !isFrontBackWalk) -sin(walkPhase) * (if (hasMotionLegCycle && abs(ampLegR) > 0.01f) min(0.54f, abs(ampLegR)) else strideAmp) else 0f
        // Swing-phase knee bend: bends naturally BACKWARD (+rad) while thigh swings forward under body (cos > 0),
        // and straightens smoothly for heel strike & planted stance!
        val kneeBendL = if (isStepping && !isFrontBackWalk) (0.06f + max(0f, cos(walkPhase)) * (strideAmp * 1.15f) + max(0f, -sin(walkPhase) - 0.35f) * 0.24f) else 0f
        val kneeBendR = if (isStepping && !isFrontBackWalk) (0.06f + max(0f, -cos(walkPhase)) * (strideAmp * 1.15f) + max(0f, sin(walkPhase) - 0.35f) * 0.24f) else 0f
        var hipLA = mot.optDouble("hipL", 0.0).toFloat() - legSwingL
        var kneeLA = mot.optDouble("kneeL", 0.0).toFloat() + kneeBendL
        var hipRA = mot.optDouble("hipR", 0.0).toFloat() - legSwingR
        var kneeRA = mot.optDouble("kneeR", 0.0).toFloat() + kneeBendR
        var thighScL = 1.0f
        var thighScR = 1.0f
        var calfScL = 1.0f
        var calfScR = 1.0f
        var stepLiftL = frontStepL * 14f
        var stepLiftR = frontStepR * 14f
        var shoeScL = 1.0f
        var shoeScR = 1.0f
        var backL = !isFront && !isBack
        var backR = false

        if (isFrontBackWalk) {
            hipLA = 0f; kneeLA = 0f
            hipRA = 0f; kneeRA = 0f
            thighScL = 1.0f - frontStepL * 0.22f; calfScL = 1.0f - frontStepL * 0.14f
            thighScR = 1.0f - frontStepR * 0.22f; calfScR = 1.0f - frontStepR * 0.14f
            shoeScL = 1.0f + (frontStepL - frontStepR) * 0.12f
            shoeScR = 1.0f + (frontStepR - frontStepL) * 0.12f
            backL = frontStepR > 0.18f
            backR = frontStepL > 0.18f
        } else if (isSitting || posture == "sit") {
            if (isFront || isBack) {
                hipLA = 0.06f; kneeLA = 0f; thighScL = 0.48f
                hipRA = -0.06f; kneeRA = 0f; thighScR = 0.48f
            } else {
                hipLA = -1.32f; kneeLA = 1.34f
                hipRA = -1.24f; kneeRA = 1.28f
            }
        } else if (isKneeling || posture == "kneel") {
            if (isFront || isBack) {
                hipLA = 0.06f; kneeLA = 0f; thighScL = 0.56f
                hipRA = -0.06f; kneeRA = 0f; thighScR = 0.56f
            } else {
                hipLA = -0.08f; kneeLA = 1.52f
                hipRA = -1.22f; kneeRA = 1.26f
            }
        } else if (posture == "lean" && !isFront && !isBack) {
            hipLA = -0.22f; kneeLA = 0.34f
            hipRA = 0.10f; kneeRA = 0.04f
        }
        if (!isFront && !isBack) {
            when (spPose) {
                "curled_fetal" -> { hipLA = -2.05f; kneeLA = 2.28f; hipRA = -1.92f; kneeRA = 2.18f }
                "sleeping_bed" -> { hipLA = -0.24f; kneeLA = 0.42f; hipRA = -0.10f; kneeRA = 0.18f }
                "lying_floor" -> { hipLA = -0.18f; kneeLA = 0.34f; hipRA = 0.12f; kneeRA = 0.08f }
                "falling_air" -> {
                    val fl = sin(localT * 5.2f) * 0.25f
                    hipLA = -0.58f + fl; kneeLA = 0.85f; hipRA = 0.28f - fl; kneeRA = 0.42f
                }
                "crawling_floor" -> { hipLA = -1.15f; kneeLA = 1.65f; hipRA = -0.55f; kneeRA = 1.15f }
                "lounging_recline" -> { hipLA = -0.52f; kneeLA = 0.86f; hipRA = -0.14f; kneeRA = 0.18f }
            }
            // Hard anatomical knee clamp: knees ONLY bend backward (+rad), NEVER opposite/hyperextended!
            kneeLA = kneeLA.coerceIn(0f, 2.30f)
            kneeRA = kneeRA.coerceIn(0f, 2.30f)
        } else {
            // In front/back view, keep legs vertically aligned so knees never splay sideways
            kneeLA = 0f
            kneeRA = 0f
            if (poseType == "kick") {
                val kp = max(0f, sin(animPhase))
                hipLA = 0.03f; hipRA = -0.04f
                thighScR = 1.0f - kp * 0.44f
                calfScR = 1.0f - kp * 0.22f
                stepLiftR = kp * 26f
                shoeScR = 1.0f + kp * 0.26f
            } else if (!isFrontBackWalk && !isSitting && !isKneeling) {
                hipLA = 0.02f; hipRA = -0.02f
            }
        }

        fun drawLeg(ox: Float, hipA: Float, kneeA: Float, isBackLimb: Boolean, thighSc: Float, calfSc: Float, frontLift: Float, shoeSc: Float) {
            val col = if (isBackLimb) secondarySh else secondary
            val colSh = shadeColor(col, -18)
            val tLen = max(24f, 56f * thighSc - frontLift * 0.40f)
            val cLen = max(28f, 55f * calfSc - frontLift * 0.30f)
            canvas.save()
            canvas.translate(ox, -112f + hipShiftY + bob - frontLift * 0.28f)
            canvas.rotate((hipA * 180.0 / PI).toFloat())
            drawSeamlessTwoBoneLimb(
                canvas,
                12.5f * legScale, 11.2f * legScale, 8.8f * legScale, tLen, 3f, kneeA,
                8.6f * legScale, 9.4f * legScale, 6.0f * legScale, cLen,
                col, colSh, if (isBackLimb) null else rimCol, ink, 2.3f, true
            )
            canvas.translate(0f, tLen - 3f)
            canvas.rotate((kneeA * 180.0 / PI).toFloat())
            canvas.translate(0f, cLen - 2f)
            val ankleCounter = if (isFrontBackWalk) -(hipA + kneeA) * 0.25f else -(hipA + kneeA) * 0.82f
            canvas.rotate((ankleCounter * 180.0 / PI).toFloat())
            if (shoeSc != 1.0f) canvas.scale(shoeSc, shoeSc)
            drawShoe(canvas, shoeCol, ink, isBackLimb, view, footwear, skin)
            canvas.restore()
        }

        if (isFrontBackWalk && frontStepL > frontStepR) {
            drawLeg(legOff, hipRA, kneeRA, backR, thighScR, calfScR, stepLiftR, shoeScR)
            drawLeg(-legOff, hipLA, kneeLA, backL, thighScL, calfScL, stepLiftL, shoeScL)
        } else if (!isFront && !isBack) {
            drawLeg(legOff, hipLA, kneeLA, true, thighScL * 0.96f, calfScL * 0.96f, 0f, 0.94f)
            drawLeg(-legOff * 0.65f, hipRA, kneeRA, false, thighScR, calfScR, 0f, 1.0f)
        } else {
            drawLeg(-legOff, hipLA, kneeLA, backL, thighScL, calfScL, stepLiftL, shoeScL)
            drawLeg(legOff, hipRA, kneeRA, backR, thighScR, calfScR, stepLiftR, shoeScR)
        }

        // Seamless pelvis bridge
        if (outfit != "saree" && outfit != "lehenga" && outfit != "evening_gown") {
            val pelvW = if (isSide) 14.5f * legScale else (legOff + 11.5f * legScale)
            fillP.color = secondary
            canvas.drawOval(RectF(-pelvW, -112f + hipShiftY + bob - 13.5f * legScale, pelvW, -112f + hipShiftY + bob + 13.5f * legScale), fillP)
        }

        // =====================================================================
        // 2. TORSO, WAIST, BACK HAIR & ARMS (PROFESSIONAL ACTING KINEMATICS)
        // =====================================================================
        val animCurve = mot.optString("curve", if (isStepping) "bounce" else "smooth")
        fun animWave(p: Float, curve: String): Float = when (curve) {
            "snap" -> kotlin.math.tanh((sin(p) * 2.15f).toDouble()).toFloat()
            "bounce" -> (sin(p) * 0.82f + sin(p * 2f - 0.55f) * 0.18f)
            "breath" -> (sin(p) * 0.78f + sin(p * 0.5f + 0.9f) * 0.22f)
            else -> (sin(p) * 0.88f + sin(p * 2f) * 0.12f)
        }
        val breathPhase = localT * 1.95f + actorSeed * 0.07f
        val breath = sin(breathPhase) * 0.78f + sin(breathPhase * 0.5f + 0.9f) * 0.22f
        val breathBob = if (isStepping) 0f else breath * 1.35f
        val phaseOffsetR = mot.optDouble("phaseOffsetR", if (hasMotionLegCycle) PI else 0.45).toFloat()
        val elbowLag = mot.optDouble("elbowLag", 0.62).toFloat()
        val ampTorso = mot.optDouble("ampTorso", 0.0).toFloat()
        val ampHead = mot.optDouble("ampHead", 0.0).toFloat()
        val waveClock = if (isStepping && hasMotionLegCycle) walkPhase else animPhase
        val torsoWave = animWave(waveClock + 0.22f, animCurve)
        val torsoOsc = torsoWave * ampTorso + breath * 0.012f + (if (isStepping) cos(walkPhase * 2f) * 0.014f else 0f)
        val liveHeadTilt = mot.optDouble("headTilt", 0.0).toFloat() +
            animWave(waveClock - 0.35f, animCurve) * ampHead -
            torsoOsc * 0.30f +
            breath * 0.012f +
            (if (talking) (sin(localT * 3.8f + actorSeed) * 0.026f + sin(localT * 1.9f + actorSeed) * 0.016f) else 0f)

        canvas.save()
        canvas.translate(0f, -112f + hipShiftY + bob + breathBob)
        val rawTorsoLean = mot.optDouble("torsoLean", 0.0).toFloat()
        var appliedTorsoRotDeg = 0f
        var appliedTorsoScaleY = 1f
        if ((isFront || isBack) && !isHorizontalPose) {
            appliedTorsoRotDeg = (torsoOsc * 0.72f * 180.0 / PI).toFloat()
            canvas.rotate(appliedTorsoRotDeg)
            val bowForeshorten = (1f - (abs(rawTorsoLean) * 0.18f)).coerceIn(0.84f, 1.0f)
            if (bowForeshorten < 0.995f) {
                canvas.scale(1f, bowForeshorten)
                appliedTorsoScaleY = bowForeshorten
            }
        } else {
            appliedTorsoRotDeg = ((rawTorsoLean + torsoOsc) * 180.0 / PI).toFloat()
            canvas.rotate(appliedTorsoRotDeg)
        }

        val atts = rig.optJSONArray("attachments")
        val ampArmL = mot.optDouble("ampArmL", 0.025).toFloat()
        val ampArmR = mot.optDouble("ampArmR", 0.03).toFloat()
        val ampElbowL = mot.optDouble("ampElbowL", ampArmL * 0.55).toFloat()
        val ampElbowR = mot.optDouble("ampElbowR", ampArmR * 0.55).toFloat()
        val walkArmSwing = if (isStepping && !hasMotionLegCycle) walkStride * 0.30f else 0f
        val speakGest = if (talking && !isStepping && abs(ampArmR) < 0.12f) {
            (sin(localT * 3.4f + actorSeed) * 0.065f + sin(localT * 1.65f + actorSeed * 0.3f) * 0.036f)
        } else 0f
        val armWaveL = animWave(waveClock, animCurve)
        val elWaveL = animWave(waveClock - elbowLag, animCurve)
        val armWaveR = animWave(waveClock + phaseOffsetR, animCurve)
        val elWaveR = animWave(waveClock + phaseOffsetR - elbowLag, animCurve)
        // Subtle organic shoulder breathing lift even on calm poses
        val shBreath = if (isStepping) 0f else breath * 0.014f
        var rawShL = mot.optDouble("shoulderL", 0.16).toFloat() + armWaveL * ampArmL - walkArmSwing + shBreath
        var rawElL = (mot.optDouble("elbowL", -0.22).toFloat() + elWaveL * ampElbowL - abs(walkArmSwing) * 0.24f - breath * 0.012f).coerceIn(-2.45f, 0f)
        var rawShR = mot.optDouble("shoulderR", 0.18).toFloat() + armWaveR * ampArmR + walkArmSwing - speakGest * 0.65f - shBreath
        var rawElR = (mot.optDouble("elbowR", -0.26).toFloat() + elWaveR * ampElbowR - abs(walkArmSwing) * 0.24f - speakGest * 0.95f + breath * 0.012f).coerceIn(-2.45f, 0f)
        // Pose Mode Analytical 2-Bone IK override (drag hands directly on stage!)
        val (hLdx, hLdy) = AnimationEnhancers.getPoseHandleOffset(inst, "handL")
        if (abs(hLdx) > 0.5f || abs(hLdy) > 0.5f) {
            val ikL = AnimationEnhancers.solveTwoBoneIK(0f, 0f, -12f + hLdx, 72f + hLdy, 44f, 40f, -1f)
            val a1 = kotlin.math.atan2(ikL.midY, ikL.midX) - (PI.toFloat() * 0.5f)
            val a2 = kotlin.math.atan2(ikL.endY - ikL.midY, ikL.endX - ikL.midX) - (PI.toFloat() * 0.5f)
            rawShL = -a1
            rawElL = (a1 - a2).coerceIn(-2.4f, 0.2f)
        }
        val (hRdx, hRdy) = AnimationEnhancers.getPoseHandleOffset(inst, "handR")
        if (abs(hRdx) > 0.5f || abs(hRdy) > 0.5f) {
            val ikR = AnimationEnhancers.solveTwoBoneIK(0f, 0f, 12f + hRdx, 72f + hRdy, 44f, 40f, 1f)
            val a1 = kotlin.math.atan2(ikR.midY, ikR.midX) - (PI.toFloat() * 0.5f)
            val a2 = kotlin.math.atan2(ikR.endY - ikR.midY, ikR.endX - ikR.midX) - (PI.toFloat() * 0.5f)
            rawShR = -a1
            rawElR = (a1 - a2).coerceIn(-2.4f, 0.2f)
        }

        // Smooth, zero-discontinuity view-aware solver for Front & Back arms!
        fun resolveFrontArm(side: String): FloatArray {
            val isL = side == "L"
            val w = if (isL) armWaveL else armWaveR
            val ew = if (isL) elWaveL else elWaveR
            val fKeySh = if (isL) "frontShL" else "frontShR"
            val fKeyEl = if (isL) "frontElL" else "frontElR"
            val fKeyAmp = if (isL) "frontAmpL" else "frontAmpR"
            val fKeyAmpEl = if (isL) "frontAmpElL" else "frontAmpElR"
            if (mot.has(fKeySh) || mot.has(fKeyEl)) {
                val baseSh = mot.optDouble(fKeySh, if (isL) 0.10 else -0.10).toFloat()
                val baseEl = mot.optDouble(fKeyEl, if (isL) 0.03 else -0.03).toFloat()
                val aSh = mot.optDouble(fKeyAmp, 0.03).toFloat()
                val aEl = mot.optDouble(fKeyAmpEl, 0.03).toFloat()
                return floatArrayOf(baseSh + w * aSh, baseEl + ew * aEl, 1f)
            }
            val sign = if (isL) 1f else -1f
            return when {
                isFrontBackWalk -> {
                    val flare = 0.11f + (if (isL) max(0f, -walkStride) else max(0f, walkStride)) * 0.04f
                    val scY = if (isL) (1f - walkStride * 0.07f) else (1f + walkStride * 0.07f)
                    floatArrayOf(sign * flare, sign * 0.035f, scY)
                }
                poseType == "symmetric_v" -> floatArrayOf(sign * (2.35f + w * 0.14f), sign * (-0.18f + ew * 0.12f), 1f)
                poseType == "chest_pair" -> floatArrayOf(sign * (0.44f + w * 0.04f), -sign * (1.42f + ew * 0.08f), 0.94f)
                poseType == "face_pair" -> floatArrayOf(sign * (0.48f + w * 0.05f), -sign * (2.10f + ew * 0.08f), 0.96f)
                poseType == "shrug" -> floatArrayOf(sign * (0.50f + w * 0.06f), -sign * (1.18f + ew * 0.06f), 1f)
                poseType == "two_talk" -> floatArrayOf(sign * (0.34f + w * 0.09f), -sign * (1.05f + ew * 0.14f), 0.95f)
                poseType == "one_arm_r" && !isL -> floatArrayOf(-1.65f + w * 0.18f, -0.24f + ew * 0.14f, 1f)
                poseType == "one_arm_l" && isL -> floatArrayOf(1.65f + w * 0.18f, 0.24f + ew * 0.14f, 1f)
                else -> floatArrayOf(sign * (0.10f + w * 0.025f), sign * (0.03f + ew * 0.015f), 1f)
            }
        }

        fun resolveBackArm(side: String): FloatArray {
            val isL = side == "L"
            val w = if (isL) armWaveL else armWaveR
            val ew = if (isL) elWaveL else elWaveR
            val bKeySh = if (isL) "backShL" else "backShR"
            val bKeyEl = if (isL) "backElL" else "backElR"
            val bKeyAmp = if (isL) "backAmpL" else "backAmpR"
            if (mot.has(bKeySh) || mot.has(bKeyEl)) {
                val baseSh = mot.optDouble(bKeySh, if (isL) 0.11 else -0.11).toFloat()
                val baseEl = mot.optDouble(bKeyEl, if (isL) 0.03 else -0.03).toFloat()
                val aSh = mot.optDouble(bKeyAmp, 0.03).toFloat()
                val scY = mot.optDouble(if (isL) "backScaleYL" else "backScaleYR", 1.0).toFloat()
                return floatArrayOf(baseSh + w * aSh, baseEl + ew * aSh * 0.6f, scY)
            }
            val sign = if (isL) 1f else -1f
            return when {
                isFrontBackWalk -> {
                    val flare = 0.11f + (if (isL) max(0f, -walkStride) else max(0f, walkStride)) * 0.05f
                    val scY = if (isL) (1f - walkStride * 0.065f) else (1f + walkStride * 0.065f)
                    floatArrayOf(sign * flare, sign * 0.035f, scY)
                }
                poseType == "symmetric_v" -> floatArrayOf(sign * (2.32f + w * 0.14f), sign * (-0.18f + ew * 0.10f), 1f)
                poseType == "chest_pair" -> floatArrayOf(sign * (0.24f + w * 0.03f), sign * 0.04f, 0.90f)
                poseType == "face_pair" -> floatArrayOf(sign * (0.34f + w * 0.04f), sign * 0.04f, 0.92f)
                poseType == "shrug" -> floatArrayOf(sign * (0.48f + w * 0.06f), -sign * (0.32f + ew * 0.05f), 1f)
                poseType == "two_talk" -> floatArrayOf(sign * (0.22f + w * 0.05f), sign * 0.03f, 0.93f)
                poseType == "one_arm_r" && !isL -> {
                    val baseR = if (rawShR < -1.1f) -abs(rawShR).coerceIn(1.1f, 2.65f) else -0.32f
                    floatArrayOf(baseR + w * 0.12f, -0.18f + ew * 0.10f, if (rawShR < -1.1f) 1f else 0.92f)
                }
                poseType == "one_arm_l" && isL -> {
                    val baseL = if (rawShL < -1.1f) abs(rawShL).coerceIn(1.1f, 2.65f) else 0.32f
                    floatArrayOf(baseL + w * 0.12f, 0.18f + ew * 0.10f, if (rawShL < -1.1f) 1f else 0.92f)
                }
                else -> floatArrayOf(sign * (0.11f + w * 0.025f), sign * 0.03f, 1f)
            }
        }

        val armAnchorX = shW * 0.74f
        val armAnchorY = -88f

        fun drawArm(
            ox: Float,
            oy: Float,
            shA: Float,
            elA: Float,
            boneName: String,
            isBackLimb: Boolean,
            thumbDir: Float,
            armScaleY: Float = 1f,
            isBackViewArm: Boolean = false
        ) {
            val baseGarment = if (outfit == "saree") shadeColor(primary, -16) else primary
            val slv = if (isBackLimb) shadeColor(baseGarment, -18) else baseGarment
            val slvSh = shadeColor(slv, -12)
            // Match torso's left-to-right gradient (+10 left -> -22 right) so shoulder blends cleanly
            val bridgeBase = if (isSide) baseGarment else if (ox < 0f) shadeColor(baseGarment, 6) else shadeColor(baseGarment, -14)
            val flipGrad = !isSide && ox < 0f
            val isShortSleeve = outfit == "dress" || outfit == "saree" || outfit == "lehenga" || outfit == "tank_top" || outfit == "polo_tee"
            val armSeam = if (isBackLimb || isBackViewArm) "closed" else if (isSide) "arm_side" else if (ox < 0f) "arm_left" else "arm_right"
            val sleeveSeam = if (isBackLimb || isBackViewArm) "closed" else if (isSide) "sleeve_side" else if (ox < 0f) "sleeve_left" else "sleeve_right"
            val bareSeam = if (isBackLimb || isBackViewArm) "leg" else if (isSide) "leg" else if (ox < 0f) "bare_left" else "bare_right"
            val bridgeSide = if (isSide) 0.35f else if (ox < 0f) 1f else -1f
            canvas.save()
            canvas.translate(ox, oy)
            canvas.rotate((shA * 180.0 / PI).toFloat())
            if (armScaleY != 1f) canvas.scale(1f, armScaleY)
            if (isShortSleeve) {
                val skinBase = if (isBackLimb) skinSh else skin
                val slvLen = if (outfit == "saree") 25f else if (outfit == "tank_top") 0f else 29f
                drawSeamlessTwoBoneLimb(
                    canvas,
                    6.6f * armScale, 5.9f * armScale, 5.0f * armScale, 45f, 2f, elA,
                    5.1f * armScale, 4.8f * armScale, 3.8f * armScale, 41f,
                    skinBase, skinDeep, if (isBackLimb) null else rimCol, ink, 1.8f, true,
                    seamMode = if (slvLen > 0f) bareSeam else armSeam,
                    socketBridgeColor = if (slvLen == 0f && !isBackLimb && !isBackViewArm) skinBase else null,
                    socketBridgeSide = bridgeSide,
                    flipGrad = flipGrad
                )
                if (slvLen > 0f) {
                    drawSeamlessTwoBoneLimb(
                        canvas,
                        7.4f * armScale, 6.8f * armScale, 5.9f * armScale, slvLen, 0f, 0f,
                        0f, 0f, 0f, 0f,
                        if (isBackLimb) slv else bridgeBase, slvSh, if (isBackLimb) null else rimCol, ink, 1.9f, true,
                        seamMode = sleeveSeam,
                        socketBridgeColor = if (!isBackLimb && !isBackViewArm) bridgeBase else null,
                        socketBridgeSide = bridgeSide,
                        flipGrad = flipGrad
                    )
                }
                if (outfit == "saree" && !isSil) {
                    fillP.color = accent
                    canvas.drawRect(-5.9f * armScale, slvLen - 3.0f, 5.9f * armScale, slvLen + 0.4f, fillP)
                    val zHi = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#FEF08A"); strokeWidth = 0.85f }
                    canvas.drawLine(-5.5f * armScale, slvLen - 1.3f, 5.5f * armScale, slvLen - 1.3f, zHi)
                }
                canvas.translate(0f, 44f)
                canvas.rotate((elA * 180.0 / PI).toFloat())
                if ((outfit == "saree" || outfit == "lehenga") && !isSil) {
                    val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = accent; strokeWidth = 1.9f }
                    canvas.drawLine(-4.2f * armScale, 34f, 4.2f * armScale, 34f, bp)
                    canvas.drawLine(-4.0f * armScale, 37.5f, 4.0f * armScale, 37.5f, bp)
                    bp.color = primary; bp.strokeWidth = 1.6f
                    canvas.drawLine(-4.1f * armScale, 35.8f, 4.1f * armScale, 35.8f, bp)
                }
            } else {
                drawSeamlessTwoBoneLimb(
                    canvas,
                    7.3f * armScale, 6.5f * armScale, 5.5f * armScale, 46f, 2f, elA,
                    5.5f * armScale, 5.3f * armScale, 4.1f * armScale, 42f,
                    if (isBackLimb) slv else bridgeBase, slvSh, if (isBackLimb) null else rimCol, ink, 1.95f, true,
                    seamMode = armSeam,
                    socketBridgeColor = if (!isBackLimb && !isBackViewArm) bridgeBase else null,
                    socketBridgeSide = bridgeSide,
                    flipGrad = flipGrad
                )
                // Subtle natural underarm cloth crease (only on near/visible front/3-4/side arm)
                if (!isBackLimb && !isBackViewArm && !isSil) {
                    val foldSide = if (isSide) 1f else if (ox < 0f) 1f else -1f
                    val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; color = alphaColor(slvSh, 0.52f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
                    }
                    canvas.drawPath(Path().apply {
                        moveTo(foldSide * 5.0f * armScale, 13f)
                        quadTo(foldSide * 2.1f * armScale, 15.5f, foldSide * 0.6f * armScale, 19.5f)
                    }, ap)
                }
                canvas.translate(0f, 44f)
                canvas.rotate((elA * 180.0 / PI).toFloat())
            }
            canvas.translate(0f, 40f)
            drawHand(canvas, skin, skinSh, ink, isBackLimb, thumbDir, handPose, isBackView = isBack)
            if (boneName == targetHandBone && handPropKind.isNotBlank() && !isSil) {
                val propSave = canvas.save()
                try {
                    // Anchor directly at the gripping palm center (wrist + 6.8px) instead of above the wrist
                    canvas.translate(0f, 6.8f)
                    if (handPropUpright) {
                        if (elA.isFinite()) canvas.rotate(-(elA * 180.0 / PI).toFloat())
                        if (armScaleY.isFinite() && armScaleY != 1f && abs(armScaleY) > 0.05f) canvas.scale(1f, 1f / armScaleY)
                        if (shA.isFinite()) canvas.rotate(-(shA * 180.0 / PI).toFloat())
                        if (appliedTorsoScaleY.isFinite() && appliedTorsoScaleY != 1f && abs(appliedTorsoScaleY) > 0.05f) canvas.scale(1f, 1f / appliedTorsoScaleY)
                        if (appliedTorsoRotDeg.isFinite()) canvas.rotate(-appliedTorsoRotDeg)
                    }
                    canvas.translate(
                        if (handPropOffX.isFinite()) handPropOffX else 0f,
                        if (handPropOffY.isFinite()) handPropOffY else 0f
                    )
                    if (handPropRot.isFinite()) canvas.rotate(handPropRot)
                    val safeSc = if (handPropScale.isFinite()) handPropScale.coerceIn(0.25f, 3.5f) else 1f
                    canvas.scale(safeSc, safeSc)
                    drawHandProp(
                        canvas = canvas,
                        prop = handPropKind,
                        ink = ink,
                        skin = if (isBackLimb) skinSh else skin,
                        localT = if (localT.isFinite()) localT else 0f,
                        view = view,
                        motionId = activeMotionId,
                        elA = if (elA.isFinite()) elA else 0f,
                        isRightHand = boneName == "handR",
                        thumbDir = thumbDir
                    )
                } catch (_: Throwable) {
                } finally {
                    canvas.restoreToCount(propSave)
                }
            }
            if (atts != null) {
                val suppressLegacyPhoneBox = boneName == targetHandBone && handPropKind in setOf("smartphone", "phone")
                for (i in 0 until atts.length()) {
                    val a = atts.optJSONObject(i) ?: continue
                    if (suppressLegacyPhoneBox && a.optBoolean("_choreProp", false)) continue
                    if (a.optString("bone") == boneName) drawVectorItem(canvas, a)
                }
            }
            canvas.restore()
        }

        // Far arm behind torso (3/4, side) AND BOTH back-view arms (drawn behind torso so shoulders stay seamless!)
        if (isSide) {
            drawArm(2.0f, -84.5f, rawShL, rawElL, "handL", true, -1f)
        } else if (isBack) {
            val backArmX = shW * 0.84f
            val backArmY = -88.5f
            val bL = resolveBackArm("L")
            val bR = resolveBackArm("R")
            drawArm(-backArmX, backArmY, bL[0], bL[1], "handL", false, 1f, armScaleY = bL[2], isBackViewArm = true)
            drawArm(backArmX, backArmY, bR[0], bR[1], "handR", false, -1f, armScaleY = bR[2], isBackViewArm = true)
        } else if (!isFront) {
            val keepCraftedFarArm = poseType in setOf("chest_pair", "face_pair", "symmetric_v", "two_talk", "shrug", "one_arm_l") ||
                mot.optDouble("shoulderL", 0.18) < -0.25
            val farSh = if (isStepping && !keepCraftedFarArm) (-walkStride * 0.28f - 0.08f)
                else rawShL
            val farEl = if (isStepping && !keepCraftedFarArm) (-0.24f - max(0f, walkStride) * 0.18f).coerceIn(-1.4f, 0f)
                else rawElL
            drawArm(armAnchorX + 0.5f, armAnchorY, farSh, farEl, "handL", true, -1f)
        }

        // Back hair volume behind torso (sleek_straight, hooded, long_flowing, ponytail, braids, afro, etc.)
        val sway = sin(localT * (2.4f + windAmt * 0.45f)) * (3.2f + windAmt * 2.8f) + windAmt * 2.0f + (if (isStepping) walkStride * 2.8f else 0f)
        if (!isBack && hStyle != "custom") {
            drawBackHair(canvas, hStyle, view, hairCol, hairHi, primarySh, accent, ink, sway, headScaleX, headScaleY, liveHeadTilt)
        }

        // Sculpted anatomical torso silhouette
        val isLongDress = outfit in setOf("evening_gown", "saree", "lehenga", "royal_robe", "wizard_cloak", "lawyer_robe")
        val isFlared = outfit == "a_line_dress" || outfit == "dress"
        val isLongCoat = outfit in setOf("trench_coat", "doctor_coat", "sherwani", "pirate_coat", "salwar_suit")
        val hemY = when {
            outfit == "saree" -> 98f
            isLongDress -> 92f
            isFlared -> 46f
            isLongCoat -> 54f
            outfit in setOf("kurta", "nehru_jacket", "dhoti_kurta") -> 28f
            else -> 4f
        }
        val hemW = when {
            outfit == "saree" -> hipW + (if (isSide) 6f else 10f)
            isFlared -> hipW + (if (isSide) 10f else 22f)
            isLongDress -> hipW + (if (isSide) 8f else 16f)
            isLongCoat -> hipW + (if (isSide) 4f else 7f)
            outfit in setOf("kurta", "nehru_jacket", "dhoti_kurta") -> hipW + (if (isSide) 3f else 5f)
            else -> hipW
        }
        val torsoPath = Path().apply {
            if (isSide) {
                moveTo(-shW * 0.72f, -92f)
                cubicTo(-shW * 0.34f, -103f, shW * 0.36f, -103f, shW * 0.78f, -91f)
                cubicTo(shW * 1.12f, -72f, waistW * 1.10f, -45f, waistW * 0.94f, -26f)
                cubicTo(waistW * 1.05f, -10f, hemW * 1.05f, hemY * 0.4f, hemW, hemY)
                quadTo(0f, hemY + 7f, -hemW, hemY)
                cubicTo(-hemW * 1.05f, hemY * 0.4f, -waistW * 0.95f, -14f, -waistW * 0.9f, -28f)
                cubicTo(-shW * 1.00f, -52f, -shW * 1.00f, -74f, -shW * 0.72f, -92f)
            } else {
                // Tangent-matched rounded shoulder slope merging smoothly into deltoid arm cap at y = -88
                moveTo(-shW * 0.36f, -101.5f)
                quadTo(0f, -104f, shW * 0.36f, -101.5f)
                cubicTo(shW * 0.62f, -100f, shW * 0.86f, -96.5f, shW * 0.94f, -86f)
                cubicTo(shW * 0.95f, -68f, waistW + 2.5f, -44f, waistW, -28f)
                cubicTo(waistW + 2f, -12f, hemW, hemY * 0.4f, hemW, hemY)
                quadTo(0f, hemY + 8f, -hemW, hemY)
                cubicTo(-hemW, hemY * 0.4f, -waistW - 2f, -12f, -waistW, -28f)
                cubicTo(-waistW - 2.5f, -44f, -shW * 0.95f, -68f, -shW * 0.94f, -86f)
                cubicTo(-shW * 0.86f, -96.5f, -shW * 0.62f, -100f, -shW * 0.36f, -101.5f)
            }
            close()
        }

        fillP.alpha = 255
        fillP.color = Color.WHITE
        fillP.shader = LinearGradient(-shW, -96f, shW, hemY, shadeColor(primary, 10), primarySh, Shader.TileMode.CLAMP)
        canvas.drawPath(torsoPath, fillP)
        fillP.shader = null

        // Two-tone graphic-novel garment shadow + comic ink fold lines
        if (isMotionComic && !isSil && !isBack) {
            canvas.save()
            canvas.clipPath(torsoPath)
            val gSign = if (rimSide == "left") 1f else -1f
            fillP.color = alphaColor(shadeColor(primary, -28), 0.42f)
            canvas.drawRect(if (gSign > 0f) shW * 0.08f else -shW * 1.2f, -106f, if (gSign > 0f) shW * 1.2f else 0f, hemY + 12f, fillP)
            fillP.alpha = 255
            val foldP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(ink, 0.65f); strokeWidth = 1.55f }
            val fpPath = Path().apply {
                moveTo(-shW * 0.78f, -82f); quadTo(-shW * 0.35f, -72f, -shW * 0.18f, -56f)
                moveTo(shW * 0.78f, -82f); quadTo(shW * 0.35f, -72f, shW * 0.18f, -56f)
                moveTo(-waistW * 0.72f, -32f); quadTo(-waistW * 0.18f, -26f, waistW * 0.25f, -34f)
            }
            canvas.drawPath(fpPath, foldP)
            canvas.restore()
        }
        canvas.drawPath(torsoPath, inkStroke)

        // Fabric pattern overlay clipped to torso
        if (pattern.isNotBlank() && !isSil && !isBack) {
            canvas.save()
            canvas.clipPath(torsoPath)
            val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alphaColor(accent, 0.34f); strokeWidth = 2.6f }
            when (pattern) {
                "stripes" -> {
                    var py = -96f
                    while (py < hemY) { canvas.drawLine(-hemW, py, hemW, py, pp); py += 12f }
                }
                "plaid" -> {
                    var px = -hemW
                    while (px < hemW) { canvas.drawLine(px, -104f, px, hemY, pp); px += 14f }
                    var py = -96f
                    while (py < hemY) { canvas.drawLine(-hemW, py, hemW, py, pp); py += 14f }
                }
                "polka" -> {
                    pp.style = Paint.Style.FILL
                    var py = -90f
                    while (py < hemY) {
                        var px = -hemW + (if (((py / 14f).toInt()) % 2 == 0) 6f else 13f)
                        while (px < hemW) { canvas.drawCircle(px, py, 2.8f, pp); px += 14f }
                        py += 14f
                    }
                }
                "camo" -> {
                    pp.style = Paint.Style.FILL; pp.color = alphaColor(shadeColor(primary, -34), 0.55f)
                    listOf(-18f to -70f, 10f to -45f, -12f to -18f, 14f to -82f).forEach { (ox, oy) ->
                        canvas.drawOval(RectF(ox - 12f, oy - 7f, ox + 12f, oy + 7f), pp)
                    }
                }
                "indian_border" -> {
                    pp.style = Paint.Style.FILL; pp.color = alphaColor(accent, 0.72f)
                    canvas.drawRect(-hemW, hemY - 12f, hemW, hemY - 4f, pp)
                }
            }
            canvas.restore()
        }

        // Detailed outfit overlays with dynamic wind + stride cloth sway
        val clothSway = sin(localT * (2.2f + windAmt * 0.5f)) * (2.8f + windAmt * 3.0f) + (if (isStepping) walkStride * 3.5f else 0f)
        if (!isBack && !isSil) {
            drawOutfitDetails(canvas, outfit, shW, waistW, hipW, hemW, hemY, primary, secondary, accent, skin, skinSh, ink, isFront, clothSway)
        } else if (isBack && !isSil) {
            drawBackOutfitDetails(canvas, outfit, shW, waistW, hemW, hemY, primary, accent, skinSh, ink, clothSway)
        }

        // Character physical condition overlays
        if (condition.isNotBlank() && !isSil) {
            canvas.save()
            canvas.clipPath(torsoPath)
            val cp = Paint(Paint.ANTI_ALIAS_FLAG)
            when (condition) {
                "rain_soaked" -> {
                    cp.color = Color.argb(65, 14, 116, 144); canvas.drawPath(torsoPath, cp)
                    cp.color = Color.argb(145, 186, 230, 253)
                    for (di in 0..5) {
                        val dx = -shW * 0.7f + di * shW * 0.28f
                        val dy = -82f + ((localT * 60f + di * 21f) % (hemY + 75f))
                        canvas.drawOval(RectF(dx - 1.5f, dy - 3.5f, dx + 1.5f, dy + 3.5f), cp)
                    }
                }
                "muddy" -> {
                    cp.color = Color.argb(130, 92, 64, 51)
                    canvas.drawOval(RectF(-hemW * 0.8f, hemY - 22f, -hemW * 0.1f, hemY + 6f), cp)
                    canvas.drawOval(RectF(hemW * 0.2f, hemY - 18f, hemW * 0.9f, hemY + 8f), cp)
                }
                "dusty" -> {
                    cp.color = Color.argb(72, 214, 196, 165); canvas.drawPath(torsoPath, cp)
                }
                "bandaged" -> {
                    cp.color = Color.parseColor("#E2E8F0")
                    canvas.drawRect(-waistW, -48f, waistW, -36f, cp)
                    cp.color = Color.parseColor("#EF4444"); canvas.drawCircle(0f, -42f, 2.5f, cp)
                }
            }
            canvas.restore()
        }

        // Rim light edge along torso
        if (rimCol != null && !isSil) {
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(rimCol, 0.46f); strokeWidth = 2.0f }
            val rPath = Path().apply {
                moveTo(shW * 0.90f, -86f); quadTo(waistW + 0.5f, -46f, hemW - 3f, hemY - 6f)
            }
            canvas.drawPath(rPath, rp)
        }

        if (hasCustomOutfit) {
            customOutfit!!.let { arr -> for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { drawVectorItem(canvas, it) } }
        }
        if (atts != null) {
            for (i in 0 until atts.length()) {
                val a = atts.optJSONObject(i) ?: continue
                if (a.optString("bone") == "torso") drawVectorItem(canvas, a)
            }
        }

        // (Back-view arms are now rendered cleanly behind the torso silhouette above.)

        // =====================================================================
        // 3. ANATOMICAL NECK & VIEW-AWARE HEAD + EXPRESSIVE FACE + HAIR
        // =====================================================================
        canvas.save()
        canvas.translate(0f, -98f)
        val neckW = if (isMotionComic) (if (isFem) 7.4f else if (build == "broad") 10.8f else 9.0f) else (if (isFem) 6.6f else if (build == "broad") 9.8f else 8.2f)
        val neckBaseW = neckW * (if (isSide) 1.05f else 1.18f)
        val neckTopShift = if (isSide) 2.2f else 0f
        val neckBotY = if (outfit in setOf("saree", "lehenga", "dress", "tank_top", "salwar_suit")) 3.5f else 0.8f
        val neckTopY = -30f

        val neckPath = Path().apply {
            if (isSide) {
                // Natural gentle forward cervical tilt in side profile
                moveTo(-neckBaseW * 0.92f, neckBotY)
                cubicTo(-neckW * 0.92f, -10f, -neckW * 0.80f + neckTopShift * 0.5f, -20f, -neckW * 0.72f + neckTopShift, neckTopY)
                lineTo(neckW * 0.82f + neckTopShift, neckTopY)
                cubicTo(neckW * 0.78f + neckTopShift * 0.6f, -18f, neckW * 0.84f, -9f, neckBaseW * 0.86f, neckBotY)
                quadTo(0f, neckBotY + 2.2f, -neckBaseW * 0.92f, neckBotY)
            } else {
                // Graceful concave hourglass neck flaring smoothly into trapezius/collar
                moveTo(-neckBaseW, neckBotY)
                cubicTo(-neckW * 0.90f, -7f, -neckW * 0.80f, -17f, -neckW * 0.82f, neckTopY)
                lineTo(neckW * 0.82f, neckTopY)
                cubicTo(neckW * 0.80f, -17f, neckW * 0.90f, -7f, neckBaseW, neckBotY)
                quadTo(0f, neckBotY + 2.0f, -neckBaseW, neckBotY)
            }
            close()
        }
        val neckSideStroke = Path().apply {
            if (isSide) {
                moveTo(-neckBaseW * 0.92f, neckBotY)
                cubicTo(-neckW * 0.92f, -10f, -neckW * 0.80f + neckTopShift * 0.5f, -20f, -neckW * 0.72f + neckTopShift, neckTopY)
                moveTo(neckW * 0.82f + neckTopShift, neckTopY)
                cubicTo(neckW * 0.78f + neckTopShift * 0.6f, -18f, neckW * 0.84f, -9f, neckBaseW * 0.86f, neckBotY)
            } else {
                moveTo(-neckBaseW, neckBotY)
                cubicTo(-neckW * 0.90f, -7f, -neckW * 0.80f, -17f, -neckW * 0.82f, neckTopY)
                moveTo(neckW * 0.82f, neckTopY)
                cubicTo(neckW * 0.80f, -17f, neckW * 0.90f, -7f, neckBaseW, neckBotY)
            }
        }
        fillP.alpha = 255
        fillP.color = Color.WHITE
        fillP.shader = LinearGradient(
            -neckW, -16f, neckW, 2f,
            intArrayOf(if (isBack) skinSh else shadeColor(skin, 4), if (isBack) shadeColor(skinSh, -8) else skin, shadeColor(skin, -14)),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(neckPath, fillP); fillP.shader = null
        if (!isLineless) {
            canvas.drawPath(neckSideStroke, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = skinLine; strokeWidth = 1.3f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            })
        }
        if (!isBack && !isSil) {
            // Soft curved cast shadow directly beneath the jaw/chin (clipped cleanly to neck)
            canvas.save()
            canvas.clipPath(neckPath)
            fillP.color = alphaColor(shadeColor(skin, -40), 0.30f)
            val chS = Path().apply {
                if (isSide) {
                    moveTo(-neckW * 0.85f + neckTopShift, neckTopY)
                    quadTo(neckW * 0.25f + neckTopShift, -11.5f, neckW * 1.1f + neckTopShift, -21f)
                    lineTo(neckW * 1.2f + neckTopShift, neckTopY)
                } else {
                    moveTo(-neckW * 1.05f, neckTopY)
                    quadTo(if (isFront) 0f else 1.2f, -10.5f, neckW * 1.05f, neckTopY)
                }
                close()
            }
            canvas.drawPath(chS, fillP)
            fillP.alpha = 255
            canvas.restore()

            // Delicate collarbone / tendon contour whisper (never harsh dark sticks)
            if (!isSide) {
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -36), 0.22f); strokeWidth = 1.05f; strokeCap = Paint.Cap.ROUND
                }
                canvas.drawPath(Path().apply {
                    moveTo(-neckW * 0.52f, -16f); quadTo(-neckW * 0.30f, -8f, -neckW * 0.16f, -2.5f)
                    moveTo(neckW * 0.52f, -16f); quadTo(neckW * 0.30f, -8f, neckW * 0.16f, -2.5f)
                }, tp)
            }
        }

        // Head pivot (raised cleanly so sculpted neck stays visible above collar in all views)
        val headPivotY = if (isMotionComic) (if (isFem) -50f else -49f) else -52f
        canvas.translate(if (isSide) 1.5f else 0f, headPivotY + (1f - headScale) * 12f)
        canvas.scale(headScaleX, headScaleY)
        canvas.rotate((liveHeadTilt * 180.0 / PI).toFloat())

        if (customBackHair != null && customBackHair.length() > 0) {
            for (i in 0 until customBackHair.length()) customBackHair.optJSONObject(i)?.let { drawVectorItem(canvas, it) }
        }

        val eyeOpen = expr.optDouble("eyeOpen", 1.0).toFloat().coerceIn(0f, 1.4f) * blinkFactor
        val squint = expr.optDouble("eyeSquint", 0.0).toFloat().coerceIn(0f, 1f)
        val lidAng = expr.optDouble("upperLidAngle", 0.0).toFloat()
        val pupilSc = expr.optDouble("pupilScale", 1.0).toFloat().coerceIn(0.45f, 1.35f)
        val bTilt = expr.optDouble("browTilt", 0.0).toFloat()
        val bLift = expr.optDouble("browLift", 0.0).toFloat()
        val bArch = expr.optDouble("browArch", 0.2).toFloat()
        val smirk = expr.optDouble("smirk", 0.0).toFloat()
        val mCurve = expr.optDouble("mouthCurve", 0.0).toFloat().coerceIn(-1f, 1f)
        val ttsTxtForViseme = shot.optString("tts_text").ifBlank { shot.optString("caption") }
        val viseme = AnimationEnhancers.computeViseme(ttsTxtForViseme, prog, qLocalT, talking, lipSyncLevel)
        val talkOpen = if (talking) viseme.openScale else 0f
        val mOpen = max(talkOpen, expr.optDouble("mouthOpen", 0.0).toFloat().coerceIn(0f, 1f))
        val mW = 10.5f * expr.optDouble("mouthWidth", 1.0).toFloat() * mMouthW * (if (talking) viseme.widthScale else 1f)
        val beardKind = rig.optString("beardStyle").ifBlank { rig.optString("facialHair") }

        if (isBack) {
            drawBackHead(canvas, isFem, isSil, isLineless, skinSh, hairCol, hairHi, primary, accent, hStyle, sway, ink, fillP, earStyle, mEarSize)
        } else if (isSide) {
            drawSideHead(
                canvas, isFem, isSil, isNoir, isLineless, skin, skinSh, skinDeep, skinLine, ink,
                irisCol, pupilCol, eyeCol, lipCol, hairCol, expr, eyeOpen, pupilSc, mOpen, mCurve,
                beardKind, mEyeSize, localT,
                eyeStyle, noseStyle, earStyle, browStyle, lipStyle, faceMark, mEarSize, mNoseSize
            )
        } else {
            drawFrontOr34Head(
                canvas, isFront, isFem, build, faceShape, mJaw, isSil, isNoir, isMotionComic, isLineless,
                skin, skinSh, skinDeep, skinLine, ink, rimCol, rimSide, irisCol, pupilCol, eyeCol, lipCol, hairCol,
                expr, eyeOpen, squint, lidAng, pupilSc, bTilt, bLift, bArch, smirk, mOpen, mCurve, mW,
                mEyeSize, mEyeSpace, mNoseSize, beardKind, localT, gazeX, gazeY,
                eyeStyle, noseStyle, earStyle, browStyle, lipStyle, faceMark, mEarSize
            )
            if (customFace != null) {
                for (i in 0 until customFace.length()) customFace.optJSONObject(i)?.let { drawVectorItem(canvas, it) }
            }
        }

        // Mustache overlay
        if (!isBack && !isSide && mustacheKind.isNotBlank() && !isSil) {
            drawMustache(canvas, mustacheKind, isFront, hairCol, ink)
        }

        // View-aware layered hairstyle (NEVER puts front bangs on side/back views!)
        if (hasCustomHair) {
            for (i in 0 until customHair!!.length()) customHair.optJSONObject(i)?.let { drawVectorItem(canvas, it) }
        } else if (hStyle != "bald" && !isBack) {
            if (isSide) {
                drawSideHair(canvas, hStyle, isFem, isSil, isLineless, hairCol, hairHi, primary, accent, ink, sway, rimCol)
            } else {
                drawFrontHair(canvas, hStyle, view, isFront, isFem, isSil, isLineless, hairCol, hairHi, primary, accent, ink, skinDeep, sway, rimCol)
            }
        }

        // Hat / headgear overlay
        if (hatStyle.isNotBlank() && !isSil) {
            drawHat(canvas, hatStyle, isFront, isSide, isBack, primary, secondary, accent, ink)
        }

        // Traditional accessories: bindi, jhumka, eyewear (9 styles!), face conditions
        if (!isBack && !isSil) {
            if ("bindi" in accList && !isSide) {
                val bx = if (isFront) 0f else 7.5f
                fillP.color = Color.parseColor("#DC2626")
                canvas.drawOval(RectF(bx - 2.0f, -15.7f, bx + 2.0f, -10.7f), fillP)
                canvas.drawOval(RectF(bx - 2.0f, -15.7f, bx + 2.0f, -10.7f), Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#FEF08A"); strokeWidth = 0.8f })
            }
            if ("jhumka" in accList) {
                val jSway = sin(localT * 3.2f) * 4.5f
                val ears = if (isFront) listOf(-24.5f to 2f, 24.5f to 2f) else if (isSide) listOf(-5f to 3f) else listOf(-22.5f to 2f)
                ears.forEach { (ex, ey) ->
                    canvas.save(); canvas.translate(ex, ey); canvas.rotate(jSway)
                    fillP.color = Color.parseColor("#EAB354")
                    val js = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#78350F"); strokeWidth = 1.0f }
                    canvas.drawCircle(0f, 1.5f, 2.2f, fillP); canvas.drawCircle(0f, 1.5f, 2.2f, js)
                    val bell = Path().apply {
                        moveTo(-1.2f, 3.5f); quadTo(-4.8f, 7.5f, -4.5f, 10.5f); lineTo(4.5f, 10.5f); quadTo(4.8f, 7.5f, 1.2f, 3.5f); close()
                    }
                    canvas.drawPath(bell, fillP); canvas.drawPath(bell, js)
                    fillP.color = Color.parseColor("#FEF9C3")
                    listOf(-3.2f, -1.1f, 1.1f, 3.2f).forEach { px -> canvas.drawCircle(px, 11.4f, 0.9f, fillP) }
                    canvas.restore()
                }
            }
            val effectiveEyewear = when {
                eyewearKind.isNotBlank() -> eyewearKind
                "sunglasses" in accList -> "sunglasses"
                "glasses" in accList -> "square_thick"
                else -> ""
            }
            if (effectiveEyewear.isNotBlank() && !isSide) {
                drawEyewear(canvas, effectiveEyewear, isFront, ink)
            }
            if (condition == "bruised" && !isSide) {
                fillP.color = Color.argb(120, 88, 28, 135)
                canvas.drawOval(RectF(6f, -3f, 20f, 7f), fillP)
            } else if (condition == "bandaged" && !isSide) {
                fillP.color = Color.parseColor("#F1F5F9")
                canvas.save(); canvas.rotate(-14f); canvas.drawRect(-16f, -20f, 10f, -12f, fillP); canvas.restore()
            } else if (condition == "sweaty" && !isSide) {
                fillP.color = Color.argb(180, 125, 211, 252)
                canvas.drawOval(RectF(-18f, -12f + ((localT * 14f) % 10f), -14f, -6f + ((localT * 14f) % 10f)), fillP)
            }
        }

        // Head attachments
        if (atts != null) {
            for (i in 0 until atts.length()) {
                val a = atts.optJSONObject(i) ?: continue
                if (a.optString("bone") == "head") drawVectorItem(canvas, a)
            }
        }
        canvas.restore() // head

        // Near / Front Arm(s)
        if (isSide) {
            drawArm(1.0f, -84.5f, rawShR, rawElR, "handR", false, 1f)
        } else if (!isFront && !isBack) {
            drawArm(-armAnchorX, armAnchorY, rawShR, rawElR, "handR", false, 1f)
        } else if (isFront) {
            val fL = resolveFrontArm("L")
            val fR = resolveFrontArm("R")
            drawArm(-armAnchorX, armAnchorY, fL[0], fL[1], "handL", false, 1f, armScaleY = fL[2])
            drawArm(armAnchorX, armAnchorY, fR[0], fR[1], "handR", false, -1f, armScaleY = fR[2])
        }

        canvas.restore() // torso

        // Pulsing color aura / tint overlay (e.g. "Angry body animation with color")
        if (beatColorTint.isNotBlank() && !isSil) {
            val tintCol = ProjectEngine.parseColorSafe(beatColorTint, Color.parseColor("#EF4444"))
            val pulse = 0.24f + 0.14f * abs(sin(localT * 7.5f))
            val aura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    0f, -150f, 130f,
                    intArrayOf(alphaColor(tintCol, pulse), alphaColor(tintCol, pulse * 0.45f), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(0f, -150f, 135f, aura)
        }

        // Selection gizmo
        if (isSelected) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = Color.parseColor("#F59E0B"); strokeWidth = 2.5f
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 5f), 0f)
            }
            canvas.drawRect(-shW - 14f, -310f, shW + 14f, 12f, gp)
        }
        canvas.restoreToCount(layerAlpha) // actor world transform

        // VFX icon above head
        if (curVfx.isNotBlank()) {
            val sym = when (curVfx) {
                "shock" -> "⚡"; "excl" -> "!"; "quest" -> "?"; "anger" -> "💢"
                "sparkle" -> "✨"; "hearts" -> "❤"; "lightbulb" -> "💡"; "sweat_drop" -> "💧"; "zzz" -> "Zz"; else -> ""
            }
            if (sym.isNotEmpty()) {
                val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 26f * baseScale; textAlign = Paint.Align.CENTER; color = Color.parseColor("#FACC15"); isFakeBoldText = true
                }
                canvas.drawText(sym, cx + 28f * baseScale, cy - 300f * baseScale + sin(localT * 6f) * 6f * baseScale, vp)
            }
        }
    }

    private fun drawBackOutfitDetails(
        canvas: Canvas, outfit: String, shW: Float, waistW: Float, hemW: Float, hemY: Float,
        primary: Int, accent: Int, skinSh: Int, ink: Int, clothSway: Float
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(ink, 0.42f); strokeWidth = 1.35f; strokeCap = Paint.Cap.ROUND
        }
        when (outfit) {
            "saree", "lehenga" -> {
                val sw = clothSway * 0.35f
                // Curved back choli neckline
                fp.color = skinSh
                val nk = Path().apply { moveTo(-11f, -98f); quadTo(0f, -81f, 11f, -98f); close() }
                canvas.drawPath(nk, fp); canvas.drawPath(nk, sp)
                // Zari blouse hem piping + subtle back waist band
                fp.color = accent
                val band = Path().apply {
                    moveTo(-waistW - 1f, -50f); quadTo(0f, -46f, waistW + 1f, -50f)
                    lineTo(waistW + 1f, -46f); quadTo(0f, -42f, -waistW - 1f, -46f); close()
                }
                canvas.drawPath(band, fp)
                // Subtle back skirt folds
                val foldP = Paint(sp).apply { color = alphaColor(shadeColor(primary, -34), 0.46f); strokeWidth = 1.2f }
                floatArrayOf(-12f, -4f, 4f, 12f).forEach { fx ->
                    canvas.drawPath(Path().apply { moveTo(fx, -40f); quadTo(fx * 1.15f + sw * 0.4f, hemY * 0.4f, fx * 1.35f + sw, hemY - 12f) }, foldP)
                }
                // Gold zari bottom hem border
                fp.color = accent
                canvas.drawPath(Path().apply {
                    moveTo(-hemW + 1f, hemY - 12f); quadTo(sw * 0.5f, hemY - 4f, hemW - 1f, hemY - 12f)
                    lineTo(hemW, hemY - 1f); quadTo(sw * 0.5f, hemY + 7f, -hemW, hemY - 1f); close()
                }, fp)
            }
            "salwar_suit", "kurta", "sherwani", "nehru_jacket" -> {
                val zp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(accent, 0.72f); strokeWidth = 2.0f }
                canvas.drawPath(Path().apply { moveTo(-shW * 0.65f, -84f); quadTo(0f, -79f, shW * 0.65f, -84f) }, sp)
                canvas.drawPath(Path().apply { moveTo(-hemW + 2f, hemY - 7f); quadTo(0f, hemY, hemW - 2f, hemY - 7f) }, zp)
            }
            "hoodie" -> {
                // Draped back hood resting over upper back
                fp.color = shadeColor(primary, -16)
                val hd = Path().apply {
                    moveTo(-shW * 0.48f, -99f); quadTo(0f, -104f, shW * 0.48f, -99f)
                    cubicTo(shW * 0.44f, -74f, 16f, -66f, 0f, -66f)
                    cubicTo(-16f, -66f, -shW * 0.44f, -74f, -shW * 0.48f, -99f); close()
                }
                canvas.drawPath(hd, fp); canvas.drawPath(hd, sp)
            }
            else -> {
                // Crisp back shoulder yoke + subtle center seam for shirts/jackets/suits
                val yoke = Path().apply {
                    moveTo(-shW * 0.76f, -82f); quadTo(0f, -76f, shW * 0.76f, -82f)
                    moveTo(0f, -76f); lineTo(0f, hemY - 4f)
                }
                canvas.drawPath(yoke, sp)
            }
        }
    }

    private fun drawOutfitDetails(
        canvas: Canvas, outfit: String, shW: Float, waistW: Float, @Suppress("UNUSED_PARAMETER") hipW: Float, hemW: Float, hemY: Float,
        primary: Int, @Suppress("UNUSED_PARAMETER") secondary: Int, accent: Int, skin: Int, skinSh: Int, ink: Int, isFront: Boolean,
        clothSway: Float = 0f
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 1.6f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }

        when (outfit) {
            "saree" -> {
                val zari = accent
                val blouseCol = shadeColor(primary, -16)
                val blouseDark = shadeColor(primary, -32)
                val silkLight = shadeColor(primary, 16)
                val silkFold = shadeColor(primary, -34)

                // Choli blouse
                fp.shader = LinearGradient(-shW, -96f, shW, -50f, intArrayOf(blouseDark, blouseCol, shadeColor(blouseCol, 10)), null, Shader.TileMode.CLAMP)
                val bl = Path().apply {
                    moveTo(-shW + 1f, -94f); quadTo(0f, -102f, shW - 1f, -94f)
                    cubicTo(shW + 1f, -72f, waistW + 2f, -56f, waistW + 1f, -49f)
                    quadTo(0f, -45f, -waistW - 1f, -49f); cubicTo(-waistW - 2f, -56f, -shW - 1f, -72f, -shW + 1f, -94f); close()
                }
                canvas.drawPath(bl, fp); fp.shader = null

                // Scoop neckline + gold chain & pendant
                fp.color = skin
                val nk = Path().apply { moveTo(-12.5f, -97.5f); cubicTo(-11f, -80f, 11f, -80f, 12.5f, -97.5f); close() }
                canvas.drawPath(nk, fp); canvas.drawPath(nk, Paint(sp).apply { strokeWidth = 1.45f })
                val zp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = zari; strokeWidth = 1.3f }
                canvas.drawPath(Path().apply { moveTo(-9.5f, -95.5f); quadTo(0f, -83.5f, 9.5f, -95.5f) }, zp)
                fp.color = Color.parseColor("#FEF08A"); canvas.drawCircle(0f, -87.2f, 2.0f, fp)
                // Zari blouse hem piping
                zp.strokeWidth = 1.7f
                canvas.drawPath(Path().apply { moveTo(-waistW, -49.5f); quadTo(0f, -45.5f, waistW, -49.5f) }, zp)

                // Midriff glimpse
                fp.shader = LinearGradient(-waistW, -48f, waistW, -34f, intArrayOf(skinSh, skin, skinSh), null, Shader.TileMode.CLAMP)
                val mid = Path().apply {
                    moveTo(-waistW, -49f); quadTo(0f, -45f, waistW, -49f)
                    lineTo(waistW + 1f, -33f); quadTo(0f, -29f, -waistW - 1f, -33f); close()
                }
                canvas.drawPath(mid, fp); fp.shader = null
                val mp = Paint(sp).apply { strokeWidth = 1.25f }
                canvas.drawPath(Path().apply { moveTo(-waistW, -49f); quadTo(0f, -45f, waistW, -49f); moveTo(-waistW - 1f, -33f); quadTo(0f, -29f, waistW + 1f, -33f) }, mp)

                // Patli center-front vertical pleats (swaying gently with wind/stride)
                val sw = clothSway * 0.48f
                val pleatX0 = floatArrayOf(-8.5f, -4.2f, 0.2f, 4.6f, 8.8f)
                pleatX0.forEachIndexed { pi, tx ->
                    val bx = tx * 1.48f + sw
                    fp.color = alphaColor(if (pi % 2 == 0) silkLight else shadeColor(primary, -16), 0.30f)
                    canvas.drawPath(Path().apply { moveTo(tx, -30f); lineTo(tx + 4f, -30f); lineTo(bx + 5.6f, hemY - 12f); lineTo(bx, hemY - 12f); close() }, fp)
                    zp.color = alphaColor(silkFold, 0.78f); zp.strokeWidth = 1.25f
                    canvas.drawPath(Path().apply { moveTo(tx, -30f); quadTo((tx + bx) * 0.5f + 0.6f, (hemY - 42f) * 0.45f, bx, hemY - 10f) }, zp)
                }

                // Double Gold Zari bottom hem border + diamond motifs
                val hSw = clothSway * 0.35f
                fp.color = zari
                canvas.drawPath(Path().apply {
                    moveTo(-hemW + 1f + hSw * 0.5f, hemY - 13f); quadTo(hSw * 0.8f, hemY - 5f, hemW - 1f + hSw * 0.5f, hemY - 13f)
                    lineTo(hemW + hSw, hemY - 1f); quadTo(hSw, hemY + 7f, -hemW + hSw, hemY - 1f); close()
                }, fp)
                fp.color = Color.parseColor("#FEF08A")
                var dx = -hemW + 8f
                while (dx <= hemW - 8f) {
                    val mx = dx + hSw * 0.75f
                    val arcY = hemY - 7f + (1f - (dx / max(1f, hemW)).pow(2)) * 7.5f
                    canvas.drawPath(Path().apply { moveTo(mx, arcY - 2.2f); lineTo(mx + 2.4f, arcY); lineTo(mx, arcY + 2.2f); lineTo(mx - 2.4f, arcY); close() }, fp)
                    dx += 9.5f
                }

                // Curved diagonal pleated pallu + drop shadow + double gold zari borders
                val pSw = clothSway * 0.42f
                fp.color = Color.argb(70, 10, 12, 18)
                canvas.drawPath(Path().apply {
                    moveTo(-shW + 19f, -94f); cubicTo(-4f, -70f, waistW * 0.55f, -50f, waistW + 2f + pSw, -26f)
                    lineTo(waistW - 4f + pSw, -22f); cubicTo(waistW * 0.42f, -44f, -8f, -64f, -shW + 15f, -90f); close()
                }, fp)
                fp.shader = LinearGradient(-shW + 2f, -96f, waistW + pSw, -22f, intArrayOf(silkLight, primary, shadeColor(primary, -12)), null, Shader.TileMode.CLAMP)
                val pallu = Path().apply {
                    moveTo(-shW + 1f, -95f); lineTo(-shW + 18f, -96f)
                    cubicTo(-5f, -72f, waistW * 0.52f, -52f, waistW + 2f + pSw, -31f)
                    lineTo(waistW + 3f + pSw, -15f)
                    cubicTo(waistW * 0.15f + pSw * 0.5f, -24f, -waistW * 0.65f, -44f, -shW + 1f, -76f); close()
                }
                canvas.drawPath(pallu, fp); fp.shader = null
                canvas.drawPath(pallu, Paint(sp).apply { strokeWidth = 1.65f })
                zp.color = zari; zp.strokeWidth = 3.2f
                val borderP = Path().apply {
                    moveTo(-shW + 17f, -95f); cubicTo(-5f, -71f, waistW * 0.52f, -51f, waistW + 1f + pSw, -30f)
                    moveTo(-shW + 2f, -77f); cubicTo(-waistW * 0.62f, -45f, waistW * 0.15f + pSw * 0.5f, -25f, waistW + 2f + pSw, -16f)
                }
                canvas.drawPath(borderP, zp)
                zp.color = Color.parseColor("#FEF08A"); zp.strokeWidth = 1.0f
                canvas.drawPath(borderP, zp)
            }
            "shirt", "jacket", "business_suit", "blazer_casual" -> {
                fp.color = accent
                val vCol = Path().apply { moveTo(-10f, -98f); lineTo(10f, -98f); lineTo(3f, -52f); lineTo(-3f, -52f); close() }
                canvas.drawPath(vCol, fp); canvas.drawPath(vCol, sp)
                if (outfit == "jacket" || outfit == "business_suit" || outfit == "blazer_casual") {
                    fp.color = shadeColor(primary, 18)
                    val lL = Path().apply { moveTo(-10f, -98f); lineTo(-20f, -76f); lineTo(-4f, -52f); close() }
                    val lR = Path().apply { moveTo(10f, -98f); lineTo(20f, -76f); lineTo(4f, -52f); close() }
                    canvas.drawPath(lL, fp); canvas.drawPath(lL, sp)
                    canvas.drawPath(lR, fp); canvas.drawPath(lR, sp)
                    canvas.drawLine(0f, -52f, 0f, hemY + 4f, sp)
                } else {
                    fp.color = shadeColor(accent, -30)
                    var by = -70f
                    while (by <= -18f) {
                        canvas.drawCircle(if (isFront) 0f else 2f, by, 1.9f, fp)
                        by += 16f
                    }
                    // Crisp collar flaps
                    val cL = Path().apply { moveTo(-12f, -98f); lineTo(-4f, -86f); lineTo(-14f, -88f); close() }
                    val cR = Path().apply { moveTo(12f, -98f); lineTo(4f, -86f); lineTo(14f, -88f); close() }
                    canvas.drawPath(cL, Paint(fp).apply { color = shadeColor(primary, 14) }); canvas.drawPath(cL, sp)
                    canvas.drawPath(cR, Paint(fp).apply { color = shadeColor(primary, 14) }); canvas.drawPath(cR, sp)
                }
            }
            "hoodie" -> {
                // Draped hood collar around neck
                fp.color = shadeColor(primary, -16)
                val hc = Path().apply { moveTo(-17f, -96f); cubicTo(-18f, -81f, 18f, -81f, 17f, -96f); quadTo(0f, -90f, -17f, -96f); close() }
                canvas.drawPath(hc, fp); canvas.drawPath(hc, Paint(sp).apply { strokeWidth = 1.8f })
                // Drawstrings + aglets
                val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = accent; strokeWidth = 1.8f; strokeCap = Paint.Cap.ROUND }
                canvas.drawPath(Path().apply { moveTo(-5.5f, -87f); quadTo(-7.5f, -72f, -6.2f, -58f); moveTo(5.5f, -87f); quadTo(7.5f, -72f, 6.2f, -58f) }, dp)
                fp.color = Color.parseColor("#CBD5E1")
                canvas.drawRect(-7.2f, -59f, -5.0f, -55f, fp); canvas.drawRect(5.2f, -59f, 7.4f, -55f, fp)
                // Kangaroo pocket
                fp.color = shadeColor(primary, -12)
                val kp = Path().apply { moveTo(-13f, -27f); lineTo(13f, -27f); lineTo(17f, -5f); lineTo(-17f, -5f); close() }
                canvas.drawPath(kp, fp); canvas.drawPath(kp, Paint(sp).apply { strokeWidth = 1.5f })
            }
            "kurta", "sherwani", "nehru_jacket" -> {
                val zari = accent
                val zp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = zari; strokeWidth = 2.1f }
                canvas.drawLine(0f, -95f, 0f, -52f, zp)
                canvas.drawPath(Path().apply { moveTo(-hemW + 3f, hemY - 6f); quadTo(0f, hemY + 1f, hemW - 3f, hemY - 6f) }, zp)
                if (outfit == "sherwani" || outfit == "nehru_jacket") {
                    fp.color = Color.parseColor("#FEF08A")
                    var by = -82f; while (by <= -18f) { canvas.drawCircle(0f, by, 2.2f, fp); by += 13f }
                }
            }
            "salwar_suit" -> {
                val zari = accent
                fp.color = skin
                val nk = Path().apply { moveTo(-10f, -97f); quadTo(0f, -82f, 10f, -97f); close() }
                canvas.drawPath(nk, fp); canvas.drawPath(nk, sp)
                fp.color = alphaColor(shadeColor(zari, -10), 0.85f)
                val dSw = clothSway * 0.45f
                val dup = Path().apply {
                    moveTo(-shW + 3f, -95f); lineTo(-shW + 15f, -95f)
                    cubicTo(-12f + dSw * 0.5f, -52f, 12f + dSw * 0.5f, -52f, shW - 15f, -95f); lineTo(shW - 3f, -95f)
                    cubicTo(18f + dSw, -32f, -18f + dSw, -32f, -shW + 3f, -95f); close()
                }
                canvas.drawPath(dup, fp); canvas.drawPath(dup, sp)
                fp.color = zari; canvas.drawRect(-hemW + 2f, hemY - 9f, hemW - 2f, hemY - 3f, fp)
            }
            else -> {
                fp.color = accent
                val col = Path().apply { moveTo(-10f, -98f); lineTo(10f, -98f); lineTo(0f, -72f); close() }
                canvas.drawPath(col, fp); canvas.drawPath(col, sp)
            }
        }
    }

    private fun drawBackHair(
        canvas: Canvas, hStyle: String, view: String, hairCol: Int, hairHi: Int,
        primarySh: Int, accent: Int, ink: Int, sway: Float, headScaleX: Float, headScaleY: Float, headTiltRad: Float
    ) {
        val backStyles = setOf(
            "long_flowing", "long_wavy_layers", "sleek_straight", "long_bangs",
            "wavy_bob", "french_bob", "curly_bob", "half_up_waves",
            "high_ponytail", "twin_pigtails", "side_braid", "twin_braids", "dreadlocks", "afro", "hooded"
        )
        if (hStyle !in backStyles) return
        val isSide = view == "side"
        canvas.save()
        canvas.translate(0f, -140f)
        canvas.scale(headScaleX, headScaleY)
        canvas.rotate((headTiltRad * 180.0 / PI).toFloat())
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = ink; strokeWidth = 1.95f
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(hairHi, 0.34f); strokeWidth = 1.9f; strokeCap = Paint.Cap.ROUND
        }
        val dkP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(shadeColor(hairCol, -36), 0.55f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
        }
        when (hStyle) {
            "hooded" -> {
                fp.shader = LinearGradient(-36f, -48f, 36f, 40f, shadeColor(primarySh, 16), shadeColor(primarySh, -18), Shader.TileMode.CLAMP)
                val hood = Path().apply {
                    moveTo(-36f, 38f); cubicTo(-46f, -14f, -34f, -52f, 2f, -54f)
                    cubicTo(36f, -52f, 46f, -12f, 34f, 40f)
                    quadTo(0f, 30f, -36f, 38f); close()
                }
                canvas.drawPath(hood, fp); fp.shader = null
                canvas.drawPath(hood, Paint(sp).apply { strokeWidth = 2.2f })
            }
            "afro" -> {
                val acx = if (isSide) -9f else 0f
                fp.shader = RadialGradient(acx - 6f, -26f, 52f, intArrayOf(shadeColor(hairCol, 18), hairCol, shadeColor(hairCol, -28)), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
                val cloud = Path().apply {
                    moveTo(acx - 42f, 6f)
                    quadTo(acx - 52f, -12f, acx - 44f, -28f)
                    quadTo(acx - 42f, -46f, acx - 24f, -52f)
                    quadTo(acx - 10f, -64f, acx + 8f, -58f)
                    quadTo(acx + 28f, -58f, acx + 36f, -42f)
                    quadTo(acx + 52f, -28f, acx + 44f, -10f)
                    quadTo(acx + 46f, 10f, acx + 28f, 18f)
                    quadTo(acx, 26f, acx - 26f, 18f)
                    quadTo(acx - 42f, 18f, acx - 42f, 6f); close()
                }
                canvas.drawPath(cloud, fp); fp.shader = null
                canvas.drawPath(cloud, sp)
            }
            "high_ponytail" -> {
                val px = if (isSide) -24f else -17f
                fp.shader = LinearGradient(px - 18f, -38f, px + 10f, 76f, intArrayOf(shadeColor(hairCol, 10), hairCol, shadeColor(hairCol, -26)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                val pt = Path().apply {
                    moveTo(px + 2f, -35f)
                    cubicTo(px - 18f, -34f, px - 30f + sway * 0.5f, 4f, px - 18f + sway * 1.15f, 66f)
                    quadTo(px - 10f + sway * 1.05f, 78f, px - 3f + sway * 0.9f, 60f)
                    quadTo(px + 4f + sway * 0.9f, 74f, px + 9f + sway * 0.7f, 52f)
                    cubicTo(px + 14f + sway * 0.4f, 16f, px + 10f, -18f, px + 7f, -32f); close()
                }
                canvas.drawPath(pt, fp); fp.shader = null
                canvas.drawPath(pt, sp)
                canvas.drawPath(Path().apply { moveTo(px - 8f, -22f); cubicTo(px - 18f + sway * 0.3f, 8f, px - 14f + sway * 0.7f, 36f, px - 10f + sway, 58f) }, dkP)
                canvas.drawPath(Path().apply { moveTo(px - 4f, -26f); cubicTo(px - 14f, -6f, px - 14f + sway * 0.4f, 18f, px - 8f + sway * 0.6f, 32f) }, hp)
                // Glossy scrunchie tie
                fp.color = accent
                canvas.drawOval(RectF(px - 6f, -39f, px + 10f, -29f), fp)
                canvas.drawOval(RectF(px - 6f, -39f, px + 10f, -29f), Paint(sp).apply { strokeWidth = 1.4f })
            }
            "side_braid", "twin_braids" -> {
                val xs = if (hStyle == "twin_braids" && !isSide) listOf(-24f, 24f) else listOf(if (isSide) -18f else -22f)
                xs.forEach { bx ->
                    fp.color = shadeColor(hairCol, -8)
                    for (seg in 0..4) {
                        val sy = 8f + seg * 13.5f
                        val ox = bx + sway * (seg * 0.16f)
                        canvas.drawOval(RectF(ox - 7.5f, sy - 6f, ox + 7.5f, sy + 9f), fp)
                        canvas.drawOval(RectF(ox - 7.5f, sy - 6f, ox + 7.5f, sy + 9f), Paint(sp).apply { strokeWidth = 1.5f })
                    }
                    fp.color = accent
                    canvas.drawOval(RectF(bx - 6f + sway * 0.75f, 70f, bx + 6f + sway * 0.75f, 76f), fp)
                }
            }
            else -> {
                val isBob = hStyle in setOf("wavy_bob", "french_bob", "curly_bob")
                val lenY = when {
                    isBob -> 50f
                    hStyle == "half_up_waves" -> 96f
                    else -> 114f
                }
                val hwL = if (isSide) -38f else -34f
                val hwR = if (isSide) 2f else 34f
                val cxM = (hwL + hwR) * 0.5f
                fp.shader = LinearGradient(0f, -36f, 0f, lenY, intArrayOf(shadeColor(hairCol, 12), hairCol, shadeColor(hairCol, -26)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(hwL + 4f, -20f)
                    if (isBob) {
                        cubicTo(hwL - 10f, 12f, hwL - 12f + sway * 0.5f, 36f, hwL + 4f + sway * 0.7f, lenY)
                        quadTo(cxM + sway * 0.4f, lenY + 8f, hwR - 4f + sway * 0.3f, lenY)
                        cubicTo(hwR + 12f, 36f, hwR + 10f, 12f, hwR - 4f, -20f)
                    } else {
                        cubicTo(hwL - 8f, 12f, hwL - 12f + sway * 0.6f, lenY * 0.68f, hwL - 2f + sway * 1.05f, lenY)
                        quadTo(hwL + 10f + sway * 0.9f, lenY + 12f, cxM - 6f + sway * 0.75f, lenY - 8f)
                        quadTo(cxM + 2f + sway * 0.7f, lenY + 14f, cxM + 12f + sway * 0.6f, lenY - 6f)
                        quadTo(hwR - 8f + sway * 0.4f, lenY + 10f, hwR + 2f + sway * 0.3f, lenY - 2f)
                        cubicTo(hwR + 12f, lenY * 0.68f, hwR + 8f, 12f, hwR - 4f, -20f)
                    }
                    close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                canvas.drawPath(p, sp)
                // Silky inner strand grooves + gentle sheen
                canvas.drawPath(Path().apply {
                    moveTo(hwL + 10f, 10f); cubicTo(hwL + 6f + sway * 0.4f, lenY * 0.45f, hwL + 8f + sway * 0.7f, lenY * 0.75f, hwL + 12f + sway * 0.9f, lenY - 12f)
                    if (!isSide) {
                        moveTo(hwR - 10f, 10f); cubicTo(hwR - 6f, lenY * 0.45f, hwR - 8f + sway * 0.25f, lenY * 0.75f, hwR - 10f + sway * 0.3f, lenY - 14f)
                    }
                }, dkP)
                canvas.drawPath(Path().apply {
                    moveTo(hwL + 12f, 22f); quadTo(hwL + 8f + sway * 0.4f, lenY * 0.48f, hwL + 14f + sway * 0.6f, lenY * 0.7f)
                }, hp)
            }
        }
        canvas.restore()
    }

    private fun drawBackHead(
        canvas: Canvas, isFem: Boolean, isSil: Boolean, isLineless: Boolean,
        skinSh: Int, hairCol: Int, hairHi: Int, primary: Int, accent: Int,
        hStyle: String, sway: Float, ink: Int, fillP: Paint,
        earStyle: String = "normal", mEarSize: Float = 1f
    ) {
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = if (isLineless) Color.TRANSPARENT else ink
            strokeWidth = 1.95f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val innerEarP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(shadeColor(skinSh, -38), 0.55f); strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND
        }
        val dkP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(shadeColor(hairCol, -34), 0.58f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
        }
        val hiP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(hairHi, 0.46f); strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND
        }

        // Contoured ears (tucked cleanly behind back hair)
        if (hStyle != "hooded") {
            drawSingleEar(canvas, -27.8f, 4.0f, -1f, earStyle, mEarSize, skinSh, shadeColor(skinSh, -14), if (isLineless) Color.TRANSPARENT else ink, isLineless, isSil, sp, innerEarP)
            drawSingleEar(canvas, 27.8f, 4.0f, 1f, earStyle, mEarSize, skinSh, shadeColor(skinSh, -14), if (isLineless) Color.TRANSPARENT else ink, isLineless, isSil, sp, innerEarP)
        }

        // Back cranium / neck nape skin base (only visible below short taper / shaved sides)
        fillP.color = skinSh
        canvas.drawOval(RectF(-27.5f, -35f, 27.5f, 34f), fillP)
        if (!isLineless) canvas.drawOval(RectF(-27.5f, -35f, 27.5f, 34f), sp)

        if (hStyle == "bald") return

        fillP.alpha = 255
        fillP.color = if (hStyle == "hooded") primary else Color.WHITE
        val hairGrad = LinearGradient(0f, -46f, 0f, 36f, intArrayOf(shadeColor(hairCol, 22), hairCol, shadeColor(hairCol, -26)), floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP)
        fillP.shader = if (hStyle == "hooded") null else hairGrad

        when (hStyle) {
            "hooded" -> {
                fillP.shader = LinearGradient(-34f, -48f, 34f, 40f, shadeColor(primary, 18), shadeColor(primary, -26), Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(-36f, 34f); cubicTo(-42f, -12f, -30f, -48f, 0f, -50f)
                    cubicTo(30f, -48f, 42f, -12f, 36f, 34f)
                    quadTo(0f, 24f, -36f, 34f); close()
                }
                canvas.drawPath(p, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                // Back hood seam & soft drape folds
                val seamP = Paint(sp).apply { color = alphaColor(shadeColor(primary, -42), 0.72f); strokeWidth = 1.6f }
                canvas.drawPath(Path().apply { moveTo(0f, -48f); quadTo(2f, -12f, 0f, 28f); moveTo(-18f, 12f); quadTo(-8f, 22f, -2f, 26f); moveTo(18f, 12f); quadTo(8f, 22f, 2f, 26f) }, seamP)
            }
            "long_flowing", "long_wavy_layers", "sleek_straight", "long_bangs", "half_up_waves", "wavy_bob", "french_bob", "curly_bob" -> {
                val isBob = hStyle in setOf("wavy_bob", "french_bob", "curly_bob")
                val lenY = if (isBob) 52f else if (hStyle == "half_up_waves") 94f else 112f
                fillP.shader = LinearGradient(0f, -48f, 0f, lenY, intArrayOf(shadeColor(hairCol, 24), hairCol, shadeColor(hairCol, -24)), floatArrayOf(0f, 0.36f, 1f), Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(0f, -46.5f)
                    cubicTo(20f, -46.5f, 34f, -32f, 33f, -8f)
                    if (isBob) {
                        cubicTo(36f, 14f, 35f + sway * 0.25f, 36f, 22f + sway * 0.4f, lenY)
                        quadTo(0f + sway * 0.3f, lenY + 10f, -22f + sway * 0.4f, lenY)
                        cubicTo(-35f + sway * 0.25f, 36f, -36f, 14f, -33f, -8f)
                    } else {
                        cubicTo(37f, 18f, 37f + sway * 0.3f, lenY * 0.62f, 26f + sway * 0.85f, lenY)
                        quadTo(14f + sway * 0.8f, lenY + 12f, 6f + sway * 0.72f, lenY - 9f)
                        quadTo(0f + sway * 0.7f, lenY + 14f, -8f + sway * 0.72f, lenY - 7f)
                        quadTo(-16f + sway * 0.8f, lenY + 12f, -26f + sway * 0.85f, lenY)
                        cubicTo(-37f + sway * 0.3f, lenY * 0.62f, -37f, 18f, -33f, -8f)
                    }
                    cubicTo(-34f, -32f, -20f, -46.5f, 0f, -46.5f); close()
                }
                canvas.drawPath(p, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                canvas.drawPath(Path().apply {
                    moveTo(0f, -45f); lineTo(0f, -18f)
                    moveTo(-18f, -24f); cubicTo(-24f, 12f, -22f + sway * 0.4f, lenY * 0.55f, -15f + sway * 0.8f, lenY - 10f)
                    moveTo(18f, -24f); cubicTo(24f, 12f, 22f + sway * 0.3f, lenY * 0.55f, 15f + sway * 0.6f, lenY - 10f)
                    moveTo(-8f, -12f); quadTo(-10f + sway * 0.4f, lenY * 0.45f, -5f + sway * 0.7f, lenY - 16f)
                    moveTo(8f, -12f); quadTo(10f + sway * 0.3f, lenY * 0.45f, 5f + sway * 0.6f, lenY - 16f)
                }, dkP)
                if (!isSil) {
                    canvas.drawPath(Path().apply {
                        moveTo(-24f, -14f); quadTo(-12f, -22f, -2f, -15f)
                        moveTo(2f, -15f); quadTo(12f, -22f, 24f, -14f)
                    }, hiP)
                    canvas.drawPath(Path().apply {
                        moveTo(-16f, 24f); quadTo(0f + sway * 0.2f, 16f, 16f, 24f)
                    }, Paint(hiP).apply { strokeWidth = 2.0f; alpha = 95 })
                }
            }
            "high_ponytail" -> {
                val baseP = Path().apply {
                    moveTo(-29f, 8f); cubicTo(-34f, -20f, -24f, -43f, 0f, -44f)
                    cubicTo(24f, -43f, 34f, -20f, 29f, 8f)
                    quadTo(18f, 25f, 0f, 27f); quadTo(-18f, 25f, -29f, 8f); close()
                }
                canvas.drawPath(baseP, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(baseP, sp)
                // Swept-up strands toward tie
                canvas.drawPath(Path().apply { moveTo(-20f, 14f); quadTo(-10f, -4f, 0f, -18f); moveTo(20f, 14f); quadTo(10f, -4f, 0f, -18f); moveTo(-10f, 20f); lineTo(-2f, -18f); moveTo(10f, 20f); lineTo(2f, -18f) }, dkP)
                // Lush cascading ponytail down back
                fillP.shader = LinearGradient(0f, -22f, 0f, 74f, intArrayOf(shadeColor(hairCol, 16), hairCol, shadeColor(hairCol, -26)), null, Shader.TileMode.CLAMP)
                val tail = Path().apply {
                    moveTo(-7f, -20f)
                    cubicTo(-22f, -4f, -24f + sway * 0.4f, 36f, -12f + sway, 72f)
                    quadTo(0f + sway * 0.9f, 82f, 12f + sway, 70f)
                    cubicTo(24f + sway * 0.4f, 36f, 22f, -4f, 7f, -20f); close()
                }
                canvas.drawPath(tail, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(tail, sp)
                fillP.color = accent
                canvas.drawOval(RectF(-10f, -24f, 10f, -13f), fillP)
                if (!isLineless) canvas.drawOval(RectF(-10f, -24f, 10f, -13f), Paint(sp).apply { strokeWidth = 1.4f })
                canvas.drawArc(RectF(-18f, -34f, 18f, -4f), 208f, 124f, false, hiP)
            }
            "bun", "man_bun" -> {
                val baseP = Path().apply {
                    moveTo(-29f, 8f); cubicTo(-34f, -22f, -24f, -43f, 0f, -44f)
                    cubicTo(24f, -43f, 34f, -22f, 29f, 8f)
                    quadTo(18f, 25f, 0f, 27f); quadTo(-18f, 25f, -29f, 8f); close()
                }
                canvas.drawPath(baseP, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(baseP, sp)
                canvas.drawPath(Path().apply { moveTo(-20f, 12f); quadTo(-8f, -4f, 0f, -16f); moveTo(20f, 12f); quadTo(8f, -4f, 0f, -16f) }, dkP)
                val by = if (hStyle == "man_bun") -38f else -16f
                val br = if (hStyle == "man_bun") 12.5f else 15.5f
                fillP.shader = RadialGradient(-3f, by - 4f, br * 1.3f, intArrayOf(shadeColor(hairCol, 28), hairCol, shadeColor(hairCol, -28)), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, by, br, fillP); fillP.shader = null
                if (!isLineless) canvas.drawCircle(0f, by, br, sp)
                canvas.drawArc(RectF(-br * 0.7f, by - br * 0.7f, br * 0.7f, by + br * 0.7f), 200f, 120f, false, hiP)
            }
            "afro" -> {
                fillP.shader = RadialGradient(-8f, -24f, 52f, intArrayOf(shadeColor(hairCol, 22), hairCol, shadeColor(hairCol, -26)), null, Shader.TileMode.CLAMP)
                val cloud = Path().apply {
                    moveTo(-40f, 8f); quadTo(-50f, -12f, -42f, -28f); quadTo(-38f, -48f, -20f, -52f)
                    quadTo(0f, -64f, 20f, -52f); quadTo(38f, -48f, 42f, -28f); quadTo(50f, -12f, 40f, 8f)
                    quadTo(30f, 24f, 0f, 26f); quadTo(-30f, 24f, -40f, 8f); close()
                }
                canvas.drawPath(cloud, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(cloud, sp)
                canvas.drawArc(RectF(-26f, -44f, 26f, -2f), 205f, 115f, false, hiP)
            }
            "mohawk" -> {
                val p = Path().apply { moveTo(-9f, 24f); lineTo(-11f, -48f); quadTo(0f, -58f, 11f, -48f); lineTo(9f, 24f); close() }
                canvas.drawPath(p, fillP); fillP.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            "flat_top" -> {
                val p = Path().apply {
                    moveTo(-27f, 8f); lineTo(-29f, -42f); lineTo(29f, -42f); lineTo(27f, 8f)
                    quadTo(18f, 24f, 10f, 26f); lineTo(-10f, 26f); quadTo(-18f, 24f, -27f, 8f); close()
                }
                canvas.drawPath(p, fillP); fillP.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            else -> {
                // Crisp barber-grade tapered back hair (pompadour, spiky_fade, buzz_cut, short_swept, etc.)
                val topH = if (hStyle == "pompadour") -50f else if (hStyle == "spiky_fade") -48f else -44f
                fillP.shader = LinearGradient(0f, topH, 0f, 28f, intArrayOf(shadeColor(hairCol, 28), hairCol, shadeColor(hairCol, -14), shadeColor(hairCol, -26)), floatArrayOf(0f, 0.45f, 0.80f, 1f), Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(-29.5f, 6f)
                    cubicTo(-34f, -20f, -24f, topH, 0f, topH)
                    cubicTo(24f, topH, 34f, -20f, 29.5f, 6f)
                    cubicTo(24f, 18f, 17f, 26f, 11f, 27.5f)
                    quadTo(0f, 29.5f, -11f, 27.5f)
                    cubicTo(-17f, 26f, -24f, 18f, -29.5f, 6f); close()
                }
                canvas.drawPath(p, fillP); fillP.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                // Tapered combed directional flow lines + subtle crown whorl + glossy sheen
                canvas.drawPath(Path().apply {
                    moveTo(-16f, -26f); quadTo(-4f, -34f, 10f, -24f)
                    moveTo(-18f, -14f); quadTo(-2f, -20f, 16f, -12f)
                    moveTo(-14f, -2f); quadTo(0f, -6f, 14f, -2f)
                    moveTo(-8f, 12f); lineTo(-6f, 25f); moveTo(0f, 10f); lineTo(0f, 26f); moveTo(8f, 12f); lineTo(6f, 25f)
                }, dkP)
                if (!isSil) {
                    canvas.drawArc(RectF(-21f, topH + 10f, 21f, -6f), 208f, 124f, false, hiP)
                    if (isFem) canvas.drawArc(RectF(-16f, -24f, 16f, 2f), 20f, 140f, false, Paint(hiP).apply { strokeWidth = 1.6f; alpha = 75 })
                }
            }
        }
    }

    private fun drawSingleEar(
        canvas: Canvas, cx: Float, cy: Float, sideSign: Float,
        earStyle: String, mEarSize: Float,
        skin: Int, skinSh: Int, skinLine: Int,
        isLineless: Boolean, isSil: Boolean,
        sp: Paint, earLn: Paint
    ) {
        val styleScale = when (earStyle) {
            "small" -> 0.78f
            "large" -> 1.24f
            "round" -> 1.05f
            else -> 1.0f
        } * mEarSize
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = skinSh }
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(sideSign * styleScale, styleScale)
        when (earStyle) {
            "pointed" -> {
                val ep = Path().apply {
                    moveTo(-4.5f, -6.5f)
                    quadTo(4.0f, -11.5f, 11.2f, -12.0f)
                    quadTo(7.2f, -3.5f, 5.2f, 4.5f)
                    quadTo(2.8f, 9.6f, -3.2f, 8.6f)
                    quadTo(-6.2f, 2.0f, -4.5f, -6.5f)
                    close()
                }
                canvas.drawPath(ep, fp)
                if (!isLineless) canvas.drawPath(ep, sp)
                if (!isSil) canvas.drawPath(Path().apply { moveTo(-0.5f, -3.5f); quadTo(4.2f, -6.8f, 6.8f, -7.8f); quadTo(3.4f, 0.5f, 1.5f, 4.2f) }, earLn)
            }
            "round" -> {
                canvas.drawCircle(0.8f, 0.2f, 6.6f, fp)
                if (!isLineless) canvas.drawCircle(0.8f, 0.2f, 6.6f, sp)
                if (!isSil) canvas.drawArc(RectF(-3.0f, -3.4f, 4.2f, 3.8f), -70f, 190f, false, earLn)
            }
            else -> {
                canvas.drawOval(RectF(-5.0f, -9.0f, 5.0f, 8.6f), fp)
                if (!isLineless) canvas.drawOval(RectF(-5.0f, -9.0f, 5.0f, 8.6f), sp)
                if (!isSil) canvas.drawArc(RectF(-2.6f, -5.8f, 2.4f, 4.6f), -65f, 175f, false, earLn)
            }
        }
        if (earStyle == "stud_earring" && !isSil) {
            fp.color = Color.parseColor("#FACC15")
            canvas.drawCircle(0.8f, 6.8f, 2.1f, fp)
            if (!isLineless) canvas.drawCircle(0.8f, 6.8f, 2.1f, Paint(sp).apply { color = Color.parseColor("#92400E"); strokeWidth = 0.8f })
            fp.color = Color.argb(230, 255, 255, 255)
            canvas.drawCircle(0.2f, 6.2f, 0.7f, fp)
        }
        canvas.restore()
    }

    private fun drawFaceMarks(canvas: Canvas, faceMark: String, isFront: Boolean, isSide: Boolean, skin: Int, ink: Int) {
        if (faceMark.isBlank()) return
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        when (faceMark) {
            "freckles" -> {
                fp.color = alphaColor(shadeColor(skin, -54), 0.56f)
                val pts = if (isSide) {
                    listOf(10f to 6.5f, 13.5f to 8.2f, 16.5f to 6.8f, 12.2f to 10.6f, 15.8f to 10.2f)
                } else if (isFront) {
                    listOf(-15.5f to 7.2f, -12.2f to 8.8f, -9.8f to 6.6f, -13.6f to 10.6f, 9.8f to 6.6f, 12.2f to 8.8f, 15.5f to 7.2f, 13.6f to 10.6f, -2.2f to 4.5f, 2.2f to 4.5f)
                } else {
                    listOf(-12.5f to 7.2f, -9.2f to 8.8f, -6.8f to 6.6f, 14.5f to 7.0f, 17.5f to 8.5f, 16.0f to 10.5f, 1.8f to 4.8f)
                }
                pts.forEach { (x, y) -> canvas.drawCircle(x, y, 0.95f, fp) }
            }
            "beauty_mark" -> {
                fp.color = alphaColor(Color.parseColor("#2B1B17"), 0.85f)
                val bx = if (isSide) 14.5f else if (isFront) -10.5f else -7.5f
                val by = if (isSide) 13.5f else 15.2f
                canvas.drawCircle(bx, by, 1.25f, fp)
            }
            "scar_cheek" -> {
                sp.color = alphaColor(Color.parseColor("#9F4A4A"), 0.72f); sp.strokeWidth = 1.45f
                val sx = if (isSide) 12.5f else if (isFront) 14.5f else 15.5f
                canvas.drawLine(sx - 4.5f, 4.0f, sx + 4.0f, 15.0f, sp)
                sp.color = alphaColor(shadeColor(skin, 28), 0.55f); sp.strokeWidth = 0.8f
                canvas.drawLine(sx - 3.6f, 3.6f, sx + 4.9f, 14.6f, sp)
            }
            "scar_brow" -> if (!isSide) {
                sp.color = alphaColor(Color.parseColor("#9F4A4A"), 0.78f); sp.strokeWidth = 1.4f
                val bx = if (isFront) -11.5f else -9.0f
                canvas.drawLine(bx - 1.5f, -18.5f, bx + 2.0f, -8.5f, sp)
            }
            "tilak" -> if (!isSide) {
                val tx = if (isFront) 0f else 5.2f
                fp.color = Color.parseColor("#DC2626")
                canvas.drawPath(Path().apply {
                    moveTo(tx, -24.5f); quadTo(tx + 2.4f, -16f, tx + 1.9f, -10.5f)
                    lineTo(tx - 1.9f, -10.5f); quadTo(tx - 2.4f, -16f, tx, -24.5f); close()
                }, fp)
                fp.color = Color.parseColor("#FEF08A")
                canvas.drawCircle(tx, -12.6f, 1.15f, fp)
            }
            "bindi_round" -> if (!isSide) {
                val bx = if (isFront) 0f else 5.4f
                fp.color = Color.parseColor("#DC2626")
                canvas.drawCircle(bx, -13.2f, 2.5f, fp)
                sp.color = Color.parseColor("#FEF08A"); sp.strokeWidth = 0.75f
                canvas.drawCircle(bx, -13.2f, 2.5f, sp)
            }
            "dimples" -> if (!isSide) {
                sp.color = alphaColor(shadeColor(skin, -42), 0.50f); sp.strokeWidth = 1.05f
                val mx = if (isFront) 0f else 3.5f
                canvas.drawArc(RectF(mx - 15.5f, 16.5f, mx - 11.5f, 22.5f), 120f, 120f, false, sp)
                canvas.drawArc(RectF(mx + 11.5f, 16.5f, mx + 15.5f, 22.5f), -60f, 120f, false, sp)
            }
        }
        @Suppress("UNUSED_VARIABLE") val _ink = ink
    }

    private fun drawFrontOr34Head(
        canvas: Canvas, isFront: Boolean, isFem: Boolean, build: String, faceShape: String, mJaw: Float,
        isSil: Boolean, isNoir: Boolean, isMotionComic: Boolean, isLineless: Boolean,
        skin: Int, skinSh: Int, skinDeep: Int, skinLine: Int, ink: Int, rimCol: Int?, rimSide: String,
        irisCol: Int, pupilCol: Int, eyeCol: Int, lipCol: Int, hairCol: Int,
        expr: JSONObject, eyeOpen: Float, squint: Float, lidAng: Float, pupilSc: Float,
        bTilt: Float, bLift: Float, bArch: Float, smirk: Float, mOpen: Float, mCurve: Float, mW: Float,
        mEyeSize: Float, mEyeSpace: Float, mNoseSize: Float, beardKind: String, localT: Float,
        gazeX: Float = 0f, gazeY: Float = 0f,
        eyeStyle: String = "almond", noseStyle: String = "sculpted", earStyle: String = "normal",
        browStyle: String = "classic", lipStyle: String = "natural", faceMark: String = "",
        mEarSize: Float = 1f
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = skinLine; strokeWidth = if (isLineless) 0f else 1.7f }

        // Ears with selectable styles & size
        val earLn = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -44), 0.55f); strokeWidth = 1.15f; strokeCap = Paint.Cap.ROUND }
        drawSingleEar(canvas, -27.2f, 3.8f, -1f, earStyle, mEarSize, skin, skinSh, skinLine, isLineless, isSil, sp, earLn)
        if (isFront) {
            drawSingleEar(canvas, 27.2f, 3.8f, 1f, earStyle, mEarSize, skin, skinSh, skinLine, isLineless, isSil, sp, earLn)
        }

        // Sculpted oval / V-line / square / heart / round / chubby portrait head silhouette
        val baseJawW = if (isFem) 20.8f else if (build == "broad") 25.4f else 23.6f
        val jawW = (when (faceShape) {
            "square_strong", "square" -> baseJawW + 1.8f
            "sharp_angular" -> baseJawW - 2.0f
            "heart" -> baseJawW - 2.6f
            "soft_round", "round" -> baseJawW + 1.2f
            "chubby" -> baseJawW + 2.8f
            else -> baseJawW
        }) * mJaw
        val chinY = (when (faceShape) {
            "sharp_angular", "heart" -> 39.2f
            "long" -> 41.0f
            "soft_round", "round", "chubby" -> 35.6f
            else -> if (isFem) 36.8f else 37.8f
        }) + (mJaw - 1f) * 6.0f
        val chinW = (when (faceShape) {
            "sharp_angular", "heart" -> 7.6f
            "square_strong", "square" -> 12.8f
            "chubby" -> 13.4f
            else -> if (isFem) 8.6f else 10.6f
        }) * mJaw

        val headPath = Path().apply {
            if (isFront) {
                moveTo(0f, -37.5f)
                cubicTo(19.5f, -37.5f, 28.5f, -22f, 27.6f, -2.5f)
                cubicTo(27.2f, 12.5f, jawW, 24.5f, chinW, 32.2f)
                quadTo(0f, chinY, -chinW, 32.2f)
                cubicTo(-jawW, 24.5f, -27.2f, 12.5f, -27.6f, -2.5f)
                cubicTo(-28.5f, -22f, -19.5f, -37.5f, 0f, -37.5f)
            } else {
                moveTo(0f, -37.5f)
                cubicTo(21f, -37.5f, 28.8f, -20.5f, 27.8f, -2.5f)
                cubicTo(28.4f, 8.5f, 23.6f, 20.5f, 15.2f, 29.2f)
                quadTo(7.2f, chinY - 0.8f, 1.8f, chinY - 0.4f)
                quadTo(-10.5f, chinY - 2.2f, -jawW + 2.8f, 23.5f)
                cubicTo(-jawW - 2.2f, 12f, -28.4f, -8f, -26.8f, -22f)
                cubicTo(-23.6f, -34f, -12.6f, -37.5f, 0f, -37.5f)
            }
            close()
        }
        fp.shader = RadialGradient(if (isFront) -2f else 6.5f, -11f, 44f, intArrayOf(shadeColor(skin, 22), shadeColor(skin, 4), skin, shadeColor(skin, -20)), floatArrayOf(0f, 0.34f, 0.68f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(headPath, fp); fp.shader = null

        // Clipped two-tone cheek/jaw shading + chin shadow + rim highlight
        if (!isSil) {
            canvas.save()
            canvas.clipPath(headPath)
            if (isNoir) {
                fp.color = Color.argb(198, 8, 10, 16); canvas.drawRect(-36f, -42f, 0f, 46f, fp)
            } else if (isMotionComic) {
                val shSign = if (rimSide == "left") 1f else -1f
                fp.color = alphaColor(shadeColor(skin, -26), 0.24f)
                val shP = Path().apply {
                    moveTo(shSign * 11f, -38f); quadTo(shSign * 17f, 0f, shSign * 12f, 22f)
                    quadTo(shSign * 5f, 34f, shSign * 4f, 42f); lineTo(shSign * 40f, 42f); lineTo(shSign * 40f, -40f); close()
                }
                canvas.drawPath(shP, fp)
                fp.color = alphaColor(shadeColor(skin, -30), 0.16f)
                canvas.drawOval(RectF(-12f, 31.2f, 12f, 40.6f), fp)
                if (rimCol != null) {
                    val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(rimCol, 0.38f); strokeWidth = 1.6f }
                    canvas.drawPath(Path().apply { moveTo(-shSign * 26.2f, -16f); quadTo(-shSign * 27.6f, 4f, -shSign * 14.5f, 28.5f) }, rp)
                }
            }
            canvas.restore()
        }
        if (!isLineless) canvas.drawPath(headPath, sp)

        // Subsurface warm cheek blush + soft nose-tip & cheekbone glow
        if (!isSil && !isNoir) {
            val blush = max(if (isFem) 0.28f else 0.12f, expr.optDouble("blush", 0.0).toFloat().coerceIn(0f, 1f))
            val pts = if (isFront) listOf(-14.5f to 9.5f, 14.5f to 9.5f) else listOf(-10.5f to 9.5f, 17.5f to 9.5f)
            pts.forEach { (bx, by) ->
                fp.shader = RadialGradient(bx, by, 10.5f, Color.argb((blush * 92).toInt(), 238, 104, 120), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(bx, by, 10.5f, fp)
            }
            fp.shader = RadialGradient(if (isFront) 0f else 4.2f, 7.6f, 3.8f, Color.argb(if (isFem) 95 else 55, 255, 240, 232), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(if (isFront) 0f else 4.2f, 7.6f, 3.8f, fp)
            fp.shader = null
        }

        // Beard / Stubble engine
        if (beardKind.isNotBlank() && !isSil) {
            val mxB = if (isFront) 0f else 3.2f
            fp.color = if (beardKind == "stubble") Color.argb(44, 20, 16, 14) else hairCol
            val bp = Path()
            when (beardKind) {
                "stubble" -> {
                    bp.moveTo(-23f, 15f); bp.quadTo(-10f, 36f, mxB, 37.5f)
                    bp.quadTo(18f, 35f, 24f, 15f); bp.quadTo(8f, 22f, -23f, 15f); bp.close()
                    canvas.drawPath(bp, fp)
                }
                "short_boxed", "full_beard", "beard" -> {
                    val botY = if (beardKind == "short_boxed") 41.5f else 48f
                    bp.moveTo(-26f, 6f); bp.cubicTo(-26f, 26f, -13f, botY, mxB, botY)
                    bp.cubicTo(15f, botY, 26f, 26f, 26f, 6f); bp.lineTo(22.5f, 6f)
                    bp.quadTo(18f, 22f, mxB + 11f, 22f); bp.quadTo(mxB, 14.5f, mxB - 11f, 22f)
                    bp.quadTo(-18f, 22f, -22.5f, 6f); bp.close()
                    canvas.drawPath(bp, fp); canvas.drawPath(bp, sp)
                    fp.color = skinSh; canvas.drawOval(RectF(mxB - 10f, 16.5f, mxB + 10f, 27f), fp)
                }
                "goatee" -> {
                    bp.moveTo(mxB - 11f, 16f); bp.cubicTo(mxB - 14f, 30f, mxB - 9f, 41f, mxB, 42f)
                    bp.cubicTo(mxB + 9f, 41f, mxB + 14f, 30f, mxB + 11f, 16f); bp.quadTo(mxB, 13.5f, mxB - 11f, 16f); bp.close()
                    canvas.drawPath(bp, fp); canvas.drawPath(bp, sp)
                }
            }
        }

        // Expressive eyes (7 styles) + brows (6 styles)
        val eOff = (mEyeSpace - 1f) * 10.5f
        if (isFront) {
            drawExpressiveEye(canvas, -11.8f - eOff, -2.5f, 7.8f * mEyeSize, 5.9f * mEyeSize, -1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY, eyeStyle)
            drawExpressiveEye(canvas, 11.8f + eOff, -2.5f, 7.8f * mEyeSize, 5.9f * mEyeSize, 1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY, eyeStyle)
            drawBrow(canvas, -12f - eOff, -13.5f, 15.5f * (0.65f + 0.35f * mEyeSize), -1f, isFem, hairCol, bLift, bTilt, bArch, smirk, browStyle)
            drawBrow(canvas, 12f + eOff, -13.5f, 15.5f * (0.65f + 0.35f * mEyeSize), 1f, isFem, hairCol, bLift, bTilt, bArch, smirk, browStyle)
        } else {
            drawExpressiveEye(canvas, -8.5f - eOff * 0.85f, -2.5f, 8.2f * mEyeSize, 5.9f * mEyeSize, -1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY, eyeStyle)
            drawExpressiveEye(canvas, 14.2f + eOff * 0.85f, -2.5f, 7.4f * mEyeSize, 5.9f * mEyeSize, 1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY, eyeStyle)
            drawBrow(canvas, -9f - eOff * 0.85f, -13.5f, 16f * (0.65f + 0.35f * mEyeSize), -1f, isFem, hairCol, bLift, bTilt, bArch, smirk, browStyle)
            drawBrow(canvas, 14f + eOff * 0.85f, -13.5f, 14.5f * (0.65f + 0.35f * mEyeSize), 1f, isFem, hairCol, bLift, bTilt, bArch, smirk, browStyle)
        }

        // Nose styles (7 distinct shapes)
        if (!isSil) {
            canvas.save()
            val ncx = if (isFront) 0f else 4.2f
            canvas.translate(ncx, 6.2f); canvas.scale(mNoseSize, mNoseSize); canvas.translate(-ncx, -6.2f)
            fp.color = alphaColor(skinSh, 0.52f)
            val np = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            when (noseStyle) {
                "button" -> {
                    if (isFront) {
                        fp.color = alphaColor(skinSh, 0.38f)
                        canvas.drawOval(RectF(-3.4f, 6.2f, 3.4f, 9.6f), fp)
                        canvas.drawArc(RectF(-2.8f, 6.5f, 2.8f, 10.2f), 20f, 140f, false, Paint(np).apply { strokeWidth = 1.35f })
                    } else {
                        canvas.drawPath(Path().apply { moveTo(4.0f, 5.2f); quadTo(7.4f, 7.2f, 5.4f, 9.4f); quadTo(3.2f, 9.8f, 2.2f, 8.8f) }, Paint(np).apply { strokeWidth = 1.4f })
                    }
                }
                "slim_sharp" -> {
                    if (isFront) {
                        canvas.drawPath(Path().apply { moveTo(-1.0f, -3f); lineTo(1.0f, -3f); lineTo(2.4f, 9.4f); lineTo(-2.4f, 9.4f); close() }, fp)
                        canvas.drawPath(Path().apply { moveTo(-2.8f, 9.0f); lineTo(0f, 11.2f); lineTo(2.8f, 9.0f) }, Paint(np).apply { strokeWidth = 1.3f })
                    } else {
                        canvas.drawPath(Path().apply { moveTo(4.2f, -3.5f); lineTo(7.9f, 8.8f); lineTo(3.0f, 9.8f) }, Paint(np).apply { strokeWidth = 1.4f })
                    }
                }
                "broad" -> {
                    if (isFront) {
                        canvas.drawPath(Path().apply { moveTo(-3.4f, -2.5f); lineTo(3.4f, -2.5f); lineTo(6.0f, 9.4f); lineTo(-6.0f, 9.4f); close() }, fp)
                        canvas.drawPath(Path().apply { moveTo(-5.8f, 8.4f); quadTo(0f, 11.8f, 5.8f, 8.4f) }, np)
                        fp.color = skinDeep
                        canvas.drawOval(RectF(-6.0f, 8.0f, -2.0f, 10.2f), fp); canvas.drawOval(RectF(2.0f, 8.0f, 6.0f, 10.2f), fp)
                    } else {
                        canvas.drawPath(Path().apply { moveTo(2.5f, -3f); lineTo(8.5f, 8.0f); lineTo(0.4f, 9.8f); close() }, fp)
                        canvas.drawPath(Path().apply { moveTo(3.2f, -3.5f); quadTo(7.2f, 3.8f, 8.8f, 7.8f); quadTo(7.4f, 10.8f, 1.5f, 10.2f) }, np)
                        fp.color = skinDeep; canvas.drawOval(RectF(0.2f, 8.3f, 4.8f, 10.6f), fp)
                    }
                }
                "aquiline" -> {
                    if (isFront) {
                        canvas.drawPath(Path().apply { moveTo(-1.8f, -3.8f); lineTo(1.8f, -3.8f); lineTo(4.0f, 10.0f); lineTo(-4.0f, 10.0f); close() }, fp)
                        canvas.drawPath(Path().apply { moveTo(-3.8f, 8.6f); quadTo(0f, 12.6f, 3.8f, 8.6f) }, np)
                        fp.color = skinDeep; canvas.drawOval(RectF(-3.8f, 8.2f, -1.2f, 10.0f), fp); canvas.drawOval(RectF(1.2f, 8.2f, 3.8f, 10.0f), fp)
                    } else {
                        canvas.drawPath(Path().apply { moveTo(3.5f, -3.8f); quadTo(9.4f, 2.2f, 7.8f, 8.8f); quadTo(6.2f, 11.4f, 2.2f, 9.8f) }, np)
                        fp.color = skinDeep; canvas.drawOval(RectF(1.0f, 8.6f, 4.0f, 10.4f), fp)
                    }
                }
                "snub" -> {
                    if (isFront) {
                        canvas.drawPath(Path().apply { moveTo(-2.6f, 7.4f); quadTo(0f, 5.8f, 2.6f, 7.4f) }, Paint(np).apply { strokeWidth = 1.35f })
                        fp.color = skinDeep; canvas.drawCircle(-2.1f, 8.3f, 1.1f, fp); canvas.drawCircle(2.1f, 8.3f, 1.1f, fp)
                    } else {
                        canvas.drawPath(Path().apply { moveTo(3.4f, 2.5f); quadTo(6.8f, 5.2f, 6.2f, 8.2f); lineTo(2.4f, 8.8f) }, Paint(np).apply { strokeWidth = 1.45f })
                    }
                }
                "minimal" -> {
                    val mxN = if (isFront) 0f else 4.8f
                    canvas.drawPath(Path().apply { moveTo(mxN - 1.2f, 7.2f); quadTo(mxN + 1.0f, 8.5f, mxN + 2.2f, 7.2f) }, Paint(np).apply { strokeWidth = 1.2f })
                }
                else -> { // sculpted
                    if (isFront) {
                        canvas.drawPath(Path().apply { moveTo(-2f, -3f); lineTo(2f, -3f); lineTo(4.2f, 9.2f); lineTo(-4.2f, 9.2f); close() }, fp)
                        canvas.drawPath(Path().apply { moveTo(-4f, 8.8f); quadTo(0f, 11.2f, 4f, 8.8f) }, np)
                        fp.color = skinDeep
                        canvas.drawOval(RectF(-4.3f, 8.3f, -1.3f, 10.1f), fp); canvas.drawOval(RectF(1.3f, 8.3f, 4.3f, 10.1f), fp)
                    } else {
                        canvas.drawPath(Path().apply { moveTo(3.5f, -3f); lineTo(7.2f, 8.2f); lineTo(1.2f, 9.5f); close() }, fp)
                        canvas.drawPath(Path().apply { moveTo(4.2f, -3.5f); quadTo(6.8f, 3.5f, 7.6f, 7.5f); quadTo(7.2f, 10.2f, 3.0f, 10.2f) }, np)
                        fp.color = skinDeep; canvas.drawOval(RectF(0.6f, 8.5f, 4.2f, 10.5f), fp)
                    }
                }
            }
            canvas.restore()
        }

        // Lip / mouth styles (5 styles) + talking mouth
        val mx = if (isFront) 0f else 3.5f
        val my = 20.5f
        val lipWMul = when (lipStyle) { "wide" -> 1.22f; "heart" -> 0.80f; "thin" -> 0.94f; "full_gloss" -> 1.06f; else -> 1.0f }
        val lipThickMul = when (lipStyle) { "full_gloss" -> 1.38f; "heart" -> 1.24f; "thin" -> 0.56f; else -> 1.0f }
        val effMW = mW * lipWMul
        if (mOpen > 0.14f) {
            val oh = 3.5f + mOpen * 9.5f
            val cornerY = my - mCurve * 3.8f
            val mp = Path().apply {
                moveTo(mx - effMW, cornerY)
                quadTo(mx, my - oh * 0.42f - mCurve * 1.5f, mx + effMW, cornerY - smirk * 3.2f)
                quadTo(mx, my + oh + mCurve * 2.5f, mx - effMW, cornerY); close()
            }
            fp.color = Color.parseColor("#3A1016"); canvas.drawPath(mp, fp)
            canvas.save(); canvas.clipPath(mp)
            if (expr.optBoolean("teeth", false) || mOpen > 0.34f) {
                fp.color = Color.parseColor("#F8FAFC")
                canvas.drawRect(mx - effMW, my - oh * 0.5f, mx + effMW, my - oh * 0.5f + max(3.2f, oh * 0.42f), fp)
            }
            fp.color = Color.parseColor("#A83848")
            canvas.drawOval(RectF(mx - effMW * 0.65f, my + oh * 0.4f, mx + effMW * 0.65f, my + oh * 1.3f), fp)
            canvas.restore()
            canvas.drawPath(mp, Paint(sp).apply { color = ink; strokeWidth = 1.7f })
        } else {
            val cL = my - mCurve * 4.2f
            val cR = my - mCurve * 4.2f - smirk * 4.5f
            val midY = my + mCurve * 2.0f
            val lipW = effMW * (if (isFem) 0.92f else 0.96f)
            if (lipStyle == "thin") {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = shadeColor(lipCol, -44); strokeWidth = 1.55f; strokeCap = Paint.Cap.ROUND }
                canvas.drawPath(Path().apply { moveTo(mx - lipW, cL); quadTo(mx, midY + 0.8f, mx + lipW, cR) }, lp)
            } else {
                val upH = (if (isFem) 3.5f else 2.6f) * lipThickMul
                val loH = (if (isFem) 5.2f else 4.2f) * lipThickMul
                // Upper cupid's bow
                fp.color = alphaColor(if (isFem || lipStyle == "full_gloss") shadeColor(lipCol, -4) else shadeColor(skin, -16), if (isFem || lipStyle == "full_gloss") 0.94f else 0.58f)
                canvas.drawPath(Path().apply {
                    moveTo(mx - lipW, cL); quadTo(mx - lipW * 0.32f, midY - upH, mx, midY - 1.5f * lipThickMul)
                    quadTo(mx + lipW * 0.32f, midY - upH, mx + lipW, cR); quadTo(mx, midY + 0.4f, mx - lipW, cL); close()
                }, fp)
                // Lower lip
                fp.color = alphaColor(if (isFem || lipStyle == "full_gloss") shadeColor(lipCol, 12) else lipCol, if (isFem || lipStyle == "full_gloss") 0.95f else 0.65f)
                canvas.drawPath(Path().apply {
                    moveTo(mx - lipW * 0.78f, cL + 0.4f); quadTo(mx, midY + loH, mx + lipW * 0.78f, cR + 0.4f)
                    quadTo(mx, midY + 0.2f, mx - lipW * 0.78f, cL + 0.4f); close()
                }, fp)
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = shadeColor(lipCol, -42); strokeWidth = 1.35f; strokeCap = Paint.Cap.ROUND }
                canvas.drawPath(Path().apply { moveTo(mx - lipW, cL); quadTo(mx, midY + 0.5f, mx + lipW, cR) }, lp)
                lp.color = Color.argb(if (lipStyle == "full_gloss") 210 else 122, 255, 255, 255)
                lp.strokeWidth = if (lipStyle == "full_gloss") 1.9f else 1.15f
                canvas.drawPath(Path().apply { moveTo(mx - 3.2f, midY + 2.2f * lipThickMul); quadTo(mx, midY + 2.8f * lipThickMul, mx + 3.0f, midY + 2.2f * lipThickMul) }, lp)
            }
        }

        // Face marks (freckles, beauty mark, scars, tilak, round bindi, dimples)
        if (!isSil) {
            drawFaceMarks(canvas, faceMark, isFront, false, skin, ink)
        }

        // Tears & sweat drops
        if (expr.optBoolean("tears", false)) {
            val ty = (localT * 24f) % 18f
            fp.color = Color.argb(220, 147, 219, 255)
            canvas.drawOval(RectF((if (isFront) -12f else -9f) - 2.2f, 5f + ty - 3.6f, (if (isFront) -12f else -9f) + 2.2f, 5f + ty + 3.6f), fp)
            canvas.drawOval(RectF((if (isFront) 12f else 14f) - 2f, 7f + ((ty + 8f) % 18f) - 3.2f, (if (isFront) 12f else 14f) + 2f, 7f + ((ty + 8f) % 18f) + 3.2f), fp)
        }
        if (expr.optBoolean("sweat", false)) {
            val syD = sin(localT * 4f) * 2.5f
            fp.color = Color.parseColor("#7DD3FC")
            canvas.drawPath(Path().apply { moveTo(-21f, -14f + syD); quadTo(-25f, -5f + syD, -21f, -3f + syD); quadTo(-17f, -5f + syD, -21f, -14f + syD); close() }, fp)
        }
    }

    private fun drawExpressiveEye(
        canvas: Canvas, ex: Float, ey: Float, ewBase: Float, ehBase: Float, sideSign: Float,
        isFem: Boolean, isSil: Boolean, eyeOpen: Float, squint: Float, lidAng: Float, pupilSc: Float,
        skin: Int, skinDeep: Int, ink: Int, eyeCol: Int, irisCol: Int, pupilCol: Int,
        gazeX: Float = 0f, gazeY: Float = 0f,
        eyeStyle: String = "almond"
    ) {
        val ew = ewBase * when (eyeStyle) {
            "round_big" -> 1.06f
            "sharp_fierce" -> 1.12f
            "narrow_wise" -> 1.05f
            "doe_soft" -> 1.02f
            else -> 1.0f
        }
        val eh = ehBase * when (eyeStyle) {
            "round_big" -> 1.32f
            "doe_soft" -> 1.24f
            "sharp_fierce" -> 0.78f
            "narrow_wise" -> 0.64f
            "hooded" -> 0.88f
            "sleepy" -> 0.70f
            else -> 1.0f
        }
        val effOpen = if (eyeStyle == "sleepy") eyeOpen * 0.68f else eyeOpen
        val openH = max(0.8f, eh * effOpen * (1f - squint * 0.42f))
        canvas.save(); canvas.translate(ex, ey)
        if (effOpen < 0.18f) {
            val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 2.1f; strokeCap = Paint.Cap.ROUND }
            canvas.drawPath(Path().apply { moveTo(-ew, 0.5f); quadTo(0f, 3.2f, ew, 0.5f) }, lp)
            canvas.restore(); return
        }
        val styleTilt = when (eyeStyle) {
            "sharp_fierce" -> if (sideSign > 0f) -1.8f else 1.8f
            "doe_soft" -> if (sideSign > 0f) 0.9f else -0.9f
            "sleepy" -> if (sideSign > 0f) 1.2f else -1.2f
            else -> 0f
        }
        val tiltSharp = lidAng * 2.6f + styleTilt
        val eyePath = Path().apply {
            if (eyeStyle == "round_big") {
                addOval(RectF(-ew, -openH * 1.02f, ew, openH * 0.96f), Path.Direction.CW)
            } else {
                moveTo(-ew, 0.5f)
                cubicTo(-ew * 0.5f, -openH * 1.12f - tiltSharp, ew * 0.55f, -openH * 1.12f + tiltSharp, ew, 0.3f)
                quadTo(0f, openH * 0.85f, -ew, 0.5f); close()
            }
        }
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = if (isSil) ink else eyeCol }
        canvas.drawPath(eyePath, fp)
        canvas.save(); canvas.clipPath(eyePath)
        val irisR = min(ew * 0.62f, eh * 0.95f) * (if (eyeStyle == "round_big" || eyeStyle == "doe_soft") 1.10f else if (isFem) 1.04f else 0.98f)
        val gx = gazeX.coerceIn(-ew * 0.36f, ew * 0.36f)
        val gy = gazeY.coerceIn(-eh * 0.28f, eh * 0.28f)
        canvas.save(); canvas.translate(gx, gy)
        fp.shader = RadialGradient(0f, irisR * 0.18f, irisR, intArrayOf(shadeColor(irisCol, 34), irisCol, shadeColor(irisCol, -36), shadeColor(irisCol, -58)), floatArrayOf(0f, 0.62f, 0.88f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, -0.15f, irisR, fp); fp.shader = null
        fp.color = alphaColor(shadeColor(irisCol, 52), 0.42f)
        canvas.drawArc(RectF(-irisR * 0.48f, irisR * 0.32f - irisR * 0.48f, irisR * 0.48f, irisR * 0.32f + irisR * 0.48f), 10f, 160f, true, fp)
        fp.color = pupilCol
        canvas.drawCircle(0f, -0.15f, irisR * 0.46f * max(0.74f, pupilSc), fp)
        fp.color = Color.WHITE
        val catchMul = if (eyeStyle == "round_big" || eyeStyle == "doe_soft") 1.25f else 1.0f
        canvas.drawCircle(-irisR * 0.32f, -irisR * 0.30f, max(1.0f, irisR * 0.25f * catchMul), fp)
        fp.color = Color.argb(200, 255, 255, 255)
        canvas.drawCircle(irisR * 0.28f, irisR * 0.26f, max(0.65f, irisR * 0.13f * catchMul), fp)
        canvas.restore()
        fp.color = Color.argb(if (eyeStyle == "hooded" || eyeStyle == "sleepy") 66 else 42, 18, 22, 36)
        canvas.drawOval(RectF(-ew * 1.1f, -openH * 1.47f, ew * 1.1f, -openH * (if (eyeStyle == "hooded" || eyeStyle == "sleepy") 0.20f else 0.43f)), fp)
        canvas.restore()

        // Sculpted tapered upper lash line
        fp.color = ink
        val wingBoost = if (eyeStyle == "doe_soft" || eyeStyle == "sharp_fierce") 1.4f else 0f
        val outX = if (sideSign == 1f) ew + (if (isFem) 2.6f else 0.7f) + wingBoost else -ew - (if (isFem) 2.6f else 0.7f) - wingBoost
        val inX = if (sideSign == 1f) -ew else ew
        val lashH = (if (isFem) 2.4f else 1.7f) + (if (eyeStyle == "doe_soft" || eyeStyle == "hooded") 0.8f else 0f)
        canvas.drawPath(Path().apply {
            moveTo(inX, 0.5f)
            cubicTo(inX * 0.5f, -openH * 1.15f - lashH, outX * 0.55f, -openH * 1.15f - lashH * 1.15f, outX, (if (isFem || eyeStyle == "doe_soft") -1.6f else 0.1f) + tiltSharp)
            cubicTo(outX * 0.55f, -openH * 1.02f, inX * 0.5f, -openH * 1.02f, inX, 0.6f); close()
        }, fp)
        // Hooded eyelid crease line
        if (eyeStyle == "hooded" && !isSil) {
            val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -48), 0.72f); strokeWidth = 1.05f; strokeCap = Paint.Cap.ROUND }
            canvas.drawPath(Path().apply { moveTo(-ew * 0.88f, -openH * 1.05f); quadTo(0f, -openH * 1.48f, ew * 0.88f, -openH * 1.05f) }, cp)
        }
        // Waterline
        val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -44), 0.65f); strokeWidth = 0.85f }
        canvas.drawPath(Path().apply { moveTo(-ew * 0.72f, 0.9f); quadTo(0f, openH * 0.84f, ew * 0.75f, 0.6f) }, wp)
        canvas.restore()
    }

    private fun drawBrow(
        canvas: Canvas, bx: Float, by: Float, bw: Float, sideSign: Float, isFem: Boolean,
        hairCol: Int, bLift: Float, bTilt: Float, bArch: Float, smirk: Float,
        browStyle: String = "classic"
    ) {
        val innerY = by - bLift * 5.2f - bTilt * 4.5f + (if (browStyle == "straight") 1.0f else 0f)
        val outerY = by - bLift * 3.5f + bTilt * 3.8f - (if (sideSign == 1f) smirk * 3.5f else 0f)
        val archBoost = when (browStyle) {
            "arched_glam" -> 2.8f
            "straight" -> -bArch * 3.5f
            else -> 0f
        }
        val midY = (innerY + outerY) * 0.5f - bArch * 4.5f - archBoost
        val thick = when (browStyle) {
            "thick_bold" -> 4.3f
            "bushy" -> 4.9f
            "thin_fine" -> 1.3f
            "arched_glam" -> if (isFem) 1.85f else 2.5f
            "straight" -> if (isFem) 2.2f else 3.1f
            else -> if (isFem) 2.0f else 3.0f
        }
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = hairCol }
        val p = Path().apply {
            if (sideSign < 0f) {
                moveTo(bx + bw * 0.5f, innerY - thick * 0.5f)
                quadTo(bx, midY - thick * 0.58f, bx - bw * 0.56f, outerY)
                quadTo(bx, midY + thick * 0.45f, bx + bw * 0.5f, innerY + thick * 0.55f)
            } else {
                moveTo(bx - bw * 0.5f, innerY - thick * 0.5f)
                quadTo(bx, midY - thick * 0.58f, bx + bw * 0.56f, outerY)
                quadTo(bx, midY + thick * 0.45f, bx - bw * 0.5f, innerY + thick * 0.55f)
            }
            close()
        }
        canvas.drawPath(p, fp)
        if (browStyle == "bushy") {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = shadeColor(hairCol, -24); strokeWidth = 1.15f; strokeCap = Paint.Cap.ROUND }
            for (k in -2..2) {
                val tx = bx + k * (bw * 0.16f)
                canvas.drawLine(tx, midY + 1.5f, tx - sideSign * 2.4f, midY - thick * 0.78f, sp)
            }
        }
    }

    private fun drawSideHead(
        canvas: Canvas, isFem: Boolean, isSil: Boolean, isNoir: Boolean, isLineless: Boolean,
        skin: Int, skinSh: Int, skinDeep: Int, skinLine: Int, ink: Int,
        irisCol: Int, pupilCol: Int, eyeCol: Int, lipCol: Int, hairCol: Int,
        expr: JSONObject, eyeOpen: Float, pupilSc: Float, mOpen: Float, mCurve: Float,
        beardKind: String, mEyeSize: Float, localT: Float,
        eyeStyle: String = "almond", noseStyle: String = "sculpted", earStyle: String = "normal",
        browStyle: String = "classic", lipStyle: String = "natural", faceMark: String = "",
        mEarSize: Float = 1f, mNoseSize: Float = 1f
    ) {
        val jawOpenPx = mOpen * 5.2f
        val noseTipX = when (noseStyle) {
            "button" -> (if (isFem) 26.2f else 27.6f)
            "snub" -> 26.8f
            "minimal" -> 25.0f
            "aquiline" -> 31.2f
            "broad" -> 30.8f
            "slim_sharp" -> 30.2f
            else -> if (isFem) 28.2f else 29.8f
        }.let { 22.0f + (it - 22.0f) * mNoseSize }
        val noseTipY = when (noseStyle) {
            "button", "snub" -> 4.6f
            "aquiline" -> 7.2f
            else -> if (isFem) 5.8f else 6.4f
        }
        val noseBridgeX = if (noseStyle == "aquiline") noseTipX - 0.2f else if (noseStyle == "slim_sharp") 24.4f else 25.2f
        val noseBridgeY = if (noseStyle == "aquiline") 0.8f else 2.0f
        val chinX = if (isFem) 21.8f else 23.8f
        val chinY = (if (isFem) 33.0f else 34.2f) + jawOpenPx * 0.45f
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = skinLine; strokeWidth = if (isLineless) 0f else 1.7f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }

        val p = Path().apply {
            moveTo(-2f, -37.5f)
            cubicTo(13.5f, -37.5f, 22.8f, -25.5f, 22.6f, -11.5f)
            quadTo(23.2f, -7.0f, 21.8f, -2.5f)
            quadTo(noseBridgeX, noseBridgeY, noseTipX, noseTipY)
            quadTo(noseTipX + 0.5f, noseTipY + 2.5f, 23.4f, 9.6f)
            quadTo(23.0f, 11.4f, 24.0f, 13.0f)
            quadTo(26.2f, 14.5f, 23.6f, 16.8f)
            if (mOpen > 0.14f) quadTo(19.6f, 17.4f + jawOpenPx * 0.35f, 23.4f, 19.2f + jawOpenPx)
            quadTo(25.8f, 20.8f + jawOpenPx, 22.2f, 23.2f + jawOpenPx * 0.9f)
            quadTo(21.4f, 25.0f + jawOpenPx * 0.7f, chinX, 28.4f + jawOpenPx * 0.55f)
            quadTo(chinX - 0.6f, chinY, 16.0f, chinY + 0.6f)
            quadTo(3.5f, 33.2f + jawOpenPx * 0.2f, -5.8f, 25.5f)
            cubicTo(-19.5f, 19.5f, -26.8f, 5.5f, -26.2f, -11.5f)
            cubicTo(-25.8f, -26.5f, -16f, -37.5f, -2f, -37.5f); close()
        }
        fp.shader = RadialGradient(10f, -9f, 43f, intArrayOf(shadeColor(skin, 22), shadeColor(skin, 4), skin, shadeColor(skin, -22)), floatArrayOf(0f, 0.36f, 0.7f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(p, fp); fp.shader = null
        if (!isSil && !isNoir) {
            canvas.save(); canvas.clipPath(p)
            fp.shader = RadialGradient(12f, 9f, 11f, Color.argb(if (isFem) 78 else 36, 238, 104, 120), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(12f, 9f, 11f, fp); fp.shader = null
            canvas.restore()
        }
        if (!isLineless) canvas.drawPath(p, sp)

        // Side-profile wedge eye matching eyeStyle
        val ex = 16.0f; val ey = -2.4f
        val ehMul = when (eyeStyle) { "round_big" -> 1.28f; "doe_soft" -> 1.2f; "sharp_fierce" -> 0.78f; "narrow_wise" -> 0.64f; "sleepy" -> 0.7f; else -> 1f }
        val effOpen = if (eyeStyle == "sleepy") eyeOpen * 0.68f else eyeOpen
        val eH = 4.9f * mEyeSize * ehMul * max(0.06f, effOpen)
        if (effOpen > 0.16f) {
            val ep = Path().apply {
                moveTo(ex - 4.8f, ey + 0.5f); quadTo(ex + 0.6f, ey - eH, ex + 4.2f, ey - eH * 0.45f)
                quadTo(ex + 4.6f, ey + eH * 0.45f, ex + 3.6f, ey + eH * 0.72f); quadTo(ex - 0.6f, ey + eH * 0.65f, ex - 4.8f, ey + 0.5f); close()
            }
            fp.color = if (isSil) ink else eyeCol; canvas.drawPath(ep, fp)
            canvas.save(); canvas.clipPath(ep)
            fp.color = irisCol; canvas.drawOval(RectF(ex, ey - 3.9f * mEyeSize * ehMul, ex + 4.6f * mEyeSize, ey + 3.9f * mEyeSize * ehMul), fp)
            fp.color = pupilCol; canvas.drawCircle(ex + 2.7f, ey, 1.5f * mEyeSize * pupilSc, fp)
            fp.color = Color.WHITE; canvas.drawCircle(ex + 2.9f, ey - 1.5f, 1.15f, fp)
            canvas.restore()
            canvas.drawPath(Path().apply { moveTo(ex - (if (isFem || eyeStyle == "doe_soft") 6.2f else 4.8f), ey - (if (isFem || eyeStyle == "doe_soft") 0.9f else -0.3f)); quadTo(ex + 0.6f, ey - eH - 0.8f, ex + 4.5f, ey - eH * 0.35f) }, Paint(sp).apply { color = ink; strokeWidth = if (isFem) 2.4f else 2.0f })
        } else {
            canvas.drawPath(Path().apply { moveTo(ex - 4.6f, ey + 0.6f); quadTo(ex + 0.4f, ey + 2.2f, ex + 4.2f, ey + 0.4f) }, Paint(sp).apply { color = ink; strokeWidth = 2.0f })
        }
        // Tapered side-profile eyebrow matching browStyle
        val browLift = expr.optDouble("browLift", 0.0).toFloat() * 4f
        val browThick = when (browStyle) { "thick_bold" -> 3.6f; "bushy" -> 4.4f; "thin_fine" -> 1.2f; else -> 2.1f }
        val archLift = if (browStyle == "arched_glam") 2.6f else if (browStyle == "straight") -1.2f else 0f
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = hairCol }
        canvas.drawPath(Path().apply {
            moveTo(9.5f, -10.5f - browLift)
            quadTo(16.5f, -12.6f - browLift - browThick * 0.6f - archLift, 23.0f, -11.2f - browLift)
            quadTo(16.5f, -11.4f - browLift + browThick * 0.4f - archLift, 9.5f, -8.8f - browLift)
            close()
        }, bp)

        // Side ear matching earStyle & mEarSize
        val earLn = Paint(sp).apply { color = alphaColor(shadeColor(skin, -42), 0.58f); strokeWidth = 1.2f }
        drawSingleEar(canvas, -6.7f, 5.2f, -1f, earStyle, mEarSize, skin, skinSh, skinLine, isLineless, isSil, sp, earLn)

        // Face marks in side view
        if (!isSil) {
            drawFaceMarks(canvas, faceMark, false, true, skin, ink)
        }

        // Soft sculpted side lip contour matching lipStyle
        if (!isSil && !isNoir && mOpen <= 0.14f) {
            val lMul = when (lipStyle) { "full_gloss" -> 1.4f; "thin" -> 0.5f; else -> 1f }
            if (lipStyle != "thin") {
                fp.color = alphaColor(lipCol, if (isFem || lipStyle == "full_gloss") 0.92f else 0.58f)
                canvas.drawPath(Path().apply {
                    moveTo(23.6f, 16.8f); quadTo(20.6f, 14.5f - (lMul - 1f) * 2.2f, 18.8f, 16.6f)
                    quadTo(21.4f, 20.5f + (lMul - 1f) * 2.5f, 23.8f, 17.8f); close()
                }, fp)
            }
            canvas.drawPath(Path().apply { moveTo(23.6f, 16.8f); quadTo(20.6f, 17.2f - mCurve * 2.4f, 18.4f, 16.8f - mCurve * 2.8f) }, Paint(sp).apply { color = shadeColor(lipCol, -40); strokeWidth = if (isFem) 1.7f else 1.3f })
        }
    }

    private fun drawSideHair(
        canvas: Canvas, hStyle: String, isFem: Boolean, isSil: Boolean, isLineless: Boolean,
        hairCol: Int, hairHi: Int, primary: Int, accent: Int, ink: Int, sway: Float, rimCol: Int?
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(-12f, -50f, 10f, 28f, intArrayOf(shadeColor(hairCol, 24), hairCol, shadeColor(hairCol, -24)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = if (isLineless) Color.TRANSPARENT else ink
            strokeWidth = 1.95f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val hiP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(hairHi, 0.48f); strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND
        }
        val dkP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(shadeColor(hairCol, -34), 0.56f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
        }

        when (hStyle) {
            "hooded" -> {
                fp.shader = LinearGradient(-30f, -46f, 20f, 34f, shadeColor(primary, 16), shadeColor(primary, -26), Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(-24f, 26f); cubicTo(-36f, -8f, -26f, -46f, 8f, -45f)
                    lineTo(24f, -20f); quadTo(6f, -28f, -7f, -13f)
                    quadTo(-14f, 8f, -9f, 28f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
            }
            "pompadour" -> {
                val p = Path().apply {
                    moveTo(-12f, 22f)
                    cubicTo(-30f, 12f, -33f, -22f, -11f, -40f)
                    cubicTo(8f, -55f, 33f, -50f, 34f, -30f)
                    cubicTo(29f, -20f, 20f, -20f, 13f, -23f)
                    quadTo(2f, -18f, -4f, -4f)
                    quadTo(-9f, 10f, -12f, 22f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                // Swept ribbon comb lines + temple fade + glossy crown sheen
                canvas.drawPath(Path().apply {
                    moveTo(-18f, -12f); quadTo(-2f, -38f, 28f, -34f)
                    moveTo(-16f, -2f); quadTo(0f, -28f, 26f, -26f)
                    moveTo(-14f, 8f); quadTo(-4f, -10f, 6f, -14f)
                }, dkP)
                if (!isSil) canvas.drawPath(Path().apply { moveTo(-8f, -34f); quadTo(10f, -46f, 26f, -35f) }, hiP)
            }
            "spiky_fade", "messy_spiky" -> {
                val p = Path().apply {
                    moveTo(-11f, 22f); cubicTo(-28f, 12f, -30f, -14f, -22f, -30f)
                    lineTo(-27f, -42f); lineTo(-14f, -37f); lineTo(-8f, -50f); lineTo(4f, -40f); lineTo(18f, -48f); lineTo(20f, -32f)
                    lineTo(29f, -28f); quadTo(19f, -19f, 12f, -22f); quadTo(0f, -16f, -4f, -2f); quadTo(-8f, 10f, -11f, 22f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                if (!isSil) canvas.drawArc(RectF(-16f, -40f, 16f, -14f), 205f, 105f, false, hiP)
            }
            "afro" -> {
                fp.shader = RadialGradient(-10f, -22f, 44f, intArrayOf(shadeColor(hairCol, 22), hairCol, shadeColor(hairCol, -28)), null, Shader.TileMode.CLAMP)
                val cloud = Path().apply {
                    moveTo(-14f, 20f); quadTo(-36f, 26f, -44f, 4f); quadTo(-54f, -14f, -42f, -32f)
                    quadTo(-34f, -52f, -12f, -54f); quadTo(10f, -58f, 24f, -38f)
                    quadTo(28f, -20f, 16f, -12f); quadTo(4f, -20f, -4f, -10f); quadTo(-10f, 4f, -14f, 20f); close()
                }
                canvas.drawPath(cloud, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(cloud, sp)
                if (!isSil) canvas.drawArc(RectF(-34f, -44f, 10f, -6f), 200f, 110f, false, hiP)
            }
            "flat_top" -> {
                val p = Path().apply {
                    moveTo(-12f, 18f); cubicTo(-28f, 6f, -30f, -22f, -24f, -44f)
                    lineTo(22f, -44f); lineTo(22f, -22f); quadTo(6f, -23f, -3f, -10f); quadTo(-10f, 5f, -12f, 18f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            "mohawk" -> {
                val p = Path().apply {
                    moveTo(-22f, 14f); cubicTo(-34f, -14f, -20f, -50f, 8f, -54f)
                    quadTo(24f, -48f, 23f, -22f); quadTo(10f, -32f, -5f, -22f); quadTo(-16f, -8f, -22f, 14f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            "old_man_fringe" -> {
                val p = Path().apply {
                    moveTo(-12f, 22f); cubicTo(-30f, 14f, -32f, -12f, -20f, -20f)
                    quadTo(-6f, -15f, 2f, -8f); quadTo(-6f, 0f, -9f, 12f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            else -> {
                val isLong = hStyle in setOf("sleek_straight", "long_flowing", "long_wavy_layers", "long_bangs", "half_up_waves", "french_bob", "wavy_bob", "curly_bob")
                val isBob = hStyle in setOf("french_bob", "wavy_bob", "curly_bob")
                if (hStyle == "bun") {
                    canvas.drawCircle(-28f, -14f, 13f, fp); if (!isLineless) canvas.drawCircle(-28f, -14f, 13f, sp)
                } else if (hStyle == "man_bun") {
                    canvas.drawCircle(-17f, -40f, 11.5f, fp); if (!isLineless) canvas.drawCircle(-17f, -40f, 11.5f, sp)
                } else if (hStyle == "high_ponytail") {
                    val tail = Path().apply {
                        moveTo(-22f, -24f); cubicTo(-36f, -16f, -42f + sway * 0.4f, 18f, -26f + sway, 66f)
                        quadTo(-16f + sway * 0.7f, 70f, -14f + sway * 0.5f, 48f)
                        cubicTo(-16f, 14f, -16f, -8f, -16f, -22f); close()
                    }
                    canvas.drawPath(tail, fp); if (!isLineless) canvas.drawPath(tail, sp)
                    val tieP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
                    canvas.drawOval(RectF(-25f, -29f, -14f, -19f), tieP)
                }
                if (isLong) {
                    val dropY = if (isBob) 44f else 92f
                    val drape = Path().apply {
                        moveTo(-16f, -16f)
                        cubicTo(-34f, -8f, -38f + sway * 0.4f, dropY * 0.55f, -26f + sway, dropY)
                        quadTo(-12f + sway * 0.7f, dropY + 8f, -4f + sway * 0.4f, dropY - 10f)
                        cubicTo(-10f, dropY * 0.4f, -10f, 14f, -4f, -10f); close()
                    }
                    canvas.drawPath(drape, fp); if (!isLineless) canvas.drawPath(drape, sp)
                }
                // Sleek cranial side-profile cap framing forehead & ear cleanly
                val cap = Path().apply {
                    moveTo(-11f, 22f)
                    cubicTo(-29f, 12f, -32f, -20f, -12f, -39f)
                    cubicTo(5f, -46f, 24f, -35f, 25f, -15f)
                    quadTo(16f, -23f, 6f, -19f)
                    quadTo(-2f, -12f, -3f, 0f)
                    quadTo(-7f, 9f, -11f, 22f); close()
                }
                canvas.drawPath(cap, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(cap, sp)
                // Delicate cheek-framing side wisp tucked gracefully behind the eye (along temple/jaw)
                if (isLong || isFem) {
                    val wisp = Path().apply {
                        moveTo(2f, -20f); cubicTo(6f, -4f, 4f, 16f, -2f, if (isBob) 32f else 44f)
                        quadTo(-4f, 22f, -5f, -6f); close()
                    }
                    fp.shader = null; fp.color = hairCol
                    canvas.drawPath(wisp, fp); if (!isLineless) canvas.drawPath(wisp, sp)
                }
                canvas.drawPath(Path().apply { moveTo(-16f, -10f); quadTo(-6f, -28f, 14f, -26f) }, dkP)
                if (!isSil) {
                    canvas.drawArc(RectF(-18f, -34f, 14f, -8f), 205f, 108f, false, hiP)
                    if (rimCol != null) {
                        canvas.drawPath(Path().apply { moveTo(-26f, -16f); quadTo(-28f, 4f, -14f, 20f) }, Paint(hiP).apply { color = alphaColor(rimCol, 0.36f); strokeWidth = 1.6f })
                    }
                }
            }
        }
    }

    private fun drawFrontHair(
        canvas: Canvas, hStyle: String, view: String, isFront: Boolean, isFem: Boolean, isSil: Boolean, isLineless: Boolean,
        hairCol: Int, hairHi: Int, primary: Int, accent: Int, ink: Int, skinDeep: Int, sway: Float, rimCol: Int?
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(0f, -52f, 0f, 18f, intArrayOf(shadeColor(hairCol, 26), hairCol, shadeColor(hairCol, -24)), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
        }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = if (isLineless) Color.TRANSPARENT else ink
            strokeWidth = 1.9f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val hiP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(hairHi, 0.50f); strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND
        }
        val hiThin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(shadeColor(hairHi, 24), 0.36f); strokeWidth = 1.4f; strokeCap = Paint.Cap.ROUND
        }
        val dkP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(shadeColor(hairCol, -32), 0.58f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
        }
        val shCast = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = alphaColor(skinDeep, 0.28f); strokeWidth = 4.2f; strokeCap = Paint.Cap.ROUND
        }

        // Subtle soft forehead cast shadow beneath bangs so hair sits ON the head naturally!
        if (!isSil && hStyle !in setOf("bald", "hooded", "old_man_fringe")) {
            canvas.drawPath(Path().apply { moveTo(-22f, -15f); quadTo(0f, -21f, 22f, -15f) }, shCast)
        }

        when (hStyle) {
            "hooded" -> {
                fp.shader = LinearGradient(-36f, -48f, 36f, 26f, shadeColor(primary, 18), shadeColor(primary, -28), Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(-34f, 26f); cubicTo(-42f, -12f, -28f, -48f, 0f, -48f)
                    cubicTo(28f, -48f, 42f, -12f, 34f, 26f)
                    cubicTo(28f, -12f, 18f, -34f, 0f, -34f)
                    cubicTo(-18f, -34f, -28f, -12f, -26f, 26f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                if (rimCol != null && !isSil) {
                    canvas.drawPath(Path().apply { moveTo(-28f, -22f); quadTo(0f, -46f, 28f, -22f) }, Paint(hiThin).apply { color = alphaColor(rimCol, 0.40f); strokeWidth = 2.0f })
                }
            }
            "pompadour" -> {
                val p = Path().apply {
                    moveTo(-27.8f, 6f)
                    cubicTo(-31.5f, -10f, -31.5f, -30f, -21f, -43f)
                    cubicTo(-11f, -55f, 10f, -57f, 24f, -45f)
                    cubicTo(33f, -36f, 33f, -16f, 27.8f, 6f)
                    lineTo(24.2f, 2f)
                    cubicTo(25f, -12f, 22f, -20f, 14f, -24f)
                    quadTo(6f, -28f, -1f, -23f)
                    quadTo(-10f, -29f, -19f, -21f)
                    cubicTo(-23.5f, -14f, -24.8f, -6f, -24.2f, 2f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                // Feathered side-swept front lock
                fp.color = shadeColor(hairCol, -6)
                canvas.drawPath(Path().apply { moveTo(-15f, -26f); quadTo(-5f, -17f, 7f, -23f); quadTo(-3f, -28f, -11f, -33f); close() }, fp)
                // Glossy combed directional ribbons + halo sheen
                canvas.drawPath(Path().apply {
                    moveTo(-22f, -24f); quadTo(-8f, -44f, 16f, -41f)
                    moveTo(-17f, -33f); quadTo(2f, -50f, 24f, -35f)
                    moveTo(-7f, -26f); quadTo(8f, -37f, 25f, -24f)
                }, dkP)
                if (!isSil) {
                    canvas.drawPath(Path().apply { moveTo(-16f, -40f); quadTo(2f, -50f, 19f, -39f) }, hiP)
                    canvas.drawPath(Path().apply { moveTo(-10f, -34f); quadTo(4f, -42f, 16f, -33f) }, hiThin)
                }
            }
            "sleek_straight", "long_flowing", "long_wavy_layers" -> {
                val p = Path().apply {
                    moveTo(-30.5f, 14f)
                    cubicTo(-35f, -16f, -24f, -46f, 0f, -47f)
                    cubicTo(24f, -46f, 35f, -16f, 30.5f, 14f)
                    cubicTo(27f, -4f, 20f, -18f, 9f, -26f)
                    // Feathered graceful side-swept bang curtains!
                    cubicTo(3f, -16f, -4f, -12f, -12f, -10f)
                    quadTo(-6f, -17f, 1f, -24f)
                    cubicTo(-9f, -18f, -18f, -14f, -25f, -5f)
                    cubicTo(-28f, 1f, -29.5f, 8f, -30.5f, 14f); close()
                }
                canvas.drawPath(p, fp)
                // Silky tapered cheek-framing face locks (gently wind-swaying!)
                val lL = Path().apply {
                    moveTo(-30f, -4f); cubicTo(-34f, 12f, -32f + sway * 0.2f, 30f, -22f + sway * 0.35f, 48f)
                    quadTo(-20f + sway * 0.25f, 30f, -23.5f, 4f); close()
                }
                val lR = Path().apply {
                    moveTo(30f, -4f); cubicTo(34f, 12f, 32f + sway * 0.15f, 30f, 22f + sway * 0.25f, 48f)
                    quadTo(20f + sway * 0.18f, 30f, 23.5f, 4f); close()
                }
                canvas.drawPath(lL, fp); canvas.drawPath(lR, fp)
                fp.shader = null
                if (!isLineless) { canvas.drawPath(p, sp); canvas.drawPath(lL, sp); canvas.drawPath(lR, sp) }
                // Fine silky hair part & sweeping strands
                canvas.drawPath(Path().apply {
                    moveTo(7f, -43f); quadTo(-6f, -29f, -24f, -10f)
                    moveTo(8f, -42f); quadTo(18f, -24f, 28f, 4f)
                    moveTo(-2f, -38f); quadTo(-12f, -24f, -18f, -14f)
                }, dkP)
                // Lush anime-cinema "angel-ring" glossy sheen ribbons!
                if (!isSil) {
                    canvas.drawPath(Path().apply {
                        moveTo(-20f, -28f); quadTo(-10f, -37f, 2f, -31f)
                        moveTo(9f, -32f); quadTo(19f, -36f, 26f, -25f)
                    }, hiP)
                    canvas.drawPath(Path().apply {
                        moveTo(-18f, -23f); quadTo(-8f, -30f, 0f, -26f)
                    }, hiThin)
                }
            }
            "spiky_fade", "messy_spiky" -> {
                val p = Path().apply {
                    moveTo(-27.2f, 4f); cubicTo(-30f, -12f, -29f, -28f, -21f, -36f)
                    quadTo(-24f, -43f, -16f, -46f); quadTo(-11f, -42f, -9f, -40f)
                    quadTo(-6f, -50f, 3f, -53f); quadTo(6f, -45f, 9f, -41f)
                    quadTo(15f, -49f, 22f, -46f); quadTo(20f, -38f, 23f, -33f)
                    cubicTo(30f, -26f, 31f, -12f, 27.2f, 4f); lineTo(23.8f, 0f)
                    cubicTo(24f, -12f, 18f, -20f, 11f, -22f); quadTo(7f, -13f, 5f, -14f); quadTo(2f, -22f, -2f, -21f)
                    quadTo(-6f, -13f, -9f, -15f); quadTo(-12f, -22f, -17f, -20f)
                    cubicTo(-22f, -16f, -24f, -8f, -23.8f, 0f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                if (!isSil) canvas.drawArc(RectF(-18f, -42f, 18f, -14f), 205f, 125f, false, hiP)
            }
            "afro" -> {
                fp.shader = RadialGradient(-6f, -28f, 52f, intArrayOf(shadeColor(hairCol, 22), hairCol, shadeColor(hairCol, -28)), null, Shader.TileMode.CLAMP)
                val cloud = Path().apply {
                    moveTo(-30f, 8f); quadTo(-48f, 2f, -46f, -18f); quadTo(-48f, -38f, -30f, -44f)
                    quadTo(-20f, -60f, 0f, -58f); quadTo(20f, -60f, 30f, -44f)
                    quadTo(48f, -38f, 46f, -18f); quadTo(48f, 2f, 30f, 8f)
                    quadTo(26f, -18f, 0f, -24f); quadTo(-26f, -18f, -30f, 8f); close()
                }
                canvas.drawPath(cloud, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(cloud, sp)
                if (!isSil) canvas.drawArc(RectF(-28f, -48f, 28f, -8f), 205f, 125f, false, hiP)
            }
            "buzz_cut" -> {
                val p = Path().apply {
                    moveTo(-27.5f, 2f); cubicTo(-29f, -16f, -24f, -36f, 0f, -39f); cubicTo(24f, -36f, 29f, -16f, 27.5f, 2f)
                    lineTo(24.5f, 0f); cubicTo(24.5f, -12f, 21f, -21f, 14f, -24f); quadTo(0f, -26f, -14f, -24f)
                    cubicTo(-21f, -21f, -24.5f, -12f, -24.5f, 0f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
            }
            "long_bangs", "french_bob", "wavy_bob", "curly_bob" -> {
                val p = Path().apply {
                    moveTo(-31f, 14f); cubicTo(-36f, -16f, -24f, -46f, 0f, -46f); cubicTo(24f, -46f, 36f, -16f, 31f, 14f)
                    lineTo(24f, 6f); lineTo(22f, -14f)
                    // Feathered chic bangs!
                    lineTo(14f, -10f); lineTo(9f, -16f); lineTo(2f, -9f); lineTo(-4f, -16f); lineTo(-11f, -10f); lineTo(-17f, -16f); lineTo(-22f, -12f)
                    lineTo(-24f, 6f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                if (!isSil) {
                    canvas.drawPath(Path().apply { moveTo(-20f, -24f); quadTo(0f, -34f, 20f, -24f) }, hiP)
                    canvas.drawPath(Path().apply { moveTo(-12f, -14f); lineTo(-10f, -24f); moveTo(6f, -14f); lineTo(8f, -24f) }, dkP)
                }
            }
            "mohawk" -> {
                val p = Path().apply { moveTo(-9f, -20f); lineTo(-11f, -52f); lineTo(0f, -58f); lineTo(11f, -52f); lineTo(9f, -20f); close() }
                canvas.drawPath(p, fp); fp.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            "old_man_fringe" -> {
                val lP = Path().apply { moveTo(-28f, 4f); cubicTo(-30f, -14f, -24f, -24f, -18f, -22f); lineTo(-22f, 2f); close() }
                val rP = Path().apply { moveTo(28f, 4f); cubicTo(30f, -14f, 24f, -24f, 18f, -22f); lineTo(22f, 2f); close() }
                canvas.drawPath(lP, fp); canvas.drawPath(rP, fp); fp.shader = null
                if (!isLineless) { canvas.drawPath(lP, sp); canvas.drawPath(rP, sp) }
            }
            "bun", "man_bun" -> {
                val p = Path().apply {
                    moveTo(-27.8f, 5f); cubicTo(-31f, -14f, -22f, -40f, 0f, -42f); cubicTo(22f, -40f, 31f, -14f, 27.8f, 5f)
                    lineTo(24f, 0f); cubicTo(24f, -14f, 14f, -24f, 0f, -24f); cubicTo(-14f, -24f, -24f, -14f, -24f, 0f); close()
                }
                canvas.drawPath(p, fp)
                val by = -47f
                val br = if (hStyle == "man_bun") 11f else 13.5f
                canvas.drawCircle(0f, by, br, fp); fp.shader = null
                if (!isLineless) { canvas.drawPath(p, sp); canvas.drawCircle(0f, by, br, sp) }
                if (!isSil) {
                    canvas.drawArc(RectF(-18f, -36f, 18f, -12f), 208f, 124f, false, hiP)
                    canvas.drawArc(RectF(-br * 0.65f, by - br * 0.65f, br * 0.65f, by + br * 0.65f), 205f, 115f, false, hiThin)
                }
            }
            "flat_top" -> {
                val p = Path().apply {
                    moveTo(-27f, 2f); lineTo(-29f, -44f); lineTo(29f, -44f); lineTo(27f, 2f)
                    lineTo(23.5f, 0f); lineTo(22f, -22f); lineTo(-22f, -22f); lineTo(-23.5f, 0f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null; if (!isLineless) canvas.drawPath(p, sp)
            }
            else -> { // sleek graphic-novel swept hair (short_swept, side_part, slick_back, etc.)
                val p = Path().apply {
                    moveTo(-28.5f, 6f); cubicTo(-33f, -14f, -24f, -44f, 0f, -45f); cubicTo(24f, -44f, 33f, -14f, 28.5f, 6f)
                    lineTo(24f, 2f); cubicTo(24f, -14f, 16f, -22f, 4f, -24f)
                    quadTo(-2f, -17f, -9f, -15f); quadTo(-4f, -22f, -16f, -23f)
                    quadTo(-21f, -14f, -24f, 2f); close()
                }
                canvas.drawPath(p, fp); fp.shader = null
                if (!isLineless) canvas.drawPath(p, sp)
                canvas.drawPath(Path().apply { moveTo(-18f, -24f); quadTo(-2f, -40f, 16f, -34f); moveTo(-14f, -32f); quadTo(4f, -42f, 22f, -28f) }, dkP)
                if (!isSil) canvas.drawArc(RectF(-18f, -40f, 18f, -12f), 205f, 120f, false, hiP)
            }
        }
    }

    private fun drawMustache(canvas: Canvas, kind: String, isFront: Boolean, hairCol: Int, ink: Int) {
        val mx = if (isFront) 0f else 4f
        val my = 14.5f
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = hairCol }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND }
        val p = Path()
        when (kind) {
            "handlebar" -> {
                p.moveTo(mx, my - 2f); p.cubicTo(mx - 8f, my - 4f, mx - 18f, my + 4f, mx - 19f, my - 3f)
                p.cubicTo(mx - 15f, my + 6f, mx - 6f, my + 4f, mx, my + 2f)
                p.cubicTo(mx + 6f, my + 4f, mx + 15f, my + 6f, mx + 19f, my - 3f)
                p.cubicTo(mx + 18f, my + 4f, mx + 8f, my - 4f, mx, my - 2f); p.close()
            }
            "pencil_thin" -> {
                sp.color = hairCol; sp.strokeWidth = 2.0f
                canvas.drawPath(Path().apply { moveTo(mx - 11f, my + 1.5f); quadTo(mx, my - 2.5f, mx + 11f, my + 1.5f) }, sp)
                return
            }
            "walrus" -> {
                p.moveTo(mx - 14f, my + 7f); p.quadTo(mx, my - 6f, mx + 14f, my + 7f)
                p.quadTo(mx, my + 4f, mx - 14f, my + 7f); p.close()
            }
            else -> { // classic_chevron / horseshoe / imperial / pyramid
                p.moveTo(mx - 12f, my + 3f); p.quadTo(mx - 4f, my - 4f, mx, my - 2f)
                p.quadTo(mx + 4f, my - 4f, mx + 12f, my + 3f); p.quadTo(mx, my + 1f, mx - 12f, my + 3f); p.close()
            }
        }
        canvas.drawPath(p, fp); canvas.drawPath(p, sp)
    }

    private fun drawEyewear(canvas: Canvas, kind: String, isFront: Boolean, ink: Int) {
        val lx = if (isFront) -20f else -17f
        val rx = if (isFront) 4f else 7f
        val gs = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = if (kind == "round_wire" || kind == "monocle") Color.parseColor("#EAB308") else ink; strokeWidth = 2.1f }
        val gf = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when (kind) {
                "sunglasses", "aviator" -> Color.argb(225, 15, 23, 42)
                "vr_visor" -> Color.argb(235, 14, 165, 233)
                else -> Color.argb(58, 186, 230, 253)
            }
        }
        when (kind) {
            "round_wire" -> {
                canvas.drawCircle(lx + 8f, -3f, 7.5f, gf); canvas.drawCircle(lx + 8f, -3f, 7.5f, gs)
                canvas.drawCircle(rx + 8f, -3f, 7.5f, gf); canvas.drawCircle(rx + 8f, -3f, 7.5f, gs)
                canvas.drawLine(lx + 15.5f, -3f, rx + 0.5f, -3f, gs)
            }
            "monocle" -> {
                canvas.drawCircle(rx + 8f, -3f, 7.5f, gf); canvas.drawCircle(rx + 8f, -3f, 7.5f, gs)
                canvas.drawLine(rx + 15.5f, 0f, rx + 18f, 22f, Paint(gs).apply { strokeWidth = 1.2f })
            }
            "eyepatch" -> {
                gf.color = Color.parseColor("#0F172A")
                canvas.drawOval(RectF(lx + 1f, -9f, lx + 16f, 4f), gf)
                canvas.drawLine(-28f, -15f, 26f, 6f, Paint(gs).apply { strokeWidth = 2.0f })
            }
            "vr_visor" -> {
                canvas.drawRoundRect(RectF(lx - 2f, -11f, rx + 18f, 4f), 6f, 6f, gf)
                canvas.drawRoundRect(RectF(lx - 2f, -11f, rx + 18f, 4f), 6f, 6f, gs)
            }
            else -> { // square_thick / sunglasses / aviator / cat_eye
                canvas.drawRoundRect(RectF(lx, -9f, lx + 16f, 2.5f), 3.5f, 3.5f, gf); canvas.drawRoundRect(RectF(lx, -9f, lx + 16f, 2.5f), 3.5f, 3.5f, gs)
                canvas.drawRoundRect(RectF(rx, -9f, rx + 15.5f, 2.5f), 3.5f, 3.5f, gf); canvas.drawRoundRect(RectF(rx, -9f, rx + 15.5f, 2.5f), 3.5f, 3.5f, gs)
                canvas.drawLine(lx + 16f, -3.5f, rx, -3.5f, gs)
            }
        }
    }

    private fun drawHat(canvas: Canvas, hat: String, isFront: Boolean, isSide: Boolean, isBack: Boolean, primary: Int, secondary: Int, accent: Int, ink: Int) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 2.0f; strokeJoin = Paint.Join.ROUND }
        when (hat) {
            "cap", "police_cap" -> {
                fp.color = if (hat == "police_cap") Color.parseColor("#1E3A8A") else secondary
                canvas.drawArc(RectF(-30f, -52f, 30f, -12f), 180f, 180f, true, fp)
                canvas.drawArc(RectF(-30f, -52f, 30f, -12f), 180f, 180f, true, sp)
                fp.color = Color.parseColor("#0F172A")
                val bx = if (isSide) 36f else if (isFront) 28f else 33f
                canvas.drawOval(RectF(-26f, -30f, bx, -20f), fp); canvas.drawOval(RectF(-26f, -30f, bx, -20f), sp)
                if (hat == "police_cap" && !isBack) {
                    fp.color = Color.parseColor("#FACC15"); canvas.drawCircle(if (isFront) 0f else 6f, -38f, 4.5f, fp)
                }
            }
            "beanie" -> {
                fp.color = secondary
                canvas.drawArc(RectF(-30f, -54f, 30f, -10f), 180f, 180f, true, fp)
                canvas.drawRoundRect(RectF(-31f, -32f, 31f, -20f), 6f, 6f, fp)
                canvas.drawRoundRect(RectF(-31f, -32f, 31f, -20f), 6f, 6f, sp)
            }
            "fedora", "cowboy" -> {
                fp.color = if (hat == "cowboy") Color.parseColor("#78350F") else Color.parseColor("#1F2937")
                canvas.drawOval(RectF(-44f, -30f, 44f, -18f), fp); canvas.drawOval(RectF(-44f, -30f, 44f, -18f), sp)
                val crown = Path().apply { moveTo(-24f, -24f); lineTo(-20f, -48f); quadTo(0f, -42f, 20f, -48f); lineTo(24f, -24f); close() }
                canvas.drawPath(crown, fp); canvas.drawPath(crown, sp)
                fp.color = accent; canvas.drawRect(-23f, -29f, 23f, -24f, fp)
            }
            "turban" -> {
                fp.color = accent
                canvas.drawOval(RectF(-34f, -54f, 34f, -16f), fp); canvas.drawOval(RectF(-34f, -54f, 34f, -16f), sp)
                canvas.drawPath(Path().apply { moveTo(-30f, -30f); quadTo(0f, -46f, 30f, -30f); moveTo(-28f, -22f); quadTo(0f, -36f, 28f, -22f) }, sp)
            }
            "crown" -> {
                fp.color = Color.parseColor("#FACC15")
                val c = Path().apply { moveTo(-26f, -24f); lineTo(-28f, -48f); lineTo(-12f, -36f); lineTo(0f, -54f); lineTo(12f, -36f); lineTo(28f, -48f); lineTo(26f, -24f); close() }
                canvas.drawPath(c, fp); canvas.drawPath(c, sp)
            }
            "hard_hat", "helmet" -> {
                fp.color = if (hat == "hard_hat") Color.parseColor("#FACC15") else secondary
                canvas.drawArc(RectF(-31f, -52f, 31f, -8f), 180f, 180f, true, fp)
                canvas.drawArc(RectF(-31f, -52f, 31f, -8f), 180f, 180f, true, sp)
                canvas.drawRect(-35f, -28f, 35f, -22f, fp); canvas.drawRect(-35f, -28f, 35f, -22f, sp)
            }
            "chef_hat" -> {
                fp.color = Color.WHITE
                canvas.drawRect(-22f, -38f, 22f, -22f, fp); canvas.drawRect(-22f, -38f, 22f, -22f, sp)
                canvas.drawCircle(-14f, -44f, 14f, fp); canvas.drawCircle(0f, -50f, 16f, fp); canvas.drawCircle(14f, -44f, 14f, fp)
            }
            "grad_cap" -> {
                fp.color = Color.parseColor("#0F172A")
                val d = Path().apply { moveTo(0f, -52f); lineTo(38f, -38f); lineTo(0f, -26f); lineTo(-38f, -38f); close() }
                canvas.drawPath(d, fp); canvas.drawPath(d, sp)
                canvas.drawLine(34f, -38f, 34f, -18f, Paint(sp).apply { color = Color.parseColor("#FACC15"); strokeWidth = 2.4f })
            }
            "hijab" -> {
                fp.color = primary
                val hj = Path().apply {
                    moveTo(-34f, 34f); cubicTo(-40f, -12f, -28f, -46f, 0f, -46f)
                    cubicTo(28f, -46f, 40f, -12f, 34f, 34f); lineTo(24f, 34f)
                    cubicTo(28f, -6f, 20f, -28f, 0f, -28f); cubicTo(-20f, -28f, -28f, -6f, -24f, 34f); close()
                }
                canvas.drawPath(hj, fp); canvas.drawPath(hj, sp)
            }
            "witch_hat" -> {
                fp.color = Color.parseColor("#1E1B4B")
                canvas.drawOval(RectF(-40f, -30f, 40f, -20f), fp); canvas.drawOval(RectF(-40f, -30f, 40f, -20f), sp)
                val cone = Path().apply { moveTo(-22f, -24f); lineTo(4f, -72f); lineTo(22f, -24f); close() }
                canvas.drawPath(cone, fp); canvas.drawPath(cone, sp)
            }
            "beret" -> {
                fp.color = Color.parseColor("#991B1B")
                canvas.drawOval(RectF(-30f, -48f, 28f, -24f), fp); canvas.drawOval(RectF(-30f, -48f, 28f, -24f), sp)
            }
        }
    }

    private fun drawHandProp(
        canvas: Canvas,
        prop: String,
        ink: Int,
        skin: Int,
        localT: Float,
        view: String,
        motionId: String,
        elA: Float,
        isRightHand: Boolean,
        thumbDir: Float
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = ink; strokeWidth = 1.6f
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val motLow = motionId.lowercase()
        val isFront = view == "front"
        val isBack = view == "back"
        val sideSign = if (thumbDir >= 0f) 1f else -1f

        when (prop) {
            "smartphone", "phone" -> {
                val isPhoneCall = motLow.contains("phone_call") || motLow.contains("talking_phone") ||
                    (isFront && elA > 1.80f) || (!isFront && !isBack && elA < -1.80f)
                val isScrolling = motLow.contains("check_phone") || motLow.contains("scrolling_phone") || motLow.contains("scroll_phone")
                val showBackShell = isBack || (isPhoneCall && !isBack)
                val autoTilt = when {
                    isPhoneCall -> if (isFront) (if (isRightHand) -15f else 15f) else -17f
                    isScrolling -> if (isFront) (if (isRightHand) -6f else 6f) else 22f
                    else -> if (isFront) -4f else 6f
                }
                val shiftX = when {
                    isPhoneCall -> if (isFront) (if (isRightHand) -2.0f else 2.0f) else -1.5f
                    isScrolling -> if (isFront) 0f else 2.0f
                    else -> 0f
                }
                val shiftY = when {
                    isPhoneCall -> -6.5f
                    isScrolling -> -3.5f
                    else -> -3.0f
                }

                canvas.save()
                canvas.translate(shiftX, shiftY)
                canvas.rotate(autoTilt)

                // Soft screen illumination halo when OLED screen faces outward
                if (!showBackShell) {
                    fp.shader = RadialGradient(
                        0f, -2f, 22f,
                        Color.argb(68, 56, 189, 248), Color.TRANSPARENT, Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(0f, -2f, 22f, fp)
                    fp.shader = null
                }

                // Sleek rounded body frame (6.5" proportions relative to hand)
                val body = RectF(-7.2f, -13.8f, 7.2f, 13.8f)
                fp.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(body, 2.8f, 2.8f, fp)
                // Subtle metallic chamfer rim
                val rimP = Paint(sp).apply { color = Color.parseColor("#475569"); strokeWidth = 1.0f }
                canvas.drawRoundRect(RectF(-6.7f, -13.3f, 6.7f, 13.3f), 2.4f, 2.4f, rimP)

                if (showBackShell) {
                    // Matte rear titanium/slate shell with triple-lens camera island
                    fp.shader = LinearGradient(
                        -7f, -13f, 7f, 13f,
                        Color.parseColor("#334155"), Color.parseColor("#1E293B"), Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(RectF(-6.3f, -12.9f, 6.3f, 12.9f), 2.2f, 2.2f, fp)
                    fp.shader = null
                    // Camera island bump
                    val island = RectF(-5.1f, -11.5f, 1.3f, -4.6f)
                    fp.color = Color.parseColor("#0F172A")
                    canvas.drawRoundRect(island, 1.6f, 1.6f, fp)
                    canvas.drawRoundRect(island, 1.6f, 1.6f, Paint(sp).apply { strokeWidth = 0.7f; color = Color.parseColor("#64748B") })
                    // Three crisp lenses + tiny flash LED
                    listOf(-3.4f to -9.7f, -3.4f to -6.3f, -0.4f to -8.0f).forEach { (lx, ly) ->
                        fp.color = Color.parseColor("#020617"); canvas.drawCircle(lx, ly, 1.35f, fp)
                        fp.color = Color.parseColor("#38BDF8"); canvas.drawCircle(lx - 0.3f, ly - 0.3f, 0.42f, fp)
                    }
                    fp.color = Color.parseColor("#FEF3C7"); canvas.drawCircle(-0.3f, -10.3f, 0.55f, fp)
                    // Subtle center emblem ring
                    fp.color = Color.argb(90, 148, 163, 184); canvas.drawCircle(0f, 1.0f, 1.5f, fp)
                } else {
                    // Crisp glowing OLED front display with chat UI & sheen
                    val screen = RectF(-5.9f, -12.3f, 5.9f, 12.3f)
                    fp.shader = LinearGradient(
                        -6f, -12f, 6f, 12f,
                        Color.parseColor("#0C4A6E"), Color.parseColor("#38BDF8"), Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(screen, 1.9f, 1.9f, fp)
                    fp.shader = null
                    // Dynamic Island pill
                    fp.color = Color.parseColor("#020617")
                    canvas.drawRoundRect(RectF(-2.3f, -11.6f, 2.3f, -10.3f), 0.7f, 0.7f, fp)
                    // Tiny UI message bubbles
                    fp.color = Color.argb(210, 248, 250, 252)
                    canvas.drawRoundRect(RectF(-4.6f, -7.8f, 1.8f, -5.2f), 1.0f, 1.0f, fp)
                    fp.color = Color.argb(215, 224, 242, 254)
                    canvas.drawRoundRect(RectF(-1.4f, -3.7f, 4.7f, -1.0f), 1.0f, 1.0f, fp)
                    fp.color = Color.argb(185, 248, 250, 252)
                    canvas.drawRoundRect(RectF(-4.6f, 0.6f, 2.8f, 3.0f), 1.0f, 1.0f, fp)
                    // Subtle diagonal glass reflection
                    fp.color = Color.argb(46, 255, 255, 255)
                    canvas.drawPath(Path().apply {
                        moveTo(-5.6f, -6.5f); lineTo(5.6f, -11.8f); lineTo(5.6f, -9.2f); lineTo(-5.6f, -3.9f); close()
                    }, fp)
                    // Home indicator pill
                    fp.color = Color.argb(210, 255, 255, 255)
                    canvas.drawRoundRect(RectF(-2.5f, 10.6f, 2.5f, 11.3f), 0.5f, 0.5f, fp)
                }

                // Side volume / power button bumps + crisp outer ink contour
                fp.color = Color.parseColor("#475569")
                canvas.drawRect(7.0f, -6.0f, 7.9f, -2.0f, fp)
                canvas.drawRoundRect(body, 2.8f, 2.8f, sp)

                // Wrapped fingers + thumb pad over the outer/bottom edge so phone looks genuinely gripped
                if (!isBack) {
                    val fSide = sideSign
                    val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = skin }
                    val gripLine = Paint(sp).apply { strokeWidth = 1.15f }
                    listOf(2.8f, 6.2f, 9.4f).forEach { fy ->
                        val fr = RectF(fSide * 3.8f - 3.0f, fy - 1.55f, fSide * 3.8f + 3.0f, fy + 1.55f)
                        canvas.drawRoundRect(fr, 1.5f, 1.5f, gripPaint)
                        canvas.drawRoundRect(fr, 1.5f, 1.5f, gripLine)
                    }
                    // Opposing thumb wrapping slightly over bottom-inner rim
                    val th = RectF(-fSide * 5.2f - 2.4f, 6.6f - 2.0f, -fSide * 5.2f + 2.4f, 6.6f + 2.0f)
                    canvas.drawOval(th, gripPaint)
                    canvas.drawOval(th, gripLine)
                }
                canvas.restore()
            }
            "flashlight" -> {
                // Handle gripped right at palm (0,0), barrel points cleanly forward (+X)
                fp.shader = LinearGradient(
                    0f, -5f, 0f, 5f,
                    Color.parseColor("#475569"), Color.parseColor("#1E293B"), Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(RectF(-9f, -4.0f, 16f, 4.0f), 2.0f, 2.0f, fp); fp.shader = null
                canvas.drawRoundRect(RectF(-9f, -4.0f, 16f, 4.0f), 2.0f, 2.0f, sp)
                // Flared bezel head
                val head = Path().apply {
                    moveTo(14f, -4.2f); lineTo(22f, -6.5f); lineTo(22f, 6.5f); lineTo(14f, 4.2f); close()
                }
                fp.color = Color.parseColor("#334155"); canvas.drawPath(head, fp); canvas.drawPath(head, sp)
                // Power switch + lens glow
                fp.color = Color.parseColor("#EF4444"); canvas.drawRoundRect(RectF(2f, -5.0f, 6.5f, -3.5f), 0.7f, 0.7f, fp)
                fp.color = Color.parseColor("#FEF9C3"); canvas.drawOval(RectF(20.5f, -5.8f, 23.5f, 5.8f), fp)
                // Volumetric fading light cone
                fp.shader = LinearGradient(
                    22f, 0f, 122f, 0f,
                    Color.argb(115, 254, 240, 138), Color.argb(0, 254, 240, 138), Shader.TileMode.CLAMP
                )
                canvas.drawPath(Path().apply {
                    moveTo(22f, -5.5f); lineTo(122f, -40f); lineTo(122f, 40f); lineTo(22f, 5.5f); close()
                }, fp)
                fp.shader = null
            }
            "lantern" -> {
                val pulse = 0.88f + sin(localT * 4.5f) * 0.12f
                // Handle loop sits cleanly in palm (0,0), lantern hangs down with gravity
                canvas.drawArc(RectF(-5.5f, -3.5f, 5.5f, 8.5f), 180f, 180f, false, Paint(sp).apply { color = Color.parseColor("#92400E"); strokeWidth = 2.1f })
                // Warm radial aura
                fp.shader = RadialGradient(
                    0f, 19f, 34f * pulse,
                    Color.argb(105, 253, 224, 71), Color.TRANSPARENT, Shader.TileMode.CLAMP
                )
                canvas.drawCircle(0f, 19f, 34f * pulse, fp); fp.shader = null
                // Top cap & base
                fp.color = Color.parseColor("#78350F")
                canvas.drawRoundRect(RectF(-8.5f, 6.5f, 8.5f, 11f), 2.5f, 2.5f, fp); canvas.drawRoundRect(RectF(-8.5f, 6.5f, 8.5f, 11f), 2.5f, 2.5f, sp)
                // Glass body + pulsing flame
                fp.color = Color.argb(220, 254, 240, 138)
                canvas.drawRoundRect(RectF(-7.2f, 11f, 7.2f, 27f), 2.5f, 2.5f, fp)
                fp.color = Color.parseColor("#F97316")
                canvas.drawOval(RectF(-2.6f, 16f - pulse * 2f, 2.6f, 24f), fp)
                fp.color = Color.parseColor("#FEF9C3")
                canvas.drawOval(RectF(-1.4f, 18.5f - pulse * 1.2f, 1.4f, 23.5f), fp)
                // Cage ribs
                canvas.drawRoundRect(RectF(-7.2f, 11f, 7.2f, 27f), 2.5f, 2.5f, sp)
                canvas.drawLine(-2.5f, 11f, -2.5f, 27f, sp)
                canvas.drawLine(2.5f, 11f, 2.5f, 27f, sp)
                fp.color = Color.parseColor("#78350F")
                canvas.drawRoundRect(RectF(-9f, 26.5f, 9f, 31.5f), 2.2f, 2.2f, fp); canvas.drawRoundRect(RectF(-9f, 26.5f, 9f, 31.5f), 2.2f, 2.2f, sp)
            }
            "chai_cup" -> {
                // Cup centered inside palm grip with side handle & rising animated steam
                val handleSide = sideSign
                canvas.drawArc(
                    RectF(if (handleSide > 0) 4.5f else -11.5f, -5.0f, if (handleSide > 0) 11.5f else -4.5f, 5.5f),
                    if (handleSide > 0) -90f else 90f, 180f, false,
                    Paint(sp).apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 2.6f }
                )
                fp.color = Color.parseColor("#F8FAFC")
                val cup = Path().apply {
                    moveTo(-7.2f, -7.5f); lineTo(7.2f, -7.5f); lineTo(5.6f, 8.2f); quadTo(0f, 10f, -5.6f, 8.2f); close()
                }
                canvas.drawPath(cup, fp); canvas.drawPath(cup, sp)
                // Tea meniscus oval
                fp.color = Color.parseColor("#92400E")
                canvas.drawOval(RectF(-6.2f, -8.8f, 6.2f, -5.8f), fp)
                canvas.drawOval(RectF(-6.2f, -8.8f, 6.2f, -5.8f), Paint(sp).apply { strokeWidth = 1.1f })
                // Subtle animated rising steam
                val steamP = Paint(sp).apply { color = Color.argb(120, 255, 255, 255); strokeWidth = 1.3f }
                val sw = sin(localT * 3.8f) * 2.2f
                canvas.drawPath(Path().apply { moveTo(-2.5f, -10.5f); quadTo(-4.5f + sw, -16f, -1.5f, -21f) }, steamP)
                canvas.drawPath(Path().apply { moveTo(2.4f, -10.5f); quadTo(4.4f - sw, -17f, 1.8f, -22.5f) }, steamP)
            }
            "letter" -> {
                val env = RectF(-12.5f, -9.5f, 12.5f, 7.5f)
                fp.color = Color.parseColor("#FEF3C7")
                canvas.drawRoundRect(env, 1.8f, 1.8f, fp); canvas.drawRoundRect(env, 1.8f, 1.8f, sp)
                canvas.drawLine(-12.5f, -9.5f, 0f, 0.5f, sp); canvas.drawLine(12.5f, -9.5f, 0f, 0.5f, sp)
                // Crimson wax seal
                fp.color = Color.parseColor("#DC2626"); canvas.drawCircle(0f, 0.5f, 2.4f, fp)
                canvas.drawCircle(0f, 0.5f, 2.4f, Paint(sp).apply { strokeWidth = 0.9f })
            }
            "diary", "book" -> {
                val bk = RectF(-10.5f, -14.5f, 10.5f, 13.5f)
                fp.color = if (prop == "book") Color.parseColor("#1E3A8A") else Color.parseColor("#7F1D1D")
                canvas.drawRoundRect(bk, 2.2f, 2.2f, fp)
                // Spine & cream page strip
                fp.color = if (prop == "book") Color.parseColor("#172554") else Color.parseColor("#450A0A")
                canvas.drawRoundRect(RectF(-10.5f, -14.5f, -6.5f, 13.5f), 2.0f, 2.0f, fp)
                fp.color = Color.parseColor("#FEF3C7")
                canvas.drawRect(8.0f, -12.5f, 10.2f, 11.5f, fp)
                // Gold emblem bar
                fp.color = Color.parseColor("#F59E0B")
                canvas.drawRoundRect(RectF(-3.2f, -7.5f, 5.2f, -4.5f), 0.8f, 0.8f, fp)
                canvas.drawRoundRect(bk, 2.2f, 2.2f, sp)
            }
            "briefcase" -> {
                // Arch grip handle sits cleanly inside palm (0,0), case hangs straight down
                canvas.drawArc(RectF(-6.5f, -2.5f, 6.5f, 9.5f), 180f, 180f, false, Paint(sp).apply { color = Color.parseColor("#271104"); strokeWidth = 3.0f })
                val box = RectF(-18.5f, 6.5f, 18.5f, 30.5f)
                fp.color = Color.parseColor("#5C2D0C")
                canvas.drawRoundRect(box, 3.8f, 3.8f, fp); canvas.drawRoundRect(box, 3.8f, 3.8f, sp)
                canvas.drawLine(-18.2f, 14.5f, 18.2f, 14.5f, Paint(sp).apply { strokeWidth = 1.4f })
                // Brass clasps
                fp.color = Color.parseColor("#FACC15")
                canvas.drawRoundRect(RectF(-9.5f, 13f, -5.5f, 16.5f), 0.8f, 0.8f, fp)
                canvas.drawRoundRect(RectF(5.5f, 13f, 9.5f, 16.5f), 0.8f, 0.8f, fp)
            }
            "umbrella" -> {
                // Straight handle gripped at palm (0, 2), dome opens cleanly overhead
                val shaftP = Paint(sp).apply { color = Color.parseColor("#1E293B"); strokeWidth = 3.0f }
                canvas.drawLine(0f, 10f, 0f, -126f, shaftP)
                canvas.drawArc(RectF(-5.5f, 6f, 5.5f, 16f), 0f, 180f, false, Paint(sp).apply { color = Color.parseColor("#78350F"); strokeWidth = 3.4f })
                val dome = RectF(-74f, -156f, 74f, -98f)
                fp.color = Color.parseColor("#334155")
                canvas.drawArc(dome, 180f, 180f, true, fp)
                // Subtle ribs & tip
                val ribP = Paint(sp).apply { color = Color.argb(120, 148, 163, 184); strokeWidth = 1.2f }
                canvas.drawLine(0f, -156f, -34f, -127f, ribP)
                canvas.drawLine(0f, -156f, 34f, -127f, ribP)
                canvas.drawLine(0f, -156f, 0f, -163f, shaftP)
                canvas.drawArc(dome, 180f, 180f, true, Paint(sp).apply { strokeWidth = 2.1f })
            }
            else -> PropsAndFxRenderer.drawHandAttachment(canvas, prop, localT)
        }
    }
}
