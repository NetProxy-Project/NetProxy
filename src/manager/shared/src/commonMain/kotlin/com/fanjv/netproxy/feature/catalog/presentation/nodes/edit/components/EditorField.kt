package com.fanjv.netproxy.feature.catalog.presentation.nodes.edit.components

import com.fanjv.netproxy.core.ui.component.FieldError
import com.fanjv.netproxy.feature.catalog.presentation.SectionLabel
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fanjv.netproxy.core.ui.component.AppDropdown
import com.fanjv.netproxy.feature.catalog.presentation.nodes.edit.NodeEditFields
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.TextField

// 每次只修改当前字段，连续输入时始终基于最新草稿。
internal typealias UpdateNode = (NodeEditFields.() -> NodeEditFields) -> Unit

internal val editorItem = Modifier.fillMaxWidth().padding(bottom = 12.dp)

@Composable
internal fun EditorTitle(text: String) = SectionLabel(text, editorItem)

@Composable
internal fun EditorField(value: String, label: StringResource, numeric: Boolean = false, error: StringResource? = null, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        value = value,
        onValueChange = onChange,
        label = stringResource(label),
        singleLine = true,
        modifier = if (error == null) editorItem else Modifier.fillMaxWidth(),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Done,
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
        ),
    )
    if (error != null) FieldError(stringResource(error), Modifier.padding(bottom = 8.dp))
}

@Composable
internal fun EditorDropdown(label: StringResource, value: String, options: List<String>, onChange: (String) -> Unit) {
    AppDropdown(
        title = stringResource(label),
        items = options,
        selectedIndex = options.indexOf(value).coerceAtLeast(0),
        onSelectedIndexChange = { onChange(options[it]) },
    )
}
