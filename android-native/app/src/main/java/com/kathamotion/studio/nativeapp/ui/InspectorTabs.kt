package com.kathamotion.studio.nativeapp.ui

import androidx.compose.material.icons.rounded.PlayArrow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.render.CreatureCatalog
import com.kathamotion.studio.nativeapp.theme.KmColors
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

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

internal val ALL_HAIR_STYLES = listOf(
    "pompadour", "short_swept", "sleek_straight", "long_flowing", "long_wavy_layers",
    "long_bangs", "half_up_waves", "french_bob", "wavy_bob", "curly_bob",
    "high_ponytail", "side_braid", "twin_braids", "bun", "man_bun",
    "spiky_fade", "messy_spiky", "afro", "buzz_cut", "mohawk",
    "flat_top", "old_man_fringe", "hooded", "bald"
)

internal val ALL_OUTFITS = listOf(
    "shirt", "polo_tee", "tank_top", "hoodie", "jacket", "bomber_jacket",
    "blazer_casual", "business_suit", "trench_coat", "doctor_coat",
    "saree", "salwar_suit", "lehenga", "kurta", "dhoti_kurta", "sherwani", "nehru_jacket",
    "dress", "a_line_dress", "evening_gown", "royal_robe", "wizard_cloak", "lawyer_robe", "hero_cape"
)

@Composable
fun KmDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val showSearch = options.size >= 10
    val filtered = remember(options, search, showSearch) {
        val q = search.trim().lowercase(Locale.US)
        if (!showSearch || q.isEmpty()) options
        else options.filter { it.lowercase(Locale.US).contains(q) || humanizeId(it).lowercase(Locale.US).contains(q) }
    }
    Column(modifier = modifier) {
        if (label.isNotEmpty()) Text(label, color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Box {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { search = ""; open = true },
                color = KmColors.InputBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, KmColors.Border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(humanizeId(selected), color = KmColors.Text, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("▾", color = KmColors.Muted, fontSize = 10.5.sp)
                }
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false; search = "" },
                modifier = Modifier.background(KmColors.Panel).heightIn(max = 360.dp)
            ) {
                if (showSearch) {
                    Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        KmTextField("Search $label…", search, { search = it })
                    }
                }
                if (filtered.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("No matches", color = KmColors.Muted, fontSize = 11.sp) },
                        onClick = { }
                    )
                } else {
                    filtered.forEach { opt ->
                        val isSel = opt == selected
                        DropdownMenuItem(
                            text = {
                                Text(
                                    humanizeId(opt),
                                    color = if (isSel) Color(0xFFFDE68A) else KmColors.Text,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = { onSelect(opt); open = false; search = "" }
                        )
                    }
                }
            }
        }
    }
}

val LocalSliderUndo = compositionLocalOf<Pair<() -> Unit, () -> Unit>?> { null }

@Composable
fun KmSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    val sliderUndo = LocalSliderUndo.current
    var dragging by remember { mutableStateOf(false) }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = KmColors.Muted, fontSize = 10.sp, modifier = Modifier.width(74.dp), maxLines = 1)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { next ->
                if (!dragging) {
                    dragging = true
                    sliderUndo?.first?.invoke()
                }
                onChange(next)
            },
            onValueChangeFinished = {
                if (dragging) {
                    dragging = false
                    sliderUndo?.second?.invoke()
                }
            },
            valueRange = range,
            modifier = Modifier.weight(1f).height(24.dp),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = KmColors.Accent, inactiveTrackColor = KmColors.Border)
        )
        Text(valueText, color = KmColors.Muted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(42.dp))
    }
}

@Composable
fun KmButton(
    text: String,
    onClick: () -> Unit,
    active: Boolean = false,
    primary: Boolean = false,
    teal: Boolean = false,
    danger: Boolean = false,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val bg = when {
        primary -> KmColors.Accent
        danger -> Color(0x28EF4444)
        teal -> KmColors.TealBg
        active -> KmColors.AmberBg
        else -> KmColors.Panel2
    }
    val fg = when {
        primary -> KmColors.OnAccent
        danger -> Color(0xFFFCA5A5)
        teal -> Color(0xFFDBEAFE)
        active -> Color(0xFFFDE68A)
        else -> KmColors.Text
    }
    val bd = when {
        primary -> Color.Transparent
        danger -> Color(0x66EF4444)
        teal -> KmColors.TealBorder
        active -> KmColors.ClipGold
        else -> KmColors.Border
    }
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, bd)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = if (text.isBlank()) 6.dp else 7.dp, vertical = 4.5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = text.ifBlank { null },
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
            }
            if (text.isNotEmpty()) {
                Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
fun KmTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
    mono: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        if (label.isNotEmpty()) Text(label, color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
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
private fun FaceColorSwatchRow(label: String, selectedHex: String, swatches: List<String>, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = KmColors.Muted, fontSize = 10.sp, modifier = Modifier.width(56.dp), maxLines = 1)
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            swatches.forEach { hex ->
                val isSel = selectedHex.equals(hex, ignoreCase = true)
                val parsed = remember(hex) {
                    try {
                        Color(android.graphics.Color.parseColor(hex))
                    } catch (_: Exception) {
                        Color.Gray
                    }
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(parsed)
                        .border(if (isSel) 2.dp else 1.dp, if (isSel) KmColors.Accent else Color(0x66FFFFFF), CircleShape)
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
fun SceneInspectorTab(vm: StudioViewModel, onPickBgImage: () -> Unit) {
    val _rev = vm.revision
    val shot = vm.curShot() ?: return
    val scene = vm.curScene()
    val cam = shot.optJSONObject("camera") ?: JSONObject().also { shot.put("camera", it) }
    val sceneKeys = vm.proj.optJSONObject("scenes")?.keys()?.asSequence()?.toList().orEmpty()
    val palKeys = vm.proj.optJSONObject("palettes")?.keys()?.asSequence()?.toList().orEmpty()
    val roomKeys = vm.librariesData.optJSONObject("ROOM_TEMPLATES")?.keys()?.asSequence()?.toList().orEmpty()
    val propKeys = vm.librariesData.optJSONObject("QUICK_PROPS")?.keys()?.asSequence()?.toList().orEmpty()
    val lookKeys = vm.librariesData.optJSONObject("CINEMA_LOOK_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
    val weatherKeys = vm.librariesData.optJSONObject("WEATHER_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
    val castActors = remember(vm.revision, vm.activeShotIdx) {
        val c = shot.optJSONArray("cast") ?: JSONArray()
        listOf("") + (0 until c.length()).mapNotNull { c.optJSONObject(it)?.optString("actor") }.distinct()
    }
    var selectedLook by remember { mutableStateOf(lookKeys.firstOrNull() ?: "motion_comic_cinema") }
    var selectedWeather by remember { mutableStateOf(weatherKeys.firstOrNull() ?: "monsoon") }
    var selectedCamMove by remember { mutableStateOf("slow_push") }
    var selectedRoom by remember { mutableStateOf(roomKeys.firstOrNull() ?: "") }
    var selectedProp by remember { mutableStateOf(propKeys.firstOrNull() ?: "") }
    var newSceneName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Shot Wiring & Direction", trailing = {
            KmButton("Vault", { vm.activeModal = StudioModal.VAULT })
        }) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("Auto-Direct", { vm.autoDirectStory() }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Horror Edit", { vm.autoHorrorEdit() }, danger = true, modifier = Modifier.weight(1f))
                KmButton("Speakers", { vm.autoCutToSpeakers() }, modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Drama", { vm.autoGenreEdit("drama") })
                KmButton("Comedy", { vm.autoGenreEdit("comedy") })
                KmButton("Crime", { vm.autoGenreEdit("crime") })
                KmButton("Myth", { vm.autoGenreEdit("mythology") })
                KmButton(if (vm.isFittingTts) "WAV…" else "Fit All WAV", { vm.fitAllShotDurationsToTts() }, primary = true, icon = Icons.Rounded.GraphicEq)
                KmButton("Fit Shot", { vm.fitShotDurationToTts(vm.activeShotIdx) }, teal = true)
                KmButton("Shot", { vm.previewActiveShotWithAudio() }, active = true, icon = Icons.Rounded.PlayArrow)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Scene", sceneKeys, shot.optString("scene"), { vm.mutateProject(true) { _ -> shot.put("scene", it) } }, Modifier.weight(1f))
                KmDropdown("Palette", palKeys, shot.optString("palette"), { vm.mutateProject(true) { _ -> shot.put("palette", it) } }, Modifier.weight(1f))
            }
            KmSlider("Duration", shot.optDouble("duration", 3.0).toFloat(), 0.5f..15f, String.format(Locale.US, "%.1fs", shot.optDouble("duration", 3.0))) {
                vm.mutateProject { _ -> shot.put("duration", ((it * 10).toInt() / 10.0)) }
            }
            val curTrans = shot.optString("transition_in", "cut").ifBlank { "cut" }
            val curTransDur = shot.optDouble("transition_dur", 0.48).toFloat().coerceIn(0.15f, 1.50f)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown(
                    "Transition In",
                    ProjectEngine.SHOT_TRANSITIONS.map { it.id },
                    curTrans,
                    { vm.setShotTransition(vm.activeShotIdx, it) },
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
            if (curTrans != "cut") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        KmSlider("Trans Dur", curTransDur, 0.15f..1.50f, String.format(Locale.US, "%.2fs", curTransDur)) {
                            vm.mutateProject(recordHistory = false) { _ -> shot.put("transition_dur", (kotlin.math.round(it * 20f) / 20f).toDouble()) }
                        }
                    }
                    KmButton("Seam", { vm.previewTransitionIntoShot(vm.activeShotIdx) }, teal = true, icon = Icons.Rounded.PlayArrow)
                    KmButton("Picker", { vm.openTransitionPicker(vm.activeShotIdx) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Quick Cam Move", listOf("slow_push", "pull_back", "pan_lr", "crash_zoom", "crane_up", "focus_rack"), selectedCamMove, { selectedCamMove = it }, Modifier.weight(1f))
                KmButton("Apply", { vm.applyQuickCamMove(selectedCamMove) }, primary = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Focus Actor", castActors, cam.optString("focus"), { vm.mutateProject { _ -> cam.put("focus", it) } }, Modifier.weight(1f))
                KmDropdown("Pan Focus To", castActors, cam.optString("focus_end"), { vm.mutateProject { _ -> cam.put("focus_end", it) } }, Modifier.weight(1f))
            }
            KmSlider("Zoom Start", cam.optDouble("zoom0", 1.0).toFloat(), 0.6f..2.6f, String.format(Locale.US, "%.2fx", cam.optDouble("zoom0", 1.0))) {
                vm.mutateProject { _ -> cam.put("zoom0", ((it * 20).toInt() / 20.0)) }
            }
            KmSlider("Zoom End", cam.optDouble("zoom1", 1.0).toFloat(), 0.6f..2.6f, String.format(Locale.US, "%.2fx", cam.optDouble("zoom1", 1.0))) {
                vm.mutateProject { _ -> cam.put("zoom1", ((it * 20).toInt() / 20.0)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Cam Feel", listOf("steady", "handheld", "impact_shake", "heartbeat_zoom", "whip_zoom", "slow_push", "run_bounce", "earthquake"), cam.optString("cam_feel", "steady"), { vm.mutateProject { _ -> cam.put("cam_feel", it) } }, Modifier.weight(1f))
                KmDropdown("Zoom Ease", listOf("linear", "ease_in_out", "whip_in", "whip_out", "overshoot"), cam.optString("zoom_ease", "linear"), { vm.mutateProject { _ -> cam.put("zoom_ease", it) } }, Modifier.weight(1f))
            }
            KmSlider("Dutch Tilt", cam.optDouble("tilt", 0.0).toFloat(), -20f..20f, "${cam.optDouble("tilt", 0.0).toInt()}°") {
                vm.mutateProject { _ -> cam.put("tilt", it.toInt()) }
            }
            KmSlider("Cam Shake", cam.optDouble("shake", 0.0).toFloat(), 0f..20f, "${cam.optDouble("shake", 0.0).toInt()}") {
                vm.mutateProject { _ -> cam.put("shake", it.toInt()) }
            }
            KmSlider("Parallax", cam.optDouble("parallax", 0.55).toFloat(), 0f..1f, String.format(Locale.US, "%.2f", cam.optDouble("parallax", 0.55))) {
                vm.mutateProject { _ -> cam.put("parallax", it.toDouble()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Set Start", { vm.setCamStart() }, modifier = Modifier.weight(1f))
                KmButton("Set End", { vm.setCamEnd() }, modifier = Modifier.weight(1f))
                KmButton("Jolt", { vm.beatImpactJolt() }, active = true, modifier = Modifier.weight(1f))
                KmButton("Reset", { vm.resetCamera() }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton(if (vm.showCamBox) "Cam Box: ON" else "Cam Box: OFF", { vm.showCamBox = !vm.showCamBox }, active = vm.showCamBox, modifier = Modifier.weight(1f))
                KmButton("BG Image", onPickBgImage, teal = true, modifier = Modifier.weight(1f))
                KmButton("Clear BG", { vm.clearBgImage() }, danger = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Light→All", { vm.applyLightingToAllShots() }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Cam Feel→All", { vm.applyCameraFeelToAllShots() }, modifier = Modifier.weight(1f))
                KmButton("Match Prev", { vm.matchPrevShotCamera() }, active = vm.activeShotIdx > 0, modifier = Modifier.weight(1f))
            }
        }

        InspectorCard("Cinema Looks & Weather Presets") {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Cinema Look (7)", lookKeys, selectedLook, { selectedLook = it }, Modifier.weight(1f))
                KmButton("Grid", { vm.activeVisualPicker = "look" }, teal = true)
                KmButton("Shot", { vm.applyCinemaLook(selectedLook, "shot") })
                KmButton("All", { vm.applyCinemaLook(selectedLook, "all") }, primary = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Weather (6)", weatherKeys, selectedWeather, { selectedWeather = it }, Modifier.weight(1f))
                KmButton("Apply", { vm.applyWeatherPreset(selectedWeather) }, teal = true)
            }
        }

        InspectorCard("Rooms (37), Props (62) & Scene Layers", initialExpanded = false) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Room Template", roomKeys, selectedRoom, { selectedRoom = it }, Modifier.weight(1f))
                KmButton("Grid", { vm.activeVisualPicker = "room" }, teal = true)
                KmButton("Load", { if (selectedRoom.isNotBlank()) vm.loadRoomTemplate(selectedRoom) }, primary = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Quick Prop", propKeys, selectedProp, { selectedProp = it }, Modifier.weight(1f))
                KmButton("+ Prop", { if (selectedProp.isNotBlank()) vm.insertQuickProp(selectedProp) }, teal = true)
            }
            if (!vm.isSimpleMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    KmTextField("New Scene Name", newSceneName, { newSceneName = it }, modifier = Modifier.weight(1f))
                    KmButton("+ Scene", { vm.addNewScene(newSceneName); newSceneName = "" })
                }
                val bgArr = scene?.optJSONArray("bg")
                if (bgArr != null && bgArr.length() > 0) {
                    Text("Scene Layers (${bgArr.length()})", color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    for (i in 0 until minOf(bgArr.length(), 15)) {
                        val el = bgArr.optJSONObject(i) ?: continue
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}. ${el.optString("type")} ${el.optString("fill")}", color = KmColors.Text, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            KmButton("×", { vm.deleteSceneLayer(i) }, danger = true)
                        }
                    }
                }
            }
        }

        InspectorCard("Atmosphere, Lighting & FX", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("→ Scene", { vm.applyShotLookToSameScene() })
                KmButton("→ All", { vm.applyShotLookToAll() }, teal = true)
            }
        }) {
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
            if (!vm.isSimpleMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("Practical Light", listOf("", "spotlight", "fire_flicker", "tv_glow", "police_flash"), shot.optString("practical_light"), { vm.mutateProject { _ -> shot.put("practical_light", it) } }, Modifier.weight(1f))
                    KmDropdown("World Extras", listOf("", "passing_cars", "flying_birds", "stray_dog", "crowd_walkers", "drifting_clouds"), shot.optString("world_extras"), { vm.mutateProject { _ -> shot.put("world_extras", it) } }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("FG Preset", listOf("", "indoor_table", "tree_branches", "curtain_frame", "city_railing", "crowd_shoulders", "desk_monitor"), shot.optString("fg_preset"), { vm.mutateProject { _ -> shot.put("fg_preset", it) } }, Modifier.weight(1f))
                    KmDropdown("Beat FX", listOf("", "shock_cutin", "romantic_bokeh", "memory_dream", "tension_pulse"), shot.optString("beat_fx"), { vm.mutateProject { _ -> shot.put("beat_fx", it) } }, Modifier.weight(1f))
                }
                KmDropdown("Frame Overlay", listOf("", "car_windshield", "car_backseat_pov", "side_mirror", "first_person_walk", "doorway_peek", "window_frame", "phone_screen"), shot.optString("frame_overlay"), { vm.mutateProject { _ -> shot.put("frame_overlay", it) } })
                KmSlider("Vignette", shot.optDouble("vignette", 0.36).toFloat(), 0f..0.85f, String.format(Locale.US, "%.2f", shot.optDouble("vignette", 0.36))) {
                    vm.mutateProject { _ -> shot.put("vignette", it.toDouble()) }
                }
                KmSlider("Bloom", shot.optDouble("bloom", 0.0).toFloat(), 0f..1f, String.format(Locale.US, "%.2f", shot.optDouble("bloom", 0.0))) {
                    vm.mutateProject { _ -> shot.put("bloom", it.toDouble()) }
                }
                KmSlider("FX Density", shot.optDouble("fx_density", 1.0).toFloat(), 0.3f..2.5f, String.format(Locale.US, "%.1fx", shot.optDouble("fx_density", 1.0))) {
                    vm.mutateProject { _ -> shot.put("fx_density", it.toDouble()) }
                }
                KmSlider("Wind", shot.optDouble("wind", 0.6).toFloat(), 0f..2.5f, String.format(Locale.US, "%.1f", shot.optDouble("wind", 0.6))) {
                    vm.mutateProject { _ -> shot.put("wind", it.toDouble()) }
                }
            }
            val fxList = listOf("letterbox", "rain", "fog", "heat_haze", "dust_motes", "sunbeams", "fireflies", "petals", "snow", "film_grain", "speed_lines", "lens_flare", "wet_reflections", "lightning")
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

        InspectorCard("Title Card, Comic SFX & Story Insert", initialExpanded = false) {
            val tc = shot.optJSONObject("title_card") ?: JSONObject().also { shot.put("title_card", it) }
            KmTextField("Title Text", tc.optString("text"), { vm.mutateProject { _ -> tc.put("text", it) } })
            KmDropdown("Title Style", listOf("center", "chapter", "lower_third", "outro", "end_card"), tc.optString("style", "center"), { vm.mutateProject { _ -> tc.put("style", it) } })
            val cs = shot.optJSONObject("comic_sfx") ?: JSONObject().also { shot.put("comic_sfx", it) }
            KmDropdown("Comic SFX Preset", listOf("", "धड़ाम!", "खट-खट!", "THUD!", "RING!", "CRACK!", "GASP!", "BOOM!", "WHOOSH!", "SLAP!"), cs.optString("text"), { vm.mutateProject { _ -> cs.put("text", it); if (!cs.has("at")) cs.put("at", 0.2) } })
            val si = shot.optJSONObject("story_insert") ?: JSONObject().also { shot.put("story_insert", it) }
            KmDropdown("Story Insert", listOf("", "whatsapp_chat", "incoming_call", "handwritten_note", "breaking_news", "cctv_hud"), si.optString("type"), { vm.mutateProject { _ -> si.put("type", it) } })
            if (si.optString("type").isNotBlank()) {
                KmTextField("Insert Title", si.optString("title"), { vm.mutateProject { _ -> si.put("title", it) } })
                KmTextField("Lines (use | separator)", si.optString("body"), { vm.mutateProject { _ -> si.put("body", it) } })
            }
        }

        PropsLibrarySection(vm, onPickSticker = { vm.pendingStickerImport = true; onPickBgImage() })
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
    val actionKeys = vm.librariesData.optJSONObject("PREBUILT_ANIMATIONS")?.keys()?.asSequence()?.toList().orEmpty()
    val poseKeys = vm.librariesData.optJSONObject("POSE_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
    val voiceKeys = vm.librariesData.optJSONObject("VOICE_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
    val archKeys = vm.librariesData.optJSONObject("ARCHETYPES")?.keys()?.asSequence()?.toList().orEmpty()

    var selAction by remember { mutableStateOf("walk") }
    var selPose by remember { mutableStateOf(poseKeys.firstOrNull() ?: "idle") }
    var selChoreo by remember { mutableStateOf("walk_in_left") }
    var selPair by remember { mutableStateOf("handshake") }
    var newActorName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Actors in Shot", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Voices", { vm.activeModal = StudioModal.VOICE_CAST }, active = true, icon = Icons.Rounded.RecordVoiceOver)
                KmButton("Sheet", { vm.activeModal = StudioModal.CAST_SHEET })
                KmButton("+ Spawn", { vm.addActorToShot() }, teal = true)
            }
        }) {
            if (cast.length() == 0) {
                Text("No actors in this shot.", color = KmColors.Muted, fontSize = 10.5.sp)
            } else {
                for (i in 0 until cast.length()) {
                    val c = cast.optJSONObject(i) ?: continue
                    val sel = i == vm.activeInstIdx
                    val isLocked = c.optBoolean("locked", false)
                    val isHidden = c.optBoolean("hidden", false)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) KmColors.AmberBg else KmColors.InputBg)
                            .border(1.dp, if (sel) KmColors.Accent else KmColors.Border, RoundedCornerShape(6.dp))
                            .clickable { vm.activeInstIdx = i }
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                c.optString("actor") + (if (isLocked) " (Locked)" else "") + if (isHidden) " (Hidden)" else "",
                                color = if (isHidden) KmColors.Muted else KmColors.Text,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("${c.optString("motion")} · ${c.optString("walk_mode", "auto")}", color = KmColors.Muted, fontSize = 9.5.sp, maxLines = 1)
                        }
                        KmButton("", { vm.toggleActorLock(i) }, active = isLocked, icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen)
                        KmButton("", { vm.toggleActorHidden(i) }, danger = isHidden, icon = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmTextField("Create New Actor", newActorName, { newActorName = it }, modifier = Modifier.weight(1f))
                KmButton("+ New", { vm.addNewActor(newActorName); newActorName = "" }, primary = true)
            }
        }

        // Non-Human Species Library (29 Animals, Birds, Snakes, Horror/Myth & Sci-Fi/Fantasy!)
        var creatureCat by remember { mutableStateOf("Mammals") }
        InspectorCard("Non-Human Characters (29 Species)", initialExpanded = !vm.isSimpleMode) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CreatureCatalog.CATEGORIES.forEach { cat ->
                    KmButton(cat, { creatureCat = cat }, active = creatureCat == cat)
                }
            }
            val list = CreatureCatalog.ALL.filter { it.category == creatureCat }
            list.chunked(3).forEach { rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    rowItems.forEach { preset ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(KmColors.InputBg)
                                .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
                                .clickable { vm.spawnCreature(preset) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                kmCreatureIcon(preset.category, preset.id),
                                contentDescription = preset.name,
                                tint = KmColors.Text,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                preset.name,
                                color = KmColors.Text,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("+ Spawn", color = KmColors.Accent2, fontSize = 7.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    repeat(3 - rowItems.size) { Box(Modifier.weight(1f)) }
                }
            }
        }

        if (inst != null) {
            val rig = vm.proj.optJSONObject("actors")?.optJSONObject(inst.optString("actor"))

            // WALKING, 72 ACTIONS, 22 POSES, CHOREOGRAPHY & PAIR STAGING!
            InspectorCard("Walking & Choreography", trailing = {
                KmButton("Anim Tab (112+) →", { vm.activeTab = InspectorTab.ANIM }, teal = true)
            }) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    KmButton("← Left", { vm.walkInDirection("left") }, teal = inst.optDouble("x1", inst.optDouble("x", 0.5)) < inst.optDouble("x", 0.5) - 0.02, modifier = Modifier.weight(1f))
                    KmButton("Right →", { vm.walkInDirection("right") }, teal = inst.optDouble("x1", inst.optDouble("x", 0.5)) > inst.optDouble("x", 0.5) + 0.02, modifier = Modifier.weight(1f))
                    KmButton("↓ Cam", { vm.walkInDirection("toward") }, teal = inst.optString("walk_mode") == "toward", modifier = Modifier.weight(1f))
                    KmButton("↑ Away", { vm.walkInDirection("away") }, teal = inst.optString("walk_mode") == "away", modifier = Modifier.weight(1f))
                    KmButton("Stop", { vm.walkInDirection("stop") }, danger = false)
                }
                val isAutoWalk = inst.optBoolean("autoWalk", true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmButton(if (isAutoWalk) "Auto Walk: ON" else "Auto Walk: OFF", { vm.mutateProject { _ -> inst.put("autoWalk", !isAutoWalk) } }, active = isAutoWalk, modifier = Modifier.weight(1f))
                    KmDropdown("Walk Mode", listOf("auto", "toward", "away", "inplace"), inst.optString("walk_mode", "auto"), { wm ->
                        vm.mutateProject { _ ->
                            inst.put("walk_mode", wm)
                            if (wm == "toward") { inst.put("view", "front"); inst.put("scale1", maxOf(1.45, inst.optDouble("scale1", 1.45))); inst.put("autoWalk", true) }
                            else if (wm == "away") { inst.put("view", "back"); inst.put("scale1", minOf(0.72, inst.optDouble("scale1", 0.72))); inst.put("autoWalk", true) }
                            else if (wm == "auto") { inst.remove("scale1") }
                        }
                    }, Modifier.weight(1f))
                }
                if (!vm.isSimpleMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        KmDropdown("Action Library (72)", actionKeys, selAction, { selAction = it; vm.applyPrebuiltAction(it) }, Modifier.weight(1f))
                        KmButton("Apply", { vm.applyPrebuiltAction(selAction) }, primary = true)
                        KmButton("Clr Prop", { vm.clearChoreHandProp() })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        KmDropdown("Pose Preset (22)", poseKeys, selPose, { selPose = it; vm.applyPosePreset(it) }, Modifier.weight(1f))
                        KmButton("Apply Pose", { vm.applyPosePreset(selPose) }, teal = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        KmDropdown("Entrance / Exit", listOf("walk_in_left", "walk_in_right", "walk_out_left", "walk_out_right", "fade_in", "pop_in", "clear_entrance"), selChoreo, { selChoreo = it }, Modifier.weight(1f))
                        KmButton("Run", { vm.applyChoreography(selChoreo) }, teal = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        KmDropdown("Pair Staging", listOf("hug", "handshake", "hold_hands", "shoulder_comfort", "whisper_ear", "confront_push", "share_umbrella"), selPair, { selPair = it }, Modifier.weight(1f))
                        KmButton("Snap Pair", { vm.applyPairStaging(selPair) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown("Motion End", listOf("") + motionKeys + actionKeys, inst.optString("motion_end"), { vm.mutateProject { _ -> inst.put("motion_end", it) } }, Modifier.weight(1f))
                        KmDropdown("Path Ease", listOf("linear", "ease_in_out", "ease_out", "bounce", "overshoot", "snap_back"), inst.optString("ease", "linear"), { vm.mutateProject { _ -> inst.put("ease", it) } }, Modifier.weight(1f))
                    }
                }
            }

            InspectorCard("Character Acting & Placement", trailing = {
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
                    KmButton("Grid", { vm.activeVisualPicker = "expression" }, teal = true)
                    KmDropdown("Motion", motionKeys, inst.optString("motion"), { vm.mutateProject { _ -> inst.put("motion", it) } }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("Posture", listOf("stand", "sit", "kneel", "lean"), inst.optString("posture", "stand"), { vm.mutateProject { _ -> inst.put("posture", it) } }, Modifier.weight(1f))
                    KmDropdown("Hand Pose", listOf("open", "point", "fist", "palm_up", "hold_grip", "wave", "namaste"), inst.optString("hand_pose", "open"), { vm.mutateProject { _ -> inst.put("hand_pose", it) } }, Modifier.weight(1f))
                }
                if (!vm.isSimpleMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown("Special Pose", listOf("", "sleeping_bed", "lying_floor", "curled_fetal", "peeking_corner", "falling_air", "crawling_floor", "driving_seat", "praying_kneel", "lounging_recline"), inst.optString("special_pose"), { vm.mutateProject { _ -> inst.put("special_pose", it) } }, Modifier.weight(1f))
                        KmDropdown("Look At", listOf("", "camera", "left", "right", "up", "down") + actorKeys, inst.optString("look_at"), { vm.mutateProject { _ -> inst.put("look_at", it) } }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown("Condition", listOf("", "rain_soaked", "bandaged", "bruised", "muddy", "sweaty", "dusty"), inst.optString("condition"), { vm.mutateProject { _ -> inst.put("condition", it) } }, Modifier.weight(1f))
                        KmDropdown("Outfit Override", listOf("") + ALL_OUTFITS, inst.optString("outfit_override"), { vm.mutateProject { _ -> inst.put("outfit_override", it) } }, Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    KmButton(if (inst.optInt("facing", 1) >= 0) "Right →" else "← Left", { vm.mutateProject { _ -> inst.put("facing", if (inst.optInt("facing", 1) >= 0) -1 else 1) } }, modifier = Modifier.weight(1f))
                    KmButton(if (inst.optBoolean("talking", false)) "Talk ●" else "Talk", { vm.mutateProject { _ -> inst.put("talking", !inst.optBoolean("talking", false)) } }, active = inst.optBoolean("talking", false), modifier = Modifier.weight(1f))
                    KmButton("Tears", { vm.mutateProject { _ -> inst.put("tears", !inst.optBoolean("tears", false)) } }, teal = inst.optBoolean("tears", false))
                    KmButton("Sweat", { vm.mutateProject { _ -> inst.put("sweat", !inst.optBoolean("sweat", false)) } }, teal = inst.optBoolean("sweat", false))
                }
                KmSlider("Start X", inst.optDouble("x", 0.5).toFloat(), -0.15f..1.15f, "${(inst.optDouble("x", 0.5) * 100).toInt()}%") {
                    vm.mutateProject { _ -> inst.put("x", it.toDouble()) }
                }
                KmSlider("End X", inst.optDouble("x1", inst.optDouble("x", 0.5)).toFloat(), -0.15f..1.15f, "${(inst.optDouble("x1", 0.5) * 100).toInt()}%") {
                    vm.mutateProject { _ -> inst.put("x1", it.toDouble()) }
                }
                KmSlider("Ground Y", inst.optDouble("y", 0.83).toFloat(), 0.45f..0.96f, "${(inst.optDouble("y", 0.83) * 100).toInt()}%") {
                    vm.mutateProject { _ -> inst.put("y", it.toDouble()); inst.put("y1", it.toDouble()) }
                }
                KmSlider("End Scale", inst.optDouble("scale1", 1.0).toFloat(), 0.4f..2.0f, String.format(Locale.US, "%.2fx", inst.optDouble("scale1", 1.0))) {
                    vm.mutateProject { _ -> inst.put("scale1", it.toDouble()) }
                }
                KmSlider("Body Rot", inst.optDouble("body_rot", 0.0).toFloat(), -90f..90f, "${inst.optDouble("body_rot", 0.0).toInt()}°") {
                    vm.mutateProject { _ -> inst.put("body_rot", it.toDouble()) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("VFX Icon", listOf("", "shock", "excl", "quest", "anger", "sparkle", "hearts", "lightbulb", "sweat_drop", "zzz"), inst.optString("vfx"), { vm.mutateProject { _ -> inst.put("vfx", it) } }, Modifier.weight(1f))
                    KmDropdown("Bubble", listOf("", "speech", "shout", "thought", "whisper"), inst.optString("bubble"), { vm.mutateProject { _ -> inst.put("bubble", it) } }, Modifier.weight(1f))
                }
                if (inst.optString("bubble").isNotBlank()) {
                    KmTextField("Bubble Text", inst.optString("bubble_text"), { vm.mutateProject { _ -> inst.put("bubble_text", it) } })
                }
            }

            if (rig != null) {
                val actorKey = inst.optString("actor")
                val curSpecies = rig.optString("species", "human").ifBlank { "human" }
                val activePreset = CreatureCatalog.find(curSpecies)
                val isCreature = activePreset != null
                val morph = rig.optJSONObject("morph") ?: JSONObject().also { rig.put("morph", it) }

                if (isCreature && activePreset != null) {
                    InspectorCard("Creature Editor · ${activePreset.icon} ${activePreset.name}", initialExpanded = true, trailing = {
                        KmButton("Turnaround", { vm.activeModal = StudioModal.CAST_SHEET }, teal = true)
                    }) {
                        val previewBmp = remember(actorKey, vm.revision) {
                            vm.renderer.renderCastTurnaround(vm.proj, actorKey, 540, 210)
                        }
                        Image(
                            previewBmp.asImageBitmap(),
                            contentDescription = "Creature preview",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KmDropdown(
                                "Species",
                                listOf("human") + CreatureCatalog.ALL.map { it.id },
                                curSpecies,
                                { vm.changeActiveActorSpecies(it) },
                                Modifier.weight(1f)
                            )
                            KmDropdown(
                                "Trait / Mark",
                                CreatureCatalog.TRAIT_OPTIONS,
                                rig.optString("species_trait").ifBlank { "auto" },
                                { vm.mutateProject { _ -> rig.put("species_trait", it) } },
                                Modifier.weight(1f)
                            )
                        }
                        val cSize = rig.optDouble("creature_size", 1.0).toFloat()
                        KmSlider("Creature Size", cSize, 0.5f..1.8f, String.format(Locale.US, "%.2fx", cSize)) {
                            vm.mutateProject { _ -> rig.put("creature_size", it.toDouble()) }
                        }
                        FaceColorSwatchRow(
                            label = "Primary",
                            selectedHex = rig.optString("primary", activePreset.primary),
                            swatches = listOf("#F8FAFC", "#D99A4E", "#EA7C24", "#C68B59", "#7C4A2D", "#5C3A21", "#6B7280", "#1F2937", "#16A34A", "#0369A1", "#991B1B", "#581C87", "#F472B6")
                        ) { hex -> vm.mutateProject { _ -> rig.put("primary", hex) } }
                        FaceColorSwatchRow(
                            label = "Secondary",
                            selectedHex = rig.optString("secondary", activePreset.secondary),
                            swatches = listOf("#FFFFFF", "#FFF1DB", "#FDE68A", "#E6BE98", "#9CA3AF", "#3B2314", "#1E293B", "#EF4444", "#059669", "#F59E0B", "#DDD6FE")
                        ) { hex -> vm.mutateProject { _ -> rig.put("secondary", hex) } }
                        FaceColorSwatchRow(
                            label = "Accent",
                            selectedHex = rig.optString("accent", activePreset.accent),
                            swatches = listOf("#FACC15", "#F59E0B", "#EF4444", "#DC2626", "#38BDF8", "#F472B6", "#111827", "#F8FAFC", "#92400E")
                        ) { hex -> vm.mutateProject { _ -> rig.put("accent", hex) } }
                        FaceColorSwatchRow(
                            label = "Eye Glow",
                            selectedHex = rig.optString("irisColor", activePreset.irisColor),
                            swatches = listOf("#111827", "#2B1B12", "#D97706", "#FDE047", "#38BDF8", "#16A34A", "#EF4444", "#D9F99D")
                        ) { hex -> vm.mutateProject { _ -> rig.put("irisColor", hex) } }
                        Text("Quick Creature Actions", color = KmColors.Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("idle" to "Idle", "walk" to "Walk", "run" to "Run", "fly" to "Fly", "talk" to "Talk", "punch" to "Attack", "sit" to "Sit", "sleep_front" to "Sleep", "angry" to "Angry", "fear" to "Fear").forEach { (mk, lbl) ->
                                KmButton(lbl, {
                                    vm.mutateProject { _ ->
                                        inst.put("motion", mk)
                                        if (mk == "walk" || mk == "run" || mk == "fly") {
                                            inst.put("autoWalk", true)
                                            if (kotlin.math.abs(inst.optDouble("x1", inst.optDouble("x", 0.5)) - inst.optDouble("x", 0.5)) < 0.02) {
                                                inst.put("x1", (inst.optDouble("x", 0.35) + 0.30).coerceIn(0.08, 0.92))
                                            }
                                        }
                                        if (mk == "talk") inst.put("talking", true)
                                    }
                                }, active = inst.optString("motion") == mk)
                            }
                        }
                    }
                }

                val accSet = remember(vm.revision, actorKey) {
                    val a = rig.optJSONArray("accessories") ?: JSONArray()
                    (0 until a.length()).map { a.optString(it) }.toSet()
                }
                fun toggleRigAcc(key: String) {
                    vm.mutateProject { _ ->
                        val next = accSet.toMutableSet()
                        if (key in next) next.remove(key) else next.add(key)
                        rig.put("accessories", JSONArray(next.toList()))
                    }
                }

                // Dedicated Face, Hair & Outfit Editor (shown expanded for humans!)
                if (!isCreature) InspectorCard("Face, Hair & Outfit Editor", initialExpanded = true, trailing = {
                    KmButton("Turnaround", { vm.activeModal = StudioModal.CAST_SHEET }, teal = true)
                }) {
                    val hasCustomHair = (rig.optJSONArray("customHair")?.length() ?: 0) > 0 || (rig.optJSONArray("customBackHair")?.length() ?: 0) > 0
                    val hasCustomOutfit = (rig.optJSONArray("customOutfit")?.length() ?: 0) > 0
                    val curShotOutfitOverride = inst.optString("outfit_override")
                    val hairSelected = if (hasCustomHair) "custom (vector)" else rig.optString("hairStyle").ifBlank { "short_swept" }
                    val outfitSelected = if (hasCustomOutfit) "custom (vector)" else rig.optString("outfit").ifBlank { rig.optString("outfitStyle", "shirt") }

                    val previewBmp = remember(actorKey, vm.revision) {
                        vm.renderer.renderCastTurnaround(vm.proj, actorKey, 540, 210)
                    }
                    Image(
                        previewBmp.asImageBitmap(),
                        contentDescription = "Face preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp)),
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown("Hair Style", ALL_HAIR_STYLES, hairSelected, { vm.setActorHairStyle(actorKey, it) }, Modifier.weight(1f))
                        KmDropdown("Outfit", ALL_OUTFITS, outfitSelected, { vm.setActorOutfit(actorKey, it) }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmButton("Hair Grid (24)", { vm.activeVisualPicker = "hair" }, teal = true, modifier = Modifier.weight(1f))
                        KmButton("Outfit Grid (24)", { vm.activeVisualPicker = "outfit" }, teal = true, modifier = Modifier.weight(1f))
                    }
                    if (hasCustomHair || hasCustomOutfit || curShotOutfitOverride.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (hasCustomHair) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().background(KmColors.InputBg, RoundedCornerShape(6.dp)).border(1.dp, KmColors.Accent, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Custom vector hair active (locks preset/color)", color = KmColors.Text, fontSize = 9.5.sp, modifier = Modifier.weight(1f))
                                    KmButton("Reset Hair", { vm.clearActorCustomHair(actorKey) }, active = true)
                                }
                            }
                            if (hasCustomOutfit) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().background(KmColors.InputBg, RoundedCornerShape(6.dp)).border(1.dp, KmColors.Accent, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Custom vector outfit active (overlays preset)", color = KmColors.Text, fontSize = 9.5.sp, modifier = Modifier.weight(1f))
                                    KmButton("Reset Outfit", { vm.clearActorCustomOutfit(actorKey) }, active = true)
                                }
                            }
                            if (curShotOutfitOverride.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().background(KmColors.InputBg, RoundedCornerShape(6.dp)).border(1.dp, KmColors.Border, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Shot override active: $curShotOutfitOverride", color = KmColors.Muted, fontSize = 9.5.sp, modifier = Modifier.weight(1f))
                                    KmButton("Clear", { vm.mutateProject { _ -> inst.remove("outfit_override") } })
                                }
                            }
                        }
                    }
                    if (!vm.isSimpleMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KmDropdown("Pattern", listOf("", "stripes", "plaid", "polka", "camo", "indian_border"), rig.optString("pattern"), { vm.mutateProject { _ -> rig.put("pattern", it) } }, Modifier.weight(1f))
                            KmDropdown("Hat", listOf("", "cap", "beanie", "fedora", "police_cap", "chef_hat", "hard_hat", "grad_cap", "crown", "hijab", "turban", "cowboy", "beret", "witch_hat", "helmet"), rig.optString("hat"), { vm.mutateProject { _ -> rig.put("hat", it) } }, Modifier.weight(1f))
                            KmDropdown("Footwear", listOf("dress_shoes", "sneakers", "boots", "heels", "sandals", "barefoot"), rig.optString("footwear", "dress_shoes"), { vm.mutateProject { _ -> rig.put("footwear", it) } }, Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown(
                            "Face Shape",
                            listOf("oval", "round", "soft_round", "square_strong", "sharp_angular", "heart", "long", "chubby"),
                            rig.optString("face_shape").ifBlank { rig.optString("faceShape", "oval") },
                            { vm.mutateProject { _ -> rig.put("face_shape", it); rig.put("faceShape", it) } },
                            Modifier.weight(1f)
                        )
                        KmDropdown(
                            "Eye Style",
                            listOf("almond", "round_big", "sharp_fierce", "doe_soft", "hooded", "narrow_wise", "sleepy"),
                            rig.optString("eye_style").ifBlank { rig.optString("eyeStyle", "almond") },
                            { vm.mutateProject { _ -> rig.put("eye_style", it) } },
                            Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown(
                            "Nose Style",
                            listOf("sculpted", "button", "slim_sharp", "broad", "aquiline", "snub", "minimal"),
                            rig.optString("nose_style").ifBlank { rig.optString("noseStyle", "sculpted") },
                            { vm.mutateProject { _ -> rig.put("nose_style", it) } },
                            Modifier.weight(1f)
                        )
                        KmDropdown(
                            "Ear Style",
                            listOf("normal", "small", "large", "pointed", "round", "stud_earring"),
                            rig.optString("ear_style").ifBlank { rig.optString("earStyle", "normal") },
                            { vm.mutateProject { _ -> rig.put("ear_style", it) } },
                            Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown(
                            "Brow Style",
                            listOf("classic", "thick_bold", "arched_glam", "straight", "bushy", "thin_fine"),
                            rig.optString("brow_style").ifBlank { rig.optString("browStyle", "classic") },
                            { vm.mutateProject { _ -> rig.put("brow_style", it) } },
                            Modifier.weight(1f)
                        )
                        KmDropdown(
                            "Lip Style",
                            listOf("natural", "full_gloss", "thin", "heart", "wide"),
                            rig.optString("lip_style").ifBlank { rig.optString("lipStyle", "natural") },
                            { vm.mutateProject { _ -> rig.put("lip_style", it) } },
                            Modifier.weight(1f)
                        )
                    }
                    if (!vm.isSimpleMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KmDropdown(
                                "Face Mark",
                                listOf("", "freckles", "beauty_mark", "scar_cheek", "scar_brow", "tilak", "bindi_round", "dimples"),
                                rig.optString("face_mark").ifBlank { rig.optString("faceMark", "") },
                                { vm.mutateProject { _ -> rig.put("face_mark", it) } },
                                Modifier.weight(1f)
                            )
                            KmDropdown(
                                "Eyewear",
                                listOf("", "round_wire", "square_thick", "aviator", "sunglasses", "monocle", "eyepatch", "vr_visor"),
                                rig.optString("eyewear"),
                                { vm.mutateProject { _ -> rig.put("eyewear", it) } },
                                Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KmDropdown(
                                "Beard",
                                listOf("", "stubble", "short_boxed", "full_beard", "goatee"),
                                rig.optString("beardStyle"),
                                { vm.mutateProject { _ -> rig.put("beardStyle", it) } },
                                Modifier.weight(1f)
                            )
                            KmDropdown(
                                "Mustache",
                                listOf("", "classic_chevron", "handlebar", "walrus", "pencil_thin"),
                                rig.optString("mustacheStyle"),
                                { vm.mutateProject { _ -> rig.put("mustacheStyle", it) } },
                                Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            KmButton("Bindi", { toggleRigAcc("bindi") }, active = "bindi" in accSet, modifier = Modifier.weight(1f))
                            KmButton("Jhumka", { toggleRigAcc("jhumka") }, active = "jhumka" in accSet, modifier = Modifier.weight(1f))
                            KmButton("Glasses", { toggleRigAcc("glasses") }, teal = "glasses" in accSet, modifier = Modifier.weight(1f))
                            KmButton("Shades", { toggleRigAcc("sunglasses") }, teal = "sunglasses" in accSet, modifier = Modifier.weight(1f))
                        }
                    }
                    FaceColorSwatchRow(
                        label = "Skin",
                        selectedHex = rig.optString("skin", "#DCA27C"),
                        swatches = listOf("#F6D7C3", "#EDBFA0", "#DCA27C", "#C68B63", "#A66E49", "#835234", "#5B3824")
                    ) { hex -> vm.mutateProject { _ -> rig.put("skin", hex) } }
                    FaceColorSwatchRow(
                        label = "Eyes",
                        selectedHex = rig.optString("irisColor", "#4A2E1B"),
                        swatches = listOf("#231815", "#4A2E1B", "#854D0E", "#0369A1", "#047857", "#475569", "#6D28D9")
                    ) { hex -> vm.mutateProject { _ -> rig.put("irisColor", hex) } }
                    FaceColorSwatchRow(
                        label = "Lips",
                        selectedHex = rig.optString("lipColor", "#B56A5A"),
                        swatches = listOf("#C58C80", "#B56A5A", "#DB707F", "#BE185D", "#B91C1C", "#8B5E5A")
                    ) { hex -> vm.mutateProject { _ -> rig.put("lipColor", hex) } }
                    FaceColorSwatchRow(
                        label = "Hair/Brow",
                        selectedHex = rig.optString("hair", "#1A1412"),
                        swatches = listOf("#111014", "#1A1412", "#3B2314", "#7C2D12", "#B45309", "#94A3B8")
                    ) { hex -> vm.mutateProject { _ -> rig.put("hair", hex) } }
                    FaceColorSwatchRow(
                        label = "Outfit",
                        selectedHex = rig.optString("primary", "#2F5478"),
                        swatches = listOf("#2F5478", "#B91C1C", "#15803D", "#6D28D9", "#D97706", "#0F172A", "#E2E8F0", "#DB2777")
                    ) { hex -> vm.mutateProject { _ -> rig.put("primary", hex) } }
                    if (!vm.isSimpleMode) {
                        FaceColorSwatchRow(
                            label = "Trim/Pant",
                            selectedHex = rig.optString("secondary", "#1E2533"),
                            swatches = listOf("#1E2533", "#0F172A", "#334155", "#44403C", "#78350F", "#1E3A8A", "#E5E7EB")
                        ) { hex -> vm.mutateProject { _ -> rig.put("secondary", hex) } }
                        FaceColorSwatchRow(
                            label = "Accent",
                            selectedHex = rig.optString("accent", "#F59E0B"),
                            swatches = listOf("#F59E0B", "#FACC15", "#F8FAFC", "#DC2626", "#38BDF8", "#10B981", "#F472B6")
                        ) { hex -> vm.mutateProject { _ -> rig.put("accent", hex) } }
                        FaceColorSwatchRow(
                            label = "Shoes",
                            selectedHex = rig.optString("shoeColor", "#14161A"),
                            swatches = listOf("#14161A", "#3B2314", "#78350F", "#475569", "#F8FAFC", "#991B1B")
                        ) { hex -> vm.mutateProject { _ -> rig.put("shoeColor", hex) } }

                        // Quick facial proportion sliders
                        listOf(
                            "eye_size" to "Eye Size",
                            "eye_space" to "Eye Space",
                            "nose_size" to "Nose Size",
                            "ear_size" to "Ear Size",
                            "mouth_w" to "Mouth W",
                            "face_w" to "Face W",
                            "jaw" to "Jawline"
                        ).forEach { (mk, lbl) ->
                            val v = morph.optDouble(mk, 1.0).toFloat()
                            KmSlider(lbl, v, 0.7f..1.4f, String.format(Locale.US, "%.2f", v)) {
                                vm.mutateProject { _ -> morph.put(mk, it.toDouble()) }
                            }
                        }
                    }
                }

                InspectorCard("Character Appearance & Style", initialExpanded = false, trailing = {
                    KmButton("→ All Cast", { vm.applyStyleToAllCast() })
                }) {
                    if (!vm.isSimpleMode) {
                        Text("1-Click Archetypes", color = KmColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            archKeys.forEach { ak -> KmButton(ak, { vm.applyArchetype(ak) }) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KmDropdown("Hand Prop", com.kathamotion.studio.nativeapp.render.PropCatalog.HAND_PROPS, rig.optString("hand_prop"), { vm.mutateProject { _ -> rig.put("hand_prop", it) } }, Modifier.weight(1f))
                        KmDropdown("Build", listOf("athletic", "slim", "feminine", "broad"), rig.optString("build", "athletic"), { vm.mutateProject { _ -> rig.put("build", it) } }, Modifier.weight(1f))
                    }
                    if (rig.optString("hand_prop").isNotBlank()) {
                        HandPropTransformControls(
                            vm = vm,
                            target = rig,
                            fallback = null,
                            forActor = true,
                            propLabel = rig.optString("hand_prop")
                        )
                    }
                    if (!vm.isSimpleMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KmDropdown("Age", listOf("young_adult", "child", "teen", "middle_aged", "elderly"), rig.optString("age", "young_adult"), { vm.mutateProject { _ -> rig.put("age", it) } }, Modifier.weight(1f))
                            KmDropdown("Render Style", listOf("motion_comic_cinema", "graphic_novel", "noir_ink", "lineless_painterly", "silhouette"), rig.optString("render_style", "motion_comic_cinema"), { vm.mutateProject { _ -> rig.put("render_style", it) } }, Modifier.weight(1f))
                        }
                    }
                    val aPitch = rig.optDouble("voice_pitch", vm.ttsPitch.toDouble()).toFloat()
                    val aRate = rig.optDouble("voice_rate", vm.ttsRate.toDouble()).toFloat()
                    val aFx = rig.optString("voice_fx", "normal").ifBlank { "normal" }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        KmDropdown("Voice Preset", listOf("") + voiceKeys, rig.optString("voice_preset"), { if (it.isNotBlank()) vm.applyVoicePreset(it) }, Modifier.weight(1f))
                        KmButton("Test", {
                            vm.testTtsVoice(
                                sampleText = "Hello, this is ${rig.optString("name", "your actor")}.",
                                voiceOverride = rig.optString("tts_voice").ifBlank { null },
                                pitchOverride = aPitch,
                                rateOverride = aRate,
                                voiceFx = aFx
                            )
                        }, teal = true, icon = Icons.Rounded.VolumeUp)
                    }
                    val actorVoiceLabels = listOf("Use Global Voice") + vm.ttsVoices.map { it.displayLabel }
                    val curActorVoice = rig.optString("tts_voice")
                    val curActorVoiceLabel = vm.ttsVoices.firstOrNull { it.name == curActorVoice }?.displayLabel ?: "Use Global Voice"
                    KmDropdown("Actor Device Voice", actorVoiceLabels, curActorVoiceLabel, { picked ->
                        val match = vm.ttsVoices.firstOrNull { it.displayLabel == picked }
                        vm.mutateProject { _ -> rig.put("tts_voice", match?.name ?: "") }
                        if (match != null) {
                            vm.testTtsVoice(
                                sampleText = "Hello, I am ${rig.optString("name", "your character")}.",
                                voiceOverride = match.name,
                                pitchOverride = aPitch,
                                rateOverride = aRate,
                                voiceFx = aFx
                            )
                        }
                    })
                    KmSlider("Actor Pitch", aPitch, 0.6f..1.8f, String.format(Locale.US, "%.2fx", aPitch)) {
                        vm.mutateProject { _ -> rig.put("voice_pitch", it.toDouble()) }
                    }
                    KmSlider("Actor Speed", aRate, 0.5f..1.8f, String.format(Locale.US, "%.2fx", aRate)) {
                        vm.mutateProject { _ -> rig.put("voice_rate", it.toDouble()) }
                    }
                    KmDropdown(
                        "Voice FX (Live + Export)",
                        com.kathamotion.studio.nativeapp.audio.VoiceEffectsProcessor.PRESETS,
                        aFx,
                        { vm.setActorVoiceFx(it) }
                    )
                }

                if (!vm.isSimpleMode) InspectorCard("Body Morph Sliders", initialExpanded = false, trailing = {
                    KmButton("Reset", { vm.resetMorph() })
                }) {
                    listOf("height", "body_w", "shoulders", "waist", "limbs", "head_size").forEach { mk ->
                        val v = morph.optDouble(mk, 1.0).toFloat()
                        KmSlider(mk, v, 0.7f..1.4f, String.format(Locale.US, "%.2f", v)) {
                            vm.mutateProject { _ -> morph.put(mk, it.toDouble()) }
                        }
                    }
                }
            }

            if (!vm.isSimpleMode) {
                val motId = inst.optString("motion")
                val motObj = vm.proj.optJSONObject("motions")?.optJSONObject(motId)
                if (motObj != null) {
                    InspectorCard("Pro Limb Joints ($motId)", initialExpanded = false) {
                        listOf("shoulderL", "elbowL", "shoulderR", "elbowR", "hipL", "kneeL", "hipR", "kneeR", "torsoLean", "headTilt").forEach { j ->
                            val isKnee = j == "kneeL" || j == "kneeR"
                            val range = if (isKnee) 0f..2.25f else -2.5f..2.5f
                            val cur = motObj.optDouble(j, 0.0).toFloat().coerceIn(range)
                            KmSlider(j, cur, range, String.format(Locale.US, "%.2f", cur)) {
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
    val meta = vm.proj.optJSONObject("meta") ?: JSONObject().also { vm.proj.put("meta", it) }
    val subMeta = meta.optJSONObject("subtitle") ?: JSONObject().also { meta.put("subtitle", it) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InspectorCard("Shot Audio & Preset Libraries") {
            KmDropdown("Shot BGM", bgmKeys, shot.optString("bgm", "silence"), { vm.mutateProject { _ -> shot.put("bgm", it) } })
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("BGM → All", { vm.applyBgmToAll() }, modifier = Modifier.weight(1f))
                KmButton("Audio → All", { vm.applyShotAudioToAll() }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Silence", { vm.mutateProject { _ -> shot.put("bgm", "silence") } })
            }
            KmDropdown("Apply BGM Preset (25)", bgmPresets, "", { if (it.isNotBlank()) vm.applyBgmPreset(it) })
            KmDropdown("Apply Ambience (16)", ambPresets, "", { if (it.isNotBlank()) vm.applyAmbPreset(it) })
            KmDropdown("Add & Test SFX (44)", sfxPresets, "", { if (it.isNotBlank()) vm.addSfxCueToShot(it) })
        }

        if (!vm.isSimpleMode) InspectorCard("4-Channel Mixer & VU") {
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

        InspectorCard("Subtitles Style & Karaoke") {
            val fontPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) vm.importCaptionFontUri(uri)
            }
            val builtInFonts = listOf(
                "sans_bold" to "Sans Bold (Default)",
                "serif_bold" to "Serif Bold",
                "condensed" to "Condensed",
                "mono_bold" to "Monospace",
                "casual" to "Casual"
            )
            val allFontOptions = builtInFonts + vm.customFonts.map { fn ->
                "custom:$fn" to "★ ${fn.substringBeforeLast('.')}"
            }
            val curFontKey = subMeta.optString("font", "sans_bold").ifBlank { "sans_bold" }
            val curFontLabel = allFontOptions.firstOrNull { it.first == curFontKey }?.second ?: "Sans Bold (Default)"
            val isCustomActive = curFontKey.startsWith("custom:")
            val useNarratedCap = subMeta.optBoolean("useNarratedText", true)

            Surface(
                color = if (useNarratedCap) Color(0xFF12231B) else KmColors.InputBg,
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(1.dp, if (useNarratedCap) KmColors.Ok else KmColors.Border)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            "Replace Caption w/ Narrated Text",
                            color = if (useNarratedCap) Color(0xFF86EFAC) else KmColors.Text,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Uses TTS spoken line as subtitle so karaoke highlights each spoken word",
                            color = KmColors.Muted,
                            fontSize = 8.5.sp
                        )
                    }
                    Switch(
                        checked = useNarratedCap,
                        onCheckedChange = { vm.setUseNarratedCaptions(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Ok)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmDropdown("Position", listOf("bottom", "mid", "top"), subMeta.optString("pos", "bottom"), { vm.mutateProject { _ -> subMeta.put("pos", it) } }, Modifier.weight(1f))
                KmDropdown("Theme", listOf("classic", "shorts_pop", "cinema", "yellow_box", "reels_pop"), subMeta.optString("theme", "classic"), { vm.mutateProject { _ -> subMeta.put("theme", it) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown(
                    "Caption Font",
                    allFontOptions.map { it.second },
                    curFontLabel,
                    { picked ->
                        val k = allFontOptions.firstOrNull { it.second == picked }?.first ?: "sans_bold"
                        vm.selectCaptionFont(k, autoDisableFakeBold = k.startsWith("custom:"))
                    },
                    Modifier.weight(1f)
                )
                KmButton("+ Font", {
                    fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"))
                }, teal = true)
                if (isCustomActive) {
                    KmButton("Del", { vm.deleteCaptionFont(curFontKey.removePrefix("custom:")) }, danger = true)
                }
            }
            // Live font preview strip (renders Hindi + English in exact caption Typeface!)
            val previewTf = remember(curFontKey, vm.customFonts, vm.revision) {
                vm.renderer.resolveCaptionTypeface(curFontKey)
            }
            val previewColor = subMeta.optString("activeColor").takeIf { it.isNotBlank() }?.let {
                try { Color(android.graphics.Color.parseColor(it)) } catch (_: Exception) { Color(0xFFFDE047) }
            } ?: Color(0xFFFDE047)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(KmColors.InputBg)
                    .border(1.dp, KmColors.Border, RoundedCornerShape(7.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Caption Preview",
                        color = KmColors.Text,
                        fontSize = 13.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily(previewTf),
                        fontWeight = if (subMeta.optBoolean("bold", !isCustomActive)) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        "नमस्ते 123",
                        color = previewColor,
                        fontSize = 13.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily(previewTf),
                        fontWeight = if (subMeta.optBoolean("bold", !isCustomActive)) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            Text("Supports .ttf / .otf / .ttc · Bundled in .kmproj backups & MP4/GIF exports", color = KmColors.Muted, fontSize = 8.5.sp)

            KmSlider("Sub Size", subMeta.optDouble("size", 1.0).toFloat(), 0.7f..1.5f, String.format(Locale.US, "%.2fx", subMeta.optDouble("size", 1.0))) {
                vm.mutateProject { _ -> subMeta.put("size", it.toDouble()) }
            }
            KmSlider("Outline Width", subMeta.optDouble("stroke", 1.0).toFloat(), 0f..2.2f, String.format(Locale.US, "%.1fx", subMeta.optDouble("stroke", 1.0))) {
                vm.mutateProject { _ -> subMeta.put("stroke", it.toDouble()) }
            }
            FaceColorSwatchRow(
                "Word",
                subMeta.optString("activeColor", "#FDE047").ifBlank { "#FDE047" },
                listOf("#FDE047", "#38BDF8", "#4ADE80", "#F472B6", "#FB923C", "#FFFFFF")
            ) { hex -> vm.mutateProject { _ -> subMeta.put("activeColor", hex) } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Fake Bold (keep OFF for bold fonts)", color = KmColors.Text, fontSize = 10.sp)
                Switch(checked = subMeta.optBoolean("bold", !isCustomActive), onCheckedChange = { vm.mutateProject { _ -> subMeta.put("bold", it) } }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Accent2))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Karaoke Word Glow", color = KmColors.Text, fontSize = 10.5.sp)
                Switch(checked = subMeta.optBoolean("karaoke", true), onCheckedChange = { vm.mutateProject { _ -> subMeta.put("karaoke", it) } }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Accent))
            }
        }

        InspectorCard("TTS Engine & Voice Studio", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Cast Voices", { vm.activeModal = StudioModal.VOICE_CAST }, teal = true, icon = Icons.Rounded.RecordVoiceOver)
                KmButton("Refresh", { vm.refreshTtsOptions() })
            }
        }) {
            Text(vm.ttsStatusText, color = if (vm.ttsReady) KmColors.Ok else KmColors.Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)

            // 1. Installed TTS Engine switcher
            val engineLabels = vm.ttsEngines.map { it.label }.ifEmpty { listOf("System Default Engine") }
            val curEngineLabel = vm.ttsEngines.firstOrNull { it.packageName == vm.selectedTtsEngine }?.label ?: engineLabels.first()
            KmDropdown("TTS Engine", engineLabels, curEngineLabel, { picked ->
                val match = vm.ttsEngines.firstOrNull { it.label == picked }
                if (match != null) vm.selectTtsEngine(match.packageName)
            })

            // 2. Language filter + Favorites filter
            val localeLabels = vm.ttsLocales.map { it.second }.ifEmpty { listOf("All Languages") }
            val curLocaleLabel = vm.ttsLocales.firstOrNull { it.first == vm.selectedTtsLocale }?.second ?: "All Languages"
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Language Filter", localeLabels, curLocaleLabel, { picked ->
                    val match = vm.ttsLocales.firstOrNull { it.second == picked }
                    vm.selectTtsLocale(match?.first ?: "")
                }, Modifier.weight(1f))
                KmButton(
                    "Fav",
                    { vm.ttsFavoritesOnly = !vm.ttsFavoritesOnly },
                    active = vm.ttsFavoritesOnly,
                    icon = if (vm.ttsFavoritesOnly) Icons.Rounded.Star else Icons.Rounded.StarBorder
                )
            }

            // 3. Voice search filter
            KmTextField("Search Voices (e.g. hi, en-IN, HD, offline)", vm.ttsSearchQuery, { vm.ttsSearchQuery = it })

            // 4. Full Voice Picker (filtered by language + search + favorites)
            val q = vm.ttsSearchQuery.trim().lowercase()
            val filteredVoices = vm.ttsVoices.filter { v ->
                val locOk = vm.selectedTtsLocale.isBlank() || v.localeTag.equals(vm.selectedTtsLocale, ignoreCase = true)
                val favOk = !vm.ttsFavoritesOnly || v.name in vm.favoriteVoices
                val qOk = q.isEmpty() || v.displayLabel.lowercase().contains(q) || v.name.lowercase().contains(q) || v.localeTag.lowercase().contains(q)
                locOk && favOk && qOk
            }
            val voiceLabels = listOf("Engine Default") + filteredVoices.map { v ->
                if (v.name in vm.favoriteVoices) "★ ${v.displayLabel}" else v.displayLabel
            }
            val curVoiceObj = filteredVoices.firstOrNull { it.name == vm.selectedTtsVoice }
            val curVoiceLabel = curVoiceObj?.let { v ->
                if (v.name in vm.favoriteVoices) "★ ${v.displayLabel}" else v.displayLabel
            } ?: "Engine Default"
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                KmDropdown("Voice (${filteredVoices.size} available)", voiceLabels, curVoiceLabel, { picked ->
                    val clean = picked.removePrefix("★ ")
                    val match = filteredVoices.firstOrNull { it.displayLabel == clean }
                    vm.selectTtsVoice(match?.name ?: "")
                }, Modifier.weight(1f))
                val isFav = vm.selectedTtsVoice.isNotBlank() && vm.selectedTtsVoice in vm.favoriteVoices
                KmButton("", {
                    if (vm.selectedTtsVoice.isNotBlank()) vm.toggleFavoriteVoice(vm.selectedTtsVoice)
                    else vm.showToast("Pick a specific voice first to star it")
                }, active = isFav, icon = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder)
            }

            // 5. Pitch & Speech Rate tuning
            KmSlider("Pitch", vm.ttsPitch, 0.6f..1.8f, String.format(Locale.US, "%.2fx", vm.ttsPitch)) {
                vm.updateTtsTuning(it, vm.ttsRate)
            }
            KmSlider("Speed", vm.ttsRate, 0.5f..1.8f, String.format(Locale.US, "%.2fx", vm.ttsRate)) {
                vm.updateTtsTuning(vm.ttsPitch, it)
            }

            // 6. Quick actions: Test Voice, Stop, Android TTS Settings
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("Test Voice", { vm.testTtsVoice(shot.optString("tts_text").ifBlank { shot.optString("caption") }) }, teal = true, modifier = Modifier.weight(1f), icon = Icons.Rounded.VolumeUp)
                KmButton("Stop", { vm.audio.stopTts() })
                KmButton("System", { vm.openTtsSettings() }, icon = Icons.Rounded.Settings)
            }
            // 7. 1-Click Generate & Fit All TTS WAVs onto timeline + Downloads/KathaMotion/
            KmButton(
                if (vm.isFittingTts) vm.ttsGenProgress.ifBlank { "Generating TTS WAV…" } else "Generate & Fit All TTS (WAV)",
                { vm.fitAllShotDurationsToTts() },
                primary = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton(if (vm.isFittingTts) "Working…" else "Fit This Shot", { vm.fitShotDurationToTts(vm.activeShotIdx) }, teal = true, modifier = Modifier.weight(1f))
                if (vm.ttsWavCount > 0) {
                    KmButton("Clear WAVs (${vm.ttsWavCount})", { vm.clearGeneratedTtsWavs() }, danger = true)
                }
            }
            if (vm.ttsWavCount > 0 || vm.lastMasterTtsWavPath != null) {
                Surface(color = KmColors.InputBg, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, KmColors.Ok)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(13.dp))
                            Text("${vm.ttsWavCount} shot WAV(s) attached to timeline (used in preview & MP4 export)", color = Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        vm.lastMasterTtsWavPath?.let { mp ->
                            Text("Master WAV: $mp", color = KmColors.Muted, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        InspectorCard("Shot Dialogue, Mic & Voiceover") {
            KmTextField("Speaker", shot.optString("speaker", "Narrator"), { vm.mutateProject { _ -> shot.put("speaker", it) } })
            KmTextField("TTS Spoken Line", shot.optString("tts_text"), { vm.mutateProject { _ -> shot.put("tts_text", it); shot.remove("word_timings"); shot.remove("word_timings_text") } }, singleLine = false, minLines = 2)
            KmTextField("Subtitle Caption", shot.optString("caption"), { vm.mutateProject { _ -> shot.put("caption", it) } }, singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton(if (vm.isRecordingMic) "Stop Mic ■" else "Record Mic ●", onRequestMic, danger = vm.isRecordingMic, modifier = Modifier.weight(1f))
                KmButton("Test TTS", { vm.testTtsVoice(shot.optString("tts_text").ifBlank { shot.optString("caption") }) }, teal = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton(vm.voFileName ?: "Upload MP3/WAV", onPickVoiceover, modifier = Modifier.weight(1f))
                if (vm.voFileName != null) KmButton("Clear", { vm.clearVoiceover() }, danger = true)
            }
        }

        InspectorCard("Full TTS Script", trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton(".TXT", { vm.exportTtsScriptTxt() })
                KmButton("Copy", { vm.copyToClipboard(vm.fullTtsScript(), "Full TTS Script copied!") }, teal = true)
            }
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
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton("Horror AI Editor", {
                    vm.copyToClipboard(stepPrompts?.optString("p_horror").orEmpty(), "Copied Horror Editor Prompt!")
                }, danger = true)
                KmButton("Blueprint V6", {
                    vm.copyToClipboard(stepPrompts?.optString("p_blueprint").orEmpty(), "Copied V6 Blueprint Prompt!")
                }, teal = true)
            }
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
                    vm.applyJsonText(autoFix = true, appendMode = false) { ok ->
                        if (ok) {
                            vm.wizDone = vm.wizDone + vm.wizStep
                            val order = steps.map { it.first }
                            val idx = order.indexOf(vm.wizStep)
                            if (idx in 0 until order.lastIndex) {
                                vm.wizStep = order[idx + 1]
                                vm.selectJsonScope(stepScope[vm.wizStep] ?: "master")
                            }
                        }
                    }
                }, primary = true, modifier = Modifier.weight(1f))
            }
        }

        InspectorCard("Story JSON Editor", trailing = {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (vm.jsonIsError) Color(0x28EF4444) else if (vm.isApplyingJson) Color(0x28F59E0B) else Color(0x2822C55E),
                border = BorderStroke(1.dp, if (vm.jsonIsError) KmColors.Danger else if (vm.isApplyingJson) KmColors.Accent else KmColors.Ok)
            ) {
                Text(
                    if (vm.isApplyingJson) "Applying…" else vm.jsonStatus,
                    color = if (vm.jsonIsError) Color(0xFFFCA5A5) else if (vm.isApplyingJson) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("master", "scene", "rig", "audio", "shots").forEach { sc ->
                    KmButton(sc.replaceFirstChar { it.uppercase() }, { vm.selectJsonScope(sc) }, teal = vm.jsonScope == sc, modifier = Modifier.weight(1f))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KmButton(if (vm.isApplyingJson) "Applying…" else "Apply", { if (!vm.isApplyingJson) vm.applyJsonText(false, false) }, primary = true)
                KmButton("Paste", { vm.pasteJsonFromClipboard(autoApply = false) }, teal = true)
                KmButton("+ Merge", { if (!vm.isApplyingJson) vm.applyJsonText(true, true) }, teal = true)
                KmButton("Copy", { vm.copyJsonToClipboard() })
                KmButton("Load", onPickJsonFile)
                KmButton("Save", { vm.exportJsonFile() })
                KmButton("Demo", { vm.resetDemo() })
            }
            if (vm.isLargeJsonLoaded) {
                Surface(
                    color = Color(0xFF12231B),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, KmColors.Ok)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Large JSON Buffered Safely",
                                color = Color(0xFF86EFAC),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                KmButton("Paste New", { vm.pasteJsonFromClipboard(autoApply = false) }, teal = true)
                                KmButton("Clear", { vm.clearJsonInput() }, danger = true)
                            }
                        }
                        Text(vm.largeJsonSummary, color = KmColors.Text, fontSize = 9.5.sp)
                        Surface(
                            color = KmColors.InputBg,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, KmColors.Border)
                        ) {
                            Text(
                                vm.getJsonHeadPreview(),
                                color = KmColors.Muted,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 10,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().padding(7.dp)
                            )
                        }
                        Text(
                            "Full JSON stays in background memory so Android doesn't freeze or crash — tap Apply, Auto-Fix & Apply, + Merge, or Save.",
                            color = KmColors.Muted,
                            fontSize = 8.5.sp
                        )
                    }
                }
            } else {
                KmTextField(
                    "",
                    vm.jsonText,
                    { vm.setJsonInput(it, showNotice = true) },
                    singleLine = false,
                    mono = true,
                    minLines = 8,
                    maxLines = 14
                )
            }
            Surface(color = KmColors.InputBg, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, KmColors.Border)) {
                Text(vm.diagText, color = KmColors.Muted, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.fillMaxWidth().padding(7.dp))
            }
        }
    }
}

@Composable
fun ExportInspectorTab(vm: StudioViewModel, onPickWatermark: () -> Unit) {
    val _rev = vm.revision
    val meta = vm.proj.optJSONObject("meta") ?: JSONObject().also { vm.proj.put("meta", it) }
    val wm = meta.optJSONObject("watermark")

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val durSec = vm.totalDuration().coerceAtLeast(1f)
        val estMb = ((vm.exportBitrateMbps.toFloat() * durSec) / 8f * 1.1f).coerceAtLeast(0.4f)
        val estSec = (durSec * (if (vm.exportRes >= 1080) 1.8f else 0.9f) * (vm.exportFps / 24f)).toInt().coerceAtLeast(3)
        InspectorCard("1-Click Quality Presets") {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("YouTube 16:9 HD", {
                    vm.mutateProject(true) { p ->
                        val m = p.optJSONObject("meta") ?: JSONObject().also { p.put("meta", it) }
                        m.put("aspect", "16:9")
                    }
                    vm.setExportPreset(1080, 30, 12, "YouTube 1080p HD")
                }, active = vm.exportRes == 1080 && vm.exportFps == 30 && vm.proj.optJSONObject("meta")?.optString("aspect") != "9:16", modifier = Modifier.weight(1f))
                KmButton("Reels / Shorts 9:16", { vm.applyShorts916Preset() }, active = vm.proj.optJSONObject("meta")?.optString("aspect") == "9:16" && vm.exportRes == 1080, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("Fast Draft 720p", { vm.setExportPreset(720, 24, 5, "Fast Draft 720p") }, active = vm.exportRes == 720 && vm.exportFps == 24, modifier = Modifier.weight(1f))
                if (!vm.isSimpleMode) {
                    KmButton("Silky 60fps", { vm.setExportPreset(1080, 60, 18, "Silky 60fps Cinema") }, active = vm.exportFps == 60, modifier = Modifier.weight(1f))
                }
            }
            Surface(color = KmColors.InputBg, shape = RoundedCornerShape(7.dp), border = BorderStroke(1.dp, KmColors.Border)) {
                Text(
                    String.format(Locale.US, "Video: %.1fs  •  Est. Size: ~%.1f MB  •  Est. Render: ~%ds  (%dp @ %dfps)", durSec, estMb, estSec, vm.exportRes, vm.exportFps),
                    color = Color(0xFFFDE68A),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        InspectorCard("Native H.264 + AAC MP4 Encoder", trailing = {
            Surface(shape = RoundedCornerShape(99.dp), color = Color(0x2822C55E), border = BorderStroke(1.dp, KmColors.Ok)) {
                Text("A/V MediaCodec", color = Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
            }
        }) {
            KmTextField("File Name", vm.exportFileName, { vm.exportFileName = it })
            if (!vm.isSimpleMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KmDropdown("Resolution", listOf("480p", "720p", "1080p"), "${vm.exportRes}p", { vm.exportRes = it.removeSuffix("p").toIntOrNull() ?: 720 }, Modifier.weight(1f))
                    KmDropdown("FPS", listOf("24", "30", "60"), "${vm.exportFps}", { vm.exportFps = it.toIntOrNull() ?: 30 }, Modifier.weight(1f))
                    KmDropdown("Bitrate", listOf("5 Mbps", "8 Mbps", "12 Mbps", "18 Mbps"), "${vm.exportBitrateMbps} Mbps", { vm.exportBitrateMbps = it.substringBefore(" ").toIntOrNull() ?: 8 }, Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Bake Audio (BGM + SFX + TTS / Mic)", color = KmColors.Text, fontSize = 10.5.sp)
                Switch(checked = vm.exportIncludeAudio, onCheckedChange = { vm.exportIncludeAudio = it }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Ok))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Burn-In Subtitles / Karaoke", color = KmColors.Text, fontSize = 10.5.sp)
                Switch(checked = vm.exportBurnCaptions, onCheckedChange = { vm.exportBurnCaptions = it }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.ClipGold))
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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { vm.startNativeMp4Export() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = KmColors.Accent, contentColor = KmColors.OnAccent),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Render Native MP4", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    if (vm.lastExportedShareFile != null) {
                        KmButton("Share", { vm.shareLastExport() }, teal = true, icon = Icons.Rounded.Share)
                    }
                }
                KmButton("Render 16:9 + 9:16 (Reels + YouTube)", { vm.exportDualAspectMp4() }, teal = true, modifier = Modifier.fillMaxWidth())
            }
            Text(vm.exportStatus, color = KmColors.Muted, fontSize = 10.5.sp)
            Text("Saves directly to Downloads/KathaMotion/ with exact monotonic frame timestamps, auto-ducked AAC audio & real TTS lip-sync.", color = KmColors.Muted, fontSize = 9.5.sp)
        }

        InspectorCard("Channel Logo / Watermark") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton("Upload Logo PNG", onPickWatermark, teal = true, modifier = Modifier.weight(1f))
                if (wm != null) KmButton("Clear", { vm.clearWatermark() }, danger = true)
            }
            if (wm != null) {
                KmDropdown("Corner", listOf("top_right", "top_left", "bottom_right", "bottom_left"), wm.optString("pos", "top_right"), { vm.mutateProject { _ -> wm.put("pos", it) } })
                KmSlider("Opacity", wm.optDouble("alpha", 0.78).toFloat(), 0.1f..1f, "${(wm.optDouble("alpha", 0.78) * 100).toInt()}%") {
                    vm.mutateProject { _ -> wm.put("alpha", it.toDouble()) }
                }
                val wmSize = wm.optDouble("size", 1.0).toFloat()
                KmSlider("Logo Size", wmSize, 0.4f..2.2f, String.format(Locale.US, "%.2fx", wmSize)) {
                    vm.setWatermarkSize(it)
                }
                val wmMargin = wm.optDouble("margin", 0.03).toFloat()
                KmSlider("Edge Margin", wmMargin, 0.01f..0.12f, "${(wmMargin * 100).toInt()}%") {
                    vm.setWatermarkMargin(it)
                }
            }
        }

        if (!vm.isSimpleMode) InspectorCard("Pro Formats, Green Screen & .kmproj") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Chroma Green Screen (#00B140)", color = KmColors.Text, fontSize = 10.5.sp)
                Switch(checked = vm.greenScreenExport, onCheckedChange = { vm.greenScreenExport = it }, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF00B140)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("This Shot MP4", { vm.exportSingleShotNow() }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Animated GIF", { vm.exportGifNow() }, active = true, modifier = Modifier.weight(1f))
                KmButton("PNG Seq ZIP", { vm.exportPngSeqNow() }, modifier = Modifier.weight(1f))
            }
            Text("Use Green Screen + GIF / PNG Seq to composite characters into CapCut, Alight Motion, or Premiere.", color = KmColors.Muted, fontSize = 9.sp)
        }

        InspectorCard("Captions, Thumbnails & Tools") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton("Download .SRT", { vm.exportSrt() }, teal = true, modifier = Modifier.weight(1f))
                KmButton("Storyboard PNG", { vm.exportStoryboardPng() }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton("Thumbnail 1280×720", { vm.exportThumbnailPng() }, modifier = Modifier.weight(1f))
                KmButton("FFmpeg Audio Cmd", { vm.copyFfmpegCmd() }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KmButton("Save .JSON", { vm.exportJsonFile() }, modifier = Modifier.weight(1f))
                KmButton("Backup .kmproj ZIP", { vm.exportKmprojBundle() }, teal = true, modifier = Modifier.weight(1f))
            }
        }
    }
}
