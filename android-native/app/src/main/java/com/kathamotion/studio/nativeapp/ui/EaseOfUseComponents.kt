package com.kathamotion.studio.nativeapp.ui

import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kathamotion.studio.nativeapp.data.ProjectEngine
import com.kathamotion.studio.nativeapp.render.StudioRenderer
import com.kathamotion.studio.nativeapp.theme.KmColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val ACRONYMS = mapOf(
    "ots" to "OTS",
    "pov" to "POV",
    "bg" to "BG",
    "fg" to "FG",
    "fx" to "FX",
    "tts" to "TTS",
    "sfx" to "SFX",
    "bgm" to "BGM",
    "hd" to "HD",
    "fps" to "FPS",
    "ecu" to "ECU",
    "bpo" to "BPO",
    "vr" to "VR",
    "ai" to "AI",
    "id" to "ID",
    "cctv" to "CCTV"
)

/**
 * Turns raw snake_case enum IDs (e.g. "midnight_thriller", "dhoti_kurta", "ots")
 * into crisp human-readable labels while preserving already formatted labels.
 */
fun humanizeId(raw: String): String {
    if (raw.isBlank()) return "(None)"
    if (raw.contains(" ") || raw.startsWith("★") || raw.contains("(") || raw.contains(":") || raw.contains("•") || raw.contains("—")) {
        return raw
    }
    if (raw == "three_quarter") return "3/4 View"
    if (raw == "on_2s") return "On 2s (Anime)"
    if (raw == "on_3s") return "On 3s (Comic)"
    if (raw.startsWith("realistic_")) return "Realistic (${raw.removePrefix("realistic_")})"
    if (raw.startsWith("anime_")) return "Anime (${raw.removePrefix("anime_")})"
    if (raw.startsWith("graphic_")) return "Graphic (${raw.removePrefix("graphic_")})"
    if (raw.startsWith("stylized_")) return "Stylized (${raw.removePrefix("stylized_")})"
    if (raw.startsWith("chibi_")) return "Chibi (${raw.removePrefix("chibi_")})"
    return raw.split('_').filter { it.isNotEmpty() }.joinToString(" ") { part ->
        val lo = part.lowercase(Locale.US)
        ACRONYMS[lo] ?: part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    }
}

private fun lookSwatchColors(lookId: String): Pair<Color, Color> = when (lookId) {
    "motion_comic_cinema" -> Color(0xFF0F2942) to Color(0xFFF59E0B)
    "warm_golden_drama" -> Color(0xFF451A03) to Color(0xFFFBBF24)
    "intimate_indoor_story" -> Color(0xFF3B1D14) to Color(0xFFFB923C)
    "midnight_rain_thriller" -> Color(0xFF060B18) to Color(0xFF38BDF8)
    "neo_noir_detective" -> Color(0xFF09090B) to Color(0xFF94A3B8)
    "scifi_neon_cinema" -> Color(0xFF1E1B4B) to Color(0xFF22D3EE)
    "sunny_slice_of_life" -> Color(0xFF0369A1) to Color(0xFFFDE047)
    else -> Color(0xFF1E293B) to Color(0xFFF59E0B)
}

/**
 * Context-sensitive action bar docked cleanly outside the video monitor frame.
 * Adapts to whether the user tapped an actor, a prop, or the empty background.
 */
@Composable
fun CanvasFloatingQuickBar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val _rev = vm.revision
    if (vm.poseMode || vm.fxDrawMode) return
    val inst = vm.curInst()
    val shot = vm.curShot() ?: return
    val propsArr = shot.optJSONArray("props")
    val hasValidProp = vm.selectedPropIdx >= 0 && propsArr != null && vm.selectedPropIdx < propsArr.length()

    val mode = when {
        hasValidProp -> "prop"
        vm.canvasSelectionMode == "bg" -> "bg"
        inst != null -> "actor"
        else -> "bg"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = KmColors.PanelDark,
        border = BorderStroke(0.5.dp, if (mode == "prop") KmColors.Accent2.copy(alpha = 0.65f) else KmColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (mode) {
                "prop" -> {
                    val pObj = propsArr?.optJSONObject(vm.selectedPropIdx)
                    val pLabel = humanizeId(pObj?.optString("kind").orEmpty())
                    val zLayer = pObj?.optString("z_layer", "behind").orEmpty().ifBlank { "behind" }
                    Text("Prop · $pLabel", color = KmColors.Accent2, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 3.dp))
                    KmButton(humanizeId(zLayer), { vm.shiftSelectedPropLayer() }, teal = true, icon = Icons.Rounded.Layers)
                    KmButton("Flip", { vm.flipSelectedProp() }, icon = Icons.Rounded.Flip)
                    KmButton("", { vm.scaleSelectedProp(-0.12f) }, icon = Icons.Rounded.Remove)
                    KmButton("", { vm.scaleSelectedProp(0.12f) }, icon = Icons.Rounded.Add)
                    KmButton("Done", { vm.selectedPropIdx = -1; vm.canvasSelectionMode = "bg" })
                    KmButton("Del", { vm.deleteSelectedProp() }, danger = true, icon = Icons.Rounded.Delete)
                }
                "bg" -> {
                    Text("Scene", color = Color(0xFFFDE68A), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 3.dp))
                    KmButton("Rooms", { vm.activeVisualPicker = "room" }, teal = true, icon = Icons.Rounded.Landscape)
                    KmButton("Looks", { vm.activeVisualPicker = "look" }, icon = Icons.Rounded.Palette)
                    KmButton("Horror", { vm.autoHorrorEdit() }, danger = true, icon = Icons.Rounded.Bolt)
                    KmButton("FX & Tools", { vm.activeTab = InspectorTab.SCENE }, icon = Icons.Rounded.Tune)
                }
                else -> {
                    if (inst != null) {
                        Text(inst.optString("actor"), color = Color(0xFFFDE68A), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 3.dp))
                        KmButton("Hair", { vm.activeVisualPicker = "hair" }, teal = true, icon = Icons.Rounded.Face)
                        KmButton("Outfit", { vm.activeVisualPicker = "outfit" }, icon = Icons.Rounded.Checkroom)
                        KmButton("Expr", { vm.activeVisualPicker = "expression" }, icon = Icons.Rounded.Mood)
                        KmButton(
                            if (inst.optBoolean("talking", false)) "Talk On" else "Talk",
                            { vm.mutateProject { _ -> inst.put("talking", !inst.optBoolean("talking", false)) } },
                            active = inst.optBoolean("talking", false),
                            icon = Icons.Rounded.RecordVoiceOver
                        )
                        KmButton("Flip", { vm.mutateProject { _ -> inst.put("facing", if (inst.optInt("facing", 1) >= 0) -1 else 1) } }, icon = Icons.Rounded.Flip)
                        KmButton("Del", { vm.deleteActiveActor() }, danger = true, icon = Icons.Rounded.Delete)
                    }
                }
            }
        }
    }
}

/**
 * Searchable 3-column visual preview picker for Hair Styles (24), Outfits (24),
 * Expressions (18), Cinema Looks (7), and Room Templates (37).
 */
@Composable
fun VisualPickerModal(vm: StudioViewModel) {
    val kind = vm.activeVisualPicker ?: return
    val _rev = vm.revision
    var query by remember(kind) { mutableStateOf("") }
    val inst = vm.curInst()
    val actorKey = inst?.optString("actor").orEmpty()
    val rig = vm.proj.optJSONObject("actors")?.optJSONObject(actorKey)

    val title = when (kind) {
        "hair" -> "Pick Hair Style (${ALL_HAIR_STYLES.size})"
        "outfit" -> "Pick Outfit (${ALL_OUTFITS.size})"
        "expression" -> "Pick Expression"
        "look" -> "Pick Cinema Look"
        "room" -> "Pick Room Template"
        else -> "Visual Picker"
    }

    val items: List<String> = remember(kind, vm.librariesData, vm.proj) {
        when (kind) {
            "hair" -> ALL_HAIR_STYLES
            "outfit" -> ALL_OUTFITS
            "expression" -> {
                val pKeys = vm.proj.optJSONObject("expressions")?.keys()?.asSequence()?.toList().orEmpty()
                val lKeys = vm.librariesData.optJSONObject("EXPRESSION_PRESET_LIBRARY")?.keys()?.asSequence()?.toList().orEmpty()
                (pKeys + lKeys).distinct().sorted()
            }
            "look" -> vm.librariesData.optJSONObject("CINEMA_LOOK_PRESETS")?.keys()?.asSequence()?.toList().orEmpty()
            "room" -> vm.librariesData.optJSONObject("ROOM_TEMPLATES")?.keys()?.asSequence()?.toList().orEmpty().sorted()
            else -> emptyList()
        }
    }

    val filtered = remember(items, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) items else items.filter { it.lowercase(Locale.US).contains(q) || humanizeId(it).lowercase(Locale.US).contains(q) }
    }

    val selectedId = when (kind) {
        "hair" -> rig?.optString("hairStyle").orEmpty()
        "outfit" -> rig?.optString("outfit").orEmpty()
        "expression" -> inst?.optString("expression").orEmpty()
        else -> ""
    }

    // Dedicated offscreen renderer so thumbnail generation never touches vm.renderer caches
    val thumbRenderer = remember(kind) { StudioRenderer().apply { customFontsDir = vm.customFontsDir } }
    val thumbCache = remember(kind, actorKey) { mutableStateMapOf<String, Bitmap>() }
    val rigSnapshotStr = remember(kind, actorKey, vm.revision) { rig?.toString().orEmpty() }

    LaunchedEffect(kind, filtered, rigSnapshotStr) {
        if (kind == "look" || filtered.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            for (itemId in filtered) {
                if (thumbCache.containsKey(itemId)) continue
                try {
                    val bmp = when (kind) {
                        "room" -> {
                            val tpl = vm.librariesData.optJSONObject("ROOM_TEMPLATES")?.optJSONObject(itemId) ?: continue
                            val dummy = JSONObject().apply {
                                put("meta", JSONObject().put("aspect", "16:9").put("render_style", "motion_comic_cinema"))
                                put("palettes", JSONObject().put("p", JSONObject().put("sky", JSONArray(listOf("#0f172a", "#1e293b", "#334155")))))
                                put("scenes", JSONObject().put(itemId, ProjectEngine.cloneJson(tpl)))
                                put("actors", JSONObject())
                                put("expressions", JSONObject())
                                put("motions", JSONObject())
                                put("sounds", JSONObject())
                                put("shots", JSONArray().put(JSONObject().apply {
                                    put("id", "pv"); put("scene", itemId); put("palette", "p"); put("duration", 2.0)
                                    put("camera", JSONObject().put("shot_type", "wide").put("zoom0", 1.0).put("zoom1", 1.0))
                                    put("cast", JSONArray())
                                }))
                            }
                            thumbRenderer.invalidateBgCache()
                            val b = Bitmap.createBitmap(176, 100, Bitmap.Config.ARGB_8888)
                            thumbRenderer.renderFrame(
                                canvas = Canvas(b), w = 176, h = 100, proj = dummy, playTime = 0f,
                                isPlaying = false, activeShotIdx = 0, selectedInstIdx = -1,
                                showGizmos = false, showCamBox = false, showGuides = false,
                                showCaptions = false, fastPreview = true, suppressOverlays = true
                            )
                            b
                        }
                        "hair", "outfit", "expression" -> {
                            if (rig == null) continue
                            val rClone = JSONObject(rig.toString())
                            val exObj = if (kind == "expression") {
                                vm.proj.optJSONObject("expressions")?.optJSONObject(itemId)
                                    ?: vm.librariesData.optJSONObject("EXPRESSION_PRESET_LIBRARY")?.optJSONObject(itemId)
                                    ?: JSONObject()
                            } else JSONObject()
                            when (kind) {
                                "hair" -> { rClone.remove("customHair"); rClone.remove("customBackHair"); rClone.put("hairStyle", itemId) }
                                "outfit" -> { rClone.remove("customOutfit"); rClone.remove("outfitStyle"); rClone.put("outfit", itemId) }
                            }
                            val dummy = JSONObject().apply {
                                put("meta", JSONObject().put("aspect", "16:9").put("render_style", "motion_comic_cinema"))
                                put("palettes", JSONObject().put("p", JSONObject().put("sky", JSONArray(listOf("#1e293b", "#0f172a", "#0b1120")))))
                                put("scenes", JSONObject().put("s", JSONObject().put("floorY", 880).put("bg", JSONArray()).put("fg", JSONArray())))
                                put("actors", JSONObject().put("a", rClone))
                                put("expressions", JSONObject().put("e", ProjectEngine.cloneJson(exObj)))
                                put("motions", JSONObject().put("m", JSONObject().put("pose_type", "idle")))
                                put("sounds", JSONObject())
                                put("shots", JSONArray().put(JSONObject().apply {
                                    put("id", "pv"); put("scene", "s"); put("palette", "p"); put("duration", 2.0)
                                    put("camera", JSONObject().put("shot_type", if (kind == "outfit") "medium" else "close_up").put("focus", "a").put("zoom0", if (kind == "outfit") 1.0 else 1.15).put("zoom1", if (kind == "outfit") 1.0 else 1.15))
                                    put("cast", JSONArray().put(JSONObject().put("actor", "a").put("x", 0.5).put("x1", 0.5).put("y", 0.88).put("view", "front").put("facing", 1).put("motion", "m").put("expression", "e").put("talking", false)))
                                }))
                            }
                            thumbRenderer.invalidateBgCache()
                            val b = Bitmap.createBitmap(136, 136, Bitmap.Config.ARGB_8888)
                            thumbRenderer.renderFrame(
                                canvas = Canvas(b), w = 136, h = 136, proj = dummy, playTime = 0f,
                                isPlaying = false, activeShotIdx = 0, selectedInstIdx = -1,
                                showGizmos = false, showCamBox = false, showGuides = false,
                                showCaptions = false, fastPreview = true, suppressOverlays = true
                            )
                            b
                        }
                        else -> continue
                    }
                    withContext(Dispatchers.Main) { thumbCache[itemId] = bmp }
                } catch (_: Exception) { }
            }
        }
    }

    val cfg = LocalConfiguration.current
    val isLand = cfg.screenWidthDp > cfg.screenHeightDp
    val maxH = (cfg.screenHeightDp * 0.90f).dp.coerceIn(260.dp, 620.dp)
    Dialog(
        onDismissRequest = { vm.activeVisualPicker = null },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 720.dp)
                .heightIn(max = maxH)
                .clip(RoundedCornerShape(12.dp))
                .background(KmColors.Panel)
                .border(1.dp, KmColors.Border, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = KmColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                KmButton("Close", { vm.activeVisualPicker = null })
            }
            if (items.size > 7) {
                KmTextField("Search…", query, { query = it })
            }
            val gridCols = when {
                kind == "room" || kind == "look" -> if (isLand) 3 else 2
                isLand -> 5
                else -> 3
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridCols),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it }) { itemId ->
                    val isSel = itemId == selectedId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) KmColors.AmberBg else KmColors.InputBg)
                            .border(if (isSel) 1.5.dp else 1.dp, if (isSel) KmColors.ClipGold else KmColors.Border, RoundedCornerShape(8.dp))
                            .clickable {
                                when (kind) {
                                    "hair" -> if (actorKey.isNotBlank()) vm.setActorHairStyle(actorKey, itemId)
                                    "outfit" -> if (actorKey.isNotBlank()) vm.setActorOutfit(actorKey, itemId)
                                    "expression" -> {
                                        if (inst != null) {
                                            if (vm.proj.optJSONObject("expressions")?.has(itemId) == true) {
                                                vm.mutateProject { _ -> inst.put("expression", itemId) }
                                            } else {
                                                vm.applyExpressionPreset(itemId)
                                            }
                                        }
                                    }
                                    "look" -> vm.applyCinemaLook(itemId, "all")
                                    "room" -> vm.loadRoomTemplate(itemId)
                                }
                                vm.activeVisualPicker = null
                            }
                            .padding(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (kind == "look") {
                            val (c0, c1) = lookSwatchColors(itemId)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Brush.linearGradient(listOf(c0, c1))),
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Text("Applies to All Shots", color = Color(0xDDFFFFFF), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(5.dp))
                            }
                        } else {
                            val bmp = thumbCache[itemId]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(if (kind == "room") 16f / 9f else 1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF0E0F13)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(bmp.asImageBitmap(), contentDescription = itemId, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Text("…", color = KmColors.Muted, fontSize = 11.sp)
                                }
                            }
                        }
                        Text(
                            humanizeId(itemId),
                            color = if (isSel) Color(0xFFFDE68A) else KmColors.Text,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3-step "+ New Video" Wizard:
 * 1) Genre & Aspect -> 2) Script / JSON / Starter Template -> 3) Auto-Edit & Launch.
 */
@Composable
fun NewVideoWizardModal(vm: StudioViewModel) {
    var step by remember { mutableIntStateOf(1) }
    var title by remember { mutableStateOf("My New Story") }
    var genre by remember { mutableStateOf("horror") }
    var aspect by remember { mutableStateOf("16:9") }
    var inputMode by remember { mutableStateOf("script") } // script | json | template
    var rawScript by remember { mutableStateOf("") }
    var rawJson by remember { mutableStateOf("") }
    var templateKey by remember { mutableStateOf("haunted_haveli") }
    var autoEdit by remember { mutableStateOf(true) }
    var fitTts by remember { mutableStateOf(true) }
    var karaoke by remember { mutableStateOf(true) }

    val cfg = LocalConfiguration.current
    val maxH = (cfg.screenHeightDp * 0.90f).dp.coerceIn(260.dp, 620.dp)
    Dialog(
        onDismissRequest = { vm.activeModal = StudioModal.NONE },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 680.dp)
                .heightIn(max = maxH)
                .clip(RoundedCornerShape(12.dp))
                .background(KmColors.Panel)
                .border(1.dp, KmColors.Border, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("+ New Video Wizard · Step $step/3", color = KmColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                KmButton("Close", { vm.activeModal = StudioModal.NONE })
            }
            // Step pills
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(1 to "1. Style", 2 to "2. Story", 3 to "3. Launch").forEach { (num, lbl) ->
                    KmButton(lbl, { step = num }, active = step == num, modifier = Modifier.weight(1f))
                }
            }

            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (step) {
                    1 -> {
                        KmTextField("Project Title", title, { title = it })
                        Text("Pick Video Style", color = KmColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        val genres = listOf("horror" to "Horror", "drama" to "Drama", "comedy" to "Comedy", "crime" to "Crime", "mythology" to "Mythology", "custom" to "Custom")
                        genres.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { (id, lbl) ->
                                    KmButton(lbl, { genre = id }, active = genre == id, danger = id == "horror" && genre == id, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        Text("Pick Format", color = KmColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KmButton("YouTube 16:9", { aspect = "16:9" }, teal = aspect == "16:9", modifier = Modifier.weight(1f))
                            KmButton("Reels / Shorts 9:16", { aspect = "9:16" }, teal = aspect == "9:16", modifier = Modifier.weight(1f))
                        }
                    }
                    2 -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            KmButton("Script", { inputMode = "script" }, teal = inputMode == "script", modifier = Modifier.weight(1f))
                            KmButton("Template", { inputMode = "template" }, teal = inputMode == "template", modifier = Modifier.weight(1f))
                            KmButton("Paste JSON", { inputMode = "json" }, teal = inputMode == "json", modifier = Modifier.weight(1f))
                        }
                        when (inputMode) {
                            "script" -> {
                                Text("Paste Hindi, Hinglish, or English lines (one line per shot). Prefix with \"Name:\" for dialogue.", color = KmColors.Muted, fontSize = 10.sp)
                                KmTextField("Story Script", rawScript, { rawScript = it }, singleLine = false, minLines = 6, maxLines = 10)
                            }
                            "template" -> {
                                Text("Start fast with a ready multi-shot story template:", color = KmColors.Muted, fontSize = 10.sp)
                                listOf(
                                    "haunted_haveli" to "Haunted Haveli (Horror · 5 shots)",
                                    "rainy_cafe_drama" to "Rainy Cafe Reunion (Drama · 4 shots)",
                                    "chai_shop_comedy" to "Chai Shop Mix-Up (Comedy · 4 shots)"
                                ).forEach { (id, lbl) ->
                                    KmButton(lbl, { templateKey = id; if (title == "My New Story") title = lbl.substringBefore(" (") }, active = templateKey == id, modifier = Modifier.fillMaxWidth())
                                }
                            }
                            else -> {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Paste a KathaMotion JSON project.", color = KmColors.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    KmButton("Paste Clipboard", {
                                        vm.pasteJsonFromClipboard(autoApply = false) { summary ->
                                            rawJson = ""
                                            vm.showToast(summary)
                                        }
                                    }, teal = true)
                                }
                                if (vm.isLargeJsonLoaded && rawJson.isBlank()) {
                                    Surface(
                                        color = Color(0xFF12231B),
                                        shape = RoundedCornerShape(7.dp),
                                        border = BorderStroke(1.dp, KmColors.Ok)
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Large JSON ready safely (won't freeze)", color = Color(0xFF86EFAC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(vm.largeJsonSummary, color = KmColors.Text, fontSize = 9.5.sp)
                                            KmButton("Clear Buffered JSON", { vm.clearJsonInput() }, danger = true)
                                        }
                                    }
                                } else {
                                    KmTextField(
                                        "KathaMotion JSON",
                                        rawJson,
                                        { incoming ->
                                            if (incoming.length > StudioViewModel.LARGE_JSON_THRESHOLD) {
                                                rawJson = ""
                                                vm.setJsonInput(incoming, showNotice = true)
                                            } else {
                                                rawJson = incoming
                                                vm.clearJsonBufferOnly()
                                            }
                                        },
                                        singleLine = false,
                                        mono = true,
                                        minLines = 6,
                                        maxLines = 10
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-Edit for ${humanizeId(genre)}", color = KmColors.Text, fontSize = 11.sp)
                            Switch(checked = autoEdit, onCheckedChange = { autoEdit = it }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Accent))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-Fit Shot Length to Voice", color = KmColors.Text, fontSize = 11.sp)
                            Switch(checked = fitTts, onCheckedChange = { fitTts = it }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Accent2))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Karaoke Subtitles ON", color = KmColors.Text, fontSize = 11.sp)
                            Switch(checked = karaoke, onCheckedChange = { karaoke = it }, colors = SwitchDefaults.colors(checkedTrackColor = KmColors.Ok))
                        }
                        Surface(color = KmColors.InputBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, KmColors.Border)) {
                            Text(
                                "Summary: \"$title\" · ${humanizeId(genre)} · $aspect · ${humanizeId(inputMode)}",
                                color = Color(0xFFFDE68A),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().padding(9.dp)
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (step > 1) KmButton("← Back", { step-- }, modifier = Modifier.weight(1f))
                if (step < 3) {
                    KmButton("Next →", { step++ }, primary = true, modifier = Modifier.weight(1f))
                } else {
                    KmButton("Create Video", {
                        val jsonToUse = if (vm.isLargeJsonLoaded && rawJson.isBlank()) vm.getEffectiveJsonText() else rawJson
                        vm.createProjectFromWizard(
                            title = title,
                            genre = genre,
                            aspect = aspect,
                            inputMode = inputMode,
                            rawScript = rawScript,
                            rawJson = jsonToUse,
                            templateKey = templateKey,
                            autoEdit = autoEdit,
                            fitTts = fitTts,
                            karaoke = karaoke
                        )
                    }, primary = true, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Interactive picker for between-shot transition effects (Cut, Dissolve, Whip, Wipe, Fade, Flash, Zoom Smash, Iris, Glitch)
 * plus transition duration, live seam playback preview, and apply-to-all.
 */
@Composable
fun TransitionPickerModal(vm: StudioViewModel) {
    val shotIdx = vm.editingTransitionShotIdx
    val shots = vm.proj.optJSONArray("shots") ?: return
    if (shotIdx !in 0 until shots.length()) return
    val _rev = vm.revision
    val shot = shots.optJSONObject(shotIdx) ?: return
    val curTrans = shot.optString("transition_in", "cut").ifBlank { "cut" }
    val curDur = shot.optDouble("transition_dur", 0.48).toFloat().coerceIn(0.15f, 1.50f)
    val title = if (shotIdx == 0) "Intro Effect → Shot 1" else "Effect: Shot $shotIdx → Shot ${shotIdx + 1}"

    val cfg = LocalConfiguration.current
    val isLand = cfg.screenWidthDp > cfg.screenHeightDp
    val maxH = (cfg.screenHeightDp * 0.90f).dp.coerceIn(260.dp, 620.dp)
    Dialog(
        onDismissRequest = { vm.editingTransitionShotIdx = -1 },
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
                Column(Modifier.weight(1f)) {
                    Text(title, color = KmColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    val curSpec = ProjectEngine.findTransitionSpec(curTrans)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = kmTransitionIcon(curTrans),
                            contentDescription = null,
                            tint = if (curTrans == "cut") KmColors.Muted else KmColors.Accent2,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            if (curTrans == "cut") "Current: Hard Cut (no blend)"
                            else "Current: ${curSpec.label} · ${String.format(Locale.US, "%.2fs", curDur)}",
                            color = if (curTrans == "cut") KmColors.Muted else KmColors.Accent2,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                KmButton("Done", { vm.editingTransitionShotIdx = -1 }, primary = true)
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isLand) 4 else 3),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(ProjectEngine.SHOT_TRANSITIONS, key = { it.id }) { spec ->
                    val isSel = spec.id == curTrans
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    isSel && spec.id == "cut" -> KmColors.AmberBg
                                    isSel -> KmColors.TealBg
                                    else -> KmColors.InputBg
                                }
                            )
                            .border(
                                width = if (isSel) 1.5.dp else 1.dp,
                                color = when {
                                    isSel && spec.id == "cut" -> KmColors.ClipGold
                                    isSel -> KmColors.Accent2
                                    else -> KmColors.Border
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { vm.setShotTransition(shotIdx, spec.id, curDur) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            kmTransitionIcon(spec.id),
                            contentDescription = spec.label,
                            tint = if (isSel) Color(0xFFFDE68A) else KmColors.Text,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            spec.label,
                            color = if (isSel) Color(0xFFFDE68A) else KmColors.Text,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            spec.hint,
                            color = KmColors.Muted,
                            fontSize = 8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (curTrans != "cut") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(KmColors.Panel2)
                        .border(1.dp, KmColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Speed:", color = KmColors.Muted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                        listOf(0.25f to "0.25s", 0.48f to "0.48s", 0.85f to "0.85s", 1.20f to "1.2s").forEach { (sec, tag) ->
                            val on = kotlin.math.abs(curDur - sec) < 0.04f
                            KmButton(
                                tag,
                                { vm.setShotTransition(shotIdx, curTrans, sec) },
                                teal = on,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    KmSlider("Duration", curDur, 0.15f..1.50f, String.format(Locale.US, "%.2fs", curDur)) { next ->
                        vm.setShotTransition(shotIdx, curTrans, next)
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KmButton("Preview", { vm.previewTransitionIntoShot(shotIdx) }, teal = true, modifier = Modifier.weight(1f), icon = Icons.Rounded.PlayArrow)
                KmButton("+ Seam SFX", { vm.applyTransitionSfxPreset(shotIdx, curTrans) }, active = true, modifier = Modifier.weight(1f), icon = Icons.Rounded.VolumeUp)
                KmButton("All Cuts", { vm.applyTransitionToAllShots(curTrans, curDur) }, modifier = Modifier.weight(0.9f))
            }
        }
    }
}

@Composable
fun CastVoicesModal(vm: StudioViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision
    val actorsObj = vm.proj.optJSONObject("actors") ?: JSONObject()
    val actorIds = actorsObj.keys().asSequence().toList()
    val voiceLabels = remember(vm.ttsVoices) {
        listOf("Default (Device)") + vm.ttsVoices.map { it.displayLabel }
    }
    val voicePresets = remember(vm.librariesData) {
        listOf("—") + (vm.librariesData.optJSONObject("VOICE_PRESETS")?.keys()?.asSequence()?.toList().orEmpty())
    }
    val fxPresets = com.kathamotion.studio.nativeapp.audio.VoiceEffectsProcessor.PRESETS

    val cfg = LocalConfiguration.current
    val maxH = (cfg.screenHeightDp * 0.90f).dp.coerceIn(260.dp, 620.dp)
    Dialog(
        onDismissRequest = { vm.activeModal = StudioModal.NONE },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 700.dp)
                .heightIn(max = maxH)
                .clip(RoundedCornerShape(14.dp))
                .background(KmColors.Panel)
                .border(1.dp, KmColors.TealBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("CAST VOICES & LIVE FX", color = KmColors.Accent2, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${actorIds.size} characters · Engine: ${vm.ttsEngines.firstOrNull { it.packageName == vm.selectedTtsEngine }?.label ?: "Default"}", color = KmColors.Muted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                KmButton("Done", { vm.activeModal = StudioModal.NONE }, primary = true)
            }

            if (actorIds.isEmpty()) {
                Text("No characters defined in this project yet.", color = KmColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 16.dp))
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    actorIds.forEach { aid ->
                        val rig = actorsObj.optJSONObject(aid) ?: return@forEach
                        val dispName = rig.optString("name", aid)
                        val curVoice = rig.optString("tts_voice", "")
                        val curVoiceIdx = if (curVoice.isBlank()) 0 else {
                            val idx = vm.ttsVoices.indexOfFirst { it.name == curVoice }
                            if (idx >= 0) idx + 1 else 0
                        }
                        val curVoiceLabel = voiceLabels.getOrElse(curVoiceIdx) { "Default (Device)" }
                        val curPreset = rig.optString("voice_preset", "").ifBlank { "—" }
                        val curPitch = rig.optDouble("voice_pitch", vm.ttsPitch.toDouble()).toFloat()
                        val curRate = rig.optDouble("voice_rate", vm.ttsRate.toDouble()).toFloat()
                        val curFx = rig.optString("voice_fx", "normal").ifBlank { "normal" }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(KmColors.Panel2)
                                .border(1.dp, KmColors.Border, RoundedCornerShape(10.dp))
                                .padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(dispName, color = Color(0xFFFDE68A), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text("ID: $aid · FX: $curFx", color = KmColors.Muted, fontSize = 9.sp)
                                }
                                KmButton(
                                    "Test FX",
                                    {
                                        val isHindi = vm.ttsVoices.firstOrNull { it.name == curVoice }?.localeTag?.startsWith("hi", true) == true ||
                                            vm.selectedTtsLocale.startsWith("hi", true)
                                        val sample = if (isHindi) "नमस्ते, मैं $dispName बोल रहा हूँ।" else "Hi, I am $dispName in KathaMotion Studio."
                                        vm.testTtsVoice(
                                            sampleText = sample,
                                            voiceOverride = curVoice.ifBlank { null },
                                            pitchOverride = curPitch,
                                            rateOverride = curRate,
                                            voiceFx = curFx
                                        )
                                    },
                                    teal = true,
                                    icon = Icons.Rounded.VolumeUp
                                )
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                KmDropdown(
                                    label = "Voice",
                                    options = voiceLabels,
                                    selected = curVoiceLabel,
                                    onSelect = { chosen ->
                                        val vIdx = voiceLabels.indexOf(chosen)
                                        val picked = if (vIdx <= 0) "" else vm.ttsVoices.getOrNull(vIdx - 1)?.name.orEmpty()
                                        vm.setActorVoiceSettings(aid, voiceName = picked)
                                    },
                                    modifier = Modifier.weight(1.4f)
                                )
                                KmDropdown(
                                    label = "Preset",
                                    options = voicePresets,
                                    selected = curPreset,
                                    onSelect = { p ->
                                        if (p != "—") vm.setActorVoiceSettings(aid, presetKey = p)
                                    },
                                    modifier = Modifier.weight(0.9f)
                                )
                            }

                            KmSlider("Pitch", curPitch, 0.6f..1.8f, String.format(Locale.US, "%.2fx", curPitch)) { p ->
                                vm.setActorVoiceSettings(aid, pitch = p)
                            }
                            KmSlider("Speed", curRate, 0.5f..1.8f, String.format(Locale.US, "%.2fx", curRate)) { r ->
                                vm.setActorVoiceSettings(aid, rate = r)
                            }

                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("FX:", color = KmColors.Muted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                fxPresets.forEach { fx ->
                                    KmButton(
                                        fx.replaceFirstChar { it.uppercase() },
                                        { vm.setActorVoiceSettings(aid, voiceFx = fx) },
                                        active = curFx == fx,
                                        teal = curFx == fx && fx != "normal"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


