package com.outflow.finance.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class OutflowColors(
    val isDark: Boolean,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val background: Color,
    val backgroundSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val divider: Color,
    val balanceCardStart: Color,
    val balanceCardEnd: Color,
    val balanceCardGlow: Color,
    val income: Color,
    val incomeSoft: Color,
    val expense: Color,
    val expenseSoft: Color,
    val warning: Color,
    val warningSoft: Color
)

val LightOutflowColors = OutflowColors(
    isDark = false,
    accentPrimary = Color(0xFFFF710D),
    accentSecondary = Color(0xFFFF9C22),
    accentDeep = Color(0xFFFF5C00),
    accentSoft = Color(0xFFFFF2E8),
    background = Color(0xFFFAF9FC),
    backgroundSecondary = Color(0xFFF4F3F9),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    inkPrimary = Color(0xFF14131D),
    inkSecondary = Color(0xFF606071),
    inkMuted = Color(0xFF8E8E9F),
    divider = Color(0xFFECEAF3),
    balanceCardStart = Color(0xFF1A1926),
    balanceCardEnd = Color(0xFF2B1911),
    balanceCardGlow = Color(0xFFFF6A00),
    income = Color(0xFF11844E),
    incomeSoft = Color(0xFFE6F6EE),
    expense = Color(0xFFD73434),
    expenseSoft = Color(0xFFFCEAEA),
    warning = Color(0xFFE88B00),
    warningSoft = Color(0xFFFFF4E0)
)

val DarkOutflowColors = OutflowColors(
    isDark = true,
    accentPrimary = Color(0xFFFF710D),
    accentSecondary = Color(0xFFFF9C22),
    accentDeep = Color(0xFFFF5C00),
    accentSoft = Color(0xFF2E1E14),
    background = Color(0xFF0E0D14),
    backgroundSecondary = Color(0xFF171622),
    surface = Color(0xFF1E1D2B),
    surfaceElevated = Color(0xFF262536),
    inkPrimary = Color(0xFFF7F6FB),
    inkSecondary = Color(0xFFA8A7B8),
    inkMuted = Color(0xFF77768A),
    divider = Color(0xFF2C2B3D),
    balanceCardStart = Color(0xFF191824),
    balanceCardEnd = Color(0xFF381D0F),
    balanceCardGlow = Color(0xFFFF710D),
    income = Color(0xFF24B36B),
    incomeSoft = Color(0xFF132D22),
    expense = Color(0xFFEF5350),
    expenseSoft = Color(0xFF33181A),
    warning = Color(0xFFFFA726),
    warningSoft = Color(0xFF332614)
)

data class AccentPreset(val name: String, val hex: String)

val OutflowAccentPresets = listOf(
    AccentPreset("Outflow Orange", "#FF710D"),
    AccentPreset("Ocean Blue", "#3085F5"),
    AccentPreset("Emerald", "#11844E"),
    AccentPreset("Royal Violet", "#9560F7"),
    AccentPreset("Rose Pink", "#EC4899"),
    AccentPreset("Teal", "#14B8A6")
)

object OutflowDimens {
    val ScreenHorizontal = 20.dp
    val CardPadding = 18.dp
    val SectionGap = 16.dp
    val ItemGap = 12.dp
    val CardRadius = 22.dp
    val BalanceCardRadius = 24.dp
    val ButtonRadius = 28.dp
    val InputRadius = 16.dp
    val ChipRadius = 14.dp
    val FloatingNavBottomClearance = 104.dp
}

val LocalOutflowColors = staticCompositionLocalOf { LightOutflowColors }

val OutflowFontFamily: FontFamily = FontFamily.SansSerif

val OutflowTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    displaySmall = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = OutflowFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val OutflowShapes = Shapes(
    small = RoundedCornerShape(OutflowDimens.ChipRadius),
    medium = RoundedCornerShape(OutflowDimens.InputRadius),
    large = RoundedCornerShape(OutflowDimens.CardRadius),
    extraLarge = RoundedCornerShape(OutflowDimens.ButtonRadius)
)

fun parseHexColor(hex: String?, fallback: Color = Color(0xFFFF710D)): Color {
    if (hex.isNullOrBlank()) return fallback
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        when (cleaned.length) {
            6 -> Color(("FF$cleaned").toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

private fun applyAccentOverride(base: OutflowColors, accentHex: String?): OutflowColors {
    if (accentHex.isNullOrBlank() || accentHex.equals("#FF710D", ignoreCase = true)) {
        return base
    }
    val primary = parseHexColor(accentHex, base.accentPrimary)
    val secondary = lerp(primary, Color.White, 0.22f)
    val deep = lerp(primary, Color.Black, 0.16f)
    val soft = if (base.isDark) lerp(base.surface, primary, 0.18f) else lerp(Color.White, primary, 0.12f)
    val cardEnd = lerp(base.balanceCardStart, primary, if (base.isDark) 0.24f else 0.18f)
    return base.copy(
        accentPrimary = primary,
        accentSecondary = secondary,
        accentDeep = deep,
        accentSoft = soft,
        balanceCardEnd = cardEnd,
        balanceCardGlow = primary
    )
}

object OutflowTheme {
    val colors: OutflowColors
        @Composable
        get() = LocalOutflowColors.current
}

@Composable
fun OutflowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentColorHex: String? = null,
    content: @Composable () -> Unit
) {
    val baseColors = if (darkTheme) DarkOutflowColors else LightOutflowColors
    val colors = applyAccentOverride(baseColors, accentColorHex)

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accentPrimary,
            onPrimary = Color.White,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.accentSecondary,
            secondary = colors.accentSecondary,
            background = colors.background,
            onBackground = colors.inkPrimary,
            surface = colors.surface,
            onSurface = colors.inkPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.inkSecondary,
            outline = colors.divider,
            error = colors.expense,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = colors.accentPrimary,
            onPrimary = Color.White,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.accentDeep,
            secondary = colors.accentSecondary,
            background = colors.background,
            onBackground = colors.inkPrimary,
            surface = colors.surface,
            onSurface = colors.inkPrimary,
            surfaceVariant = colors.backgroundSecondary,
            onSurfaceVariant = colors.inkSecondary,
            outline = colors.divider,
            error = colors.expense,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalOutflowColors provides colors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = OutflowTypography,
            shapes = OutflowShapes,
            content = content
        )
    }
}
