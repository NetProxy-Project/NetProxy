package com.fanjv.netproxy.feature.theme.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanjv.netproxy.core.ui.component.AppDropdown
import com.fanjv.netproxy.core.ui.component.AppListPage
import com.fanjv.netproxy.core.ui.component.CardItem
import com.fanjv.netproxy.core.ui.component.LocalManagerBackdrop
import com.fanjv.netproxy.core.ui.component.SettingsIcon
import com.fanjv.netproxy.core.ui.component.glassBackdrop
import com.fanjv.netproxy.core.ui.component.groupedCardItems
import com.fanjv.netproxy.core.ui.theme.AppThemeDefaults
import com.fanjv.netproxy.core.ui.theme.keyColorOptions
import com.fanjv.netproxy.navigation.LocalNavigator
import com.fanjv.netproxy.shared.resources.*
import kotlin.math.round
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

@Composable
fun ThemeSettingsScreen(viewModel: ThemeControls) {
    val navigator = LocalNavigator.current
    val theme by viewModel.state.collectAsStateWithLifecycle()
    AppListPage(stringResource(Res.string.settings_theme), back = { navigator.pop() }) {
        item(key = "theme_preview") { ThemePreviewCard() }
        groupedCardItems("theme_monet", buildList {
            add(CardItem("enabled") {
                SwitchPreference(
                    title = stringResource(Res.string.settings_monet),
                    startAction = { SettingsIcon(MiuixIcons.Symbol.ColorFilter) },
                    checked = theme.miuixMonet,
                    onCheckedChange = viewModel::setMiuixMonet,
                )
            })
            if (!theme.miuixMonet) return@buildList
            add(CardItem("keyColor") {
                KeyColorPreference(theme.keyColor, viewModel::setKeyColor)
            })
            if (theme.keyColor == 0) return@buildList
            val styles = ThemePaletteStyle.entries
            val style = styles.firstOrNull { it.name == theme.colorStyle } ?: AppThemeDefaults.paletteStyle
            add(CardItem("colorStyle") {
                AppDropdown(
                    title = stringResource(Res.string.settings_color_style),
                    items = styles.map { it.name },
                    startAction = { SettingsIcon(MiuixIcons.Symbol.ThemeCategories) },
                    selectedIndex = style.ordinal,
                    onSelectedIndexChange = { viewModel.setColorStyle(styles[it].name) },
                )
            })
            add(CardItem("colorSpec") {
                val specs = when (style) {
                    ThemePaletteStyle.Cmf -> listOf("Spec2026")
                    ThemePaletteStyle.TonalSpot, ThemePaletteStyle.Neutral,
                    ThemePaletteStyle.Vibrant, ThemePaletteStyle.Expressive -> ThemeColorSpec.entries.map { it.name }
                    else -> listOf(ThemeColorSpec.Spec2021.name)
                }
                AppDropdown(
                    title = stringResource(Res.string.settings_color_spec),
                    items = specs,
                    enabled = specs.size > 1,
                    startAction = { SettingsIcon(MiuixIcons.Symbol.Theme) },
                    selectedIndex = specs.indexOf(theme.colorSpec).coerceAtLeast(0),
                    onSelectedIndexChange = { viewModel.setColorSpec(specs[it]) },
                )
            })
        })
        groupedCardItems("theme_appearance", listOf(CardItem("pageScale") {
            var scale by remember(theme.pageScale) { mutableFloatStateOf(theme.pageScale) }
            SliderPreference(
                value = scale,
                onValueChange = { scale = it },
                onValueChangeFinished = { viewModel.setPageScale(scale) },
                title = stringResource(Res.string.settings_page_scale),
                summary = stringResource(Res.string.settings_page_scale_summary),
                startAction = { SettingsIcon(MiuixIcons.Symbol.ScreenSize) },
                valueText = "${round(scale * 100).toInt()}%",
                valueRange = 0.8f..1.1f,
                showKeyPoints = true,
                keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                magnetThreshold = 0.01f,
                hapticEffect = SliderDefaults.SliderHapticEffect.Step,
            )
        }), outerTopPadding = 12.dp)
    }
}

@Composable
private fun KeyColorPreference(keyColor: Int, onSelect: (Int) -> Unit) {
    val selected = keyColor.takeIf { it in keyColorOptions } ?: 0
    val colors = keyColorOptions.map { (color, label) ->
        DropdownItem(
            text = stringResource(label),
            selected = color == selected,
            onClick = { onSelect(color) },
            icon = { modifier ->
                if (color == 0) {
                    Icon(MiuixIcons.Symbol.Wallpaper.toImageVector(), null, modifier.size(20.dp))
                } else {
                    Box(modifier.wrapContentSize().size(16.dp).background(Color(color), CircleShape))
                }
            },
        )
    }
    GlassDropdownPreference(
        entry = DropdownEntry(colors),
        title = stringResource(Res.string.settings_key_color),
        startAction = { SettingsIcon(MiuixIcons.Symbol.ColorPicker) },
        backdrop = glassBackdrop(LocalManagerBackdrop.current),
    )
}
