package com.fanjv.netproxy.core.ui.component

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class ManagerWindowTest {
    @Test
    fun pageScaleChangesTheWidthAvailableForNavigation() {
        val size = IntSize(1200, 800)
        assertEquals(ManagerWindow.Expanded, Density(1f, fontScale = 1.5f).managerWindow(size))
        assertEquals(ManagerWindow.Medium, Density(1.25f).managerWindow(size))
        assertEquals(ManagerWindow.Compact, Density(2.5f).managerWindow(size))
    }

    @Test
    fun classifiesTheWindowInsteadOfItsPlatformOrOrientation() {
        assertEquals(ManagerWindow.Compact, classifyManagerWindow(0.dp, 0.dp))
        assertEquals(ManagerWindow.Compact, classifyManagerWindow(393.dp, 830.dp))
        assertEquals(ManagerWindow.Compact, classifyManagerWindow(600.dp, 720.dp))
        assertEquals(ManagerWindow.Medium, classifyManagerWindow(600.dp, 719.dp))
        assertEquals(ManagerWindow.Medium, classifyManagerWindow(840.dp, 1400.dp))
        assertEquals(ManagerWindow.Medium, classifyManagerWindow(1199.dp, 800.dp))
        assertEquals(ManagerWindow.Expanded, classifyManagerWindow(1200.dp, 800.dp))
    }
}
