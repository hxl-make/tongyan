package com.tongyan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Meta Design System inspired palette:
 * - Signature Meta Blue (#0866FF), crisp #F0F2F5 light wash / #18191A dark wash
 * - Pure white #FFFFFF / #242526 cards, circular #E4E6EB icon buttons, high-contrast typography
 */
@Immutable
data class TyColors(
    val isDark: Boolean,
    val ground: Color,
    val surface: Color,
    val tonal: Color,
    val primary: Color,
    val primaryEnd: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val warm: Color,
    val warmContainer: Color,
    val onWarmContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val ok: Color,
    val okContainer: Color,
    val text: Color,
    val textMuted: Color,
    val outline: Color,
    val tabletop: Color,
    val tabletopEdge: Color,
    val tabletopCard: Color,
    val gold: Color,
)

val LightTy = TyColors(
    isDark = false,
    ground = Color(0xFFF0F2F5),
    surface = Color(0xFFFFFFFF),
    tonal = Color(0xFFE4E6EB),
    primary = Color(0xFF0866FF),
    primaryEnd = Color(0xFF3B82F6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7F3FF),
    onPrimaryContainer = Color(0xFF0866FF),
    warm = Color(0xFFD97706),
    warmContainer = Color(0xFFFFF4E0),
    onWarmContainer = Color(0xFF8A4B00),
    danger = Color(0xFFE41E3F),
    dangerContainer = Color(0xFFFEECEE),
    onDangerContainer = Color(0xFF9F1239),
    ok = Color(0xFF2B9348),
    okContainer = Color(0xFFE7F8EC),
    text = Color(0xFF050505),
    textMuted = Color(0xFF65676B),
    outline = Color(0xFFDCDEE3),
    tabletop = Color(0xFF14533C),
    tabletopEdge = Color(0xFF0A2E21),
    tabletopCard = Color(0xFF0E3B2B),
    gold = Color(0xFFE5B84B),
)

val DarkTy = TyColors(
    isDark = true,
    ground = Color(0xFF18191A),
    surface = Color(0xFF242526),
    tonal = Color(0xFF3A3B3C),
    primary = Color(0xFF4599FF),
    primaryEnd = Color(0xFF2D88FF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF263951),
    onPrimaryContainer = Color(0xFF7CB8FF),
    warm = Color(0xFFFBBF24),
    warmContainer = Color(0xFF3D2E14),
    onWarmContainer = Color(0xFFFDE68A),
    danger = Color(0xFFFF5C72),
    dangerContainer = Color(0xFF471B22),
    onDangerContainer = Color(0xFFFFB4BE),
    ok = Color(0xFF4ADE80),
    okContainer = Color(0xFF163522),
    text = Color(0xFFE4E6EB),
    textMuted = Color(0xFFB0B3B8),
    outline = Color(0xFF3E4042),
    tabletop = Color(0xFF114633),
    tabletopEdge = Color(0xFF072218),
    tabletopCard = Color(0xFF0B3124),
    gold = Color(0xFFF2C964),
)

private val LocalTyColors = staticCompositionLocalOf { LightTy }

object Ty {
    val colors: TyColors
        @Composable @ReadOnlyComposable get() = LocalTyColors.current
}

private val baseTypo = Typography()
private fun TextStyle.flat() = copy(letterSpacing = 0.sp)

private val TyTypography = Typography(
    displayLarge = baseTypo.displayLarge.flat(),
    displayMedium = baseTypo.displayMedium.flat(),
    displaySmall = baseTypo.displaySmall.flat(),
    headlineLarge = baseTypo.headlineLarge.flat(),
    headlineMedium = baseTypo.headlineMedium.flat(),
    headlineSmall = baseTypo.headlineSmall.flat(),
    titleLarge = baseTypo.titleLarge.flat(),
    titleMedium = baseTypo.titleMedium.flat(),
    titleSmall = baseTypo.titleSmall.flat(),
    bodyLarge = baseTypo.bodyLarge.copy(letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified),
    bodyMedium = baseTypo.bodyMedium.flat(),
    bodySmall = baseTypo.bodySmall.flat(),
    labelLarge = baseTypo.labelLarge.flat(),
    labelMedium = baseTypo.labelMedium.flat(),
    labelSmall = baseTypo.labelSmall.flat(),
)

@Composable
fun TongyanTheme(darkOverride: Boolean? = null, content: @Composable () -> Unit) {
    val dark = darkOverride ?: isSystemInDarkTheme()
    val c = if (dark) DarkTy else LightTy
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer,
            onPrimaryContainer = c.onPrimaryContainer,
            secondaryContainer = c.tonal,
            onSecondaryContainer = c.text,
            background = c.ground,
            onBackground = c.text,
            surface = c.surface,
            onSurface = c.text,
            surfaceVariant = c.tonal,
            onSurfaceVariant = c.textMuted,
            surfaceContainerLowest = Color(0xFF18191A),
            surfaceContainerLow = Color(0xFF1E1F21),
            surfaceContainer = Color(0xFF242526),
            surfaceContainerHigh = Color(0xFF2C2D2E),
            surfaceContainerHighest = Color(0xFF3A3B3C),
            inverseSurface = Color(0xFF2C2D2E),
            inverseOnSurface = Color(0xFFE4E6EB),
            outline = c.outline,
            outlineVariant = c.outline,
            error = c.danger,
            errorContainer = c.dangerContainer,
            onErrorContainer = c.onDangerContainer,
        )
    } else {
        lightColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer,
            onPrimaryContainer = c.onPrimaryContainer,
            secondaryContainer = c.tonal,
            onSecondaryContainer = c.text,
            background = c.ground,
            onBackground = c.text,
            surface = c.surface,
            onSurface = c.text,
            surfaceVariant = c.tonal,
            onSurfaceVariant = c.textMuted,
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFAFAFC),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFFFFFFF),
            surfaceContainerHighest = Color(0xFFF0F2F5),
            inverseSurface = Color(0xFFFFFFFF),
            inverseOnSurface = Color(0xFF050505),
            outline = c.outline,
            outlineVariant = c.outline,
            error = c.danger,
            errorContainer = c.dangerContainer,
            onErrorContainer = c.onDangerContainer,
        )
    }
    CompositionLocalProvider(LocalTyColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = TyTypography, content = content)
    }
}
