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

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianNight,
    primaryContainer = DeepCyan,
    onPrimaryContainer = CrispSnow,
    secondary = ChampagneGold,
    onSecondary = ObsidianNight,
    secondaryContainer = Color(0xFF3E3010),
    onSecondaryContainer = ChampagneGold,
    tertiary = EmeraldSuccess,
    onTertiary = ObsidianNight,
    background = ObsidianNight,
    onBackground = CrispSnow,
    surface = MidnightSlate,
    onSurface = CrispSnow,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = SilverMuted,
    surfaceContainerLowest = ObsidianNight,
    surfaceContainerLow = MidnightSlate,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = ElevatedSlate,
    outline = Color(0xFF334155),
    error = RoseErrorDark,
    onError = ObsidianNight
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltAccent,
    onPrimary = PureWhiteSurface,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = DeepCobalt,
    secondary = AmberGold,
    onSecondary = PureWhiteSurface,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = EmeraldDeep,
    onTertiary = PureWhiteSurface,
    background = AlabasterBg,
    onBackground = SlateInk,
    surface = PureWhiteSurface,
    onSurface = SlateInk,
    surfaceVariant = MistSurface,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = PureWhiteSurface,
    surfaceContainerLow = AlabasterBg,
    surfaceContainer = MistSurface,
    surfaceContainerHigh = Color(0xFFDCE5F2),
    outline = Color(0xFFCBD5E1),
    error = CoralError,
    onError = PureWhiteSurface
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AKMobileShopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
