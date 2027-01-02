package com.fanjv.netproxy.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.fanjv.netproxy.shared.resources.*
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.theme.ThemeController as MiuixThemeController

object AppThemeDefaults {
    const val miuixMonet = true
    val keyColor = 0xFF00BCD4.toInt()
    val paletteStyle = ThemePaletteStyle.TonalSpot
    val colorSpec = ThemeColorSpec.Spec2025
}

@Composable
fun NetProxyTheme(
    miuixMonet: Boolean,
    keyColor: Int,
    paletteStyle: ThemePaletteStyle,
    colorSpec: ThemeColorSpec,
    textStyles: TextStyles = MiuixTheme.textStyles,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val controller = remember(miuixMonet, keyColor, dark, paletteStyle, colorSpec) {
        MiuixThemeController(
            if (miuixMonet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System,
            keyColor = if (keyColor == 0) null else Color(keyColor),
            isDark = dark,
            paletteStyle = paletteStyle,
            colorSpec = colorSpec,
        )
    }

    MiuixTheme(controller = controller, textStyles = textStyles, content = content)
}

@Composable
@ReadOnlyComposable
fun isInDarkTheme(): Boolean = isSystemInDarkTheme()

/** 主题设置中可选的预设关键色。 */
internal val keyColorOptions = mapOf(
    0 to Res.string.settings_key_color_default,
    0xFFF44336.toInt() to Res.string.color_red,
    0xFFE91E63.toInt() to Res.string.color_pink,
    0xFF9C27B0.toInt() to Res.string.color_purple,
    0xFF673AB7.toInt() to Res.string.color_deep_purple,
    0xFF3F51B5.toInt() to Res.string.color_indigo,
    0xFF2196F3.toInt() to Res.string.color_blue,
    AppThemeDefaults.keyColor to Res.string.color_cyan,
    0xFF009688.toInt() to Res.string.color_teal,
    0xFF4FAF50.toInt() to Res.string.color_green,
    0xFFFFEB3B.toInt() to Res.string.color_yellow,
    0xFFFFC107.toInt() to Res.string.color_amber,
    0xFFFF9800.toInt() to Res.string.color_orange,
    0xFF795548.toInt() to Res.string.color_brown,
    0xFF607D8F.toInt() to Res.string.color_blue_grey,
    0xFFFF9CA8.toInt() to Res.string.color_sakura,
)
