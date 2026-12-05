package com.dianet.vouchers.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import java.util.Calendar

val OkColor = Color(0xFF1B8E5A)
val WarnColor = Color(0xFFE08A00)
val BadColor = Color(0xFFD32F2F)
val InfoColor = Color(0xFF0B5CA8)

private val Light = lightColorScheme(
    primary = Color(0xFF0B5CA8), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FA), onPrimaryContainer = Color(0xFF062B4D),
    secondary = Color(0xFF12A0C8), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F1FA), onSecondaryContainer = Color(0xFF03323F),
    tertiary = OkColor, background = Color(0xFFF3F6FA), onBackground = Color(0xFF111A24),
    surface = Color.White, onSurface = Color(0xFF111A24),
    surfaceVariant = Color(0xFFE4EBF3), onSurfaceVariant = Color(0xFF45546A),
    error = BadColor, outline = Color(0xFFB4C0CF)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7DB8F5), onPrimary = Color(0xFF06284A),
    primaryContainer = Color(0xFF123A63), onPrimaryContainer = Color(0xFFD6E8FA),
    secondary = Color(0xFF4CC9E8), onSecondary = Color(0xFF00313D),
    secondaryContainer = Color(0xFF0C3F4D), onSecondaryContainer = Color(0xFFD3F1FA),
    tertiary = Color(0xFF55D69B), background = Color(0xFF0C131B), onBackground = Color(0xFFE4ECF4),
    surface = Color(0xFF141E29), onSurface = Color(0xFFE4ECF4),
    surfaceVariant = Color(0xFF1F2C3A), onSurfaceVariant = Color(0xFFA9B8CA),
    error = Color(0xFFFF8A80), outline = Color(0xFF3A4A5C)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)
)

/** 0 تلقائي حسب الوقت (نهار 6ص–6م)، 1 نهاري، 2 ليلي، 3 حسب النظام. */
@Composable
fun resolveDark(mode: Int): Boolean {
    val system = isSystemInDarkTheme()
    val auto by produceState(initialValue = isNight()) {
        while (true) { value = isNight(); delay(60_000) }
    }
    return when (mode) { 1 -> false; 2 -> true; 3 -> system; else -> auto }
}

private fun isNight(): Boolean {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return h < 6 || h >= 18
}

@Composable
fun DiaNetTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, content = content)
}
