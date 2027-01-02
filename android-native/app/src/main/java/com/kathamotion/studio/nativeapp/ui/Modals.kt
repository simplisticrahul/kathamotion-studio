package com.kathamotion.studio.nativeapp.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import java.util.Locale

@Composable
fun StudioModals(vm: StudioViewModel) {
    when (vm.activeModal) {
        StudioModal.NONE -> Unit
        StudioModal.PROJECTS -> ProjectsModal(vm)
        StudioModal.VAULT -> VaultModal(vm)
        StudioModal.STORYBOARD -> StoryboardModal(vm)
        StudioModal.SCRIPT_GEN -> ScriptGenModal(vm)
        StudioModal.CAST_SHEET -> CastSheetModal(vm)
        StudioModal.PROMPT_BUILDER -> PromptBuilderModal(vm)
        StudioModal.SHORTCUTS -> HelpModal(vm)
        StudioModal.QUICK_SEARCH -> QuickSearchModal(vm)
        StudioModal.NEW_WIZARD -> NewVideoWizardModal(vm)
        StudioModal.VOICE_CAST -> CastVoicesModal(vm)
    }
    if (vm.activeVisualPicker != null) {
        VisualPickerModal(vm)
    }
    if (vm.editingTransitionShotIdx >= 0) {
        TransitionPickerModal(vm)
    }
}

@Composable
private fun ModalFrame(
    title: String,
    onClose: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val cfg = LocalConfiguration.current
    val maxH = (cfg.screenHeightDp * 0.90f).dp.coerceIn(260.dp, 620.dp)
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 700.dp)
                .heightIn(max = maxH)
                .clip(RoundedCornerShape(12.dp))
                .background(KmColors.Panel)
                .border(1.dp, KmColors.Border, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = KmColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                KmButton("Close", onClose)
            }
            content()
        }
    }
}

@Composable
private fun ProjectsModal(vm: StudioViewModel) {
    var name by remember { mutableStateOf(vm.proj.optJSONObject("meta")?.optString("title") ?: "My Story") }
    var cpLabel by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.US) }
    ModalFrame("Saved Projects & Checkpoints", { vm.activeModal = StudioModal.NONE }) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmTextField("Project Title", name, { name = it }, modifier = Modifier.weight(1f))
                KmButton("Save Current", { vm.saveCurrentProject(name) }, primary = true)
            }
            if (vm.savedProjects.isNotEmpty()) {
                Text("Saved Library (${vm.savedProjects.size})", color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                vm.savedProjects.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(KmColors.Panel2)
                            .border(1.dp, KmColors.Border, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = KmColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${item.shotsCount} shots", color = KmColors.Muted, fontSize = 10.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            KmButton("Load", { vm.loadSavedProject(item) }, teal = true)
                            KmButton("Del", { vm.deleteSavedProject(item.id) }, danger = true)
                        }
                    }
                }
            }

            // 5-Slot Manual Restore Checkpoints
            Box(Modifier.fillMaxWidth().height(1.dp).background(KmColors.Border))
            Text("Restore Checkpoints (${vm.checkpoints.size}/5)", color = Color(0xFFFDE68A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmTextField("Checkpoint Note (optional)", cpLabel, { cpLabel = it }, modifier = Modifier.weight(1f))
                KmButton("+ Save Slot", { vm.saveCheckpoint(cpLabel); cpLabel = "" }, teal = true)
            }
            if (vm.checkpoints.isEmpty()) {
                Text("No checkpoints saved yet. Save up to 5 quick rollback snapshots.", color = KmColors.Muted, fontSize = 10.sp)
            } else {
                vm.checkpoints.forEach { cp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(KmColors.Panel2)
                            .border(1.dp, KmColors.ClipGold.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(cp.name, color = KmColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${cp.shotsCount} shots · ${fmt.format(Date(cp.savedAt))}", color = KmColors.Muted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            KmButton("Restore", { vm.restoreCheckpoint(cp) }, active = true)
                            KmButton("×", { vm.deleteCheckpoint(cp.id) }, danger = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultModal(vm: StudioViewModel) {
    var tab by remember { mutableStateOf("actors") }
    val items = vm.vaultItems.filter { it.kind == tab }
    ModalFrame("Unified Character & Scene Vault", { vm.activeModal = StudioModal.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KmButton("Actors", { tab = "actors" }, active = tab == "actors", modifier = Modifier.weight(1f))
            KmButton("Scenes", { tab = "scenes" }, active = tab == "scenes", modifier = Modifier.weight(1f))
            KmButton("+ Save Current", { if (tab == "actors") vm.saveActorToVault() else vm.saveSceneToVault() }, primary = true)
        }
        if (items.isEmpty()) {
            Text("No saved $tab yet.", color = KmColors.Muted, fontSize = 11.sp)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(KmColors.Panel2).border(1.dp, KmColors.Border, RoundedCornerShape(8.dp)).padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.name, color = KmColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            KmButton("Load", { vm.loadVaultItem(item) }, teal = true)
                            KmButton("×", { vm.deleteVaultItem(item.id) }, danger = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryboardModal(vm: StudioViewModel) {
    val shots = vm.proj.optJSONArray("shots")
    val count = shots?.length() ?: 0
    val cfg = LocalConfiguration.current
    val cols = if (cfg.screenWidthDp > cfg.screenHeightDp) 3 else 2
    ModalFrame("Visual Storyboard Grid ($count Shots)", { vm.activeModal = StudioModal.NONE }) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            items(count) { idx ->
                val sh = shots!!.getJSONObject(idx)
                val sid = sh.optString("id", "shot_$idx")
                val bmp = vm.shotThumbnails[sid]
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(KmColors.Panel2)
                        .border(1.dp, if (idx == vm.activeShotIdx) KmColors.Accent else KmColors.Border, RoundedCornerShape(8.dp))
                        .clickable { vm.jumpToShot(idx); vm.activeModal = StudioModal.NONE }
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.fillMaxWidth().height(72.dp).background(KmColors.InputBg))
                    }
                    Text("#${idx + 1} · ${sh.optString("scene")}", color = KmColors.Text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(ProjectEngine.resolveCaptionText(vm.proj, sh).ifBlank { "(Beat)" }, color = KmColors.Muted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        KmButton("←", { vm.moveShot(idx, idx - 1) })
                        KmButton("→", { vm.moveShot(idx, idx + 1) })
                        val trId = sh.optString("transition_in", "cut").ifBlank { "cut" }
                        val trSpec = ProjectEngine.findTransitionSpec(trId)
                        KmButton("${trSpec.icon} ${trSpec.shortLabel}", {
                            vm.activeModal = StudioModal.NONE
                            vm.openTransitionPicker(idx)
                        }, teal = trId != "cut")
                        Text("${sh.optDouble("duration", 3.0)}s", color = KmColors.Accent2, fontSize = 9.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScriptGenModal(vm: StudioViewModel) {
    val sceneKeys = vm.proj.optJSONObject("scenes")?.keys()?.asSequence()?.toList().orEmpty()
    var script by remember { mutableStateOf("Narrator: Rain hammered the dark highway.\nMeera: Arjun, did you hear that knock?\nArjun: Stay back. Someone is outside.") }
    var sceneId by remember { mutableStateOf(sceneKeys.firstOrNull() ?: "") }
    var grade by remember { mutableStateOf("motion_comic_teal_amber") }
    ModalFrame("Script → Auto Storyboard Shots", { vm.activeModal = StudioModal.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KmDropdown("Scene", sceneKeys, sceneId, { sceneId = it }, Modifier.weight(1f))
            KmDropdown("Grade", listOf("motion_comic_teal_amber", "warm_storybook", "midnight_thriller", "golden_hour", "noir"), grade, { grade = it }, Modifier.weight(1f))
        }
        KmTextField("Dialogue Script (Speaker: Line)", script, { script = it }, singleLine = false, minLines = 6)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KmButton("Append Shots", { vm.runScriptToShots(script, sceneId, grade, false) }, teal = true, modifier = Modifier.weight(1f))
            KmButton("Replace All", { vm.runScriptToShots(script, sceneId, grade, true) }, primary = true, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CastSheetModal(vm: StudioViewModel) {
    val actorKeys = vm.proj.optJSONObject("actors")?.keys()?.asSequence()?.toList().orEmpty()
    ModalFrame("Cast Turnaround Sheet", { vm.activeModal = StudioModal.NONE }) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(actorKeys) { aid ->
                val rig = vm.proj.optJSONObject("actors")?.optJSONObject(aid) ?: return@items
                val bmp = remember(aid, vm.revision) { vm.renderer.renderCastTurnaround(vm.proj, aid, 540, 210) }
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(KmColors.Panel2).border(1.dp, KmColors.Border, RoundedCornerShape(8.dp)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Image(bmp.asImageBitmap(), contentDescription = aid, modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit)
                    Text("${rig.optString("name", aid)} · ${rig.optString("build")} · ${rig.optString("outfit")}", color = KmColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PromptBuilderModal(vm: StudioViewModel) {
    val master = vm.promptsData.optString("master")
    ModalFrame("Master AI Story Prompt", { vm.activeModal = StudioModal.NONE }) {
        Text("Copy this complete schema-locked prompt into ChatGPT, Claude, or Gemini — then paste the returned RAW JSON into AI / JSON → Auto-Fix & Apply.", color = KmColors.Muted, fontSize = 10.5.sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 120.dp, max = 260.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KmColors.InputBg)
                .border(1.dp, KmColors.Border, RoundedCornerShape(8.dp))
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            Text(master, color = KmColors.Text, fontSize = 9.5.sp)
        }
        KmButton("Copy Full Master Prompt", { vm.copyToClipboard(master, "Master Prompt copied!") }, primary = true, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun HelpModal(vm: StudioViewModel) {
    ModalFrame("Native Controls & Tips", { vm.activeModal = StudioModal.NONE }) {
        val tips = listOf(
            "Drag on Stage (Select mode)" to "Move active actor with smart-guide snaps",
            "Split Divider Handle" to "Drag between stage & inspector (or tap S/M/L)",
            "Quick Search (🔍)" to "Jump to shots, actors, 158 anims, FX & tools",
            "Undo / Redo Sliders" to "1 clean snapshot per drag (no history spam)",
            "Onion Skin & Safe Zones" to "Prev-shot ghost & 9:16 Reels/Shorts margins",
            "Loop / -1f / +1f" to "Frame-step & loop active shot or queue step",
            "Checkpoints (Projects)" to "5 manual rollback slots persisted locally",
            "MediaCodec MP4 Export" to "Frame-exact H.264 to Downloads/KathaMotion/",
            "Hardware Back" to "Closes fullscreen / modal / double-tap exit"
        )
        tips.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(k, color = KmColors.Accent2, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Text(v, color = KmColors.Muted, fontSize = 10.sp)
            }
        }
    }
}

private data class QuickJumpEntry(
    val category: String,
    val badgeColor: Color,
    val title: String,
    val subtitle: String,
    val searchText: String,
    val action: () -> Unit
)

@Composable
private fun QuickSearchModal(vm: StudioViewModel) {
    val q = vm.quickSearchQuery.trim().lowercase(Locale.US)
    val studioItems = remember(vm.studioAnimationsData) {
        val arr = vm.studioAnimationsData.optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }
    val extraKeys = remember(vm.studioAnimationsData) {
        val arr = vm.studioAnimationsData.optJSONArray("extra_prebuilt_keys") ?: JSONArray()
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }
    val poseKeys = remember(vm.librariesData) {
        vm.librariesData.optJSONObject("POSE_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
    }
    val bgmKeys = remember(vm.librariesData) {
        vm.librariesData.optJSONObject("BGM_PRESET_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()
    }
    val sfxKeys = remember(vm.librariesData) {
        vm.librariesData.optJSONObject("DAILY_SFX_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()
    }

    val allEntries = remember(vm.revision, vm.activeShotIdx, vm.animQueueMode) {
        val out = mutableListOf<QuickJumpEntry>()
        // Tools & Modals
        val toolDefs = listOf(
            Triple("Continue Shot (+ Cont)", "Start next shot from previous end positions") { vm.addContinueShot() },
            Triple("Toggle Onion Skin Ghost", "Show translucent previous shot silhouettes") { vm.showOnionSkin = !vm.showOnionSkin },
            Triple("Toggle 9:16 Safe Zones", "Shorts / Reels / TikTok UI margins overlay") { vm.showSafeZones = !vm.showSafeZones },
            Triple("Toggle Multi-Track Drawer", "Show Actors, TTS, SFX & BGM tracks") { vm.showMultiTrack = !vm.showMultiTrack },
            Triple("Toggle Loop Active Shot", "Repeat current shot during playback") { vm.toggleLoopShot() },
            Triple("Apply Lighting → All Shots", "Copy grade, palette, FX & rim lighting") { vm.applyLightingToAllShots() },
            Triple("Apply Cam Feel → All Shots", "Copy cam feel, ease, shake & parallax") { vm.applyCameraFeelToAllShots() },
            Triple("Match Previous Shot Camera", "Start camera matches previous shot end") { vm.matchPrevShotCamera() },
            Triple("Auto-Direct Story", "Auto pick camera angles, transitions & pacing") { vm.autoDirectStory() },
            Triple("Smart Reframe (16:9 ↔ 9:16)", "Switch aspect and auto-center actors") { vm.smartReframe() },
            Triple("Save Manual Checkpoint", "Save current state into 5-slot rollback") { vm.saveCheckpoint(null) },
            Triple("Projects & Checkpoints", "Open library and 5 restore slots") { vm.activeModal = StudioModal.PROJECTS },
            Triple("Storyboard Grid", "View all shots in visual grid") { vm.activeModal = StudioModal.STORYBOARD },
            Triple("Script → Shots Generator", "Turn dialogue lines into shots") { vm.activeModal = StudioModal.SCRIPT_GEN },
            Triple("Actor & Scene Vault", "Reusable saved rigs and rooms") { vm.activeModal = StudioModal.VAULT },
            Triple("Cast Turnaround Sheet", "Inspect Front / 3/4 / Side views") { vm.activeModal = StudioModal.CAST_SHEET },
            Triple("Face Editor (Eyes / Nose / Ears)", "Change facial styles, marks & colors") { vm.activeTab = InspectorTab.RIG },
            Triple("Master AI Prompt", "Copy schema-locked LLM story prompt") { vm.activeModal = StudioModal.PROMPT_BUILDER },
            Triple("Fit All Shots to TTS", "Measure spoken TTS durations for all shots") { vm.fitAllShotDurationsToTts() },
            Triple("Export MP4 Video", "Open native H.264 + AAC export tab") { vm.activeTab = InspectorTab.EXPORT }
        )
        toolDefs.forEach { (title, sub, fn) ->
            out.add(QuickJumpEntry("TOOL", Color(0xFF38BDF8), title, sub, "$title $sub tool modal action".lowercase(Locale.US), fn))
        }

        // Shots
        val shots = vm.proj.optJSONArray("shots")
        if (shots != null) {
            for (i in 0 until shots.length()) {
                val sh = shots.optJSONObject(i) ?: continue
                val sc = sh.optString("scene")
                val cap = ProjectEngine.resolveCaptionText(vm.proj, sh)
                val dur = sh.optDouble("duration", 3.0)
                val camType = sh.optJSONObject("camera")?.optString("shot_type").orEmpty()
                out.add(
                    QuickJumpEntry(
                        "SHOT",
                        Color(0xFFF59E0B),
                        "Shot ${i + 1} · $sc (${String.format(Locale.US, "%.1fs", dur)})",
                        cap.ifBlank { "$camType · ${sh.optString("speaker")}" },
                        "shot ${i + 1} $sc $cap $camType ${sh.optString("speaker")}".lowercase(Locale.US)
                    ) { vm.jumpToShot(i) }
                )
            }
        }

        // Actors in Project
        val actors = vm.proj.optJSONObject("actors")
        if (actors != null) {
            actors.keys().forEach { aid ->
                val rig = actors.optJSONObject(aid) ?: return@forEach
                val nm = rig.optString("name", aid)
                var targetShot = vm.activeShotIdx
                var targetInst = 0
                if (shots != null) {
                    outer@ for (si in 0 until shots.length()) {
                        val cArr = shots.optJSONObject(si)?.optJSONArray("cast") ?: continue
                        for (ci in 0 until cArr.length()) {
                            if (cArr.optJSONObject(ci)?.optString("actor") == aid) {
                                targetShot = si; targetInst = ci; break@outer
                            }
                        }
                    }
                }
                out.add(
                    QuickJumpEntry(
                        "ACTOR",
                        Color(0xFFA78BFA),
                        "$nm ($aid)",
                        "${rig.optString("build")} · ${rig.optString("outfit")} · jump to Shot ${targetShot + 1}",
                        "actor $aid $nm ${rig.optString("build")} ${rig.optString("outfit")}".lowercase(Locale.US)
                    ) {
                        vm.jumpToShotAndSelectActor(targetShot, targetInst)
                        vm.activeTab = InspectorTab.RIG
                    }
                )
            }
        }

        // 29 Non-Human Creature Species
        com.kathamotion.studio.nativeapp.render.CreatureCatalog.ALL.forEach { preset ->
            out.add(
                QuickJumpEntry(
                    "SPECIES",
                    Color(0xFFFB923C),
                    "${preset.icon} Spawn ${preset.name}",
                    "${preset.category} · ${preset.desc}",
                    "spawn creature animal species non-human ${preset.id} ${preset.name} ${preset.category} ${preset.desc}".lowercase(Locale.US)
                ) {
                    vm.spawnCreature(preset)
                    vm.activeTab = InspectorTab.RIG
                }
            )
        }

        // FX Presets
        val fxList = listOf("letterbox", "rain", "fog", "heat_haze", "dust_motes", "sunbeams", "fireflies", "petals", "snow", "film_grain", "speed_lines", "lens_flare", "wet_reflections", "lightning")
        fxList.forEach { fxName ->
            val label = fxName.replace("_", " ").replaceFirstChar { it.uppercase() }
            out.add(
                QuickJumpEntry("FX", Color(0xFF2DD4BF), "FX: $label", "Toggle atmosphere effect on active shot", "fx effect $fxName $label".lowercase(Locale.US)) {
                    val shot = vm.curShot() ?: return@QuickJumpEntry
                    vm.mutateProject { _ ->
                        val arr = shot.optJSONArray("fx") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        if (fxName in set) set.remove(fxName) else set.add(fxName)
                        shot.put("fx", JSONArray(set.toList()))
                    }
                    vm.showToast("Toggled FX: $label")
                }
            )
        }

        // 112 Studio Animations
        studioItems.forEach { item ->
            val id = item.optString("id")
            val nm = item.optString("name", id)
            val cat = item.optString("category")
            val icon = item.optString("icon", "🎬")
            val dur = item.optDouble("duration", 2.0)
            out.add(
                QuickJumpEntry(
                    "ANIM",
                    Color(0xFFF472B6),
                    "$icon $nm",
                    "$cat · ${String.format(Locale.US, "%.1fs", dur)} · ${if (vm.animQueueMode) "+ Queue" else "Apply"}",
                    "anim $id $nm $cat ${item.optString("prebuilt_ref")}".lowercase(Locale.US)
                ) {
                    if (vm.animQueueMode) vm.enqueueStudioAnimation(item) else vm.applyStudioAnimation(item)
                    vm.activeTab = InspectorTab.ANIM
                }
            )
        }

        // 24 Extra Prebuilt
        extraKeys.forEach { k ->
            val label = k.replace("_", " ").replaceFirstChar { it.uppercase() }
            out.add(
                QuickJumpEntry("EXTRA", Color(0xFF94A3B8), label, "Extra Prebuilt action", "anim prebuilt extra $k $label".lowercase(Locale.US)) {
                    if (vm.animQueueMode) vm.enqueuePrebuiltAnimation(k) else vm.applyPrebuiltAction(k)
                    vm.activeTab = InspectorTab.ANIM
                }
            )
        }

        // 22 Poses
        poseKeys.forEach { k ->
            val label = k.replace("_", " ").replaceFirstChar { it.uppercase() }
            out.add(
                QuickJumpEntry("POSE", Color(0xFFFDE047), "Pose: $label", "Static pose preset", "pose $k $label".lowercase(Locale.US)) {
                    if (vm.animQueueMode) vm.enqueuePosePreset(k) else vm.applyPosePreset(k)
                    vm.activeTab = InspectorTab.ANIM
                }
            )
        }

        // BGM & SFX presets
        bgmKeys.forEach { k ->
            out.add(
                QuickJumpEntry("BGM", Color(0xFF34D399), "BGM: ${k.replace('_', ' ')}", "Set background music for shot", "bgm music sound $k".lowercase(Locale.US)) {
                    vm.applyBgmPreset(k)
                }
            )
        }
        sfxKeys.forEach { k ->
            out.add(
                QuickJumpEntry("SFX", Color(0xFF60A5FA), "SFX Cue: ${k.replace('_', ' ')}", "Add sound cue at playhead", "sfx sound cue $k".lowercase(Locale.US)) {
                    vm.addSfxCueToShot(k)
                }
            )
        }
        out
    }

    val filtered = remember(allEntries, q) {
        if (q.isBlank()) {
            allEntries.filter { it.category in setOf("TOOL", "SHOT", "ACTOR") }.take(30)
        } else {
            allEntries.filter { it.searchText.contains(q) }.take(45)
        }
    }

    ModalFrame("🔍 Quick Jump & Command Search", { vm.activeModal = StudioModal.NONE }) {
        KmTextField(
            label = "Search shots, actors, 158 anims, FX, BGM, SFX, tools…",
            value = vm.quickSearchQuery,
            onValueChange = { vm.quickSearchQuery = it }
        )
        Text(
            if (q.isBlank()) "Showing quick tools, shots & actors (${allEntries.size} searchable items)" else "${filtered.size} matches",
            color = KmColors.Muted,
            fontSize = 9.5.sp
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(filtered.size) { idx ->
                val e = filtered[idx]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(KmColors.Panel2)
                        .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
                        .clickable {
                            vm.activeModal = StudioModal.NONE
                            vm.quickSearchQuery = ""
                            e.action()
                        }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        e.category,
                        color = KmColors.Bg,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(e.badgeColor)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(e.title, color = KmColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(e.subtitle, color = KmColors.Muted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("→", color = KmColors.Accent2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
