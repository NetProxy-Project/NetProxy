package com.fanjv.netproxy.core.ui.component

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.fanjv.netproxy.shared.resources.Res
import com.fanjv.netproxy.shared.resources.common_cancel
import com.fanjv.netproxy.shared.resources.common_confirm
import com.fanjv.netproxy.shared.resources.save_text
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextFieldColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import top.yukonga.miuix.kmp.utils.overScrollVertical

internal val LocalBarBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }
val LocalManagerBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }
internal val LocalGlassCards = staticCompositionLocalOf { false }

enum class DialogActionRole { Normal, Primary, Destructive }

@Composable
internal fun FieldError(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = textStyles.footnote1, color = colorScheme.error)
}

@Composable
fun dialogTextFieldColors(isError: Boolean = false): TextFieldColors {
    return GlassTextFieldDefaults.textFieldColors(
        borderColor = if (isError) colorScheme.error else colorScheme.primary,
    )
}

@Composable
fun AppDialogButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, role: DialogActionRole = DialogActionRole.Normal,
) {
    GlassDialogButton(
        onClick, modifier, enabled = enabled,
        role = when (role) {
            DialogActionRole.Normal -> GlassDialogButtonRole.Normal
            DialogActionRole.Primary -> GlassDialogButtonRole.Primary
            DialogActionRole.Destructive -> GlassDialogButtonRole.Destructive
        },
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, style = textStyles.button, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun AppDialogActions(
    onCancel: () -> Unit,
    confirm: String = stringResource(Res.string.common_confirm),
    enabled: Boolean = true,
    role: DialogActionRole = DialogActionRole.Primary,
    modifier: Modifier = Modifier,
    cancelEnabled: Boolean = true,
    cancel: String = stringResource(Res.string.common_cancel),
    onConfirm: () -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppDialogButton(cancel, onCancel, Modifier.weight(1f), enabled = cancelEnabled)
        AppDialogButton(confirm, onConfirm, Modifier.weight(1f), enabled, role)
    }
}

@Composable
internal fun FormContent(actions: @Composable () -> Unit, fields: @Composable () -> Unit) {
    val spacing = Arrangement.spacedBy(12.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = spacing) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
            fields()
        }
        actions()
    }
}

// 选中项清空后，保留退场动画所需的内容，不延长业务操作的生命周期。
@Composable
internal fun <T : Any> RetainedOverlay(value: T?, content: @Composable (T, Boolean, () -> Unit) -> Unit) {
    var last by remember { mutableStateOf<T?>(null) }
    val current by rememberUpdatedState(value)
    val item = value ?: last ?: return
    if (value != null) SideEffect { last = value }
    content(item, value != null) { if (current == null) last = null }
}

private fun Modifier.overlayFocus(show: Boolean, dismiss: (() -> Unit)?): Modifier =
    onKeyEvent {
        if (it.key != Key.Escape || dismiss == null) false else {
            if (show && it.type == KeyEventType.KeyUp) dismiss()
            true
        }
    }.focusGroup()

fun Modifier.appBarOverscroll(scroll: ScrollBehavior) =
    overScrollVertical(onOffsetChanged = { scroll.state.overscrollOffset = it })

@Composable
fun AppDropdown(
    title: String, items: List<String>, selectedIndex: Int,
    modifier: Modifier = Modifier, enabled: Boolean = true, startAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(), summary: String? = null,
    onSelectedIndexChange: (Int) -> Unit,
) {
    GlassDropdownPreference(title = title, titleColor = titleColor, summary = summary, items = items, selectedIndex = selectedIndex,
        enabled = enabled, modifier = modifier, startAction = startAction, insideMargin = insideMargin,
        backdrop = glassBackdrop(LocalManagerBackdrop.current), onSelectedIndexChange = onSelectedIndexChange)
}

@Composable
fun AppBarButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    // GlassIconButton 不提供 enabled，保留点击保护和无障碍禁用语义。
    GlassIconButton(
        onClick = { if (enabled) onClick() },
        backdrop = glassBackdrop(LocalBarBackdrop.current),
        modifier = if (enabled) Modifier else Modifier.alpha(0.38f).semantics { disabled() },
        content = content,
    )
}

@Composable
internal fun AppBarSaveButton(enabled: Boolean, onSave: () -> Unit) {
    AppBarButton(onClick = onSave, enabled = enabled) {
        Icon(MiuixIcons.Symbol.Ok.toImageVector(), stringResource(Res.string.save_text), tint = colorScheme.onSurface)
    }
}

@Composable
internal fun AppBarSavingIndicator() {
    GlassIconButton(onClick = {}, modifier = Modifier.semantics { disabled() }) {
        InfiniteProgressIndicator(Modifier.size(20.dp))
    }
}

@Composable
private fun BarActions(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.windowControls(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun AppTopAppBar(
    title: String, modifier: Modifier = Modifier, compact: Boolean = false,
    contentModifier: Modifier = Modifier,
    subtitle: String = "", scrollBehavior: ScrollBehavior? = null,
    navigationIcon: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {},
    showAlternateActions: Boolean = false, alternateActions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    isContentScrolled: () -> Boolean = { false },
    titleAlpha: () -> Float = { 1f },
) {
    val backdrop = glassBackdrop(LocalBarBackdrop.current)
    val primaryTitleAlpha = LocalPrimaryTitleAlpha.current
    val expandable = !compact && LocalManagerWindow.current == ManagerWindow.Compact
    val state = scrollBehavior?.state
    // 列表变短或直接跳转不会抵消累计滚动量，按钮只跟随实际位置和标题折叠。
    val scrolled by remember(state, expandable, isContentScrolled) {
        derivedStateOf { isContentScrolled() || (expandable && (state?.heightOffset ?: 0f) < -1f) }
    }
    val chrome = LocalWindowChrome.current
    GlassTopAppBar(
        title = title, isContentScrolled = scrolled, modifier = modifier, contentModifier = contentModifier,
        expandable = expandable,
        backdrop = backdrop,
        largeTitle = if (expandable) title else "",
        subtitle = subtitle, scrollBehavior = scrollBehavior, titleAlpha = { titleAlpha() * primaryTitleAlpha() },
        progressiveBlur = backdrop != null,
        navigationIcon = { if (chrome == null) navigationIcon() else Box(chrome.buttons()) { navigationIcon() } },
        actions = { BarActions(actions) },
        showAlternateButtons = showAlternateActions,
        alternateActions = { BarActions(alternateActions) },
        bottomContent = { CompositionLocalProvider(LocalTabsScrolled provides scrolled, content = bottomContent) })
}

@Composable
fun AppDialog(
    show: Boolean, title: String? = null, summary: String? = null,
    onDismissRequest: (() -> Unit)? = null, onDismissFinished: (() -> Unit)? = null,
    insideMargin: DpSize? = null, content: @Composable () -> Unit,
) {
    GlassDialog(onDismissRequest = { onDismissRequest?.invoke() }, show = show,
        backdrop = glassBackdrop(LocalManagerBackdrop.current), title = title, summary = summary,
        modifier = Modifier.overlayFocus(show, onDismissRequest),
        onDismissFinished = onDismissFinished, insideMargin = insideMargin ?: DialogDefaults.insideMargin,
    ) {
        CompositionLocalProvider(LocalGlassCards provides true, content = content)
    }
}

@Composable
fun AppBottomSheet(
    show: Boolean, title: String? = null, onDismissRequest: () -> Unit,
    allowDismiss: Boolean = true, onDismissFinished: (() -> Unit)? = null,
    startAction: (@Composable () -> Unit)? = null, endAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    GlassBottomSheet(
        onDismissRequest = onDismissRequest,
        show = show,
        backdrop = glassBackdrop(LocalManagerBackdrop.current),
        title = title,
        allowDismiss = allowDismiss,
        onDismissFinished = onDismissFinished,
        startAction = startAction,
        endAction = endAction,
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.tappableElement.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        ),
    ) {
        // 玻璃延伸至手势栏，控件留在安全区内。
        Box(Modifier.navigationBarsPadding().overlayFocus(show, onDismissRequest.takeIf { allowDismiss })) {
            CompositionLocalProvider(LocalGlassCards provides true, content = content)
        }
    }
}

@Composable
fun AppSheetMoreMenu(entry: DropdownEntry, description: String) {
    val expanded = remember { mutableStateOf(false) }
    val anchor = rememberGlassPopupAnchor()
    val icon = MiuixIcons.Symbol.More.toImageVector()
    val backdrop = glassBackdrop(LocalManagerBackdrop.current)
    GlassIconButton(
        onClick = { expanded.value = !expanded.value },
        modifier = Modifier.glassPopupAnchor(anchor, GlassTopAppBarDefaults.ButtonSize / 2, floating = true),
    ) {
        Icon(icon, description, Modifier.glassPopupAnchorContent(anchor), tint = colorScheme.onSurface)
    }
    // 在弹窗外承载菜单，避免被标题按钮的尺寸裁剪。
    PopupLayout(visible = expanded, enableWindowDim = false, enableBackHandler = false) {
        Box(Modifier.fillMaxSize()) {
            GlassIconDropdownMenu(
                show = expanded.value, onDismissRequest = { expanded.value = false }, anchor = anchor,
                anchorContent = { Icon(icon, null, tint = colorScheme.onSurface) },
                entry = entry, backdrop = backdrop,
            )
        }
    }
}

@Composable
fun ManagerMenu(
    entries: List<DropdownEntry>,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector = MiuixIcons.Symbol.More.toImageVector(),
    page: @Composable (@Composable () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val anchor = rememberGlassPopupAnchor()
    val scene = if (platformSupportsGlassBlur()) rememberBlurBackdrop() else null
    Box(Modifier.fillMaxSize()) {
        // 采样只包含页面和锚点，不包含浮层本身。
        Box(Modifier.fillMaxSize().then(if (scene == null) Modifier else Modifier.layerBackdrop(scene))) {
            page {
                GlassIconButton(onClick = { expanded = !expanded },
                    modifier = Modifier.glassPopupAnchor(anchor, GlassTopAppBarDefaults.ButtonSize / 2, floating = true)) {
                    Icon(icon, description, Modifier.glassPopupAnchorContent(anchor), tint = colorScheme.onSurface)
                }
            }
        }
        GlassIconDropdownMenu(show = expanded, onDismissRequest = { expanded = false }, anchor = anchor,
            anchorContent = { Icon(icon, null, tint = colorScheme.onSurface) },
            entries = entries, backdrop = glassBackdrop(scene),
            collapseOnSelection = true)
    }
}

internal fun glassBackdrop(backdrop: LayerBackdrop?): LayerBackdrop? = backdrop?.takeIf { platformSupportsGlassBlur() }

internal expect fun platformSupportsGlassBlur(): Boolean

internal val LocalTabsScrolled = compositionLocalOf { false }

@Composable
internal fun AppTabs(tabs: List<String>, index: Int, modifier: Modifier = Modifier, select: (Int) -> Unit) {
    val backdrop = glassBackdrop(LocalBarBackdrop.current)
    GlassSegmentedTabRow(
        tabs = tabs, selectedIndex = index, onSelect = select, modifier = modifier.fillMaxWidth(),
        backdrop = backdrop ?: rememberLayerBackdrop(),
        surfaceAlpha = if (backdrop != null && LocalTabsScrolled.current) 1f else 0f,
        shadow = null,
    )
}
