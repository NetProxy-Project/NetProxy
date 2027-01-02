package com.fanjv.netproxy.feature.inbound.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fanjv.netproxy.core.ui.component.*
import com.fanjv.netproxy.feature.inbound.data.*
import com.fanjv.netproxy.shared.resources.*
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val localListeners = setOf("127.0.0.1", "::1", "0.0.0.0", "::")

internal fun LazyListScope.mixedSection(state: InboundUiState, vm: InboundViewModel, supportsSystemProxy: Boolean) {
    val snapshot = state.snapshot ?: return
    val revision = snapshot.partitions["mixed"]?.revision ?: return
    val mixed = snapshot.native.getValue("mixed")
    val enabled = mixed.flagAt("enabled")
    val editable = state.editable && !state.isSaving
    val host = mixed.textAt("listen", "127.0.0.1")
    val port = mixed.textAt("listen_port", "7080")
    val system = mixed.flagAt("set_system_proxy")
    val canSetProxy = host in localListeners && (mixed["users"] as? JsonArray).isNullOrEmpty() &&
        !mixed.objectAt("tls").flagAt("enabled")
    groupedCardSection("mixed", { stringResource(Res.string.mixed_title) }, buildList {
        add(CardItem("mixed_enabled") {
            SwitchPreference(title = stringResource(Res.string.mixed_enable), summary = stringResource(Res.string.mixed_hint),
                checked = enabled, enabled = editable, onCheckedChange = {
                    vm.setMixed(mixed.withFields("enabled" to JsonPrimitive(it), "listen" to JsonPrimitive(host),
                        "listen_port" to JsonPrimitive(port.toIntOrNull() ?: 7080), "set_system_proxy" to JsonPrimitive(it && system)), revision)
                })
        })
        if (enabled) {
            add(CardItem("mixed_settings") {
                var editing by remember { mutableStateOf(false) }
                ArrowPreference(title = stringResource(Res.string.mixed_settings),
                    summary = if (':' in host) "[$host]:$port" else "$host:$port",
                    enabled = editable, onClick = { editing = true })
                if (editing) MixedSheet(mixed, revision, { editing = false }, vm::setMixed)
            })
            if (supportsSystemProxy) add(CardItem("mixed_system") {
                SwitchPreference(title = stringResource(Res.string.mixed_system),
                    summary = stringResource(if (canSetProxy) Res.string.mixed_system_hint else Res.string.mixed_system_unavailable),
                    enabled = editable && (canSetProxy || system), checked = system,
                    onCheckedChange = { vm.setMixed(mixed.withFields("set_system_proxy" to JsonPrimitive(it)), revision) })
            })
        }
    })
}

@Composable
private fun MixedSheet(
    original: JsonObject, revision: String, dismiss: () -> Unit, save: (JsonObject, String) -> Unit,
) {
    val initial = remember { original }
    val expected = remember { revision }
    val users = initial["users"] as? JsonArray ?: JsonArray(emptyList())
    val first = users.firstOrNull() as? JsonObject
    var host by remember { mutableStateOf(initial.textAt("listen")) }
    var port by remember { mutableStateOf(initial.textAt("listen_port")) }
    var username by remember { mutableStateOf(first?.textAt("username").orEmpty()) }
    var password by remember { mutableStateOf(first?.textAt("password").orEmpty()) }
    val address = host.trim().removeSurrounding("[", "]")
    val validPort = port.toIntOrNull() in 1..65535 && port.all { it in '0'..'9' }
    val validAuth = (username.isBlank() && password.isEmpty()) || (username.isNotBlank() && password.isNotEmpty())
    val validSystem = !initial.flagAt("set_system_proxy") || (address in localListeners && username.isBlank())
    AppBottomSheet(true, stringResource(Res.string.mixed_settings), dismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(value = host, onValueChange = { host = it }, modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.api_address), singleLine = true, colors = dialogTextFieldColors())
                GlassTextField(value = port, onValueChange = { port = it }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                    label = stringResource(Res.string.api_port), colors = dialogTextFieldColors(!validPort))
                if (!validPort) FieldError(stringResource(Res.string.api_port_invalid))
                if (users.size <= 1) {
                    GlassTextField(value = username, onValueChange = { username = it }, modifier = Modifier.fillMaxWidth(),
                        label = stringResource(Res.string.mixed_user), singleLine = true, colors = dialogTextFieldColors())
                    GlassTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true,
                        label = stringResource(Res.string.password_only), visualTransformation = PasswordVisualTransformation(),
                        colors = dialogTextFieldColors())
                }
                if (!validSystem) FieldError(stringResource(Res.string.mixed_system_unavailable))
                if (!validAuth) FieldError(stringResource(Res.string.mixed_auth_hint))
                if (address != "127.0.0.1" && address != "::1") {
                    Text(stringResource(Res.string.mixed_lan), style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppDialogButton(platformSystemLabel("cancel"), modifier = Modifier.weight(1f), onClick = dismiss)
                AppDialogButton(stringResource(Res.string.save_text), modifier = Modifier.weight(1f),
                    role = DialogActionRole.Primary, enabled = validPort && address.isNotBlank() && validAuth && validSystem,
                    onClick = {
                        val auth = when {
                            users.size > 1 -> users
                            username.isBlank() -> null
                            else -> buildJsonArray { addJsonObject { put("username", username); put("password", password) } }
                        }
                        val next = initial.withFields("listen" to JsonPrimitive(address),
                            "listen_port" to JsonPrimitive(port.toInt()), "users" to auth)
                        if (initial != next) save(next, expected)
                        dismiss()
                    })
            }
        }
    }
}
