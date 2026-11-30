package com.jacopo.mygymtracker.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.ui.theme.seedColorScheme
import com.materialkolor.hct.Hct
import com.materialkolor.ktx.toColor

/** The app's purple, then hues spread around the wheel. */
private val PRESET_SEEDS: List<Int> =
    listOf(UserSettings.DEFAULT_SEED_COLOR) + listOf(25.0, 60.0, 100.0, 145.0, 195.0, 255.0, 345.0).map(::seedOfHue)

/** The slider's rainbow, one stop every 30°. */
private val HUE_TRACK = Brush.horizontalGradient((0..360 step 30).map { Hct.from(it.toDouble(), 48.0, 60.0).toColor() })

// Only the hue reaches the palette; a mid tone just makes the stored seed look like it.
private fun seedOfHue(hue: Double): Int = Hct.from(hue, 48.0, 50.0).toInt()

/**
 * Picks the seed the palette grows from: a preset, or any hue on the slider.
 * The dialog wears the palette it would make; nothing is saved until Save.
 */
@Composable
fun SeedColorDialog(initialSeed: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var seed by rememberSaveable { mutableIntStateOf(initialSeed) }
    // The theme around the dialog, which the settings can force light or dark whatever the system says.
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val scheme = remember(seed, isDark) { seedColorScheme(Color(seed), isDark) }
    MaterialExpressiveTheme(colorScheme = scheme) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(text = stringResource(R.string.settings_seed_color)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    PresetSwatches(selected = seed, isDark = isDark, onSelect = { seed = it })
                    HueSlider(hue = Hct.fromInt(seed).hue.toFloat(), onHueChange = { seed = seedOfHue(it.toDouble()) })
                }
            },
            confirmButton = {
                TextButton(onClick = { onSave(seed) }) { Text(text = stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** A circle split like the system's style picker: [scheme]'s primary on top, secondary and tertiary below. */
@Composable
fun ColorSwatch(scheme: ColorScheme, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawArc(color = scheme.primary, startAngle = 180f, sweepAngle = 180f, useCenter = true)
        drawArc(color = scheme.secondary, startAngle = 90f, sweepAngle = 90f, useCenter = true)
        drawArc(color = scheme.tertiary, startAngle = 0f, sweepAngle = 90f, useCenter = true)
    }
}

@Composable
private fun PresetSwatches(selected: Int, isDark: Boolean, onSelect: (Int) -> Unit) {
    val schemes = remember(isDark) { PRESET_SEEDS.map { seedColorScheme(Color(it), isDark) } }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PRESET_SEEDS.forEachIndexed { index, preset ->
            val isSelected = preset == selected
            val description = stringResource(R.string.seed_color_preset, index + 1)
            ColorSwatch(
                scheme = schemes[index],
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(preset) })
                    .semantics { contentDescription = description }
                    // A ring around the chosen one, with a gap before the swatch.
                    .then(
                        if (isSelected) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(6.dp)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HueSlider(hue: Float, onHueChange: (Float) -> Unit) {
    val description = stringResource(R.string.seed_color_hue)
    val state = rememberSliderState(value = hue, trackRange = 0f..360f)
    // The seed owns the hue: a tapped preset moves the thumb too.
    state.value = hue
    Slider(
        state = state,
        onValueChange = onHueChange,
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(CircleShape)
                    .background(HUE_TRACK),
            )
        },
        modifier = Modifier.semantics { contentDescription = description },
    )
}
