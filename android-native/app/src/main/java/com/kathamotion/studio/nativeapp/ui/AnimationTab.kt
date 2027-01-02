package com.kathamotion.studio.nativeapp.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Loop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private fun categoryColor(cat: String): Color = when (cat) {
    "Walking & Locomotion" -> Color(0xFFF59E0B)
    "Sitting & Transitions" -> Color(0xFFFB923C)
    "Sleeping" -> Color(0xFF818CF8)
    "Fighting & Action" -> Color(0xFFEF4444)
    "Flying" -> Color(0xFF38BDF8)
    "Fall" -> Color(0xFFF87171)
    "Swimming" -> Color(0xFF06B6D4)
    "Talking & Listening" -> Color(0xFF2DD4BF)
    "Eating & Drinking" -> Color(0xFF34D399)
    "Emotions & Reactions" -> Color(0xFFF472B6)
    "Social Gestures" -> Color(0xFFA78BFA)
    "Everyday & Prop Interactions" -> Color(0xFF60A5FA)
    "Idle" -> Color(0xFF94A3B8)
    "Extra Prebuilt" -> Color(0xFFCBD5E1)
    "Pose" -> Color(0xFFFDE047)
    else -> Color(0xFF94A3B8)
}

private fun shortCategoryChip(cat: String): String = when (cat) {
    "Walking & Locomotion" -> "Walk"
    "Sitting & Transitions" -> "Sit"
    "Sleeping" -> "Sleep"
    "Fighting & Action" -> "Fight"
    "Flying" -> "Fly"
    "Fall" -> "Fall"
    "Swimming" -> "Swim"
    "Talking & Listening" -> "Talk"
    "Eating & Drinking" -> "Eat"
    "Emotions & Reactions" -> "Emotions"
    "Social Gestures" -> "Social"
    "Everyday & Prop Interactions" -> "Everyday"
    "Idle" -> "Idle"
    else -> cat
}

private fun prettyAnimLabel(key: String): String =
    key.split('_').joinToString(" ") { w ->
        w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    }

private fun fmtSecBadge(sec: Double): String {
    val rounded = sec.toInt()
    return if (kotlin.math.abs(sec - rounded) < 0.05) "${rounded}s" else String.format(Locale.US, "%.1fs", sec)
}

@Composable
fun AnimationInspectorTab(vm: StudioViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val shot = vm.curShot() ?: return
    val cast = shot.optJSONArray("cast") ?: JSONArray()
    val inst = vm.curInst()

    val studioItems: List<JSONObject> = remember(vm.studioAnimationsData) {
        val arr = vm.studioAnimationsData.optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }
    val studioCategories: List<String> = remember(vm.studioAnimationsData) {
        val arr = vm.studioAnimationsData.optJSONArray("categories") ?: JSONArray()
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }
    val extraPrebuiltKeys: List<String> = remember(vm.studioAnimationsData) {
        val arr = vm.studioAnimationsData.optJSONArray("extra_prebuilt_keys") ?: JSONArray()
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }
    val poseKeys: List<String> = remember(vm.librariesData) {
        vm.librariesData.optJSONObject("POSE_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
    }
    val studioCatById: Map<String, String> = remember(studioItems) {
        studioItems.associate { it.optString("id") to it.optString("category", "") }
    }
    val studioById: Map<String, JSONObject> = remember(studioItems) {
        studioItems.associateBy { it.optString("id") }
    }
    val haptics = LocalHapticFeedback.current

    val shotStart = ProjectEngine.getShotStartTime(vm.proj, vm.activeShotIdx)
    val shotDur = shot.optDouble("duration", 4.0).toFloat().coerceAtLeast(0.5f)
    val localPlayT = (vm.playTime - shotStart).coerceIn(0f, shotDur)

    var expandedIdx by remember(vm.activeShotIdx, vm.activeInstIdx) { mutableIntStateOf(-1) }
    var draggingIdx by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var avgRowHeightPx by remember { mutableFloatStateOf(128f) }
    var comboName by remember { mutableStateOf("") }

    fun triggerPrefixedKey(key: String) {
        when {
            key.startsWith("sa:") -> {
                val item = studioById[key.removePrefix("sa:")] ?: return
                if (vm.animQueueMode) vm.enqueueStudioAnimation(item) else vm.applyStudioAnimation(item)
            }
            key.startsWith("pb:") -> {
                val ak = key.removePrefix("pb:")
                if (vm.animQueueMode) vm.enqueuePrebuiltAnimation(ak) else vm.applyPrebuiltAction(ak)
            }
            key.startsWith("pp:") -> {
                val pk = key.removePrefix("pp:")
                if (vm.animQueueMode) vm.enqueuePosePreset(pk) else vm.applyPosePreset(pk)
            }
        }
    }

    fun labelForPrefixedKey(key: String): String = when {
        key.startsWith("sa:") -> studioById[key.removePrefix("sa:")]?.optString("name", key.removePrefix("sa:")) ?: key
        key.startsWith("pb:") -> prettyAnimLabel(key.removePrefix("pb:"))
        key.startsWith("pp:") -> prettyAnimLabel(key.removePrefix("pp:"))
        else -> key
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Active Character Track selector
        InspectorCard("Character Track", trailing = {
            if (cast.length() == 0) {
                KmButton("+ Spawn", { vm.addActorToShot() }, teal = true)
            } else {
                Text("${cast.length()} in shot", color = KmColors.Muted, fontSize = 9.5.sp)
            }
        }) {
            if (cast.length() == 0) {
                Text("No characters in this shot yet. Tap + Spawn to add one.", color = KmColors.Muted, fontSize = 10.5.sp)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (i in 0 until cast.length()) {
                        val c = cast.optJSONObject(i) ?: continue
                        val sel = i == vm.activeInstIdx
                        val qCnt = c.optJSONArray("beats")?.length() ?: 0
                        val lockTag = if (c.optBoolean("locked", false)) " (Locked)" else ""
                        val hideTag = if (c.optBoolean("hidden", false)) " (Hidden)" else ""
                        KmButton(
                            text = "${c.optString("actor")}$lockTag$hideTag${if (qCnt > 0) " ($qCnt)" else ""}",
                            onClick = { vm.activeInstIdx = i; expandedIdx = -1 },
                            active = sel,
                            icon = if (c.optBoolean("locked", false)) Icons.Rounded.Lock else null
                        )
                    }
                }
            }
        }

        GraphCurveEditorCard(vm)

        if (inst != null) {
            val actorName = inst.optString("actor")
            val beats = inst.optJSONArray("beats") ?: JSONArray()
            val beatCount = beats.length()
            val queueTotal = vm.animQueueTotalSec(inst)

            // 2. Per-Character Drag-and-Drop Sequential Animation Queue
            InspectorCard(
                title = "Sequence Queue · $actorName ($beatCount)",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        KmButton("Play", { vm.previewAnimQueueFromStart() }, primary = true, icon = Icons.Rounded.PlayArrow)
                        if (beatCount > 0) {
                            KmButton("Fit", { vm.fitShotDurationToQueue() }, teal = true)
                        }
                    }
                }
            ) {
                // Queue tools: Copy Q / Paste Q / Reverse / Save Combo
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KmButton("Copy Q", { vm.copyAnimQueue() })
                    KmButton("Paste Q", { vm.pasteAnimQueue() }, teal = vm.copiedQueueJson != null)
                    KmButton("Rev", { vm.reverseAnimQueue() })
                    KmButton("+ Current", { vm.addBeatNow() })
                    if (beatCount > 0) {
                        KmButton("Clear", { vm.clearAnimQueue(); expandedIdx = -1 }, danger = true)
                    }
                }

                if (beatCount > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        KmTextField("", comboName, { comboName = it }, modifier = Modifier.weight(1f))
                        KmButton("Save Combo", {
                            vm.saveCurrentQueueAsCombo(comboName)
                            comboName = ""
                        }, active = true, icon = Icons.Rounded.Star)
                    }
                }

                if (vm.savedCombos.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Saved Combos (${vm.savedCombos.size})", color = KmColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            vm.savedCombos.forEach { cmb ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(KmColors.Panel2)
                                        .border(1.dp, KmColors.Border, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 5.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        "${cmb.name} (${cmb.count}·${fmtSecBadge(cmb.totalSec.toDouble())})",
                                        color = KmColors.Text,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { vm.applySavedCombo(cmb) }
                                    )
                                    Text(
                                        "×",
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { vm.deleteSavedCombo(cmb.id) }.padding(horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (beatCount == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(KmColors.InputBg)
                            .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            "Queue is empty for $actorName.\nTap any animation below in '+ Queue' mode to chain actions one by one with their exact duration, then drag ⋮⋮ to reorder.",
                            color = KmColors.Muted,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                } else {
                    val stripTotal = maxOf(shotDur, queueTotal).coerceAtLeast(0.5f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(KmColors.InputBg)
                            .border(1.dp, KmColors.Border, RoundedCornerShape(6.dp))
                    ) {
                        Row(Modifier.fillMaxSize()) {
                            for (i in 0 until beatCount) {
                                val b = beats.optJSONObject(i) ?: continue
                                val mot = b.optString("motion")
                                val cat = b.optString("category").ifBlank { studioCatById[mot] ?: if (b.optString("label").startsWith("Pose:")) "Pose" else "Extra Prebuilt" }
                                val col = categoryColor(cat)
                                val hold = b.optDouble("hold", 1.6).toFloat().coerceAtLeast(0.3f)
                                val wFrac = (hold / stripTotal).coerceAtLeast(0.04f)
                                val isLooping = vm.loopBeatIdx == i
                                Box(
                                    modifier = Modifier
                                        .weight(wFrac)
                                        .fillMaxHeight()
                                        .padding(1.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(col.copy(alpha = if (isLooping) 0.55f else 0.28f))
                                        .border(if (isLooping) 1.5.dp else 1.dp, if (isLooping) Color.White else col.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                                        .clickable { vm.seekToAnimBeat(i) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            "${i + 1}",
                                            color = KmColors.Text,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = if (cat == "Extra Prebuilt") kmExtraAnimIcon(mot) else kmAnimCategoryIcon(cat),
                                            contentDescription = null,
                                            tint = KmColors.Text,
                                            modifier = Modifier.size(9.dp)
                                        )
                                    }
                                }
                            }
                            if (shotDur > queueTotal + 0.05f) {
                                Box(Modifier.weight((shotDur - queueTotal) / stripTotal).fillMaxHeight())
                            }
                        }
                        val headFrac = (localPlayT / stripTotal).coerceIn(0f, 1f)
                        Row(Modifier.fillMaxSize()) {
                            if (headFrac > 0.005f) Box(Modifier.weight(headFrac).fillMaxHeight())
                            Box(Modifier.width(2.dp).fillMaxHeight().background(Color.White))
                            if (1f - headFrac > 0.005f) Box(Modifier.weight((1f - headFrac)).fillMaxHeight())
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val overflow = queueTotal > shotDur + 0.1f
                        Text(
                            String.format(Locale.US, "Queue: %.1fs · Shot: %.1fs%s", queueTotal, shotDur, if (overflow) " (tap Fit)" else ""),
                            color = if (overflow) KmColors.Accent else KmColors.Muted,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in 0 until beatCount) {
                            val b = beats.optJSONObject(i) ?: continue
                            val mot = b.optString("motion").ifBlank { inst.optString("motion", "idle") }
                            val cat = b.optString("category").ifBlank { studioCatById[mot] ?: if (b.optString("label").startsWith("Pose:")) "Pose" else "Extra Prebuilt" }
                            val rawLabel = b.optString("label").ifBlank { prettyAnimLabel(mot) }
                            val catCol = categoryColor(cat)
                            val at = b.optDouble("at", 0.0).toFloat()
                            val hold = b.optDouble("hold", 1.6).toFloat()
                            val blend = b.optDouble("dur", 0.35).toFloat()
                            val ease = b.optString("ease", "ease_in_out")
                            val isDraggingThis = draggingIdx == i
                            val isActiveNow = localPlayT >= at && localPlayT < (at + hold - 0.01f)
                            val isExpanded = expandedIdx == i
                            val isLoopingStep = vm.loopBeatIdx == i

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDraggingThis) 10f else 0f)
                                    .graphicsLayer {
                                        if (isDraggingThis) {
                                            translationY = dragOffsetY
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                        }
                                    }
                                    .onSizeChanged { sz ->
                                        if (!isExpanded && sz.height > 32) {
                                            avgRowHeightPx = sz.height.toFloat()
                                        }
                                    }
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        when {
                                            isDraggingThis -> Color(0xFF2D303A)
                                            isLoopingStep -> Color(0xFF1E2634)
                                            isActiveNow -> KmColors.AmberBg
                                            else -> KmColors.InputBg
                                        }
                                    )
                                    .border(
                                        width = if (isDraggingThis || isActiveNow || isLoopingStep) 1.5.dp else 1.dp,
                                        color = when {
                                            isDraggingThis -> KmColors.ClipGold
                                            isLoopingStep -> KmColors.Accent2
                                            isActiveNow -> KmColors.ClipGold.copy(alpha = 0.85f)
                                            else -> KmColors.Border
                                        },
                                        shape = RoundedCornerShape(7.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(KmColors.Panel2)
                                            .pointerInput(beatCount, i) {
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        draggingIdx = i
                                                        dragOffsetY = 0f
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    },
                                                    onDragEnd = {
                                                        draggingIdx = -1
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggingIdx = -1
                                                        dragOffsetY = 0f
                                                    },
                                                    onVerticalDrag = { change, amount ->
                                                        change.consume()
                                                        if (draggingIdx < 0) return@detectVerticalDragGestures
                                                        dragOffsetY += amount
                                                        val threshold = avgRowHeightPx * 0.62f
                                                        if (dragOffsetY > threshold && draggingIdx < beatCount - 1) {
                                                            val nextIdx = draggingIdx + 1
                                                            vm.moveAnimBeat(draggingIdx, nextIdx)
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            draggingIdx = nextIdx
                                                            dragOffsetY -= threshold
                                                        } else if (dragOffsetY < -threshold && draggingIdx > 0) {
                                                            val prevIdx = draggingIdx - 1
                                                            vm.moveAnimBeat(draggingIdx, prevIdx)
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            draggingIdx = prevIdx
                                                            dragOffsetY += threshold
                                                        }
                                                    }
                                                )
                                            }
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.DragIndicator, contentDescription = "Reorder", tint = KmColors.Muted, modifier = Modifier.size(14.dp))
                                    }
                                    Icon(
                                        imageVector = if (cat == "Extra Prebuilt") kmExtraAnimIcon(mot) else kmAnimCategoryIcon(cat),
                                        contentDescription = null,
                                        tint = categoryColor(cat),
                                        modifier = Modifier.size(14.dp)
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { expandedIdx = if (isExpanded) -1 else i }
                                    ) {
                                        Text(
                                            "${i + 1}. $rawLabel",
                                            color = KmColors.Text,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                String.format(Locale.US, "%.1f–%.1fs", at, at + hold),
                                                color = Color(0xFFFDE68A),
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(ease, color = catCol, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (isLoopingStep) Color(0xFF0F3538) else KmColors.Panel)
                                            .border(1.dp, if (isLoopingStep) Color(0xFF14B8A6) else KmColors.Border, RoundedCornerShape(5.dp))
                                            .clickable { vm.toggleLoopBeat(i) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Loop, contentDescription = "Loop beat", tint = if (isLoopingStep) Color(0xFF5EEAD4) else KmColors.Text, modifier = Modifier.size(13.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(KmColors.Panel)
                                            .border(1.dp, KmColors.Border, RoundedCornerShape(5.dp))
                                            .clickable { vm.moveAnimBeat(i, i - 1); haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", tint = KmColors.Text, modifier = Modifier.size(14.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(KmColors.Panel)
                                            .border(1.dp, KmColors.Border, RoundedCornerShape(5.dp))
                                            .clickable { vm.moveAnimBeat(i, i + 1); haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", tint = KmColors.Text, modifier = Modifier.size(14.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF2B1215))
                                            .border(1.dp, Color(0xFF7F1D1D), RoundedCornerShape(5.dp))
                                            .clickable {
                                                vm.removeAnimBeat(i)
                                                if (expandedIdx == i) expandedIdx = -1
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove beat", tint = Color(0xFFFCA5A5), modifier = Modifier.size(13.dp))
                                    }
                                }

                                if (isExpanded) {
                                    KmSlider(
                                        "Hold Duration",
                                        hold,
                                        0.3f..20.0f,
                                        String.format(Locale.US, "%.1fs", hold)
                                    ) { vm.updateAnimBeat(i, holdSec = it) }
                                    KmSlider(
                                        "Transition Blend",
                                        blend,
                                        0.05f..1.5f,
                                        String.format(Locale.US, "%.2fs", blend)
                                    ) { vm.updateAnimBeat(i, blendDur = it) }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        KmDropdown(
                                            "Ease",
                                            listOf("ease_in_out", "linear", "ease_out", "whip_in", "whip_out", "bounce", "overshoot", "snap"),
                                            ease,
                                            { vm.updateAnimBeat(i, ease = it) },
                                            Modifier.weight(1f)
                                        )
                                        KmDropdown(
                                            "View",
                                            listOf("", "three_quarter", "front", "side", "back"),
                                            b.optString("view"),
                                            { vm.updateAnimBeat(i, view = it) },
                                            Modifier.weight(1f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        val isTalk = b.optBoolean("talking", inst.optBoolean("talking", false))
                                        KmButton(
                                            if (isTalk) "Talk: ON" else "Talk: OFF",
                                            { vm.updateAnimBeat(i, talking = !isTalk) },
                                            active = isTalk
                                        )
                                        KmButton("Jump", { vm.seekToAnimBeat(i) }, teal = true)
                                        KmButton("Dup", { vm.duplicateAnimBeat(i) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Complete Animation Library: 112 (13 Categories, 48/72 Prebuilt merged) + 24 Extra Prebuilt + 22 Poses
        val totalLibraryCount = studioItems.size + extraPrebuiltKeys.size + poseKeys.size
        InspectorCard(
            title = "Library · ${studioItems.size} + ${extraPrebuiltKeys.size} Extra + ${poseKeys.size} Poses",
            trailing = {
                KmButton(
                    if (vm.animQueueMode) "Tap: + Queue" else "Tap: Replace",
                    { vm.animQueueMode = !vm.animQueueMode },
                    teal = vm.animQueueMode,
                    primary = !vm.animQueueMode
                )
            }
        ) {
            // Favorites & Recent 1-tap strip
            if (vm.favoriteAnims.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFDE68A), modifier = Modifier.size(11.dp))
                        Text("Favorites", color = Color(0xFFFDE68A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        vm.favoriteAnims.sorted().forEach { favKey ->
                            KmButton(labelForPrefixedKey(favKey), { triggerPrefixedKey(favKey) }, active = true)
                        }
                    }
                }
            }
            if (vm.recentAnims.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Recent", color = KmColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        vm.recentAnims.forEach { recKey ->
                            KmButton(labelForPrefixedKey(recKey), { triggerPrefixedKey(recKey) }, teal = true)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                KmButton(
                    "+ Queue (Chain)",
                    { vm.animQueueMode = true },
                    teal = vm.animQueueMode,
                    modifier = Modifier.weight(1f)
                )
                KmButton(
                    "Replace Base",
                    { vm.animQueueMode = false },
                    primary = !vm.animQueueMode,
                    modifier = Modifier.weight(1f)
                )
            }

            KmTextField(
                label = "Search $totalLibraryCount animations & poses",
                value = vm.animSearchQuery,
                onValueChange = { vm.animSearchQuery = it }
            )

            // 13 exact user categories + All + Extra Prebuilt (24) + Poses (22)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KmButton("All (${studioItems.size})", { vm.animCategory = "All" }, active = vm.animCategory == "All")
                studioCategories.forEach { cat ->
                    KmButton(shortCategoryChip(cat), { vm.animCategory = cat }, active = vm.animCategory == cat)
                }
                KmButton("Extra (${extraPrebuiltKeys.size})", { vm.animCategory = "Extra Prebuilt" }, active = vm.animCategory == "Extra Prebuilt")
                KmButton("Poses (${poseKeys.size})", { vm.animCategory = "Pose" }, active = vm.animCategory == "Pose")
            }

            val q = vm.animSearchQuery.trim().lowercase(Locale.US)
            if (vm.animCategory == "Pose") {
                val filteredPoses = poseKeys.filter {
                    q.isBlank() || it.lowercase(Locale.US).contains(q) || prettyAnimLabel(it).lowercase(Locale.US).contains(q)
                }
                RenderKeyGrid(
                    keys = filteredPoses,
                    category = "Pose",
                    iconFor = { kmAnimCategoryIcon("Pose") },
                    durBadgeFor = { fmtSecBadge(vm.animDefaultHoldSec.toDouble()) },
                    queueMode = vm.animQueueMode,
                    favPrefix = "pp:",
                    favorites = vm.favoriteAnims,
                    onToggleFav = { vm.toggleFavoriteAnim(it) },
                    onReplace = { vm.applyPosePreset(it) },
                    onQueue = { vm.enqueuePosePreset(it) }
                )
            } else if (vm.animCategory == "Extra Prebuilt") {
                val filteredExtra = extraPrebuiltKeys.filter {
                    q.isBlank() || it.lowercase(Locale.US).contains(q) || prettyAnimLabel(it).lowercase(Locale.US).contains(q)
                }
                Text(
                    "Remaining ${extraPrebuiltKeys.size}/72 prebuilt chore & utility actions not duplicated in the 13 categories:",
                    color = KmColors.Muted,
                    fontSize = 9.5.sp
                )
                RenderKeyGrid(
                    keys = filteredExtra,
                    category = "Extra Prebuilt",
                    iconFor = { kmExtraAnimIcon(it) },
                    durBadgeFor = { fmtSecBadge(vm.animDefaultHoldSec.toDouble()) },
                    queueMode = vm.animQueueMode,
                    favPrefix = "pb:",
                    favorites = vm.favoriteAnims,
                    onToggleFav = { vm.toggleFavoriteAnim(it) },
                    onReplace = { vm.applyPrebuiltAction(it) },
                    onQueue = { vm.enqueuePrebuiltAnimation(it) }
                )
            } else {
                val filteredStudio = studioItems.filter { item ->
                    val cat = item.optString("category")
                    val catOk = vm.animCategory == "All" || cat == vm.animCategory
                    val name = item.optString("name")
                    val id = item.optString("id")
                    val ref = item.optString("prebuilt_ref")
                    val qOk = q.isBlank() || name.lowercase(Locale.US).contains(q) ||
                        id.lowercase(Locale.US).contains(q) ||
                        cat.lowercase(Locale.US).contains(q) ||
                        ref.lowercase(Locale.US).contains(q)
                    catOk && qOk
                }
                if (filteredStudio.isEmpty()) {
                    Text("No matching animations for \"${vm.animSearchQuery}\".", color = KmColors.Muted, fontSize = 10.sp)
                } else {
                    val rows = filteredStudio.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        rows.forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                pair.forEach { item ->
                                    val id = item.optString("id")
                                    val favKey = "sa:$id"
                                    val isFav = favKey in vm.favoriteAnims
                                    val cat = item.optString("category")
                                    val col = categoryColor(cat)
                                    val dur = item.optDouble("duration", 2.0)
                                    val isNew = item.optBoolean("is_new", false)
                                    val hasPrebuilt = item.optString("prebuilt_ref").isNotBlank()
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(KmColors.InputBg)
                                            .border(1.dp, if (isFav) Color(0x88F59E0B) else KmColors.Border, RoundedCornerShape(7.dp))
                                            .clickable {
                                                if (vm.animQueueMode) vm.enqueueStudioAnimation(item)
                                                else vm.applyStudioAnimation(item)
                                            }
                                            .padding(7.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = kmAnimCategoryIcon(cat),
                                                    contentDescription = null,
                                                    tint = col,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Icon(
                                                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                    contentDescription = "Favorite",
                                                    tint = if (isFav) Color(0xFFFDE047) else Color(0xFF64748B),
                                                    modifier = Modifier
                                                        .size(15.dp)
                                                        .clickable { vm.toggleFavoriteAnim(favKey) }
                                                        .padding(1.dp)
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                                                if (isNew) {
                                                    Text(
                                                        "NEW",
                                                        color = KmColors.Bg,
                                                        fontSize = 7.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(3.dp))
                                                            .background(Color(0xFF2DD4BF))
                                                            .padding(horizontal = 3.dp, vertical = 1.dp)
                                                    )
                                                }
                                                Text(
                                                    fmtSecBadge(dur),
                                                    color = Color(0xFFFDE68A),
                                                    fontSize = 8.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            item.optString("name"),
                                            color = KmColors.Text,
                                            fontSize = 9.8.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            lineHeight = 12.sp,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (hasPrebuilt) "${shortCategoryChip(cat)} · 72+" else shortCategoryChip(cat),
                                            color = col,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(26.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(KmColors.Panel)
                                                    .border(1.dp, KmColors.Border, RoundedCornerShape(6.dp))
                                                    .clickable { vm.applyStudioAnimation(item) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Apply", tint = KmColors.Text, modifier = Modifier.size(14.dp))
                                            }
                                            KmButton("+ Q", { vm.enqueueStudioAnimation(item) }, teal = true, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderKeyGrid(
    keys: List<String>,
    category: String,
    iconFor: (String) -> androidx.compose.ui.graphics.vector.ImageVector,
    durBadgeFor: (String) -> String,
    queueMode: Boolean,
    favPrefix: String,
    favorites: Set<String>,
    onToggleFav: (String) -> Unit,
    onReplace: (String) -> Unit,
    onQueue: (String) -> Unit
) {
    if (keys.isEmpty()) {
        Text("No matching items.", color = KmColors.Muted, fontSize = 10.sp)
        return
    }
    val col = categoryColor(category)
    val rows = keys.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                pair.forEach { key ->
                    val favKey = "$favPrefix$key"
                    val isFav = favKey in favorites
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(KmColors.InputBg)
                            .border(1.dp, if (isFav) Color(0x88F59E0B) else KmColors.Border, RoundedCornerShape(7.dp))
                            .clickable { if (queueMode) onQueue(key) else onReplace(key) }
                            .padding(7.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = iconFor(key),
                                    contentDescription = null,
                                    tint = col,
                                    modifier = Modifier.size(14.dp)
                                )
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) Color(0xFFFDE047) else Color(0xFF64748B),
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onToggleFav(favKey) }
                                        .padding(1.dp)
                                )
                            }
                            Text(durBadgeFor(key), color = Color(0xFFFDE68A), fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(
                            prettyAnimLabel(key),
                            color = KmColors.Text,
                            fontSize = 9.8.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(category, color = col, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(KmColors.Panel)
                                    .border(1.dp, KmColors.Border, RoundedCornerShape(6.dp))
                                    .clickable { onReplace(key) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Apply", tint = KmColors.Text, modifier = Modifier.size(14.dp))
                            }
                            KmButton("+ Q", { onQueue(key) }, teal = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}
