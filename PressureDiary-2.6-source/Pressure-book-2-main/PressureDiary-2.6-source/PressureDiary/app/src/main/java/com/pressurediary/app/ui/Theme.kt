package com.pressurediary.app.ui

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.pressurediary.app.ThemeMode

val Blue = Color(0xFF668BFA)
val Teal = Color(0xFF43B7A5)

private val Light = lightColorScheme(
    primary = Color(0xFF4F73E0),
    onPrimary = Color.White,
    background = Color(0xFFF2F5FB),
    onBackground = Color(0xFF17233A),
    surface = Color(0xFFFCFDFF),
    onSurface = Color(0xFF17233A),
    onSurfaceVariant = Color(0xFF5F6B82),
    primaryContainer = Color(0xFFDDE6FF), onPrimaryContainer = Color(0xFF10205A),
    secondaryContainer = Color(0xFFD9F1EC), onSecondaryContainer = Color(0xFF0E3A33),
    surfaceVariant = Color(0xFFE6EBF6), outline = Color(0xFF8792A8), outlineVariant = Color(0xFFCBD3E4),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9BB4FF),
    onPrimary = Color(0xFF0E1A36),
    background = Color(0xFF101827),
    onBackground = Color(0xFFEAF0FA),
    surface = Color(0xFF1B2738),
    onSurface = Color(0xFFEAF0FA),
    onSurfaceVariant = Color(0xFFA9B5CC),
    primaryContainer = Color(0xFF2C3E73), onPrimaryContainer = Color(0xFFDCE4FF),
    secondaryContainer = Color(0xFF1F4A44), onSecondaryContainer = Color(0xFFCDEFE9),
    surfaceVariant = Color(0xFF2A384F), outline = Color(0xFF7F8CA6), outlineVariant = Color(0xFF3A495F),
)

private val Midnight = darkColorScheme(
    primary = Color(0xFF9BB4FF), onPrimary = Color(0xFF101A32),
    background = Color(0xFF081426), onBackground = Color(0xFFEAF1FF),
    surface = Color(0xFF14243B), onSurface = Color(0xFFEAF1FF),
    onSurfaceVariant = Color(0xFFA9B9D2),
    primaryContainer = Color(0xFF263B6B), onPrimaryContainer = Color(0xFFDCE4FF),
    secondaryContainer = Color(0xFF1B4A4A), onSecondaryContainer = Color(0xFFCDEFEC),
    surfaceVariant = Color(0xFF223652), outline = Color(0xFF7A8BA8), outlineVariant = Color(0xFF334A68),
)

private val Warm = lightColorScheme(
    primary = Color(0xFF8A6248), onPrimary = Color.White,
    background = Color(0xFFF4EBDD), onBackground = Color(0xFF3D3027),
    surface = Color(0xFFFFF9F0), onSurface = Color(0xFF3D3027),
    onSurfaceVariant = Color(0xFF79695B),
    primaryContainer = Color(0xFFEBD6C2), onPrimaryContainer = Color(0xFF3B2414),
    secondaryContainer = Color(0xFFE9DFC6), onSecondaryContainer = Color(0xFF3A3318),
    surfaceVariant = Color(0xFFEADFCF), outline = Color(0xFF9A8878), outlineVariant = Color(0xFFD9CBB8),
)

/** Тема, выбранная пользователем. От неё зависит вид шкалы самочувствия (смайлики или котики). */
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.SYSTEM }

/**
 * Шрифт — системный: файлов шрифтов в приложении нет, кириллица гарантирована платформой.
 * Иерархия задана весами, размерами и межстрочными интервалами; цифры табличные, чтобы
 * показатели давления и пульса не «прыгали» в списках.
 */
private val Sans = FontFamily.SansSerif
private const val TABULAR = "tnum"

val NumericStyle = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = TABULAR)

private val DiaryTypography = Typography(
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = TABULAR),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, fontFeatureSettings = TABULAR),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp, fontFeatureSettings = TABULAR),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp),
)

/** Единые скругления: поля ввода и чипы мягче, диалоги и карточки — крупнее. */
private val DiaryShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT, ThemeMode.WARM_BEIGE -> false
    ThemeMode.DARK, ThemeMode.MIDNIGHT_BLUE -> true
}

/** Мягкий градиент с цветными пятнами, сквозь которые «светятся» стеклянные карточки. */
fun Modifier.glassBackground(mode: ThemeMode): Modifier = drawBehind {
    val dark = mode == ThemeMode.DARK || mode == ThemeMode.MIDNIGHT_BLUE
    val base = when (mode) {
        ThemeMode.WARM_BEIGE -> listOf(Color(0xFFEADCC8), Color(0xFFFAF1E4), Color(0xFFE7D7C2))
        ThemeMode.MIDNIGHT_BLUE -> listOf(Color(0xFF071326), Color(0xFF122644), Color(0xFF102C3A))
        else -> if (dark) listOf(Color(0xFF0C1322), Color(0xFF151E36), Color(0xFF0E2025))
            else listOf(Color(0xFFE9EFFF), Color(0xFFF7F4FD), Color(0xFFE8F7F4))
    }
    drawRect(Brush.linearGradient(base, start = Offset.Zero, end = Offset(size.width, size.height)))
    fun blob(color: Color, x: Float, y: Float, radius: Float) {
        val center = Offset(size.width * x, size.height * y)
        val r = size.width * radius
        drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = r), radius = r, center = center)
    }
    val strength = if (dark) .22f else .30f
    blob(Blue.copy(alpha = strength), 1.0f, 0.08f, .75f)
    blob(Color(0xFFB388F5).copy(alpha = strength * .8f), 0.0f, 0.45f, .70f)
    blob(Teal.copy(alpha = strength), 0.9f, 0.85f, .80f)
}

@Composable
fun DiaryTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    val activity = LocalContext.current as? ComponentActivity
    // Значки системных панелей должны следовать теме приложения, а не телефона.
    DisposableEffect(activity, dark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
        )
        onDispose { }
    }
    val scheme = when (mode) {
        ThemeMode.MIDNIGHT_BLUE -> Midnight
        ThemeMode.WARM_BEIGE -> Warm
        ThemeMode.DARK -> Dark
        ThemeMode.SYSTEM -> if (dark) Dark else Light
        ThemeMode.LIGHT -> Light
    }
    CompositionLocalProvider(LocalThemeMode provides mode) {
        MaterialTheme(colorScheme = scheme, typography = DiaryTypography, shapes = DiaryShapes, content = content)
    }
}
