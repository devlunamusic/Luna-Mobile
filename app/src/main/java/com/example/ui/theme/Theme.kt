package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.AppearanceSettings
import com.example.data.model.DarkThemeMode

private val LunaDarkColorScheme = darkColorScheme(
    primary = LunaIceCyan,
    onPrimary = LunaOnIceCyan,
    primaryContainer = LunaIceCyanDim,
    onPrimaryContainer = LunaIceCyanBright,
    secondary = LunaSurfaceGlass,
    onSecondary = LunaTextPrimary,
    secondaryContainer = LunaNavPillActive,
    onSecondaryContainer = LunaTextPrimary,
    tertiary = LunaLikeActive,
    onTertiary = LunaObsidian,
    background = LunaObsidian,
    onBackground = LunaTextPrimary,
    surface = LunaSurface,
    onSurface = LunaTextPrimary,
    surfaceVariant = LunaSurfaceElevated,
    onSurfaceVariant = LunaTextSecondary,
    outline = LunaOutlineStrong,
    outlineVariant = LunaOutline,
    error = LunaError,
    onError = LunaObsidian,
)

private val LunaLightColorScheme = lightColorScheme(
    primary = Color(0xFF314C78),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF10203A),
    secondary = Color(0xFF535E73),
    onSecondary = Color.White,
    background = Color(0xFFF3F5FA),
    onBackground = Color(0xFF141821),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141821),
    surfaceVariant = Color(0xFFE6EAF3),
    onSurfaceVariant = Color(0xFF4F5869),
    outline = Color(0xFF8C94A4),
    outlineVariant = Color(0xFFD2D8E4),
)

val LunaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LunaMusicTheme(
    appearanceSettings: AppearanceSettings = AppearanceSettings(),
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (appearanceSettings.darkThemeMode) {
        DarkThemeMode.FOLLOW_SYSTEM -> systemDark
        DarkThemeMode.LIGHT -> false
        DarkThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val baseScheme = when {
        appearanceSettings.dynamicThemeEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> LunaDarkColorScheme
        else -> LunaLightColorScheme
    }

    val colorScheme = if (useDark && appearanceSettings.pureBlack) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color(0xFF0A0A0D),
            surfaceVariant = Color(0xFF131318),
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LunaTypography,
        shapes = LunaShapes,
        content = content,
    )
}
