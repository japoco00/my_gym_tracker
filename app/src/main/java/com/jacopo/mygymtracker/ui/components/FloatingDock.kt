package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp

/** Space a tab screen leaves under its last row: the dock, its margin and a gap. */
val FloatingDockClearance = 96.dp

private val DockElevation = 6.dp

/**
 * The tab bar as a floating pill.
 * Off spec: M3 has no floating navigation bar, so this wraps a [ShortNavigationBar] with icons only.
 */
@Composable
fun FloatingDock(modifier: Modifier = Modifier, items: @Composable () -> Unit) {
    ShortNavigationBar(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 272.dp)
            .shadow(DockElevation, RoundedCornerShape(32.dp)),
        windowInsets = WindowInsets(0),
        content = items,
    )
}
