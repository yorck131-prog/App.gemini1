package com.shaderemote.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF080A0F)
val SurfaceCard = Color(0xFF111622)
val SurfaceElevated = Color(0xFF192030)
val NeonEmerald = Color(0xFF10B981)
val NeonCyan = Color(0xFF06B6D4)
val TextPrimary = Color(0xFFF3F4F6)
val TextSecondary = Color(0xFF9CA3AF)
val DangerRed = Color(0xFFEF4444)

private val ShadeColorScheme = darkColorScheme(
    primary = NeonEmerald,
    onPrimary = Color(0xFF04130D),
    secondary = NeonCyan,
    onSecondary = Color(0xFF031519),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = DangerRed
)

@Composable
fun ShadeRemoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShadeColorScheme,
        content = content
    )
}
