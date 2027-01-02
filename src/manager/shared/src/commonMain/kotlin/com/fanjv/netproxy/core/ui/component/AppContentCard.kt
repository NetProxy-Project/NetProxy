package com.fanjv.netproxy.core.ui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.squircle.isSquircleEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

internal fun contentCardRadius(base: Dp = CardDefaults.CornerRadius) = base + 4.dp

@Composable
fun AppContentCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardDefaults.CornerRadius,
    insideMargin: PaddingValues = CardDefaults.InsideMargin,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val radius = contentCardRadius(cornerRadius)
    val glass = LocalGlassCards.current
    val surface = if (glass) GlassCardDefaults.color() else colorScheme.surfaceContainer
    val fill = if (selected) colorScheme.primary.copy(alpha = 0.14f).compositeOver(surface) else surface
    val rim = if (selected) colorScheme.primary.copy(alpha = 0.55f) else contentCardRim()
    Card(
        modifier = modifier.onSecondaryClick(onLongPress)
            .then(if (glass && !selected) Modifier else Modifier.contentCardBorder(radius, rim)),
        cornerRadius = radius,
        insideMargin = insideMargin,
        colors = CardDefaults.defaultColors(color = fill),
        pressFeedbackType = if (onClick != null || onLongPress != null) PressFeedbackType.Sink else PressFeedbackType.None,
        showIndication = true,
        onClick = onClick,
        onLongPress = onLongPress,
        content = content,
    )
}

@Composable
private fun contentCardRim(): Color = colorScheme.onSurface.copy(alpha = 0.09f)

// Card 在传入的 modifier 之后绘制不透明背景，描边必须在内容绘制后叠加。
@Composable
internal fun Modifier.contentCardBorder(
    radius: Dp,
    color: Color = contentCardRim(),
    width: Dp = 0.5.dp,
    first: Boolean = true,
    last: Boolean = true,
): Modifier {
    val smooth = isSquircleEnabled()
    return drawWithCache {
        val px = width.toPx()
        if (!first && !last) {
            val side = Size(px, size.height)
            return@drawWithCache onDrawWithContent {
                drawContent()
                drawRect(color, size = side)
                drawRect(color, Offset(size.width - px, 0f), side)
            }
        }
        // 分组相邻的边移到裁剪区外，不产生分隔线。
        val inset = px / 2
        val y = if (first) inset else -px
        val end = if (last) size.height - inset else size.height + px
        val corner = (radius.toPx() - inset).coerceAtLeast(0f)
        val top = if (first) corner else 0f
        val bottom = if (last) corner else 0f
        val stroke = Stroke(px)
        val path = Path().apply {
            addSquircleRect(size.width - px, end - y, top, top, bottom, bottom, squircleEnabled = smooth)
            translate(Offset(inset, y))
        }
        onDrawWithContent {
            drawContent()
            clipRect { drawPath(path, color, style = stroke) }
        }
    }
}
