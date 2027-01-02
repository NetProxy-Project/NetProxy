package com.fanjv.netproxy.feature.catalog.presentation.nodes.edit

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel as nodeEditViewModel
import com.fanjv.netproxy.core.ui.component.AppBarSaveButton
import com.fanjv.netproxy.core.ui.component.AppListPage
import com.fanjv.netproxy.core.ui.component.AppSnackbarHost
import com.fanjv.netproxy.core.ui.component.ContentStatus
import com.fanjv.netproxy.core.ui.component.PlatformBackHandler
import com.fanjv.netproxy.core.ui.component.SnackbarNoticeEffect
import com.fanjv.netproxy.core.ui.component.rememberAppSnackbarHostState
import com.fanjv.netproxy.core.ui.resolve
import com.fanjv.netproxy.feature.catalog.presentation.nodes.CatalogNodesViewModel
import com.fanjv.netproxy.feature.catalog.presentation.nodes.edit.components.ServerConfigSection
import com.fanjv.netproxy.feature.catalog.presentation.nodes.edit.components.TlsConfigSection
import com.fanjv.netproxy.feature.catalog.presentation.nodes.edit.components.TransportSection
import com.fanjv.netproxy.shared.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.jetbrains.compose.resources.stringResource

/** sing-box 节点编辑页：按协议编辑出站配置。 */
@Composable
fun SingBoxNodeEditScreen(
    viewModel: CatalogNodesViewModel,
    nodeRef: String,
    onBack: () -> Unit
) {
    val snackbarHostState = rememberAppSnackbarHostState()
    val state by viewModel.state.collectAsStateWithLifecycle()
    SnackbarNoticeEffect(state.noticeId, state.error.resolve(), true, snackbarHostState, viewModel::clearNotice)
    var failed by remember(nodeRef) { mutableStateOf(false) }
    var validate by remember(nodeRef) { mutableStateOf(false) }
    val list = rememberLazyListState()
    val editor = nodeEditViewModel(key = "node-edit/$nodeRef") { NodeEditViewModel() }
    val nodeDraft by editor.draft.collectAsStateWithLifecycle()
    val draft = nodeDraft?.fields ?: NodeEditFields()

    LaunchedEffect(nodeRef, failed) {
        if (failed || editor.draft.value != null) return@LaunchedEffect
        try {
            val content = viewModel.loadNodeConfigContent(nodeRef)
            currentCoroutineContext().ensureActive()
            editor.initialize(content)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }

    PlatformBackHandler(state.operation.isNotEmpty()) {}
    AppListPage(
        title = stringResource(Res.string.edit_node),
        back = { if (state.operation.isEmpty()) onBack() }, form = true, listState = list,
        snackbar = { AppSnackbarHost(snackbarHostState) },
        actions = {
            AppBarSaveButton(enabled = nodeDraft != null && state.operation.isEmpty()) {
                if (draft.tag.isBlank() || draft.server.isBlank() || !draft.hasServerPort) {
                    validate = true
                    list.requestScrollToItem(0)
                    return@AppBarSaveButton
                }
                val snapshot = editor.draft.value ?: return@AppBarSaveButton
                viewModel.saveNodeConfigContent(nodeRef, snapshot.toJson().toString()) { success ->
                    if (success && editor.draft.value == snapshot) onBack()
                }
            }
        }
    ) {
        if (nodeDraft == null) {
            item {
                ContentStatus(PaddingValues(0.dp), stringResource(Res.string.nodes_edit_read_failed),
                    modifier = Modifier.fillParentMaxHeight(), loading = !failed, onRetry = { failed = false })
            }
            return@AppListPage
        }
        item { ServerConfigSection(draft, editor::update, validate) }
        item { TransportSection(draft, editor::update) }
        item { TlsConfigSection(draft, editor::update) }
    }
}
