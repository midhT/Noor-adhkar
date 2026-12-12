package com.neo.browser.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

enum class NeoThemeMode {
    PURE_BLACK,
    MATTE_DARK,
    ANDROID_DYNAMIC_DARK,
    ANDROID_DYNAMIC_LIGHT
}

private val PureBlackColorScheme = darkColorScheme(
    primary = Color(0xFFE4E4E7),
    onPrimary = Color(0xFF09090B),
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF09090B),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF09090B),
    onSurface = Color(0xFFF4F4F5),
    surfaceVariant = Color(0xFF141417),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF27272A)
)

private val MatteDarkColorScheme = darkColorScheme(
    primary = Color(0xFFE5DEC9),
    onPrimary = Color(0xFF14120E),
    secondary = Color(0xFFA89F91),
    onSecondary = Color(0xFF14120E),
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFF2F2F3),
    surface = Color(0xFF161619),
    onSurface = Color(0xFFF2F2F3),
    surfaceVariant = Color(0xFF1F1F24),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF2E2E35)
)

@Composable
fun NeoBrowserTheme(
    themeMode: NeoThemeMode = NeoThemeMode.PURE_BLACK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when (themeMode) {
        NeoThemeMode.PURE_BLACK -> PureBlackColorScheme
        NeoThemeMode.MATTE_DARK -> MatteDarkColorScheme
        NeoThemeMode.ANDROID_DYNAMIC_DARK -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context)
            } else MatteDarkColorScheme
        }
        NeoThemeMode.ANDROID_DYNAMIC_LIGHT -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicLightColorScheme(context)
            } else lightColorScheme()
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
