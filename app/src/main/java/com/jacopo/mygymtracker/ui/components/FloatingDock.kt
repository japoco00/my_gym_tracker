package com.jacopo.mygymtracker.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Space a tab screen leaves under its last row: the dock, its margin and a gap. */
val FloatingDockClearance = 96.dp

private val DockElevation = 6.dp

// M3 active indicator size for a top-icon navigation item.
private val GliderWidth = 56.dp
private val GliderHeight = 32.dp

/** One tab in a [FloatingDock]: its icon, and the label read out for it. */
@Immutable
data class DockItem(@param:DrawableRes val iconRes: Int, @param:StringRes val labelRes: Int)

/**
 * The tab bar as a floating pill.
 * Off spec: M3 has no floating navigation bar, so this wraps a [ShortNavigationBar] with icons only.
 *
 * Draws one shared indicator that stretches from the [selectedIndex] it leaves to the one it
 * reaches: the leading edge springs fast, the trailing edge catches up slowly.
 */
@Composable
fun FloatingDock(
    items: List<DockItem>,
    selectedIndex: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = ShortNavigationBarDefaults.containerColor
    val gliderColor = ShortNavigationBarItemDefaults.colors().selectedIndicatorColor
    // The dock draws the indicator itself, so the items hide their own.
    val itemColors = ShortNavigationBarItemDefaults.colors(selectedIndicatorColor = Color.Transparent)
    val fast = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val slow = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    // Slot indices of the glider's two edges; equal at rest.
    val start = remember { Animatable(selectedIndex.toFloat()) }
    val end = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        val target = selectedIndex.toFloat()
        val forward = target > start.targetValue
        launch { start.animateTo(target, if (forward) slow else fast) }
        launch { end.animateTo(target, if (forward) fast else slow) }
    }
    ShortNavigationBar(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 272.dp)
            .shadow(DockElevation, RoundedCornerShape(32.dp))
            .drawBehind {
                drawRect(containerColor)
                // The bar gives every item an equal slot.
                val slot = (size.width.toInt() / items.size).toFloat()
                fun centre(index: Float): Float {
                    val x = (index + 0.5f) * slot
                    return if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
                }
                val a = centre(start.value)
                val b = centre(end.value)
                val halfWidth = GliderWidth.toPx() / 2
                val height = GliderHeight.toPx()
                val left = minOf(a, b) - halfWidth
                drawRoundRect(
                    color = gliderColor,
                    topLeft = Offset(left, (size.height - height) / 2),
                    size = Size(maxOf(a, b) + halfWidth - left, height),
                    cornerRadius = CornerRadius(height / 2),
                )
            },
        containerColor = Color.Transparent,
        windowInsets = WindowInsets(0),
    ) {
        items.forEachIndexed { index, item ->
            ShortNavigationBarItem(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                icon = { Icon(painterResource(item.iconRes), contentDescription = stringResource(item.labelRes)) },
                label = null,
                colors = itemColors,
            )
        }
    }
}
