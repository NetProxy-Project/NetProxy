package com.fanjv.netproxy.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTitleDefaults
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

class CardItem(
    val key: String,
    val content: @Composable ColumnScope.() -> Unit,
)

@Composable
private fun Modifier.segmentSurface(first: Boolean, last: Boolean): Modifier {
    val glass = LocalGlassCards.current
    val fill = if (glass) GlassCardDefaults.color() else MiuixTheme.colorScheme.surfaceContainer
    val radius = if (glass) GlassCardDefaults.CornerRadius else contentCardRadius()
    val top = if (first) radius else 0.dp
    val bottom = if (last) radius else 0.dp
    val border = if (glass) this else contentCardBorder(radius, first = first, last = last)
    // 仅对不透明底色补齐缩放时可能出现的像素缝隙。
    val surface = if (last || fill.alpha != 1f) border else border.drawBehind {
        if (size.height <= 0f) return@drawBehind
        val y = (size.height - 2f).coerceAtLeast(0f)
        drawRect(fill, Offset(0f, y), Size(size.width, size.height - y + 2f))
    }
    return if (first || last) surface.squircleSurface(fill, top, top, bottom, bottom) else surface.background(fill)
}

fun LazyListScope.groupedCardItems(
    keyPrefix: String,
    items: List<CardItem>,
    outerTopPadding: Dp = 0.dp,
    outerBottomPadding: Dp = 0.dp,
    outerHorizontalPadding: Dp = 0.dp,
    insidePadding: PaddingValues = PaddingValues(0.dp),
) = groupedCardRows(
    items.size, { "$keyPrefix:${items[it].key}" },
    outerTopPadding, outerBottomPadding, outerHorizontalPadding, insidePadding,
) { index -> items[index].content(this) }

internal fun LazyListScope.groupedCardRows(
    count: Int, key: (Int) -> String,
    outerTopPadding: Dp = 0.dp,
    outerBottomPadding: Dp = 0.dp,
    outerHorizontalPadding: Dp = 0.dp,
    insidePadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.(Int) -> Unit,
) {
    val lastIndex = count - 1
    items(count, key = key, contentType = { "card_segment" }) { index ->
        CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurfaceContainer) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .padding(
                        start = outerHorizontalPadding,
                        end = outerHorizontalPadding,
                        top = if (index == 0) outerTopPadding else 0.dp,
                        bottom = if (index == lastIndex) outerBottomPadding else 0.dp,
                    )
                    .segmentSurface(index == 0, index == lastIndex)
                    .padding(insidePadding),
            ) { content(index) }
        }
    }
}

val firstSectionTitleTopPadding = SmallTitleDefaults.InsideMargin.calculateTopPadding()

fun LazyListScope.groupedCardSection(
    keyPrefix: String,
    title: @Composable () -> String,
    items: List<CardItem>,
    titleTopPadding: Dp = 20.dp,
    outerBottomPadding: Dp = 0.dp,
) {
    cardSectionTitle(keyPrefix, title, titleTopPadding)
    groupedCardItems(keyPrefix, items, outerBottomPadding = outerBottomPadding)
}

internal fun LazyListScope.cardSectionTitle(
    keyPrefix: String, title: @Composable () -> String, titleTopPadding: Dp = 20.dp,
) {
    item(key = "$keyPrefix:title", contentType = "section_title") {
        SmallTitle(
            text = title(),
            insideMargin = PaddingValues(
                start = 14.dp,
                top = titleTopPadding,
                end = 14.dp,
                bottom = 8.dp,
            ),
        )
    }
}
