package com.kathamotion.studio.nativeapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WebAsset
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val KmRed = Color(0xFFF04438)
private val KmCoral = Color(0xFFFF6B4A)

/**
 * Full KineMaster-inspired Landscape Studio Workstation.
 * Preserves 100% of all KathaMotion tools across 4 clean zones:
 * 1) Slim Top Utility Strip (Project, Mode, Aspect, Quick Wizards, top-right Export)
 * 2) Left Tool Rail (Undo/Redo, Split, Layers, Stage Overlays, Studio Tools, Fullscreen)
 * 3) Center 16:9 / 9:16 Stage Monitor + Inline Caption Strip + Vertical Transport Column
 * 4) Right KineMaster Radial Wheel Hub & Smart Tabbed Inspector + Bottom Filmstrip Timeline
 */
@Composable
fun KineMasterLandscapeWorkspace(
    vm: StudioViewModel,
    onPickJson: () -> Unit,
    onPickVoiceover: () -> Unit,
    onPickBgImage: () -> Unit,
    onPickWatermark: () -> Unit,
    onRequestMic: () -> Unit
) {
    val topBarInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val midHorizInsets = WindowInsets.displayCutout
        .only(WindowInsetsSides.Horizontal)
    val bottomBarInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    Column(Modifier.fillMaxSize().background(KmColors.Bg)) {
        // 1) Compact Top Bar
        Box(
            Modifier
                .fillMaxWidth()
                .background(KmColors.PanelDark)
                .windowInsetsPadding(topBarInsets)
        ) {
            KmLandscapeTopBar(vm, onPickVoiceover)
        }

        // 2) Main Workspace Row: Left Tool Rail | Stage Monitor | Vertical Play Strip | Right Hub/Inspector
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(midHorizInsets)
        ) {
            val rightPanelW = (maxWidth * 0.37f).coerceIn(274.dp, 384.dp)

            Row(Modifier.fillMaxSize()) {
                KmLeftToolRail(vm)

                KmCenterStageMonitor(
                    vm = vm,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )

                KmVerticalTransportStrip(vm)

                KmRightWheelAndInspector(
                    vm = vm,
                    onPickJson = onPickJson,
                    onPickVoiceover = onPickVoiceover,
                    onPickBgImage = onPickBgImage,
                    onPickWatermark = onPickWatermark,
                    onRequestMic = onRequestMic,
                    modifier = Modifier.width(rightPanelW).fillMaxHeight()
                )
            }
        }

        // 3) KineMaster Filmstrip Timeline & Multi-Track Dock
        Box(
            Modifier
                .fillMaxWidth()
                .background(KmColors.PanelDark)
                .windowInsetsPadding(bottomBarInsets)
        ) {
            KmLandscapeTimelineDock(vm)
        }
    }
}

@Composable
private fun KmLandscapeTopBar(vm: StudioViewModel, onPickVoiceover: () -> Unit) {
    val aspect = vm.proj.optJSONObject("meta")?.optString("aspect") ?: "16:9"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(KmColors.PanelDark)
            .border(0.5.dp, KmColors.Border)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Brand + Auto-Save badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.clickable { vm.activeModal = StudioModal.PROJECTS }
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(KmRed, KmColors.Accent)))
            )
            Text("KathaMotion", color = KmColors.Text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (vm.isSaving) Color(0x33F59E0B) else Color(0x2822C55E))
                    .border(1.dp, if (vm.isSaving) Color(0x88F59E0B) else Color(0x6622C55E), RoundedCornerShape(99.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    if (vm.isSaving) "Saving" else "Saved",
                    color = if (vm.isSaving) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Easy | Pro Mode Pill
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
                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
            ) { Text("Easy", color = if (sAct) KmColors.OnAccent else KmColors.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold) }
            Box(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (!sAct) KmColors.Accent else Color.Transparent)
                    .clickable { vm.isSimpleMode = false }
                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
            ) { Text("Pro", color = if (!sAct) KmColors.OnAccent else KmColors.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold) }
        }

        // Quick Scrollable Bar
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KmButton("New", { vm.activeModal = StudioModal.NEW_WIZARD }, primary = true, icon = Icons.Rounded.Add)
            KmButton("Search", { vm.activeModal = StudioModal.QUICK_SEARCH }, teal = true, icon = Icons.Rounded.Search)
            KmButton("Projects", { vm.activeModal = StudioModal.PROJECTS }, icon = Icons.Rounded.Folder)
            KmButton("Storyboard", { vm.activeModal = StudioModal.STORYBOARD }, icon = Icons.Rounded.ViewCarousel)
            KmButton("Script", { vm.activeModal = StudioModal.SCRIPT_GEN }, teal = true, icon = Icons.Rounded.AutoFixHigh)
            KmButton("Horror", { vm.autoHorrorEdit() }, danger = true, icon = Icons.Rounded.Bolt)
            KmButton("Voices", { vm.activeModal = StudioModal.VOICE_CAST }, active = true, icon = Icons.Rounded.RecordVoiceOver)
            KmButton("Vault", { vm.activeModal = StudioModal.VAULT }, icon = Icons.Rounded.Inventory2)
            KmButton("Voiceover", onPickVoiceover, icon = Icons.Rounded.AudioFile)
            KmButton(aspect, { vm.toggleAspect() })
        }

        // Iconic KineMaster Top-Right Export Button
        val isOnExport = !vm.showKmHub && vm.activeTab == InspectorTab.EXPORT
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(
                    Brush.horizontalGradient(
                        if (isOnExport) listOf(KmColors.Accent, KmCoral)
                        else listOf(KmRed, KmCoral)
                    )
                )
                .clickable { vm.activeTab = InspectorTab.EXPORT }
                .padding(horizontal = 9.dp, vertical = 4.5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Upload,
                contentDescription = "Export",
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
            Text(
                if (vm.isExporting) "${vm.exportPct}%" else "Export",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun KmLeftToolRail(vm: StudioViewModel) {
    val haptics = LocalHapticFeedback.current
    var overlaysMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .background(KmColors.PanelDark)
            .border(0.5.dp, KmColors.Border)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        KmRailButton(
            icon = Icons.Rounded.Undo,
            label = if (vm.historyCount > 0) "Undo ${vm.historyCount}" else "Undo",
            enabled = vm.historyCount > 0,
            onClick = { if (!vm.undo()) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        )
        KmRailButton(
            icon = Icons.Rounded.Redo,
            label = if (vm.redoCount > 0) "Redo ${vm.redoCount}" else "Redo",
            enabled = vm.redoCount > 0,
            onClick = { if (!vm.redo()) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        )
        Box(Modifier.width(26.dp).height(0.8.dp).background(KmColors.Border))

        KmRailButton(
            icon = Icons.Rounded.ContentCut,
            label = "Split",
            teal = true,
            onClick = { vm.splitCurrentShot() }
        )
        KmRailButton(
            icon = Icons.Rounded.ViewAgenda,
            label = "Tracks",
            active = vm.showMultiTrack,
            onClick = {
                vm.timelineCollapsed = false
                vm.showMultiTrack = !vm.showMultiTrack
            }
        )
        Box {
            KmRailButton(
                icon = Icons.Rounded.Visibility,
                label = "View",
                active = vm.poseMode || vm.fxDrawMode || vm.showOnionSkin || vm.showSafeZones,
                onClick = { overlaysMenu = true }
            )
            DropdownMenu(expanded = overlaysMenu, onDismissRequest = { overlaysMenu = false }, modifier = Modifier.background(KmColors.Panel)) {
                DropdownMenuItem(text = { Text("${if (vm.showGizmos) "✓ " else ""}Show Gizmos & Arrows", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.showGizmos = !vm.showGizmos; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.showCamBox) "✓ " else ""}Show Cam Box", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.showCamBox = !vm.showCamBox; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.showSafeZones) "✓ " else ""}Safe Zones (9:16)", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.showSafeZones = !vm.showSafeZones; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.showOnionSkin) "✓ " else ""}Onion Skin Ghost", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.showOnionSkin = !vm.showOnionSkin; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.showGuides) "✓ " else ""}Grid Guides", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.showGuides = !vm.showGuides; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.poseMode) "✓ " else ""}Pose Mode (IK Pins)", color = KmColors.Accent2, fontSize = 11.sp) }, onClick = { vm.poseMode = !vm.poseMode; if (vm.poseMode) vm.fxDrawMode = false; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.fxDrawMode) "✓ " else ""}FX Draw Mode", color = KmColors.ClipGold, fontSize = 11.sp) }, onClick = { vm.fxDrawMode = !vm.fxDrawMode; if (vm.fxDrawMode) vm.poseMode = false; overlaysMenu = false })
                DropdownMenuItem(text = { Text("${if (vm.proxyPreview) "✓ " else ""}Proxy Fast Canvas", color = KmColors.Muted, fontSize = 11.sp) }, onClick = { vm.proxyPreview = !vm.proxyPreview; overlaysMenu = false })
            }
        }
        Box {
            KmRailButton(
                icon = Icons.Rounded.Tune,
                label = "More",
                onClick = { moreMenu = true }
            )
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }, modifier = Modifier.background(KmColors.Panel)) {
                DropdownMenuItem(text = { Text("Save Restore Checkpoint", color = Color(0xFFFDE68A), fontSize = 11.sp) }, onClick = { vm.saveCheckpoint(null); moreMenu = false })
                DropdownMenuItem(text = { Text("Smart Reframe (16:9 ↔ 9:16)", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.smartReframe(); moreMenu = false })
                DropdownMenuItem(text = { Text("Auto-Direct Story", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.autoDirectStory(); moreMenu = false })
                DropdownMenuItem(text = { Text("Auto-Cut to Speakers", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.autoCutToSpeakers(); moreMenu = false })
                DropdownMenuItem(text = { Text("Toggle Green Screen", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.toggleGreenScreen(); moreMenu = false })
                DropdownMenuItem(text = { Text("Copy Master AI Prompt", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.copyToClipboard(vm.promptsData.optString("master"), "Master Prompt copied!"); moreMenu = false })
                DropdownMenuItem(text = { Text("Controls & Help", color = KmColors.Accent2, fontSize = 11.sp) }, onClick = { vm.activeModal = StudioModal.SHORTCUTS; moreMenu = false })
            }
        }
        KmRailButton(
            icon = Icons.Rounded.Fullscreen,
            label = "Full",
            onClick = { vm.isFullscreen = true }
        )
    }
}

@Composable
private fun KmRailButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    teal: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        teal -> KmColors.TealBg
        active -> KmColors.AmberBg
        else -> KmColors.Panel2
    }
    val bd = when {
        teal -> KmColors.TealBorder
        active -> KmColors.ClipGold
        else -> KmColors.Border
    }
    val iconTint = when {
        !enabled -> Color(0xFF525866)
        active -> Color(0xFFFDE68A)
        teal -> Color(0xFFDBEAFE)
        else -> KmColors.Text
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.dp, bd, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            label,
            color = if (!enabled) Color(0xFF525866) else if (active) Color(0xFFFDE68A) else KmColors.Muted,
            fontSize = 7.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun KmCenterStageMonitor(vm: StudioViewModel, modifier: Modifier) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val inst = vm.curInst()
    val shot = vm.curShot()
    var actorQuickOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier.background(KmColors.Bg)) {
        // 1) Docked Stage Viewport Toolbar strictly ABOVE the video screen (Select / Pan / Reset / Fast-HQ)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KmColors.PanelDark)
                .border(0.5.dp, KmColors.Border)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KmButton("Select", { vm.stageTool = "select" }, teal = vm.stageTool == "select", icon = Icons.Rounded.NearMe)
                KmButton("Pan", { vm.stageTool = "pan" }, teal = vm.stageTool == "pan", icon = Icons.Rounded.OpenWith)
                KmButton("Reset", { vm.resetCamera() }, icon = Icons.Rounded.CenterFocusStrong)
                if (vm.stageViewScale > 1.02f || kotlin.math.abs(vm.stageViewPanX) > 4f || kotlin.math.abs(vm.stageViewPanY) > 4f) {
                    KmButton(String.format(Locale.US, "%.1fx Reset", vm.stageViewScale), { vm.resetStageInspect() }, active = true, icon = Icons.Rounded.ZoomIn)
                }
                KmButton(
                    if (vm.fastPreview) "Fast" else "HQ",
                    { vm.fastPreview = !vm.fastPreview },
                    teal = vm.fastPreview,
                    icon = if (vm.fastPreview) Icons.Rounded.Speed else Icons.Rounded.HighQuality
                )
            }
            if (inst != null) {
                KmButton(
                    "Walk & Rig",
                    { actorQuickOpen = !actorQuickOpen },
                    active = actorQuickOpen,
                    icon = if (actorQuickOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown
                )
            }
        }

        // Optional Docked Actor Precision Controls Bar (outside video screen)
        if (actorQuickOpen && inst != null) {
            val isAutoWalk = inst.optBoolean("autoWalk", true)
            val isLocked = inst.optBoolean("locked", false)
            val isHidden = inst.optBoolean("hidden", false)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KmColors.Panel)
                    .border(0.5.dp, KmColors.Border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KmButton("", { vm.walkInDirection("left") }, teal = inst.optDouble("x1", inst.optDouble("x", 0.5)) < inst.optDouble("x", 0.5) - 0.02, icon = Icons.Rounded.ArrowBack)
                KmButton("", { vm.walkInDirection("right") }, teal = inst.optDouble("x1", inst.optDouble("x", 0.5)) > inst.optDouble("x", 0.5) + 0.02, icon = Icons.Rounded.ArrowForward)
                KmButton("", { vm.walkInDirection("toward") }, teal = inst.optString("walk_mode") == "toward", icon = Icons.Rounded.ArrowDownward)
                KmButton("", { vm.walkInDirection("away") }, teal = inst.optString("walk_mode") == "away", icon = Icons.Rounded.ArrowUpward)
                KmButton("Walk", { vm.applyPrebuiltAction("walk") }, teal = inst.optString("motion") == "walk")
                KmButton("Run", { vm.applyPrebuiltAction("run") }, teal = inst.optString("motion") == "run")
                KmButton(if (isAutoWalk) "AutoWalk" else "Static", { vm.mutateProject { _ -> inst.put("autoWalk", !isAutoWalk) } }, active = isAutoWalk)
                KmButton("Flip", { vm.mutateProject { _ -> inst.put("facing", if (inst.optInt("facing", 1) >= 0) -1 else 1) } }, icon = Icons.Rounded.Flip)
                KmButton("Copy", { vm.copyActorPose() }, icon = Icons.Rounded.ContentCopy)
                KmButton("Paste", { vm.pasteActorPose() }, teal = vm.copiedPoseJson != null, icon = Icons.Rounded.ContentPaste)
                KmButton("Z-", { vm.shiftActorZ(-1) })
                KmButton("Z+", { vm.shiftActorZ(1) })
                KmButton("Dup", { vm.duplicateActiveActor() })
                KmButton("", { vm.toggleActorLock(vm.activeInstIdx) }, active = isLocked, icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen)
                KmButton("", { vm.toggleActorHidden(vm.activeInstIdx) }, danger = isHidden, icon = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility)
                KmButton("Anim", { vm.activeTab = InspectorTab.ANIM }, teal = true, icon = Icons.Rounded.Animation)
            }
        }

        // 2) Clean Unobstructed Stage Monitor Area (zero floating buttons over video)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Brush.radialGradient(listOf(Color(0xFF15161B), Color(0xFF070709))))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            val isVert = vm.proj.optJSONObject("meta")?.optString("aspect") == "9:16"
            val targetAspect = if (isVert) 9f / 16f else 16f / 9f
            val boxRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
            StageCanvasView(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.Center)
                    .then(
                        if (boxRatio > targetAspect) {
                            Modifier.fillMaxHeight().aspectRatio(targetAspect, matchHeightConstraintsFirst = true)
                        } else {
                            Modifier.fillMaxWidth().aspectRatio(targetAspect, matchHeightConstraintsFirst = false)
                        }
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, KmColors.Border, RoundedCornerShape(8.dp))
            )
        }

        // 3) Docked Context Bar BELOW Video (Pose / FX Draw / Actor / Prop / Scene Quick Controls)
        when {
            vm.poseMode -> PoseModeBar(vm)
            vm.fxDrawMode -> FxDrawToolbar(vm)
            else -> CanvasFloatingQuickBar(vm)
        }

        // 4) Slim Inline Caption + Shot Timing Strip right beneath context bar
        if (shot != null) {
            val useNarrCap = vm.isUsingNarratedCaptions()
            val capVal = ProjectEngine.resolveCaptionText(vm.proj, shot)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(27.dp)
                    .background(KmColors.Panel)
                    .border(0.5.dp, KmColors.Border)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                        if (useNarrCap) "TTS→CAP" else "CAP",
                        color = if (useNarrCap) Color(0xFF86EFAC) else KmColors.Accent2,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                BasicTextField(
                    value = capVal,
                    onValueChange = { vm.updateActiveShotCaption(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = KmColors.Text, fontSize = 10.sp),
                    cursorBrush = SolidColor(KmColors.Accent),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(KmColors.InputBg)
                        .border(0.5.dp, KmColors.Border, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    decorationBox = { inner ->
                        Box {
                            if (capVal.isEmpty()) {
                                Text(
                                    if (useNarrCap) "Type spoken caption…" else "Type subtitle…",
                                    color = KmColors.Muted,
                                    fontSize = 9.5.sp
                                )
                            }
                            inner()
                        }
                    }
                )
                KmButton("-0.5s", { vm.nudgeShotDuration(-0.5f) })
                KmButton("+0.5s", { vm.nudgeShotDuration(0.5f) })
            }
        }
    }
}

@Composable
private fun KmVerticalTransportStrip(vm: StudioViewModel) {
    var audioQuickMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .background(KmColors.PanelDark)
            .border(0.5.dp, KmColors.Border)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Big Circular KineMaster Play / Pause Button
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        if (vm.isPlaying) listOf(KmRed, Color(0xFFDC2626))
                        else listOf(KmColors.Accent, KmCoral)
                    )
                )
                .border(1.5.dp, Color(0x88FFFFFF), CircleShape)
                .clickable { vm.togglePlay() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (vm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (vm.isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        KmRailButton(Icons.Rounded.PlayCircleOutline, "Shot", teal = true) { vm.previewActiveShotWithAudio() }
        KmRailButton(Icons.Rounded.Repeat, "Loop", active = vm.loopShot) { vm.toggleLoopShot() }

        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(5.dp))
                    .background(KmColors.Panel2)
                    .border(1.dp, KmColors.Border, RoundedCornerShape(5.dp))
                    .clickable { vm.prevShot() }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev Shot", tint = KmColors.Text, modifier = Modifier.size(13.dp)) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(5.dp))
                    .background(KmColors.Panel2)
                    .border(1.dp, KmColors.Border, RoundedCornerShape(5.dp))
                    .clickable { vm.nextShot() }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.SkipNext, contentDescription = "Next Shot", tint = KmColors.Text, modifier = Modifier.size(13.dp)) }
        }

        if (!vm.isSimpleMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(KmColors.Panel2)
                        .border(1.dp, KmColors.Border, RoundedCornerShape(5.dp))
                        .clickable { vm.stepFrame(-1) }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) { Text("-1f", color = KmColors.Muted, fontSize = 7.5.sp, fontWeight = FontWeight.Bold) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(KmColors.Panel2)
                        .border(1.dp, KmColors.Border, RoundedCornerShape(5.dp))
                        .clickable { vm.stepFrame(1) }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) { Text("+1f", color = KmColors.Muted, fontSize = 7.5.sp, fontWeight = FontWeight.Bold) }
            }
        }

        Box {
            KmRailButton(
                Icons.Rounded.VolumeUp,
                "Mix",
                active = vm.bgmOn && vm.ttsOn && vm.showCaptions
            ) { audioQuickMenu = true }
            DropdownMenu(expanded = audioQuickMenu, onDismissRequest = { audioQuickMenu = false }, modifier = Modifier.background(KmColors.Panel)) {
                DropdownMenuItem(text = { Text("${if (vm.bgmOn) "✓ " else ""}BGM Music", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.bgmOn = !vm.bgmOn; vm.syncAudioSettings() })
                DropdownMenuItem(text = { Text("${if (vm.sfxOn) "✓ " else ""}SFX Cues", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.sfxOn = !vm.sfxOn; vm.syncAudioSettings() })
                DropdownMenuItem(text = { Text("${if (vm.ttsOn) "✓ " else ""}TTS / Voice", color = KmColors.Text, fontSize = 11.sp) }, onClick = { vm.ttsOn = !vm.ttsOn; vm.syncAudioSettings() })
                DropdownMenuItem(text = { Text("${if (vm.showCaptions) "✓ " else ""}Subtitles", color = KmColors.Accent, fontSize = 11.sp) }, onClick = { vm.showCaptions = !vm.showCaptions })
                DropdownMenuItem(text = { Text("Open Cast Voices", color = KmColors.Accent2, fontSize = 11.sp) }, onClick = { audioQuickMenu = false; vm.activeModal = StudioModal.VOICE_CAST })
                DropdownMenuItem(text = { Text("Fit All TTS WAV", color = Color(0xFF86EFAC), fontSize = 11.sp) }, onClick = { audioQuickMenu = false; vm.fitAllShotDurationsToTts() })
            }
        }
    }
}

@Composable
private fun KmRightWheelAndInspector(
    vm: StudioViewModel,
    onPickJson: () -> Unit,
    onPickVoiceover: () -> Unit,
    onPickBgImage: () -> Unit,
    onPickWatermark: () -> Unit,
    onRequestMic: () -> Unit,
    modifier: Modifier
) {
    val visibleTabs = if (vm.isSimpleMode) {
        InspectorTab.entries.filter { it != InspectorTab.JSON }
    } else {
        InspectorTab.entries
    }

    Column(
        modifier = modifier
            .background(KmColors.Panel)
            .border(0.5.dp, KmColors.Border)
    ) {
        // KineMaster Compact Tab Header: Hub + Inspector Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KmColors.PanelDark)
                .border(0.5.dp, KmColors.Border)
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hubSelected = vm.showKmHub
            Column(
                modifier = Modifier
                    .weight(0.95f)
                    .background(if (hubSelected) Color(0x22EF4444) else Color.Transparent)
                    .clickable {
                        vm.showKmHub = true
                        vm.kmHubSubmenu = "hub"
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = "Hub",
                        tint = if (hubSelected) KmRed else KmColors.Muted,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        "Hub",
                        color = if (hubSelected) KmRed else KmColors.Muted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                Box(Modifier.fillMaxWidth().height(2.5.dp).background(if (hubSelected) KmRed else Color.Transparent))
            }

            visibleTabs.forEach { tab ->
                val active = !vm.showKmHub && vm.activeTab == tab
                val lbl = when (tab) {
                    InspectorTab.SCENE -> if (vm.isSimpleMode) "Look" else "Scene"
                    InspectorTab.RIG -> "Cast"
                    InspectorTab.ANIM -> "Anim"
                    InspectorTab.AUDIO -> if (vm.isSimpleMode) "Voice" else "Audio"
                    InspectorTab.JSON -> "JSON"
                    InspectorTab.EXPORT -> "Export"
                }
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
                        lbl,
                        color = if (active) KmColors.Accent else KmColors.Muted,
                        fontSize = if (visibleTabs.size >= 6) 9.sp else 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 8.dp),
                        maxLines = 1
                    )
                    Box(Modifier.fillMaxWidth().height(2.5.dp).background(if (active) KmColors.Accent else Color.Transparent))
                }
            }
        }

        // Body: KineMaster Radial Wheel Hub OR Active Inspector Tab
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.showKmHub) {
                KineMasterWheelHub(
                    vm = vm,
                    onPickVoiceover = onPickVoiceover,
                    onPickBgImage = onPickBgImage
                )
            } else {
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
}

private data class HubLayerAction(
    val icon: ImageVector,
    val title: String,
    val sub: String,
    val onClick: () -> Unit
)

@Composable
private fun KineMasterWheelHub(
    vm: StudioViewModel,
    onPickVoiceover: () -> Unit,
    onPickBgImage: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (vm.kmHubSubmenu == "layers") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LAYER & OVERLAY STUDIO", color = KmColors.Accent2, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                KmButton("← Wheel", { vm.kmHubSubmenu = "hub" }, active = true)
            }

            val layerActions = listOf(
                HubLayerAction(Icons.Rounded.Chair, "+ Chair / Prop", "Add 2.5D scene props") { vm.insertQuickProp("chair"); vm.activeTab = InspectorTab.SCENE },
                HubLayerAction(Icons.Rounded.BackHand, "Hand Prop", "Give character item / size") { vm.activeTab = InspectorTab.RIG },
                HubLayerAction(Icons.Rounded.Image, "Upload BG", "Import photo background") { onPickBgImage() },
                HubLayerAction(Icons.Rounded.ChatBubbleOutline, "Comic SFX", "Add THUD / WHOOSH bubble") { vm.activeTab = InspectorTab.SCENE },
                HubLayerAction(Icons.Rounded.WebAsset, "Story Insert", "Chat / Call / Breaking news") { vm.activeTab = InspectorTab.SCENE },
                HubLayerAction(Icons.Rounded.Brush, "FX Draw", "Freehand glow ink & smears") { vm.fxDrawMode = !vm.fxDrawMode },
                HubLayerAction(Icons.Rounded.AccessibilityNew, "IK Pose Pins", "Pin joints directly on stage") { vm.poseMode = !vm.poseMode },
                HubLayerAction(Icons.Rounded.WaterDrop, "Rain & Glow", "Atmosphere FX & Color Grade") { vm.activeTab = InspectorTab.SCENE }
            )
            layerActions.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { item ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(KmColors.Panel2)
                                .border(1.dp, KmColors.Border, RoundedCornerShape(9.dp))
                                .clickable { item.onClick() }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(item.icon, contentDescription = null, tint = KmColors.Text, modifier = Modifier.size(13.dp))
                                Text(item.title, color = KmColors.Text, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(item.sub, color = KmColors.Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            return
        }

        // Classic Circular KineMaster Radial Wheel with Crisp Monochrome Sector Icons
        Box(
            modifier = Modifier.size(168.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val rOuter = size.minDimension * 0.48f
                val rInner = size.minDimension * 0.21f
                val center = Offset(size.width / 2f, size.height / 2f)

                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF252730), Color(0xFF131418)),
                        center = center,
                        radius = rOuter
                    ),
                    radius = rOuter,
                    center = center
                )
                drawCircle(
                    color = Color(0xFF3F424E),
                    radius = rOuter,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
                // Diagonal KineMaster X-sector divider lines
                val diagOffset = rOuter * 0.707f
                val innerOff = rInner * 0.707f
                listOf(
                    Offset(center.x - diagOffset, center.y - diagOffset) to Offset(center.x - innerOff, center.y - innerOff),
                    Offset(center.x + diagOffset, center.y - diagOffset) to Offset(center.x + innerOff, center.y - innerOff),
                    Offset(center.x - diagOffset, center.y + diagOffset) to Offset(center.x - innerOff, center.y + innerOff),
                    Offset(center.x + diagOffset, center.y + diagOffset) to Offset(center.x + innerOff, center.y + innerOff)
                ).forEach { (a, b) ->
                    drawLine(Color(0xCC2E313B), a, b, strokeWidth = 2f)
                }
            }

            // TOP Quadrant: MEDIA / SCENE
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 9.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.activeTab = InspectorTab.SCENE }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = "Media", tint = KmColors.Text, modifier = Modifier.size(17.dp))
                Text("Media", color = KmColors.Text, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }

            // LEFT Quadrant: LAYER / FX
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.kmHubSubmenu = "layers" }
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = "Layer", tint = KmColors.Text, modifier = Modifier.size(17.dp))
                Text("Layer", color = KmColors.Text, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }

            // RIGHT Quadrant: CAST & ANIM
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.activeTab = InspectorTab.RIG }
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = "Cast", tint = KmColors.Text, modifier = Modifier.size(17.dp))
                Text("Cast", color = KmColors.Text, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }

            // BOTTOM Quadrant: AUDIO & TTS
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 9.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.activeTab = InspectorTab.AUDIO }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = "Audio", tint = KmColors.Text, modifier = Modifier.size(17.dp))
                Text("Audio", color = KmColors.Text, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }

            // CENTER Circle: Primary Coral-Red KineMaster Button (+ Add Shot!)
            Column(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(KmRed, KmCoral)))
                    .border(2.dp, Color(0xCCFFFFFF), CircleShape)
                    .clickable { vm.addShot() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Shot", tint = Color.White, modifier = Modifier.size(20.dp))
                Text("Shot", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Organized Quick Studio Tiles right below the Wheel (Monochrome Studio Icons)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KmHubQuickTile(Icons.Rounded.Animation, "Anim (136+)", Modifier.weight(1f)) { vm.activeTab = InspectorTab.ANIM }
            KmHubQuickTile(Icons.Rounded.RecordVoiceOver, "Cast Voices", Modifier.weight(1f)) { vm.activeModal = StudioModal.VOICE_CAST }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KmHubQuickTile(Icons.Rounded.Landscape, "Rooms (37)", Modifier.weight(1f)) { vm.activeVisualPicker = "room" }
            KmHubQuickTile(Icons.Rounded.Palette, "Looks (7)", Modifier.weight(1f)) { vm.activeVisualPicker = "look" }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KmHubQuickTile(
                Icons.Rounded.GraphicEq,
                if (vm.isFittingTts) "TTS WAV…" else "Fit All WAV",
                Modifier.weight(1f)
            ) { vm.fitAllShotDurationsToTts() }
            KmHubQuickTile(Icons.Rounded.Bolt, "Horror Edit", Modifier.weight(1f), dangerTint = true) { vm.autoHorrorEdit() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KmHubQuickTile(Icons.Rounded.Face, "Hair Grid", Modifier.weight(1f)) { vm.activeVisualPicker = "hair" }
            KmHubQuickTile(Icons.Rounded.Checkroom, "Outfit Grid", Modifier.weight(1f)) { vm.activeVisualPicker = "outfit" }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KmHubQuickTile(Icons.Rounded.AutoAwesome, "AI Wizard", Modifier.weight(1f)) { vm.activeModal = StudioModal.NEW_WIZARD }
            KmHubQuickTile(Icons.Rounded.Headphones, "Voiceover", Modifier.weight(1f)) { onPickVoiceover() }
        }
    }
}

@Composable
private fun KmHubQuickTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    dangerTint: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (dangerTint) Color(0xFFFCA5A5) else KmColors.Text
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(KmColors.Panel2)
            .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            label,
            color = KmColors.Text,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun KmLandscapeTimelineDock(vm: StudioViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val shots = vm.proj.optJSONArray("shots")
    val shotList = (0 until (shots?.length() ?: 0)).map { shots!!.getJSONObject(it) }
    val total = vm.totalDuration()
    val activeTrans = shotList.getOrNull(vm.activeShotIdx)?.optString("transition_in", "cut")?.ifBlank { "cut" } ?: "cut"
    val tlHaptics = LocalHapticFeedback.current
    val tlListState = rememberLazyListState()

    LaunchedEffect(vm.activeShotIdx, shotList.size) {
        if (shotList.isNotEmpty()) {
            tlListState.animateScrollToItem(vm.activeShotIdx.coerceIn(0, shotList.lastIndex))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KmColors.PanelDark)
            .border(0.5.dp, KmColors.Border)
    ) {
        // 1) Timeline Header Strip (Timecode + Shot Ops + Collapse toggle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Crimson-framed live KineMaster Timecode Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF1A1113))
                    .border(1.dp, KmRed.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (vm.isPlaying) KmRed else KmColors.ClipGold))
                Text(
                    "${fmtTime(vm.playTime)} / ${fmtTime(total)}",
                    color = Color(0xFFFEE2E2),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "S${vm.activeShotIdx + 1}/${shotList.size}",
                    color = KmColors.ClipGold,
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KmButton("Shot", { vm.addShot() }, teal = true, icon = Icons.Rounded.Add)
                KmButton("+ Cont", { vm.addContinueShot() }, active = true)
                KmButton("+ React", { vm.addReactionShot() })
                KmButton("Rev", { vm.addReverseShot() }, icon = Icons.Rounded.SwapHoriz)
                KmButton("Seam FX", { vm.openTransitionPicker(vm.activeShotIdx) }, active = activeTrans != "cut", icon = Icons.Rounded.BlurOn)
                KmButton("Dup", { vm.duplicateCurrentShot() })
                KmButton("", { vm.moveShot(vm.activeShotIdx, vm.activeShotIdx - 1) }, icon = Icons.Rounded.ChevronLeft)
                KmButton("", { vm.moveShot(vm.activeShotIdx, vm.activeShotIdx + 1) }, icon = Icons.Rounded.ChevronRight)
                KmButton("Thumb", { vm.exportThumbnailPng() })
                KmButton("Del", { vm.deleteCurrentShot() }, danger = true, icon = Icons.Rounded.Delete)
            }

            KmButton(
                if (vm.timelineCollapsed) "Show" else "Hide",
                { vm.timelineCollapsed = !vm.timelineCollapsed },
                icon = if (vm.timelineCollapsed) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown
            )
        }

        // 2) Continuous KineMaster Scrubber Ruler with Red Playhead Needle & Diamonds
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(Color(0xFF0E0F13))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (shots != null && total > 0.1f) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    val midY = size.height * 0.5f
                    var acc = 0f
                    val dPath = Path()
                    // Subtle ruler ticks every 1 second
                    val totalInt = total.toInt().coerceAtMost(240)
                    for (sec in 0..totalInt) {
                        val rx = (sec / total).coerceIn(0f, 1f) * size.width
                        drawLine(Color(0x389CA3AF), Offset(rx, 0f), Offset(rx, if (sec % 5 == 0) 6f else 3f), 1f)
                    }
                    for (i in 0 until shots.length()) {
                        val sh = shots.optJSONObject(i) ?: continue
                        val dur = sh.optDouble("duration", 4.0).toFloat().coerceAtLeast(0.1f)
                        val isCur = i == vm.activeShotIdx
                        if (i > 0) {
                            val bx = (acc / total).coerceIn(0f, 1f) * size.width
                            val tr = sh.optString("transition_in", "cut").ifBlank { "cut" }
                            if (tr != "cut") {
                                val trDur = sh.optDouble("transition_dur", 0.48).toFloat().coerceIn(0.15f, minOf(1.5f, dur * 0.85f))
                                val trW = ((trDur / total) * size.width).coerceAtLeast(7f)
                                drawRect(
                                    color = Color(0x882DD4BF),
                                    topLeft = Offset(bx, midY - 4f),
                                    size = Size(trW.coerceAtMost(size.width - bx), 8f)
                                )
                                drawLine(Color(0xFF2DD4BF), Offset(bx, midY - 7f), Offset(bx, midY + 7f), 2.5f)
                            } else {
                                drawLine(Color(0xAA9CA3AF), Offset(bx, midY - 4f), Offset(bx, midY + 4f), 1.6f)
                            }
                        }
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
                                        val r = if (isCur) 4.4f else 3.2f
                                        val cy = midY - 6f
                                        dPath.reset()
                                        dPath.moveTo(gx, cy - r); dPath.lineTo(gx + r, cy)
                                        dPath.lineTo(gx, cy + r); dPath.lineTo(gx - r, cy); dPath.close()
                                        drawPath(dPath, color = KmColors.ClipGold.copy(alpha = if (isCur) 0.98f else 0.55f))
                                    }
                                }
                            }
                        }
                        val sfxArr = sh.optJSONArray("sfx_cues")
                        if (sfxArr != null) {
                            for (si in 0 until sfxArr.length()) {
                                val cue = sfxArr.optJSONObject(si) ?: continue
                                val ct = if (cue.has("at")) cue.optDouble("at", 0.0).toFloat()
                                    else cue.optDouble("t", 0.0).toFloat() * dur
                                val gx = ((acc + ct.coerceIn(0f, dur)) / total).coerceIn(0f, 1f) * size.width
                                val r = if (isCur) 4f else 3f
                                val cy = midY + 6f
                                dPath.reset()
                                dPath.moveTo(gx, cy - r); dPath.lineTo(gx + r, cy)
                                dPath.lineTo(gx, cy + r); dPath.lineTo(gx - r, cy); dPath.close()
                                drawPath(dPath, color = KmColors.TealTrack.copy(alpha = if (isCur) 0.98f else 0.55f))
                            }
                        }
                        acc += dur
                    }
                    // Iconic KineMaster Crimson Playhead Needle
                    val px = (vm.playTime / total).coerceIn(0f, 1f) * size.width
                    drawLine(KmRed, Offset(px, 0f), Offset(px, size.height), strokeWidth = 3f)
                    drawCircle(KmRed, radius = 4f, center = Offset(px, 3f))
                }
            }
            Slider(
                value = vm.playTime.coerceIn(0f, total.coerceAtLeast(0.5f)),
                onValueChange = { vm.seekTo(it) },
                valueRange = 0f..total.coerceAtLeast(0.5f),
                modifier = Modifier.fillMaxWidth().height(20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = KmRed,
                    activeTrackColor = KmRed.copy(alpha = 0.72f),
                    inactiveTrackColor = Color(0xFF2B2D36)
                )
            )
        }

        // 3) Collapsible Filmstrip Clips + Expandable Multi-Track Layers
        if (!vm.timelineCollapsed) {
            if (vm.showMultiTrack && shotList.isNotEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 94.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    MultiTrackDrawer(vm, shotList)
                }
            }
            LazyRow(
                state = tlListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .background(Color(0xFF0A0B0E))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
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
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (idx == 0) {
                            TransitionBridgePill(
                                shot = sh,
                                isIntro = true,
                                onClick = { vm.openTransitionPicker(0) }
                            )
                        }
                        // KineMaster Filmstrip Clip Box with Gold Trim Bars on Active Selection
                        Box(
                            modifier = Modifier
                                .width(132.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(KmColors.Panel2)
                                .border(
                                    width = if (isReordering || active) 2.dp else 1.dp,
                                    color = if (isReordering) KmColors.Accent2 else if (active) KmColors.ClipGold else KmColors.Border,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { vm.jumpToShot(idx) }
                                .pointerInput(sid, idx, shotList.size) {
                                    val stepPx = 100f * density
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
                        ) {
                            if (thumb != null) {
                                Image(
                                    thumb.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(Modifier.fillMaxSize().background(Color(0xFF14151A)), contentAlignment = Alignment.Center) {
                                    Text("Shot ${idx + 1}", color = KmColors.Muted, fontSize = 9.sp)
                                }
                            }
                            // Top & bottom subtle gradient scrim for crisp labels
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xB007070A), Color.Transparent, Color(0xD007070A))
                                        )
                                    )
                            )
                            // Active Golden KineMaster Trim Handles on Left & Right Edges
                            if (active) {
                                Box(
                                    Modifier
                                        .align(Alignment.CenterStart)
                                        .width(5.dp)
                                        .fillMaxHeight()
                                        .background(KmColors.ClipGold)
                                )
                                Box(
                                    Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(5.dp)
                                        .fillMaxHeight()
                                        .background(KmColors.ClipGold)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = if (active) 7.dp else 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val badgeCol = if (active) Color(0xFFFDE68A) else Color.White
                                    Text(
                                        "S${idx + 1}${if (beats > 0) " ◆$beats" else ""}${if (sfxCnt > 0) " ♪$sfxCnt" else ""}",
                                        color = badgeCol,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                    if (hasMic) Icon(Icons.Rounded.Mic, contentDescription = null, tint = badgeCol, modifier = Modifier.size(8.5.dp))
                                    if (hasTts) Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = badgeCol, modifier = Modifier.size(8.5.dp))
                                }
                                Text(
                                    String.format(Locale.US, "%.1fs", dur),
                                    color = Color(0xFFE5E7EB),
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "${humanizeId(sh.optString("scene"))} · ${humanizeId(camType)}",
                                color = KmColors.Text,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = if (active) 7.dp else 4.dp, vertical = 2.dp),
                                textAlign = TextAlign.Start
                            )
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
}
