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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kathamotion.studio.nativeapp.theme.KmColors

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
    }
}

@Composable
private fun ModalFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(KmColors.Panel)
                .border(1.dp, KmColors.Border, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = KmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                KmButton("Close", onClose)
            }
            content()
        }
    }
}

@Composable
private fun ProjectsModal(vm: StudioViewModel) {
    var name by remember { mutableStateOf(vm.proj.optJSONObject("meta")?.optString("title") ?: "My Story") }
    ModalFrame("Saved Projects Library", { vm.activeModal = StudioModal.NONE }) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            KmTextField("Project Title", name, { name = it }, modifier = Modifier.weight(1f))
            KmButton("Save Current", { vm.saveCurrentProject(name) }, primary = true)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vm.savedProjects, key = { it.id }) { item ->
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
    ModalFrame("Visual Storyboard Grid ($count Shots)", { vm.activeModal = StudioModal.NONE }) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.heightIn(max = 440.dp)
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
                    Text(sh.optString("caption").ifBlank { "(Beat)" }, color = KmColors.Muted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        KmButton("←", { vm.moveShot(idx, idx - 1) })
                        KmButton("→", { vm.moveShot(idx, idx + 1) })
                        Text("${sh.optDouble("duration", 3.0)}s", color = KmColors.Accent2, fontSize = 9.5.sp, modifier = Modifier.padding(top = 4.dp))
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
                .height(260.dp)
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
            "Drag on Stage (Select mode)" to "Move active actor directly",
            "Toggle Gizmos" to "Highlight selected actor box",
            "Simple / Pro Pill" to "Reveal limb joints & keyframes",
            "Auto-Fix & Apply" to "Repair AI JSON & advance wizard",
            "MediaCodec MP4 Export" to "Frame-exact H.264 to Downloads/KathaMotion/",
            "Hardware Back" to "Closes fullscreen / modal / double-tap exit"
        )
        tips.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(k, color = KmColors.Accent2, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(v, color = KmColors.Muted, fontSize = 10.5.sp)
            }
        }
    }
}
