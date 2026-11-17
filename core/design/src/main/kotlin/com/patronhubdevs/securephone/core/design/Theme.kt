package com.patronhubdevs.securephone.core.design

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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

private val Brand = Color(0xFF4F7CFF)
private val LightScheme = lightColorScheme(primary = Color(0xFF2F5BE0), secondary = Color(0xFF5B6B8C), tertiary = Color(0xFF00897B))
private val DarkScheme = darkColorScheme(primary = Brand, secondary = Color(0xFF9DB0D8), tertiary = Color(0xFF4DB6AC))

/** True-black surfaces so OLED pixels switch off; containers use very dark greys for separation. */
private fun amoled(base: ColorScheme) = base.copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B0B0D), surfaceContainer = Color(0xFF121214),
    surfaceContainerHigh = Color(0xFF18181B), surfaceContainerHighest = Color(0xFF1F1F23),
    surfaceVariant = Color(0xFF1B1B1F),
)

object Spacing { val xs = 4.dp; val s = 8.dp; val m = 16.dp; val l = 24.dp; val xl = 32.dp; val minTouch = 48.dp }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun PatronTheme(prefs: UiPrefs, content: @Composable () -> Unit) {
    val dark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val ctx = LocalContext.current
    val dynamic = prefs.dynamicColor && Build.VERSION.SDK_INT >= 31
    val base = when {
        dynamic && dark -> dynamicDarkColorScheme(ctx)
        dynamic -> dynamicLightColorScheme(ctx)
        dark -> DarkScheme
        else -> LightScheme
    }
    val scheme = if (dark && prefs.themeMode == ThemeMode.AMOLED) amoled(base) else base
    MaterialTheme(colorScheme = scheme, shapes = AppShapes, content = content)
}
