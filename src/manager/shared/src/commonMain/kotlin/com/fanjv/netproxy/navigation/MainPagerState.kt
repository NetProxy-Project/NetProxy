package com.fanjv.netproxy.navigation

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.fanjv.netproxy.shared.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Cloud
import top.yukonga.miuix.kmp.icon.symbol.ConnectionSpeed
import top.yukonga.miuix.kmp.icon.symbol.GlobalVpn
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.utils.springAnimateToPage

@Composable
fun rememberMainPagerState(
    pagerState: PagerState,
    coroutineScope: CoroutineScope = rememberCoroutineScope()
): MainPagerState = remember(
    pagerState,
    coroutineScope,
) {
    MainPagerState(pagerState, coroutineScope)
}

class MainPagerState internal constructor(
    val pagerState: PagerState,
    private val coroutineScope: CoroutineScope
) {
    private var tapped by mutableStateOf<Int?>(null)
    private var navigationJob: Job? = null
    val selectedPage: Int get() = tapped ?: pagerState.currentPage

    fun animateToPage(targetIndex: Int, immediate: Boolean = false) {
        if (targetIndex == tapped || (!pagerState.isScrollInProgress && targetIndex == selectedPage)) return
        navigationJob?.cancel()
        if (immediate || pagerState.layoutInfo.pageSize == 0) {
            tapped = null
            pagerState.requestScrollToPage(targetIndex)
            return
        }
        tapped = targetIndex
        val motion = coroutineScope.launch { pagerState.springAnimateToPage(targetIndex) }
        navigationJob = motion
        motion.invokeOnCompletion {
            if (navigationJob === motion) {
                tapped = null
                navigationJob = null
            }
        }
    }
}

@Composable
fun rememberManagerPager(destinations: List<AppDestination>): MainPagerState {
    var destination by rememberSaveable { mutableStateOf(AppDestination.Dashboard) }
    return key(destinations) {
        val pager = rememberPagerState(initialPage = destinations.indexOf(destination.availableIn(destinations)),
            pageCount = { destinations.size })
        val state = rememberMainPagerState(pager)
        LaunchedEffect(state.selectedPage) {
            destination = destinations[state.selectedPage]
        }
        state
    }
}

fun mainDestinations(moduleAvailable: Boolean): List<AppDestination> =
    if (moduleAvailable) AppDestination.entries
    else listOf(AppDestination.Dashboard, AppDestination.Settings)

fun AppDestination.availableIn(destinations: List<AppDestination>): AppDestination =
    takeIf { it in destinations } ?: AppDestination.Dashboard

enum class AppDestination(
    val labelRes: StringResource,
    val icon: ImageVector,
) {
    Dashboard(Res.string.dashboard, MiuixIcons.Symbol.ConnectionSpeed.toImageVector()),
    Nodes(Res.string.proxies, MiuixIcons.Symbol.GlobalVpn.toImageVector()),
    Subscriptions(Res.string.resources, MiuixIcons.Symbol.Cloud.toImageVector()),
    Settings(Res.string.settings, MiuixIcons.Symbol.Settings.toImageVector()),
}
