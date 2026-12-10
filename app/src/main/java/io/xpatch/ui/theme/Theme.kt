package io.xpatch.ui.theme
import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.xpatch.data.SettingsStore
import io.xpatch.data.ThemeColor
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
internal val LocalXpDark = staticCompositionLocalOf { false }

internal fun paletteStyleOf(index: Int): ThemePaletteStyle = when (index) {
    SettingsStore.PALETTE_VIBRANT -> ThemePaletteStyle.Vibrant
    SettingsStore.PALETTE_EXPRESSIVE -> ThemePaletteStyle.Expressive
    SettingsStore.PALETTE_NEUTRAL -> ThemePaletteStyle.Neutral
    SettingsStore.PALETTE_FIDELITY -> ThemePaletteStyle.Fidelity
    SettingsStore.PALETTE_RAINBOW -> ThemePaletteStyle.Rainbow
    SettingsStore.PALETTE_FRUIT_SALAD -> ThemePaletteStyle.FruitSalad
    SettingsStore.PALETTE_MONOCHROME -> ThemePaletteStyle.Monochrome
    SettingsStore.PALETTE_CONTENT -> ThemePaletteStyle.Content
    else -> ThemePaletteStyle.TonalSpot
}

@Composable
fun XPatchTheme(
    themeMode: Int = SettingsStore.THEME_SYSTEM,
    themeColor: ThemeColor = ThemeColor.GREEN,
    customSeed: Long = 0L,
    monet: Boolean = true,
    paletteStyle: Int = SettingsStore.PALETTE_TONAL_SPOT,
    oledDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        SettingsStore.THEME_LIGHT -> false
        SettingsStore.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }

    val animationQuality = rememberAnimationQuality()
    val seed = remember(themeColor, customSeed) {
        if (customSeed != 0L) Color(customSeed) else seedOf(themeColor)
    }
    val style = remember(paletteStyle) { paletteStyleOf(paletteStyle) }
    val spec = if (Build.VERSION.SDK_INT >= 36) ThemeColorSpec.Spec2025 else ThemeColorSpec.Spec2021
    val useMonet = monet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val controller = remember(dark, useMonet, seed, style, spec) {
        ThemeController(
            colorSchemeMode = if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
            keyColor = if (useMonet) null else seed,
            colorSpec = spec,
            paletteStyle = style,
            isDark = dark,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            window.isNavigationBarContrastEnforced = false
        }
    }

    CompositionLocalProvider(
        LocalAnimationQuality provides animationQuality,
        LocalXpDark provides dark,
    ) {
        MiuixTheme(controller = controller) {
            val colors = if (dark && oledDark) {
                MiuixTheme.colorScheme.withOledDark()
            } else {
                MiuixTheme.colorScheme
            }
            MiuixTheme(colors = colors) {
                content()
            }
        }
    }
}

internal fun Colors.withOledDark(): Colors = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF0A0A0A),
    surfaceContainerHighest = Color(0xFF101010),
)
