package com.kathamotion.studio.nativeapp.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.kathamotion.studio.nativeapp.theme.KmColors

@Composable
fun KmMonoIcon(
    vector: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = KmColors.Text,
    contentDescription: String? = null
) {
    Icon(
        imageVector = vector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )
}

fun kmAnimCategoryIcon(cat: String): ImageVector = when (cat) {
    "Walking & Locomotion" -> Icons.Rounded.DirectionsWalk
    "Sitting & Transitions" -> Icons.Rounded.EventSeat
    "Sleeping" -> Icons.Rounded.Bedtime
    "Fighting & Action" -> Icons.Rounded.SportsMma
    "Flying" -> Icons.Rounded.Flight
    "Fall" -> Icons.Rounded.AccessibilityNew
    "Swimming" -> Icons.Rounded.Pool
    "Talking & Listening" -> Icons.Rounded.RecordVoiceOver
    "Eating & Drinking" -> Icons.Rounded.Restaurant
    "Emotions & Reactions" -> Icons.Rounded.Mood
    "Social Gestures" -> Icons.Rounded.WavingHand
    "Everyday & Prop Interactions" -> Icons.Rounded.Workspaces
    "Idle" -> Icons.Rounded.AccessibilityNew
    "Extra Prebuilt" -> Icons.Rounded.AutoAwesomeMotion
    "Pose" -> Icons.Rounded.Animation
    else -> Icons.Rounded.Movie
}

fun kmExtraAnimIcon(id: String): ImageVector = when (id) {
    "jog", "march_stride" -> Icons.Rounded.DirectionsRun
    "search_look" -> Icons.Rounded.Search
    "step_back" -> Icons.Rounded.Undo
    "take_photo", "take_selfie" -> Icons.Rounded.CameraAlt
    "paint_brush" -> Icons.Rounded.Brush
    "play_guitar" -> Icons.Rounded.MusicNote
    "cook_stir", "wash_dishes", "chop_veggies" -> Icons.Rounded.Restaurant
    "thumbs_up", "bow_apologize" -> Icons.Rounded.WavingHand
    "hero_stance" -> Icons.Rounded.FlashOn
    "carry_suitcase", "hammer_fix" -> Icons.Rounded.Workspaces
    "fold_laundry", "iron_clothes" -> Icons.Rounded.Checkroom
    "sit_tense_nervous" -> Icons.Rounded.EventSeat
    "water_plants" -> Icons.Rounded.WaterDrop
    else -> Icons.Rounded.AutoAwesomeMotion
}

fun kmPropIcon(kind: String, category: String): ImageVector = when (kind.lowercase()) {
    "chair", "sofa", "stool", "bench", "bed" -> Icons.Rounded.Chair
    "car", "bike", "truck", "auto", "boat" -> Icons.Rounded.DirectionsCar
    "tree", "bush", "plant", "mountain" -> Icons.Rounded.Landscape
    "lamp", "lantern", "bulb" -> Icons.Rounded.Lightbulb
    "phone", "mobile", "tablet", "tv", "laptop" -> Icons.Rounded.Smartphone
    "book", "letter", "scroll", "newspaper" -> Icons.Rounded.MenuBook
    "cup", "chai_cup", "plate_food", "bottle" -> Icons.Rounded.Restaurant
    "door", "window" -> Icons.Rounded.Image
    "fire", "campfire", "torch" -> Icons.Rounded.FlashOn
    "umbrella", "rain" -> Icons.Rounded.WaterDrop
    "sword", "shield", "stick", "knife", "staff" -> Icons.Rounded.AutoAwesome
    else -> when (category) {
        "Furniture" -> Icons.Rounded.Chair
        "Vehicles" -> Icons.Rounded.DirectionsCar
        "Nature" -> Icons.Rounded.Landscape
        else -> Icons.Rounded.Category
    }
}

fun kmCreatureIcon(category: String, id: String): ImageVector = when (category) {
    "Mammals" -> Icons.Rounded.Pets
    "Birds & Snake" -> Icons.Rounded.Flight
    "Horror & Myth" -> Icons.Rounded.Visibility
    "Sci-Fi & Fantasy" -> Icons.Rounded.SmartToy
    else -> if (id.contains("ghost", ignoreCase = true)) Icons.Rounded.TheaterComedy else Icons.Rounded.Pets
}

fun kmTransitionIcon(trId: String): ImageVector = when {
    trId == "cut" || trId.isBlank() -> Icons.Rounded.ContentCut
    trId.contains("fade") -> Icons.Rounded.Brightness2
    trId.contains("flash") || trId.contains("lightning") -> Icons.Rounded.FlashOn
    trId.contains("dissolve") || trId.contains("blur") -> Icons.Rounded.BlurOn
    trId.contains("zoom") || trId.contains("iris") -> Icons.Rounded.PanTool
    else -> Icons.Rounded.SwapHoriz
}
