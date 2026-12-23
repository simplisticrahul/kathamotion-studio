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

    private fun shadeColor(c: Int, amt: Int): Int {
        val r = (Color.red(c) + amt).coerceIn(0, 255)
        val g = (Color.green(c) + amt).coerceIn(0, 255)
        val b = (Color.blue(c) + amt).coerceIn(0, 255)
        return Color.argb(Color.alpha(c), r, g, b)
    }

    private fun alphaColor(c: Int, a: Float): Int =
        Color.argb((a.coerceIn(0f, 1f) * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))

    private fun makeLimbGrad(halfW: Float, base: Int, shadow: Int): Shader {
        return LinearGradient(
            -halfW, 0f, halfW, 0f,
            intArrayOf(shadow, base, shadeColor(base, 14)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private fun traceTaperedLimb(uTop: Float, uMid: Float, uBot: Float, len: Float): Path {
        return Path().apply {
            moveTo(-uTop * 0.90f, 0f)
            cubicTo(-uTop * 0.98f, -uTop * 0.96f, uTop * 0.98f, -uTop * 0.96f, uTop * 0.90f, 0f)
            cubicTo(uMid * 1.02f, len * 0.40f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
            quadTo(0f, len + uBot * 0.46f, -uBot * 0.88f, len)
            cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.02f, len * 0.40f, -uTop * 0.90f, 0f)
            close()
        }
    }

    private fun traceTaperedLimbSides(uTop: Float, uMid: Float, uBot: Float, len: Float, mode: String): Path {
        return Path().apply {
            when (mode) {
                "arm_left" -> {
                    // Outer deltoid (-X) wraps smoothly over rounded shoulder top; inner armpit (+X) stops below crease
                    moveTo(uTop * 0.88f, len * 0.30f)
                    cubicTo(uMid * 1.00f, len * 0.52f, uBot * 1.06f, len * 0.80f, uBot * 0.88f, len)
                    quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                    cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.02f, len * 0.38f, -uTop * 0.90f, 0f)
                    cubicTo(-uTop * 0.96f, -uTop * 0.62f, -uTop * 0.54f, -uTop * 0.92f, -uTop * 0.04f, -uTop * 0.86f)
                }
                "arm_right" -> {
                    // Outer deltoid (+X) wraps smoothly over rounded shoulder top; inner armpit (-X) stops below crease
                    moveTo(uTop * 0.04f, -uTop * 0.86f)
                    cubicTo(uTop * 0.54f, -uTop * 0.92f, uTop * 0.96f, -uTop * 0.62f, uTop * 0.90f, 0f)
                    cubicTo(uMid * 1.02f, len * 0.38f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                    quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                    cubicTo(-uBot * 1.06f, len * 0.80f, -uMid * 1.00f, len * 0.52f, -uTop * 0.88f, len * 0.30f)
                }
                "arm_side" -> {
                    // Side profile near arm: gentle rounded back-shoulder curve, front armpit tucked seamlessly
                    moveTo(uTop * 0.86f, len * 0.30f)
                    cubicTo(uMid * 1.00f, len * 0.54f, uBot * 1.06f, len * 0.80f, uBot * 0.88f, len)
                    quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                    cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.02f, len * 0.38f, -uTop * 0.88f, 0f)
                    cubicTo(-uTop * 0.94f, -uTop * 0.58f, -uTop * 0.56f, -uTop * 0.86f, -uTop * 0.14f, -uTop * 0.82f)
                }
                "sleeve_left" -> {
                    // Open-bottom short sleeve: outer deltoid (-X) curved over top, inner stops at armpit
                    moveTo(uTop * 0.88f, len * 0.46f)
                    cubicTo(uMid * 1.00f, len * 0.68f, uBot * 1.02f, len * 0.88f, uBot * 0.92f, len)
                    quadTo(0f, len + 2.2f, -uBot * 0.92f, len)
                    cubicTo(-uBot * 1.02f, len * 0.82f, -uMid * 1.02f, len * 0.38f, -uTop * 0.90f, 0f)
                    cubicTo(-uTop * 0.96f, -uTop * 0.62f, -uTop * 0.54f, -uTop * 0.92f, -uTop * 0.04f, -uTop * 0.86f)
                }
                "sleeve_right" -> {
                    moveTo(uTop * 0.04f, -uTop * 0.86f)
                    cubicTo(uTop * 0.54f, -uTop * 0.92f, uTop * 0.96f, -uTop * 0.62f, uTop * 0.90f, 0f)
                    cubicTo(uMid * 1.02f, len * 0.38f, uBot * 1.02f, len * 0.82f, uBot * 0.92f, len)
                    quadTo(0f, len + 2.2f, -uBot * 0.92f, len)
                    cubicTo(-uBot * 1.02f, len * 0.88f, -uMid * 1.00f, len * 0.68f, -uTop * 0.88f, len * 0.46f)
                }
                "sleeve_side" -> {
                    moveTo(uTop * 0.86f, len * 0.46f)
                    cubicTo(uMid * 1.00f, len * 0.68f, uBot * 1.02f, len * 0.88f, uBot * 0.92f, len)
                    quadTo(0f, len + 2.2f, -uBot * 0.92f, len)
                    cubicTo(-uBot * 1.02f, len * 0.82f, -uMid * 1.02f, len * 0.38f, -uTop * 0.88f, 0f)
                    cubicTo(-uTop * 0.94f, -uTop * 0.58f, -uTop * 0.56f, -uTop * 0.86f, -uTop * 0.14f, -uTop * 0.82f)
                }
                "bare_left" -> {
                    // Bare upper arm under a short sleeve: starts below sleeve edge on inner side
                    moveTo(uTop * 0.86f, len * 0.24f)
                    cubicTo(uMid * 1.00f, len * 0.48f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                    quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                    cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.00f, len * 0.44f, -uTop * 0.88f, len * 0.08f)
                }
                "bare_right" -> {
                    moveTo(uTop * 0.88f, len * 0.08f)
                    cubicTo(uMid * 1.00f, len * 0.44f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                    quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                    cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.00f, len * 0.48f, -uTop * 0.86f, len * 0.24f)
                }
                else -> {
                    // Leg / generic open-top: both sides start softly below hip socket
                    moveTo(uTop * 0.86f, len * 0.12f)
                    cubicTo(uMid * 1.00f, len * 0.42f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                    quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                    cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.00f, len * 0.42f, -uTop * 0.86f, len * 0.12f)
                }
            }
        }
    }

    private fun drawSeamlessTwoBoneLimb(
        canvas: Canvas,
        uTop: Float, uMid: Float, uBot: Float, uLen: Float,
        jOverlap: Float, jAngRad: Float,
        lTop: Float, lMid: Float, lBot: Float, lLen: Float,
        fillBase: Int, fillShadow: Int, rimCol: Int?, ink: Int, lw: Float, openTop: Boolean,
        seamMode: String = if (openTop) "leg" else "closed",
        socketBridgeColor: Int? = null,
        socketBridgeSide: Float = 0f
    ) {
        val jY = uLen - jOverlap
        val bendAmt = min(1f, abs(jAngRad) / 1.4f)
        val jRad = max(uBot, lTop) * (0.82f + bendAmt * 0.10f)
        val jDeg = (jAngRad * 180.0 / PI).toFloat()

        // Pass 1: outer silhouette ink stroke
        canvas.save()
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = ink
            strokeWidth = lw * 1.85f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val upperStrokePath = if (seamMode == "closed") traceTaperedLimb(uTop, uMid, uBot, uLen)
            else traceTaperedLimbSides(uTop, uMid, uBot, uLen, seamMode)
        canvas.drawPath(upperStrokePath, sp)
        if (lLen > 0f) {
            if (bendAmt > 0.14f) canvas.drawCircle(0f, jY, jRad, sp)
            canvas.translate(0f, jY)
            canvas.rotate(jDeg)
            canvas.drawPath(traceTaperedLimbSides(lTop, lMid, lBot, lLen, "leg"), sp)
        }
        canvas.restore()

        // Pass 2: seamless fabric fill (erases internal joint seams AND torso outline crossing socket!)
        canvas.save()
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = makeLimbGrad(uTop, fillBase, fillShadow)
        }
        if (socketBridgeColor != null) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = socketBridgeColor
            }
            // Inward-shifted unstroked deltoid pad covers the torso outline crossing behind the shoulder joint
            val shiftX = socketBridgeSide * uTop * 0.34f
            canvas.drawOval(
                RectF(
                    -uTop * 1.00f + shiftX,
                    -uTop * 0.90f,
                    uTop * 1.00f + shiftX,
                    uTop * 1.58f
                ),
                bp
            )
        }
        canvas.drawPath(traceTaperedLimb(uTop, uMid, uBot, uLen), fp)
        if (lLen > 0f) canvas.drawCircle(0f, jY, jRad * 1.01f, fp)
        if (rimCol != null) {
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; color = alphaColor(rimCol, 0.34f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
            }
            val rp1 = Path().apply {
                moveTo(uTop * 0.62f, uLen * 0.12f)
                quadTo(uMid * 0.78f, uLen * 0.48f, uBot * 0.66f, uLen * 0.90f)
            }
            canvas.drawPath(rp1, rp)
        }
        if (lLen > 0f) {
            canvas.translate(0f, jY)
            canvas.rotate(jDeg)
            fp.shader = makeLimbGrad(lTop, fillBase, fillShadow)
            canvas.drawPath(traceTaperedLimb(lTop, lMid, lBot, lLen), fp)
            if (rimCol != null) {
                val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; color = alphaColor(rimCol, 0.34f); strokeWidth = 1.25f; strokeCap = Paint.Cap.ROUND
                }
                val rp2 = Path().apply {
                    moveTo(lTop * 0.62f, lLen * 0.08f)
                    quadTo(lMid * 0.78f, lLen * 0.46f, lBot * 0.66f, lLen * 0.88f)
                }
                canvas.drawPath(rp2, rp)
            }
            if (abs(jAngRad) > 0.32f) {
                val side = if (jAngRad > 0f) -1f else 1f
                val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; color = alphaColor(shadeColor(fillBase, -44), 0.44f); strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND
                }
                val crease = Path().apply {
                    moveTo(side * lTop * 0.72f, -1f)
                    quadTo(side * lTop * 0.18f, 2.5f, -side * lTop * 0.20f, 0.5f)
                }
                canvas.drawPath(crease, cp)
            }
        }
        canvas.restore()
    }

    private fun drawHand(canvas: Canvas, skin: Int, skinSh: Int, ink: Int, isBackLimb: Boolean, thumbDir: Float, pose: String, isBackView: Boolean = false) {
        canvas.save()
        if (thumbDir < 0f) canvas.scale(-1f, 1f)
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = if (isBackLimb) skinSh else skin }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 1.85f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -42), if (isBackView) 0.50f else 0.78f); strokeWidth = 1.0f; strokeCap = Paint.Cap.ROUND }
        if (isBackView) {
            // Anatomically accurate DORSAL (back-of-hand) view: knuckles face camera, inner thumb tucked cleanly beside index finger
            when (pose) {
                "fist", "hold_grip" -> {
                    val p = Path().apply {
                        moveTo(-4.6f, -1f); cubicTo(-6.2f, 2.5f, -5.8f, 8.8f, -3.6f, 10.6f)
                        quadTo(0.2f, 11.8f, 4.0f, 10.4f); quadTo(6.2f, 8.2f, 5.4f, 3.0f); lineTo(4.4f, -1f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    // Subtle knuckle ridge arcs (no front-facing floating oval thumb!)
                    canvas.drawArc(RectF(-4.2f, 6.2f, -1.6f, 9.2f), 200f, 140f, false, lp)
                    canvas.drawArc(RectF(-1.4f, 6.6f, 1.4f, 9.6f), 200f, 140f, false, lp)
                    canvas.drawArc(RectF(1.6f, 6.2f, 4.2f, 9.2f), 200f, 140f, false, lp)
                }
                "point" -> {
                    val p = Path().apply {
                        moveTo(-4.2f, -1f); cubicTo(-5.8f, 2.8f, -5.2f, 9.2f, -2.4f, 10.4f)
                        lineTo(1.2f, 10.4f); lineTo(1.8f, 21.0f); quadTo(3.2f, 23.0f, 4.5f, 21.0f)
                        lineTo(5.0f, 8.2f); quadTo(6.4f, 5.2f, 5.6f, 2.2f); lineTo(4.2f, -1f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    canvas.drawArc(RectF(-3.4f, 6.5f, -1.0f, 9.0f), 200f, 140f, false, lp)
                    canvas.drawArc(RectF(-0.8f, 6.7f, 1.4f, 9.2f), 200f, 140f, false, lp)
                }
                "wave" -> {
                    val p = Path().apply {
                        moveTo(-4.2f, -1f); lineTo(-7.2f, 12.8f); quadTo(-5.8f, 15.0f, -4.4f, 13.0f)
                        lineTo(-3.0f, 9.2f); lineTo(-2.6f, 16.8f); quadTo(-1.1f, 18.6f, 0.2f, 16.6f)
                        lineTo(0.8f, 9.8f); lineTo(2.2f, 16.8f); quadTo(3.6f, 18.2f, 4.6f, 16.0f)
                        lineTo(5.2f, 7.6f); quadTo(7.4f, 5.2f, 6.6f, 2.8f); lineTo(4.4f, -1f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                }
                "namaste" -> {
                    val p = Path().apply {
                        moveTo(-3.4f, -1f); cubicTo(-4.8f, 5f, -4.0f, 14f, 0.2f, 19.8f)
                        cubicTo(4.4f, 14f, 5.2f, 5f, 3.8f, -1f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                }
                else -> { // sleek relaxed back-of-hand (dorsal view: pinky outer -X, tucked thumb inner +X)
                    val p = Path().apply {
                        moveTo(-4.1f, -1f)
                        cubicTo(-5.6f, 3.6f, -5.2f, 10.6f, -3.2f, 14.0f)
                        quadTo(-1.6f, 15.8f, -0.2f, 14.6f)
                        quadTo(1.6f, 16.6f, 3.2f, 14.8f)
                        cubicTo(4.8f, 12.6f, 5.6f, 8.6f, 5.8f, 5.6f)
                        // Subtle tucked inner thumb edge (never protruding out like a backwards palm)
                        quadTo(6.8f, 4.0f, 5.0f, 1.8f)
                        lineTo(4.1f, -1f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    // Delicate dorsal tendon/finger separators near tips only
                    canvas.drawLine(-2.2f, 10.2f, -2.0f, 13.8f, lp)
                    canvas.drawLine(0.2f, 10.0f, 0.2f, 14.4f, lp)
                    canvas.drawLine(2.6f, 9.8f, 2.5f, 13.8f, lp)
                    // Tiny soft knuckle curve hints
                    canvas.drawArc(RectF(-3.4f, 6.2f, 3.4f, 8.6f), 195f, 150f, false, Paint(lp).apply { strokeWidth = 0.85f })
                }
            }
            canvas.restore()
            return
        }
        when (pose) {
            "fist", "hold_grip" -> {
                val p = Path().apply {
                    moveTo(-4.8f, -1f); cubicTo(-6.8f, 3.5f, -6.4f, 11.2f, -3.0f, 12.6f)
                    quadTo(0.5f, 13.6f, 4.4f, 12.0f); quadTo(6.6f, 9.6f, 5.8f, 4.5f); lineTo(4.6f, -1f); close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.save(); canvas.translate(if (pose == "hold_grip") 5.2f else 3.0f, 6.2f)
                canvas.rotate(if (pose == "hold_grip") 25f else -14f)
                canvas.drawOval(RectF(-3.6f, -2.3f, 3.6f, 2.3f), fp); canvas.drawOval(RectF(-3.6f, -2.3f, 3.6f, 2.3f), sp)
                canvas.restore()
                canvas.drawLine(-3.2f, 7.6f, -2.8f, 11.8f, lp)
                canvas.drawLine(-0.4f, 8.0f, -0.2f, 12.2f, lp)
                canvas.drawLine(2.2f, 8.0f, 2.2f, 11.6f, lp)
            }
            "point" -> {
                val p = Path().apply {
                    moveTo(-4.4f, -1f); cubicTo(-6.2f, 3.5f, -5.8f, 10.5f, -2.5f, 11.8f)
                    lineTo(1.2f, 11.8f); lineTo(1.8f, 22.0f); quadTo(3.3f, 24.0f, 4.8f, 22.0f)
                    lineTo(5.2f, 9.5f); quadTo(8.8f, 7.8f, 8.2f, 4.8f); quadTo(7.4f, 3.2f, 5.0f, 4.2f); lineTo(4.4f, -1f); close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.drawLine(-2.8f, 7.2f, -2.4f, 11.2f, lp)
                canvas.drawLine(-0.4f, 7.4f, -0.2f, 11.2f, lp)
            }
            "palm_up" -> {
                val p = Path().apply {
                    moveTo(-4.4f, -1f); cubicTo(-7.2f, 4.5f, -7.8f, 12.0f, -4.2f, 15.6f)
                    quadTo(0.8f, 17.8f, 6.2f, 14.8f); quadTo(9.4f, 11.8f, 8.4f, 7.2f); quadTo(7.2f, 4.2f, 5.0f, 4.4f); lineTo(4.4f, -1f); close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.drawLine(-1.0f, 11.8f, -0.4f, 15.8f, lp)
                canvas.drawLine(2.4f, 11.4f, 3.2f, 15.2f, lp)
            }
            "wave" -> {
                val p = Path().apply {
                    moveTo(-4.4f, -1f); lineTo(-7.8f, 13.5f); quadTo(-6.2f, 15.8f, -4.6f, 13.8f)
                    lineTo(-3.2f, 9.5f); lineTo(-2.8f, 17.5f); quadTo(-1.2f, 19.2f, 0.2f, 17.2f)
                    lineTo(0.8f, 10.0f); lineTo(2.2f, 17.4f); quadTo(3.8f, 18.8f, 4.8f, 16.5f)
                    lineTo(5.2f, 8.6f); quadTo(9.8f, 6.5f, 9.2f, 3.8f); quadTo(8.0f, 2.5f, 5.0f, 4.2f); lineTo(4.4f, -1f); close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
            }
            "namaste" -> {
                val p = Path().apply {
                    moveTo(-3.4f, -1f); cubicTo(-4.8f, 5f, -4.0f, 14f, 0.2f, 19.8f)
                    cubicTo(4.4f, 14f, 5.2f, 5f, 3.8f, -1f); close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
            }
            else -> { // open natural hand
                val p = Path().apply {
                    moveTo(-4.4f, -1f); cubicTo(-6.8f, 4f, -6.2f, 12.2f, -3.5f, 15.5f)
                    quadTo(-1.2f, 17.6f, 0.6f, 16.2f); quadTo(2.8f, 17.0f, 4.2f, 14.8f)
                    lineTo(5.2f, 9.2f); quadTo(8.0f, 7.6f, 7.6f, 5.0f); quadTo(6.6f, 3.2f, 4.8f, 4.2f); lineTo(4.4f, -1f); close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.drawLine(-2.2f, 9.5f, -2.0f, 14.8f, lp)
                canvas.drawLine(0.8f, 9.2f, 0.8f, 15.2f, lp)
                canvas.drawLine(3.2f, 9.0f, 3.0f, 13.8f, lp)
            }
        }
        canvas.restore()
    }

    private fun drawShoe(canvas: Canvas, shoeCol: Int, ink: Int, isBack: Boolean, view: String, footwear: String, skinCol: Int) {
        val isSym = view == "front" || view == "back"
        val toeX = if (view == "side") 24f else 21f
        val baseFill = if (footwear == "barefoot") (if (isBack) shadeColor(skinCol, -12) else skinCol)
        else (if (isBack) shadeColor(shoeCol, -14) else shoeCol)
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = baseFill }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 2.0f; strokeJoin = Paint.Join.ROUND }

        when (footwear) {
            "boots" -> {
                val p = Path().apply {
                    if (isSym) {
                        moveTo(-9.5f, -24f); lineTo(9.5f, -24f); lineTo(10.5f, 13.5f); quadTo(0f, 16f, -10.5f, 13.5f)
                    } else {
                        moveTo(-9.5f, -24f); lineTo(7.5f, -24f); lineTo(8f, -2f)
                        cubicTo(15f, 2f, toeX + 1f, 6f, toeX + 1f, 11f); lineTo(toeX - 3f, 15f); lineTo(-10f, 15f)
                    }
                    close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                fp.color = shadeColor(shoeCol, -36)
                canvas.drawRect(-10f, 11.5f, if (isSym) 10f else toeX - 1f, 15.3f, fp)
            }
            "heels" -> {
                if (isSym) {
                    val p = Path().apply {
                        moveTo(-7.5f, -1f); lineTo(7.5f, -1f); cubicTo(9f, 6f, 8f, 13f, 5f, 14.5f)
                        lineTo(-5f, 14.5f); cubicTo(-8f, 13f, -9f, 6f, -7.5f, -1f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    fp.color = skinCol; canvas.drawOval(RectF(-4.5f, -2f, 4.5f, 6f), fp)
                } else {
                    val p = Path().apply {
                        moveTo(-8f, 0f); lineTo(-4f, 0f); lineTo(4f, 7f); quadTo(14f, 7f, toeX + 2f, 11.5f)
                        lineTo(toeX - 2f, 14.5f); lineTo(2f, 14.5f); lineTo(-4f, 7f); lineTo(-5f, 14.5f); lineTo(-9f, 14.5f); close()
                    }
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                }
            }
            "sandals" -> {
                fp.color = if (isBack) shadeColor(skinCol, -12) else skinCol
                val p = Path().apply {
                    if (isSym) {
                        moveTo(-8f, -2f); lineTo(8f, -2f); cubicTo(10f, 5f, 10f, 12f, 6.5f, 13.5f)
                        lineTo(-6.5f, 13.5f); cubicTo(-10f, 12f, -10f, 5f, -8f, -2f)
                    } else {
                        moveTo(-8f, -2f); lineTo(6f, -2f); cubicTo(13f, 2f, toeX - 1f, 6f, toeX, 11f); lineTo(-9f, 12f)
                    }
                    close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                fp.color = shoeCol
                canvas.drawRect(-9.5f, 11.5f, if (isSym) 9f else toeX, 14.7f, fp)
                val stp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = shoeCol; strokeWidth = 2.6f }
                if (isSym) {
                    canvas.drawLine(-8f, 2f, 8f, 2f, stp); canvas.drawLine(-7f, 7f, 7f, 7f, stp)
                } else {
                    canvas.drawLine(-6f, 1f, 9f, 10f, stp); canvas.drawLine(4f, 0f, 14f, 10f, stp)
                }
            }
            else -> { // dress_shoes / sneakers / barefoot
                val p = Path().apply {
                    if (isSym) {
                        moveTo(-8.5f, -2f); lineTo(8.5f, -2f); cubicTo(10.5f, 5f, 10.5f, 12.5f, 7f, 14.5f)
                        lineTo(-7f, 14.5f); cubicTo(-10.5f, 12.5f, -10.5f, 5f, -8.5f, -2f)
                    } else {
                        moveTo(-9f, -2f); lineTo(6.5f, -2f); cubicTo(14f, 2f, toeX, 5.5f, toeX + 1f, 11.5f)
                        lineTo(toeX - 2f, 14.5f); lineTo(-10f, 14.5f)
                    }
                    close()
                }
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                if (footwear == "sneakers") {
                    fp.color = Color.parseColor("#E2E8F0")
                    canvas.drawRect(-9.5f, 11.5f, if (isSym) 9.5f else toeX - 1f, 14.5f, fp)
                }
            }
        }
    }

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
        freezeAtStart: Boolean = false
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

        val beats = inst.optJSONArray("beats")
        val hasBeats = beats != null && beats.length() > 0
        if (beats != null) {
            for (i in 0 until beats.length()) {
                val b = beats.optJSONObject(i) ?: continue
                val at = b.optDouble("at", 0.0).toFloat()
                if (localT >= at) {
                    prevM = curM; prevE = curE
                    b.optString("motion").takeIf { it.isNotBlank() }?.let { curM = getMot(it) }
                    b.optString("expression").takeIf { it.isNotBlank() }?.let { curE = getEx(it) }
                    b.optString("view").takeIf { it.isNotBlank() }?.let { view = it }
                    if (b.has("talking")) talking = b.optBoolean("talking", talking)
                    b.optString("hand_pose").takeIf { it.isNotBlank() }?.let { handPose = it }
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
        val footwear = rig.optString("footwear", "dress_shoes")
        val outfit = inst.optString("outfit_override").ifBlank { rig.optString("outfit").ifBlank { rig.optString("outfitStyle", "shirt") } }
        val pattern = rig.optString("pattern")
        val hatStyle = rig.optString("hat")
        val mustacheKind = rig.optString("mustacheStyle").ifBlank { rig.optString("mustache") }
        val eyewearKind = rig.optString("eyewear")
        val handPropKind = inst.optString("hand_prop_override").ifBlank { rig.optString("hand_prop") }
        val condition = inst.optString("condition")
        val customHair = rig.optJSONArray("customHair")
        val hasCustomHair = customHair != null && customHair.length() > 0
        val customBackHair = rig.optJSONArray("customBackHair")
        val customFace = rig.optJSONArray("customFace")
        val customOutfit = rig.optJSONArray("customOutfit")
        val hasCustomOutfit = customOutfit != null && customOutfit.length() > 0
        val hStyle = if (hasCustomHair) "custom" else rig.optString("hairStyle", "short_swept")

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
        val moveProg = if (freezeAtStart) 0f else applyEase(prog, inst.optString("ease", "linear"))
        val curX = startX + (endX - startX) * moveProg
        val curY = startY + (endY - startY) * moveProg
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
        val isSitting = posture == "sit" || abs(mot.optDouble("hipL", 0.0).toFloat()) > 0.75f
        val isKneeling = posture == "kneel"
        val wantsWalk = walkMode == "toward" || walkMode == "away" || walkMode == "inplace" || moveDist > 0.015f || scaleDist > 0.05f
        val isWalking = inst.optBoolean("autoWalk", true) && wantsWalk && !isSitting && !isKneeling
        val freq = max(0.5f, mot.optDouble("freq", 2.8).toFloat())
        val ampLegL = mot.optDouble("ampLegL", 0.0).toFloat()
        val ampLegR = mot.optDouble("ampLegR", 0.0).toFloat()
        val hasMotionLegCycle = abs(ampLegL) > 0.08f
        val isFrontBackWalk = (isWalking || hasMotionLegCycle) && (isFront || isBack) && !isSitting && !isKneeling
        val walkSpeed = inst.optDouble("walkSpeed", if (isFrontBackWalk) 6.8 else 7.2).toFloat()
        val walkPhase = if (hasMotionLegCycle) localT * freq else localT * walkSpeed
        val isStepping = (isWalking || hasMotionLegCycle) && !isSitting && !isKneeling
        val walkStride = if (isStepping) sin(walkPhase) else 0f
        val frontStepL = if (isFrontBackWalk) max(0f, sin(walkPhase)) else 0f
        val frontStepR = if (isFrontBackWalk) max(0f, -sin(walkPhase)) else 0f
        val walkSwayX = if (isFrontBackWalk) cos(walkPhase) * 4.2f else 0f
        val walkRoll = if (isFrontBackWalk) cos(walkPhase) * 0.032f else 0f

        var facing = if (inst.optInt("facing", 1) < 0) -1f else 1f
        if (isWalking && inst.optBoolean("autoFace", true) && abs(endX - startX) > 0.02f && !isFront && !isBack) {
            facing = if (endX >= startX) 1f else -1f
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
            isFrontBackWalk -> -abs(sin(walkPhase)) * 9.0f
            isStepping -> abs(walkStride) * 6.5f - 3.2f
            else -> 0f
        }
        val bobAmp = mot.optDouble("bobAmp", 2.0).toFloat()
        val bob = mot.optDouble("bobY", 0.0).toFloat() + sin(localT * freq) * bobAmp + walkBounce
        val shiver = mot.optDouble("shiver", 0.0).toFloat()
        val shiv = if (shiver > 0f) sin(localT * 42f) * shiver * 0.8f else 0f

        val spPose = inst.optString("special_pose")
        val hipShiftY = when {
            spPose == "curled_fetal" -> 64f
            spPose == "crawling_floor" -> 76f
            spPose == "praying_kneel" || posture == "kneel" -> 46f
            spPose == "driving_seat" || posture == "sit" -> 34f
            spPose == "lounging_recline" -> 44f
            else -> 0f
        }

        // Ground contact shadow (shrinks when jumping/falling)
        val shadowLift = max(0f, -bob * 0.015f).coerceAtMost(0.45f)
        val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(((100 * (1f - shadowLift)) * entAlpha).toInt(), 0, 0, 0) }
        canvas.drawOval(RectF(cx - 42f * baseScale * (1f - shadowLift * 0.5f), cy - 8f * baseScale, cx + 42f * baseScale * (1f - shadowLift * 0.5f), cy + 12f * baseScale), shPaint)

        val layerAlpha = if (entAlpha < 0.99f) canvas.saveLayerAlpha(null, (entAlpha * 255).toInt()) else canvas.save()
        canvas.translate(cx + (shiv + walkSwayX) * baseScale, cy)
        canvas.scale(facing * baseScale * mBodyW, baseScale * mHeight)
        if (walkRoll != 0f) canvas.rotate((walkRoll * 180.0 / PI).toFloat())
        when (spPose) {
            "sleeping_bed", "lying_floor" -> canvas.rotate(86f)
            "falling_air" -> canvas.rotate(sin(localT * 3f) * 18f - 32f)
            "crawling_floor" -> canvas.rotate(62f)
            "lounging_recline" -> canvas.rotate(-22f)
            "peeking_corner" -> canvas.rotate(12f)
        }
        val bodyRot = inst.optDouble("body_rot", 0.0).toFloat()
        if (bodyRot != 0f) canvas.rotate(bodyRot)

        // Deterministic blink seed per actor
        var actorSeed = 0
        for (ch in aid) actorSeed = (actorSeed * 31 + ch.code) % 997
        val blinkInt = 2.4f + (actorSeed % 7) * 0.16f
        val blinkOff = 0.75f + (actorSeed % 5) * 0.22f
        val blinkFactor = if (localT > 0.35f) {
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
            // In front/back view, keep legs straight vertically so knees never splay sideways
            kneeLA = 0f
            kneeRA = 0f
            if (hasMotionLegCycle && !isFrontBackWalk && !isSitting && !isKneeling) {
                hipLA = 0f; hipRA = 0f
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
        val torsoWave = animWave(walkPhase + 0.22f, animCurve)
        val torsoOsc = torsoWave * ampTorso + breath * 0.014f + (if (isStepping) cos(walkPhase * 2f) * 0.018f else 0f)
        val liveHeadTilt = mot.optDouble("headTilt", 0.0).toFloat() +
            animWave(walkPhase - 0.35f, animCurve) * ampHead -
            torsoOsc * 0.32f +
            breath * 0.016f +
            (if (talking) (sin(localT * 4.6f + actorSeed) * 0.032f + sin(localT * 2.2f + actorSeed) * 0.020f) else 0f)

        canvas.save()
        canvas.translate(0f, -112f + hipShiftY + bob + breathBob)
        val torsoLeanDeg = ((mot.optDouble("torsoLean", 0.0).toFloat() + torsoOsc) * 180.0 / PI).toFloat()
        canvas.rotate(torsoLeanDeg)

        val atts = rig.optJSONArray("attachments")
        val ampArmL = mot.optDouble("ampArmL", 0.025).toFloat()
        val ampArmR = mot.optDouble("ampArmR", 0.03).toFloat()
        val ampElbowL = mot.optDouble("ampElbowL", ampArmL * 0.55).toFloat()
        val ampElbowR = mot.optDouble("ampElbowR", ampArmR * 0.55).toFloat()
        val walkArmSwing = if (isStepping && !hasMotionLegCycle) walkStride * 0.36f else 0f
        val speakGest = if (talking && !isStepping && abs(ampArmR) < 0.14f) {
            (sin(localT * 4.1f + actorSeed) * 0.085f + sin(localT * 1.85f + actorSeed * 0.3f) * 0.048f)
        } else 0f
        val armWaveL = animWave(walkPhase, animCurve)
        val elWaveL = animWave(walkPhase - elbowLag, animCurve)
        val armWaveR = animWave(walkPhase + phaseOffsetR, animCurve)
        val elWaveR = animWave(walkPhase + phaseOffsetR - elbowLag, animCurve)
        // Subtle organic shoulder breathing lift even on calm poses
        val shBreath = if (isStepping) 0f else breath * 0.018f
        val rawShL = mot.optDouble("shoulderL", 0.18).toFloat() + armWaveL * ampArmL - walkArmSwing + shBreath
        val rawElL = mot.optDouble("elbowL", -0.24).toFloat() + elWaveL * ampElbowL - abs(walkArmSwing) * 0.28f - breath * 0.015f
        val rawShR = mot.optDouble("shoulderR", 0.22).toFloat() + armWaveR * ampArmR + walkArmSwing - speakGest * 0.7f - shBreath
        val rawElR = mot.optDouble("elbowR", -0.42).toFloat() + elWaveR * ampElbowR - abs(walkArmSwing) * 0.28f - speakGest * 1.15f + breath * 0.015f

        val armAnchorX = shW * 0.74f
        val armAnchorY = -88f

        fun drawArm(ox: Float, oy: Float, shA: Float, elA: Float, boneName: String, isBackLimb: Boolean, thumbDir: Float) {
            val baseGarment = if (outfit == "saree") shadeColor(primary, -16) else primary
            val slv = if (isBackLimb) shadeColor(baseGarment, -18) else baseGarment
            val slvSh = shadeColor(slv, -12)
            // Match torso's left-to-right gradient (+10 left -> -22 right) so shoulder blends invisibly
            val bridgeBase = if (isSide) baseGarment else if (ox < 0f) shadeColor(baseGarment, 6) else shadeColor(baseGarment, -16)
            val isShortSleeve = outfit == "dress" || outfit == "saree" || outfit == "lehenga" || outfit == "tank_top" || outfit == "polo_tee"
            val armSeam = if (isBackLimb) "closed" else if (isSide) "arm_side" else if (ox < 0f) "arm_left" else "arm_right"
            val sleeveSeam = if (isBackLimb) "closed" else if (isSide) "sleeve_side" else if (ox < 0f) "sleeve_left" else "sleeve_right"
            val bareSeam = if (isBackLimb) "leg" else if (isSide) "leg" else if (ox < 0f) "bare_left" else "bare_right"
            val bridgeSide = if (isSide) 0.35f else if (ox < 0f) 1f else -1f
            canvas.save()
            canvas.translate(ox, oy)
            canvas.rotate((shA * 180.0 / PI).toFloat())
            if (isShortSleeve) {
                val skinBase = if (isBackLimb) skinSh else skin
                val slvLen = if (outfit == "saree") 25f else if (outfit == "tank_top") 0f else 29f
                drawSeamlessTwoBoneLimb(
                    canvas,
                    6.6f * armScale, 5.9f * armScale, 5.0f * armScale, 45f, 2f, elA,
                    5.1f * armScale, 4.8f * armScale, 3.8f * armScale, 41f,
                    skinBase, skinDeep, if (isBackLimb) null else rimCol, ink, 1.8f, true,
                    seamMode = if (slvLen > 0f) bareSeam else armSeam,
                    socketBridgeColor = if (slvLen == 0f && !isBackLimb) skinBase else null,
                    socketBridgeSide = bridgeSide
                )
                if (slvLen > 0f) {
                    drawSeamlessTwoBoneLimb(
                        canvas,
                        7.4f * armScale, 6.8f * armScale, 5.9f * armScale, slvLen, 0f, 0f,
                        0f, 0f, 0f, 0f,
                        if (isBackLimb) slv else bridgeBase, slvSh, if (isBackLimb) null else rimCol, ink, 1.9f, true,
                        seamMode = sleeveSeam,
                        socketBridgeColor = if (!isBackLimb) bridgeBase else null,
                        socketBridgeSide = bridgeSide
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
                    socketBridgeColor = if (!isBackLimb) bridgeBase else null,
                    socketBridgeSide = bridgeSide
                )
                // Subtle natural underarm cloth crease (only on near/visible arm, never cutting across shoulder)
                if (!isBackLimb && !isSil) {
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
            if (boneName == "handR" && handPropKind.isNotBlank() && !isSil) {
                drawHandProp(canvas, handPropKind, ink)
            }
            if (atts != null) {
                for (i in 0 until atts.length()) {
                    val a = atts.optJSONObject(i) ?: continue
                    if (a.optString("bone") == boneName) drawVectorItem(canvas, a)
                }
            }
            canvas.restore()
        }

        // Far arm behind torso (3/4 & side)
        if (isSide) {
            drawArm(2.0f, -84.5f, rawShL, rawElL, "handL", true, -1f)
        } else if (!isFront && !isBack) {
            val farSh = if (isWalking || hasMotionLegCycle) (-walkStride * 0.30f - 0.12f)
                else if (rawShL < -0.15f) rawShL
                else -max(0.14f, abs(rawShL) * 0.60f + 0.10f)
            val farEl = if (isWalking || hasMotionLegCycle) (-0.22f - max(0f, walkStride) * 0.20f)
                else min(-0.14f, rawElL * 0.70f)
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

        // Detailed outfit overlays
        if (!isBack && !isSil) {
            drawOutfitDetails(canvas, outfit, shW, waistW, hipW, hemW, hemY, primary, secondary, accent, skin, skinSh, ink, isFront)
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

        // Back view: render both rounded seamless arms before head/hair so long hair drapes over shoulders naturally
        if (isBack) {
            val bShL = if (rawShL < -0.15f) rawShL else max(0.08f, abs(rawShL) * 0.48f)
            val bShR = if (rawShR < -0.15f) rawShR else -max(0.08f, abs(rawShR) * 0.48f)
            val bElL = if (isStepping) (-0.06f + max(0f, walkStride) * 0.08f) else (-0.05f + (rawElL * 0.12f).coerceIn(-0.10f, 0.06f))
            val bElR = if (isStepping) (0.06f - max(0f, -walkStride) * 0.08f) else (0.05f - (rawElR * 0.12f).coerceIn(-0.10f, 0.06f))
            drawArm(-armAnchorX, armAnchorY, bShL, bElL, "handL", false, 1f)
            drawArm(armAnchorX, armAnchorY, bShR, bElR, "handR", false, -1f)
        }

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
        val talkOpen = if (talking) (0.18f + abs(sin(localT * 13.5f)) * 0.58f) else 0f
        val mOpen = max(talkOpen, expr.optDouble("mouthOpen", 0.0).toFloat().coerceIn(0f, 1f))
        val mW = 10.5f * expr.optDouble("mouthWidth", 1.0).toFloat() * mMouthW
        val beardKind = rig.optString("beardStyle").ifBlank { rig.optString("facialHair") }

        if (isBack) {
            drawBackHead(canvas, isFem, isSil, isLineless, skinSh, hairCol, hairHi, primary, accent, hStyle, sway, ink, fillP)
        } else if (isSide) {
            drawSideHead(
                canvas, isFem, isSil, isNoir, isLineless, skin, skinSh, skinDeep, skinLine, ink,
                irisCol, pupilCol, eyeCol, lipCol, hairCol, expr, eyeOpen, pupilSc, mOpen, mCurve,
                beardKind, mEyeSize, localT
            )
        } else {
            drawFrontOr34Head(
                canvas, isFront, isFem, build, faceShape, mJaw, isSil, isNoir, isMotionComic, isLineless,
                skin, skinSh, skinDeep, skinLine, ink, rimCol, rimSide, irisCol, pupilCol, eyeCol, lipCol, hairCol,
                expr, eyeOpen, squint, lidAng, pupilSc, bTilt, bLift, bArch, smirk, mOpen, mCurve, mW,
                mEyeSize, mEyeSpace, mNoseSize, beardKind, localT, gazeX, gazeY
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
            val fShL = if (rawShL < -0.15f) rawShL else max(0.08f, abs(rawShL) * 0.52f)
            val fShR = if (rawShR < -0.15f) rawShR else -max(0.08f, abs(rawShR) * 0.52f)
            val fElL = if (rawShL < -0.15f) rawElL else if (isStepping) (-0.18f + max(0f, walkStride) * 0.14f) else max(-0.32f, rawElL * 0.42f)
            val fElR = if (rawShR < -0.15f) -rawElR else if (isStepping) (0.18f - max(0f, -walkStride) * 0.14f) else min(0.32f, -rawElR * 0.42f)
            drawArm(-armAnchorX, armAnchorY, fShL, fElL, "handL", false, 1f)
            drawArm(armAnchorX, armAnchorY, fShR, fElR, "handR", false, -1f)
        }

        canvas.restore() // torso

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

    private fun drawOutfitDetails(
        canvas: Canvas, outfit: String, shW: Float, waistW: Float, hipW: Float, hemW: Float, hemY: Float,
        primary: Int, secondary: Int, accent: Int, skin: Int, skinSh: Int, ink: Int, isFront: Boolean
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

                // Patli center-front vertical pleats
                val pleatX0 = floatArrayOf(-8.5f, -4.2f, 0.2f, 4.6f, 8.8f)
                pleatX0.forEachIndexed { pi, tx ->
                    val bx = tx * 1.48f
                    fp.color = alphaColor(if (pi % 2 == 0) silkLight else shadeColor(primary, -16), 0.30f)
                    canvas.drawPath(Path().apply { moveTo(tx, -30f); lineTo(tx + 4f, -30f); lineTo(bx + 5.6f, hemY - 12f); lineTo(bx, hemY - 12f); close() }, fp)
                    zp.color = alphaColor(silkFold, 0.78f); zp.strokeWidth = 1.25f
                    canvas.drawPath(Path().apply { moveTo(tx, -30f); quadTo((tx + bx) * 0.5f + 0.6f, (hemY - 42f) * 0.45f, bx, hemY - 10f) }, zp)
                }

                // Double Gold Zari bottom hem border + diamond motifs
                fp.color = zari
                canvas.drawPath(Path().apply {
                    moveTo(-hemW + 1f, hemY - 13f); quadTo(0f, hemY - 5f, hemW - 1f, hemY - 13f)
                    lineTo(hemW, hemY - 1f); quadTo(0f, hemY + 7f, -hemW, hemY - 1f); close()
                }, fp)
                fp.color = Color.parseColor("#FEF08A")
                var dx = -hemW + 8f
                while (dx <= hemW - 8f) {
                    val arcY = hemY - 7f + (1f - (dx / max(1f, hemW)).pow(2)) * 7.5f
                    canvas.drawPath(Path().apply { moveTo(dx, arcY - 2.2f); lineTo(dx + 2.4f, arcY); lineTo(dx, arcY + 2.2f); lineTo(dx - 2.4f, arcY); close() }, fp)
                    dx += 9.5f
                }

                // Curved diagonal pleated pallu + drop shadow + double gold zari borders
                fp.color = Color.argb(70, 10, 12, 18)
                canvas.drawPath(Path().apply {
                    moveTo(-shW + 19f, -94f); cubicTo(-4f, -70f, waistW * 0.55f, -50f, waistW + 2f, -26f)
                    lineTo(waistW - 4f, -22f); cubicTo(waistW * 0.42f, -44f, -8f, -64f, -shW + 15f, -90f); close()
                }, fp)
                fp.shader = LinearGradient(-shW + 2f, -96f, waistW, -22f, intArrayOf(silkLight, primary, shadeColor(primary, -12)), null, Shader.TileMode.CLAMP)
                val pallu = Path().apply {
                    moveTo(-shW + 1f, -95f); lineTo(-shW + 18f, -96f)
                    cubicTo(-5f, -72f, waistW * 0.52f, -52f, waistW + 2f, -31f)
                    lineTo(waistW + 3f, -15f)
                    cubicTo(waistW * 0.15f, -24f, -waistW * 0.65f, -44f, -shW + 1f, -76f); close()
                }
                canvas.drawPath(pallu, fp); fp.shader = null
                canvas.drawPath(pallu, Paint(sp).apply { strokeWidth = 1.65f })
                zp.color = zari; zp.strokeWidth = 3.2f
                val borderP = Path().apply {
                    moveTo(-shW + 17f, -95f); cubicTo(-5f, -71f, waistW * 0.52f, -51f, waistW + 1f, -30f)
                    moveTo(-shW + 2f, -77f); cubicTo(-waistW * 0.62f, -45f, waistW * 0.15f, -25f, waistW + 2f, -16f)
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
                val dup = Path().apply {
                    moveTo(-shW + 3f, -95f); lineTo(-shW + 15f, -95f)
                    cubicTo(-12f, -52f, 12f, -52f, shW - 15f, -95f); lineTo(shW - 3f, -95f)
                    cubicTo(18f, -32f, -18f, -32f, -shW + 3f, -95f); close()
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
        hStyle: String, sway: Float, ink: Int, fillP: Paint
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
            fillP.shader = null; fillP.color = skinSh
            listOf(-33.4f to -22.2f, 22.2f to 33.4f).forEach { (l, r) ->
                canvas.drawOval(RectF(l, -5.5f, r, 13.5f), fillP)
                if (!isLineless) canvas.drawOval(RectF(l, -5.5f, r, 13.5f), sp)
                if (!isSil) {
                    val mx = (l + r) * 0.5f
                    canvas.drawArc(RectF(mx - 3f, -2f, mx + 3f, 9f), 90f, 180f, false, innerEarP)
                }
            }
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

    private fun drawFrontOr34Head(
        canvas: Canvas, isFront: Boolean, isFem: Boolean, build: String, faceShape: String, mJaw: Float,
        isSil: Boolean, isNoir: Boolean, isMotionComic: Boolean, isLineless: Boolean,
        skin: Int, skinSh: Int, skinDeep: Int, skinLine: Int, ink: Int, rimCol: Int?, rimSide: String,
        irisCol: Int, pupilCol: Int, eyeCol: Int, lipCol: Int, hairCol: Int,
        expr: JSONObject, eyeOpen: Float, squint: Float, lidAng: Float, pupilSc: Float,
        bTilt: Float, bLift: Float, bArch: Float, smirk: Float, mOpen: Float, mCurve: Float, mW: Float,
        mEyeSize: Float, mEyeSpace: Float, mNoseSize: Float, beardKind: String, localT: Float,
        gazeX: Float = 0f, gazeY: Float = 0f
    ) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = skinLine; strokeWidth = if (isLineless) 0f else 1.7f }

        // Ears with refined inner helix contour
        fp.color = skinSh
        val earLn = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -44), 0.55f); strokeWidth = 1.15f; strokeCap = Paint.Cap.ROUND }
        canvas.drawOval(RectF(-32.2f, -5.0f, -22.2f, 12.6f), fp)
        if (!isLineless) canvas.drawOval(RectF(-32.2f, -5.0f, -22.2f, 12.6f), sp)
        if (!isSil) canvas.drawArc(RectF(-29.8f, -1.8f, -24.8f, 8.6f), 115f, 175f, false, earLn)
        if (isFront) {
            canvas.drawOval(RectF(22.2f, -5.0f, 32.2f, 12.6f), fp)
            if (!isLineless) canvas.drawOval(RectF(22.2f, -5.0f, 32.2f, 12.6f), sp)
            if (!isSil) canvas.drawArc(RectF(24.8f, -1.8f, 29.8f, 8.6f), 250f, 175f, false, earLn)
        }

        // Sculpted oval / V-line / square portrait head silhouette (sleeker attractive 3/4 taper!)
        val baseJawW = if (isFem) 20.8f else if (build == "broad") 25.4f else 23.6f
        val jawW = (when (faceShape) { "square_strong" -> baseJawW + 1.5f; "sharp_angular" -> baseJawW - 2.0f; "soft_round" -> baseJawW + 1.0f; else -> baseJawW }) * mJaw
        val chinY = (when (faceShape) { "sharp_angular" -> 39.0f; "soft_round" -> 35.8f; else -> if (isFem) 36.8f else 37.8f }) + (mJaw - 1f) * 6.0f
        val chinW = (when (faceShape) { "sharp_angular" -> 8.2f; "square_strong" -> 12.2f; else -> if (isFem) 8.6f else 10.6f }) * mJaw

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
            // Subtle warm nose-tip highlight & lower lip cushion glow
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

        // Expressive almond eyes + multi-stop iris + winged lashes + brows
        val eOff = (mEyeSpace - 1f) * 10.5f
        if (isFront) {
            drawExpressiveEye(canvas, -11.8f - eOff, -2.5f, 7.8f * mEyeSize, 5.9f * mEyeSize, -1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY)
            drawExpressiveEye(canvas, 11.8f + eOff, -2.5f, 7.8f * mEyeSize, 5.9f * mEyeSize, 1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY)
            drawBrow(canvas, -12f - eOff, -13.5f, 15.5f * (0.65f + 0.35f * mEyeSize), -1f, isFem, hairCol, bLift, bTilt, bArch, smirk)
            drawBrow(canvas, 12f + eOff, -13.5f, 15.5f * (0.65f + 0.35f * mEyeSize), 1f, isFem, hairCol, bLift, bTilt, bArch, smirk)
        } else {
            drawExpressiveEye(canvas, -8.5f - eOff * 0.85f, -2.5f, 8.2f * mEyeSize, 5.9f * mEyeSize, -1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY)
            drawExpressiveEye(canvas, 14.2f + eOff * 0.85f, -2.5f, 7.4f * mEyeSize, 5.9f * mEyeSize, 1f, isFem, isSil, eyeOpen, squint, lidAng, pupilSc, skin, skinDeep, ink, eyeCol, irisCol, pupilCol, gazeX, gazeY)
            drawBrow(canvas, -9f - eOff * 0.85f, -13.5f, 16f * (0.65f + 0.35f * mEyeSize), -1f, isFem, hairCol, bLift, bTilt, bArch, smirk)
            drawBrow(canvas, 14f + eOff * 0.85f, -13.5f, 14.5f * (0.65f + 0.35f * mEyeSize), 1f, isFem, hairCol, bLift, bTilt, bArch, smirk)
        }

        // Sculpted comic_ink nose
        if (!isSil) {
            canvas.save()
            val ncx = if (isFront) 0f else 4.2f
            canvas.translate(ncx, 6.2f); canvas.scale(mNoseSize, mNoseSize); canvas.translate(-ncx, -6.2f)
            fp.color = alphaColor(skinSh, 0.52f)
            val np = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND }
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
            canvas.restore()
        }

        // Sculpted cupid's bow lips & talking mouth
        val mx = if (isFront) 0f else 3.5f
        val my = 20.5f
        if (mOpen > 0.14f) {
            val oh = 3.5f + mOpen * 9.5f
            val cornerY = my - mCurve * 3.8f
            val mp = Path().apply {
                moveTo(mx - mW, cornerY)
                quadTo(mx, my - oh * 0.42f - mCurve * 1.5f, mx + mW, cornerY - smirk * 3.2f)
                quadTo(mx, my + oh + mCurve * 2.5f, mx - mW, cornerY); close()
            }
            fp.color = Color.parseColor("#3A1016"); canvas.drawPath(mp, fp)
            canvas.save(); canvas.clipPath(mp)
            if (expr.optBoolean("teeth", false) || mOpen > 0.34f) {
                fp.color = Color.parseColor("#F8FAFC")
                canvas.drawRect(mx - mW, my - oh * 0.5f, mx + mW, my - oh * 0.5f + max(3.2f, oh * 0.42f), fp)
            }
            fp.color = Color.parseColor("#A83848")
            canvas.drawOval(RectF(mx - mW * 0.65f, my + oh * 0.4f, mx + mW * 0.65f, my + oh * 1.3f), fp)
            canvas.restore()
            canvas.drawPath(mp, Paint(sp).apply { color = ink; strokeWidth = 1.7f })
        } else {
            val cL = my - mCurve * 4.2f
            val cR = my - mCurve * 4.2f - smirk * 4.5f
            val midY = my + mCurve * 2.0f
            val lipW = mW * (if (isFem) 0.92f else 0.96f)
            // Upper cupid's bow
            fp.color = alphaColor(if (isFem) shadeColor(lipCol, -4) else shadeColor(skin, -16), if (isFem) 0.92f else 0.55f)
            canvas.drawPath(Path().apply {
                moveTo(mx - lipW, cL); quadTo(mx - lipW * 0.32f, midY - (if (isFem) 3.5f else 2.6f), mx, midY - 1.7f)
                quadTo(mx + lipW * 0.32f, midY - (if (isFem) 3.5f else 2.6f), mx + lipW, cR); quadTo(mx, midY + 0.4f, mx - lipW, cL); close()
            }, fp)
            // Lower lip
            fp.color = alphaColor(if (isFem) shadeColor(lipCol, 12) else lipCol, if (isFem) 0.94f else 0.62f)
            canvas.drawPath(Path().apply {
                moveTo(mx - lipW * 0.78f, cL + 0.4f); quadTo(mx, midY + (if (isFem) 5.2f else 4.2f), mx + lipW * 0.78f, cR + 0.4f)
                quadTo(mx, midY + 0.2f, mx - lipW * 0.78f, cL + 0.4f); close()
            }, fp)
            val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = shadeColor(lipCol, -42); strokeWidth = 1.35f; strokeCap = Paint.Cap.ROUND }
            canvas.drawPath(Path().apply { moveTo(mx - lipW, cL); quadTo(mx, midY + 0.5f, mx + lipW, cR) }, lp)
            lp.color = Color.argb(122, 255, 255, 255); lp.strokeWidth = 1.15f
            canvas.drawPath(Path().apply { moveTo(mx - 2.8f, midY + 2.4f); quadTo(mx, midY + 2.9f, mx + 2.6f, midY + 2.4f) }, lp)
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
        canvas: Canvas, ex: Float, ey: Float, ew: Float, eh: Float, sideSign: Float,
        isFem: Boolean, isSil: Boolean, eyeOpen: Float, squint: Float, lidAng: Float, pupilSc: Float,
        skin: Int, skinDeep: Int, ink: Int, eyeCol: Int, irisCol: Int, pupilCol: Int,
        gazeX: Float = 0f, gazeY: Float = 0f
    ) {
        val openH = max(0.8f, eh * eyeOpen * (1f - squint * 0.42f))
        canvas.save(); canvas.translate(ex, ey)
        if (eyeOpen < 0.18f) {
            val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 2.1f; strokeCap = Paint.Cap.ROUND }
            canvas.drawPath(Path().apply { moveTo(-ew, 0.5f); quadTo(0f, 3.2f, ew, 0.5f) }, lp)
            canvas.restore(); return
        }
        val tiltSharp = lidAng * 2.6f
        val eyePath = Path().apply {
            moveTo(-ew, 0.5f)
            cubicTo(-ew * 0.5f, -openH * 1.1f - tiltSharp, ew * 0.55f, -openH * 1.1f + tiltSharp, ew, 0.3f)
            quadTo(0f, openH * 0.85f, -ew, 0.5f); close()
        }
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = if (isSil) ink else eyeCol }
        canvas.drawPath(eyePath, fp)
        canvas.save(); canvas.clipPath(eyePath)
        val irisR = min(ew * 0.60f, eh * 0.95f) * (if (isFem) 1.04f else 0.98f)
        val gx = gazeX.coerceIn(-ew * 0.36f, ew * 0.36f)
        val gy = gazeY.coerceIn(-eh * 0.28f, eh * 0.28f)
        canvas.save(); canvas.translate(gx, gy)
        // Multi-stop luminous iris + limbal ring
        fp.shader = RadialGradient(0f, irisR * 0.18f, irisR, intArrayOf(shadeColor(irisCol, 34), irisCol, shadeColor(irisCol, -36), shadeColor(irisCol, -58)), floatArrayOf(0f, 0.62f, 0.88f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, -0.15f, irisR, fp); fp.shader = null
        // Lower iris bounce crescent
        fp.color = alphaColor(shadeColor(irisCol, 52), 0.42f)
        canvas.drawArc(RectF(-irisR * 0.48f, irisR * 0.32f - irisR * 0.48f, irisR * 0.48f, irisR * 0.32f + irisR * 0.48f), 10f, 160f, true, fp)
        // Pupil
        fp.color = pupilCol
        canvas.drawCircle(0f, -0.15f, irisR * 0.46f * max(0.74f, pupilSc), fp)
        // Crisp primary & secondary catchlights
        fp.color = Color.WHITE
        canvas.drawCircle(-irisR * 0.32f, -irisR * 0.30f, max(1.0f, irisR * 0.25f), fp)
        fp.color = Color.argb(200, 255, 255, 255)
        canvas.drawCircle(irisR * 0.28f, irisR * 0.26f, max(0.65f, irisR * 0.13f), fp)
        canvas.restore()
        // Upper lid shadow over top of iris
        fp.color = Color.argb(42, 18, 22, 36)
        canvas.drawOval(RectF(-ew * 1.1f, -openH * 1.47f, ew * 1.1f, -openH * 0.43f), fp)
        canvas.restore()

        // Sculpted tapered upper lash line (delicate wing sweep for feminine eyes!)
        fp.color = ink
        val outX = if (sideSign == 1f) ew + (if (isFem) 2.6f else 0.7f) else -ew - (if (isFem) 2.6f else 0.7f)
        val inX = if (sideSign == 1f) -ew else ew
        val lashH = if (isFem) 2.4f else 1.7f
        canvas.drawPath(Path().apply {
            moveTo(inX, 0.5f)
            cubicTo(inX * 0.5f, -openH * 1.15f - lashH, outX * 0.55f, -openH * 1.15f - lashH * 1.15f, outX, (if (isFem) -1.4f else 0.1f) + tiltSharp)
            cubicTo(outX * 0.55f, -openH * 1.02f, inX * 0.5f, -openH * 1.02f, inX, 0.6f); close()
        }, fp)
        // Waterline
        val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = alphaColor(shadeColor(skin, -44), 0.65f); strokeWidth = 0.85f }
        canvas.drawPath(Path().apply { moveTo(-ew * 0.72f, 0.9f); quadTo(0f, openH * 0.84f, ew * 0.75f, 0.6f) }, wp)
        canvas.restore()
    }

    private fun drawBrow(canvas: Canvas, bx: Float, by: Float, bw: Float, sideSign: Float, isFem: Boolean, hairCol: Int, bLift: Float, bTilt: Float, bArch: Float, smirk: Float) {
        val innerY = by - bLift * 5.2f - bTilt * 4.5f
        val outerY = by - bLift * 3.5f + bTilt * 3.8f - (if (sideSign == 1f) smirk * 3.5f else 0f)
        val midY = (innerY + outerY) * 0.5f - bArch * 4.5f
        val thick = if (isFem) 2.0f else 3.0f
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = hairCol }
        val p = Path().apply {
            if (sideSign < 0f) {
                moveTo(bx + bw * 0.5f, innerY - thick * 0.5f)
                quadTo(bx, midY - thick * 0.55f, bx - bw * 0.55f, outerY)
                quadTo(bx, midY + thick * 0.45f, bx + bw * 0.5f, innerY + thick * 0.55f)
            } else {
                moveTo(bx - bw * 0.5f, innerY - thick * 0.5f)
                quadTo(bx, midY - thick * 0.55f, bx + bw * 0.55f, outerY)
                quadTo(bx, midY + thick * 0.45f, bx - bw * 0.5f, innerY + thick * 0.55f)
            }
            close()
        }
        canvas.drawPath(p, fp)
    }

    private fun drawSideHead(
        canvas: Canvas, isFem: Boolean, isSil: Boolean, isNoir: Boolean, isLineless: Boolean,
        skin: Int, skinSh: Int, skinDeep: Int, skinLine: Int, ink: Int,
        irisCol: Int, pupilCol: Int, eyeCol: Int, lipCol: Int, hairCol: Int,
        expr: JSONObject, eyeOpen: Float, pupilSc: Float, mOpen: Float, mCurve: Float,
        beardKind: String, mEyeSize: Float, localT: Float
    ) {
        val jawOpenPx = mOpen * 5.2f
        val noseTipX = if (isFem) 28.2f else 29.8f
        val noseTipY = if (isFem) 5.8f else 6.4f
        val chinX = if (isFem) 21.8f else 23.8f
        val chinY = (if (isFem) 33.0f else 34.2f) + jawOpenPx * 0.45f
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = skinLine; strokeWidth = if (isLineless) 0f else 1.7f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }

        val p = Path().apply {
            moveTo(-2f, -37.5f)
            cubicTo(13.5f, -37.5f, 22.8f, -25.5f, 22.6f, -11.5f)
            quadTo(23.2f, -7.0f, 21.8f, -2.5f)
            quadTo(25.2f, 2.0f, noseTipX, noseTipY)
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
            // Warm side cheek blush & under-jaw shadow
            fp.shader = RadialGradient(12f, 9f, 11f, Color.argb(if (isFem) 78 else 36, 238, 104, 120), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawCircle(12f, 9f, 11f, fp); fp.shader = null
            canvas.restore()
        }
        if (!isLineless) canvas.drawPath(p, sp)

        // Side-profile wedge eye with winged lash & brow
        val ex = 16.0f; val ey = -2.4f
        val eH = 4.9f * mEyeSize * max(0.06f, eyeOpen)
        if (eyeOpen > 0.16f) {
            val ep = Path().apply {
                moveTo(ex - 4.8f, ey + 0.5f); quadTo(ex + 0.6f, ey - eH, ex + 4.2f, ey - eH * 0.45f)
                quadTo(ex + 4.6f, ey + eH * 0.45f, ex + 3.6f, ey + eH * 0.72f); quadTo(ex - 0.6f, ey + eH * 0.65f, ex - 4.8f, ey + 0.5f); close()
            }
            fp.color = if (isSil) ink else eyeCol; canvas.drawPath(ep, fp)
            canvas.save(); canvas.clipPath(ep)
            fp.color = irisCol; canvas.drawOval(RectF(ex, ey - 3.9f * mEyeSize, ex + 4.6f * mEyeSize, ey + 3.9f * mEyeSize), fp)
            fp.color = pupilCol; canvas.drawCircle(ex + 2.7f, ey, 1.5f * mEyeSize * pupilSc, fp)
            fp.color = Color.WHITE; canvas.drawCircle(ex + 2.9f, ey - 1.5f, 1.15f, fp)
            canvas.restore()
            canvas.drawPath(Path().apply { moveTo(ex - (if (isFem) 6.2f else 4.8f), ey - (if (isFem) 0.9f else -0.3f)); quadTo(ex + 0.6f, ey - eH - 0.8f, ex + 4.5f, ey - eH * 0.35f) }, Paint(sp).apply { color = ink; strokeWidth = if (isFem) 2.4f else 2.0f })
        } else {
            canvas.drawPath(Path().apply { moveTo(ex - 4.6f, ey + 0.6f); quadTo(ex + 0.4f, ey + 2.2f, ex + 4.2f, ey + 0.4f) }, Paint(sp).apply { color = ink; strokeWidth = 2.0f })
        }
        // Tapered side-profile eyebrow
        val browLift = expr.optDouble("browLift", 0.0).toFloat() * 4f
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = hairCol }
        canvas.drawPath(Path().apply {
            moveTo(9.5f, -10.5f - browLift); quadTo(16.5f, -14.2f - browLift, 23.0f, -11.2f - browLift)
            quadTo(16.5f, -11.8f - browLift, 9.5f, -8.8f - browLift); close()
        }, bp)

        // Refined ear with inner helix
        fp.color = skinSh
        canvas.drawOval(RectF(-12.2f, -3.5f, -1.2f, 13.8f), fp)
        if (!isLineless) canvas.drawOval(RectF(-12.2f, -3.5f, -1.2f, 13.8f), sp)
        if (!isSil) {
            canvas.drawArc(RectF(-9.8f, 0f, -3.4f, 10f), 110f, 190f, false, Paint(sp).apply { color = alphaColor(shadeColor(skin, -42), 0.58f); strokeWidth = 1.2f })
        }
        // Soft sculpted side lip contour + subtle gloss
        if (!isSil && !isNoir && mOpen <= 0.14f) {
            fp.color = alphaColor(lipCol, if (isFem) 0.90f else 0.58f)
            canvas.drawPath(Path().apply {
                moveTo(23.6f, 16.8f); quadTo(20.6f, 14.5f, 18.8f, 16.6f); quadTo(21.4f, 20.5f, 23.8f, 17.8f); close()
            }, fp)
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

    private fun drawHandProp(canvas: Canvas, prop: String, ink: Int) {
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = 1.6f }
        when (prop) {
            "smartphone" -> {
                fp.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(-5f, -4f, 7f, 18f), 2.5f, 2.5f, fp); canvas.drawRoundRect(RectF(-5f, -4f, 7f, 18f), 2.5f, 2.5f, sp)
                fp.color = Color.parseColor("#38BDF8"); canvas.drawRect(-3f, -1f, 5f, 14f, fp)
            }
            "flashlight" -> {
                fp.color = Color.parseColor("#334155")
                canvas.drawRect(-4f, -2f, 22f, 6f, fp); canvas.drawRect(-4f, -2f, 22f, 6f, sp)
                fp.color = Color.argb(95, 254, 240, 138)
                canvas.drawPath(Path().apply { moveTo(22f, -2f); lineTo(90f, -34f); lineTo(90f, 38f); lineTo(22f, 6f); close() }, fp)
            }
            "lantern" -> {
                fp.color = Color.parseColor("#B45309"); canvas.drawRect(-8f, 8f, 8f, 28f, fp)
                fp.color = Color.argb(190, 253, 224, 71); canvas.drawCircle(0f, 18f, 8f, fp)
                fp.color = Color.argb(55, 253, 224, 71); canvas.drawCircle(0f, 18f, 28f, fp)
            }
            "chai_cup" -> {
                fp.color = Color.parseColor("#E2E8F0")
                canvas.drawRoundRect(RectF(-6f, 2f, 6f, 16f), 2f, 2f, fp); canvas.drawRoundRect(RectF(-6f, 2f, 6f, 16f), 2f, 2f, sp)
                fp.color = Color.parseColor("#92400E"); canvas.drawRect(-4.5f, 3.5f, 4.5f, 7f, fp)
            }
            "letter" -> {
                fp.color = Color.parseColor("#FEF3C7")
                canvas.drawRect(-10f, 2f, 14f, 18f, fp); canvas.drawRect(-10f, 2f, 14f, 18f, sp)
                canvas.drawLine(-10f, 2f, 2f, 11f, sp); canvas.drawLine(14f, 2f, 2f, 11f, sp)
            }
            "diary" -> {
                fp.color = Color.parseColor("#7F1D1D")
                canvas.drawRoundRect(RectF(-10f, 0f, 12f, 26f), 2f, 2f, fp); canvas.drawRoundRect(RectF(-10f, 0f, 12f, 26f), 2f, 2f, sp)
            }
            "briefcase" -> {
                fp.color = Color.parseColor("#451A03")
                canvas.drawRoundRect(RectF(-18f, 10f, 18f, 34f), 4f, 4f, fp); canvas.drawRoundRect(RectF(-18f, 10f, 18f, 34f), 4f, 4f, sp)
                canvas.drawRect(-6f, 6f, 6f, 10f, sp)
            }
            "umbrella" -> {
                sp.color = Color.parseColor("#1E293B"); sp.strokeWidth = 3.0f
                canvas.drawLine(0f, 14f, 0f, -120f, sp)
                fp.color = Color.parseColor("#334155")
                canvas.drawArc(RectF(-72f, -144f, 72f, -92f), 180f, 180f, true, fp)
                canvas.drawArc(RectF(-72f, -144f, 72f, -92f), 180f, 180f, true, Paint(sp).apply { strokeWidth = 2.0f })
            }
        }
    }
}
