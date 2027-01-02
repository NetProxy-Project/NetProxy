package com.fanjv.netproxy.core.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun AppListPage(
    title: String, back: (() -> Unit)? = null, snackbar: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {}, tabs: @Composable () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    scrollBehavior: ScrollBehavior = MiuixScrollBehavior(),
    saving: Boolean = false,
    form: Boolean = false,
    bottomBar: Dp = 0.dp,
    topPadding: Dp = 0.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    val backdrop = rememberBlurBackdrop()
    Scaffold(
        snackbarHost = snackbar,
        topBar = {
            BlurredBar(backdrop) {
                AppTopAppBar(
                    title = title,
                    navigationIcon = { if (back != null) BackIconButton(onClick = back) },
                    actions = { actions() },
                    showAlternateActions = saving,
                    alternateActions = { AppBarSavingIndicator() },
                    bottomContent = tabs,
                    scrollBehavior = scrollBehavior,
                    isContentScrolled = { listState.canScrollBackward },
                )
            }
        },
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (form) Modifier.imePadding() else Modifier)
                    .scrollEndHaptic()
                    .appBarOverscroll(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 12.dp),
                contentPadding = innerPadding.pageListPadding(bottomBar, top = topPadding),
                verticalArrangement = verticalArrangement,
                overscrollEffect = null,
                content = content,
            )
        }
    }
}
