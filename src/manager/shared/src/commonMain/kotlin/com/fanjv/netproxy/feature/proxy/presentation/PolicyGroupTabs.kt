package com.fanjv.netproxy.feature.proxy.presentation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
    if (labels.size <= 4) {
        AppTabs(labels, selectedTab, modifier, onSelect)
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val defaults = GlassSegmentedTabRowDefaults
        val visible = if (maxWidth < 344.dp) 3 else 4
        val width = (maxWidth - defaults.TrackPadding * 2 - defaults.TabGap * (visible - 1)) / visible
        ScrollablePolicyTabs(labels, selectedTab, onSelect, glassBackdrop(backdrop), width.coerceAtLeast(1.dp))
    }
}

@Composable
private fun ScrollablePolicyTabs(
    labels: List<String>, selectedTab: Int, onSelect: (Int) -> Unit, backdrop: LayerBackdrop?, tabWidth: Dp,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedTab)
    LaunchedEffect(listState, selectedTab, labels, tabWidth) {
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
    val position = animateFloatAsState(selectedTab.toFloat(), label = "policyGroup")
    val indicator = defaults.indicatorColor()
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
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        LazyRow(
            modifier = Modifier.fillMaxWidth().clip(tabShape).selectableGroup().pointerInput(listState, rtl) {
                // LazyRow 原生支持触摸和滚轮，鼠标拖动仅在越过点击阈值后接管。
                val direction = if (rtl) 1f else -1f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, delta ->
                        change.consume()
                        listState.dispatchRawDelta(direction * delta)
                    } ?: return@awaitEachGesture
                    horizontalDrag(drag.id) { change ->
                        listState.dispatchRawDelta(direction * change.positionChange().x)
                        change.consume()
                    }
                }
            }.drawBehind {
                val width = tabWidth.roundToPx().toFloat()
                val step = width + defaults.TabGap.roundToPx()
                val start = (position.value - listState.firstVisibleItemIndex) * step - listState.firstVisibleItemScrollOffset
                val x = if (rtl) size.width - start - width else start
                drawRoundRect(indicator, Offset(x, 0f), Size(width, size.height), CornerRadius(size.height / 2))
            },
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(defaults.TabGap, Alignment.CenterHorizontally),
        ) {
            itemsIndexed(labels) { index, label ->
                val active = index == selectedTab
                Box(
                    modifier = Modifier
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clip(tabShape)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(horizontal = 8.dp),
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
