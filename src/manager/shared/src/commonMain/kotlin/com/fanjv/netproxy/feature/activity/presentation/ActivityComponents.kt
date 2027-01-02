package com.fanjv.netproxy.feature.activity.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import com.fanjv.netproxy.core.ui.component.*
import com.fanjv.netproxy.core.ui.formatBytes
import com.fanjv.netproxy.core.ui.noticeMessage
import com.fanjv.netproxy.shared.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.*

@Composable
internal fun ConfirmActivity(show: Boolean, title: String, summary: String, cancel: () -> Unit, confirm: () -> Unit) {
    AppDialog(show, title, summary, onDismissRequest = cancel) {
        AppDialogActions(cancel, enabled = show, role = DialogActionRole.Destructive, onConfirm = confirm)
    }
}

@Composable
internal fun ActivityActions(content: @Composable (snackbar: @Composable () -> Unit, run: (suspend () -> Unit) -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = rememberAppSnackbarHostState()
    var busy by remember { mutableStateOf(false) }
    content({ AppSnackbarHost(snackbar) }) { action ->
        if (!busy) scope.launch {
            busy = true
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                launch { snackbar.notifyUser(error.noticeMessage(), isError = true) }
            } finally {
                busy = false
            }
        }
    }
}

internal fun transfer(up: Long, down: Long, rate: Boolean = false): String {
    val unit = if (rate) "/s" else ""
    return "↑ ${formatBytes(up)}$unit · ↓ ${formatBytes(down)}$unit"
}
