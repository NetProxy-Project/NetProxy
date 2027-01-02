package com.fanjv.netproxy.feature.routing.presentation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fanjv.netproxy.core.ui.component.AppContentCard
import com.fanjv.netproxy.core.ui.component.StatusCard
import com.fanjv.netproxy.feature.routing.model.RuleField
import com.fanjv.netproxy.feature.routing.model.RuleInputError
import com.fanjv.netproxy.feature.routing.model.RuleTarget
import com.fanjv.netproxy.shared.resources.*
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
internal fun RoutingError(
    file: RuleFileState,
    state: RoutingRulesState,
    onReload: () -> Unit,
    backToList: Boolean = false,
    reloadTitle: org.jetbrains.compose.resources.StringResource? = null,
    onEditJson: (() -> Unit)? = null,
) {
    val message = if (file.invalidDocument) stringResource(Res.string.routing_invalid_title)
        else file.error.ifBlank { stringResource(Res.string.routing_read_failed) }
    val action = if (file.requiresReload) stringResource(reloadTitle ?: when {
        backToList -> Res.string.routing_back_to_list
        state.draft != null || state.deleting != null -> Res.string.routing_reload_draft
        else -> Res.string.inbound_reload
    }) else null
    StatusCard(message, Modifier.padding(top = 12.dp), action,
        onClick = onReload.takeIf { action != null && !state.isLoading && !state.isSaving })
    if (file.invalidDocument && onEditJson != null) {
        AppContentCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            ArrowPreference(
                title = stringResource(Res.string.routing_raw),
                summary = stringResource(Res.string.routing_invalid_document),
                enabled = !state.isLoading && !state.isSaving,
                onClick = onEditJson,
            )
        }
    }
}

internal fun RuleTarget.title(): org.jetbrains.compose.resources.StringResource = when (this) {
    RuleTarget.Proxy -> Res.string.routing_proxy
    RuleTarget.Direct -> Res.string.routing_direct
    RuleTarget.Block -> Res.string.routing_block
    RuleTarget.Policy -> Res.string.routing_policy_target
}

internal fun RuleField.title(): org.jetbrains.compose.resources.StringResource = when (this) {
    RuleField.DomainSuffix -> Res.string.routing_domain_suffix
    RuleField.Domain -> Res.string.routing_domain
    RuleField.DomainKeyword -> Res.string.routing_domain_keyword
    RuleField.DomainRegex -> Res.string.routing_domain_regex
    RuleField.IpCidr -> Res.string.routing_ip_cidr
    RuleField.Port -> Res.string.routing_port
    RuleField.PortRange -> Res.string.routing_port_range
    RuleField.ProcessName -> Res.string.routing_process_name
    RuleField.ProcessPath -> Res.string.routing_process_path
    RuleField.PackageName -> Res.string.routing_app_condition
}

internal fun RuleField.hint(): org.jetbrains.compose.resources.StringResource = when (this) {
    RuleField.DomainSuffix -> Res.string.routing_domain_suffix_hint
    RuleField.Domain -> Res.string.routing_domain_hint
    RuleField.DomainKeyword -> Res.string.routing_domain_keyword_hint
    RuleField.DomainRegex -> Res.string.routing_domain_regex_hint
    RuleField.IpCidr -> Res.string.routing_ip_cidr_hint
    RuleField.Port -> Res.string.routing_port_hint
    RuleField.PortRange -> Res.string.routing_port_range_hint
    RuleField.ProcessName -> Res.string.routing_process_name_hint
    RuleField.ProcessPath -> Res.string.routing_process_path_hint
    RuleField.PackageName -> Res.string.routing_package_name_hint
}

internal fun RuleInputError.message(): org.jetbrains.compose.resources.StringResource = when (this) {
    RuleInputError.Empty -> Res.string.routing_error_empty
    RuleInputError.Domain -> Res.string.routing_error_domain
    RuleInputError.Port -> Res.string.routing_error_port
    RuleInputError.PortRange -> Res.string.routing_error_port_range
    RuleInputError.PackageName -> Res.string.routing_error_package_name
}
