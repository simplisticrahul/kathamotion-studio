package com.kathamotion.studio.nativeapp.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Mutable per-draw hand-prop state passed as a single object into CharacterRenderer.drawArm
 * so Kotlin doesn't inflate drawArm's static parameter list or allocate Ref$FloatRef wrappers.
 */
class HandPropSpec(
    val kind: String,
    val scale: Float,
    val rotDeg: Float,
    val offX: Float,
    val offY: Float,
    val targetBone: String,
    val upright: Boolean,
    val localT: Float,
    val view: String,
    var motionId: String,
    var torsoRotDeg: Float = 0f,
    var torsoScaleY: Float = 1f
) {
    fun shouldSuppressLegacyChoreProp(boneName: String): Boolean {
        return boneName == targetBone && (kind == "smartphone" || kind == "phone")
    }
}

object HandPropRenderer {

    private fun safeFinite(v: Double, fallback: Double): Float {
        return (if (v.isFinite()) v else fallback).toFloat()
    }

    fun fromJson(
        rig: JSONObject,
        inst: JSONObject,
        beatHandProp: String?,
        localT: Float,
        view: String,
        motionId: String
    ): HandPropSpec? {
        val kind = (beatHandProp ?: inst.optString("hand_prop_override").ifBlank { rig.optString("hand_prop") }).trim()
        if (kind.isEmpty()) return null
        val scale = safeFinite(
            if (inst.has("hand_prop_scale")) inst.optDouble("hand_prop_scale", 1.0)
            else rig.optDouble("hand_prop_scale", 1.0),
            1.0
        ).coerceIn(0.25f, 3.5f)
        val rotDeg = safeFinite(
            if (inst.has("hand_prop_rot")) inst.optDouble("hand_prop_rot", 0.0)
            else rig.optDouble("hand_prop_rot", 0.0),
            0.0
        )
        val offX = safeFinite(
            if (inst.has("hand_prop_x")) inst.optDouble("hand_prop_x", 0.0)
            else rig.optDouble("hand_prop_x", 0.0),
            0.0
        ).coerceIn(-80f, 80f)
        val offY = safeFinite(
            if (inst.has("hand_prop_y")) inst.optDouble("hand_prop_y", 0.0)
            else rig.optDouble("hand_prop_y", 0.0),
            0.0
        ).coerceIn(-80f, 80f)
        val hand = inst.optString("hand_prop_hand").ifBlank { rig.optString("hand_prop_hand", "R") }.uppercase()
        val upright = if (inst.has("hand_prop_upright")) inst.optBoolean("hand_prop_upright", true)
        else rig.optBoolean("hand_prop_upright", true)
        val targetBone = if (hand == "L") "handL" else "handR"
        return HandPropSpec(
            kind = kind,
            scale = scale,
            rotDeg = rotDeg,
            offX = offX,
            offY = offY,
            targetBone = targetBone,
            upright = upright,
            localT = if (localT.isFinite()) localT else 0f,
            view = view,
            motionId = motionId
        )
    }

    fun renderOnHand(
        canvas: Canvas,
        spec: HandPropSpec?,
        boneName: String,
        armScaleY: Float,
        shA: Float,
        elA: Float,
        skin: Int,
        ink: Int,
        thumbDir: Float
    ) {
        if (spec == null || boneName != spec.targetBone) return
        val saveCount = canvas.save()
        try {
            // Anchor directly at the gripping palm center (wrist + 6.8px) instead of above the wrist
            canvas.translate(0f, 6.8f)
            if (spec.upright) {
                if (elA.isFinite()) canvas.rotate(-(elA * 180.0 / PI).toFloat())
                if (armScaleY.isFinite() && armScaleY != 1f && abs(armScaleY) > 0.05f) {
                    canvas.scale(1f, 1f / armScaleY)
                }
                if (shA.isFinite()) canvas.rotate(-(shA * 180.0 / PI).toFloat())
                if (spec.torsoScaleY.isFinite() && spec.torsoScaleY != 1f && abs(spec.torsoScaleY) > 0.05f) {
                    canvas.scale(1f, 1f / spec.torsoScaleY)
                }
                if (spec.torsoRotDeg.isFinite()) canvas.rotate(-spec.torsoRotDeg)
            }
            canvas.translate(spec.offX, spec.offY)
            if (spec.rotDeg.isFinite()) canvas.rotate(spec.rotDeg)
            val sc = if (spec.scale.isFinite()) spec.scale.coerceIn(0.25f, 3.5f) else 1f
            canvas.scale(sc, sc)

            val safeEl = if (elA.isFinite()) elA else 0f
            val isRightHand = boneName == "handR"
            if (spec.kind == "smartphone" || spec.kind == "phone") {
                drawSmartphone(canvas, ink, skin, spec.view, spec.motionId, safeEl, isRightHand, thumbDir)
            } else {
                drawOtherProp(canvas, spec.kind, ink, spec.localT, thumbDir)
            }
        } catch (_: Throwable) {
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    private fun drawSmartphone(
        canvas: Canvas,
        ink: Int,
        skin: Int,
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

        val saveCount = canvas.save()
        canvas.translate(shiftX, shiftY)
        canvas.rotate(autoTilt)

        if (!showBackShell) {
            fp.shader = RadialGradient(
                0f, -2f, 22f,
                Color.argb(68, 56, 189, 248), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(0f, -2f, 22f, fp)
            fp.shader = null
        }

        val body = RectF(-7.2f, -13.8f, 7.2f, 13.8f)
        fp.color = Color.parseColor("#0F172A")
        canvas.drawRoundRect(body, 2.8f, 2.8f, fp)
        val rimP = Paint(sp).apply { color = Color.parseColor("#475569"); strokeWidth = 1.0f }
        canvas.drawRoundRect(RectF(-6.7f, -13.3f, 6.7f, 13.3f), 2.4f, 2.4f, rimP)

        if (showBackShell) {
            fp.shader = LinearGradient(
                -7f, -13f, 7f, 13f,
                Color.parseColor("#334155"), Color.parseColor("#1E293B"), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(-6.3f, -12.9f, 6.3f, 12.9f), 2.2f, 2.2f, fp)
            fp.shader = null
            val island = RectF(-5.1f, -11.5f, 1.3f, -4.6f)
            fp.color = Color.parseColor("#0F172A")
            canvas.drawRoundRect(island, 1.6f, 1.6f, fp)
            canvas.drawRoundRect(island, 1.6f, 1.6f, Paint(sp).apply { strokeWidth = 0.7f; color = Color.parseColor("#64748B") })
            listOf(-3.4f to -9.7f, -3.4f to -6.3f, -0.4f to -8.0f).forEach { (lx, ly) ->
                fp.color = Color.parseColor("#020617"); canvas.drawCircle(lx, ly, 1.35f, fp)
                fp.color = Color.parseColor("#38BDF8"); canvas.drawCircle(lx - 0.3f, ly - 0.3f, 0.42f, fp)
            }
            fp.color = Color.parseColor("#FEF3C7"); canvas.drawCircle(-0.3f, -10.3f, 0.55f, fp)
            fp.color = Color.argb(90, 148, 163, 184); canvas.drawCircle(0f, 1.0f, 1.5f, fp)
        } else {
            val screen = RectF(-5.9f, -12.3f, 5.9f, 12.3f)
            fp.shader = LinearGradient(
                -6f, -12f, 6f, 12f,
                Color.parseColor("#0C4A6E"), Color.parseColor("#38BDF8"), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(screen, 1.9f, 1.9f, fp)
            fp.shader = null
            fp.color = Color.parseColor("#020617")
            canvas.drawRoundRect(RectF(-2.3f, -11.6f, 2.3f, -10.3f), 0.7f, 0.7f, fp)
            fp.color = Color.argb(210, 248, 250, 252)
            canvas.drawRoundRect(RectF(-4.6f, -7.8f, 1.8f, -5.2f), 1.0f, 1.0f, fp)
            fp.color = Color.argb(215, 224, 242, 254)
            canvas.drawRoundRect(RectF(-1.4f, -3.7f, 4.7f, -1.0f), 1.0f, 1.0f, fp)
            fp.color = Color.argb(185, 248, 250, 252)
            canvas.drawRoundRect(RectF(-4.6f, 0.6f, 2.8f, 3.0f), 1.0f, 1.0f, fp)
            fp.color = Color.argb(46, 255, 255, 255)
            canvas.drawPath(Path().apply {
                moveTo(-5.6f, -6.5f); lineTo(5.6f, -11.8f); lineTo(5.6f, -9.2f); lineTo(-5.6f, -3.9f); close()
            }, fp)
            fp.color = Color.argb(210, 255, 255, 255)
            canvas.drawRoundRect(RectF(-2.5f, 10.6f, 2.5f, 11.3f), 0.5f, 0.5f, fp)
        }

        fp.color = Color.parseColor("#475569")
        canvas.drawRect(7.0f, -6.0f, 7.9f, -2.0f, fp)
        canvas.drawRoundRect(body, 2.8f, 2.8f, sp)

        if (!isBack) {
            val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = skin }
            val gripLine = Paint(sp).apply { strokeWidth = 1.15f }
            listOf(2.8f, 6.2f, 9.4f).forEach { fy ->
                val fr = RectF(sideSign * 3.8f - 3.0f, fy - 1.55f, sideSign * 3.8f + 3.0f, fy + 1.55f)
                canvas.drawRoundRect(fr, 1.5f, 1.5f, gripPaint)
                canvas.drawRoundRect(fr, 1.5f, 1.5f, gripLine)
            }
            val th = RectF(-sideSign * 5.2f - 2.4f, 4.6f, -sideSign * 5.2f + 2.4f, 8.6f)
            canvas.drawOval(th, gripPaint)
            canvas.drawOval(th, gripLine)
        }
        canvas.restoreToCount(saveCount)
    }

    private fun drawOtherProp(canvas: Canvas, prop: String, ink: Int, localT: Float, thumbDir: Float) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = ink; strokeWidth = 1.6f
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val sideSign = if (thumbDir >= 0f) 1f else -1f

        when (prop) {
            "flashlight" -> {
                fp.shader = LinearGradient(
                    0f, -5f, 0f, 5f,
                    Color.parseColor("#475569"), Color.parseColor("#1E293B"), Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(RectF(-9f, -4.0f, 16f, 4.0f), 2.0f, 2.0f, fp); fp.shader = null
                canvas.drawRoundRect(RectF(-9f, -4.0f, 16f, 4.0f), 2.0f, 2.0f, sp)
                val head = Path().apply {
                    moveTo(14f, -4.2f); lineTo(22f, -6.5f); lineTo(22f, 6.5f); lineTo(14f, 4.2f); close()
                }
                fp.color = Color.parseColor("#334155"); canvas.drawPath(head, fp); canvas.drawPath(head, sp)
                fp.color = Color.parseColor("#EF4444"); canvas.drawRoundRect(RectF(2f, -5.0f, 6.5f, -3.5f), 0.7f, 0.7f, fp)
                fp.color = Color.parseColor("#FEF9C3"); canvas.drawOval(RectF(20.5f, -5.8f, 23.5f, 5.8f), fp)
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
                canvas.drawArc(RectF(-5.5f, -3.5f, 5.5f, 8.5f), 180f, 180f, false, Paint(sp).apply { color = Color.parseColor("#92400E"); strokeWidth = 2.1f })
                fp.shader = RadialGradient(
                    0f, 19f, 34f * pulse,
                    Color.argb(105, 253, 224, 71), Color.TRANSPARENT, Shader.TileMode.CLAMP
                )
                canvas.drawCircle(0f, 19f, 34f * pulse, fp); fp.shader = null
                fp.color = Color.parseColor("#78350F")
                canvas.drawRoundRect(RectF(-8.5f, 6.5f, 8.5f, 11f), 2.5f, 2.5f, fp); canvas.drawRoundRect(RectF(-8.5f, 6.5f, 8.5f, 11f), 2.5f, 2.5f, sp)
                fp.color = Color.argb(220, 254, 240, 138)
                canvas.drawRoundRect(RectF(-7.2f, 11f, 7.2f, 27f), 2.5f, 2.5f, fp)
                fp.color = Color.parseColor("#F97316")
                canvas.drawOval(RectF(-2.6f, 16f - pulse * 2f, 2.6f, 24f), fp)
                fp.color = Color.parseColor("#FEF9C3")
                canvas.drawOval(RectF(-1.4f, 18.5f - pulse * 1.2f, 1.4f, 23.5f), fp)
                canvas.drawRoundRect(RectF(-7.2f, 11f, 7.2f, 27f), 2.5f, 2.5f, sp)
                canvas.drawLine(-2.5f, 11f, -2.5f, 27f, sp)
                canvas.drawLine(2.5f, 11f, 2.5f, 27f, sp)
                fp.color = Color.parseColor("#78350F")
                canvas.drawRoundRect(RectF(-9f, 26.5f, 9f, 31.5f), 2.2f, 2.2f, fp); canvas.drawRoundRect(RectF(-9f, 26.5f, 9f, 31.5f), 2.2f, 2.2f, sp)
            }
            "chai_cup" -> {
                canvas.drawArc(
                    RectF(if (sideSign > 0) 4.5f else -11.5f, -5.0f, if (sideSign > 0) 11.5f else -4.5f, 5.5f),
                    if (sideSign > 0) -90f else 90f, 180f, false,
                    Paint(sp).apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 2.6f }
                )
                fp.color = Color.parseColor("#F8FAFC")
                val cup = Path().apply {
                    moveTo(-7.2f, -7.5f); lineTo(7.2f, -7.5f); lineTo(5.6f, 8.2f); quadTo(0f, 10f, -5.6f, 8.2f); close()
                }
                canvas.drawPath(cup, fp); canvas.drawPath(cup, sp)
                fp.color = Color.parseColor("#92400E")
                canvas.drawOval(RectF(-6.2f, -8.8f, 6.2f, -5.8f), fp)
                canvas.drawOval(RectF(-6.2f, -8.8f, 6.2f, -5.8f), Paint(sp).apply { strokeWidth = 1.1f })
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
                fp.color = Color.parseColor("#DC2626"); canvas.drawCircle(0f, 0.5f, 2.4f, fp)
                canvas.drawCircle(0f, 0.5f, 2.4f, Paint(sp).apply { strokeWidth = 0.9f })
            }
            "diary", "book" -> {
                val bk = RectF(-10.5f, -14.5f, 10.5f, 13.5f)
                fp.color = if (prop == "book") Color.parseColor("#1E3A8A") else Color.parseColor("#7F1D1D")
                canvas.drawRoundRect(bk, 2.2f, 2.2f, fp)
                fp.color = if (prop == "book") Color.parseColor("#172554") else Color.parseColor("#450A0A")
                canvas.drawRoundRect(RectF(-10.5f, -14.5f, -6.5f, 13.5f), 2.0f, 2.0f, fp)
                fp.color = Color.parseColor("#FEF3C7")
                canvas.drawRect(8.0f, -12.5f, 10.2f, 11.5f, fp)
                fp.color = Color.parseColor("#F59E0B")
                canvas.drawRoundRect(RectF(-3.2f, -7.5f, 5.2f, -4.5f), 0.8f, 0.8f, fp)
                canvas.drawRoundRect(bk, 2.2f, 2.2f, sp)
            }
            "briefcase" -> {
                canvas.drawArc(RectF(-6.5f, -2.5f, 6.5f, 9.5f), 180f, 180f, false, Paint(sp).apply { color = Color.parseColor("#271104"); strokeWidth = 3.0f })
                val box = RectF(-18.5f, 6.5f, 18.5f, 30.5f)
                fp.color = Color.parseColor("#5C2D0C")
                canvas.drawRoundRect(box, 3.8f, 3.8f, fp); canvas.drawRoundRect(box, 3.8f, 3.8f, sp)
                canvas.drawLine(-18.2f, 14.5f, 18.2f, 14.5f, Paint(sp).apply { strokeWidth = 1.4f })
                fp.color = Color.parseColor("#FACC15")
                canvas.drawRoundRect(RectF(-9.5f, 13f, -5.5f, 16.5f), 0.8f, 0.8f, fp)
                canvas.drawRoundRect(RectF(5.5f, 13f, 9.5f, 16.5f), 0.8f, 0.8f, fp)
            }
            "umbrella" -> {
                val shaftP = Paint(sp).apply { color = Color.parseColor("#1E293B"); strokeWidth = 3.0f }
                canvas.drawLine(0f, 10f, 0f, -126f, shaftP)
                canvas.drawArc(RectF(-5.5f, 6f, 5.5f, 16f), 0f, 180f, false, Paint(sp).apply { color = Color.parseColor("#78350F"); strokeWidth = 3.4f })
                val dome = RectF(-74f, -156f, 74f, -98f)
                fp.color = Color.parseColor("#334155")
                canvas.drawArc(dome, 180f, 180f, true, fp)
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
