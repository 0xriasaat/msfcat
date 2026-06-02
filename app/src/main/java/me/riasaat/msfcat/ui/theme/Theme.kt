package me.riasaat.msfcat.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val ElegantDarkColorScheme = darkColorScheme(
    primary = ElegantDarkPrimary,
    onPrimary = ElegantDarkOnPrimary,
    primaryContainer = ElegantDarkSurfaceVariant,
    onPrimaryContainer = ElegantDarkOnBg,
    secondary = ElegantDarkSecondary,
    onSecondary = ElegantDarkOnSecondaryContainer,
    secondaryContainer = ElegantDarkSecondaryContainer,
    onSecondaryContainer = ElegantDarkOnBg,
    background = ElegantDarkBg,
    surface = ElegantDarkSurface,
    onBackground = ElegantDarkOnBg,
    onSurface = ElegantDarkOnSurface,
    surfaceVariant = ElegantDarkSurfaceVariant,
    onSurfaceVariant = ElegantDarkOnSurfaceVariant,
    outline = ElegantDarkOutline,
    outlineVariant = ElegantDarkOutlineVariant
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force dark theme for Elegant Dark aesthetic
    dynamicColor: Boolean = false, // Disable dynamic colors to keep custom UI accents consistent
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) ElegantDarkColorScheme else ElegantDarkColorScheme

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}

