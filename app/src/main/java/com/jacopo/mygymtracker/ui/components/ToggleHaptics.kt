package com.jacopo.mygymtracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** [onCheckedChange] that first ticks like a switch: [HapticFeedbackType.ToggleOn] or [HapticFeedbackType.ToggleOff]. */
@Composable
fun withToggleHaptics(onCheckedChange: (Boolean) -> Unit): (Boolean) -> Unit {
    val haptics = LocalHapticFeedback.current
    return { checked ->
        haptics.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onCheckedChange(checked)
    }
}
