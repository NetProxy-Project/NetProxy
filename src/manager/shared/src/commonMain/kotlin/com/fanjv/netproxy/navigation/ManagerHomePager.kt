package com.fanjv.netproxy.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fanjv.netproxy.core.ui.component.LocalManagerWindow
import com.fanjv.netproxy.core.ui.component.ManagerReadablePane
import com.fanjv.netproxy.core.ui.component.ManagerWindow
import com.fanjv.netproxy.core.ui.component.glassBackdrop
import com.fanjv.netproxy.core.ui.component.glassNavigationItems
import com.fanjv.netproxy.core.ui.component.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride

@Composable
fun ManagerHomePager(
    destinations: List<AppDestination>,
    state: MainPagerState,
    page: @Composable (AppDestination, Dp, Boolean) -> Unit,
) = key(destinations) {
    // 断开连接时主页面从四项变为两项，分页器和导航条不能沿用旧索引。
    val compact = LocalManagerWindow.current == ManagerWindow.Compact
    val pager = state.pagerState
    val fling = PagerDefaults.flingBehavior(pager, snapAnimationSpec = PagerNavigationSpringSpec)
    LaunchedEffect(pager, compact) {
        if (pager.isScrollInProgress || pager.currentPageOffsetFraction != 0f) {
            pager.requestScrollToPage(pager.currentPage)
        }
    }
    ManagerHomeScaffold(destinations, state.selectedPage, { state.animateToPage(it) }) { modifier, bottomPadding ->
        HorizontalPager(
            state = state.pagerState,
            key = { destinations[it] },
            beyondViewportPageCount = 1,
            userScrollEnabled = false,
            flingBehavior = fling,
            pageNestedScrollConnection = PagerGestureNestedScrollConnection,
            modifier = modifier.pagerGestureOverride(
                pagerState = pager, flingBehavior = fling, mode = PagerInterceptionMode.CrossAxis,
                enabled = compact && destinations.size > 1,
            ),
        ) { index ->
            val destination = destinations[index]
            ManagerReadablePane { page(destination, bottomPadding, state.selectedPage == index) }
        }
    }
}

@Composable
internal fun ManagerHomeScaffold(
    destinations: List<AppDestination>,
    selected: Int,
    onSelect: (Int) -> Unit,
    content: @Composable (Modifier, Dp) -> Unit,
) {
    val compact = LocalManagerWindow.current == ManagerWindow.Compact
    val backdrop = if (compact) rememberBlurBackdrop() else null
    Scaffold(bottomBar = {
        if (compact) {
            GlassNavigationBar(
                items = destinations.glassNavigationItems(),
                selectedIndex = selected,
                onSelect = onSelect,
                backdrop = glassBackdrop(backdrop),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                capsuleMaxWidth = GlassNavigationBarDefaults.maxWidth(destinations.size),
            )
        }
    }) { insets ->
        val contentModifier = Modifier.fillMaxSize().then(if (backdrop == null) Modifier else Modifier.layerBackdrop(backdrop))
        content(contentModifier, insets.calculateBottomPadding())
    }
}
