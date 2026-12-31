package com.kathamotion.studio.nativeapp.render

import android.graphics.Bitmap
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
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class PropPreset(
    val id: String,
    val name: String,
    val icon: String,
    val category: String, // Furniture | Nature | Vehicles | Objects & FX
    val defaultZ: String, // behind | mid | front
    val defaultScale: Double,
    val primary: String,
    val secondary: String
)

object PropCatalog {
    val CATEGORIES = listOf("Furniture", "Nature", "Vehicles", "Objects & FX")

    val ALL: List<PropPreset> = listOf(
        // Furniture (6)
        PropPreset("chair", "Chair", "🪑", "Furniture", "behind", 1.0, "#8B5A2B", "#5C3A1E"),
        PropPreset("bed", "Bed", "🛏", "Furniture", "behind", 1.15, "#CBD5E1", "#7C2D12"),
        PropPreset("table", "Table", "🪵", "Furniture", "behind", 1.05, "#92400E", "#5C3A1E"),
        PropPreset("door", "Door", "🚪", "Furniture", "behind", 1.2, "#78350F", "#F59E0B"),
        PropPreset("window", "Window", "🪟", "Furniture", "behind", 1.0, "#38BDF8", "#78350F"),
        PropPreset("lamp", "Street Lamp", "💡", "Furniture", "behind", 1.15, "#334155", "#FDE047"),

        // Nature (5)
        PropPreset("tree", "Tree", "🌳", "Nature", "behind", 1.35, "#15803D", "#713F12"),
        PropPreset("bush", "Bush", "🌿", "Nature", "front", 0.95, "#166534", "#22C55E"),
        PropPreset("rock", "Rock", "🪨", "Nature", "behind", 0.9, "#64748B", "#475569"),
        PropPreset("cloud", "Cloud", "☁", "Nature", "behind", 1.1, "#F1F5F9", "#CBD5E1"),
        PropPreset("campfire", "Campfire", "🔥", "Nature", "front", 0.85, "#F97316", "#FDE047"),

        // Vehicles (3)
        PropPreset("car", "Car", "🚗", "Vehicles", "behind", 1.25, "#DC2626", "#38BDF8"),
        PropPreset("bike", "Scooter / Bike", "🛵", "Vehicles", "behind", 1.05, "#0284C7", "#1E293B"),
        PropPreset("boat", "Boat", "🛶", "Vehicles", "behind", 1.2, "#92400E", "#FDE68A"),

        // Objects & FX (10)
        PropPreset("sword", "Sword", "⚔", "Objects & FX", "front", 0.85, "#E2E8F0", "#F59E0B"),
        PropPreset("shield", "Shield", "🛡", "Objects & FX", "front", 0.85, "#1D4ED8", "#FACC15"),
        PropPreset("staff", "Magic Staff", "🪄", "Objects & FX", "front", 0.9, "#78350F", "#38BDF8"),
        PropPreset("book", "Book / Letter", "📖", "Objects & FX", "front", 0.72, "#7C2D12", "#FEF3C7"),
        PropPreset("plate_food", "Food Plate", "🍛", "Objects & FX", "front", 0.72, "#E5E7EB", "#EA580C"),
        PropPreset("chai_cup", "Chai Cup", "☕", "Objects & FX", "front", 0.65, "#F8FAFC", "#B45309"),
        PropPreset("lantern", "Lantern", "🏮", "Objects & FX", "front", 0.75, "#DC2626", "#FDE047"),
        PropPreset("phone", "Smartphone", "📱", "Objects & FX", "front", 0.62, "#1E293B", "#38BDF8"),
        PropPreset("umbrella", "Umbrella", "☂", "Objects & FX", "front", 0.95, "#4F46E5", "#94A3B8"),
        PropPreset("gift_box", "Gift Box", "🎁", "Objects & FX", "front", 0.8, "#E11D48", "#FACC15")
    )

    val HAND_PROPS = listOf(
        "", "smartphone", "flashlight", "lantern", "chai_cup", "letter",
        "diary", "book", "briefcase", "umbrella", "sword", "shield",
        "staff", "plate_food", "gift_box"
    )

    private val byId = ALL.associateBy { it.id }
    fun find(id: String): PropPreset? = byId[id.lowercase()]
}

/**
 * Renders Z-sorted draggable stage props, gallery sticker/background image props,
 * per-shot dynamic hand attachments, and Grease-Pencil FX overlay strokes.
 */
object PropsAndFxRenderer {

    private fun shade(c: Int, amt: Int) = CharacterLimbs.shadeColor(c, amt)

    fun drawShotProps(
        canvas: Canvas,
        proj: JSONObject,
        shot: JSONObject,
        zBucket: String, // behind | mid | front
        wf: Float,
        hf: Float,
        localT: Float,
        selectedPropIdx: Int,
        showGizmos: Boolean,
        isPlaying: Boolean,
        getAssetBitmap: (JSONObject, String) -> Bitmap?
    ) {
        val props = shot.optJSONArray("props") ?: return
        val unit = min(wf, hf) / 720f
        for (i in 0 until props.length()) {
            val p = props.optJSONObject(i) ?: continue
            if (p.optBoolean("hidden", false)) continue
            val layer = p.optString("z_layer", "behind").ifBlank { "behind" }
            if (layer != zBucket) continue

            val px = p.optDouble("x", 0.5).toFloat() * wf
            val py = p.optDouble("y", 0.82).toFloat() * hf
            val sc = p.optDouble("scale", 1.0).toFloat().coerceIn(0.2f, 4.0f) * unit
            val rot = p.optDouble("rotation", 0.0).toFloat()
            val flip = if (p.optBoolean("flipX", false)) -1f else 1f
            val alpha = p.optDouble("alpha", 1.0).toFloat().coerceIn(0.05f, 1f)
            val assetKey = p.optString("asset_key")
            val kind = p.optString("kind", "chair")
            val preset = PropCatalog.find(kind)
            val primary = ProjectEngine.parseColorSafe(p.optString("color").ifBlank { preset?.primary ?: "#8B5A2B" }, Color.parseColor("#8B5A2B"))
            val secondary = ProjectEngine.parseColorSafe(p.optString("color2").ifBlank { preset?.secondary ?: "#F59E0B" }, Color.parseColor("#F59E0B"))

            canvas.save()
            canvas.translate(px, py)
            canvas.rotate(rot)
            canvas.scale(sc * flip, sc)

            val layerSave = if (alpha < 0.99f) canvas.saveLayerAlpha(-260f, -260f, 260f, 260f, (alpha * 255).toInt()) else -1

            // Contact shadow for grounded props
            if (kind !in setOf("cloud", "window")) {
                val shP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 0, 0, 0) }
                canvas.drawOval(RectF(-68f, -10f, 68f, 12f), shP)
            }

            if (assetKey.isNotBlank()) {
                val bmp = getAssetBitmap(proj, assetKey)
                if (bmp != null && !bmp.isRecycled) {
                    val maxDim = 220f
                    val ratio = bmp.width.toFloat() / max(1, bmp.height).toFloat()
                    val dw = if (ratio >= 1f) maxDim else maxDim * ratio
                    val dh = if (ratio >= 1f) maxDim / ratio else maxDim
                    canvas.drawBitmap(bmp, null, RectF(-dw * 0.5f, -dh, dw * 0.5f, 0f), Paint(Paint.FILTER_BITMAP_FLAG))
                }
            } else {
                drawPropVector(canvas, kind, primary, secondary, localT)
            }

            if (layerSave >= 0) canvas.restoreToCount(layerSave)

            // Selection gizmo around active prop
            if (!isPlaying && showGizmos && i == selectedPropIdx) {
                val selP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.parseColor("#F59E0B")
                    strokeWidth = 3f
                    pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
                }
                canvas.drawRoundRect(RectF(-76f, -150f, 76f, 16f), 14f, 14f, selP)
            }
            canvas.restore()
        }
    }

    /** Anchored prop rendering for dynamic per-shot hand props (expects origin at palm center, upright space). */
    fun drawHandAttachment(canvas: Canvas, kind: String, localT: Float) {
        if (kind.isBlank()) return
        val preset = PropCatalog.find(kind)
        val primary = preset?.let { Color.parseColor(it.primary) } ?: Color.parseColor("#E2E8F0")
        val secondary = preset?.let { Color.parseColor(it.secondary) } ?: Color.parseColor("#F59E0B")
        canvas.save()
        when (kind) {
            "sword" -> {
                canvas.rotate(28f)
                canvas.scale(0.40f, 0.40f)
                canvas.translate(0f, -2f)
            }
            "staff" -> {
                canvas.rotate(14f)
                canvas.scale(0.42f, 0.42f)
                canvas.translate(0f, 52f)
            }
            "shield" -> {
                canvas.scale(0.44f, 0.44f)
                canvas.translate(0f, 54f)
            }
            "plate_food" -> {
                canvas.scale(0.44f, 0.44f)
                canvas.translate(0f, 2f)
            }
            "gift_box" -> {
                canvas.scale(0.42f, 0.42f)
                canvas.translate(0f, 6f)
            }
            "book" -> {
                canvas.scale(0.38f, 0.38f)
                canvas.translate(0f, 34f)
            }
            "chai_cup" -> {
                canvas.scale(0.40f, 0.40f)
                canvas.translate(0f, 20f)
            }
            "lantern" -> {
                canvas.scale(0.38f, 0.38f)
                canvas.translate(0f, 80f)
            }
            "phone" -> {
                canvas.scale(0.38f, 0.38f)
                canvas.translate(0f, 28f)
            }
            "umbrella" -> {
                canvas.scale(0.50f, 0.50f)
                canvas.translate(0f, 4f)
            }
            else -> {
                canvas.scale(0.36f, 0.36f)
                canvas.translate(0f, 26f)
            }
        }
        drawPropVector(canvas, kind, primary, secondary, localT)
        canvas.restore()
    }

    fun drawPropVector(canvas: Canvas, kind: String, primary: Int, secondary: Int, localT: Float) {
        val ink = Color.parseColor("#0B0D12")
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = ink; strokeWidth = 3.2f
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }

        when (kind) {
            "chair" -> {
                // Backrest + legs + cushioned seat
                fp.color = shade(primary, -18)
                canvas.drawRoundRect(RectF(-38f, -126f, 38f, -54f), 8f, 8f, fp); canvas.drawRoundRect(RectF(-38f, -126f, 38f, -54f), 8f, 8f, sp)
                fp.color = secondary
                canvas.drawRect(RectF(-36f, -52f, -24f, 0f), fp); canvas.drawRect(RectF(-36f, -52f, -24f, 0f), sp)
                canvas.drawRect(RectF(24f, -52f, 36f, 0f), fp); canvas.drawRect(RectF(24f, -52f, 36f, 0f), sp)
                fp.color = primary
                canvas.drawRoundRect(RectF(-44f, -62f, 44f, -44f), 7f, 7f, fp); canvas.drawRoundRect(RectF(-44f, -62f, 44f, -44f), 7f, 7f, sp)
            }
            "bed" -> {
                // Sturdy wooden headboard (LEFT) & footboard (RIGHT) + legs
                fp.color = secondary
                canvas.drawRoundRect(RectF(-132f, -126f, -108f, 0f), 8f, 8f, fp); canvas.drawRoundRect(RectF(-132f, -126f, -108f, 0f), 8f, 8f, sp)
                canvas.drawRoundRect(RectF(108f, -78f, 132f, 0f), 7f, 7f, fp); canvas.drawRoundRect(RectF(108f, -78f, 132f, 0f), 7f, 7f, sp)
                // Bed frame rail
                fp.color = shade(secondary, -10)
                canvas.drawRoundRect(RectF(-112f, -34f, 112f, -16f), 5f, 5f, fp); canvas.drawRoundRect(RectF(-112f, -34f, 112f, -16f), 5f, 5f, sp)
                // Mattress lip
                fp.color = Color.parseColor("#F8FAFC")
                canvas.drawRoundRect(RectF(-110f, -62f, 110f, -30f), 9f, 9f, fp); canvas.drawRoundRect(RectF(-110f, -62f, 110f, -30f), 9f, 9f, sp)
                // Layered plump pillows on LEFT headboard side
                fp.color = Color.parseColor("#E2E8F0")
                canvas.drawRoundRect(RectF(-106f, -84f, -44f, -52f), 13f, 13f, fp); canvas.drawRoundRect(RectF(-106f, -84f, -44f, -52f), 13f, 13f, sp)
                fp.color = Color.WHITE
                canvas.drawRoundRect(RectF(-98f, -80f, -38f, -54f), 12f, 12f, fp); canvas.drawRoundRect(RectF(-98f, -80f, -38f, -54f), 12f, 12f, sp)
                // Folded white top sheet + stitched duvet/blanket
                fp.color = primary
                canvas.drawRoundRect(RectF(-34f, -64f, 108f, -24f), 11f, 11f, fp); canvas.drawRoundRect(RectF(-34f, -64f, 108f, -24f), 11f, 11f, sp)
                fp.color = Color.parseColor("#F1F5F9")
                canvas.drawRoundRect(RectF(-38f, -65f, -18f, -24f), 6f, 6f, fp); canvas.drawRoundRect(RectF(-38f, -65f, -18f, -24f), 6f, 6f, sp)
                val qLine = Paint(sp).apply { strokeWidth = 2.0f; color = shade(primary, -36) }
                canvas.drawLine(14f, -60f, 14f, -28f, qLine)
                canvas.drawLine(60f, -60f, 60f, -28f, qLine)
            }
            "table" -> {
                fp.color = secondary
                canvas.drawRect(RectF(-78f, -74f, -62f, 0f), fp); canvas.drawRect(RectF(-78f, -74f, -62f, 0f), sp)
                canvas.drawRect(RectF(62f, -74f, 78f, 0f), fp); canvas.drawRect(RectF(62f, -74f, 78f, 0f), sp)
                fp.shader = LinearGradient(-95f, -92f, 95f, -72f, shade(primary, 18), shade(primary, -18), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(RectF(-98f, -92f, 98f, -70f), 8f, 8f, fp); fp.shader = null
                canvas.drawRoundRect(RectF(-98f, -92f, 98f, -70f), 8f, 8f, sp)
            }
            "door" -> {
                fp.color = shade(primary, -28)
                canvas.drawRect(RectF(-56f, -196f, 56f, 0f), fp); canvas.drawRect(RectF(-56f, -196f, 56f, 0f), sp)
                fp.color = primary
                canvas.drawRect(RectF(-46f, -186f, 46f, -2f), fp); canvas.drawRect(RectF(-46f, -186f, 46f, -2f), sp)
                fp.color = shade(primary, 15)
                canvas.drawRect(RectF(-32f, -166f, 32f, -106f), fp); canvas.drawRect(RectF(-32f, -166f, 32f, -106f), sp)
                canvas.drawRect(RectF(-32f, -86f, 32f, -24f), fp); canvas.drawRect(RectF(-32f, -86f, 32f, -24f), sp)
                fp.color = secondary
                canvas.drawCircle(28f, -96f, 6.5f, fp); canvas.drawCircle(28f, -96f, 6.5f, sp)
            }
            "window" -> {
                fp.color = secondary
                canvas.drawRoundRect(RectF(-64f, -160f, 64f, -38f), 6f, 6f, fp); canvas.drawRoundRect(RectF(-64f, -160f, 64f, -38f), 6f, 6f, sp)
                fp.shader = LinearGradient(-52f, -148f, 52f, -50f, shade(primary, 24), shade(primary, -24), Shader.TileMode.CLAMP)
                canvas.drawRect(RectF(-52f, -148f, 52f, -50f), fp); fp.shader = null
                canvas.drawLine(0f, -148f, 0f, -50f, sp); canvas.drawLine(-52f, -99f, 52f, -99f, sp)
                canvas.drawRect(RectF(-52f, -148f, 52f, -50f), sp)
            }
            "lamp" -> {
                fp.color = primary
                canvas.drawRect(RectF(-6f, -210f, 6f, 0f), fp); canvas.drawRect(RectF(-6f, -210f, 6f, 0f), sp)
                canvas.drawRoundRect(RectF(-24f, -16f, 24f, 0f), 6f, 6f, fp); canvas.drawRoundRect(RectF(-24f, -16f, 24f, 0f), 6f, 6f, sp)
                val pulse = 0.85f + sin(localT * 3f) * 0.12f
                fp.shader = RadialGradient(0f, -216f, 88f * pulse, Color.argb(145, 253, 224, 71), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, -216f, 88f * pulse, fp); fp.shader = null
                fp.color = secondary
                canvas.drawOval(RectF(-20f, -236f, 20f, -196f), fp); canvas.drawOval(RectF(-20f, -236f, 20f, -196f), sp)
            }
            "tree" -> {
                val sway = sin(localT * 1.4f) * 4f
                fp.color = secondary
                canvas.drawPath(Path().apply { moveTo(-20f, 0f); lineTo(-12f, -110f); lineTo(12f, -110f); lineTo(24f, 0f); close() }, fp)
                canvas.drawPath(Path().apply { moveTo(-20f, 0f); lineTo(-12f, -110f); lineTo(12f, -110f); lineTo(24f, 0f); close() }, sp)
                listOf((-46f + sway to -138f) to 46f, (42f + sway to -136f) to 44f, (sway to -186f) to 62f).forEach { (pos, r) ->
                    fp.color = if (pos.second < -160f) shade(primary, 16) else primary
                    canvas.drawCircle(pos.first, pos.second, r, fp); canvas.drawCircle(pos.first, pos.second, r, sp)
                }
            }
            "bush" -> {
                listOf(-38f to 30f, 38f to 28f, 0f to 38f).forEach { (bx, r) ->
                    fp.color = if (bx == 0f) secondary else primary
                    canvas.drawCircle(bx, -r * 0.72f, r, fp); canvas.drawCircle(bx, -r * 0.72f, r, sp)
                }
            }
            "rock" -> {
                val rp = Path().apply { moveTo(-58f, 0f); lineTo(-46f, -38f); lineTo(-6f, -58f); lineTo(42f, -34f); lineTo(58f, 0f); close() }
                fp.shader = LinearGradient(0f, -58f, 0f, 0f, shade(primary, 18), secondary, Shader.TileMode.CLAMP)
                canvas.drawPath(rp, fp); fp.shader = null; canvas.drawPath(rp, sp)
            }
            "cloud" -> {
                fp.color = primary
                listOf((-42f to -84f) to 28f, (40f to -84f) to 26f, (-10f to -102f) to 36f, (18f to -94f) to 30f).forEach { (pos, r) ->
                    canvas.drawCircle(pos.first, pos.second, r, fp)
                }
            }
            "campfire" -> {
                fp.color = Color.parseColor("#5C3A1E")
                canvas.drawRoundRect(RectF(-44f, -14f, 44f, 2f), 6f, 6f, fp); canvas.drawRoundRect(RectF(-44f, -14f, 44f, 2f), 6f, 6f, sp)
                val fl = sin(localT * 11f) * 8f
                fp.shader = RadialGradient(0f, -40f, 92f, Color.argb(120, 249, 115, 22), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, -40f, 92f, fp); fp.shader = null
                val fOut = Path().apply { moveTo(-28f, -10f); quadTo(-20f, -60f, fl, -92f); quadTo(20f, -60f, 28f, -10f); close() }
                fp.color = primary; canvas.drawPath(fOut, fp)
                val fIn = Path().apply { moveTo(-14f, -12f); quadTo(-8f, -44f, -fl * 0.5f, -62f); quadTo(8f, -44f, 14f, -12f); close() }
                fp.color = secondary; canvas.drawPath(fIn, fp)
            }
            "car" -> {
                fp.color = primary
                canvas.drawRoundRect(RectF(-126f, -68f, 126f, -16f), 16f, 16f, fp); canvas.drawRoundRect(RectF(-126f, -68f, 126f, -16f), 16f, 16f, sp)
                val roof = Path().apply { moveTo(-76f, -68f); lineTo(-46f, -118f); lineTo(48f, -118f); lineTo(80f, -68f); close() }
                canvas.drawPath(roof, fp); canvas.drawPath(roof, sp)
                fp.color = secondary
                val win = Path().apply { moveTo(-60f, -72f); lineTo(-38f, -108f); lineTo(40f, -108f); lineTo(64f, -72f); close() }
                canvas.drawPath(win, fp); canvas.drawPath(win, sp)
                fp.color = Color.parseColor("#FDE047")
                canvas.drawOval(RectF(110f, -54f, 128f, -36f), fp)
                listOf(-76f, 76f).forEach { wx ->
                    fp.color = Color.parseColor("#111827"); canvas.drawCircle(wx, -16f, 26f, fp); canvas.drawCircle(wx, -16f, 26f, sp)
                    fp.color = Color.parseColor("#94A3B8"); canvas.drawCircle(wx, -16f, 11f, fp)
                }
            }
            "bike" -> {
                listOf(-58f, 58f).forEach { wx ->
                    fp.color = secondary; canvas.drawCircle(wx, -24f, 24f, fp); canvas.drawCircle(wx, -24f, 24f, sp)
                    fp.color = Color.parseColor("#94A3B8"); canvas.drawCircle(wx, -24f, 10f, fp)
                }
                fp.color = primary
                canvas.drawRoundRect(RectF(-66f, -66f, 26f, -34f), 14f, 14f, fp); canvas.drawRoundRect(RectF(-66f, -66f, 26f, -34f), 14f, 14f, sp)
                canvas.drawLine(36f, -32f, 22f, -104f, Paint(sp).apply { strokeWidth = 10f; color = primary })
                canvas.drawLine(14f, -104f, 38f, -104f, Paint(sp).apply { strokeWidth = 8f; color = secondary })
                fp.color = Color.parseColor("#FDE047"); canvas.drawCircle(36f, -86f, 8f, fp)
            }
            "boat" -> {
                val hull = Path().apply { moveTo(-124f, -36f); lineTo(-86f, 0f); lineTo(86f, 0f); lineTo(124f, -36f); close() }
                fp.color = primary; canvas.drawPath(hull, fp); canvas.drawPath(hull, sp)
                fp.color = secondary; canvas.drawRect(RectF(-56f, -44f, 56f, -32f), fp); canvas.drawRect(RectF(-56f, -44f, 56f, -32f), sp)
            }
            "sword" -> {
                fp.color = primary
                val blade = Path().apply { moveTo(-10f, -20f); lineTo(0f, -148f); lineTo(10f, -20f); close() }
                canvas.drawPath(blade, fp); canvas.drawPath(blade, sp)
                fp.color = secondary
                canvas.drawRoundRect(RectF(-28f, -24f, 28f, -12f), 5f, 5f, fp); canvas.drawRoundRect(RectF(-28f, -24f, 28f, -12f), 5f, 5f, sp)
                canvas.drawRect(RectF(-7f, -12f, 7f, 18f), fp); canvas.drawRect(RectF(-7f, -12f, 7f, 18f), sp)
            }
            "shield" -> {
                val sh = Path().apply { moveTo(-38f, -104f); lineTo(38f, -104f); lineTo(36f, -52f); quadTo(22f, -12f, 0f, 0f); quadTo(-22f, -12f, -36f, -52f); close() }
                fp.color = primary; canvas.drawPath(sh, fp); canvas.drawPath(sh, sp)
                fp.color = secondary; canvas.drawCircle(0f, -58f, 16f, fp); canvas.drawCircle(0f, -58f, 16f, sp)
            }
            "staff" -> {
                canvas.drawLine(0f, 0f, 0f, -138f, Paint(sp).apply { strokeWidth = 9f; color = primary })
                fp.shader = RadialGradient(0f, -146f, 44f, secondary, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, -146f, 44f, fp); fp.shader = null
                fp.color = secondary; canvas.drawCircle(0f, -146f, 14f, fp); canvas.drawCircle(0f, -146f, 14f, sp)
            }
            "book" -> {
                fp.color = primary
                canvas.drawRoundRect(RectF(-34f, -66f, 34f, -6f), 6f, 6f, fp); canvas.drawRoundRect(RectF(-34f, -66f, 34f, -6f), 6f, 6f, sp)
                fp.color = secondary
                canvas.drawRect(RectF(-26f, -58f, 26f, -14f), fp); canvas.drawLine(0f, -58f, 0f, -14f, sp)
            }
            "plate_food" -> {
                fp.color = primary; canvas.drawOval(RectF(-44f, -20f, 44f, 4f), fp); canvas.drawOval(RectF(-44f, -20f, 44f, 4f), sp)
                fp.color = secondary; canvas.drawOval(RectF(-26f, -24f, 26f, -4f), fp)
                fp.color = Color.parseColor("#22C55E"); canvas.drawCircle(-10f, -14f, 5f, fp)
            }
            "chai_cup" -> {
                fp.color = primary; canvas.drawRoundRect(RectF(-18f, -42f, 18f, -2f), 6f, 6f, fp); canvas.drawRoundRect(RectF(-18f, -42f, 18f, -2f), 6f, 6f, sp)
                canvas.drawArc(RectF(14f, -34f, 30f, -12f), -90f, 180f, false, Paint(sp).apply { color = primary; strokeWidth = 5f })
                fp.color = secondary; canvas.drawOval(RectF(-14f, -42f, 14f, -34f), fp)
                val steamP = Paint(sp).apply { color = Color.argb(120, 255, 255, 255); strokeWidth = 3f }
                val sOff = sin(localT * 4f) * 4f
                canvas.drawPath(Path().apply { moveTo(-5f, -48f); quadTo(-10f + sOff, -62f, -4f, -76f) }, steamP)
                canvas.drawPath(Path().apply { moveTo(6f, -48f); quadTo(10f - sOff, -64f, 4f, -78f) }, steamP)
            }
            "lantern" -> {
                fp.shader = RadialGradient(0f, -46f, 70f, Color.argb(120, 253, 224, 71), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, -46f, 70f, fp); fp.shader = null
                fp.color = primary; canvas.drawOval(RectF(-24f, -72f, 24f, -16f), fp); canvas.drawOval(RectF(-24f, -72f, 24f, -16f), sp)
                fp.color = secondary; canvas.drawRect(RectF(-12f, -80f, 12f, -70f), fp); canvas.drawRect(RectF(-12f, -18f, 12f, -8f), fp)
            }
            "phone" -> {
                fp.color = primary; canvas.drawRoundRect(RectF(-18f, -68f, 18f, 0f), 7f, 7f, fp); canvas.drawRoundRect(RectF(-18f, -68f, 18f, 0f), 7f, 7f, sp)
                fp.color = secondary; canvas.drawRect(RectF(-13f, -60f, 13f, -10f), fp)
            }
            "umbrella" -> {
                canvas.drawLine(0f, 0f, 0f, -110f, Paint(sp).apply { strokeWidth = 6f; color = secondary })
                fp.color = primary
                canvas.drawArc(RectF(-72f, -148f, 72f, -68f), 180f, 180f, true, fp)
                canvas.drawArc(RectF(-72f, -148f, 72f, -68f), 180f, 180f, true, sp)
            }
            "gift_box" -> {
                fp.color = primary; canvas.drawRect(RectF(-34f, -58f, 34f, 0f), fp); canvas.drawRect(RectF(-34f, -58f, 34f, 0f), sp)
                fp.color = secondary; canvas.drawRect(RectF(-7f, -58f, 7f, 0f), fp); canvas.drawRect(RectF(-34f, -34f, 34f, -22f), fp)
                canvas.drawOval(RectF(-22f, -72f, 0f, -56f), fp); canvas.drawOval(RectF(0f, -72f, 22f, -56f), fp)
            }
            else -> {
                fp.color = primary; canvas.drawRoundRect(RectF(-28f, -56f, 28f, 0f), 8f, 8f, fp); canvas.drawRoundRect(RectF(-28f, -56f, 28f, 0f), 8f, 8f, sp)
            }
        }
    }

    /**
     * Renders Grease-Pencil / Hand-Drawn FX overlay strokes on the shot stage!
     * Supports smear lines, glowing sparks, arrows, rough guides & frame-timed visibility.
     */
    fun drawFxStrokes(
        canvas: Canvas,
        shot: JSONObject,
        wf: Float,
        hf: Float,
        prog: Float,
        isPlaying: Boolean
    ) {
        val strokes = shot.optJSONArray("fx_strokes") ?: return
        val unit = min(wf, hf) / 480f
        for (i in 0 until strokes.length()) {
            val st = strokes.optJSONObject(i) ?: continue
            val t0 = st.optDouble("t0", 0.0).toFloat()
            val t1 = st.optDouble("t1", 1.0).toFloat()
            if (isPlaying && (prog < t0 || prog > t1)) continue

            val pts = st.optJSONArray("pts") ?: continue
            if (pts.length() < 2) continue
            val col = ProjectEngine.parseColorSafe(st.optString("color", "#FDE047"), Color.YELLOW)
            val width = st.optDouble("width", 4.0).toFloat() * unit
            val mode = st.optString("mode", "brush")
            val glow = st.optBoolean("glow", false)

            val path = Path()
            var lastX = 0f; var lastY = 0f; var prevX = 0f; var prevY = 0f
            for (pi in 0 until pts.length()) {
                val p = pts.optJSONArray(pi) ?: continue
                val x = p.optDouble(0, 0.0).toFloat() * wf
                val y = p.optDouble(1, 0.0).toFloat() * hf
                if (pi == 0) path.moveTo(x, y) else {
                    val mx = (prevX + x) * 0.5f; val my = (prevY + y) * 0.5f
                    path.quadTo(prevX, prevY, mx, my)
                }
                if (pi == pts.length() - 1) path.lineTo(x, y)
                prevX = lastX; prevY = lastY
                lastX = x; lastY = y
            }

            if (glow || mode == "smear") {
                val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = width * 2.6f
                    color = CharacterLimbs.alphaColor(col, if (mode == "smear") 0.34f else 0.42f)
                    strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, gp)
            }
            val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (mode == "smear") width * 1.4f else width
                color = if (isPlaying) col else CharacterLimbs.alphaColor(col, if (prog in t0..t1) 1f else 0.25f)
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, mp)

            if (mode == "arrow" && pts.length() >= 2) {
                val dx = lastX - prevX; val dy = lastY - prevY
                val len = max(1f, kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat())
                val ux = dx / len; val uy = dy / len
                val ah = max(10f, width * 3.8f)
                val head = Path().apply {
                    moveTo(lastX, lastY)
                    lineTo(lastX - ux * ah - uy * ah * 0.55f, lastY - uy * ah + ux * ah * 0.55f)
                    lineTo(lastX - ux * ah + uy * ah * 0.55f, lastY - uy * ah - ux * ah * 0.55f)
                    close()
                }
                canvas.drawPath(head, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = col })
            }
            if (mode == "spark") {
                val spk = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
                canvas.drawCircle(lastX, lastY, max(3f, width * 1.1f), spk)
            }
        }
    }
}
