package com.kathamotion.studio.nativeapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun InspectorCard(
    title: String,
    collapsible: Boolean = true,
    initialExpanded: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(initialExpanded) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(KmColors.Panel2)
            .border(1.dp, KmColors.Border, RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (collapsible) it.clickable { expanded = !expanded } else it },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = (if (collapsible) (if (expanded) "▾ " else "▸ ") else "") + title.uppercase(),
                color = Color(0xFFCBD5E1),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            trailing?.invoke()
        }
        if (expanded) content()
    }
}

@Composable
fun KmDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        if (label.isNotEmpty()) Text(label, color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Box {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { open = true },
                color = KmColors.InputBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, KmColors.Border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(selected.ifBlank { "(None)" }, color = KmColors.Text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("▾", color = KmColors.Muted, fontSize = 10.sp)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(KmColors.Panel)) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(opt.ifBlank { "(None)" }, color = KmColors.Text, fontSize = 11.sp) },
                        onClick = { onSelect(opt); open = false }
                    )
                }
            }
        }
    }
}

@Composable
fun KmSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = KmColors.Muted, fontSize = 10.sp, modifier = Modifier.width(74.dp), maxLines = 1)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).height(24.dp),
            colors = SliderDefaults.colors(thumbColor = KmColors.Accent2, activeTrackColor = KmColors.Accent2, inactiveTrackColor = KmColors.Border)
        )
        Text(valueText, color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(38.dp))
    }
}

@Composable
fun KmButton(text: String, onClick: () -> Unit, active: Boolean = false, primary: Boolean = false, teal: Boolean = false, danger: Boolean = false, modifier: Modifier = Modifier) {
    val bg = when {
        primary -> KmColors.Accent
        danger -> Color(0x28EF4444)
        teal -> KmColors.TealBg
        active -> KmColors.AmberBg
        else -> KmColors.Panel2
    }
    val fg = when {
        primary -> KmColors.Bg
        danger -> Color(0xFFFCA5A5)
        teal -> Color(0xFF7DD3FC)
        active -> Color(0xFFFCD34D)
        else -> KmColors.Text
    }
    val bd = when {
        primary -> Color.Transparent
        danger -> Color(0x66EF4444)
        teal -> KmColors.TealBorder
        active -> KmColors.Accent
        else -> KmColors.Border
    }
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, bd)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Text(text, color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
fun KmTextField(label: String, value: String, onValueChange: (String) -> Unit, singleLine: Boolean = true, mono: Boolean = false, minLines: Int = 1, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        if (label.isNotEmpty()) Text(label, color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(
                color = KmColors.Text,
                fontSize = if (mono) 10.sp else 11.sp,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = KmColors.InputBg,
                unfocusedContainerColor = KmColors.InputBg,
                focusedBorderColor = KmColors.Accent2,
                unfocusedBorderColor = KmColors.Border,
                cursorColor = KmColors.Accent
            )
        )
    }
}

@Composable
fun SceneInspectorTab(vm: StudioViewModel, onPickBgImage: () -> Unit) {
    val _rev = vm.revision
    val shot = vm.curShot() ?: return
    val cam = shot.optJSONObject("camera") ?: JSONObject().also { shot.put("camera", it) }
    val sceneKeys = vm.proj.optJSONObject("scenes")?.keys()?.asSequence()?.toList().orEmpty()
    val palKeys = vm.proj.optJSONObject("palettes")?.keys()?.asSequence()?.toList().orEmpty()
    val castActors = remember(vm.revision, vm.activeShotIdx) {
        val c = shot.optJSONArray("cast") ?: JSONArray()
        listOf("") + (0 until c.length()).mapNotNull { c.optJSONObject(it)?.optString("actor") }.distinct()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Shot Wiring", trailing = {
            KmButton("Vault", { vm.activeModal = StudioModal.VAULT })
        }) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Scene", sceneKeys, shot.optString("scene"), { vm.mutateProject(true) { _ -> shot.put("scene", it) } }, Modifier.weight(1f))
                KmDropdown("Palette", palKeys, shot.optString("palette"), { vm.mutateProject(true) { _ -> shot.put("palette", it) } }, Modifier.weight(1f))
            }
            KmSlider("Duration", shot.optDouble("duration", 3.0).toFloat(), 0.5f..15f, String.format("%.1fs", shot.optDouble("duration", 3.0))) {
                vm.mutateProject { _ -> shot.put("duration", ((it * 10).toInt() / 10.0)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown(
                    "Transition",
                    listOf("cut", "dissolve", "whip_left", "whip_right", "wipe_left", "fade_black", "flash_white", "iris_wipe"),
                    shot.optString("transition_in", "cut"),
                    { vm.mutateProject { _ -> shot.put("transition_in", it) } },
                    Modifier.weight(1f)
                )
                KmDropdown(
                    "Camera Shot",
                    listOf("establishing", "wide", "medium", "two_shot", "close_up", "extreme_close_up", "ots", "low_angle", "high_angle", "dutch", "pov", "insert_macro", "mirror_frame", "foreground_peek", "top_down_reveal"),
                    cam.optString("shot_type", "wide"),
                    { vm.mutateProject(true) { _ -> cam.put("shot_type", it) } },
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Focus Actor", castActors, cam.optString("focus"), { vm.mutateProject { _ -> cam.put("focus", it) } }, Modifier.weight(1f))
                KmDropdown("Pan Focus To", castActors, cam.optString("focus_end"), { vm.mutateProject { _ -> cam.put("focus_end", it) } }, Modifier.weight(1f))
            }
            KmSlider("Zoom Start", cam.optDouble("zoom0", 1.0).toFloat(), 0.6f..2.6f, String.format("%.2fx", cam.optDouble("zoom0", 1.0))) {
                vm.mutateProject { _ -> cam.put("zoom0", ((it * 20).toInt() / 20.0)) }
            }
            KmSlider("Zoom End", cam.optDouble("zoom1", 1.0).toFloat(), 0.6f..2.6f, String.format("%.2fx", cam.optDouble("zoom1", 1.0))) {
                vm.mutateProject { _ -> cam.put("zoom1", ((it * 20).toInt() / 20.0)) }
            }
            KmDropdown(
                "Camera Feel",
                listOf("steady", "handheld", "impact_shake", "heartbeat_zoom", "whip_zoom", "slow_push", "run_bounce", "earthquake"),
                cam.optString("cam_feel", "steady"),
                { vm.mutateProject { _ -> cam.put("cam_feel", it) } }
            )
            KmSlider("Dutch Tilt", cam.optDouble("tilt", 0.0).toFloat(), -20f..20f, "${cam.optDouble("tilt", 0.0).toInt()}°") {
                vm.mutateProject { _ -> cam.put("tilt", it.toInt()) }
            }
            KmSlider("Cam Shake", cam.optDouble("shake", 0.0).toFloat(), 0f..20f, "${cam.optDouble("shake", 0.0).toInt()}") {
                vm.mutateProject { _ -> cam.put("shake", it.toInt()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton(if (vm.showCamBox) "Cam Box: ON" else "Cam Box: OFF", { vm.showCamBox = !vm.showCamBox }, active = vm.showCamBox, modifier = Modifier.weight(1f))
                KmButton("BG Image", onPickBgImage, teal = true, modifier = Modifier.weight(1f))
            }
        }

        InspectorCard("Atmosphere, Lighting & FX") {
            KmDropdown(
                "Color Grade",
                listOf("", "motion_comic_teal_amber", "warm_storybook", "warm_amber_intimate", "midnight_thriller", "sterile_cold", "golden_hour", "flashback_sepia", "noir"),
                shot.optString("grade"),
                { vm.mutateProject { _ -> shot.put("grade", it) } }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Rim Side", listOf("right", "left", "both", "none"), shot.optString("rim_side", "right"), { vm.mutateProject { _ -> shot.put("rim_side", it) } }, Modifier.weight(1f))
                KmDropdown("Light Event", listOf("", "lightning_flash", "headlight_sweep", "flicker_cut", "sun_flare_swell", "cold_mist_burst"), shot.optString("light_event"), { vm.mutateProject { _ -> shot.put("light_event", it) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Practical Light", listOf("", "fire_flicker", "tv_glow", "police_flash"), shot.optString("practical_light"), { vm.mutateProject { _ -> shot.put("practical_light", it) } }, Modifier.weight(1f))
                KmDropdown("World Extras", listOf("", "passing_cars", "flying_birds", "stray_dog", "crowd_walkers", "drifting_clouds"), shot.optString("world_extras"), { vm.mutateProject { _ -> shot.put("world_extras", it) } }, Modifier.weight(1f))
            }
            KmDropdown("Frame Overlay", listOf("", "car_windshield", "doorway_peek", "window_frame"), shot.optString("frame_overlay"), { vm.mutateProject { _ -> shot.put("frame_overlay", it) } })
            KmSlider("Vignette", shot.optDouble("vignette", 0.36).toFloat(), 0f..0.85f, String.format("%.2f", shot.optDouble("vignette", 0.36))) {
                vm.mutateProject { _ -> shot.put("vignette", it.toDouble()) }
            }
            // FX toggle chips
            val fxList = listOf("letterbox", "dust_motes", "sunbeams", "fireflies", "petals", "snow", "film_grain", "speed_lines")
            val activeFx = mutableSetOf<String>()
            shot.optJSONArray("fx")?.let { arr -> for (i in 0 until arr.length()) activeFx.add(arr.optString(i)) }
            Text("Active FX", color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            fxList.chunked(4).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowItems.forEach { fxName ->
                        val on = fxName in activeFx
                        KmButton(fxName.replace("_", " "), {
                            vm.mutateProject { _ ->
                                val next = activeFx.toMutableSet()
                                if (on) next.remove(fxName) else next.add(fxName)
                                shot.put("fx", JSONArray(next.toList()))
                            }
                        }, teal = on, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        InspectorCard("Title Card & Story Insert") {
            val tc = shot.optJSONObject("title_card") ?: JSONObject().also { shot.put("title_card", it) }
            KmTextField("Title Text", tc.optString("text"), { vm.mutateProject { _ -> tc.put("text", it) } })
            KmDropdown("Title Style", listOf("center", "chapter", "lower_third", "outro", "end_card"), tc.optString("style", "center"), { vm.mutateProject { _ -> tc.put("style", it) } })
            val si = shot.optJSONObject("story_insert") ?: JSONObject().also { shot.put("story_insert", it) }
            KmDropdown("Story Insert", listOf("", "whatsapp_chat", "incoming_call", "handwritten_note", "breaking_news", "cctv_hud"), si.optString("type"), { vm.mutateProject { _ -> si.put("type", it) } })
            if (si.optString("type").isNotBlank()) {
                KmTextField("Insert Title", si.optString("title"), { vm.mutateProject { _ -> si.put("title", it) } })
                KmTextField("Lines (use | separator)", si.optString("body"), { vm.mutateProject { _ -> si.put("body", it) } })
            }
        }
    }
}

@Composable
fun RigInspectorTab(vm: StudioViewModel) {
    val _rev = vm.revision
    val shot = vm.curShot() ?: return
    val cast = shot.optJSONArray("cast") ?: JSONArray()
    val inst = vm.curInst()
    val actorKeys = vm.proj.optJSONObject("actors")?.keys()?.asSequence()?.toList().orEmpty()
    val exprKeys = (vm.proj.optJSONObject("expressions")?.keys()?.asSequence()?.toList().orEmpty() +
        vm.librariesData.optJSONObject("EXPRESSION_PRESET_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()).distinct()
    val motionKeys = vm.proj.optJSONObject("motions")?.keys()?.asSequence()?.toList().orEmpty()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Actors in Shot", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Cast Sheet", { vm.activeModal = StudioModal.CAST_SHEET })
                KmButton("+ Add", { vm.addActorToShot() }, teal = true)
            }
        }) {
            if (cast.length() == 0) {
                Text("No actors in this shot.", color = KmColors.Muted, fontSize = 10.5.sp)
            } else {
                for (i in 0 until cast.length()) {
                    val c = cast.optJSONObject(i) ?: continue
                    val sel = i == vm.activeInstIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) KmColors.AmberBg else KmColors.InputBg)
                            .border(1.dp, if (sel) KmColors.Accent else KmColors.Border, RoundedCornerShape(6.dp))
                            .clickable { vm.activeInstIdx = i }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(c.optString("actor"), color = KmColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(c.optString("motion"), color = KmColors.Muted, fontSize = 10.sp)
                    }
                }
            }
        }

        if (inst != null) {
            InspectorCard("Character Rig & Acting", trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    KmButton("Save Vault", { vm.saveActorToVault() })
                    KmButton("Del", { vm.deleteActiveActor() }, danger = true)
                }
            }) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("Actor", actorKeys, inst.optString("actor"), { vm.mutateProject { _ -> inst.put("actor", it) } }, Modifier.weight(1f))
                    KmDropdown("View", listOf("three_quarter", "front", "side", "back"), inst.optString("view", "three_quarter"), { vm.mutateProject { _ -> inst.put("view", it) } }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("Expression", exprKeys, inst.optString("expression"), { ex ->
                        if (vm.proj.optJSONObject("expressions")?.has(ex) == true) vm.mutateProject { _ -> inst.put("expression", ex) }
                        else vm.applyExpressionPreset(ex)
                    }, Modifier.weight(1f))
                    KmDropdown("Motion", motionKeys, inst.optString("motion"), { vm.mutateProject { _ -> inst.put("motion", it) } }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmButton(if (inst.optInt("facing", 1) >= 0) "Facing: Right →" else "Facing: ← Left", {
                        vm.mutateProject { _ -> inst.put("facing", if (inst.optInt("facing", 1) >= 0) -1 else 1) }
                    }, modifier = Modifier.weight(1f))
                    KmButton(if (inst.optBoolean("talking", false)) "Talking: ON" else "Talking: OFF", {
                        vm.mutateProject { _ -> inst.put("talking", !inst.optBoolean("talking", false)) }
                    }, active = inst.optBoolean("talking", false), modifier = Modifier.weight(1f))
                }
                KmSlider("Start X", inst.optDouble("x", 0.5).toFloat(), 0.08f..0.92f, "${(inst.optDouble("x", 0.5) * 100).toInt()}%") {
                    vm.mutateProject { _ -> inst.put("x", it.toDouble()); inst.put("x1", it.toDouble()) }
                }
                KmSlider("End X", inst.optDouble("x1", inst.optDouble("x", 0.5)).toFloat(), 0.08f..0.92f, "${(inst.optDouble("x1", 0.5) * 100).toInt()}%") {
                    vm.mutateProject { _ -> inst.put("x1", it.toDouble()) }
                }
                KmSlider("Ground Y", inst.optDouble("y", 0.83).toFloat(), 0.45f..0.96f, "${(inst.optDouble("y", 0.83) * 100).toInt()}%") {
                    vm.mutateProject { _ -> inst.put("y", it.toDouble()); inst.put("y1", it.toDouble()) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("VFX Icon", listOf("", "shock", "excl", "quest", "anger", "sparkle", "hearts", "lightbulb", "sweat_drop", "zzz"), inst.optString("vfx"), { vm.mutateProject { _ -> inst.put("vfx", it) } }, Modifier.weight(1f))
                    KmDropdown("Bubble", listOf("", "speech", "shout", "thought", "whisper"), inst.optString("bubble"), { vm.mutateProject { _ -> inst.put("bubble", it) } }, Modifier.weight(1f))
                }
                if (inst.optString("bubble").isNotBlank()) {
                    KmTextField("Bubble Text", inst.optString("bubble_text"), { vm.mutateProject { _ -> inst.put("bubble_text", it) } })
                }
            }

            if (!vm.isSimpleMode) {
                val motId = inst.optString("motion")
                val motObj = vm.proj.optJSONObject("motions")?.optJSONObject(motId)
                if (motObj != null) {
                    InspectorCard("Pro Limb Joints ($motId)") {
                        listOf("shoulderL", "elbowL", "shoulderR", "elbowR", "hipL", "kneeL", "hipR", "kneeR", "torsoLean", "headTilt").forEach { j ->
                            val cur = motObj.optDouble(j, 0.0).toFloat()
                            KmSlider(j, cur, -2.5f..2.5f, String.format("%.2f", cur)) {
                                vm.mutateProject { _ -> motObj.put(j, it.toDouble()) }
                            }
                        }
                    }
                }
                InspectorCard("Acting Keyframes (beats[])", trailing = {
                    KmButton("+ Keyframe", { vm.addBeatNow() }, teal = true)
                }) {
                    val beats = inst.optJSONArray("beats") ?: JSONArray()
                    if (beats.length() == 0) {
                        Text("Scrub playhead & tap + Keyframe.", color = KmColors.Muted, fontSize = 10.sp)
                    } else {
                        for (bi in 0 until beats.length()) {
                            val b = beats.optJSONObject(bi) ?: continue
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("@ ${b.optDouble("at", 0.0)}s · ${b.optString("expression")} / ${b.optString("motion")}", color = KmColors.Text, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                KmButton("×", {
                                    vm.mutateProject { _ ->
                                        val next = JSONArray()
                                        for (k in 0 until beats.length()) if (k != bi) next.put(beats.getJSONObject(k))
                                        inst.put("beats", next)
                                    }
                                }, danger = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AudioInspectorTab(vm: StudioViewModel, onPickVoiceover: () -> Unit, onRequestMic: () -> Unit) {
    val _rev = vm.revision
    val shot = vm.curShot() ?: return
    val bgmKeys = listOf("silence") + (vm.proj.optJSONObject("sounds")?.optJSONObject("bgm")?.keys()?.asSequence()?.toList().orEmpty())
    val bgmPresets = vm.librariesData.optJSONObject("BGM_PRESET_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()
    val ambPresets = vm.librariesData.optJSONObject("AMBIENCE_PRESET_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()
    val sfxPresets = vm.librariesData.optJSONObject("DAILY_SFX_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Shot Audio & Preset Libraries") {
            KmDropdown("Shot BGM", bgmKeys, shot.optString("bgm", "silence"), { vm.mutateProject { _ -> shot.put("bgm", it) } })
            KmDropdown("Apply BGM Preset (25)", bgmPresets, "", { if (it.isNotBlank()) vm.applyBgmPreset(it) })
            KmDropdown("Apply Ambience (16)", ambPresets, "", { if (it.isNotBlank()) vm.applyAmbPreset(it) })
            KmDropdown("Add & Test SFX (44)", sfxPresets, "", { if (it.isNotBlank()) vm.addSfxCueToShot(it) })
        }

        InspectorCard("4-Channel Mixer & VU") {
            LinearProgressIndicator(
                progress = { vm.vuLevel.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                color = if (vm.vuLevel > 0.78f) KmColors.Danger else KmColors.Ok,
                trackColor = KmColors.InputBg
            )
            KmSlider("Master", vm.masterVol, 0f..1.5f, "${(vm.masterVol * 100).toInt()}%") { vm.masterVol = it; vm.syncAudioSettings() }
            KmSlider("BGM", vm.bgmVol, 0f..1.5f, "${(vm.bgmVol * 100).toInt()}%") { vm.bgmVol = it; vm.syncAudioSettings() }
            KmSlider("Ambience", vm.ambVol, 0f..1.5f, "${(vm.ambVol * 100).toInt()}%") { vm.ambVol = it; vm.syncAudioSettings() }
            KmSlider("SFX", vm.sfxVol, 0f..1.5f, "${(vm.sfxVol * 100).toInt()}%") { vm.sfxVol = it; vm.syncAudioSettings() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Duck BGM under Speech", color = KmColors.Text, fontSize = 10.5.sp)
                Switch(checked = vm.autoDuck, onCheckedChange = { vm.autoDuck = it; vm.syncAudioSettings() }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Ok))
            }
        }

        InspectorCard("Shot Dialogue, Mic & Voiceover") {
            KmTextField("Speaker", shot.optString("speaker", "Narrator"), { vm.mutateProject { _ -> shot.put("speaker", it) } })
            KmTextField("TTS Spoken Line", shot.optString("tts_text"), { vm.mutateProject { _ -> shot.put("tts_text", it) } }, singleLine = false, minLines = 2)
            KmTextField("Subtitle Caption", shot.optString("caption"), { vm.mutateProject { _ -> shot.put("caption", it) } }, singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton(if (vm.isRecordingMic) "Stop Mic ■" else "Record Mic ●", onRequestMic, danger = vm.isRecordingMic, modifier = Modifier.weight(1f))
                KmButton("Test TTS", { vm.audio.speak(shot.optString("tts_text").ifBlank { shot.optString("caption") }) }, teal = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton(vm.voFileName ?: "Upload MP3/WAV", onPickVoiceover, modifier = Modifier.weight(1f))
                if (vm.voFileName != null) KmButton("Clear", { vm.clearVoiceover() }, danger = true)
            }
        }

        InspectorCard("Full TTS Script", trailing = {
            KmButton("Copy", { vm.copyToClipboard(vm.fullTtsScript(), "Full TTS Script copied!") }, teal = true)
        }) {
            Text(vm.fullTtsScript(), color = KmColors.Muted, fontSize = 10.sp, lineHeight = 14.sp)
        }
    }
}

@Composable
fun JsonInspectorTab(vm: StudioViewModel, onPickJsonFile: () -> Unit) {
    val steps = listOf("p1" to "1.Bible", "p2" to "2.Script", "p3" to "3.Rigs", "p4" to "4.Scenes", "p5" to "5.Audio", "p6" to "6.Shots")
    val stepScope = mapOf("p1" to "master", "p2" to "master", "p3" to "rig", "p4" to "scene", "p5" to "audio", "p6" to "shots")
    val stepPrompts = vm.promptsData.optJSONObject("steps")

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Guided 6-Step AI Workflow", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("1-Actor", {
                    val p = stepPrompts?.optString("p_actor").orEmpty()
                    vm.copyToClipboard(p, "Copied 1-Actor Prompt!")
                })
                KmButton("Master", { vm.activeModal = StudioModal.PROMPT_BUILDER }, teal = true)
            }
        }) {
            steps.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { (k, lbl) ->
                        KmButton(lbl, {
                            vm.wizStep = k
                            vm.selectJsonScope(stepScope[k] ?: "master")
                        }, active = vm.wizStep == k, teal = k in vm.wizDone, modifier = Modifier.weight(1f))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton("Copy Step Prompt", {
                    val txt = stepPrompts?.optString(vm.wizStep).orEmpty()
                    vm.copyToClipboard(txt, "Copied ${vm.wizStep.uppercase()} Prompt!")
                }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Auto-Fix & Apply", {
                    val ok = vm.applyJsonText(autoFix = true, appendMode = false)
                    if (ok) {
                        vm.wizDone = vm.wizDone + vm.wizStep
                        val order = steps.map { it.first }
                        val idx = order.indexOf(vm.wizStep)
                        if (idx in 0 until order.lastIndex) {
                            vm.wizStep = order[idx + 1]
                            vm.selectJsonScope(stepScope[vm.wizStep] ?: "master")
                        }
                    }
                }, primary = true, modifier = Modifier.weight(1f))
            }
        }

        InspectorCard("Story JSON Editor", trailing = {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (vm.jsonIsError) Color(0x28EF4444) else Color(0x2822C55E),
                border = BorderStroke(1.dp, if (vm.jsonIsError) KmColors.Danger else KmColors.Ok)
            ) {
                Text(vm.jsonStatus, color = if (vm.jsonIsError) Color(0xFFFCA5A5) else Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
            }
        }) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("master", "scene", "rig", "audio", "shots").forEach { sc ->
                    KmButton(sc.replaceFirstChar { it.uppercase() }, { vm.selectJsonScope(sc) }, teal = vm.jsonScope == sc, modifier = Modifier.weight(1f))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Apply", { vm.applyJsonText(false, false) }, primary = true)
                KmButton("+ Merge", { vm.applyJsonText(true, true) }, teal = true)
                KmButton("Copy", { vm.copyToClipboard(vm.jsonText, "Copied JSON!") })
                KmButton("Load", onPickJsonFile)
                KmButton("Save", { vm.exportJsonFile() })
                KmButton("Demo", { vm.resetDemo() })
            }
            KmTextField("", vm.jsonText, { vm.jsonText = it }, singleLine = false, mono = true, minLines = 10)
            Surface(color = KmColors.InputBg, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, KmColors.Border)) {
                Text(vm.diagText, color = KmColors.Muted, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.fillMaxWidth().padding(7.dp))
            }
        }
    }
}

@Composable
fun ExportInspectorTab(vm: StudioViewModel) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Native H.264 MP4 Encoder", trailing = {
            Surface(shape = RoundedCornerShape(99.dp), color = Color(0x2822C55E), border = BorderStroke(1.dp, KmColors.Ok)) {
                Text("MediaCodec HW", color = Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
            }
        }) {
            KmTextField("File Name", vm.exportFileName, { vm.exportFileName = it })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Resolution", listOf("720p", "1080p"), "${vm.exportRes}p", { vm.exportRes = if (it == "1080p") 1080 else 720 }, Modifier.weight(1f))
                KmDropdown("FPS", listOf("24", "30", "60"), "${vm.exportFps}", { vm.exportFps = it.toIntOrNull() ?: 30 }, Modifier.weight(1f))
                KmDropdown("Bitrate", listOf("6 Mbps", "10 Mbps", "16 Mbps"), "${vm.exportBitrateMbps} Mbps", { vm.exportBitrateMbps = it.substringBefore(" ").toIntOrNull() ?: 8 }, Modifier.weight(1f))
            }
            if (vm.isExporting) {
                LinearProgressIndicator(
                    progress = { vm.exportPct / 100f },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                    color = KmColors.Accent,
                    trackColor = KmColors.InputBg
                )
                KmButton("Cancel Render", { vm.cancelExport() }, danger = true, modifier = Modifier.fillMaxWidth())
            } else {
                Button(
                    onClick = { vm.startNativeMp4Export() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = KmColors.Accent, contentColor = KmColors.Bg),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Render Native MP4 (Frame-Exact)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Text(vm.exportStatus, color = KmColors.Muted, fontSize = 10.5.sp)
            Text("Saves directly to Downloads/KathaMotion/ using deterministic MediaCodec H.264 rendering (zero dropped frames).", color = Color(0xFF64748B), fontSize = 9.5.sp)
        }

        InspectorCard("Captions & Storyboard Exports") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton("Download .SRT", { vm.exportSrt() }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Storyboard PNG", { vm.exportStoryboardPng() }, modifier = Modifier.weight(1f))
            }
            KmButton("Save Project .JSON", { vm.exportJsonFile() }, modifier = Modifier.fillMaxWidth())
        }
    }
}
