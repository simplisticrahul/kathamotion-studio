package com.kathamotion.studio.nativeapp.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object KmColors {
    val Bg = Color(0xFF090C12)
    val Panel = Color(0xFF111622)
    val Panel2 = Color(0xFF171F30)
    val PanelDark = Color(0xFF0D121C)
    val InputBg = Color(0xFF0B0F18)
    val Border = Color(0xFF24304A)
    val Text = Color(0xFFEAF0FA)
    val Muted = Color(0xFF8A9BB8)
    val Accent = Color(0xFFF59E0B)
    val AccentOrange = Color(0xFFEA580C)
    val Accent2 = Color(0xFF38BDF8)
    val Ok = Color(0xFF22C55E)
    val Danger = Color(0xFFEF4444)
    val TealBg = Color(0x2438BDF8)
    val TealBorder = Color(0x6638BDF8)
    val AmberBg = Color(0x33F59E0B)
}

private val StudioColorScheme = darkColorScheme(
    primary = KmColors.Accent,
    onPrimary = KmColors.Bg,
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
