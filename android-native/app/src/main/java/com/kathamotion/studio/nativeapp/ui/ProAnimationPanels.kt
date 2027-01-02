package com.kathamotion.studio.nativeapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kathamotion.studio.nativeapp.render.AnimationEnhancers
import com.kathamotion.studio.nativeapp.render.PropCatalog
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive Cubic Bezier Speed / Graph Curve Editor + Stepped Timing (Smooth / On 2s / On 3s).
 */
@Composable
fun GraphCurveEditorCard(vm: StudioViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val meta = vm.proj.optJSONObject("meta")
    val bez = meta?.optJSONArray("ease_bezier")
    var x1 by remember(rev) { mutableFloatStateOf(bez?.optDouble(0, 0.42)?.toFloat() ?: 0.42f) }
    var y1 by remember(rev) { mutableFloatStateOf(bez?.optDouble(1, 0.0)?.toFloat() ?: 0.0f) }
    var x2 by remember(rev) { mutableFloatStateOf(bez?.optDouble(2, 0.58)?.toFloat() ?: 0.58f) }
    var y2 by remember(rev) { mutableFloatStateOf(bez?.optDouble(3, 1.0)?.toFloat() ?: 1.0f) }
    var dragWhich by remember { mutableStateOf(0) } // 1 = P1, 2 = P2
    val stepped = meta?.optString("stepped_mode").orEmpty()

    InspectorCard(
        title = "Graph Speed Curve & Timing",
        trailing = {
            Text(
                String.format(Locale.US, "(%.2f,%.2f,%.2f,%.2f)", x1, y1, x2, y2),
                color = KmColors.Accent2, fontSize = 8.5.sp, fontFamily = FontFamily.Monospace
            )
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(KmColors.InputBg)
                    .border(1.dp, KmColors.Border, RoundedCornerShape(8.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { off ->
                                val pad = 16f
                                val gw = max(1f, size.width - pad * 2f)
                                val gh = max(1f, size.height - pad * 2f)
                                val p1x = pad + x1 * gw; val p1y = pad + (1f - y1) * gh
                                val p2x = pad + x2 * gw; val p2y = pad + (1f - y2) * gh
                                val d1 = hypot(off.x - p1x, off.y - p1y)
                                val d2 = hypot(off.x - p2x, off.y - p2y)
                                dragWhich = if (d1 <= d2) 1 else 2
                                vm.beginSliderEdit()
                            },
                            onDragEnd = { dragWhich = 0; vm.commitSliderEdit() },
                            onDragCancel = { dragWhich = 0; vm.commitSliderEdit() },
                            onDrag = { change, _ ->
                                change.consume()
                                val pad = 16f
                                val gw = max(1f, size.width - pad * 2f)
                                val gh = max(1f, size.height - pad * 2f)
                                val nx = ((change.position.x - pad) / gw).coerceIn(0f, 1f)
                                val ny = (1f - (change.position.y - pad) / gh).coerceIn(-0.4f, 1.5f)
                                if (dragWhich == 1) { x1 = nx; y1 = ny } else if (dragWhich == 2) { x2 = nx; y2 = ny }
                                vm.setGlobalBezierCurve(x1, y1, x2, y2)
                            }
                        )
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val pad = 16f
                    val gw = size.width - pad * 2f
                    val gh = size.height - pad * 2f
                    val gridC = Color(0xFF262830)
                    for (k in 0..4) {
                        val f = k / 4f
                        drawLine(gridC, Offset(pad + f * gw, pad), Offset(pad + f * gw, pad + gh), 1f)
                        drawLine(gridC, Offset(pad, pad + f * gh), Offset(pad + gw, pad + f * gh), 1f)
                    }
                    // Diagonal linear reference
                    drawLine(Color(0x449CA3AF), Offset(pad, pad + gh), Offset(pad + gw, pad), 1.5f)
                    val p0 = Offset(pad, pad + gh)
                    val p1 = Offset(pad + x1 * gw, pad + (1f - y1) * gh)
                    val p2 = Offset(pad + x2 * gw, pad + (1f - y2) * gh)
                    val p3 = Offset(pad + gw, pad)
                    drawLine(Color(0x88F5A623), p0, p1, 2f)
                    drawLine(Color(0x8860A5FA), p3, p2, 2f)
                    val path = Path().apply {
                        moveTo(p0.x, p0.y)
                        cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
                    }
                    drawPath(path, Color(0xFF2DD4BF), style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                    drawCircle(Color(0xFFF5A623), 7f, p1)
                    drawCircle(Color(0xFF60A5FA), 7f, p2)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Drag Amber (P1) & Sky (P2)", color = KmColors.Muted, fontSize = 9.sp)
                val presets = listOf(
                    "Linear" to AnimationEnhancers.BezierCurve.LINEAR,
                    "Ease" to AnimationEnhancers.BezierCurve.EASE_IN_OUT,
                    "FastOut" to AnimationEnhancers.BezierCurve.FAST_OUT,
                    "Spring" to AnimationEnhancers.BezierCurve.OVERSHOOT,
                    "Anticip." to AnimationEnhancers.BezierCurve.ANTICIPATE,
                    "Snap" to AnimationEnhancers.BezierCurve.SNAP
                )
                presets.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { (label, c) ->
                            KmButton(label, {
                                x1 = c.x1; y1 = c.y1; x2 = c.x2; y2 = c.y2
                                vm.setGlobalBezierCurve(c.x1, c.y1, c.x2, c.y2)
                            }, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text("CADENCE (HAND-DRAWN FEEL)", color = KmColors.Accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    KmButton("Smooth", { vm.setSteppedMode("") }, active = stepped.isBlank(), modifier = Modifier.weight(1f))
                    KmButton("On 2s", { vm.setSteppedMode("on_2s") }, active = stepped == "on_2s", modifier = Modifier.weight(1f))
                    KmButton("On 3s", { vm.setSteppedMode("on_3s") }, active = stepped == "on_3s", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Compact Stage Overlay Bar when Pose Mode (🦴 IK Pins) is active.
 */
@Composable
fun PoseModeBar(vm: StudioViewModel) {
    val inst = vm.curInst()
    val po = inst?.optJSONObject("pose_override")
    val pinL = po?.optBoolean("pin_footL", false) == true
    val pinR = po?.optBoolean("pin_footR", false) == true
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xF015161B))
            .border(0.5.dp, Color(0xFFEC4899))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("POSE IK", color = Color(0xFFF472B6), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            KmButton("Pin L", { vm.toggleFootPin("L") }, teal = pinL)
            KmButton("Pin R", { vm.toggleFootPin("R") }, teal = pinR)
            KmButton("Reset Pins", { vm.resetPoseOverrides() })
            KmButton("Save Pose", { vm.saveCurrentPoseAsCustomAnim() }, primary = true)
            KmButton("Done", { vm.poseMode = false })
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("PAIR", color = KmColors.Accent2, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            KmButton("Hug", { vm.applyInteractionPreset("hug") })
            KmButton("Handshake", { vm.applyInteractionPreset("handshake") })
            KmButton("Sword Clash", { vm.applyInteractionPreset("sword_clash") })
            KmButton("Give/Take", { vm.applyInteractionPreset("give_take") })
            KmButton("Ride Mount", { vm.mountActiveActorToPartner() })
        }
    }
}

/**
 * Compact Stage Overlay Bar when Grease-Pencil FX Draw (✏) is active.
 */
@Composable
fun FxDrawToolbar(vm: StudioViewModel) {
    val colors = listOf("#FDE047", "#38BDF8", "#EF4444", "#22C55E", "#F472B6", "#FFFFFF")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xF015161B))
            .border(0.5.dp, KmColors.ClipGold)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text("FX DRAW", color = KmColors.ClipGold, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
        colors.forEach { hex ->
            val col = Color(android.graphics.Color.parseColor(hex))
            val sel = vm.fxBrushColor.equals(hex, ignoreCase = true)
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(col)
                    .border(if (sel) 2.2.dp else 1.dp, if (sel) Color.White else KmColors.Border, CircleShape)
                    .clickable { vm.fxBrushColor = hex }
            )
        }
        listOf("brush" to "Pen", "smear" to "Smear", "spark" to "Spark", "arrow" to "Arrow").forEach { (id, lbl) ->
            KmButton(lbl, { vm.fxBrushMode = id }, active = vm.fxBrushMode == id)
        }
        KmButton("Glow", { vm.fxBrushGlow = !vm.fxBrushGlow }, teal = vm.fxBrushGlow)
        KmButton("Undo", { vm.undoFxStroke() })
        KmButton("Clear", { vm.clearShotFxStrokes() })
        KmButton("Done", { vm.fxDrawMode = false }, primary = true)
    }
}

/**
 * Full 24-Prop Drag-on-Stage Library + Selected Prop Inspector + Gallery Image Sticker Importer
 * + Per-Shot Hand Attachment + Mount/Rider Link.
 */
@Composable
fun PropsLibrarySection(vm: StudioViewModel, onPickSticker: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    var selectedCat by remember { mutableStateOf("All") }
    val shot = vm.curShot() ?: return
    val props = shot.optJSONArray("props") ?: JSONArray()
    val filtered = remember(selectedCat) {
        if (selectedCat == "All") PropCatalog.ALL else PropCatalog.ALL.filter { it.category == selectedCat }
    }

    InspectorCard(
        title = "Props & Set Builder (24 + Gallery)",
        trailing = {
            KmButton("+ Sticker", onPickSticker, teal = true)
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (listOf("All") + PropCatalog.CATEGORIES).forEach { cat ->
                val act = selectedCat == cat
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (act) KmColors.Accent else KmColors.Panel2)
                        .border(1.dp, if (act) KmColors.Accent else KmColors.Border, RoundedCornerShape(99.dp))
                        .clickable { selectedCat = cat }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(cat, color = if (act) KmColors.OnAccent else KmColors.Text, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        filtered.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { preset ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(KmColors.InputBg)
                            .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
                            .clickable { vm.addPropToShot(preset) }
                            .padding(vertical = 6.dp, horizontal = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            kmPropIcon(preset.id, preset.category),
                            contentDescription = preset.name,
                            tint = KmColors.Text,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(preset.name, color = KmColors.Text, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        if (props.length() > 0) {
            Spacer(Modifier.height(6.dp))
            Text("PROPS IN SHOT (${props.length()}) — Drag directly on stage", color = KmColors.Accent2, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (i in 0 until props.length()) {
                    val p = props.optJSONObject(i) ?: continue
                    val sel = i == vm.selectedPropIdx
                    val pKind = p.optString("kind")
                    val cat = PropCatalog.find(pKind)?.category.orEmpty()
                    val lbl = p.optString("label").ifBlank { pKind }
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) KmColors.AmberBg else KmColors.Panel2)
                            .border(1.dp, if (sel) KmColors.ClipGold else KmColors.Border, RoundedCornerShape(6.dp))
                            .clickable { vm.selectedPropIdx = i; vm.bumpRev() }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            kmPropIcon(pKind, cat),
                            contentDescription = null,
                            tint = if (sel) Color(0xFFFDE68A) else KmColors.Text,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(lbl, color = if (sel) Color(0xFFFDE68A) else KmColors.Text, fontSize = 9.sp, maxLines = 1)
                    }
                }
            }
            val selObj = if (vm.selectedPropIdx in 0 until props.length()) props.optJSONObject(vm.selectedPropIdx) else null
            if (selObj != null) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    KmDropdown(
                        "Z-Layer", listOf("behind", "mid", "front"),
                        selObj.optString("z_layer", "behind"),
                        { vm.mutateProject { _ -> selObj.put("z_layer", it) } },
                        Modifier.weight(1f)
                    )
                    KmButton("Flip", { vm.mutateProject { _ -> selObj.put("flipX", !selObj.optBoolean("flipX", false)) } }, active = selObj.optBoolean("flipX", false))
                    KmButton("Dup", { vm.duplicateSelectedProp() })
                    KmButton("Del", { vm.deleteSelectedProp() })
                }
                KmSlider("Scale", selObj.optDouble("scale", 1.0).toFloat(), 0.25f..2.6f, String.format(Locale.US, "%.2fx", selObj.optDouble("scale", 1.0))) { v ->
                    vm.mutateProject(recordHistory = false) { _ -> selObj.put("scale", (v * 100f).toInt() / 100.0) }
                }
                KmSlider("Rotate", selObj.optDouble("rotation", 0.0).toFloat(), -180f..180f, "${selObj.optDouble("rotation", 0.0).toInt()}°") { v ->
                    vm.mutateProject(recordHistory = false) { _ -> selObj.put("rotation", v.toInt().toDouble()) }
                }
            }
        }
    }

    // Per-shot Dynamic Hand Attachment & Mount/Rider link for active actor
    val inst = vm.curInst()
    if (inst != null) {
        val handItems = PropCatalog.HAND_PROPS
        val actorRig = vm.proj.optJSONObject("actors")?.optJSONObject(inst.optString("actor"))
        val effectiveProp = inst.optString("hand_prop_override").ifBlank { actorRig?.optString("hand_prop").orEmpty() }
        val cast = shot.optJSONArray("cast") ?: JSONArray()
        val partnerIds = mutableListOf("")
        for (ci in 0 until cast.length()) {
            if (ci != vm.activeInstIdx) {
                cast.optJSONObject(ci)?.optString("actor")?.takeIf { it.isNotBlank() }?.let { partnerIds.add(it) }
            }
        }
        InspectorCard(title = "Dynamic Hand Prop & Mount Link") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                KmDropdown(
                    "Shot Hand Prop", handItems,
                    inst.optString("hand_prop_override"),
                    { vm.mutateProject { _ -> inst.put("hand_prop_override", it) } },
                    Modifier.weight(1f)
                )
                KmDropdown(
                    "Ride / Mount Actor", partnerIds,
                    inst.optString("mount_actor"),
                    { vm.mutateProject { _ -> inst.put("mount_actor", it) } },
                    Modifier.weight(1f)
                )
            }
            if (effectiveProp.isNotBlank()) {
                HandPropTransformControls(
                    vm = vm,
                    target = inst,
                    fallback = actorRig,
                    forActor = false,
                    propLabel = effectiveProp
                )
            }
            if (inst.optString("mount_actor").isNotBlank()) {
                KmSlider(
                    "Seat Height",
                    inst.optDouble("mount_y_offset", 0.085).toFloat(),
                    0.0f..0.22f,
                    String.format(Locale.US, "%.3f", inst.optDouble("mount_y_offset", 0.085))
                ) { v ->
                    vm.mutateProject(recordHistory = false) { _ -> inst.put("mount_y_offset", (v * 1000).toInt() / 1000.0) }
                }
            }
        }
    }
}

/**
 * Shared controls for hand-held prop size, rotation, X/Y offset, hand side & gravity upright lock.
 * When editing per-shot (`forActor = false`), reads fallback defaults from the actor rig.
 */
@Composable
fun HandPropTransformControls(
    vm: StudioViewModel,
    target: JSONObject,
    fallback: JSONObject? = null,
    forActor: Boolean = false,
    propLabel: String = ""
) {
    fun safeNum(obj: JSONObject?, key: String, fallbackVal: Double): Double {
        if (obj == null || !obj.has(key)) return fallbackVal
        val d = obj.optDouble(key, fallbackVal)
        return if (d.isFinite()) d else fallbackVal
    }
    val curScale = safeNum(target, "hand_prop_scale", safeNum(fallback, "hand_prop_scale", 1.0)).toFloat().coerceIn(0.3f, 3.0f)
    val curRot = safeNum(target, "hand_prop_rot", safeNum(fallback, "hand_prop_rot", 0.0)).toFloat().coerceIn(-180f, 180f)
    val curX = safeNum(target, "hand_prop_x", safeNum(fallback, "hand_prop_x", 0.0)).toFloat().coerceIn(-60f, 60f)
    val curY = safeNum(target, "hand_prop_y", safeNum(fallback, "hand_prop_y", 0.0)).toFloat().coerceIn(-60f, 60f)
    val curHand = target.optString("hand_prop_hand")
        .ifBlank { fallback?.optString("hand_prop_hand").orEmpty() }
        .ifBlank { "R" }.uppercase()
    val curUpright = if (target.has("hand_prop_upright")) target.optBoolean("hand_prop_upright", true)
        else fallback?.optBoolean("hand_prop_upright", true) ?: true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(KmColors.InputBg)
            .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (propLabel.isNotBlank()) "Hand Prop · $propLabel" else "Hand Prop Adjust",
                color = KmColors.Accent2,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
            KmButton("Reset", { vm.resetHandPropTransform(forActor = forActor) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            KmButton(
                "Right Hand",
                { vm.mutateProject { _ -> target.put("hand_prop_hand", "R") } },
                active = curHand != "L",
                modifier = Modifier.weight(1f)
            )
            KmButton(
                "Left Hand",
                { vm.mutateProject { _ -> target.put("hand_prop_hand", "L") } },
                active = curHand == "L",
                modifier = Modifier.weight(1f)
            )
            KmButton(
                if (curUpright) "Upright ON" else "Arm Lock",
                { vm.mutateProject { _ -> target.put("hand_prop_upright", !curUpright) } },
                teal = curUpright,
                modifier = Modifier.weight(1f)
            )
        }
        KmSlider("Prop Size", curScale, 0.3f..3.0f, String.format(Locale.US, "%.2fx", curScale)) { v ->
            vm.mutateProject(recordHistory = false) { _ -> target.put("hand_prop_scale", (v * 100).toInt() / 100.0) }
        }
        KmSlider("Prop Rotate", curRot, -180f..180f, "${curRot.toInt()}°") { v ->
            vm.mutateProject(recordHistory = false) { _ -> target.put("hand_prop_rot", v.toInt().toDouble()) }
        }
        KmSlider("Prop X", curX, -60f..60f, "${curX.toInt()}") { v ->
            vm.mutateProject(recordHistory = false) { _ -> target.put("hand_prop_x", v.toInt().toDouble()) }
        }
        KmSlider("Prop Y", curY, -60f..60f, "${curY.toInt()}") { v ->
            vm.mutateProject(recordHistory = false) { _ -> target.put("hand_prop_y", v.toInt().toDouble()) }
        }
    }
}

/**
 * Enhanced Dope Sheet Waveforms & Draggable Beat Diamonds inside MultiTrackDrawer.
 */
@Composable
fun DopeSheetWaveformAndBeats(vm: StudioViewModel, total: Float) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val shot = vm.curShot() ?: return
    val dur = max(0.5f, shot.optDouble("duration", 3.0).toFloat())
    val inst = vm.curInst()
    val peaks = vm.waveformPeaks
    val zoom = vm.timelineZoom

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("AUDIO WAVEFORM & DOPE SHEET (Drag ♦ to retime)", color = Color(0xFF38BDF8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                KmButton("1x", { vm.timelineZoom = 1f }, active = zoom <= 1.2f)
                KmButton("2x", { vm.timelineZoom = 2f }, active = zoom in 1.3f..2.5f)
                KmButton("3x", { vm.timelineZoom = 3f }, active = zoom > 2.5f)
            }
        }
        // Real / estimated audio waveform lane
        Box(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(KmColors.InputBg)
                .border(0.5.dp, KmColors.Border, RoundedCornerShape(3.dp))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                if (peaks.isNotEmpty()) {
                    val count = peaks.size
                    val barW = max(1.5f, (size.width / count) * 0.72f)
                    val midY = size.height * 0.5f
                    for (i in 0 until count) {
                        val x = (i.toFloat() / count) * size.width
                        val h = (peaks[i] * size.height * 0.88f).coerceAtLeast(2f)
                        drawRect(KmColors.Accent2.copy(alpha = 0.78f), Offset(x, midY - h * 0.5f), Size(barW, h))
                    }
                }
                val headX = (vm.playTime / max(0.5f, total)).coerceIn(0f, 1f) * size.width
                drawLine(Color.White, Offset(headX, 0f), Offset(headX, size.height), 2f)
            }
        }
        // Draggable beat keyframe diamonds for active actor in current shot
        val beats = inst?.optJSONArray("beats")
        if (beats != null && beats.length() > 0) {
            var laneW by remember { mutableFloatStateOf(300f) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(KmColors.Panel2)
                    .onSizeChanged { laneW = max(1f, it.width.toFloat()) }
            ) {
                for (bi in 0 until beats.length()) {
                    val b = beats.optJSONObject(bi) ?: continue
                    val at = b.optDouble("at", 0.0).toFloat().coerceIn(0f, dur)
                    val frac = (at / dur).coerceIn(0.02f, 0.96f)
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        if (frac > 0.01f) Spacer(Modifier.weight(frac))
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (bi % 2 == 0) KmColors.ClipGold else Color(0xFFEC4899))
                                .border(1.dp, Color.White, RoundedCornerShape(3.dp))
                                .pointerInput(bi, dur, laneW) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { vm.beginSliderEdit() },
                                        onDragEnd = { vm.commitSliderEdit() },
                                        onDragCancel = { vm.commitSliderEdit() },
                                        onHorizontalDrag = { change, dragAmt ->
                                            change.consume()
                                            val dt = (dragAmt / max(1f, laneW)) * dur
                                            val curAt = b.optDouble("at", 0.0).toFloat()
                                            vm.retimeBeatKeyframe(bi, (curAt + dt).coerceIn(0f, dur - 0.1f))
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${bi + 1}", color = KmColors.Bg, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        if (1f - frac > 0.01f) Spacer(Modifier.weight(1f - frac))
                    }
                }
            }
        }
    }
}
