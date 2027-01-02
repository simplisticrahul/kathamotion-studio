package com.kathamotion.studio.nativeapp.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object KmColors {
    val Bg = Color(0xFF0A0A0D)
    val Panel = Color(0xFF191A1F)
    val Panel2 = Color(0xFF23252C)
    val PanelDark = Color(0xFF121316)
    val InputBg = Color(0xFF101115)
    val Border = Color(0xFF2E3039)
    val Text = Color(0xFFF3F4F6)
    val Muted = Color(0xFF9CA3AF)
    val Accent = Color(0xFFF04438)
    val AccentOrange = Color(0xFFFF6B4A)
    val ClipGold = Color(0xFFF5A623)
    val Accent2 = Color(0xFF60A5FA)
    val TealTrack = Color(0xFF2DD4BF)
    val OnAccent = Color(0xFFFFFFFF)
    val Ok = Color(0xFF22C55E)
    val Danger = Color(0xFFEF4444)
    val TealBg = Color(0x2460A5FA)
    val TealBorder = Color(0x7060A5FA)
    val AmberBg = Color(0x2AF5A623)
    val CrimsonBg = Color(0x22F04438)
}

private val StudioColorScheme = darkColorScheme(
    primary = KmColors.Accent,
    onPrimary = KmColors.OnAccent,
    secondary = KmColors.Accent2,
    onSecondary = KmColors.Bg,
    background = KmColors.Bg,
    onBackground = KmColors.Text,
    surface = KmColors.Panel,
    onSurface = KmColors.Text,
    surfaceVariant = KmColors.Panel2,
    onSurfaceVariant = KmColors.Muted,
    error = KmColors.Danger,
    outline = KmColors.Border
)

@Composable
fun KathaMotionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        content = content
    )
}
