package com.kathamotion.studio.nativeapp.render

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin core animation math for KathaMotion v4.0.0-native:
 * - Cubic Bezier Speed/Graph Editor easing & Stepped (On 2s / On 3s) frame quantization
 * - Quadratic Bezier Motion Paths with tangent derivative (for curved walks, jump arcs & flights)
 * - Analytical 2-Bone IK Solver (safe reach clamping so knees/elbows never hyper-extend)
 * - Deterministic Squash/Stretch & Secondary Spring Physics (zero frame-order drift during scrubbing/MP4 export)
 * - 8-Viseme Phoneme Lip-Sync Engine (rest, M, F, L, I, E, O, A) for lifelike human & creature speech
 */
object AnimationEnhancers {

    data class BezierCurve(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
        companion object {
            val LINEAR = BezierCurve(0f, 0f, 1f, 1f)
            val EASE_IN_OUT = BezierCurve(0.42f, 0f, 0.58f, 1f)
            val EASE_OUT = BezierCurve(0f, 0f, 0.35f, 1f)
            val FAST_OUT = BezierCurve(0.22f, 1f, 0.36f, 1f)
            val ANTICIPATE = BezierCurve(0.36f, -0.35f, 0.65f, 1f)
            val OVERSHOOT = BezierCurve(0.34f, 1.56f, 0.64f, 1f)
            val SNAP = BezierCurve(0.05f, 0.95f, 0.15f, 1f)

            fun fromPreset(name: String): BezierCurve = when (name) {
                "linear" -> LINEAR
                "ease_out" -> EASE_OUT
                "fast_out", "whip_out" -> FAST_OUT
                "anticipate", "whip_in" -> ANTICIPATE
                "overshoot", "bounce" -> OVERSHOOT
                "snap" -> SNAP
                else -> EASE_IN_OUT
            }

            fun fromShotOrProj(proj: JSONObject?, inst: JSONObject?): BezierCurve? {
                val arr = inst?.optJSONArray("ease_bezier") ?: proj?.optJSONObject("meta")?.optJSONArray("ease_bezier")
                if (arr != null && arr.length() >= 4) {
                    return BezierCurve(
                        arr.optDouble(0, 0.42).toFloat().coerceIn(0f, 1f),
                        arr.optDouble(1, 0.0).toFloat().coerceIn(-0.6f, 1.8f),
                        arr.optDouble(2, 0.58).toFloat().coerceIn(0f, 1f),
                        arr.optDouble(3, 1.0).toFloat().coerceIn(-0.6f, 1.8f)
                    )
                }
                return null
            }
        }
    }

    /** Evaluates cubic Bezier B(u) at parameter u in [0,1] for 1D coordinates with P0=0, P3=1. */
    private fun bezier1D(u: Float, p1: Float, p2: Float): Float {
        val inv = 1f - u
        return 3f * inv * inv * u * p1 + 3f * inv * u * u * p2 + u * u * u
    }

    private fun bezierDeriv1D(u: Float, p1: Float, p2: Float): Float {
        val inv = 1f - u
        return 3f * inv * inv * p1 + 6f * inv * u * (p2 - p1) + 3f * u * u * (1f - p2)
    }

    /** Newton-Raphson solver with bisection fallback for exact cubic-bezier(x1,y1,x2,y2). */
    fun evalCubicBezier(tRaw: Float, curve: BezierCurve): Float {
        val t = tRaw.coerceIn(0f, 1f)
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        if (abs(curve.x1 - curve.y1) < 0.002f && abs(curve.x2 - curve.y2) < 0.002f) return t

        var u = t
        for (i in 0 until 6) {
            val err = bezier1D(u, curve.x1, curve.x2) - t
            if (abs(err) < 0.0005f) break
            val d = bezierDeriv1D(u, curve.x1, curve.x2)
            if (abs(d) < 0.0005f) break
            u = (u - err / d).coerceIn(0f, 1f)
        }
        // Bisection refinement if needed
        var lo = 0f
        var hi = 1f
        var err = bezier1D(u, curve.x1, curve.x2) - t
        if (abs(err) > 0.003f) {
            u = t
            for (i in 0 until 10) {
                err = bezier1D(u, curve.x1, curve.x2) - t
                if (abs(err) < 0.0005f) break
                if (err < 0f) lo = u else hi = u
                u = (lo + hi) * 0.5f
            }
        }
        return bezier1D(u, curve.y1, curve.y2)
    }

    /**
     * Quantizes time to stepped animation cadence ("on 2s" = 12fps, "on 3s" = 8fps)
     * for authentic hand-drawn / anime motion-comic feel.
     */
    fun quantizeTime(t: Float, steppedMode: String?): Float = when (steppedMode) {
        "on_2s", "2s" -> floor(t * 12f) / 12f
        "on_3s", "3s" -> floor(t * 8f) / 8f
        else -> t
    }

    /** Quadratic Bezier motion path evaluation + tangent velocity vector (dx, dy). */
    data class MotionPathSample(val x: Float, val y: Float, val tx: Float, val ty: Float)

    fun hasCurveControlPoint(inst: JSONObject): Boolean {
        return inst.has("path_cx") && inst.has("path_cy")
    }

    fun getPathControlPoint(inst: JSONObject, sx: Float, sy: Float, ex: Float, ey: Float): Pair<Float, Float> {
        val mx = (sx + ex) * 0.5f
        val my = (sy + ey) * 0.5f
        return if (hasCurveControlPoint(inst)) {
            inst.optDouble("path_cx", mx.toDouble()).toFloat() to inst.optDouble("path_cy", my.toDouble()).toFloat()
        } else {
            mx to my
        }
    }

    fun evalMotionPath(
        sx: Float, sy: Float,
        cx: Float, cy: Float,
        ex: Float, ey: Float,
        tRaw: Float
    ): MotionPathSample {
        val t = tRaw.coerceIn(0f, 1f)
        val inv = 1f - t
        val x = inv * inv * sx + 2f * inv * t * cx + t * t * ex
        val y = inv * inv * sy + 2f * inv * t * cy + t * t * ey
        val tx = 2f * inv * (cx - sx) + 2f * t * (ex - cx)
        val ty = 2f * inv * (cy - sy) + 2f * t * (ey - cy)
        return MotionPathSample(x, y, tx, ty)
    }

    /** Analytical 2-Bone Inverse Kinematics solver returning mid-joint (elbow/knee) & clamped end effector. */
    data class IKResult(val midX: Float, val midY: Float, val endX: Float, val endY: Float)

    fun solveTwoBoneIK(
        rootX: Float, rootY: Float,
        targetX: Float, targetY: Float,
        len1: Float, len2: Float,
        bendSign: Float // +1f or -1f controls elbow/knee bend side
    ): IKResult {
        val dx = targetX - rootX
        val dy = targetY - rootY
        val maxReach = max(0.01f, (len1 + len2) * 0.992f)
        val minReach = max(0.01f, abs(len1 - len2) + 0.5f)
        val rawDist = max(0.01f, hypot(dx, dy))
        val dist = rawDist.coerceIn(minReach, maxReach)

        val baseAng = atan2(dy, dx)
        val cosAngle = ((len1 * len1 + dist * dist - len2 * len2) / (2f * len1 * dist)).coerceIn(-1f, 1f)
        val ang1 = baseAng + bendSign * acos(cosAngle)

        val midX = rootX + cos(ang1) * len1
        val midY = rootY + sin(ang1) * len1
        val ux = dx / rawDist
        val uy = dy / rawDist
        val endX = rootX + ux * dist
        val endY = rootY + uy * dist
        return IKResult(midX, midY, endX, endY)
    }

    /** Deterministic Squash & Stretch multipliers based on jump/impact/motion energy. */
    data class SquashState(val scaleX: Float, val scaleY: Float)

    fun computeSquashStretch(
        motId: String,
        walkPhase: Float,
        localT: Float,
        isWalking: Boolean,
        isHorizontalPose: Boolean,
        manualSquash: Float = 0f
    ): SquashState {
        if (isHorizontalPose) return SquashState(1f, 1f)
        val id = motId.lowercase()
        var sq = manualSquash.coerceIn(-0.28f, 0.28f)
        when {
            id.contains("jump") || id.contains("hop") || id.contains("leap") -> {
                val p = sin(localT * 5.2f)
                sq += -p * 0.14f // Stretch rising, squash on landing
            }
            id.contains("fall") || id.contains("land") -> {
                val impact = max(0f, 1f - abs(localT - 0.72f) * 4.5f)
                sq += impact * 0.18f
            }
            id.contains("punch") || id.contains("kick") || id.contains("attack") -> {
                val burst = max(0f, sin(localT * 10f)) * 0.08f
                sq += burst
            }
            id.contains("run") || id.contains("sprint") -> {
                sq += sin(walkPhase * 2f) * 0.045f
            }
            isWalking -> {
                sq += sin(walkPhase * 2f) * 0.022f
            }
        }
        val sy = (1f - sq).coerceIn(0.76f, 1.24f)
        val sx = (1f / sqrt(sy)).coerceIn(0.84f, 1.24f) // Volume preservation!
        return SquashState(sx, sy)
    }

    /** Deterministic follow-through lag (in radians/pixels) for hair, capes, tails, ears & wings. */
    fun computeSecondaryLag(
        vxNorm: Float,
        vyNorm: Float,
        windAmt: Float,
        localT: Float,
        isWalking: Boolean,
        walkPhase: Float
    ): Float {
        val velLag = (-vxNorm * 42f).coerceIn(-18f, 18f)
        val vertLag = (-vyNorm * 14f).coerceIn(-8f, 8f)
        val flutter = sin(localT * (2.6f + windAmt * 1.4f)) * (2.4f + windAmt * 3.8f)
        val stepBounce = if (isWalking) cos(walkPhase) * 3.5f else 0f
        return (velLag + vertLag + flutter + stepBounce).coerceIn(-26f, 26f)
    }

    /** 8-Shape Phoneme / Viseme Lip-Sync descriptor. */
    data class VisemeShape(
        val code: String,      // rest | M | F | L | I | E | O | A
        val openScale: Float,  // vertical mouth openness [0..1]
        val widthScale: Float, // horizontal width multiplier [0.55..1.35]
        val roundness: Float,  // 0 = flat/wide, 1 = circular O/U
        val teethHint: Boolean,
        val lipPress: Boolean
    )

    fun computeViseme(
        ttsText: String,
        prog: Float,
        localT: Float,
        talking: Boolean,
        ampLevel: Float?
    ): VisemeShape {
        val amp = ampLevel?.coerceIn(0f, 1f)
            ?: if (talking) (0.20f + abs(sin(localT * 11.4f) * 0.62f + sin(localT * 5.1f) * 0.38f) * 0.62f) else 0f

        if (!talking || amp < 0.08f) {
            return VisemeShape("rest", 0f, 1f, 0f, teethHint = false, lipPress = false)
        }
        val cleaned = ttsText.lowercase().replace(Regex("[^a-z\\u0900-\\u097f ]"), "").trim()
        if (cleaned.isEmpty()) {
            val code = if (amp > 0.62f) "A" else if (amp > 0.35f) "E" else "O"
            return visemeForCode(code, amp)
        }
        // Pick active character proportional to shot playback progress (speaking window 0.05..0.92)
        val sp = ((prog - 0.04f) / 0.88f).coerceIn(0f, 0.999f)
        val idx = (sp * cleaned.length).toInt().coerceIn(0, cleaned.length - 1)
        val ch = cleaned[idx]
        if (ch == ' ') return VisemeShape("rest", amp * 0.14f, 0.92f, 0f, false, true)

        val code = when (ch) {
            // Labials (closed lips)
            'm', 'b', 'p', 'म', 'ब', 'भ', 'प', 'फ' -> "M"
            // Labiodentals / sibilants
            'f', 'v', 's', 'z', 'c', 'व', 'स', 'श', 'ष', 'ज' -> "F"
            // Alveolar tongue tap
            'l', 'n', 'd', 't', 'r', 'ल', 'न', 'द', 'त', 'र', 'ड', 'ट' -> "L"
            // Narrow smile vowels
            'i', 'y', 'इ', 'ई', 'ि', 'ी' -> "I"
            // Mid wide vowels
            'e', 'ए', 'ऐ', 'े', 'ै' -> "E"
            // Round vowels
            'o', 'u', 'w', 'q', 'ओ', 'औ', 'उ', 'ऊ', 'ो', 'ौ', 'ु', 'ू' -> "O"
            // Open jaw vowels
            'a', 'आ', 'अ', 'ा' -> "A"
            else -> if (amp > 0.58f) "A" else if (amp > 0.32f) "E" else "L"
        }
        return visemeForCode(code, amp)
    }

    private fun visemeForCode(code: String, amp: Float): VisemeShape = when (code) {
        "M" -> VisemeShape("M", (amp * 0.12f).coerceAtMost(0.12f), 0.92f, 0f, teethHint = false, lipPress = true)
        "F" -> VisemeShape("F", (amp * 0.34f).coerceAtLeast(0.16f), 1.05f, 0f, teethHint = true, lipPress = false)
        "L" -> VisemeShape("L", (amp * 0.50f).coerceAtLeast(0.24f), 0.96f, 0.1f, teethHint = true, lipPress = false)
        "I" -> VisemeShape("I", (amp * 0.42f).coerceAtLeast(0.22f), 1.28f, 0f, teethHint = true, lipPress = false)
        "E" -> VisemeShape("E", (amp * 0.62f).coerceAtLeast(0.32f), 1.16f, 0.1f, teethHint = true, lipPress = false)
        "O" -> VisemeShape("O", (amp * 0.72f).coerceAtLeast(0.38f), 0.64f, 0.95f, teethHint = false, lipPress = false)
        "A" -> VisemeShape("A", (amp * 0.96f).coerceAtLeast(0.46f), 1.04f, 0.35f, teethHint = true, lipPress = false)
        else -> VisemeShape("rest", 0f, 1f, 0f, teethHint = false, lipPress = false)
    }

    /** Actor local-space joint handle positions used by Pose Mode overlay & hit testing. */
    val POSE_HANDLES = listOf("head", "handL", "handR", "footL", "footR")

    fun getPoseOverrides(inst: JSONObject): JSONObject = inst.optJSONObject("pose_override") ?: JSONObject()

    fun setPoseHandleOffset(inst: JSONObject, handle: String, dxLocal: Float, dyLocal: Float) {
        val po = inst.optJSONObject("pose_override") ?: JSONObject().also { inst.put("pose_override", it) }
        po.put("${handle}_dx", (dxLocal.coerceIn(-110f, 110f) * 10f).toInt() / 10.0)
        po.put("${handle}_dy", (dyLocal.coerceIn(-120f, 120f) * 10f).toInt() / 10.0)
    }

    fun getPoseHandleOffset(inst: JSONObject, handle: String): Pair<Float, Float> {
        val po = inst.optJSONObject("pose_override") ?: return 0f to 0f
        return po.optDouble("${handle}_dx", 0.0).toFloat() to po.optDouble("${handle}_dy", 0.0).toFloat()
    }

    fun angleDeg(dx: Float, dy: Float): Float = (atan2(dy, dx) * 180f / PI.toFloat())
}
