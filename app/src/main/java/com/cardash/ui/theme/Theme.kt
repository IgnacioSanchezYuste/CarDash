package com.cardash.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp


data class CarPalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val navigation: Color,
    val onNavigation: Color,
    val warning: Color,
    val onWarning: Color,
    val error: Color,
    val danger: Color,
    val success: Color,
)

// Día: alto contraste para verse de reojo (fondo casi negro, texto blanco puro)
val DayPalette = CarPalette(
    background = Color(0xFF07080B),
    surface = Color(0xFF15181E),
    surfaceHigh = Color(0xFF232832),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceMuted = Color(0xFFB8BEC9),
    accent = Color(0xFF8AB4F8),
    onAccent = Color(0xFF07080B),
    navigation = Color(0xFF0E6B45),
    onNavigation = Color(0xFFFFFFFF),
    warning = Color(0xFF5A4200),
    onWarning = Color(0xFFFFE08A),
    error = Color(0xFFFFB4AB),
    danger = Color(0xFFC62828),
    success = Color(0xFF2E7D32),
)

// Noche: negro puro y todo atenuado para no deslumbrar (texto gris claro, acentos apagados)
val NightPalette = CarPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF0C0D10),
    surfaceHigh = Color(0xFF181B21),
    onSurface = Color(0xFFB4B8BF),
    onSurfaceMuted = Color(0xFF7A808A),
    accent = Color(0xFF5B7DB3),
    onAccent = Color(0xFF000000),
    navigation = Color(0xFF0A4730),
    onNavigation = Color(0xFFC9CDD3),
    warning = Color(0xFF3D2D00),
    onWarning = Color(0xFFC9AF66),
    error = Color(0xFFC98C85),
    danger = Color(0xFF8E1F1F),
    success = Color(0xFF1F5A23),
)

/**
 * Colores de CarDash. Leen la paleta activa (día/noche), que es estado de Compose: al cambiarla
 * se repinta todo lo que los usa.
 */
object CarColors {
    var palette by mutableStateOf(DayPalette)
    val Background get() = palette.background
    val Surface get() = palette.surface
    val SurfaceHigh get() = palette.surfaceHigh
    val OnSurface get() = palette.onSurface
    val OnSurfaceMuted get() = palette.onSurfaceMuted
    val Accent get() = palette.accent
    val OnAccent get() = palette.onAccent
    val Navigation get() = palette.navigation
    val OnNavigation get() = palette.onNavigation
    val Warning get() = palette.warning
    val OnWarning get() = palette.onWarning
    val Error get() = palette.error
    val Danger get() = palette.danger
    val Success get() = palette.success
}

private fun colorScheme(p: CarPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    secondary = p.accent,
    onSecondary = p.onAccent,
    background = p.background,
    onBackground = p.onSurface,
    surface = p.surface,
    onSurface = p.onSurface,
    surfaceVariant = p.surfaceHigh,
    onSurfaceVariant = p.onSurfaceMuted,
    error = p.error,
)

// Tipografía más grande que la de Material por defecto: se lee a ~70 cm y con el coche en marcha
private val CarTypography = Typography(
    displayMedium = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp),
    labelLarge = TextStyle(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun CarDashTheme(night: Boolean = false, content: @Composable () -> Unit) {
    // Siempre oscuro: en el coche un tema claro deslumbra. De noche, además, atenuado.
    val palette = if (night) NightPalette else DayPalette
    SideEffect { CarColors.palette = palette }
    MaterialTheme(colorScheme = colorScheme(palette), typography = CarTypography, content = content)
}
