package com.fanjv.netproxy.feature.settings.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanjv.netproxy.core.ui.UiText
import com.fanjv.netproxy.core.ui.component.*
import com.fanjv.netproxy.feature.settings.model.DnsStrategy
import com.fanjv.netproxy.navigation.LocalNavigator
import com.fanjv.netproxy.navigation.Route
import com.fanjv.netproxy.shared.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.VariableSymbol

@Composable
fun SettingsScreen(bottomPadding: Dp = 0.dp) {
    val capabilities = LocalHostAvailability.current?.capabilities
    AppListPage(stringResource(Res.string.settings), bottomBar = bottomPadding) {
        groupedCardSection(
            keyPrefix = "settings_entries",
            title = { stringResource(Res.string.settings_section_proxy) },
            titleTopPadding = firstSectionTitleTopPadding,
            items = listOfNotNull(
                settingsItem("inbound", Route.InboundSettings, MiuixIcons.Symbol.Router,
                    Res.string.inbound_settings, Res.string.inbound_settings_summary),
                settingsItem("routing", Route.RoutingRules, MiuixIcons.Symbol.MindMap,
                    Res.string.routing_rules, Res.string.routing_rules_summary),
                if (capabilities?.networkMatching == true) settingsItem("network", Route.NetworkMatching, MiuixIcons.Symbol.Wlan,
                    Res.string.network_matching, Res.string.network_matching_summary) else null,
                settingsItem("advanced", Route.AdvancedSettings, MiuixIcons.Symbol.Tune,
                    Res.string.settings_advanced, Res.string.settings_advanced_summary),
            ),
        )
        groupedCardSection("settings_activity", { stringResource(Res.string.activity_section) }, listOf(
            settingsItem("requests", Route.Requests, MiuixIcons.Symbol.Link,
                Res.string.activity_requests, Res.string.activity_requests_hint),
            settingsItem("usage", Route.Usage, MiuixIcons.Symbol.DigitalStatistics,
                Res.string.activity_usage, Res.string.activity_usage_hint),
        ))
        groupedCardSection("settings_general", { stringResource(Res.string.settings_section_general) }, listOf(
            settingsItem("module", Route.ModuleSettings, MiuixIcons.Symbol.Update,
                Res.string.module_management, Res.string.module_management_summary),
            settingsItem("theme", Route.ThemeSettings, MiuixIcons.Symbol.Theme, Res.string.settings_theme),
        ))
        groupedCardSection("settings_support", { stringResource(Res.string.settings_section_support) }, listOf(
            settingsItem("logs", Route.Logs, MiuixIcons.Symbol.ListView, Res.string.logs),
            settingsItem("about", Route.About, MiuixIcons.Symbol.Info, Res.string.about),
        ))
    }
}

@Composable
internal fun AdvancedSettingsScreen(viewModel: SettingsViewModel, back: () -> Unit) {
    LaunchedEffect(viewModel) { viewModel.loadDns() }
    AppListPage(stringResource(Res.string.settings_advanced), back) {
        groupedCardSection("tailnet", { stringResource(Res.string.settings_section_tailnet) }, listOf(
            settingsItem("tailscale", Route.Tailscale, MiuixIcons.Symbol.SubnetMask,
                Res.string.tailnet_title, Res.string.tailnet_summary),
        ), titleTopPadding = firstSectionTitleTopPadding)
        groupedCardSection("protocol", { stringResource(Res.string.settings_section_protocol) }, listOf(
            CardItem("dns") { DnsStrategyPreference(viewModel) },
        ))
        groupedCardSection("kernel", { stringResource(Res.string.settings_section_kernel) }, listOf(
            settingsItem("kernel", Route.KernelSettings, MiuixIcons.Symbol.Processor,
                Res.string.kernel_settings, Res.string.kernel_settings_summary),
        ))
    }
}

@Composable
private fun DnsStrategyPreference(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = stringResource(Res.string.dns_strategy)
    val icon = @Composable { SettingsIcon(MiuixIcons.Symbol.IpAddress) }
    if (state.error != UiText.Empty) {
        ArrowPreference(title = title, startAction = icon, summary = stringResource(Res.string.dns_strategy_retry),
            onClick = viewModel::loadDns)
        return
    }
    val strategy = state.dnsStrategy
    AppDropdown(
        title = title, startAction = icon, summary = stringResource(Res.string.dns_strategy_hint),
        items = if (strategy == null) listOf("…") else DnsStrategy.entries.map {
            stringResource(when (it) {
                DnsStrategy.IPv4Only -> Res.string.dns_ipv4_only
                DnsStrategy.PreferIPv4 -> Res.string.dns_prefer_ipv4
                DnsStrategy.PreferIPv6 -> Res.string.dns_prefer_ipv6
                DnsStrategy.IPv6Only -> Res.string.dns_ipv6_only
                DnsStrategy.Default -> Res.string.dns_core_default
            })
        },
        selectedIndex = strategy?.ordinal ?: 0,
        enabled = strategy != null && !state.isLoading && !state.isSavingDns,
        onSelectedIndexChange = { viewModel.setDnsStrategy(DnsStrategy.entries[it]) },
    )
}

private fun settingsItem(
    key: String,
    route: Route,
    icon: VariableSymbol,
    title: StringResource,
    summary: StringResource? = null,
) = CardItem(key) {
    val navigator = LocalNavigator.current
    ArrowPreference(
        title = stringResource(title),
        summary = summary?.let { stringResource(it) },
        startAction = { SettingsIcon(icon) },
        onClick = { navigator.push(route) },
    )
}
