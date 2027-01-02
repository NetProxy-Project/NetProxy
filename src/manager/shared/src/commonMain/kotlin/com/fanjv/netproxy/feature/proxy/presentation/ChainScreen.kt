package com.fanjv.netproxy.feature.proxy.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fanjv.netproxy.core.ui.component.*
import com.fanjv.netproxy.core.ui.resolve
import com.fanjv.netproxy.feature.proxy.data.*
import com.fanjv.netproxy.shared.resources.*
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.ArrowDown
import top.yukonga.miuix.kmp.icon.symbol.ArrowUp
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class ChainPageKey : NavKey { List, Editor }

@Composable
internal fun ChainScreen(model: ChainViewModel, close: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    PlatformBackHandler(state.saving) {}
    val direct = model.seed != null
    val editing = state.draft != null
    val stack = remember(model) {
        navBackStackOf().apply {
            if (!direct) add(ChainPageKey.List)
            if (direct || editing) add(ChainPageKey.Editor)
        }
    }
    // 编辑页退出时导航仍会绘制它，不能提前换成列表。
    var lastEditor by remember(model) { mutableStateOf(state) }
    SideEffect {
        if (editing) lastEditor = state
        if (!direct && editing != (stack.last() == ChainPageKey.Editor)) {
            if (editing) stack.add(ChainPageKey.Editor) else stack.removeLast()
        }
    }
    val back = {
        if (!model.state.value.saving) {
            if (direct) close() else model.cancel()
        }
    }
    LaunchedEffect(state.saved) { if (direct && state.saved) close() }
    NavDisplay(backStack = stack, onBack = back) {
        entry<ChainPageKey> { page ->
            val editor = page == ChainPageKey.Editor
            val content = when {
                !editor && editing -> ChainState(document = state.document)
                editor && !editing && (!direct || state.saved) -> lastEditor
                else -> state
            }
            val leave = {
                val current = model.state.value
                if (!current.saving && current.draft == null) close()
            }
            ChainPage(content, if (editor) back else leave,
                model::load, { model.edit() }, { item, copy -> model.edit(item, copy) }, model::change, model::save)
        }
    }
}

@Composable
internal fun ChainPage(
    state: ChainState, back: () -> Unit, reload: () -> Unit, add: () -> Unit,
    edit: (ProxyChain, Boolean) -> Unit, change: (ProxyChain) -> Unit, save: (ProxyChain?) -> Unit,
) {
    val doc = state.document
    val draft = state.draft
    val error = state.error.resolve()
    var picker by remember { mutableIntStateOf(-1) }
    var actions by remember { mutableStateOf<ProxyChain?>(null) }
    var deletion by remember { mutableStateOf<ProxyChain?>(null) }
    val enabled = !state.saving && !state.conflict
    AppListPage(
        title = stringResource(when {
            draft == null -> Res.string.activity_chain
            state.original == null -> Res.string.chain_add
            else -> Res.string.chain_edit
        }),
        back = back, form = draft != null,
        actions = {
            when {
                state.saving -> AppBarSavingIndicator()
                draft != null -> AppBarSaveButton(state.canSave) { save(null) }
                else -> AppBarButton(add, doc != null && enabled) {
                    Icon(MiuixIcons.Symbol.Add.toImageVector(), stringResource(Res.string.chain_add))
                }
            }
        },
        topPadding = 12.dp,
        verticalArrangement = if (draft == null) Arrangement.spacedBy(12.dp) else Arrangement.Top,
    ) {
        if (doc == null) {
            item { ContentStatus(PaddingValues(0.dp), error, loading = error.isEmpty(),
                modifier = Modifier.fillParentMaxHeight(), onRetry = reload) }
            return@AppListPage
        }
        if (error.isNotBlank()) item {
            StatusCard(error, modifier = Modifier.padding(bottom = if (draft != null) 12.dp else 0.dp),
                summary = if (state.conflict) stringResource(Res.string.json_save_conflict) else null,
                onClick = reload.takeIf { state.conflict })
        }
        if (draft == null) {
            if (doc.entries.isEmpty()) item {
                ContentStatus(PaddingValues(0.dp), stringResource(Res.string.chain_empty),
                    modifier = Modifier.fillParentMaxHeight(), hint = stringResource(Res.string.chain_hint))
            }
            items(doc.entries, key = { it.tag }) { chain ->
                AppContentCard(Modifier.fillMaxWidth(), onClick = { edit(chain, false) },
                    onLongPress = { if (enabled) actions = chain }) {
                    BasicComponent(title = chain.tag, summary = chain.path)
                    if (chain.hops.any { it !in doc.byHop }) FieldError(stringResource(Res.string.chain_missing),
                        Modifier.padding(bottom = 12.dp))
                }
            }
            return@AppListPage
        }
        val hops = draft.hops
        item {
            AppContentCard(Modifier.fillMaxWidth()) {
                if (state.original != null) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(Res.string.chain_name), style = MiuixTheme.textStyles.body1)
                        Text(draft.tag, Modifier.weight(1f), style = MiuixTheme.textStyles.body2,
                            textAlign = TextAlign.End,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                } else {
                    PolicyField(Res.string.chain_auto_name, draft.tag, enabled, first = true) { change(draft.copy(tag = it)) }
                    if (doc.name(draft) in doc.reserved || '/' in draft.tag)
                        FieldError(stringResource(Res.string.chain_invalid), Modifier.padding(bottom = 8.dp))
                }
            }
        }
        groupedCardSection("chain", { stringResource(Res.string.chain_sequence) }, listOf(
            CardItem("hops") {
                val drag = remember(hops) { HopDrag() }
                hops.forEachIndexed { index, hop ->
                    HopRow(index, hops.size, hop, doc.byHop[hop], enabled, drag,
                        select = { picker = index },
                        move = { to -> change(draft.copy(hops = hops.toMutableList().apply { add(to, removeAt(index)) })) },
                        remove = { change(draft.copy(hops = hops.filterIndexed { i, _ -> i != index })) })
                }
            },
            CardItem("add") {
                BasicComponent(title = stringResource(Res.string.chain_step), enabled = enabled,
                    startAction = { Icon(MiuixIcons.Symbol.Add.toImageVector(), null, Modifier.padding(end = 4.dp),
                        tint = MiuixTheme.colorScheme.primary) },
                    onClick = { change(draft.copy(hops = hops + ChainHop(""))) })
            },
        ))
        item { Text(stringResource(Res.string.chain_order), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
    }
    if (doc != null && draft != null) RetainedOverlay(picker.takeIf { it in draft.hops.indices }) { index, show, finished ->
        AppDialog(show, stringResource(Res.string.chain_pick), onDismissRequest = { picker = -1 }, onDismissFinished = finished) {
            HopPicker(doc, draft, index, { picker = -1 }) { selected ->
                if (show) change(draft.copy(hops = draft.hops.toMutableList().apply { set(index, selected) }))
                picker = -1
            }
        }
    }
    RetainedOverlay(actions) { item, show, finished ->
        AppBottomSheet(show, item.tag, { actions = null }, onDismissFinished = finished) {
            AppOverlayList(Modifier.fillMaxWidth()) {
                BasicComponent(title = stringResource(Res.string.common_edit), onClick = { actions = null; edit(item, false) })
                AppOverlayListDivider()
                BasicComponent(title = stringResource(Res.string.chain_copy), onClick = { actions = null; edit(item, true) })
                AppOverlayListDivider()
                BasicComponent(title = stringResource(Res.string.common_delete), onClick = { actions = null; deletion = item })
            }
        }
    }
    RetainedOverlay(deletion) { item, show, finished ->
        AppDialog(show, stringResource(Res.string.chain_delete), item.tag, { deletion = null }, finished) {
            AppDialogActions({ deletion = null }, stringResource(Res.string.common_delete), show, DialogActionRole.Destructive) {
                save(item)
                deletion = null
            }
        }
    }
}

private class HopDrag {
    var from by mutableIntStateOf(-1)
    var to by mutableIntStateOf(-1)
    var offset by mutableFloatStateOf(0f)

    fun position(index: Int) = when {
        index == from -> to
        index > from && index <= to -> index - 1
        index < from && index >= to -> index + 1
        else -> index
    }

    fun reset() {
        from = -1
        to = -1
        offset = 0f
    }
}

@Composable
private fun HopRow(
    index: Int, count: Int, hop: ChainHop, choice: HopChoice?, enabled: Boolean, drag: HopDrag,
    select: () -> Unit, move: (Int) -> Unit, remove: () -> Unit,
) {
    val position = drag.position(index)
    val moving = index == drag.from
    var height by remember { mutableIntStateOf(1) }
    val moveCurrent by rememberUpdatedState(move)
    val unavailable = hop.tag.isNotEmpty() && (choice == null || index > 0 && choice.type == "selector")
    val colors = MiuixTheme.colorScheme
    val label = stringResource(when (position) {
        0 -> Res.string.chain_entry
        count - 1 -> Res.string.chain_exit
        else -> Res.string.chain_relay
    })
    val caption = listOf(label, choice?.source.orEmpty(), choice?.type.orEmpty().uppercase())
        .filter(String::isNotBlank).joinToString(" · ")
    Row(Modifier.fillMaxWidth().onSizeChanged { height = it.height }
        .zIndex(if (moving) 1f else 0f).graphicsLayer {
            translationY = if (moving) drag.offset else (position - index) * size.height
        }
        .then(if (moving) Modifier.background(colors.surfaceContainer) else Modifier)
        .clickable(enabled, onClick = select)
        .padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).drawBehind {
            val x = 12.dp.toPx()
            val gap = 16.dp.toPx()
            val line = colors.primary.copy(alpha = 0.3f)
            if (position > 0) drawLine(line, Offset(x, 0f), Offset(x, center.y - gap), 1.dp.toPx())
            if (position < count - 1) drawLine(line, Offset(x, center.y + gap), Offset(x, size.height), 1.dp.toPx())
        }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(24.dp).background(colors.primary.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center) {
                Text((position + 1).toString(), color = colors.primary, style = MiuixTheme.textStyles.footnote1)
            }
            Column(Modifier.weight(1f)) {
                Text(hop.tag.ifEmpty { stringResource(Res.string.chain_pick) }, style = MiuixTheme.textStyles.body1,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(caption, style = MiuixTheme.textStyles.body2, color = colors.onSurfaceVariantSummary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (unavailable) Text(stringResource(Res.string.chain_missing), color = colors.error,
                    style = MiuixTheme.textStyles.footnote1)
            }
        }
        val direction = if (index == 0) 1 else -1
        Box(Modifier.size(44.dp).clip(CircleShape).pointerInput(index, enabled, drag) {
            if (enabled) detectVerticalDragGestures(
                onDragCancel = drag::reset,
                onDragEnd = {
                    val destination = drag.to
                    drag.reset()
                    if (destination >= 0 && destination != index) moveCurrent(destination)
                },
            ) { event, delta ->
                event.consume()
                drag.from = index
                drag.offset = (drag.offset + delta).coerceIn(-index * height.toFloat(), (count - 1 - index) * height.toFloat())
                drag.to = index + (drag.offset / height).roundToInt()
            }
        }.clickable(enabled) { move(index + direction) }, contentAlignment = Alignment.Center) {
            Icon((if (direction > 0) MiuixIcons.Symbol.ArrowDown else MiuixIcons.Symbol.ArrowUp).toImageVector(),
                stringResource(if (direction > 0) Res.string.chain_down else Res.string.chain_up),
                Modifier.size(20.dp), tint = colors.onSurfaceVariantSummary)
        }
        if (count > 2) Icon(MiuixIcons.Symbol.Delete.toImageVector(), stringResource(Res.string.common_delete),
            Modifier.size(44.dp).clip(CircleShape).clickable(enabled, onClick = remove).padding(12.dp),
            tint = colors.onSurfaceVariantSummary)
    }
}

@Composable
private fun HopPicker(doc: ChainDocument, draft: ProxyChain, index: Int, dismiss: () -> Unit, select: (ChainHop) -> Unit) {
    var query by remember { mutableStateOf("") }
    val available = remember(doc, draft.hops, index) {
        val taken = draft.hops.filterIndexed { i, _ -> i != index }.toSet()
        doc.choices.filter { it.hop !in taken && (index == 0 || it.type != "selector") }
    }
    val choices = remember(available, query) {
        val search = query.trim()
        if (search.isEmpty()) available else available.filter {
            it.runtimeTag.contains(search, true) || it.type.contains(search, true)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassTextField(value = query, onValueChange = { query = it }, colors = dialogTextFieldColors(), label = stringResource(Res.string.chain_search), singleLine = true,
            modifier = Modifier.fillMaxWidth())
        LazyColumn(Modifier.heightIn(max = 360.dp).weight(1f, fill = false)) {
            if (choices.isEmpty()) item { StatusMessage(stringResource(Res.string.policy_group_no_choices)) }
            items(choices) { option ->
                BasicComponent(title = option.hop.tag, summary = listOf(option.source, option.type.uppercase())
                    .filter(String::isNotBlank).joinToString(" · "), insideMargin = PaddingValues(vertical = 12.dp),
                    onClick = { select(option.hop) })
            }
        }
        AppDialogButton(stringResource(Res.string.common_cancel), dismiss, Modifier.fillMaxWidth())
    }
}
