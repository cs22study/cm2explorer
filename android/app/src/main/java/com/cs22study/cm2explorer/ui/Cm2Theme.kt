package com.cs22study.cm2explorer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Cm2Colors {
    val PrimaryBlue = Color(0xFF1565C0)
    val LightBlueSurface = Color(0xFFE3F2FD)
    val AccentTeal = Color(0xFF00897B)
    val AmberGold = Color(0xFFF57C00)
    val AmberBg = Color(0xFFFFF8E1)
    val SuccessGreen = Color(0xFF2E7D32)
    val SuccessBg = Color(0xFFE8F5E9)
    val DangerRed = Color(0xFFC62828)
    val DangerBg = Color(0xFFFFEBEE)
    val FolderBlue = Color(0xFF64B5F6)
    val PageBg = Color(0xFFF5F7FA)
}

private val LightColors = lightColorScheme(
    primary = Cm2Colors.PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = Cm2Colors.LightBlueSurface,
    secondary = Cm2Colors.AccentTeal,
    tertiary = Cm2Colors.AmberGold,
    background = Cm2Colors.PageBg,
    surface = Color.White,
)

@Composable
fun Cm2Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content,
    )
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}

fun formatEpochMs(epochMs: Long): String {
    if (epochMs <= 0L) return "-"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
}
