package com.fanjv.netproxy.feature.catalog.presentation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    SmallTitle(text = text, modifier = modifier, insideMargin = PaddingValues(16.dp, 8.dp, 16.dp, 0.dp))
}
