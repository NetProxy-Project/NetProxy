package com.fanjv.netproxy.feature.kernel.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanjv.netproxy.shared.resources.*
import com.fanjv.netproxy.core.ui.component.AppTopAppBar
import com.fanjv.netproxy.core.ui.component.AppSnackbarHost
import com.fanjv.netproxy.core.ui.component.BackIconButton
import com.fanjv.netproxy.core.ui.component.BlurredBar
import com.fanjv.netproxy.core.ui.component.CardItem
import com.fanjv.netproxy.core.ui.component.ContentStatus
import com.fanjv.netproxy.core.ui.component.ManagerMenu
import com.fanjv.netproxy.core.ui.component.SettingsIcon
import com.fanjv.netproxy.core.ui.component.StatusCard
import com.fanjv.netproxy.core.ui.component.groupedCardSection
import com.fanjv.netproxy.core.ui.component.firstSectionTitleTopPadding
import com.fanjv.netproxy.core.ui.component.rememberAppSnackbarHostState
import com.fanjv.netproxy.core.ui.component.notifyUser
import com.fanjv.netproxy.core.ui.component.pageListPadding
import com.fanjv.netproxy.core.ui.component.rememberBlurBackdrop
import com.fanjv.netproxy.navigation.LocalNavigator
import com.fanjv.netproxy.navigation.Route
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 主配置分区、本地规则和只读运行时共用配置工作台。 */
@Composable
fun SingBoxKernelSettingsScreen(
    viewModel: SingBoxConfigViewModel,
    onBack: () -> Unit,
) {
    val navigator = LocalNavigator.current
    val snackbarHostState = rememberAppSnackbarHostState()
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberBlurBackdrop()

    LaunchedEffect(Unit) { viewModel.refreshDocuments() }

    val configDocuments = state.documents.filter {
        it.category == SingBoxDocumentCategory.Config
    }
    val runtimeDocuments = state.documents.filter {
        it.category == SingBoxDocumentCategory.Runtime
    }
    val checkSuccess = stringResource(Res.string.singbox_check_success)
    val checkFailed = stringResource(Res.string.singbox_check_failed)

    ManagerMenu(
        entries = listOf(DropdownEntry(listOf(
            DropdownItem(
                text = stringResource(Res.string.restart_core),
                enabled = state.documents.isNotEmpty(),
                onClick = viewModel::restartService,
            ),
            DropdownItem(
                text = stringResource(Res.string.singbox_check_all),
                enabled = state.documents.isNotEmpty(),
                onClick = {
                    viewModel.checkConfig { success ->
                        coroutineScope.launch {
                            snackbarHostState.notifyUser(if (success) checkSuccess else checkFailed, isError = !success)
                        }
                    }
                },
            ),
        ))),
        description = stringResource(Res.string.more_actions),
    ) { moreButton ->
    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            BlurredBar(backdrop) {
                    AppTopAppBar(
                    title = stringResource(Res.string.kernel_settings),
                    navigationIcon = { BackIconButton(onClick = onBack) },
                        scrollBehavior = scrollBehavior,
                        isContentScrolled = { listState.canScrollBackward },
                    actions = { moreButton() },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            if (state.documents.isEmpty()) {
                ContentStatus(innerPadding, stringResource(
                    if (state.documentsError) Res.string.singbox_documents_load_failed else Res.string.singbox_documents_empty),
                    loading = state.isLoadingDocuments,
                    onRetry = if (state.documentsError) viewModel::refreshDocuments else null)
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxHeight()
                        .scrollEndHaptic()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .padding(horizontal = 12.dp),
                    contentPadding = innerPadding.pageListPadding(),
                    overscrollEffect = null,
                ) {
                    if (state.documentsError) item("error") {
                    StatusCard(stringResource(Res.string.singbox_documents_load_failed),
                        Modifier.padding(top = 12.dp), stringResource(Res.string.common_retry),
                        onClick = viewModel::refreshDocuments)
                }
                if (configDocuments.isNotEmpty()) {
                        documentSection(
                            keyPrefix = "singbox_config",
                            title = { stringResource(Res.string.singbox_main_config) },
                            documents = configDocuments,
                            first = !state.documentsError,
                            onOpen = { navigator.push(Route.JsonEdit(it.id)) },
                        )
                    }
                    if (runtimeDocuments.isNotEmpty()) {
                        documentSection(
                            keyPrefix = "singbox_runtime",
                            title = { stringResource(Res.string.singbox_runtime_configs) },
                            documents = runtimeDocuments,
                            first = configDocuments.isEmpty() && !state.documentsError,
                            onOpen = { navigator.push(Route.JsonEdit(it.id)) },
                        )
                    }
                }
            }
        }
    }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.documentSection(
    keyPrefix: String,
    title: @Composable () -> String,
    documents: List<SingBoxDocument>,
    first: Boolean,
    onOpen: (SingBoxDocument) -> Unit,
) {
    groupedCardSection(
        keyPrefix = keyPrefix,
        title = title,
        titleTopPadding = if (first) firstSectionTitleTopPadding else 20.dp,
        items = documents.map { document ->
            CardItem(document.id) {
                val entry = document.entry
                ArrowPreference(
                    title = documentTitle(document),
                    summary = documentSummary(document, entry),
                    startAction = { SettingsIcon(entry?.icon ?: MiuixIcons.Symbol.File) },
                    onClick = { onOpen(document) },
                )
            }
        },
    )
}

private data class DocumentEntry(
    val icon: VariableSymbol,
    val title: StringResource,
    val summary: StringResource,
)

private val documentEntries = with(MiuixIcons.Symbol) {
    mapOf(
        "singbox/config.json" to DocumentEntry(Document, Res.string.singbox_document_full, Res.string.singbox_document_full_summary),
        "log" to DocumentEntry(ListView, Res.string.singbox_document_log, Res.string.singbox_document_log_summary),
        "dns" to DocumentEntry(IpAddress, Res.string.singbox_document_dns, Res.string.singbox_document_dns_summary),
        "ntp" to DocumentEntry(Alarm, Res.string.singbox_document_ntp, Res.string.singbox_document_ntp_summary),
        "certificate" to DocumentEntry(SecurityCheck, Res.string.singbox_document_certificate, Res.string.singbox_document_certificate_summary),
        "certificate_providers" to DocumentEntry(
            Key, Res.string.singbox_document_certificate_providers, Res.string.singbox_document_certificate_providers_summary,
        ),
        "http_clients" to DocumentEntry(Link, Res.string.singbox_document_http_clients, Res.string.singbox_document_http_clients_summary),
        "network_namespaces" to DocumentEntry(
            NetworkCollaboration, Res.string.singbox_document_network_namespaces, Res.string.singbox_document_network_namespaces_summary,
        ),
        "endpoints" to DocumentEntry(SubnetMask, Res.string.singbox_document_endpoints, Res.string.singbox_document_endpoints_summary),
        "inbounds" to DocumentEntry(Router, Res.string.singbox_document_inbounds, Res.string.singbox_document_inbounds_summary),
        "outbounds" to DocumentEntry(GlobalVpn, Res.string.singbox_document_outbounds, Res.string.singbox_document_outbounds_summary),
        "providers" to DocumentEntry(CloudDownload, Res.string.singbox_document_providers, Res.string.singbox_document_providers_summary),
        "route" to DocumentEntry(MindMap, Res.string.singbox_document_route, Res.string.singbox_document_route_summary),
        "services" to DocumentEntry(Maintenance, Res.string.singbox_document_services, Res.string.singbox_document_services_summary),
        "experimental" to DocumentEntry(PrivacyLab, Res.string.singbox_document_experimental, Res.string.singbox_document_experimental_summary),
    )
}

private val SingBoxDocument.entry: DocumentEntry?
    get() = documentEntries[section.ifEmpty { id }]

@Composable
fun documentTitle(document: SingBoxDocument): String = when (document.id) {
    "inbound" -> stringResource(Res.string.inbound_full_json)
    "inbound/backend" -> stringResource(Res.string.inbound_backend)
    "inbound/root_policy" -> stringResource(Res.string.inbound_root_processes)
    "inbound/ebpf" -> stringResource(Res.string.ebpf_core_settings)
    "inbound/mixed" -> stringResource(Res.string.mixed_title)
    "inbound/tun" -> stringResource(Res.string.tun_settings)
    else -> document.entry?.let { stringResource(it.title) } ?: document.filename
}

@Composable
private fun documentSummary(document: SingBoxDocument, entry: DocumentEntry?): String {
    val description = stringResource(entry?.summary ?: when (document.category) {
        SingBoxDocumentCategory.Runtime -> Res.string.singbox_document_runtime_summary
        SingBoxDocumentCategory.Config -> Res.string.singbox_document_custom_summary
        SingBoxDocumentCategory.Inbound -> Res.string.inbound_full_json
    })
    return if (document.editable) {
        "${document.filename} · $description"
    } else {
        "${document.filename} · ${stringResource(Res.string.read_only)} · $description"
    }
}
