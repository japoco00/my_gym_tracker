package com.jacopo.mygymtracker.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** Space a tab screen leaves under its last row: the dock, its margin and a gap. */
val FloatingDockClearance = 96.dp

/** A tab's primary action, shown as the dock's "+". */
class DockAction(val label: String, val onClick: () -> Unit)

private val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val StandardAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)
private val DockElevation = 6.dp
private val ActionButtonSize = 64.dp
private val ActionButtonGap = 4.dp
private val ActionSlotWidth = ActionButtonGap + ActionButtonSize

/**
 * The tab bar as a floating pill, with the current tab's [action] attached as a "+" segment
 * that slides out from under the bar's right end.
 * Off spec: M3 has no floating navigation bar, so this wraps a [ShortNavigationBar] with icons only.
 * Fixed, equal slots on both sides keep the bar still on every tab, with or without the "+".
 * Trade-off: on screens under 440dp the bar is narrower on every tab (192dp at 360dp).
 */
@Composable
fun FloatingDock(action: DockAction?, modifier: Modifier = Modifier, items: @Composable () -> Unit) {
    // Keeps the label while the "+" animates away.
    var shownAction by remember { mutableStateOf(action) }
    if (action != null) shownAction = action
    val hasAction = action != null
    val motion = MaterialTheme.motionScheme
    val corner by animateDpAsState(
        targetValue = if (hasAction) 8.dp else 32.dp,
        animationSpec = if (hasAction) motion.defaultSpatialSpec() else tween(300, delayMillis = 100, easing = Standard),
    )
    val barShape = RoundedCornerShape(topStart = 32.dp, topEnd = corner, bottomEnd = corner, bottomStart = 32.dp)
    Row(modifier = modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(modifier = Modifier.width(ActionSlotWidth))
        ShortNavigationBar(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 272.dp)
                // Drawn over the "+", so the "+" comes out from under it.
                .zIndex(1f)
                .shadow(DockElevation, barShape),
            windowInsets = WindowInsets(0),
            content = items,
        )
        Box(modifier = Modifier.width(ActionSlotWidth)) {
            androidx.compose.animation.AnimatedVisibility(
                visible = hasAction,
                enter = slideInHorizontally(motion.defaultSpatialSpec()) { -it } +
                    fadeIn(motion.defaultEffectsSpec()),
                exit = fadeOut(tween(100, easing = LinearEasing)) +
                    scaleOut(tween(150, easing = StandardAccelerate), targetScale = 0.6f),
            ) {
                FloatingActionButton(
                    onClick = { action?.onClick() },
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 32.dp, bottomEnd = 32.dp, bottomStart = 8.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = ActionButtonGap)
                        .size(ActionButtonSize),
                ) {
                    Icon(Icons.Default.Add, contentDescription = shownAction?.label)
                }
            }
        }
    }
}
