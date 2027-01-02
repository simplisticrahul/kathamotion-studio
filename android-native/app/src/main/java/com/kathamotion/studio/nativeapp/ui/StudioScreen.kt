package com.kathamotion.studio.nativeapp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import java.util.Locale

@Composable
fun StudioScreen(
    vm: StudioViewModel,
    onPickJson: () -> Unit,
    onPickVoiceover: () -> Unit,
    onPickBgImage: () -> Unit,
    onPickWatermark: () -> Unit,
    onRequestMic: () -> Unit
) {
    val _rev = vm.revision
    val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    val navInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
    val sliderUndoCallbacks = remember(vm) {
        Pair({ vm.beginSliderEdit() }, { vm.commitSliderEdit() })
    }

    CompositionLocalProvider(LocalSliderUndo provides sliderUndoCallbacks) {
        Box(modifier = Modifier.fillMaxSize().background(KmColors.Bg)) {
            if (vm.isFullscreen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .windowInsetsPadding(topInsets),
                    contentAlignment = Alignment.Center
                ) {
                    StageCanvasView(vm, Modifier.fillMaxSize())
                    KmButton(
                        "Exit Full",
                        { vm.isFullscreen = false },
                        primary = true,
                        modifier = Modifier.align(Alignment.TopEnd).padding(14.dp)
                    )
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val isLandscapeStudio = maxWidth > maxHeight && maxWidth >= 520.dp
                    if (isLandscapeStudio) {
                        KineMasterLandscapeWorkspace(
                            vm = vm,
                            onPickJson = onPickJson,
                            onPickVoiceover = onPickVoiceover,
                            onPickBgImage = onPickBgImage,
                            onPickWatermark = onPickWatermark,
                            onRequestMic = onRequestMic
                        )
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            // Top Bar with clean status bar + cutout padding so buttons NEVER sit behind system bar!
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(KmColors.Panel)
                                    .windowInsetsPadding(topInsets)
                            ) {
                                TopBar(vm, onPickVoiceover)
                            }

                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                val isWide = maxWidth >= 760.dp
                                val containerHeightPx = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(240f) }
                                if (isWide) {
                                    Row(Modifier.fillMaxSize()) {
                                        StagePane(vm, Modifier.weight(1f).fillMaxHeight())
                                        InspectorPane(
                                            vm,
                                            onPickJson,
                                            onPickVoiceover,
                                            onPickBgImage,
                                            onPickWatermark,
                                            onRequestMic,
                                            Modifier.width(356.dp).fillMaxHeight()
                                        )
                                    }
                                } else {
                                    val topW = vm.stageSplitWeight.coerceIn(0.24f, 0.70f)
                                    Column(Modifier.fillMaxSize()) {
                                        StagePane(vm, Modifier.weight(topW).fillMaxWidth())
                                        // Draggable Split Divider with quick S/M/L snap buttons
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(20.dp)
                                                .background(KmColors.PanelDark)
                                                .border(0.5.dp, KmColors.Border)
                                                .pointerInput(containerHeightPx) {
                                                    detectVerticalDragGestures(
                                                        onDragEnd = { vm.updateStageSplitWeight(vm.stageSplitWeight, persist = true) },
                                                        onDragCancel = { vm.updateStageSplitWeight(vm.stageSplitWeight, persist = true) },
                                                        onVerticalDrag = { change, dragAmount ->
                                                            change.consume()
                                                            vm.updateStageSplitWeight(vm.stageSplitWeight + dragAmount / containerHeightPx)
                                                        }
                                                    )
                                                }
                                                .padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("S", color = if (topW <= 0.34f) KmColors.Accent else KmColors.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.updateStageSplitWeight(0.30f, true) }.padding(horizontal = 4.dp))
                                                Text("M", color = if (topW in 0.35f..0.52f) KmColors.Accent else KmColors.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.updateStageSplitWeight(0.45f, true) }.padding(horizontal = 4.dp))
                                                Text("L", color = if (topW >= 0.53f) KmColors.Accent else KmColors.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.updateStageSplitWeight(0.62f, true) }.padding(horizontal = 4.dp))
                                            }
                                            Box(
                                                Modifier
                                                    .width(44.dp)
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(99.dp))
                                                    .background(Color(0xFF475569))
                                            )
                                            Text("${(topW * 100).toInt()}%", color = KmColors.Muted, fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        InspectorPane(
                                            vm,
                                            onPickJson,
                                            onPickVoiceover,
                                            onPickBgImage,
                                            onPickWatermark,
                                            onRequestMic,
                                            Modifier.weight(1f - topW).fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            // Bottom Timeline Bar with clean gesture/navigation bar inset padding!
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(KmColors.PanelDark)
                                    .windowInsetsPadding(navInsets)
                            ) {
                                TimelineBar(vm)
                            }
                        }
                    }
                }
            }

        // Top Toast Notification properly offset below status bar & TopBar
        AnimatedVisibility(
            visible = vm.toastMsg != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(topInsets)
                .padding(top = 40.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = KmColors.Panel2,
                border = BorderStroke(1.dp, if (vm.toastShowUndo) KmColors.ClipGold else KmColors.Accent2),
                shadowElevation = 8.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        vm.toastMsg.orEmpty(),
                        color = KmColors.Text,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                    if (vm.toastShowUndo && vm.historyCount > 0) {
                        Text(
                            "UNDO",
                            color = KmColors.OnAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(KmColors.Accent)
                                .clickable { vm.undo() }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

            StudioModals(vm)
        }
    }
}

@Composable
private fun TopBar(vm: StudioViewModel, onPickVoiceover: () -> Unit) {
    var moreOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val aspect = vm.proj.optJSONObject("meta")?.optString("aspect") ?: "16:9"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(KmColors.PanelDark)
            .border(width = 0.5.dp, color = KmColors.Border)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(KmColors.Accent, KmColors.AccentOrange)))
            )
            Text("KathaMotion", color = KmColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            // Auto-save status indicator dot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(KmColors.InputBg)
                    .border(1.dp, if (vm.isSaving) Color(0x88F5A623) else Color(0x5522C55E), RoundedCornerShape(99.dp))
                    .clickable { vm.activeModal = StudioModal.PROJECTS }
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (vm.isSaving) KmColors.ClipGold else Color(0xFF22C55E))
                )
                Text(
                    if (vm.isSaving) "Saving" else "Saved",
                    color = if (vm.isSaving) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(KmColors.Panel2)
                    .border(1.dp, KmColors.Border, RoundedCornerShape(99.dp))
                    .padding(2.dp)
            ) {
                val sAct = vm.isSimpleMode
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (sAct) KmColors.Accent else Color.Transparent)
                        .clickable {
                            vm.isSimpleMode = true
                            if (vm.activeTab == InspectorTab.JSON) vm.activeTab = InspectorTab.SCENE
                        }
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) { Text("Easy", color = if (sAct) KmColors.OnAccent else KmColors.Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold) }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (!sAct) KmColors.Accent else Color.Transparent)
                        .clickable { vm.isSimpleMode = false }
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) { Text("Pro", color = if (!sAct) KmColors.OnAccent else KmColors.Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold) }
            }
        }

        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KmButton("New", { vm.activeModal = StudioModal.NEW_WIZARD }, primary = true)
            KmButton("Search", { vm.activeModal = StudioModal.QUICK_SEARCH }, teal = true, icon = Icons.Rounded.Search)
            KmButton("Projects", { vm.activeModal = StudioModal.PROJECTS })
            KmButton("Vault", { vm.activeModal = StudioModal.VAULT })
            KmButton("Storyboard", { vm.activeModal = StudioModal.STORYBOARD })
            KmButton("Script → Shots", { vm.activeModal = StudioModal.SCRIPT_GEN }, teal = true)
            val undoBtnLbl = when {
                vm.lastUndoLabel.isNotBlank() && vm.historyCount > 0 -> "Undo: ${vm.lastUndoLabel.take(12)}"
                vm.historyCount > 0 -> "Undo ${vm.historyCount}"
                else -> "Undo"
            }
            KmButton(
                undoBtnLbl,
                { if (!vm.undo()) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )
            KmButton(
                if (vm.redoCount > 0) "Redo ${vm.redoCount}" else "Redo",
                { if (!vm.redo()) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )
            KmButton(aspect, { vm.toggleAspect() })
            KmButton("Voiceover", onPickVoiceover)
            Box {
                KmButton("More ▾", { moreOpen = true })
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }, modifier = Modifier.background(KmColors.Panel)) {
                    DropdownMenuItem(text = { Text("Save Restore Checkpoint", color = Color(0xFFFDE68A), fontSize = 11.sp) }, onClick = { vm.saveCheckpoint(null); moreOpen = false })
                    DropdownMenuItem(text = { Text("Smart Reframe (16:9 ↔ 9:16)", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.smartReframe(); moreOpen = false })
                    DropdownMenuItem(text = { Text("Auto-Direct Story", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.autoDirectStory(); moreOpen = false })
                    DropdownMenuItem(text = { Text("Toggle Green Screen", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.toggleGreenScreen(); moreOpen = false })
                    DropdownMenuItem(text = { Text("Copy Master Prompt", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.copyToClipboard(vm.promptsData.optString("master"), "Master Prompt copied!"); moreOpen = false })
                    DropdownMenuItem(text = { Text("Native Controls & Help", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.activeModal = StudioModal.SHORTCUTS; moreOpen = false })
                }
            }
            KmButton("Export MP4", { vm.activeTab = InspectorTab.EXPORT }, primary = true)
        }
    }
}

@Composable
private fun StagePane(vm: StudioViewModel, modifier: Modifier) {
    val _rev = vm.revision
    val inst = vm.curInst()
    val total = vm.totalDuration()

    Column(modifier = modifier.background(KmColors.Bg)) {
        // Stage Toolbar + Floating Actor Quick Bar (strictly outside the video canvas)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KmColors.PanelDark)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(KmColors.Panel)
                    .border(1.dp, KmColors.Border, RoundedCornerShape(99.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KmButton("Select", { vm.stageTool = "select" }, teal = vm.stageTool == "select", icon = Icons.Rounded.NearMe)
                KmButton("Pan", { vm.stageTool = "pan" }, teal = vm.stageTool == "pan", icon = Icons.Rounded.OpenWith)
                KmButton("Reset", { vm.resetCamera() })
                if (vm.stageViewScale > 1.02f || kotlin.math.abs(vm.stageViewPanX) > 4f || kotlin.math.abs(vm.stageViewPanY) > 4f) {
                    KmButton(String.format(Locale.US, "%.1fx", vm.stageViewScale), { vm.resetStageInspect() }, active = true, icon = Icons.Rounded.ZoomIn)
                }
                KmButton("Gizmos", { vm.showGizmos = !vm.showGizmos }, active = vm.showGizmos)
                KmButton(if (vm.fastPreview) "Fast" else "HQ", { vm.fastPreview = !vm.fastPreview }, teal = vm.fastPreview, icon = if (vm.fastPreview) Icons.Rounded.Speed else Icons.Rounded.HighQuality)
                if (!vm.isSimpleMode) {
                    Text(vm.perfBadgeText, color = KmColors.Muted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
            if (inst != null) {
                val isAutoWalk = inst.optBoolean("autoWalk", true)
                Row(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(KmColors.Panel)
                        .border(1.dp, KmColors.ClipGold.copy(alpha = 0.45f), RoundedCornerShape(99.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(inst.optString("actor"), color = Color(0xFFFDE68A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    KmButton("←", { vm.walkInDirection("left") }, teal = inst.optDouble("x1", inst.optDouble("x", 0.5)) < inst.optDouble("x", 0.5) - 0.02)
                    KmButton("→", { vm.walkInDirection("right") }, teal = inst.optDouble("x1", inst.optDouble("x", 0.5)) > inst.optDouble("x", 0.5) + 0.02)
                    KmButton("↓", { vm.walkInDirection("toward") }, teal = inst.optString("walk_mode") == "toward")
                    KmButton("↑", { vm.walkInDirection("away") }, teal = inst.optString("walk_mode") == "away")
                    KmButton("Walk", { vm.applyPrebuiltAction("walk") }, teal = inst.optString("motion") == "walk")
                    KmButton("Run", { vm.applyPrebuiltAction("run") }, teal = inst.optString("motion") == "run")
                    KmButton(if (isAutoWalk) "AutoWalk" else "Static", { vm.mutateProject { _ -> inst.put("autoWalk", !isAutoWalk) } }, active = isAutoWalk)
                    KmButton("Flip", { vm.mutateProject { _ -> inst.put("facing", if (inst.optInt("facing", 1) >= 0) -1 else 1) } })
                    KmButton(if (inst.optBoolean("talking", false)) "Talk On" else "Talk", { vm.mutateProject { _ -> inst.put("talking", !inst.optBoolean("talking", false)) } }, active = inst.optBoolean("talking", false))
                    KmButton("Copy", { vm.copyActorPose() })
                    KmButton("Paste", { vm.pasteActorPose() }, teal = vm.copiedPoseJson != null)
                    KmButton("Z-", { vm.shiftActorZ(-1) })
                    KmButton("Z+", { vm.shiftActorZ(1) })
                    KmButton("Dup", { vm.duplicateActiveActor() })
                    val isLocked = inst.optBoolean("locked", false)
                    val isHidden = inst.optBoolean("hidden", false)
                    KmButton("", { vm.toggleActorLock(vm.activeInstIdx) }, active = isLocked, icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen)
                    KmButton("", { vm.toggleActorHidden(vm.activeInstIdx) }, danger = isHidden, icon = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility)
                    KmButton("Anim →", { vm.activeTab = InspectorTab.ANIM }, teal = true)
                }
            }
        }

        // Unobstructed Stage Preview Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Brush.radialGradient(listOf(Color(0xFF15161B), Color(0xFF070709))))
                .padding(6.dp),
            contentAlignment = Alignment.Center
        ) {
            val isVert = vm.proj.optJSONObject("meta")?.optString("aspect") == "9:16"
            StageCanvasView(
                vm = vm,
                modifier = Modifier
                    .aspectRatio(if (isVert) 9f / 16f else 16f / 9f)
                    .clip(RoundedCornerShape(9.dp))
                    .border(1.dp, KmColors.Border, RoundedCornerShape(9.dp))
            )
        }

        // Docked Context Strip safely outside the video screen
        if (!vm.isPlaying && !vm.poseMode && !vm.fxDrawMode) {
            CanvasFloatingQuickBar(vm)
        }

        // Timeline Scrubber + Transport Dock (2 rows so the slider is always full-width and visible!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(KmColors.Panel)
                .border(0.5.dp, KmColors.Border)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val shotsArr = vm.proj.optJSONArray("shots")
            val shotCount = shotsArr?.length() ?: 0
            // Row 1: Always-visible full-width interactive timeline slider with shot boundary ticks
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(color = KmColors.Panel2, shape = RoundedCornerShape(5.dp), border = BorderStroke(1.dp, KmColors.Border)) {
                    Text(
                        fmtTime(vm.playTime),
                        color = Color(0xFFFDE68A), fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Box(modifier = Modifier.weight(1f).height(34.dp), contentAlignment = Alignment.Center) {
                    if (shotsArr != null && total > 0.1f) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 10.dp)) {
                            val midY = size.height * 0.5f
                            var acc = 0f
                            val dPath = Path()
                            for (i in 0 until shotCount) {
                                val sh = shotsArr.optJSONObject(i) ?: continue
                                val dur = sh.optDouble("duration", 4.0).toFloat().coerceAtLeast(0.1f)
                                val isCur = i == vm.activeShotIdx
                                if (i > 0) {
                                    val bx = (acc / total).coerceIn(0f, 1f) * size.width
                                    val tr = sh.optString("transition_in", "cut").ifBlank { "cut" }
                                    if (tr != "cut") {
                                        val trDur = sh.optDouble("transition_dur", 0.48).toFloat().coerceIn(0.15f, minOf(1.5f, dur * 0.85f))
                                        val trW = ((trDur / total) * size.width).coerceAtLeast(8f)
                                        drawRect(
                                            color = Color(0x882DD4BF),
                                            topLeft = Offset(bx, midY - 6f),
                                            size = androidx.compose.ui.geometry.Size(trW.coerceAtMost(size.width - bx), 12f)
                                        )
                                        drawLine(
                                            color = Color(0xFF2DD4BF),
                                            start = Offset(bx, midY - 9f),
                                            end = Offset(bx, midY + 9f),
                                            strokeWidth = 2.8f
                                        )
                                    } else {
                                        drawLine(
                                            color = Color(0xFF94A3B8).copy(alpha = 0.72f),
                                            start = Offset(bx, midY - 6f),
                                            end = Offset(bx, midY + 6f),
                                            strokeWidth = 2f
                                        )
                                    }
                                }
                                // Amber diamond markers for actor acting beats[] / animation queue
                                val cast = sh.optJSONArray("cast")
                                if (cast != null) {
                                    for (ci in 0 until cast.length()) {
                                        val beats = cast.optJSONObject(ci)?.optJSONArray("beats") ?: continue
                                        for (bi in 0 until beats.length()) {
                                            val bt = beats.optJSONObject(bi) ?: continue
                                            val beatSec = when {
                                                bt.has("at") -> bt.optDouble("at", -1.0).toFloat()
                                                bt.has("t") -> bt.optDouble("t", -1.0).toFloat() * dur
                                                else -> -1f
                                            }
                                            if (beatSec in 0f..dur) {
                                                val gx = ((acc + beatSec) / total).coerceIn(0f, 1f) * size.width
                                                val r = if (isCur) 5.2f else 3.8f
                                                val cy = midY - 10f
                                                dPath.reset()
                                                dPath.moveTo(gx, cy - r); dPath.lineTo(gx + r, cy)
                                                dPath.lineTo(gx, cy + r); dPath.lineTo(gx - r, cy); dPath.close()
                                                drawPath(dPath, color = Color(0xFFF59E0B).copy(alpha = if (isCur) 0.98f else 0.58f))
                                            }
                                        }
                                    }
                                }
                                // Cyan diamond markers for sfx_cues[]
                                val sfxArr = sh.optJSONArray("sfx_cues")
                                if (sfxArr != null) {
                                    for (si in 0 until sfxArr.length()) {
                                        val cue = sfxArr.optJSONObject(si) ?: continue
                                        val ct = if (cue.has("at")) cue.optDouble("at", 0.0).toFloat()
                                            else cue.optDouble("t", 0.0).toFloat() * dur
                                        val gx = ((acc + ct.coerceIn(0f, dur)) / total).coerceIn(0f, 1f) * size.width
                                        val r = if (isCur) 4.8f else 3.5f
                                        val cy = midY + 10f
                                        dPath.reset()
                                        dPath.moveTo(gx, cy - r); dPath.lineTo(gx + r, cy)
                                        dPath.lineTo(gx, cy + r); dPath.lineTo(gx - r, cy); dPath.close()
                                        drawPath(dPath, color = Color(0xFF2DD4BF).copy(alpha = if (isCur) 0.98f else 0.58f))
                                    }
                                }
                                acc += dur
                            }
                        }
                    }
                    Slider(
                        value = vm.playTime.coerceIn(0f, total.coerceAtLeast(0.5f)),
                        onValueChange = { vm.seekTo(it) },
                        valueRange = 0f..total.coerceAtLeast(0.5f),
                        modifier = Modifier.fillMaxWidth().height(28.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = KmColors.Accent,
                            inactiveTrackColor = Color(0xFF2B2D36)
                        )
                    )
                }
                Surface(color = KmColors.Panel2, shape = RoundedCornerShape(5.dp), border = BorderStroke(1.dp, KmColors.Border)) {
                    Text(
                        "${fmtTime(total)} · S${vm.activeShotIdx + 1}/$shotCount",
                        color = KmColors.Text, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            // Row 2: Compact scrollable transport & monitor toggles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KmButton(if (vm.isPlaying) "Pause" else "Play", { vm.togglePlay() }, primary = true, icon = if (vm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow)
                KmButton("Shot", { vm.previewActiveShotWithAudio() }, teal = true, icon = Icons.Rounded.PlayArrow)
                if (!vm.isSimpleMode) {
                    KmButton("-1f", { vm.stepFrame(-1) })
                    KmButton("+1f", { vm.stepFrame(1) })
                }
                KmButton("Prev", { vm.prevShot() })
                KmButton("Next", { vm.nextShot() })
                KmButton("Loop", { vm.toggleLoopShot() }, active = vm.loopShot)
                if (!vm.isSimpleMode) {
                    KmButton("Onion", { vm.showOnionSkin = !vm.showOnionSkin }, teal = vm.showOnionSkin)
                    KmButton("Safe", { vm.showSafeZones = !vm.showSafeZones }, active = vm.showSafeZones)
                    KmButton("Tracks", { vm.showMultiTrack = !vm.showMultiTrack }, teal = vm.showMultiTrack)
                }
                KmButton("-0.5s", { vm.nudgeShotDuration(-0.5f) })
                KmButton("+0.5s", { vm.nudgeShotDuration(0.5f) })
                KmButton("BGM", { vm.bgmOn = !vm.bgmOn; vm.syncAudioSettings() }, active = vm.bgmOn)
                KmButton("SFX", { vm.sfxOn = !vm.sfxOn; vm.syncAudioSettings() }, active = vm.sfxOn)
                KmButton("TTS", { vm.ttsOn = !vm.ttsOn; vm.syncAudioSettings() }, active = vm.ttsOn)
                KmButton("Sub", { vm.showCaptions = !vm.showCaptions }, active = vm.showCaptions)
                if (!vm.isSimpleMode) {
                    KmButton("Guides", { vm.showGuides = !vm.showGuides }, active = vm.showGuides)
                    KmButton("Pose", { vm.poseMode = !vm.poseMode; if (vm.poseMode) vm.fxDrawMode = false }, teal = vm.poseMode)
                    KmButton("FX Draw", { vm.fxDrawMode = !vm.fxDrawMode; if (vm.fxDrawMode) vm.poseMode = false }, active = vm.fxDrawMode)
                    KmButton("Proxy", { vm.proxyPreview = !vm.proxyPreview }, active = vm.proxyPreview)
                }
                KmButton("Full", { vm.isFullscreen = true })
            }
            if (vm.poseMode) PoseModeBar(vm)
            if (vm.fxDrawMode) FxDrawToolbar(vm)
            // Row 3: Inline Quick Caption editor for active shot
            val activeShot = vm.curShot()
            if (activeShot != null) {
                val useNarrCap = vm.isUsingNarratedCaptions()
                val capVal = ProjectEngine.resolveCaptionText(vm.proj, activeShot)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(KmColors.InputBg)
                        .border(1.dp, KmColors.Border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (useNarrCap) Color(0xFF12231B) else KmColors.Panel2)
                            .border(1.dp, if (useNarrCap) KmColors.Ok else KmColors.Border, RoundedCornerShape(4.dp))
                            .clickable { vm.setUseNarratedCaptions(!useNarrCap) }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            if (useNarrCap) "TTS→CAP ON" else "CAP",
                            color = if (useNarrCap) Color(0xFF86EFAC) else KmColors.Accent2,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    BasicTextField(
                        value = capVal,
                        onValueChange = { vm.updateActiveShotCaption(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = KmColors.Text, fontSize = 10.5.sp),
                        cursorBrush = SolidColor(KmColors.Accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (capVal.isEmpty()) {
                                    Text(
                                        if (useNarrCap) "Tap to type narrated TTS caption…" else "Tap to type custom caption…",
                                        color = Color(0xFF6B7280),
                                        fontSize = 10.sp
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    Text(
                        String.format(Locale.US, "%.1fs", activeShot.optDouble("duration", 3.0)),
                        color = Color(0xFFFDE68A),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun StageCanvasView(vm: StudioViewModel, modifier: Modifier) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val pt = vm.playTime
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(vm.snapGuideX, vm.snapGuideY) {
        if (vm.snapGuideX != null || vm.snapGuideY != null) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    Box(
        modifier = modifier
            .pointerInput(vm.activeShotIdx, vm.activeInstIdx, vm.stageTool, vm.poseMode, vm.fxDrawMode, vm.selectedPropIdx) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragged = false
                    var usedMultiTouch = false
                    var totalDist = 0f
                    var prevPos = down.position
                    val cw = size.width.toFloat().coerceAtLeast(1f)
                    val chH = size.height.toFloat().coerceAtLeast(1f)
                    val ptAtDown = vm.playTime
                    fun toCanvasPos(p: Offset): Offset {
                        val s = vm.stageViewScale.coerceAtLeast(1f)
                        return Offset(
                            (p.x - cw * 0.5f - vm.stageViewPanX) / s + cw * 0.5f,
                            (p.y - chH * 0.5f - vm.stageViewPanY) / s + chH * 0.5f
                        )
                    }
                    val downCanvas = toCanvasPos(down.position)
                    val downNx = downCanvas.x / cw
                    val downNy = downCanvas.y / chH

                    // FX Draw Grease-Pencil stroke mode
                    if (vm.fxDrawMode) {
                        val wDown = vm.renderer.screenToWorldNorm(vm.proj, vm.activeShotIdx, ptAtDown, downCanvas.x, downCanvas.y, cw, chH)
                        vm.beginFxStroke(wDown.first, wDown.second)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val p = ev.changes.filter { it.pressed }
                            if (p.isEmpty()) break
                            val ch = p.first()
                            ch.consume()
                            val cNow = toCanvasPos(ch.position)
                            val wNow = vm.renderer.screenToWorldNorm(vm.proj, vm.activeShotIdx, ptAtDown, cNow.x, cNow.y, cw, chH)
                            vm.appendFxStroke(wNow.first, wNow.second)
                        }
                        vm.finishDragCommit()
                        return@awaitEachGesture
                    }

                    val activePoseHandle = if (vm.poseMode && vm.stageTool == "select") {
                        vm.renderer.hitTestPoseHandle(vm.proj, vm.activeShotIdx, vm.activeInstIdx, downNx, downNy, cw, chH, ptAtDown)
                    } else null
                    val draggingEnd = activePoseHandle == null && vm.stageTool == "select" && vm.renderer.hitTestEndHandle(
                        vm.proj, vm.activeShotIdx, vm.activeInstIdx, downNx, downNy, canvasW = cw, canvasH = chH, playTime = ptAtDown
                    )
                    val draggingCurve = activePoseHandle == null && !draggingEnd && vm.stageTool == "select" && vm.renderer.hitTestCurveHandle(
                        vm.proj, vm.activeShotIdx, vm.activeInstIdx, downNx, downNy, canvasW = cw, canvasH = chH, playTime = ptAtDown
                    )
                    val hitPropIdx = if (activePoseHandle == null && !draggingEnd && !draggingCurve && vm.stageTool == "select") {
                        vm.renderer.hitTestPropAtPoint(vm.proj, vm.activeShotIdx, downNx, downNy, cw, chH, ptAtDown)
                    } else -1
                    if (hitPropIdx >= 0) {
                        vm.selectedPropIdx = hitPropIdx
                        vm.canvasSelectionMode = "prop"
                    }

                    vm.isDraggingWalkArrow = draggingEnd

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            if (!usedMultiTouch && vm.isDraggingWalkArrow) {
                                vm.isDraggingWalkArrow = false
                            }
                            usedMultiTouch = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (vm.stageTool == "pan") {
                                if (kotlin.math.abs(zoom - 1f) > 0.004f) vm.zoomCameraBy(zoom)
                                if (pan != Offset.Zero) vm.panCameraBy(-pan.x * 2.0f, -pan.y * 2.0f)
                            } else {
                                if (kotlin.math.abs(zoom - 1f) > 0.004f || pan != Offset.Zero) {
                                    vm.inspectStageBy(zoom, pan.x, pan.y)
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!usedMultiTouch) {
                            val ch = pressed.first()
                            val delta = ch.position - prevPos
                            val prevScreen = toCanvasPos(prevPos)
                            val nowScreen = toCanvasPos(ch.position)
                            prevPos = ch.position
                            totalDist += delta.getDistance()
                            if (dragged || totalDist > slop) {
                                dragged = true
                                ch.consume()
                                if (vm.stageTool == "select") {
                                    val wPrev = vm.renderer.screenToWorldNorm(vm.proj, vm.activeShotIdx, vm.playTime, prevScreen.x, prevScreen.y, cw, chH)
                                    val wNow = vm.renderer.screenToWorldNorm(vm.proj, vm.activeShotIdx, vm.playTime, nowScreen.x, nowScreen.y, cw, chH)
                                    val inst = vm.curInst()
                                    if (activePoseHandle != null && inst != null) {
                                        val facing = if (inst.optInt("facing", 1) < 0) -1f else 1f
                                        val (curOx, curOy) = com.kathamotion.studio.nativeapp.render.AnimationEnhancers.getPoseHandleOffset(inst, activePoseHandle)
                                        val dxPx = (wNow.first - wPrev.first) * 950f * facing
                                        val dyPx = (wNow.second - wPrev.second) * 530f
                                        vm.updatePoseHandleDrag(activePoseHandle, curOx + dxPx, curOy + dyPx)
                                    } else if (draggingEnd && inst != null) {
                                        vm.dragActorEndTo(wNow.first, wNow.second + 0.045f)
                                    } else if (draggingCurve && inst != null) {
                                        vm.mutateProject(recordHistory = false) { _ ->
                                            inst.put("path_cx", wNow.first.coerceIn(0.04f, 0.96f).toDouble())
                                            inst.put("path_cy", (wNow.second + 0.045f).coerceIn(0.10f, 0.98f).toDouble())
                                        }
                                    } else if (hitPropIdx >= 0) {
                                        vm.selectedPropIdx = hitPropIdx
                                        vm.moveSelectedProp(wNow.first, wNow.second + 0.03f)
                                    } else if (inst != null) {
                                        val nx = inst.optDouble("x", 0.5).toFloat() + (wNow.first - wPrev.first)
                                        val ny = inst.optDouble("y", 0.83).toFloat() + (wNow.second - wPrev.second)
                                        vm.dragActorTo(nx, ny)
                                    }
                                } else if (vm.stageTool == "pan") {
                                    vm.panCameraBy(-delta.x * 2.2f, -delta.y * 2.2f)
                                }
                            }
                        }
                    }

                    vm.isDraggingWalkArrow = false
                    if (usedMultiTouch || dragged) {
                        vm.finishDragCommit()
                    } else if (hitPropIdx < 0) {
                        vm.selectedPropIdx = -1
                        vm.selectActorAtPoint(downNx, downNy, cw, chH)
                    }
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = vm.stageViewScale,
                    scaleY = vm.stageViewScale,
                    translationX = vm.stageViewPanX,
                    translationY = vm.stageViewPanY
                )
        ) {
            val t0 = System.nanoTime()
            val nativeC = drawContext.canvas.nativeCanvas
            val wInt = size.width.toInt().coerceAtLeast(1)
            val hInt = size.height.toInt().coerceAtLeast(1)
            try {
                if (vm.proxyPreview && wInt > 420 && hInt > 240) {
                    val pw = (wInt * 0.6f).toInt().coerceAtLeast(320)
                    val ph = (hInt * 0.6f).toInt().coerceAtLeast(180)
                    val pBmp = android.graphics.Bitmap.createBitmap(pw, ph, android.graphics.Bitmap.Config.ARGB_8888)
                    try {
                        val pc = android.graphics.Canvas(pBmp)
                        val liveWordIdx = if (vm.isPlaying) vm.getLiveSpokenWordIndex() else null
                        vm.renderer.renderFrame(
                            canvas = pc, w = pw, h = ph, proj = vm.proj, playTime = pt,
                            isPlaying = vm.isPlaying, activeShotIdx = vm.activeShotIdx, selectedInstIdx = vm.activeInstIdx,
                            showGizmos = vm.showGizmos, showCamBox = vm.showCamBox, showGuides = vm.showGuides,
                            showCaptions = vm.showCaptions, fastPreview = true, suppressOverlays = false,
                            freezeSelectedAtStart = vm.isDraggingWalkArrow,
                            lipSyncLevel = if (vm.isPlaying) vm.audio.getLiveLipSyncLevel() else null,
                            showOnionSkin = vm.showOnionSkin, showSafeZones = vm.showSafeZones,
                            snapGuideX = vm.snapGuideX, snapGuideY = vm.snapGuideY,
                            selectedPropIdx = vm.selectedPropIdx, showPoseHandles = vm.poseMode,
                            activeWordOverride = liveWordIdx
                        )
                        nativeC.drawBitmap(pBmp, null, android.graphics.RectF(0f, 0f, size.width, size.height), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                    } finally {
                        pBmp.recycle()
                    }
                } else {
                    val liveWordIdx = if (vm.isPlaying) vm.getLiveSpokenWordIndex() else null
                    vm.renderer.renderFrame(
                        canvas = nativeC, w = wInt, h = hInt, proj = vm.proj, playTime = pt,
                        isPlaying = vm.isPlaying, activeShotIdx = vm.activeShotIdx, selectedInstIdx = vm.activeInstIdx,
                        showGizmos = vm.showGizmos, showCamBox = vm.showCamBox, showGuides = vm.showGuides,
                        showCaptions = vm.showCaptions, fastPreview = vm.fastPreview, suppressOverlays = false,
                        freezeSelectedAtStart = vm.isDraggingWalkArrow,
                        lipSyncLevel = if (vm.isPlaying) vm.audio.getLiveLipSyncLevel() else null,
                        showOnionSkin = vm.showOnionSkin, showSafeZones = vm.showSafeZones,
                        snapGuideX = vm.snapGuideX, snapGuideY = vm.snapGuideY,
                        selectedPropIdx = vm.selectedPropIdx, showPoseHandles = vm.poseMode,
                        activeWordOverride = liveWordIdx
                    )
                }
            } catch (t: Throwable) {
                val errP = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.parseColor("#FCA5A5")
                    textSize = 22f
                }
                nativeC.drawColor(android.graphics.Color.parseColor("#111827"))
                val msg = "Render error: ${t.javaClass.simpleName}: ${t.message.orEmpty()}"
                msg.chunked(46).take(4).forEachIndexed { idx, line ->
                    nativeC.drawText(line, 16f, hInt * 0.35f + idx * 28f, errP)
                }
            }
            val ms = (System.nanoTime() - t0) / 1_000_000f
            if (!vm.isSimpleMode) {
                val fps = if (ms > 0.5f) (1000f / ms).toInt().coerceAtMost(60) else 60
                vm.perfBadgeText = String.format(Locale.US, "%.1fms · ~%dfps%s", ms, fps, if (vm.proxyPreview) " (P)" else "")
            }
        }
        if (vm.isFullscreen && (vm.stageViewScale > 1.02f || kotlin.math.abs(vm.stageViewPanX) > 4f || kotlin.math.abs(vm.stageViewPanY) > 4f)) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xEB15161B))
                    .border(1.dp, KmColors.TealBorder, RoundedCornerShape(99.dp))
                    .clickable { vm.resetStageInspect() }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "${String.format(Locale.US, "%.1fx", vm.stageViewScale)} · Reset",
                    color = Color(0xFFDBEAFE),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InspectorPane(
    vm: StudioViewModel,
    onPickJson: () -> Unit,
    onPickVoiceover: () -> Unit,
    onPickBgImage: () -> Unit,
    onPickWatermark: () -> Unit,
    onRequestMic: () -> Unit,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .background(KmColors.Panel)
            .border(0.5.dp, KmColors.Border)
    ) {
        val visibleTabs = if (vm.isSimpleMode) {
            InspectorTab.entries.filter { it != InspectorTab.JSON }
        } else {
            InspectorTab.entries
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KmColors.PanelDark)
                .border(0.5.dp, KmColors.Border)
        ) {
            visibleTabs.forEach { tab ->
                val active = vm.activeTab == tab
                val displayLbl = if (vm.isSimpleMode) when (tab) {
                    InspectorTab.SCENE -> "Look"
                    InspectorTab.RIG -> "Cast"
                    InspectorTab.ANIM -> "Anim"
                    InspectorTab.AUDIO -> "Voice"
                    InspectorTab.EXPORT -> "Export"
                    else -> tab.label
                } else tab.label
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (active) KmColors.CrimsonBg else Color.Transparent)
                        .clickable {
                            vm.activeTab = tab
                            if (tab == InspectorTab.JSON) vm.syncJsonFromScope(force = true)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        displayLbl,
                        color = if (active) KmColors.Accent else KmColors.Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 2.dp),
                        maxLines = 1
                    )
                    Box(Modifier.fillMaxWidth().height(2.5.dp).background(if (active) KmColors.Accent else Color.Transparent))
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (vm.activeTab) {
                InspectorTab.SCENE -> SceneInspectorTab(vm, onPickBgImage)
                InspectorTab.RIG -> RigInspectorTab(vm)
                InspectorTab.ANIM -> AnimationInspectorTab(vm)
                InspectorTab.AUDIO -> AudioInspectorTab(vm, onPickVoiceover, onRequestMic)
                InspectorTab.JSON -> JsonInspectorTab(vm, onPickJson)
                InspectorTab.EXPORT -> ExportInspectorTab(vm, onPickWatermark)
            }
        }
    }
}

@Composable
private fun TimelineBar(vm: StudioViewModel) {
    val _rev = vm.revision
    val shots = vm.proj.optJSONArray("shots")
    val shotList = (0 until (shots?.length() ?: 0)).map { shots!!.getJSONObject(it) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KmColors.PanelDark)
            .border(0.5.dp, KmColors.Border)
    ) {
        if (vm.showMultiTrack && shotList.isNotEmpty()) {
            MultiTrackDrawer(vm, shotList)
        }
        val activeTrans = shotList.getOrNull(vm.activeShotIdx)?.optString("transition_in", "cut")?.ifBlank { "cut" } ?: "cut"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("TIMELINE · ${shotList.size} SHOTS", color = KmColors.Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("+ Shot", { vm.addShot() }, teal = true)
                KmButton("+ Cont", { vm.addContinueShot() }, active = true)
                KmButton("+ React", { vm.addReactionShot() })
                KmButton("Rev", { vm.addReverseShot() })
                KmButton("FX", { vm.openTransitionPicker(vm.activeShotIdx) }, active = activeTrans != "cut")
                KmButton("Split", { vm.splitCurrentShot() })
                KmButton("Tracks", { vm.showMultiTrack = !vm.showMultiTrack }, teal = vm.showMultiTrack)
                KmButton("<", { vm.moveShot(vm.activeShotIdx, vm.activeShotIdx - 1) })
                KmButton(">", { vm.moveShot(vm.activeShotIdx, vm.activeShotIdx + 1) })
                KmButton("Dup", { vm.duplicateCurrentShot() })
                KmButton("Thumb", { vm.exportThumbnailPng() })
                KmButton("Del", { vm.deleteCurrentShot() }, danger = true)
            }
        }
        val tlHaptics = LocalHapticFeedback.current
        val tlListState = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(vm.activeShotIdx, shotList.size) {
            if (shotList.isNotEmpty()) {
                tlListState.animateScrollToItem(vm.activeShotIdx.coerceIn(0, shotList.lastIndex))
            }
        }
        LazyRow(
            state = tlListState,
            modifier = Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(shotList) { idx, sh ->
                val active = idx == vm.activeShotIdx
                val sid = sh.optString("id", "shot_$idx")
                val thumb = vm.shotThumbnails[sid]
                val camType = sh.optJSONObject("camera")?.optString("shot_type") ?: "wide"
                val dur = sh.optDouble("duration", 3.0)
                val hasMic = vm.audio.shotMicFiles.containsKey(sid)
                val hasTts = vm.audio.shotTtsFiles.containsKey(sid)
                val beats = (sh.optJSONArray("cast")?.let { c ->
                    (0 until c.length()).sumOf { c.optJSONObject(it)?.optJSONArray("beats")?.length() ?: 0 }
                } ?: 0)
                val sfxCnt = sh.optJSONArray("sfx_cues")?.length() ?: 0
                var dragAccumX by remember(sid) { mutableStateOf(0f) }
                var isReordering by remember(sid) { mutableStateOf(false) }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (idx == 0) {
                        TransitionBridgePill(
                            shot = sh,
                            isIntro = true,
                            onClick = { vm.openTransitionPicker(0) }
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(150.dp)
                            .height(82.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isReordering) Color(0xFF2B2D36) else if (active) Color(0xFF231F18) else KmColors.Panel2)
                            .border(if (isReordering) 2.5.dp else 2.dp, if (isReordering) KmColors.Accent2 else if (active) KmColors.ClipGold else KmColors.Border, RoundedCornerShape(7.dp))
                            .clickable { vm.jumpToShot(idx) }
                            .pointerInput(sid, idx, shotList.size) {
                                val stepPx = 110f * density
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        isReordering = true
                                        dragAccumX = 0f
                                        tlHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.jumpToShot(idx)
                                    },
                                    onDragEnd = { isReordering = false; dragAccumX = 0f },
                                    onDragCancel = { isReordering = false; dragAccumX = 0f },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragAccumX += dragAmount.x
                                        val cur = vm.activeShotIdx
                                        if (dragAccumX > stepPx && cur < shotList.lastIndex) {
                                            vm.moveShot(cur, cur + 1)
                                            dragAccumX -= stepPx
                                        } else if (dragAccumX < -stepPx && cur > 0) {
                                            vm.moveShot(cur, cur - 1)
                                            dragAccumX += stepPx
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                val badgeCol = if (active) Color(0xFFFDE68A) else KmColors.Muted
                                Text("SHOT ${idx + 1}${if (beats > 0) " ◆$beats" else ""}${if (sfxCnt > 0) " ♪$sfxCnt" else ""}", color = badgeCol, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                if (hasMic) Icon(Icons.Rounded.Mic, contentDescription = null, tint = badgeCol, modifier = Modifier.size(9.dp))
                                if (hasTts) Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = badgeCol, modifier = Modifier.size(9.dp))
                            }
                            Text(String.format(Locale.US, "%.1fs", dur), color = KmColors.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        if (thumb != null) {
                            Image(
                                thumb.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(4.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(4.dp)).background(KmColors.InputBg),
                                contentAlignment = Alignment.Center
                            ) { Text("No preview", color = KmColors.Muted, fontSize = 8.5.sp) }
                        }
                        Text("${humanizeId(sh.optString("scene"))} • ${humanizeId(camType)}", color = KmColors.Text, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (idx < shotList.lastIndex) {
                        TransitionBridgePill(
                            shot = shotList[idx + 1],
                            isIntro = false,
                            onClick = { vm.openTransitionPicker(idx + 1) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TransitionBridgePill(
    shot: org.json.JSONObject,
    isIntro: Boolean,
    onClick: () -> Unit
) {
    val trId = shot.optString("transition_in", "cut").ifBlank { "cut" }
    val trDur = shot.optDouble("transition_dur", 0.48).toFloat().coerceIn(0.15f, 1.50f)
    val spec = ProjectEngine.findTransitionSpec(trId)
    val isFx = trId != "cut"
    Box(
        modifier = Modifier
            .width(if (isIntro) 38.dp else 54.dp)
            .height(58.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!isIntro) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(if (isFx) KmColors.Accent2.copy(alpha = 0.72f) else KmColors.Border)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isIntro) 0.dp else 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isFx) Color(0xFF1A222E) else KmColors.Panel2)
                .border(
                    width = if (isFx) 1.5.dp else 1.dp,
                    color = if (isFx) KmColors.Accent2 else KmColors.Border,
                    shape = RoundedCornerShape(8.dp)
                )
                .clickable { onClick() }
                .padding(horizontal = 3.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Icon(
                kmTransitionIcon(trId),
                contentDescription = spec.label,
                tint = if (isFx) Color(0xFFFDE68A) else KmColors.Muted,
                modifier = Modifier.size(13.dp)
            )
            Text(
                if (isIntro && !isFx) "Intro" else spec.shortLabel,
                color = if (isFx) Color(0xFFDBEAFE) else KmColors.Muted,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isFx) {
                Text(
                    String.format(Locale.US, "%.1fs", trDur),
                    color = KmColors.Muted,
                    fontSize = 6.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun MultiTrackDrawer(vm: StudioViewModel, shotList: List<org.json.JSONObject>) {
    val total = vm.totalDuration().coerceAtLeast(0.5f)
    val headFrac = (vm.playTime / total).coerceIn(0f, 1f)
    val actorIds = remember(vm.revision) {
        shotList.flatMap { sh ->
            val cast = sh.optJSONArray("cast") ?: JSONArray()
            (0 until cast.length()).mapNotNull { cast.optJSONObject(it)?.optString("actor")?.takeIf { s -> s.isNotBlank() } }
        }.distinct().take(4)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0C0D10))
            .border(0.5.dp, KmColors.Border)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("MULTI-TRACK MIXER (${actorIds.size} actors · TRANS · TTS · SFX · BGM)", color = KmColors.Accent2, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
            Text("Hide", color = KmColors.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.showMultiTrack = false }.padding(horizontal = 4.dp))
        }

        androidx.compose.runtime.LaunchedEffect(vm.activeShotIdx, vm.voFileName) { vm.refreshWaveformPeaks() }
        DopeSheetWaveformAndBeats(vm, total)

        // Between-shot transition effects lane (tap any segment to pick/edit transition!)
        TrackLaneRow(label = "TRANS", labelColor = KmColors.Accent2, headFrac = headFrac) {
            shotList.forEachIndexed { sIdx, sh ->
                val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.1f)
                val trId = sh.optString("transition_in", "cut").ifBlank { "cut" }
                val spec = ProjectEngine.findTransitionSpec(trId)
                val isFx = trId != "cut"
                Box(
                    modifier = Modifier
                        .weight(dur / total)
                        .fillMaxHeight()
                        .padding(horizontal = 0.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (isFx) Color(0x382DD4BF) else Color(0x169CA3AF))
                        .border(if (isFx) 0.7.dp else 0.dp, if (isFx) KmColors.TealTrack.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(2.dp))
                        .clickable { vm.openTransitionPicker(sIdx) },
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isFx) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 2.dp)
                        ) {
                            Icon(
                                imageVector = kmTransitionIcon(spec.id),
                                contentDescription = null,
                                tint = Color(0xFFA5F3FC),
                                modifier = Modifier.size(8.dp)
                            )
                            Text(
                                spec.shortLabel,
                                color = Color(0xFFA5F3FC),
                                fontSize = 6.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            if (sIdx > 0) " CUT" else " IN",
                            color = KmColors.Muted,
                            fontSize = 6.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Actor animation queue tracks
        actorIds.forEach { aid ->
            TrackLaneRow(label = aid, labelColor = Color(0xFFFDE68A), headFrac = headFrac) {
                shotList.forEachIndexed { sIdx, sh ->
                    val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.1f)
                    val cast = sh.optJSONArray("cast")
                    var foundIdx = -1
                    var foundInst: org.json.JSONObject? = null
                    if (cast != null) {
                        for (ci in 0 until cast.length()) {
                            val c = cast.optJSONObject(ci) ?: continue
                            if (c.optString("actor") == aid) { foundIdx = ci; foundInst = c; break }
                        }
                    }
                    Box(
                        Modifier
                            .weight(dur / total)
                            .fillMaxHeight()
                            .padding(horizontal = 0.5.dp)
                            .clickable {
                                if (foundIdx >= 0) vm.jumpToShotAndSelectActor(sIdx, foundIdx) else vm.jumpToShot(sIdx)
                            }
                    ) {
                        if (foundInst != null) {
                            val beats = foundInst.optJSONArray("beats")
                            if (beats != null && beats.length() > 0) {
                                Row(Modifier.fillMaxSize()) {
                                    var used = 0f
                                    for (bi in 0 until beats.length()) {
                                        val b = beats.optJSONObject(bi) ?: continue
                                        val hold = b.optDouble("hold", 1.2).toFloat().coerceAtLeast(0.2f)
                                        val frac = (hold / dur).coerceAtLeast(0.05f)
                                        used += hold
                                        Box(
                                            Modifier
                                                .weight(frac)
                                                .fillMaxHeight()
                                                .padding(horizontal = 0.5.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (bi % 2 == 0) Color(0xAA8B5CF6) else Color(0xAAEC4899)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(b.optString("icon").ifBlank { b.optString("motion").take(3) }, color = Color.White, fontSize = 7.sp, maxLines = 1)
                                        }
                                    }
                                    if (dur > used + 0.1f) Box(Modifier.weight((dur - used) / dur).fillMaxHeight())
                                }
                            } else {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(0x448B5CF6))
                                        .border(0.5.dp, Color(0x88A78BFA), RoundedCornerShape(2.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(foundInst.optString("motion").take(6), color = KmColors.Text, fontSize = 6.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dialogue / TTS track
        TrackLaneRow(label = "TTS", labelColor = KmColors.ClipGold, headFrac = headFrac) {
            shotList.forEachIndexed { sIdx, sh ->
                val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.1f)
                val txt = sh.optString("tts_text").ifBlank { sh.optString("caption") }
                Box(
                    Modifier
                        .weight(dur / total)
                        .fillMaxHeight()
                        .padding(horizontal = 0.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (txt.isNotBlank()) Color(0x58F5A623) else Color(0x14FFFFFF))
                        .clickable { vm.jumpToShot(sIdx) },
                    contentAlignment = Alignment.Center
                ) {
                    if (txt.isNotBlank()) Text(txt, color = Color(0xFFFEF3C7), fontSize = 6.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }

        // SFX cues track
        TrackLaneRow(label = "SFX", labelColor = KmColors.TealTrack, headFrac = headFrac) {
            shotList.forEachIndexed { sIdx, sh ->
                val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.1f)
                val cues = sh.optJSONArray("sfx_cues")
                Box(
                    Modifier
                        .weight(dur / total)
                        .fillMaxHeight()
                        .padding(horizontal = 0.5.dp)
                        .background(Color(0x142DD4BF))
                        .clickable { vm.jumpToShot(sIdx) }
                ) {
                    if (cues != null && cues.length() > 0) {
                        Canvas(Modifier.fillMaxSize()) {
                            for (ci in 0 until cues.length()) {
                                val cue = cues.optJSONObject(ci) ?: continue
                                val at = cue.optDouble("at", 0.0).toFloat()
                                val x = (at / dur).coerceIn(0.02f, 0.98f) * size.width
                                drawRect(KmColors.TealTrack, Offset(x - 2f, 1f), androidx.compose.ui.geometry.Size(4f, size.height - 2f))
                            }
                        }
                    }
                }
            }
        }

        // BGM track
        TrackLaneRow(label = "BGM", labelColor = Color(0xFF34D399), headFrac = headFrac) {
            shotList.forEachIndexed { sIdx, sh ->
                val dur = sh.optDouble("duration", 3.0).toFloat().coerceAtLeast(0.1f)
                val bgm = sh.optString("bgm").takeIf { it.isNotBlank() && it != "silence" }
                Box(
                    Modifier
                        .weight(dur / total)
                        .fillMaxHeight()
                        .padding(horizontal = 0.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (bgm != null) Color(0x3D34D399) else Color(0x12FFFFFF))
                        .clickable { vm.jumpToShot(sIdx) },
                    contentAlignment = Alignment.Center
                ) {
                    if (bgm != null) Text(bgm, color = Color(0xFFA7F3D0), fontSize = 6.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun TrackLaneRow(
    label: String,
    labelColor: Color,
    headFrac: Float,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            label.take(7),
            color = labelColor,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.width(42.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(KmColors.PanelDark)
        ) {
            Row(Modifier.fillMaxSize(), content = content)
            Row(Modifier.fillMaxSize()) {
                if (headFrac > 0.005f) Box(Modifier.weight(headFrac).fillMaxHeight())
                Box(Modifier.width(1.5.dp).fillMaxHeight().background(Color.White))
                if (1f - headFrac > 0.005f) Box(Modifier.weight(1f - headFrac).fillMaxHeight())
            }
        }
    }
}

internal fun fmtTime(sec: Float): String {
    val s = sec.coerceAtLeast(0f)
    val m = (s / 60f).toInt()
    val r = s % 60f
    return String.format(Locale.US, "%02d:%04.1f", m, r)
}
