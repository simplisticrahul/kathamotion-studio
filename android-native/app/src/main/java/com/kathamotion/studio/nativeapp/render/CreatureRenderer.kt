package com.kathamotion.studio.nativeapp.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class CreaturePreset(
    val id: String,
    val name: String,
    val icon: String,
    val category: String, // Mammals | Birds & Snake | Horror & Myth | Sci-Fi & Fantasy
    val family: String,   // quadruped | bird | snake | special
    val primary: String,
    val secondary: String,
    val accent: String,
    val irisColor: String,
    val defaultTrait: String,
    val scale: Double,
    val desc: String
)

object CreatureCatalog {
    val CATEGORIES = listOf("Mammals", "Birds & Snake", "Horror & Myth", "Sci-Fi & Fantasy")

    val TRAIT_OPTIONS = listOf("auto", "none", "collar", "spots", "stripes", "mane", "horns", "halo", "wings", "fire_aura")

    val ALL: List<CreaturePreset> = listOf(
        // 1. Mammals / Quadrupeds (12)
        CreaturePreset("dog", "Dog", "🐕", "Mammals", "quadruped", "#C68B59", "#F3DEC3", "#DC2626", "#2B1B12", "collar", 0.72, "Friendly loyal pup with wagging tail"),
        CreaturePreset("cat", "Cat", "🐈", "Mammals", "quadruped", "#94A3B8", "#F1F5F9", "#F472B6", "#16A34A", "none", 0.62, "Sleek curious cat with slit eyes"),
        CreaturePreset("lion", "Lion", "🦁", "Mammals", "quadruped", "#D99A4E", "#FDE68A", "#92400E", "#D97706", "mane", 0.92, "Majestic lion with layered mane"),
        CreaturePreset("tiger", "Tiger", "🐅", "Mammals", "quadruped", "#EA7C24", "#FFF1DB", "#111827", "#F59E0B", "stripes", 0.94, "Striped Bengal tiger"),
        CreaturePreset("elephant", "Elephant", "🐘", "Mammals", "quadruped", "#6B7280", "#9CA3AF", "#F8FAFC", "#1F2937", "none", 1.24, "Giant elephant with animated trunk"),
        CreaturePreset("monkey", "Monkey", "🐒", "Mammals", "quadruped", "#8B5A2B", "#E6BE98", "#5C3A1E", "#1F140E", "none", 0.74, "Playful monkey with curled tail"),
        CreaturePreset("cow", "Cow", "🐄", "Mammals", "quadruped", "#F8FAFC", "#1E293B", "#F59E0B", "#2B1B12", "spots", 1.02, "Gentle village cow with bell collar"),
        CreaturePreset("horse", "Horse", "🐎", "Mammals", "quadruped", "#7C4A2D", "#3B2314", "#1F140E", "#231815", "mane", 1.12, "Tall graceful horse with flowing mane"),
        CreaturePreset("rabbit", "Rabbit", "🐇", "Mammals", "quadruped", "#E5E7EB", "#FFFFFF", "#F9A8D4", "#374151", "none", 0.58, "Cute hopping rabbit with long ears"),
        CreaturePreset("fox", "Fox", "🦊", "Mammals", "quadruped", "#D9622B", "#FFF7ED", "#1E293B", "#D97706", "none", 0.68, "Clever fox with fluffy white-tipped tail"),
        CreaturePreset("deer", "Deer", "🦌", "Mammals", "quadruped", "#B07D4F", "#F5E1C8", "#5C3D22", "#1C1917", "horns", 0.96, "Spotted forest deer with antlers"),
        CreaturePreset("bear", "Bear", "🐻", "Mammals", "quadruped", "#5C3A21", "#8C6239", "#2D1A0E", "#111827", "none", 1.12, "Powerful rounded forest bear"),

        // 2. Birds & Snake (6)
        CreaturePreset("crow", "Crow", "🐦‍⬛", "Birds & Snake", "bird", "#1F2937", "#334155", "#0F172A", "#FACC15", "wings", 0.60, "Smart glossy black crow"),
        CreaturePreset("parrot", "Parrot", "🦜", "Birds & Snake", "bird", "#16A34A", "#EF4444", "#FACC15", "#0F172A", "wings", 0.60, "Vibrant talking parrot"),
        CreaturePreset("eagle", "Eagle", "🦅", "Birds & Snake", "bird", "#5C3A21", "#F8FAFC", "#F59E0B", "#FDE047", "wings", 0.80, "Majestic soaring eagle"),
        CreaturePreset("owl", "Owl", "🦉", "Birds & Snake", "bird", "#785842", "#D6C2A8", "#F59E0B", "#FBBF24", "wings", 0.66, "Wise nocturnal owl with huge eyes"),
        CreaturePreset("peacock", "Peacock", "🦚", "Birds & Snake", "bird", "#0369A1", "#059669", "#FACC15", "#0F172A", "wings", 0.86, "Royal peacock with eye-spotted train"),
        CreaturePreset("snake", "Cobra / Snake", "🐍", "Birds & Snake", "snake", "#2F6F4E", "#D4B46A", "#EF4444", "#FACC15", "none", 0.82, "Coiling cobra with flared hood"),

        // 3. Horror & Mythology (6)
        CreaturePreset("ghost", "Ghost", "👻", "Horror & Myth", "special", "#CFE8FF", "#FFFFFF", "#7DD3FC", "#0F172A", "none", 0.96, "Floating translucent ectoplasmic spirit"),
        CreaturePreset("skeleton", "Skeleton", "💀", "Horror & Myth", "special", "#E5E7EB", "#CBD5E1", "#94A3B8", "#0F172A", "none", 0.98, "Articulated bony skeleton"),
        CreaturePreset("demon", "Rakshasa / Demon", "👹", "Horror & Myth", "special", "#991B1B", "#2D1215", "#F59E0B", "#FDE047", "horns", 1.12, "Horned mythic demon with fire aura"),
        CreaturePreset("angel", "Angel", "😇", "Horror & Myth", "special", "#F8FAFC", "#E2E8F0", "#FACC15", "#38BDF8", "halo", 1.00, "Winged celestial angel with halo"),
        CreaturePreset("zombie", "Zombie", "🧟", "Horror & Myth", "special", "#6E8B63", "#3B4A3A", "#7F1D1D", "#D9F99D", "none", 0.98, "Hunched stitched undead walker"),
        CreaturePreset("deity", "Divine Aura", "🕉", "Horror & Myth", "special", "#FDE047", "#EA580C", "#F59E0B", "#38BDF8", "halo", 1.06, "Radiant deity form with mandala halo"),

        // 4. Sci-Fi & Fantasy (5)
        CreaturePreset("robot", "Robot / Mecha", "🤖", "Sci-Fi & Fantasy", "special", "#64748B", "#1E293B", "#38BDF8", "#38BDF8", "none", 1.02, "Articulated mecha with LED visor"),
        CreaturePreset("alien", "Alien", "👽", "Sci-Fi & Fantasy", "special", "#6EE7B7", "#065F46", "#38BDF8", "#020617", "none", 0.94, "Sleek extraterrestrial visitor"),
        CreaturePreset("monster", "Monster", "👾", "Sci-Fi & Fantasy", "special", "#581C87", "#3B0764", "#EAB308", "#FDE047", "horns", 1.14, "Hunched horned fantasy beast"),
        CreaturePreset("dragon", "Dragon", "🐉", "Sci-Fi & Fantasy", "special", "#B91C1C", "#F59E0B", "#FDE047", "#FEF08A", "wings", 1.18, "Winged fire-breathing dragon"),
        CreaturePreset("fairy", "Fairy", "🧚", "Sci-Fi & Fantasy", "special", "#F472B6", "#DDD6FE", "#38BDF8", "#0284C7", "wings", 0.80, "Glowing sprite with butterfly wings")
    )

    private val byId = ALL.associateBy { it.id }

    fun find(id: String): CreaturePreset? = byId[id.lowercase()]

    fun isCreature(species: String): Boolean = species.isNotBlank() && species.lowercase() != "human" && byId.containsKey(species.lowercase())
}

object CreatureRenderer {

    private fun shade(c: Int, amt: Int): Int = CharacterLimbs.shadeColor(c, amt)
    private fun alphaC(c: Int, a: Float): Int = CharacterLimbs.alphaColor(c, a)

    private data class CreatureMotionState(
        val gait: String,
        val phase: Float,
        val animPhase: Float,
        val jawOpen: Float,
        val isBlink: Boolean,
        val isAngry: Boolean,
        val isSad: Boolean,
        val isFear: Boolean,
        val isHappy: Boolean,
        val liftY: Float,
        val bobY: Float
    )

    fun drawCreature(
        canvas: Canvas,
        proj: JSONObject,
        shot: JSONObject,
        inst: JSONObject,
        rig: JSONObject,
        mot: JSONObject,
        expr: JSONObject,
        speciesRaw: String,
        view: String,
        cx: Float,
        cy: Float,
        baseScaleRaw: Float,
        facing: Float,
        entAlpha: Float,
        rimColor: Int,
        rimSide: String,
        windAmt: Float,
        isSelected: Boolean,
        isWalking: Boolean,
        walkPhase: Float,
        localT: Float,
        talking: Boolean,
        lipSyncLevel: Float?,
        curVfx: String,
        beatColorTint: String,
        renderStyle: String
    ) {
        val preset = CreatureCatalog.find(speciesRaw) ?: return
        val isFront = view == "front"
        val isBack = view == "back"
        val isSide = view == "side"
        val isSil = renderStyle == "silhouette"
        val isNoir = renderStyle == "noir_ink"
        val isLineless = renderStyle == "lineless_painterly"

        val cSize = rig.optDouble("creature_size", 1.0).toFloat().coerceIn(0.45f, 1.9f)
        val baseScale = baseScaleRaw * cSize

        val primaryRaw = ProjectEngine.parseColorSafe(rig.optString("primary").ifBlank { preset.primary }, Color.parseColor(preset.primary))
        val secondaryRaw = ProjectEngine.parseColorSafe(rig.optString("secondary").ifBlank { preset.secondary }, Color.parseColor(preset.secondary))
        val accentRaw = ProjectEngine.parseColorSafe(rig.optString("accent").ifBlank { preset.accent }, Color.parseColor(preset.accent))
        val irisCol = ProjectEngine.parseColorSafe(rig.optString("irisColor").ifBlank { preset.irisColor }, Color.parseColor(preset.irisColor))

        val primary = if (isSil) Color.parseColor("#0A0E17") else if (isNoir) Color.parseColor("#B8C0CC") else primaryRaw
        val secondary = if (isSil) Color.parseColor("#060910") else if (isNoir) Color.parseColor("#525B6B") else secondaryRaw
        val accent = if (isSil) Color.parseColor("#111827") else accentRaw
        val ink = if (isLineless) Color.TRANSPARENT else Color.parseColor("#0C0E14")
        val rimCol: Int? = if (rimSide == "none" || isSil) null else rimColor

        val traitRaw = rig.optString("species_trait").ifBlank { "auto" }
        val trait = if (traitRaw == "auto") preset.defaultTrait else traitRaw

        // Classify animation cleanly from existing 206 animation IDs & parameters
        val motId = inst.optString("motion", "idle").lowercase()
        val posture = inst.optString("posture").ifBlank { mot.optString("posture", "stand") }.lowercase()
        val spPose = inst.optString("special_pose").ifBlank { mot.optString("special_pose") }.lowercase()
        val freq = mot.optDouble("freq", 2.4).toFloat().coerceIn(0.6f, 12.0f)
        val animPhase = localT * freq

        val isSleeping = spPose in setOf("sleeping_bed", "lying_floor", "curled_fetal") || motId.contains("sleep") || motId.contains("faint")
        val isFlying = motId.contains("fly") || preset.id in setOf("ghost", "angel", "fairy") || (preset.family == "bird" && isWalking)
        val isRunning = motId.contains("run") || motId.contains("jog") || motId.contains("chase")
        val isAttacking = motId.contains("attack") || motId.contains("punch") || motId.contains("kick") || motId.contains("knife") || motId.contains("push")
        val isSitting = !isSleeping && (posture == "sit" || posture == "kneel" || motId.contains("sit") || motId.contains("crouch") || motId.contains("kneel"))
        val isAngry = expr.optDouble("browTilt", 0.0) > 0.35 || motId.contains("angry") || motId.contains("shout") || motId.contains("argu")
        val isFear = motId.contains("fear") || motId.contains("shock") || expr.optDouble("eyeOpen", 1.0) > 1.25
        val isSad = motId.contains("cry") || motId.contains("sad") || motId.contains("disappoint") || motId.contains("bored") || expr.optDouble("mouthCurve", 0.0) < -0.3
        val isHappy = motId.contains("happy") || motId.contains("laugh") || motId.contains("dance") || motId.contains("cheer") || motId.contains("wave") || expr.optDouble("mouthCurve", 0.0) > 0.35

        val gait = when {
            isSleeping -> "sleep"
            isFlying && !isSitting -> "fly"
            isAttacking -> "attack"
            isSitting -> "sit"
            isRunning -> "run"
            isWalking && preset.id == "rabbit" -> "hop"
            isWalking && preset.family == "snake" -> "slither"
            isWalking -> "walk"
            isHappy -> "happy"
            isAngry -> "angry"
            isFear -> "fear"
            else -> "idle"
        }

        val ttsTxt = shot.optString("tts_text").ifBlank { shot.optString("caption") }
        val durSafe = max(0.5f, shot.optDouble("duration", 3.0).toFloat())
        val viseme = AnimationEnhancers.computeViseme(ttsTxt, (localT / durSafe).coerceIn(0f, 1f), localT, talking, lipSyncLevel)
        val talkOpen = if (talking) viseme.openScale else 0f
        val roarOpen = if (gait == "attack" || isAngry) 0.55f + 0.25f * abs(sin(localT * 8f)) else 0f
        val jawOpen = max(max(talkOpen, roarOpen), expr.optDouble("mouthOpen", 0.0).toFloat().coerceIn(0f, 1f))
        val isBlink = isSleeping || (localT % 3.8f > 3.68f && !isFear)

        val liftY = when {
            preset.id == "ghost" -> -22f + sin(localT * 2.2f) * 11f
            preset.id == "fairy" -> -58f + sin(localT * 3.8f) * 12f
            preset.id == "angel" && (gait == "fly" || motId.contains("fly")) -> -78f + sin(localT * 2.8f) * 10f
            preset.id == "deity" -> -16f + sin(localT * 1.9f) * 6f
            preset.family == "bird" && gait == "fly" -> -86f + sin(localT * 4.5f) * 14f
            preset.id == "dragon" && gait == "fly" -> -72f + sin(localT * 3.0f) * 12f
            gait == "hop" -> -abs(sin(walkPhase)) * 34f
            gait == "run" -> -abs(sin(walkPhase * 1.4f)) * 12f
            else -> 0f
        }
        val bobY = when (gait) {
            "walk" -> -abs(sin(walkPhase)) * 5.5f
            "happy" -> -abs(sin(localT * 7.5f)) * 9f
            "sleep" -> sin(localT * 1.8f) * 1.8f
            "idle" -> sin(animPhase) * 2.4f
            else -> 0f
        }

        val st = CreatureMotionState(
            gait = gait,
            phase = if (isRunning) walkPhase * 1.6f else walkPhase,
            animPhase = animPhase,
            jawOpen = jawOpen,
            isBlink = isBlink,
            isAngry = isAngry,
            isSad = isSad,
            isFear = isFear,
            isHappy = isHappy,
            liftY = liftY,
            bobY = bobY
        )

        // Dynamic grounded shadow (shrinks when airborne!)
        val liftFactor = (abs(liftY) / 110f).coerceIn(0f, 0.65f)
        val shRx = (when (preset.family) { "quadruped" -> 66f; "bird" -> 34f; "snake" -> 50f; else -> 44f }) * baseScale * (1f - liftFactor * 0.55f)
        val shDirX = when (rimSide) { "left" -> 9f; "right" -> -9f; else -> 0f } * baseScale
        val shP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(((96 * (1f - liftFactor * 0.6f)) * entAlpha).toInt(), 0, 0, 0) }
        canvas.drawOval(RectF(cx + shDirX - shRx, cy - 8f * baseScale, cx + shDirX + shRx, cy + 12f * baseScale), shP)

        val alphaMul = if (preset.id == "ghost" && !isSil) entAlpha * 0.78f else entAlpha
        val layerAlpha = if (alphaMul < 0.99f) canvas.saveLayerAlpha(null, (alphaMul * 255).toInt()) else canvas.save()
        val cSq = AnimationEnhancers.computeSquashStretch(
            motId = motId,
            walkPhase = walkPhase,
            localT = localT,
            isWalking = isWalking,
            isHorizontalPose = isSleeping,
            manualSquash = inst.optJSONObject("pose_override")?.optDouble("squash", 0.0)?.toFloat() ?: 0f
        )
        canvas.translate(cx, cy + (liftY + bobY) * baseScale)
        canvas.scale(facing * baseScale * cSq.scaleX, baseScale * cSq.scaleY)

        when (preset.family) {
            "quadruped" -> drawQuadruped(canvas, preset.id, view, isFront, isBack, isSide, primary, secondary, accent, irisCol, ink, rimCol, isSil, isLineless, trait, windAmt, localT, st)
            "bird" -> drawBird(canvas, preset.id, view, isFront, isBack, isSide, primary, secondary, accent, irisCol, ink, rimCol, isSil, isLineless, localT, st)
            "snake" -> drawSnake(canvas, isFront, isBack, isSide, primary, secondary, accent, irisCol, ink, rimCol, isSil, isLineless, localT, st)
            else -> drawSpecialCreature(canvas, preset.id, isFront, isBack, isSide, primary, secondary, accent, irisCol, ink, rimCol, isSil, isLineless, trait, windAmt, localT, st)
        }

        // Pulsing beat color aura
        if (beatColorTint.isNotBlank() && !isSil) {
            val tintCol = ProjectEngine.parseColorSafe(beatColorTint, Color.parseColor("#EF4444"))
            val pulse = 0.22f + 0.14f * abs(sin(localT * 7.5f))
            val aura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(0f, -100f, 115f, intArrayOf(alphaC(tintCol, pulse), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            }
            canvas.drawCircle(0f, -100f, 115f, aura)
        }

        // Selection gizmo
        if (isSelected) {
            val boxW = if (preset.family == "quadruped" && !isFront && !isBack) 86f else 62f
            val boxTop = when (preset.family) { "quadruped" -> -152f; "bird" -> -148f; "snake" -> -140f; else -> -260f }
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = Color.parseColor("#F59E0B"); strokeWidth = 2.6f
                pathEffect = DashPathEffect(floatArrayOf(8f, 5f), 0f)
            }
            canvas.drawRect(-boxW, boxTop, boxW, 12f, gp)
        }

        canvas.restoreToCount(layerAlpha)

        // VFX symbol floating above creature
        if (curVfx.isNotBlank()) {
            val sym = when (curVfx) {
                "shock" -> "⚡"; "excl" -> "!"; "quest" -> "?"; "anger" -> "💢"
                "sparkle" -> "✨"; "hearts" -> "❤"; "lightbulb" -> "💡"; "sweat_drop" -> "💧"; "zzz" -> "Zz"; else -> ""
            }
            if (sym.isNotEmpty()) {
                val topOff = if (preset.family == "special") 265f else 170f
                val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 26f * baseScale; textAlign = Paint.Align.CENTER; color = Color.parseColor("#FACC15"); isFakeBoldText = true
                }
                canvas.drawText(sym, cx + 22f * baseScale, cy + (liftY - topOff) * baseScale + sin(localT * 6f) * 5f * baseScale, vp)
            }
        }
    }

    // =========================================================================
    // 1. QUADRUPEDS & MAMMALS (12 species × 4 views!)
    // =========================================================================
    private fun drawQuadruped(
        canvas: Canvas, spId: String, @Suppress("UNUSED_PARAMETER") view: String,
        isFront: Boolean, isBack: Boolean, isSide: Boolean,
        primary: Int, secondary: Int, accent: Int, irisCol: Int, ink: Int, rimCol: Int?,
        isSil: Boolean, isLineless: Boolean, trait: String, windAmt: Float, localT: Float, st: CreatureMotionState
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = if (isLineless) 0f else 2.4f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }

        // Species proportion tuning
        val bodyW = when (spId) { "elephant" -> 62f; "bear" -> 56f; "cow" -> 56f; "horse" -> 54f; "lion", "tiger" -> 52f; "rabbit" -> 34f; "cat", "fox" -> 38f; else -> 44f }
        val bodyH = when (spId) { "elephant" -> 42f; "bear" -> 40f; "cow" -> 34f; "rabbit" -> 28f; "horse", "deer" -> 27f; else -> 26f }
        val legLen = when (spId) { "horse" -> 76f; "deer" -> 72f; "elephant" -> 60f; "rabbit" -> 28f; "cat", "fox" -> 38f; "bear" -> 44f; else -> 48f }
        val legW = when (spId) { "elephant" -> 16f; "bear" -> 13f; "cow" -> 10f; "lion", "tiger" -> 11f; "deer", "horse" -> 6.8f; "rabbit" -> 8.5f; else -> 8.5f }
        val crouchDrop = when (st.gait) { "sleep" -> legLen * 0.78f; "sit" -> legLen * 0.40f; else -> 0f }
        val bodyCY = -(legLen + bodyH * 0.72f) + crouchDrop

        val stride = when (st.gait) {
            "walk" -> sin(st.phase) * 0.46f
            "run" -> sin(st.phase) * 0.85f
            "hop" -> sin(st.phase) * 0.55f
            "attack" -> 0.42f
            else -> 0f
        }

        fun drawQuadLeg(ox: Float, oy: Float, angRad: Float, isBackLeg: Boolean, isDark: Boolean) {
            val baseCol = if (isDark) shade(primary, -28) else primary
            val pawCol = when {
                spId == "fox" -> Color.parseColor("#1E293B")
                spId == "horse" || spId == "deer" || spId == "cow" -> Color.parseColor("#1F1916")
                else -> shade(baseCol, -12)
            }
            val lLen = if (st.gait == "sleep") legLen * 0.30f else if (st.gait == "sit" && isBackLeg) legLen * 0.55f else legLen
            canvas.save()
            canvas.translate(ox, oy)
            if (st.gait == "sleep") canvas.rotate(if (isBackLeg) 78f else -78f)
            else if (st.gait == "sit" && isBackLeg) canvas.rotate(-52f)
            else canvas.rotate((angRad * 180f / PI).toFloat())
            fp.shader = LinearGradient(-legW, 0f, legW, 0f, shade(baseCol, 14), shade(baseCol, -24), Shader.TileMode.CLAMP)
            val lp = Path().apply {
                moveTo(-legW * 1.15f, -6f)
                quadTo(legW * 1.25f, -6f, legW * 1.1f, 8f)
                lineTo(legW * 0.78f, lLen - 8f)
                quadTo(legW * 0.85f, lLen + 2f, -legW * 0.78f, lLen + 2f)
                quadTo(-legW * 0.9f, lLen - 8f, -legW * 1.1f, 8f)
                close()
            }
            canvas.drawPath(lp, fp); fp.shader = null
            if (!isLineless) canvas.drawPath(lp, sp)
            // Hoof / paw / toenails
            fp.color = pawCol
            if (spId == "elephant") {
                canvas.drawRoundRect(RectF(-legW * 0.95f, lLen - 6f, legW * 0.95f, lLen + 4f), 4f, 4f, fp)
                fp.color = Color.parseColor("#F1F5F9")
                for (ti in -1..1) canvas.drawOval(RectF(ti * 6f - 2.5f, lLen - 2f, ti * 6f + 2.5f, lLen + 3.5f), fp)
            } else {
                canvas.drawOval(RectF(-legW * 0.95f, lLen - 6f, legW * 1.18f, lLen + 5f), fp)
                if (!isLineless) canvas.drawOval(RectF(-legW * 0.95f, lLen - 6f, legW * 1.18f, lLen + 5f), sp)
            }
            canvas.restore()
        }

        fun drawTail(tx: Float, ty: Float) {
            val wagFreq = if (st.gait == "happy" || spId == "dog") 8.5f else 2.8f
            val wag = sin(localT * wagFreq) * (if (st.gait == "happy") 22f else 11f) + windAmt * 4f
            canvas.save(); canvas.translate(tx, ty); canvas.rotate(wag)
            val tp = Path()
            when (spId) {
                "rabbit", "deer" -> {
                    fp.color = if (spId == "rabbit") secondary else primary
                    canvas.drawCircle(0f, -2f, if (spId == "rabbit") 11f else 8f, fp)
                    if (!isLineless) canvas.drawCircle(0f, -2f, if (spId == "rabbit") 11f else 8f, sp)
                }
                "fox" -> {
                    tp.moveTo(0f, 0f); tp.cubicTo(-28f, -18f, -48f, -4f, -40f, 18f); tp.cubicTo(-24f, 26f, -6f, 14f, 0f, 0f); tp.close()
                    fp.color = primary; canvas.drawPath(tp, fp)
                    canvas.save(); canvas.clipPath(tp); fp.color = Color.WHITE; canvas.drawCircle(-42f, 12f, 16f, fp); canvas.restore()
                    if (!isLineless) canvas.drawPath(tp, sp)
                }
                "horse" -> {
                    tp.moveTo(0f, 0f); tp.cubicTo(-18f, 6f, -24f, 34f, -14f, 60f); tp.cubicTo(-6f, 44f, -4f, 18f, 2f, 6f); tp.close()
                    fp.color = secondary; canvas.drawPath(tp, fp); if (!isLineless) canvas.drawPath(tp, sp)
                }
                "lion", "cow", "elephant" -> {
                    val tLen = if (spId == "elephant") 28f else 42f
                    val ln = Paint(sp).apply { strokeWidth = if (spId == "elephant") 3.6f else 4.2f; color = primary }
                    canvas.drawPath(Path().apply { moveTo(0f, 0f); quadTo(-18f, tLen * 0.45f, -12f, tLen) }, ln)
                    fp.color = if (spId == "cow") secondary else accent
                    canvas.drawOval(RectF(-19f, tLen - 5f, -5f, tLen + 11f), fp)
                    if (!isLineless) canvas.drawOval(RectF(-19f, tLen - 5f, -5f, tLen + 11f), sp)
                }
                "monkey" -> {
                    val ln = Paint(sp).apply { strokeWidth = 5.5f; color = primary }
                    canvas.drawPath(Path().apply { moveTo(0f, 0f); cubicTo(-26f, -18f, -38f, -48f, -16f, -56f); quadTo(-6f, -58f, -10f, -46f) }, ln)
                }
                else -> { // dog, cat, tiger, bear
                    val lenT = if (spId == "bear") 10f else if (spId == "cat" || spId == "tiger") 46f else 28f
                    val ln = Paint(sp).apply { strokeWidth = if (spId == "tiger") 7.2f else 6.0f; color = primary }
                    val upY = if (spId == "cat") -lenT else -lenT * 0.65f
                    canvas.drawPath(Path().apply { moveTo(0f, 0f); quadTo(-lenT * 0.55f, upY * 0.25f, -lenT * 0.65f, upY) }, ln)
                }
            }
            canvas.restore()
        }

        if (isFront || isBack) {
            // Symmetrical Front or Back quadruped view
            val fBodyW = bodyH * 1.18f
            val fBodyH = bodyH * 1.08f
            if (isBack) drawTail(0f, bodyCY + 2f)
            drawQuadLeg(-fBodyW * 0.48f, bodyCY + fBodyH * 0.45f, stride * 0.3f, isBackLeg = isBack, isDark = false)
            drawQuadLeg(fBodyW * 0.48f, bodyCY + fBodyH * 0.45f, -stride * 0.3f, isBackLeg = isBack, isDark = false)
            // Torso oval
            fp.shader = LinearGradient(0f, bodyCY - fBodyH, 0f, bodyCY + fBodyH, shade(primary, 18), shade(primary, -22), Shader.TileMode.CLAMP)
            canvas.drawOval(RectF(-fBodyW, bodyCY - fBodyH, fBodyW, bodyCY + fBodyH), fp); fp.shader = null
            if (!isSil && isFront) {
                fp.color = alphaC(secondary, 0.72f)
                canvas.drawOval(RectF(-fBodyW * 0.58f, bodyCY - fBodyH * 0.2f, fBodyW * 0.58f, bodyCY + fBodyH * 0.88f), fp)
            }
            if (!isSil) drawQuadMarkings(canvas, spId, trait, 0f, bodyCY, fBodyW, fBodyH, secondary, accent)
            if (!isLineless) canvas.drawOval(RectF(-fBodyW, bodyCY - fBodyH, fBodyW, bodyCY + fBodyH), sp)
            val neckY = if (spId == "horse" || spId == "deer") bodyCY - fBodyH - 22f else bodyCY - fBodyH * 0.62f
            drawQuadHead(canvas, spId, true, isBack, 0f, neckY, primary, secondary, accent, irisCol, ink, rimCol, isSil, isLineless, trait, localT, st)
            return
        }

        // Side / 3/4 horizontal quadruped body
        drawTail(-bodyW * 0.90f, bodyCY - bodyH * 0.12f)
        // Far legs (behind body, darker shaded)
        drawQuadLeg(-bodyW * 0.58f, bodyCY + bodyH * 0.42f, -stride, true, true)
        drawQuadLeg(bodyW * 0.56f, bodyCY + bodyH * 0.42f, stride, false, true)

        // Torso capsule
        val bodyRect = RectF(-bodyW, bodyCY - bodyH, bodyW, bodyCY + bodyH)
        fp.shader = LinearGradient(0f, bodyCY - bodyH, 0f, bodyCY + bodyH, shade(primary, 20), shade(primary, -22), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(bodyRect, bodyH, bodyH, fp); fp.shader = null
        if (!isSil) {
            canvas.save(); canvas.clipPath(Path().apply { addRoundRect(bodyRect, bodyH, bodyH, Path.Direction.CW) })
            // Soft belly highlight
            fp.color = alphaC(secondary, 0.68f)
            canvas.drawOval(RectF(-bodyW * 0.72f, bodyCY + bodyH * 0.18f, bodyW * 0.78f, bodyCY + bodyH * 1.25f), fp)
            drawQuadMarkings(canvas, spId, trait, 0f, bodyCY, bodyW, bodyH, secondary, accent)
            if (rimCol != null) {
                val rp = Paint(sp).apply { color = alphaC(rimCol, 0.45f); strokeWidth = 3.0f }
                canvas.drawLine(-bodyW * 0.6f, bodyCY - bodyH + 2f, bodyW * 0.6f, bodyCY - bodyH + 2f, rp)
            }
            canvas.restore()
        }
        if (!isLineless) canvas.drawRoundRect(bodyRect, bodyH, bodyH, sp)

        // Collar with bell (dog/cow)
        if ((trait == "collar" || spId == "dog" || spId == "cow") && !isSil) {
            fp.color = accent
            canvas.drawRoundRect(RectF(bodyW * 0.58f, bodyCY - bodyH * 0.92f, bodyW * 0.88f, bodyCY + bodyH * 0.15f), 4f, 4f, fp)
            if (!isLineless) canvas.drawRoundRect(RectF(bodyW * 0.58f, bodyCY - bodyH * 0.92f, bodyW * 0.88f, bodyCY + bodyH * 0.15f), 4f, 4f, sp)
            fp.color = Color.parseColor("#FACC15")
            canvas.drawCircle(bodyW * 0.82f, bodyCY + 2f, 5.5f, fp)
        }

        // Tall arched neck for horse / deer
        if (spId == "horse" || spId == "deer") {
            val np = Path().apply {
                moveTo(bodyW * 0.45f, bodyCY - bodyH * 0.3f)
                quadTo(bodyW * 0.85f, bodyCY - bodyH * 1.9f, bodyW * 0.95f, bodyCY - bodyH * 2.2f)
                lineTo(bodyW * 1.18f, bodyCY - bodyH * 1.9f)
                quadTo(bodyW * 0.95f, bodyCY - bodyH * 0.6f, bodyW * 0.82f, bodyCY + bodyH * 0.35f)
                close()
            }
            fp.color = primary; canvas.drawPath(np, fp); if (!isLineless) canvas.drawPath(np, sp)
            if (spId == "horse" && !isSil) {
                val mp = Path().apply {
                    moveTo(bodyW * 0.42f, bodyCY - bodyH * 0.8f)
                    quadTo(bodyW * 0.58f, bodyCY - bodyH * 2.0f, bodyW * 0.92f, bodyCY - bodyH * 2.2f)
                    quadTo(bodyW * 0.72f, bodyCY - bodyH * 1.6f, bodyW * 0.62f, bodyCY - bodyH * 0.5f)
                    close()
                }
                fp.color = secondary; canvas.drawPath(mp, fp); if (!isLineless) canvas.drawPath(mp, sp)
            }
        }

        // Near legs (in front of body)
        drawQuadLeg(-bodyW * 0.45f, bodyCY + bodyH * 0.44f, stride, true, false)
        drawQuadLeg(bodyW * 0.66f, bodyCY + bodyH * 0.44f, -stride, false, false)

        val headX = when (spId) { "horse", "deer" -> bodyW * 1.08f; "elephant" -> bodyW * 0.84f; else -> bodyW * 0.82f }
        val headY = when (spId) { "horse", "deer" -> bodyCY - bodyH * 2.0f; "elephant" -> bodyCY - bodyH * 0.42f; else -> bodyCY - bodyH * 0.65f }
        drawQuadHead(canvas, spId, isFront, false, headX, headY, primary, secondary, accent, irisCol, ink, rimCol, isSil, isLineless, trait, localT, st)
    }

    private fun drawQuadMarkings(canvas: Canvas, spId: String, trait: String, cx: Float, cy: Float, bw: Float, bh: Float, secondary: Int, accent: Int) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        if (spId == "tiger" || trait == "stripes") {
            fp.color = alphaC(accent, 0.82f)
            for (i in -3..3) {
                val sx = cx + i * (bw * 0.24f)
                val p = Path().apply { moveTo(sx - 3f, cy - bh); lineTo(sx + 4f, cy - bh); lineTo(sx, cy - bh * 0.12f); close() }
                canvas.drawPath(p, fp)
            }
        } else if (spId == "cow" || trait == "spots") {
            fp.color = if (spId == "cow") secondary else alphaC(secondary, 0.85f)
            val spots = if (spId == "deer") listOf(-0.4f to -0.35f, -0.1f to -0.18f, 0.22f to -0.32f, 0.45f to -0.12f, -0.25f to 0.08f)
            else listOf(-0.45f to -0.25f, 0.08f to -0.4f, 0.42f to 0.0f)
            spots.forEach { (fx, fy) ->
                val r = if (spId == "deer") 4.2f else 15f
                canvas.drawOval(RectF(cx + fx * bw - r, cy + fy * bh - r * 0.72f, cx + fx * bw + r, cy + fy * bh + r * 0.72f), fp)
            }
        }
    }

    private fun drawQuadHead(
        canvas: Canvas, spId: String, isFront: Boolean, isBack: Boolean,
        hx: Float, hy: Float, primary: Int, secondary: Int, accent: Int, irisCol: Int,
        ink: Int, rimCol: Int?, isSil: Boolean, isLineless: Boolean, trait: String, localT: Float, st: CreatureMotionState
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = if (isLineless) 0f else 2.2f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val headBob = if (st.gait == "walk" || st.gait == "run") sin(st.phase) * 4f else if (st.jawOpen > 0.2f) sin(localT * 8f) * 3f else 0f
        canvas.save()
        canvas.translate(hx, hy)
        canvas.rotate(headBob)

        val hr = when (spId) { "elephant" -> 34f; "bear" -> 28f; "lion", "tiger" -> 27f; "rabbit" -> 20f; "cat", "fox" -> 22f; "horse", "deer" -> 20f; else -> 24f }

        // Lion mane behind head
        if ((spId == "lion" || trait == "mane") && !isSil) {
            fp.color = accent
            val mp = Path()
            for (k in 0 until 12) {
                val a = k * (2f * PI.toFloat() / 12f)
                val rOut = hr * 1.62f + (if (k % 2 == 0) 6f else -2f)
                val px = cos(a) * rOut; val py = sin(a) * rOut * 1.05f
                if (k == 0) mp.moveTo(px, py) else mp.lineTo(px, py)
            }
            mp.close()
            canvas.drawPath(mp, fp); if (!isLineless) canvas.drawPath(mp, sp)
        }

        // Antlers / horns
        if ((spId == "deer" || spId == "cow" || trait == "horns") && !isSil) {
            val hP = Paint(sp).apply { strokeWidth = if (spId == "deer") 3.6f else 4.8f; color = if (spId == "deer") accent else Color.parseColor("#E5E7EB") }
            val xs = if (isFront || isBack) listOf(-12f, 12f) else listOf(-6f, 6f)
            xs.forEachIndexed { idx, ax ->
                val d = if (idx == 0) -1f else 1f
                if (spId == "deer") {
                    canvas.drawPath(Path().apply { moveTo(ax, -hr * 0.7f); lineTo(ax + d * 10f, -hr * 1.75f); lineTo(ax + d * 16f, -hr * 2.25f) }, hP)
                    canvas.drawLine(ax + d * 8f, -hr * 1.4f, ax + d * 2f, -hr * 1.95f, hP)
                    canvas.drawLine(ax + d * 10f, -hr * 1.6f, ax + d * 19f, -hr * 1.7f, hP)
                } else {
                    canvas.drawPath(Path().apply { moveTo(ax, -hr * 0.75f); quadTo(ax + d * 14f, -hr * 1.2f, ax + d * 9f, -hr * 1.65f) }, hP)
                }
            }
        }

        // Ears
        val flap = if (spId == "elephant") sin(localT * 3.0f) * 6f else 0f
        when (spId) {
            "elephant" -> {
                val earPositions = if (isFront || isBack) listOf(-hr * 1.05f to -1f, hr * 1.05f to 1f) else listOf(-hr * 0.75f to -1f)
                earPositions.forEach { (ex, sgn) ->
                    fp.color = shade(primary, -12)
                    canvas.save(); canvas.translate(ex, 0f); canvas.rotate(sgn * flap)
                    canvas.drawOval(RectF(-22f, -26f, 22f, 34f), fp); if (!isLineless) canvas.drawOval(RectF(-22f, -26f, 22f, 34f), sp)
                    canvas.restore()
                }
            }
            "rabbit" -> {
                val xs = if (isFront || isBack) listOf(-10f, 10f) else listOf(-6f, 4f)
                xs.forEach { ex ->
                    fp.color = primary
                    canvas.drawOval(RectF(ex - 6f, -hr * 2.3f, ex + 6f, -hr * 0.3f), fp); if (!isLineless) canvas.drawOval(RectF(ex - 6f, -hr * 2.3f, ex + 6f, -hr * 0.3f), sp)
                    if (!isBack && !isSil) { fp.color = accent; canvas.drawOval(RectF(ex - 3f, -hr * 2.0f, ex + 3f, -hr * 0.5f), fp) }
                }
            }
            "cat", "fox", "tiger" -> {
                val xs = if (isFront || isBack) listOf(-hr * 0.72f to -1f, hr * 0.72f to 1f) else listOf(-hr * 0.32f to -1f, hr * 0.30f to 1f)
                xs.forEach { (ex, sgn) ->
                    val ep = Path().apply { moveTo(ex - 9f, -hr * 0.35f); lineTo(ex + sgn * 4f, -hr * 1.48f); lineTo(ex + 9f, -hr * 0.45f); close() }
                    fp.color = if (spId == "fox") accent else primary; canvas.drawPath(ep, fp); if (!isLineless) canvas.drawPath(ep, sp)
                }
            }
            "dog" -> {
                val xs = if (isFront || isBack) listOf(-hr * 0.92f to -1f, hr * 0.92f to 1f) else listOf(-hr * 0.48f to -1f)
                xs.forEach { (ex, _) ->
                    fp.color = shade(primary, -22)
                    canvas.drawOval(RectF(ex - 8f, -hr * 0.55f, ex + 8f, hr * 0.72f), fp); if (!isLineless) canvas.drawOval(RectF(ex - 8f, -hr * 0.55f, ex + 8f, hr * 0.72f), sp)
                }
            }
            else -> { // round ears: lion, bear, monkey, cow, horse, deer
                val xs = if (isFront || isBack) listOf(-hr * 0.80f, hr * 0.80f) else listOf(-hr * 0.42f, hr * 0.12f)
                xs.forEach { ex ->
                    fp.color = primary
                    canvas.drawCircle(ex, -hr * 0.78f, if (spId == "monkey") 10f else 8f, fp)
                    if (!isLineless) canvas.drawCircle(ex, -hr * 0.78f, if (spId == "monkey") 10f else 8f, sp)
                    if (spId == "monkey" && !isBack && !isSil) { fp.color = secondary; canvas.drawCircle(ex, -hr * 0.78f, 6f, fp) }
                }
            }
        }

        // Main skull
        fp.shader = RadialGradient(-4f, -6f, hr * 1.35f, shade(primary, 20), shade(primary, -20), Shader.TileMode.CLAMP)
        canvas.drawOval(RectF(-hr * 1.08f, -hr * 0.95f, hr * 1.08f, hr * 0.92f), fp); fp.shader = null
        if (!isLineless) canvas.drawOval(RectF(-hr * 1.08f, -hr * 0.95f, hr * 1.08f, hr * 0.92f), sp)
        if (isBack) { canvas.restore(); return }

        // Snout / trunk / mask / muzzle
        val snX = if (isFront) 0f else hr * 0.65f
        when (spId) {
            "elephant" -> {
                val tCurl = sin(localT * 2.6f) * 14f + st.jawOpen * 16f
                val trunk = Path().apply {
                    moveTo(snX - 10f, -2f); quadTo(snX + 18f, 18f, snX + 14f + tCurl, 56f)
                    quadTo(snX + 2f + tCurl, 66f, snX - 6f + tCurl, 52f)
                    quadTo(snX + 2f, 26f, snX - 10f, 12f); close()
                }
                fp.color = primary; canvas.drawPath(trunk, fp); if (!isLineless) canvas.drawPath(trunk, sp)
                if (!isSil) {
                    fp.color = accent
                    canvas.drawPath(Path().apply { moveTo(snX - 8f, 10f); quadTo(snX + 20f, 26f, snX + 26f, 12f); quadTo(snX + 14f, 14f, snX - 4f, 6f); close() }, fp)
                }
            }
            "monkey" -> {
                fp.color = secondary
                canvas.drawOval(RectF(snX - 15f, -10f, snX + 15f, 16f), fp)
            }
            "horse", "deer", "cow" -> {
                val mLen = if (spId == "horse") 26f else 19f
                fp.color = if (spId == "cow") secondary else shade(primary, 10)
                canvas.drawOval(RectF(snX - 12f, -4f, snX + mLen, 18f), fp)
                if (!isLineless) canvas.drawOval(RectF(snX - 12f, -4f, snX + mLen, 18f), sp)
            }
            else -> {
                fp.color = secondary
                canvas.drawOval(RectF(snX - 13f, -2f, snX + 16f, 15f), fp)
            }
        }

        // Nose + mouth/jaw (animates with TTS lipSync!)
        if (spId != "elephant") {
            val noseX = if (isFront) 0f else snX + 10f
            fp.color = if (spId == "rabbit") accent else Color.parseColor("#1C1917")
            canvas.drawOval(RectF(noseX - 4.5f, 0f, noseX + 4.5f, 6f), fp)
            if (st.jawOpen > 0.14f) {
                fp.color = Color.parseColor("#450A0A")
                val mH = 4f + st.jawOpen * 10f
                canvas.drawOval(RectF(noseX - 8f, 7f, noseX + 8f, 7f + mH), fp)
                if (spId in setOf("lion", "tiger", "bear", "dog") && !isSil) {
                    fp.color = Color.WHITE
                    canvas.drawPath(Path().apply { moveTo(noseX - 5f, 7.5f); lineTo(noseX - 3f, 12.5f); lineTo(noseX - 1f, 7.5f); close() }, fp)
                    canvas.drawPath(Path().apply { moveTo(noseX + 1f, 7.5f); lineTo(noseX + 3f, 12.5f); lineTo(noseX + 5f, 7.5f); close() }, fp)
                }
            } else {
                canvas.drawArc(RectF(noseX - 6f, 6f, noseX + 6f, 12f), 15f, 150f, false, Paint(sp).apply { strokeWidth = 1.6f })
            }
            // Whiskers (cat, tiger, lion, rabbit, fox)
            if (spId in setOf("cat", "tiger", "lion", "rabbit", "fox") && !isSil) {
                val wp = Paint(sp).apply { strokeWidth = 1.1f; color = alphaC(ink, 0.72f) }
                canvas.drawLine(noseX + 6f, 6f, noseX + 20f, 3f, wp)
                canvas.drawLine(noseX + 6f, 9f, noseX + 21f, 10f, wp)
                if (isFront) {
                    canvas.drawLine(noseX - 6f, 6f, noseX - 20f, 3f, wp)
                    canvas.drawLine(noseX - 6f, 9f, noseX - 21f, 10f, wp)
                }
            }
        }

        // Expressive eyes
        val eyeXs = if (isFront) listOf(-hr * 0.38f, hr * 0.38f) else listOf(hr * 0.24f)
        eyeXs.forEach { ex ->
            drawCreatureEye(canvas, ex, -hr * 0.26f, if (spId == "owl") 8f else 5.2f, irisCol, ink, isSil, st.isBlink, st.isAngry, st.isFear)
        }
        if (rimCol != null) {
            canvas.drawArc(RectF(-hr, -hr * 0.92f, hr, hr * 0.5f), 210f, 110f, false, Paint(sp).apply { color = alphaC(rimCol, 0.5f); strokeWidth = 2.2f })
        }
        canvas.restore()
    }

    // =========================================================================
    // 2. BIRDS (5 species × 4 views!)
    // =========================================================================
    private fun drawBird(
        canvas: Canvas, spId: String, @Suppress("UNUSED_PARAMETER") view: String,
        isFront: Boolean, isBack: Boolean, isSide: Boolean,
        primary: Int, secondary: Int, accent: Int, irisCol: Int, ink: Int, rimCol: Int?,
        isSil: Boolean, isLineless: Boolean, localT: Float, st: CreatureMotionState
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = if (isLineless) 0f else 2.2f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val flap = if (st.gait == "fly") sin(localT * 14f) * 34f else if (st.gait == "happy") sin(localT * 9f) * 14f else sin(localT * 2.2f) * 3f
        val bodyY = -58f

        // Peacock shimmering eye-spotted tail fan!
        if (spId == "peacock" && !isSil) {
            val fanW = if (isFront || isBack) 68f else 48f
            val fanOffX = if (isFront || isBack) 0f else -36f
            canvas.save(); canvas.translate(fanOffX, bodyY + 12f)
            for (k in -4..4) {
                val ang = k * (if (isFront || isBack) 18f else 11f) + sin(localT * 2.5f + k) * 2.2f
                canvas.save(); canvas.rotate(ang)
                fp.color = secondary; canvas.drawOval(RectF(-10f, -fanW - 14f, 10f, 0f), fp)
                fp.color = accent; canvas.drawCircle(0f, -fanW, 7.2f, fp)
                fp.color = primary; canvas.drawCircle(0f, -fanW, 4.2f, fp)
                canvas.restore()
            }
            canvas.restore()
        }

        // Legs (tucked when flying!)
        if (st.gait != "fly") {
            val lp = Paint(sp).apply { strokeWidth = 3.2f; color = Color.parseColor("#D97706") }
            val lx = if (isFront || isBack) listOf(-10f, 10f) else listOf(-4f, 6f)
            lx.forEach { x ->
                canvas.drawLine(x, -26f, x, 0f, lp)
                canvas.drawLine(x - 8f, 0f, x + 10f, 0f, lp)
            }
        }

        // Tail feathers
        if (spId != "peacock") {
            val tx = if (isFront || isBack) 0f else -28f
            val tailLen = if (spId == "parrot") 56f else 36f
            val tp = Path().apply {
                moveTo(tx, bodyY + 16f)
                lineTo(tx - (if (isFront || isBack) 18f else tailLen), bodyY + (if (isFront || isBack) tailLen else 28f))
                lineTo(tx + (if (isFront || isBack) 18f else -8f), bodyY + (if (isFront || isBack) tailLen else 42f))
                close()
            }
            fp.color = if (spId == "eagle") secondary else primary; canvas.drawPath(tp, fp)
            if (!isLineless) canvas.drawPath(tp, sp)
        }

        // Far wing
        if (st.gait == "fly" || isFront || isBack) {
            drawBirdWing(canvas, -22f, bodyY - 8f, -1f, flap, primary, secondary, ink, isLineless, sp)
        }

        // Body oval
        val bx = if (spId == "owl") 28f else 25f
        val by = if (spId == "owl") 34f else 30f
        fp.shader = LinearGradient(0f, bodyY - by, 0f, bodyY + by, shade(primary, 20), shade(primary, -24), Shader.TileMode.CLAMP)
        canvas.drawOval(RectF(-bx, bodyY - by, bx, bodyY + by), fp); fp.shader = null
        if (!isSil && !isBack) {
            fp.color = alphaC(secondary, 0.72f)
            canvas.drawOval(RectF(-bx * 0.62f, bodyY - by * 0.25f, bx * 0.62f, bodyY + by * 0.85f), fp)
        }
        if (!isLineless) canvas.drawOval(RectF(-bx, bodyY - by, bx, bodyY + by), sp)

        // Near wing
        drawBirdWing(canvas, if (isFront || isBack) 22f else 6f, bodyY - 4f, 1f, -flap, if (spId == "parrot") secondary else primary, accent, ink, isLineless, sp)

        // Head
        val hx = if (isFront || isBack) 0f else if (spId == "peacock") 12f else 10f
        val hy = if (spId == "peacock") bodyY - 48f else bodyY - 34f
        val hr = if (spId == "owl") 22f else 17f
        val headCol = if (spId == "eagle") secondary else primary
        fp.color = headCol; canvas.drawCircle(hx, hy, hr, fp); if (!isLineless) canvas.drawCircle(hx, hy, hr, sp)

        // Owl ear tufts / peacock crest
        if (spId == "owl" && !isSil) {
            listOf(-1f, 1f).forEach { s ->
                val ep = Path().apply { moveTo(hx + s * 8f, hy - hr * 0.7f); lineTo(hx + s * 18f, hy - hr * 1.38f); lineTo(hx + s * 16f, hy - hr * 0.4f); close() }
                fp.color = headCol; canvas.drawPath(ep, fp); if (!isLineless) canvas.drawPath(ep, sp)
            }
        } else if (spId == "peacock" && !isSil) {
            for (k in -1..1) {
                canvas.drawLine(hx + k * 4f, hy - hr, hx + k * 8f, hy - hr - 14f, Paint(sp).apply { strokeWidth = 1.6f; color = accent })
                fp.color = accent; canvas.drawCircle(hx + k * 8f, hy - hr - 14f, 3f, fp)
            }
        }

        if (!isBack) {
            val beakX = if (isFront) hx else hx + hr * 0.85f
            val beakOpen = st.jawOpen * 7f
            fp.color = if (spId == "crow") Color.parseColor("#334155") else Color.parseColor("#F59E0B")
            canvas.drawPath(Path().apply { moveTo(beakX - 3f, hy - 3f); lineTo(beakX + 18f, hy + 2f - beakOpen * 0.4f); lineTo(beakX - 3f, hy + 4f); close() }, fp)
            if (beakOpen > 1f) {
                canvas.drawPath(Path().apply { moveTo(beakX - 2f, hy + 4f); lineTo(beakX + 14f, hy + 6f + beakOpen); lineTo(beakX - 3f, hy + 9f); close() }, fp)
            }
            val eyeXs = if (isFront) listOf(hx - 7.5f, hx + 7.5f) else listOf(hx + 6.5f)
            eyeXs.forEach { ex ->
                if (spId == "owl" && !isSil) {
                    fp.color = secondary; canvas.drawCircle(ex, hy - 2f, 9f, fp)
                }
                drawCreatureEye(canvas, ex, hy - 2f, if (spId == "owl") 6.2f else 4.2f, irisCol, ink, isSil, st.isBlink, st.isAngry, st.isFear)
            }
        }
        if (rimCol != null) canvas.drawArc(RectF(hx - hr, hy - hr, hx + hr, hy + hr), 200f, 110f, false, Paint(sp).apply { color = alphaC(rimCol, 0.5f); strokeWidth = 2f })
    }

    private fun drawBirdWing(canvas: Canvas, ox: Float, oy: Float, dir: Float, flapDeg: Float, col: Int, tipCol: Int, ink: Int, isLineless: Boolean, sp: Paint) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = col }
        canvas.save(); canvas.translate(ox, oy); canvas.scale(dir, 1f); canvas.rotate(flapDeg)
        val wp = Path().apply { moveTo(0f, 0f); quadTo(22f, -24f, 46f, -6f); quadTo(32f, 12f, 12f, 18f); quadTo(0f, 12f, 0f, 0f); close() }
        canvas.drawPath(wp, fp)
        canvas.save(); canvas.clipPath(wp); fp.color = tipCol; canvas.drawCircle(42f, -4f, 16f, fp); canvas.restore()
        if (!isLineless) canvas.drawPath(wp, sp)
        canvas.restore()
    }

    // =========================================================================
    // 3. SNAKE / COBRA (4 views!)
    // =========================================================================
    private fun drawSnake(
        canvas: Canvas, isFront: Boolean, isBack: Boolean, @Suppress("UNUSED_PARAMETER") isSide: Boolean,
        primary: Int, secondary: Int, accent: Int, irisCol: Int, ink: Int, rimCol: Int?,
        isSil: Boolean, isLineless: Boolean, localT: Float, st: CreatureMotionState
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = if (isLineless) 0f else 2.4f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val wave = sin(localT * (if (st.gait == "slither") 8f else 2.5f)) * 12f

        // Coiled base
        fp.shader = LinearGradient(-50f, -20f, 50f, 10f, shade(primary, 16), shade(primary, -26), Shader.TileMode.CLAMP)
        for (layer in 0..2) {
            val ry = -4f - layer * 13f
            val rx = 46f - layer * 9f + (if (st.gait == "slither") sin(localT * 8f + layer) * 6f else 0f)
            canvas.drawOval(RectF(-rx, ry - 9f, rx, ry + 9f), fp)
            if (!isLineless) canvas.drawOval(RectF(-rx, ry - 9f, rx, ry + 9f), sp)
        }
        fp.shader = null

        val neckTopY = if (st.gait == "sleep") -42f else -108f + wave * 0.25f
        val headX = if (isFront || isBack) wave * 0.35f else 18f + wave * 0.35f
        // Upright sinuous neck
        val np = Path().apply {
            moveTo(-14f, -28f); quadTo(-22f, -68f, headX - 11f, neckTopY)
            lineTo(headX + 11f, neckTopY); quadTo(22f, -68f, 14f, -28f); close()
        }
        fp.color = primary; canvas.drawPath(np, fp)
        if (!isSil && !isBack) {
            fp.color = secondary
            canvas.drawPath(Path().apply { moveTo(-7f, -30f); quadTo(-10f, -68f, headX - 5f, neckTopY + 4f); lineTo(headX + 5f, neckTopY + 4f); quadTo(10f, -68f, 7f, -30f); close() }, fp)
        }
        if (!isLineless) canvas.drawPath(np, sp)

        // Iconic flared Cobra Hood
        val hoodW = if (st.gait == "attack" || st.isAngry) 38f else 29f
        val hp = Path().apply {
            moveTo(headX, neckTopY - 22f)
            cubicTo(headX + hoodW, neckTopY - 20f, headX + hoodW * 0.95f, neckTopY + 26f, headX + 11f, neckTopY + 40f)
            lineTo(headX - 11f, neckTopY + 40f)
            cubicTo(headX - hoodW * 0.95f, neckTopY + 26f, headX - hoodW, neckTopY - 20f, headX, neckTopY - 22f); close()
        }
        fp.color = primary; canvas.drawPath(hp, fp); if (!isLineless) canvas.drawPath(hp, sp)
        if (isBack && !isSil) {
            // Classic cobra spectacles mark on back of hood!
            val mk = Paint(sp).apply { strokeWidth = 2.6f; color = secondary }
            canvas.drawCircle(headX - 10f, neckTopY + 6f, 6f, mk)
            canvas.drawCircle(headX + 10f, neckTopY + 6f, 6f, mk)
            canvas.drawLine(headX - 4f, neckTopY + 6f, headX + 4f, neckTopY + 6f, mk)
        }

        // Head
        fp.color = shade(primary, 12)
        canvas.drawOval(RectF(headX - 14f, neckTopY - 14f, headX + 16f, neckTopY + 10f), fp)
        if (!isLineless) canvas.drawOval(RectF(headX - 14f, neckTopY - 14f, headX + 16f, neckTopY + 10f), sp)
        if (!isBack) {
            val eyeXs = if (isFront) listOf(headX - 6.5f, headX + 6.5f) else listOf(headX + 5.5f)
            eyeXs.forEach { ex -> drawCreatureEye(canvas, ex, neckTopY - 4f, 4.0f, irisCol, ink, isSil, st.isBlink, true, false) }
            // Flickering forked red tongue when talking/angry/idle
            if (!isSil && (st.jawOpen > 0.1f || (localT % 2.4f) < 0.45f)) {
                val tx = if (isFront) headX else headX + 15f
                val ty = neckTopY + 6f
                val tp = Paint(sp).apply { color = accent; strokeWidth = 2.2f }
                val tLen = 14f + sin(localT * 28f) * 4f
                canvas.drawLine(tx, ty, tx + (if (isFront) 0f else tLen), ty + (if (isFront) tLen else 2f), tp)
                canvas.drawLine(tx + (if (isFront) 0f else tLen), ty + (if (isFront) tLen else 2f), tx + (if (isFront) -4f else tLen + 5f), ty + (if (isFront) tLen + 5f else -2f), tp)
                canvas.drawLine(tx + (if (isFront) 0f else tLen), ty + (if (isFront) tLen else 2f), tx + (if (isFront) 4f else tLen + 5f), ty + (if (isFront) tLen + 5f else 6f), tp)
            }
        }
        if (rimCol != null) canvas.drawArc(RectF(headX - 15f, neckTopY - 15f, headX + 15f, neckTopY + 8f), 200f, 120f, false, Paint(sp).apply { color = alphaC(rimCol, 0.5f); strokeWidth = 2f })
    }

    // =========================================================================
    // 4. HORROR, MYTHOLOGY, SCI-FI & FANTASY (11 species × 4 views!)
    // =========================================================================
    private fun drawSpecialCreature(
        canvas: Canvas, spId: String,
        isFront: Boolean, isBack: Boolean, isSide: Boolean,
        primary: Int, secondary: Int, accent: Int, irisCol: Int, ink: Int, rimCol: Int?,
        isSil: Boolean, isLineless: Boolean, trait: String, windAmt: Float, localT: Float, st: CreatureMotionState
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = if (isLineless) 0f else 2.3f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val swing = if (st.gait == "walk" || st.gait == "run") sin(st.phase) * 28f else 0f
        val wingFlap = if (st.gait == "fly") sin(localT * 11f) * 22f else sin(localT * 2.2f) * 4f

        // Back Auras, Halos, Wings & Dragon Tail
        when (spId) {
            "deity" -> if (!isSil) {
                // Radiant rotating golden prabha mandala behind head
                val haloCY = -206f
                val g = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(0f, haloCY, 68f, intArrayOf(alphaC(primary, 0.65f), alphaC(accent, 0.25f), Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                }
                canvas.drawCircle(0f, haloCY, 68f, g)
                canvas.save(); canvas.translate(0f, haloCY); canvas.rotate(localT * 14f)
                val rayP = Paint(sp).apply { color = alphaC(primary, 0.85f); strokeWidth = 2.6f }
                for (r in 0 until 12) {
                    val a = r * (2f * PI.toFloat() / 12f)
                    canvas.drawLine(cos(a) * 32f, sin(a) * 32f, cos(a) * 58f, sin(a) * 58f, rayP)
                }
                canvas.restore()
            }
            "angel" -> {
                drawAngelWings(canvas, 0f, -152f, wingFlap, primary, accent, ink, isLineless, sp)
            }
            "fairy" -> if (!isSil) {
                drawFairyWings(canvas, 0f, -150f, wingFlap * 1.4f, secondary, accent, localT)
            }
            "dragon" -> {
                // Veined bat wings + barbed tail
                drawDragonWings(canvas, 0f, -156f, wingFlap, primary, secondary, ink, isLineless, sp)
                val tW = sin(localT * 3.5f) * 14f
                fp.color = primary
                val tail = Path().apply { moveTo(-10f, -72f); quadTo(-68f, -54f + tW, -104f, -18f + tW); quadTo(-68f, -24f + tW, -8f, -52f); close() }
                canvas.drawPath(tail, fp); if (!isLineless) canvas.drawPath(tail, sp)
            }
            "demon" -> if (trait == "fire_aura" || trait == "horns") {
                val aura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(0f, -135f, 88f, intArrayOf(alphaC(accent, 0.35f + abs(sin(localT * 6f)) * 0.14f), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                }
                canvas.drawCircle(0f, -135f, 88f, aura)
            }
        }
        if (spId != "dragon" && trait == "wings") {
            drawAngelWings(canvas, 0f, -152f, wingFlap, accent, secondary, ink, isLineless, sp)
        }

        // Ghost: purely floating translucent shroud body
        if (spId == "ghost") {
            val gp = Path().apply {
                moveTo(0f, -214f)
                cubicTo(42f, -214f, 44f, -148f, 42f, -50f)
                val w1 = sin(localT * 4f + windAmt) * 8f
                quadTo(28f, -22f + w1, 14f, -44f - w1)
                quadTo(0f, -18f - w1, -16f, -44f + w1)
                quadTo(-30f, -20f + w1, -42f, -48f)
                cubicTo(-44f, -148f, -42f, -214f, 0f, -214f)
                close()
            }
            fp.shader = LinearGradient(0f, -214f, 0f, -24f, intArrayOf(secondary, primary, alphaC(primary, 0.18f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(gp, fp); fp.shader = null
            if (!isLineless) canvas.drawPath(gp, Paint(sp).apply { color = alphaC(accent, 0.55f); strokeWidth = 1.6f })
            if (!isBack) {
                val eyeXs = if (isFront) listOf(-13f, 13f) else if (isSide) listOf(14f) else listOf(-7f, 14f)
                eyeXs.forEach { ex -> fp.color = irisCol; canvas.drawOval(RectF(ex - 6f, -178f, ex + 6f, -160f), fp) }
                fp.color = irisCol; canvas.drawOval(RectF((if (isSide) 16f else 2f) - 8f, -150f, (if (isSide) 16f else 2f) + 8f, -134f + st.jawOpen * 12f), fp)
            }
            return
        }

        // Legs (unless Deity floating lotus)
        val limbW = when (spId) { "skeleton" -> 5.5f; "monster", "dragon", "demon" -> 14f; "robot" -> 13f; "fairy" -> 7f; else -> 11f }
        if (spId == "deity" && !isSil) {
            // Soft lotus glowing pedestal
            fp.color = alphaC(secondary, 0.85f)
            canvas.drawOval(RectF(-34f, -26f, 34f, -4f), fp)
        }
        val legXs = if (isSide) listOf(-4f, 6f) else listOf(-14f, 14f)
        legXs.forEachIndexed { i, lx ->
            val ang = if (i == 0) swing else -swing
            canvas.save(); canvas.translate(lx, -86f); canvas.rotate(ang)
            fp.color = if (spId == "skeleton") primary else if (i == 0 && isSide) shade(secondary, -18) else secondary
            canvas.drawRoundRect(RectF(-limbW, 0f, limbW, 84f), limbW, limbW, fp)
            if (!isLineless) canvas.drawRoundRect(RectF(-limbW, 0f, limbW, 84f), limbW, limbW, sp)
            fp.color = if (spId == "robot") accent else if (spId == "skeleton") primary else shade(secondary, -22)
            canvas.drawOval(RectF(-limbW * 1.1f, 76f, limbW * 1.45f, 89f), fp)
            canvas.restore()
        }

        // Torso
        val tW = when (spId) { "monster", "demon", "dragon" -> 36f; "robot" -> 32f; "fairy", "alien" -> 19f; "skeleton" -> 22f; else -> 26f }
        val torsoTop = -172f
        val torsoBot = -82f
        if (spId == "skeleton") {
            // Spine + pelvic bone + ribcage
            fp.color = primary
            canvas.drawRect(-5f, torsoTop, 5f, torsoBot, fp)
            for (r in 0..3) {
                val ry = torsoTop + 14f + r * 14f
                val rw = 24f - r * 2f
                canvas.drawRoundRect(RectF(-rw, ry - 4f, rw, ry + 4f), 4f, 4f, fp)
                if (!isLineless) canvas.drawRoundRect(RectF(-rw, ry - 4f, rw, ry + 4f), 4f, 4f, sp)
            }
            canvas.drawRoundRect(RectF(-22f, torsoBot - 16f, 22f, torsoBot + 2f), 8f, 8f, fp)
        } else {
            val tPath = Path().apply {
                moveTo(-tW, torsoTop)
                lineTo(tW, torsoTop)
                lineTo(if (spId == "angel" || spId == "fairy" || spId == "deity") tW * 1.38f else tW * 0.78f, torsoBot + (if (spId == "angel" || spId == "deity") 42f else 0f))
                lineTo(if (spId == "angel" || spId == "fairy" || spId == "deity") -tW * 1.38f else -tW * 0.78f, torsoBot + (if (spId == "angel" || spId == "deity") 42f else 0f))
                close()
            }
            fp.shader = LinearGradient(-tW, torsoTop, tW, torsoBot, shade(primary, 18), shade(primary, -22), Shader.TileMode.CLAMP)
            canvas.drawPath(tPath, fp); fp.shader = null
            if (spId == "robot" && !isBack && !isSil) {
                fp.color = accent; canvas.drawCircle(0f, -138f, 10f, fp)
                fp.color = Color.WHITE; canvas.drawCircle(0f, -138f, 4.5f, fp)
            } else if (spId == "dragon" && !isBack && !isSil) {
                fp.color = secondary; canvas.drawOval(RectF(-tW * 0.55f, torsoTop + 14f, tW * 0.55f, torsoBot - 6f), fp)
            }
            if (!isLineless) canvas.drawPath(tPath, sp)
        }

        // Arms (zombie outstretched!)
        val armBaseAng = when {
            spId == "zombie" && !isFront -> -74f
            st.gait == "attack" -> -85f
            else -> 0f
        }
        val armXs = if (isSide) listOf(4f) else listOf(-tW - 2f, tW + 2f)
        armXs.forEachIndexed { idx, ax ->
            val sgn = if (idx == 0) -1f else 1f
            val aAng = armBaseAng + (if (idx == 0) -swing else swing) + (if (spId == "demon" || spId == "monster") sgn * 12f else 0f)
            canvas.save(); canvas.translate(ax, torsoTop + 10f); canvas.rotate(aAng)
            val aw = if (spId == "skeleton") 4.8f else limbW * 0.85f
            fp.color = primary
            canvas.drawRoundRect(RectF(-aw, -4f, aw, 64f), aw, aw, fp)
            if (!isLineless) canvas.drawRoundRect(RectF(-aw, -4f, aw, 64f), aw, aw, sp)
            fp.color = if (spId == "robot") accent else shade(primary, -14)
            canvas.drawCircle(0f, 68f, aw * 1.15f, fp)
            canvas.restore()
        }

        // Head
        val hy = -208f
        val hr = when (spId) { "alien" -> 31f; "robot" -> 27f; "monster", "dragon" -> 28f; "fairy" -> 22f; else -> 26f }
        if (spId == "halo" || spId == "angel" || trait == "halo") {
            canvas.drawOval(RectF(-22f, hy - hr - 20f, 22f, hy - hr - 8f), Paint(sp).apply { color = Color.parseColor("#FACC15"); strokeWidth = 4.2f })
        }
        if (spId == "robot") {
            canvas.drawLine(0f, hy - hr, 0f, hy - hr - 20f, Paint(sp).apply { strokeWidth = 3f; color = secondary })
            fp.color = if ((localT * 4f).toInt() % 2 == 0) accent else Color.parseColor("#EF4444")
            canvas.drawCircle(0f, hy - hr - 22f, 5.2f, fp)
            fp.color = primary
            canvas.drawRoundRect(RectF(-hr, hy - hr * 0.9f, hr, hy + hr * 0.86f), 10f, 10f, fp)
            if (!isLineless) canvas.drawRoundRect(RectF(-hr, hy - hr * 0.9f, hr, hy + hr * 0.86f), 10f, 10f, sp)
            if (!isBack) {
                fp.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(-hr + 6f, hy - 10f, hr - 6f, hy + 10f), 5f, 5f, fp)
                fp.color = accent
                val exOff = if (isFront) listOf(-8f, 8f) else listOf(-2f, 12f)
                exOff.forEach { ex -> canvas.drawRect(ex - 4.5f, hy - 4f, ex + 4.5f, hy + 4f, fp) }
            }
        } else if (spId == "alien") {
            val ap = Path().apply {
                moveTo(0f, hy - hr * 1.15f)
                cubicTo(hr * 1.15f, hy - hr * 1.05f, hr * 0.95f, hy + 8f, 0f, hy + hr * 0.95f)
                cubicTo(-hr * 0.95f, hy + 8f, -hr * 1.15f, hy - hr * 1.05f, 0f, hy - hr * 1.15f); close()
            }
            fp.color = primary; canvas.drawPath(ap, fp); if (!isLineless) canvas.drawPath(ap, sp)
            if (!isBack) {
                val eyeXs = if (isFront) listOf(-12f, 12f) else listOf(10f)
                eyeXs.forEach { ex ->
                    fp.color = Color.parseColor("#020617")
                    canvas.save(); canvas.translate(ex, hy + 2f); canvas.rotate(if (ex < 0) 22f else -22f)
                    canvas.drawOval(RectF(-8.5f, -12f, 8.5f, 12f), fp)
                    fp.color = Color.WHITE; canvas.drawCircle(-2.5f, -5f, 2.2f, fp)
                    canvas.restore()
                }
            }
        } else if (spId == "dragon") {
            val hp = Path().apply {
                moveTo(-18f, hy - 22f); lineTo(34f, hy - 6f); lineTo(38f, hy + 12f)
                lineTo(-14f, hy + 16f); lineTo(-24f, hy - 4f); close()
            }
            fp.color = primary; canvas.drawPath(hp, fp); if (!isLineless) canvas.drawPath(hp, sp)
            // Dragon horns
            fp.color = accent
            canvas.drawPath(Path().apply { moveTo(-12f, hy - 18f); lineTo(-26f, hy - 46f); lineTo(-2f, hy - 20f); close() }, fp)
            if (!isBack) {
                drawCreatureEye(canvas, 6f, hy - 6f, 5.2f, irisCol, ink, isSil, st.isBlink, true, false)
                // Fire breath puff when angry/attacking/shouting!
                if (!isSil && (st.isAngry || st.gait == "attack" || st.jawOpen > 0.45f)) {
                    val fP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(58f, hy + 8f, 34f, intArrayOf(Color.parseColor("#FEF08A"), Color.parseColor("#F97316"), Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                    }
                    canvas.drawCircle(58f + sin(localT * 18f) * 6f, hy + 8f, 24f + abs(sin(localT * 14f)) * 12f, fP)
                }
            }
        } else {
            // Skeleton, Demon, Angel, Zombie, Deity, Monster, Fairy
            if ((spId == "demon" || spId == "monster" || trait == "horns") && !isSil) {
                fp.color = if (spId == "demon") Color.parseColor("#1E1B18") else accent
                listOf(-1f, 1f).forEach { s ->
                    canvas.drawPath(Path().apply { moveTo(s * 12f, hy - hr * 0.72f); quadTo(s * 34f, hy - hr * 1.45f, s * 22f, hy - hr * 1.85f); quadTo(s * 18f, hy - hr * 1.25f, s * 4f, hy - hr * 0.85f); close() }, fp)
                }
            }
            if ((spId == "deity" || spId == "demon") && !isSil) {
                // Ornate gold crown / mukut
                fp.color = Color.parseColor("#FACC15")
                canvas.drawPath(Path().apply { moveTo(-18f, hy - hr * 0.75f); lineTo(-14f, hy - hr * 1.5f); lineTo(-6f, hy - hr * 1.15f); lineTo(0f, hy - hr * 1.72f); lineTo(6f, hy - hr * 1.15f); lineTo(14f, hy - hr * 1.5f); lineTo(18f, hy - hr * 0.75f); close() }, fp)
            }
            fp.color = if (spId == "deity" || spId == "angel" || spId == "fairy") Color.parseColor("#E3B08A") else primary
            canvas.drawCircle(0f, hy, hr, fp); if (!isLineless) canvas.drawCircle(0f, hy, hr, sp)
            if (!isBack) {
                val eyeXs = if (isFront) listOf(-9.5f, 9.5f) else listOf(-4f, 11f)
                eyeXs.forEach { ex ->
                    if (spId == "skeleton") { fp.color = Color.parseColor("#0F172A"); canvas.drawCircle(ex, hy - 2f, 6.2f, fp) }
                    else drawCreatureEye(canvas, ex, hy - 3f, 4.8f, irisCol, ink, isSil, st.isBlink, spId == "demon" || st.isAngry, st.isFear)
                }
                if (spId == "skeleton") {
                    fp.color = Color.parseColor("#0F172A")
                    canvas.drawRect(-8f, hy + 10f, 8f, hy + 18f, fp)
                } else if (st.jawOpen > 0.14f) {
                    fp.color = Color.parseColor("#3A1016")
                    canvas.drawOval(RectF(-8f, hy + 7f, 8f, hy + 10f + st.jawOpen * 10f), fp)
                } else {
                    canvas.drawArc(RectF(-7f, hy + 7f, 7f, hy + 14f), 15f, 150f, false, Paint(sp).apply { strokeWidth = 1.6f })
                }
                if (spId == "deity" && !isSil) {
                    fp.color = Color.parseColor("#DC2626"); canvas.drawCircle(0f, hy - 12f, 2.2f, fp)
                }
            }
        }
        if (rimCol != null) canvas.drawArc(RectF(-hr, hy - hr, hr, hy + hr), 205f, 110f, false, Paint(sp).apply { color = alphaC(rimCol, 0.48f); strokeWidth = 2.0f })
    }

    private fun drawAngelWings(canvas: Canvas, ox: Float, oy: Float, flapDeg: Float, col: Int, gold: Int, ink: Int, isLineless: Boolean, sp: Paint) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = col }
        listOf(-1f, 1f).forEach { s ->
            canvas.save(); canvas.translate(ox + s * 14f, oy); canvas.scale(s, 1f); canvas.rotate(-14f + flapDeg)
            val wp = Path().apply {
                moveTo(0f, 0f); cubicTo(28f, -68f, 86f, -72f, 92f, -26f)
                quadTo(68f, 14f, 44f, 26f); quadTo(22f, 34f, 0f, 18f); close()
            }
            canvas.drawPath(wp, fp); if (!isLineless) canvas.drawPath(wp, Paint(sp).apply { color = alphaC(gold, 0.65f); strokeWidth = 2.0f })
            canvas.restore()
        }
    }

    private fun drawFairyWings(canvas: Canvas, ox: Float, oy: Float, flapDeg: Float, c1: Int, c2: Int, localT: Float) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        listOf(-1f, 1f).forEach { s ->
            canvas.save(); canvas.translate(ox + s * 8f, oy); canvas.scale(s, 1f); canvas.rotate(flapDeg)
            fp.color = alphaC(c1, 0.56f)
            canvas.drawOval(RectF(0f, -54f, 66f, -2f), fp)
            fp.color = alphaC(c2, 0.48f)
            canvas.drawOval(RectF(0f, -4f, 44f, 34f), fp)
            canvas.restore()
        }
        fp.color = Color.argb(210, 254, 240, 138)
        for (k in 0..3) canvas.drawCircle(sin(localT * 2.5f + k * 1.7f) * 44f, oy + cos(localT * 2.1f + k) * 32f, 2.5f, fp)
    }

    private fun drawDragonWings(canvas: Canvas, ox: Float, oy: Float, flapDeg: Float, primary: Int, membrane: Int, ink: Int, isLineless: Boolean, sp: Paint) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        listOf(-1f, 1f).forEach { s ->
            canvas.save(); canvas.translate(ox + s * 16f, oy); canvas.scale(s, 1f); canvas.rotate(-10f + flapDeg)
            val wp = Path().apply {
                moveTo(0f, 0f); lineTo(54f, -68f); lineTo(92f, -38f)
                quadTo(66f, -18f, 68f, 8f); quadTo(44f, -4f, 36f, 22f); quadTo(18f, 8f, 0f, 22f); close()
            }
            fp.color = alphaC(membrane, 0.90f); canvas.drawPath(wp, fp)
            if (!isLineless) canvas.drawPath(wp, Paint(sp).apply { color = shade(primary, -18); strokeWidth = 2.6f })
            canvas.restore()
        }
    }

    private fun drawCreatureEye(canvas: Canvas, ex: Float, ey: Float, r: Float, irisCol: Int, ink: Int, isSil: Boolean, isBlink: Boolean, isAngry: Boolean, isFear: Boolean) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        if (isBlink) {
            canvas.drawLine(ex - r, ey, ex + r, ey, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND })
            return
        }
        val er = if (isFear) r * 1.25f else r
        fp.color = if (isSil) Color.parseColor("#FACC15") else Color.WHITE
        canvas.drawCircle(ex, ey, er, fp)
        fp.color = irisCol
        canvas.drawCircle(ex + 0.5f, ey, er * 0.62f, fp)
        fp.color = Color.BLACK
        canvas.drawCircle(ex + 0.6f, ey, er * 0.32f, fp)
        fp.color = Color.WHITE
        canvas.drawCircle(ex - er * 0.25f, ey - er * 0.28f, max(1.0f, er * 0.24f), fp)
        if (isAngry && !isSil) {
            canvas.drawLine(ex - er * 1.1f, ey - er * 1.1f, ex + er * 1.1f, ey - er * 0.45f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 2.4f; strokeCap = Paint.Cap.ROUND })
        }
    }
}
