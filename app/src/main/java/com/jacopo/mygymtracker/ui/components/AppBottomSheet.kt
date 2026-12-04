package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Material 3's own swipe thresholds, which its `rememberBottomSheetState` doesn't let us change. */
private val DefaultPositionalThreshold = 56.dp
private val DefaultVelocityThreshold = 125.dp

/**
 * The app's modal bottom sheet: it opens fully expanded, never half-way. [content] gets
 * `hideThen`, which slides the sheet away before running an action such as a save.
 * The sheet settles closed once dragged down by [positionalThreshold] or flung faster than [velocityThreshold] per second.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    positionalThreshold: Dp = DefaultPositionalThreshold,
    velocityThreshold: Dp = DefaultVelocityThreshold,
    content: @Composable ColumnScope.(hideThen: (action: () -> Unit) -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    val positionalThresholdPx = { with(density) { positionalThreshold.toPx() } }
    val velocityThresholdPx = { with(density) { velocityThreshold.toPx() } }
    val sheetState = rememberSaveable(
        saver = SheetState.Saver(enabledValues, positionalThresholdPx, velocityThresholdPx) { true },
    ) {
        SheetState(enabledValues, positionalThresholdPx, velocityThresholdPx, SheetValue.Hidden)
    }
    val scope = rememberCoroutineScope()
    val hideThen: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }
    // A field left focused behind the sheet gets the keyboard back when the sheet closes.
    // Must run out here: inside the sheet, the focus manager is the sheet window's own.
    val screenFocusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { screenFocusManager.clearFocus() }
    ModalBottomSheet(sheetState = sheetState, onDismissRequest = onDismissRequest) {
        content(hideThen)
    }
}
