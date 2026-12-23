package com.kathamotion.studio.nativeapp.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared color utilities, tapered limb geometry, seamless two-bone IK limb renderer,
 * dorsal/palmar hand renderer, and footwear renderer used by [CharacterRenderer].
 * Uses thread-local pooled [Paint] and [Path] instances to eliminate hot-path allocations
 * while remaining safe for concurrent preview + export rendering.
 */
internal object CharacterLimbs {

    private class Pool {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val auxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path()
        val rect = RectF()
    }

    private val threadPool = object : ThreadLocal<Pool>() {
        override fun initialValue(): Pool = Pool()
    }

    private fun pool(): Pool = threadPool.get()!!

    fun shadeColor(c: Int, amt: Int): Int {
        val r = (Color.red(c) + amt).coerceIn(0, 255)
        val g = (Color.green(c) + amt).coerceIn(0, 255)
        val b = (Color.blue(c) + amt).coerceIn(0, 255)
        return Color.argb(Color.alpha(c), r, g, b)
    }

    fun alphaColor(c: Int, a: Float): Int =
        Color.argb((a.coerceIn(0f, 1f) * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))

    fun makeLimbGrad(halfW: Float, base: Int, shadow: Int, flipGrad: Boolean = false): Shader = LinearGradient(
        if (flipGrad) halfW else -halfW, 0f, if (flipGrad) -halfW else halfW, 0f,
        intArrayOf(shadow, base, shadeColor(base, 14)),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP
    )

    fun traceTaperedLimb(uTop: Float, uMid: Float, uBot: Float, len: Float, out: Path = Path()): Path {
        out.reset()
        out.moveTo(-uTop * 0.90f, 0f)
        out.cubicTo(-uTop * 0.98f, -uTop * 0.96f, uTop * 0.98f, -uTop * 0.96f, uTop * 0.90f, 0f)
        out.cubicTo(uMid * 1.02f, len * 0.40f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
        out.quadTo(0f, len + uBot * 0.46f, -uBot * 0.88f, len)
        out.cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.02f, len * 0.40f, -uTop * 0.90f, 0f)
        out.close()
        return out
    }

    fun traceTaperedLimbSides(
        uTop: Float,
        uMid: Float,
        uBot: Float,
        len: Float,
        mode: String,
        out: Path = Path()
    ): Path {
        out.reset()
        when (mode) {
            "arm_left" -> {
                // Outer deltoid (-X) wraps smoothly over rounded shoulder top; inner armpit (+X) stops below crease
                out.moveTo(uTop * 0.88f, len * 0.30f)
                out.cubicTo(uMid * 1.00f, len * 0.52f, uBot * 1.06f, len * 0.80f, uBot * 0.88f, len)
                out.quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                out.cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.02f, len * 0.38f, -uTop * 0.90f, 0f)
                out.cubicTo(-uTop * 0.96f, -uTop * 0.62f, -uTop * 0.54f, -uTop * 0.92f, -uTop * 0.04f, -uTop * 0.86f)
            }
            "arm_right" -> {
                // Outer deltoid (+X) wraps smoothly over rounded shoulder top; inner armpit (-X) stops below crease
                out.moveTo(uTop * 0.04f, -uTop * 0.86f)
                out.cubicTo(uTop * 0.54f, -uTop * 0.92f, uTop * 0.96f, -uTop * 0.62f, uTop * 0.90f, 0f)
                out.cubicTo(uMid * 1.02f, len * 0.38f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                out.quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                out.cubicTo(-uBot * 1.06f, len * 0.80f, -uMid * 1.00f, len * 0.52f, -uTop * 0.88f, len * 0.30f)
            }
            "arm_side" -> {
                // Side profile near arm: gentle rounded back-shoulder curve, front armpit tucked seamlessly
                out.moveTo(uTop * 0.86f, len * 0.30f)
                out.cubicTo(uMid * 1.00f, len * 0.54f, uBot * 1.06f, len * 0.80f, uBot * 0.88f, len)
                out.quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                out.cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.02f, len * 0.38f, -uTop * 0.88f, 0f)
                out.cubicTo(-uTop * 0.94f, -uTop * 0.58f, -uTop * 0.56f, -uTop * 0.86f, -uTop * 0.14f, -uTop * 0.82f)
            }
            "sleeve_left" -> {
                // Open-bottom short sleeve: outer deltoid (-X) curved over top, inner stops at armpit
                out.moveTo(uTop * 0.88f, len * 0.46f)
                out.cubicTo(uMid * 1.00f, len * 0.68f, uBot * 1.02f, len * 0.88f, uBot * 0.92f, len)
                out.quadTo(0f, len + 2.2f, -uBot * 0.92f, len)
                out.cubicTo(-uBot * 1.02f, len * 0.82f, -uMid * 1.02f, len * 0.38f, -uTop * 0.90f, 0f)
                out.cubicTo(-uTop * 0.96f, -uTop * 0.62f, -uTop * 0.54f, -uTop * 0.92f, -uTop * 0.04f, -uTop * 0.86f)
            }
            "sleeve_right" -> {
                out.moveTo(uTop * 0.04f, -uTop * 0.86f)
                out.cubicTo(uTop * 0.54f, -uTop * 0.92f, uTop * 0.96f, -uTop * 0.62f, uTop * 0.90f, 0f)
                out.cubicTo(uMid * 1.02f, len * 0.38f, uBot * 1.02f, len * 0.82f, uBot * 0.92f, len)
                out.quadTo(0f, len + 2.2f, -uBot * 0.92f, len)
                out.cubicTo(-uBot * 1.02f, len * 0.88f, -uMid * 1.00f, len * 0.68f, -uTop * 0.88f, len * 0.46f)
            }
            "sleeve_side" -> {
                out.moveTo(uTop * 0.86f, len * 0.46f)
                out.cubicTo(uMid * 1.00f, len * 0.68f, uBot * 1.02f, len * 0.88f, uBot * 0.92f, len)
                out.quadTo(0f, len + 2.2f, -uBot * 0.92f, len)
                out.cubicTo(-uBot * 1.02f, len * 0.82f, -uMid * 1.02f, len * 0.38f, -uTop * 0.88f, 0f)
                out.cubicTo(-uTop * 0.94f, -uTop * 0.58f, -uTop * 0.56f, -uTop * 0.86f, -uTop * 0.14f, -uTop * 0.82f)
            }
            "bare_left" -> {
                out.moveTo(uTop * 0.86f, len * 0.24f)
                out.cubicTo(uMid * 1.00f, len * 0.48f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                out.quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                out.cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.00f, len * 0.44f, -uTop * 0.88f, len * 0.08f)
            }
            "bare_right" -> {
                out.moveTo(uTop * 0.88f, len * 0.08f)
                out.cubicTo(uMid * 1.00f, len * 0.44f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                out.quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                out.cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.00f, len * 0.48f, -uTop * 0.86f, len * 0.24f)
            }
            else -> {
                // Leg / generic open-top: both sides start softly below hip socket
                out.moveTo(uTop * 0.86f, len * 0.12f)
                out.cubicTo(uMid * 1.00f, len * 0.42f, uBot * 1.06f, len * 0.78f, uBot * 0.88f, len)
                out.quadTo(0f, len + uBot * 0.44f, -uBot * 0.88f, len)
                out.cubicTo(-uBot * 1.06f, len * 0.78f, -uMid * 1.00f, len * 0.42f, -uTop * 0.86f, len * 0.12f)
            }
        }
        return out
    }

    fun drawSeamlessTwoBoneLimb(
        canvas: Canvas,
        uTop: Float, uMid: Float, uBot: Float, uLen: Float,
        jOverlap: Float, jAngRad: Float,
        lTop: Float, lMid: Float, lBot: Float, lLen: Float,
        fillBase: Int, fillShadow: Int, rimCol: Int?, ink: Int, lw: Float, openTop: Boolean,
        seamMode: String = if (openTop) "leg" else "closed",
        socketBridgeColor: Int? = null,
        socketBridgeSide: Float = 0f,
        flipGrad: Boolean = false
    ) {
        val p = pool()
        val jY = uLen - jOverlap
        val bendAmt = min(1f, abs(jAngRad) / 1.4f)
        val jRad = max(uBot, lTop) * (0.82f + bendAmt * 0.10f)
        val jDeg = (jAngRad * 180.0 / PI).toFloat()

        // Pass 1: outer silhouette ink stroke
        canvas.save()
        val sp = p.stroke
        sp.style = Paint.Style.STROKE
        sp.color = ink
        sp.alpha = 255
        sp.strokeWidth = lw * 1.85f
        val upperStrokePath = if (seamMode == "closed") traceTaperedLimb(uTop, uMid, uBot, uLen, p.path)
        else traceTaperedLimbSides(uTop, uMid, uBot, uLen, seamMode, p.path)
        canvas.drawPath(upperStrokePath, sp)
        if (lLen > 0f) {
            if (bendAmt > 0.14f) canvas.drawCircle(0f, jY, jRad, sp)
            canvas.translate(0f, jY)
            canvas.rotate(jDeg)
            canvas.drawPath(traceTaperedLimbSides(lTop, lMid, lBot, lLen, "leg", p.path), sp)
        }
        canvas.restore()

        // Pass 2: seamless fabric/skin fill (erases internal joint seams AND torso outline crossing socket)
        canvas.save()
        val fp = p.fill
        fp.style = Paint.Style.FILL
        fp.alpha = 255
        if (socketBridgeColor != null) {
            fp.shader = null
            fp.color = socketBridgeColor
            val shiftX = socketBridgeSide * uTop * 0.34f
            p.rect.set(-uTop * 1.00f + shiftX, -uTop * 0.90f, uTop * 1.00f + shiftX, uTop * 1.58f)
            canvas.drawOval(p.rect, fp)
        }
        fp.color = Color.WHITE
        fp.shader = makeLimbGrad(uTop, fillBase, fillShadow, flipGrad)
        canvas.drawPath(traceTaperedLimb(uTop, uMid, uBot, uLen, p.path), fp)
        if (lLen > 0f) canvas.drawCircle(0f, jY, jRad * 1.01f, fp)
        fp.shader = null
        val rp = p.auxStroke
        if (rimCol != null) {
            rp.style = Paint.Style.STROKE
            rp.color = alphaColor(rimCol, 0.34f)
            rp.strokeWidth = 1.25f
            p.path.reset()
            p.path.moveTo(uTop * 0.62f, uLen * 0.12f)
            p.path.quadTo(uMid * 0.78f, uLen * 0.48f, uBot * 0.66f, uLen * 0.90f)
            canvas.drawPath(p.path, rp)
        }
        if (lLen > 0f) {
            canvas.translate(0f, jY)
            canvas.rotate(jDeg)
            fp.alpha = 255
            fp.color = Color.WHITE
            fp.shader = makeLimbGrad(lTop, fillBase, fillShadow, flipGrad)
            canvas.drawPath(traceTaperedLimb(lTop, lMid, lBot, lLen, p.path), fp)
            fp.shader = null
            if (rimCol != null) {
                rp.color = alphaColor(rimCol, 0.34f)
                rp.strokeWidth = 1.25f
                p.path.reset()
                p.path.moveTo(lTop * 0.62f, lLen * 0.08f)
                p.path.quadTo(lMid * 0.78f, lLen * 0.46f, lBot * 0.66f, lLen * 0.88f)
                canvas.drawPath(p.path, rp)
            }
            // Subtle anatomical joint crease (inner elbow / back of knee) + outer fold tension line
            if (abs(jAngRad) > 0.26f) {
                val side = if (jAngRad > 0f) -1f else 1f
                val creaseAlpha = (0.28f + (abs(jAngRad) - 0.26f).coerceIn(0f, 1f) * 0.24f)
                rp.color = alphaColor(shadeColor(fillBase, -46), creaseAlpha)
                rp.strokeWidth = 1.15f
                p.path.reset()
                p.path.moveTo(side * lTop * 0.72f, -1.2f)
                p.path.quadTo(side * lTop * 0.16f, 2.8f, -side * lTop * 0.22f, 0.4f)
                canvas.drawPath(p.path, rp)
                if (abs(jAngRad) > 0.58f) {
                    rp.color = alphaColor(shadeColor(fillBase, -36), creaseAlpha * 0.62f)
                    rp.strokeWidth = 0.9f
                    p.path.reset()
                    p.path.moveTo(side * lTop * 0.58f, 3.8f)
                    p.path.quadTo(side * lTop * 0.10f, 5.2f, -side * lTop * 0.12f, 3.6f)
                    canvas.drawPath(p.path, rp)
                }
            }
        }
        canvas.restore()
    }

    fun drawHand(
        canvas: Canvas,
        skin: Int,
        skinSh: Int,
        ink: Int,
        isBackLimb: Boolean,
        thumbDir: Float,
        pose: String,
        isBackView: Boolean = false
    ) {
        val pool = pool()
        canvas.save()
        if (thumbDir < 0f) canvas.scale(-1f, 1f)
        val fp = pool.fill
        fp.shader = null
        fp.alpha = 255
        fp.style = Paint.Style.FILL
        fp.color = if (isBackLimb) skinSh else skin
        val sp = pool.stroke
        sp.alpha = 255
        sp.color = ink
        sp.strokeWidth = 1.85f
        val lp = pool.auxStroke
        lp.color = alphaColor(shadeColor(skin, -42), if (isBackView) 0.50f else 0.78f)
        lp.strokeWidth = 1.0f
        val p = pool.path
        val r = pool.rect

        if (isBackView) {
            // Anatomically accurate DORSAL (back-of-hand) view: knuckles face camera, inner thumb tucked cleanly beside index finger
            when (pose) {
                "fist", "hold_grip" -> {
                    p.reset()
                    p.moveTo(-4.6f, -1f); p.cubicTo(-6.2f, 2.5f, -5.8f, 8.8f, -3.6f, 10.6f)
                    p.quadTo(0.2f, 11.8f, 4.0f, 10.4f); p.quadTo(6.2f, 8.2f, 5.4f, 3.0f); p.lineTo(4.4f, -1f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    r.set(-4.2f, 6.2f, -1.6f, 9.2f); canvas.drawArc(r, 200f, 140f, false, lp)
                    r.set(-1.4f, 6.6f, 1.4f, 9.6f); canvas.drawArc(r, 200f, 140f, false, lp)
                    r.set(1.6f, 6.2f, 4.2f, 9.2f); canvas.drawArc(r, 200f, 140f, false, lp)
                }
                "point" -> {
                    p.reset()
                    p.moveTo(-4.2f, -1f); p.cubicTo(-5.8f, 2.8f, -5.2f, 9.2f, -2.4f, 10.4f)
                    p.lineTo(1.2f, 10.4f); p.lineTo(1.8f, 21.0f); p.quadTo(3.2f, 23.0f, 4.5f, 21.0f)
                    p.lineTo(5.0f, 8.2f); p.quadTo(6.4f, 5.2f, 5.6f, 2.2f); p.lineTo(4.2f, -1f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    r.set(-3.4f, 6.5f, -1.0f, 9.0f); canvas.drawArc(r, 200f, 140f, false, lp)
                    r.set(-0.8f, 6.7f, 1.4f, 9.2f); canvas.drawArc(r, 200f, 140f, false, lp)
                }
                "wave" -> {
                    p.reset()
                    p.moveTo(-4.2f, -1f); p.lineTo(-7.2f, 12.8f); p.quadTo(-5.8f, 15.0f, -4.4f, 13.0f)
                    p.lineTo(-3.0f, 9.2f); p.lineTo(-2.6f, 16.8f); p.quadTo(-1.1f, 18.6f, 0.2f, 16.6f)
                    p.lineTo(0.8f, 9.8f); p.lineTo(2.2f, 16.8f); p.quadTo(3.6f, 18.2f, 4.6f, 16.0f)
                    p.lineTo(5.2f, 7.6f); p.quadTo(7.4f, 5.2f, 6.6f, 2.8f); p.lineTo(4.4f, -1f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                }
                "namaste" -> {
                    p.reset()
                    p.moveTo(-3.4f, -1f); p.cubicTo(-4.8f, 5f, -4.0f, 14f, 0.2f, 19.8f)
                    p.cubicTo(4.4f, 14f, 5.2f, 5f, 3.8f, -1f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                }
                else -> {
                    p.reset()
                    p.moveTo(-4.1f, -1f)
                    p.cubicTo(-5.6f, 3.6f, -5.2f, 10.6f, -3.2f, 14.0f)
                    p.quadTo(-1.6f, 15.8f, -0.2f, 14.6f)
                    p.quadTo(1.6f, 16.6f, 3.2f, 14.8f)
                    p.cubicTo(4.8f, 12.6f, 5.6f, 8.6f, 5.8f, 5.6f)
                    p.quadTo(6.8f, 4.0f, 5.0f, 1.8f)
                    p.lineTo(4.1f, -1f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    canvas.drawLine(-2.2f, 10.2f, -2.0f, 13.8f, lp)
                    canvas.drawLine(0.2f, 10.0f, 0.2f, 14.4f, lp)
                    canvas.drawLine(2.6f, 9.8f, 2.5f, 13.8f, lp)
                    lp.strokeWidth = 0.85f
                    r.set(-3.4f, 6.2f, 3.4f, 8.6f); canvas.drawArc(r, 195f, 150f, false, lp)
                }
            }
            canvas.restore()
            return
        }

        when (pose) {
            "fist", "hold_grip" -> {
                p.reset()
                p.moveTo(-4.8f, -1f); p.cubicTo(-6.8f, 3.5f, -6.4f, 11.2f, -3.0f, 12.6f)
                p.quadTo(0.5f, 13.6f, 4.4f, 12.0f); p.quadTo(6.6f, 9.6f, 5.8f, 4.5f); p.lineTo(4.6f, -1f); p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.save(); canvas.translate(if (pose == "hold_grip") 5.2f else 3.0f, 6.2f)
                canvas.rotate(if (pose == "hold_grip") 25f else -14f)
                r.set(-3.6f, -2.3f, 3.6f, 2.3f); canvas.drawOval(r, fp); canvas.drawOval(r, sp)
                canvas.restore()
                canvas.drawLine(-3.2f, 7.6f, -2.8f, 11.8f, lp)
                canvas.drawLine(-0.4f, 8.0f, -0.2f, 12.2f, lp)
                canvas.drawLine(2.2f, 8.0f, 2.2f, 11.6f, lp)
            }
            "point" -> {
                p.reset()
                p.moveTo(-4.4f, -1f); p.cubicTo(-6.2f, 3.5f, -5.8f, 10.5f, -2.5f, 11.8f)
                p.lineTo(1.2f, 11.8f); p.lineTo(1.8f, 22.0f); p.quadTo(3.3f, 24.0f, 4.8f, 22.0f)
                p.lineTo(5.2f, 9.5f); p.quadTo(8.8f, 7.8f, 8.2f, 4.8f); p.quadTo(7.4f, 3.2f, 5.0f, 4.2f); p.lineTo(4.4f, -1f); p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.drawLine(-2.8f, 7.2f, -2.4f, 11.2f, lp)
                canvas.drawLine(-0.4f, 7.4f, -0.2f, 11.2f, lp)
            }
            "palm_up" -> {
                p.reset()
                p.moveTo(-4.4f, -1f); p.cubicTo(-7.2f, 4.5f, -7.8f, 12.0f, -4.2f, 15.6f)
                p.quadTo(0.8f, 17.8f, 6.2f, 14.8f); p.quadTo(9.4f, 11.8f, 8.4f, 7.2f); p.quadTo(7.2f, 4.2f, 5.0f, 4.4f); p.lineTo(4.4f, -1f); p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.drawLine(-1.0f, 11.8f, -0.4f, 15.8f, lp)
                canvas.drawLine(2.4f, 11.4f, 3.2f, 15.2f, lp)
            }
            "wave" -> {
                p.reset()
                p.moveTo(-4.4f, -1f); p.lineTo(-7.8f, 13.5f); p.quadTo(-6.2f, 15.8f, -4.6f, 13.8f)
                p.lineTo(-3.2f, 9.5f); p.lineTo(-2.8f, 17.5f); p.quadTo(-1.2f, 19.2f, 0.2f, 17.2f)
                p.lineTo(0.8f, 10.0f); p.lineTo(2.2f, 17.4f); p.quadTo(3.8f, 18.8f, 4.8f, 16.5f)
                p.lineTo(5.2f, 8.6f); p.quadTo(9.8f, 6.5f, 9.2f, 3.8f); p.quadTo(8.0f, 2.5f, 5.0f, 4.2f); p.lineTo(4.4f, -1f); p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
            }
            "namaste" -> {
                p.reset()
                p.moveTo(-3.4f, -1f); p.cubicTo(-4.8f, 5f, -4.0f, 14f, 0.2f, 19.8f)
                p.cubicTo(4.4f, 14f, 5.2f, 5f, 3.8f, -1f); p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
            }
            else -> {
                p.reset()
                p.moveTo(-4.4f, -1f); p.cubicTo(-6.8f, 4f, -6.2f, 12.2f, -3.5f, 15.5f)
                p.quadTo(-1.2f, 17.6f, 0.6f, 16.2f); p.quadTo(2.8f, 17.0f, 4.2f, 14.8f)
                p.lineTo(5.2f, 9.2f); p.quadTo(8.0f, 7.6f, 7.6f, 5.0f); p.quadTo(6.6f, 3.2f, 4.8f, 4.2f); p.lineTo(4.4f, -1f); p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                canvas.drawLine(-2.2f, 9.5f, -2.0f, 14.8f, lp)
                canvas.drawLine(0.8f, 9.2f, 0.8f, 15.2f, lp)
                canvas.drawLine(3.2f, 9.0f, 3.0f, 13.8f, lp)
            }
        }
        canvas.restore()
    }

    fun drawShoe(canvas: Canvas, shoeCol: Int, ink: Int, isBack: Boolean, view: String, footwear: String, skinCol: Int) {
        val pool = pool()
        val isSym = view == "front" || view == "back"
        val toeX = if (view == "side") 24f else 21f
        val baseFill = if (footwear == "barefoot") (if (isBack) shadeColor(skinCol, -12) else skinCol)
        else (if (isBack) shadeColor(shoeCol, -14) else shoeCol)
        val fp = pool.fill
        fp.shader = null
        fp.alpha = 255
        fp.color = baseFill
        val sp = pool.stroke
        sp.alpha = 255
        sp.color = ink
        sp.strokeWidth = 2.0f
        val p = pool.path
        val r = pool.rect

        when (footwear) {
            "boots" -> {
                p.reset()
                if (isSym) {
                    p.moveTo(-9.5f, -24f); p.lineTo(9.5f, -24f); p.lineTo(10.5f, 13.5f); p.quadTo(0f, 16f, -10.5f, 13.5f)
                } else {
                    p.moveTo(-9.5f, -24f); p.lineTo(7.5f, -24f); p.lineTo(8f, -2f)
                    p.cubicTo(15f, 2f, toeX + 1f, 6f, toeX + 1f, 11f); p.lineTo(toeX - 3f, 15f); p.lineTo(-10f, 15f)
                }
                p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                fp.color = shadeColor(shoeCol, -36)
                canvas.drawRect(-10f, 11.5f, if (isSym) 10f else toeX - 1f, 15.3f, fp)
            }
            "heels" -> {
                p.reset()
                if (isSym) {
                    p.moveTo(-7.5f, -1f); p.lineTo(7.5f, -1f); p.cubicTo(9f, 6f, 8f, 13f, 5f, 14.5f)
                    p.lineTo(-5f, 14.5f); p.cubicTo(-8f, 13f, -9f, 6f, -7.5f, -1f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                    fp.color = skinCol
                    r.set(-4.5f, -2f, 4.5f, 6f); canvas.drawOval(r, fp)
                } else {
                    p.moveTo(-8f, 0f); p.lineTo(-4f, 0f); p.lineTo(4f, 7f); p.quadTo(14f, 7f, toeX + 2f, 11.5f)
                    p.lineTo(toeX - 2f, 14.5f); p.lineTo(2f, 14.5f); p.lineTo(-4f, 7f); p.lineTo(-5f, 14.5f); p.lineTo(-9f, 14.5f); p.close()
                    canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                }
            }
            "sandals" -> {
                fp.color = if (isBack) shadeColor(skinCol, -12) else skinCol
                p.reset()
                if (isSym) {
                    p.moveTo(-8f, -2f); p.lineTo(8f, -2f); p.cubicTo(10f, 5f, 10f, 12f, 6.5f, 13.5f)
                    p.lineTo(-6.5f, 13.5f); p.cubicTo(-10f, 12f, -10f, 5f, -8f, -2f)
                } else {
                    p.moveTo(-8f, -2f); p.lineTo(6f, -2f); p.cubicTo(13f, 2f, toeX - 1f, 6f, toeX, 11f); p.lineTo(-9f, 12f)
                }
                p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                fp.color = shoeCol
                canvas.drawRect(-9.5f, 11.5f, if (isSym) 9f else toeX, 14.7f, fp)
                val stp = pool.auxStroke
                stp.color = shoeCol
                stp.strokeWidth = 2.6f
                if (isSym) {
                    canvas.drawLine(-8f, 2f, 8f, 2f, stp); canvas.drawLine(-7f, 7f, 7f, 7f, stp)
                } else {
                    canvas.drawLine(-6f, 1f, 9f, 10f, stp); canvas.drawLine(4f, 0f, 14f, 10f, stp)
                }
            }
            else -> { // dress_shoes / sneakers / barefoot
                p.reset()
                if (isSym) {
                    p.moveTo(-8.5f, -2f); p.lineTo(8.5f, -2f); p.cubicTo(10.5f, 5f, 10.5f, 12.5f, 7f, 14.5f)
                    p.lineTo(-7f, 14.5f); p.cubicTo(-10.5f, 12.5f, -10.5f, 5f, -8.5f, -2f)
                } else {
                    p.moveTo(-9f, -2f); p.lineTo(6.5f, -2f); p.cubicTo(14f, 2f, toeX, 5.5f, toeX + 1f, 11.5f)
                    p.lineTo(toeX - 2f, 14.5f); p.lineTo(-10f, 14.5f)
                }
                p.close()
                canvas.drawPath(p, fp); canvas.drawPath(p, sp)
                if (footwear == "sneakers") {
                    fp.color = Color.parseColor("#E2E8F0")
                    canvas.drawRect(-9.5f, 11.5f, if (isSym) 9.5f else toeX - 1f, 14.5f, fp)
                }
            }
        }
    }
}
