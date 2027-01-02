package com.fanjv.netproxy.feature.proxy.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fanjv.netproxy.core.ui.component.AppTabs
import com.fanjv.netproxy.core.ui.component.LocalTabsScrolled
import com.fanjv.netproxy.core.ui.component.glassBackdrop
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRowDefaults
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun PolicyGroupTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return

    val selectedTab = selectedIndex.coerceIn(labels.indices)
    val defaults = GlassSegmentedTabRowDefaults
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val viewport = (maxWidth - defaults.TrackPadding * 2).coerceAtLeast(0.dp)
        val slot = (viewport - defaults.TabGap * (labels.size - 1)) / labels.size
        if (labels.size <= 4) {
            val measurer = rememberTextMeasurer()
            val style = MiuixTheme.textStyles.subtitle
            val longest = remember(labels, measurer, style) {
                labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
            }
            if (with(LocalDensity.current) { longest.toDp() } + defaults.TabPaddingHorizontal * 2 <= slot) {
                AppTabs(labels, selectedTab, select = onSelect)
                return@BoxWithConstraints
            }
        }
        val minimum = if (labels.size <= 4) 72.dp else maxOf(72.dp, slot)
        ScrollablePolicyTabs(labels, selectedTab, onSelect, glassBackdrop(backdrop), minimum.coerceAtMost(viewport), viewport)
    }
}

@Composable
private fun ScrollablePolicyTabs(
    labels: List<String>, selectedTab: Int, onSelect: (Int) -> Unit, backdrop: LayerBackdrop?,
    minTabWidth: Dp, viewportWidth: Dp,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedTab)
    LaunchedEffect(listState, selectedTab, labels, viewportWidth) {
        // 只滚动分组栏，避免预加载代理页时带动主页横向翻页。
        val layout = listState.layoutInfo
        val tab = layout.visibleItemsInfo.firstOrNull { it.index == selectedTab }
        if (tab == null) {
            listState.animateScrollToItem(selectedTab)
        } else {
            val delta = when {
                tab.offset < layout.viewportStartOffset -> tab.offset - layout.viewportStartOffset
                tab.offset + tab.size > layout.viewportEndOffset -> tab.offset + tab.size - layout.viewportEndOffset
                else -> 0
            }
            if (delta != 0) listState.animateScrollBy(delta.toFloat())
        }
    }

    val defaults = GlassSegmentedTabRowDefaults
    val shape = defaults.shape()
    val colors = MiuixTheme.colorScheme
    val material = if (backdrop != null && LocalTabsScrolled.current) {
        Modifier.glass(
            backdrop = backdrop,
            shape = shape,
            material = defaults.material(),
            stroke = defaults.stroke(),
            shading = false,
        )
    } else Modifier

    Box(
        Modifier.fillMaxWidth().height(defaults.Height).clip(shape)
            .background(defaults.restingTrackColor()).then(material).padding(defaults.TrackPadding),
    ) {
        val tabShape = defaults.shape(defaults.Height - defaults.TrackPadding * 2)
        LazyRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(defaults.TabGap, Alignment.CenterHorizontally),
        ) {
            itemsIndexed(labels) { index, label ->
                val active = index == selectedTab
                Box(
                    modifier = Modifier
                        .widthIn(min = minTabWidth, max = viewportWidth)
                        .fillMaxHeight()
                        .clip(tabShape)
                        .then(if (active) Modifier.background(defaults.indicatorColor()) else Modifier)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(horizontal = defaults.TabPaddingHorizontal),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = if (active) MiuixTheme.textStyles.subtitle else MiuixTheme.textStyles.body2,
                        color = if (active && MiuixTheme.isDynamicColor) colors.primary else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
