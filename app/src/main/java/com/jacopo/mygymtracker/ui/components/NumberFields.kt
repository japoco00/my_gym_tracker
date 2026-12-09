package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.formatWeight
import com.jacopo.mygymtracker.domain.model.parseWeight
import com.jacopo.mygymtracker.ui.format.formatDuration
import kotlin.math.abs
import kotlin.math.roundToInt

/** Below this difference a typed value and the stored one are the same (absorbs kg/lb round trips). */
private const val SAME_VALUE_TOLERANCE = 1e-6

/** How a number field looks. Either way its label names it: on screen for a stepper, for accessibility in a cell. */
sealed interface NumberFieldStyle {
    /** A card with the label and ±step on top, then −, the number and +; Done drops focus. */
    data class Stepper(val shape: Shape) : NumberFieldStyle

    /** Just the number in a small tonal box, as a cell of a table row; Next moves on to the next cell. */
    data object Cell : NumberFieldStyle
}

@Composable
fun RepsField(
    reps: Int,
    onRepsChange: (Int) -> Unit,
    label: String,
    style: NumberFieldStyle,
    modifier: Modifier = Modifier,
) {
    NumberField(
        value = reps.toDouble(),
        onValueChange = { onRepsChange(it.roundToInt()) },
        format = { it.roundToInt().toString() },
        parse = { text -> text.trim().toIntOrNull()?.takeIf { it >= 0 }?.toDouble() },
        keyboardType = KeyboardType.Number,
        step = 1.0,
        label = label,
        style = style,
        modifier = modifier,
    )
}

/** Shows and edits [weightKg] in [unit]; always reports kilograms back. */
@Composable
fun WeightField(
    weightKg: Double,
    unit: WeightUnit,
    onWeightKgChange: (Double) -> Unit,
    label: String,
    style: NumberFieldStyle,
    modifier: Modifier = Modifier,
) {
    NumberField(
        value = unit.fromKg(weightKg),
        onValueChange = { onWeightKgChange(unit.toKg(it)) },
        format = ::formatWeight,
        parse = ::parseWeight,
        keyboardType = KeyboardType.Decimal,
        step = unit.step,
        label = label,
        style = style,
        modifier = modifier,
    )
}

/** Shows and edits [seconds] as `m:ss`; a plain number is read as seconds. Never goes below [min]. */
@Composable
fun DurationField(
    seconds: Int,
    onSecondsChange: (Int) -> Unit,
    label: String,
    style: NumberFieldStyle,
    modifier: Modifier = Modifier,
    min: Int = 0,
) {
    NumberField(
        value = seconds.toDouble(),
        onValueChange = { onSecondsChange(it.roundToInt()) },
        format = { formatDuration(it.toLong()) },
        parse = ::parseDuration,
        keyboardType = KeyboardType.Number,
        step = DURATION_STEP_SECONDS,
        label = label,
        style = style,
        modifier = modifier,
        min = min.toDouble(),
    )
}

private const val DURATION_STEP_SECONDS = 15.0

/**
 * Shows and edits an optional RPE, 6 to 10 in steps of 0.5, as "–" when not logged.
 * + on an empty field starts at 6 and − below 6 clears it; typed values off the scale are ignored.
 */
@Composable
fun RpeField(
    rpe: Double?,
    onRpeChange: (Double?) -> Unit,
    label: String,
    style: NumberFieldStyle,
    modifier: Modifier = Modifier,
) {
    // The stepper works on numbers: 0 stands for "not logged".
    NumberField(
        value = rpe ?: 0.0,
        onValueChange = { value ->
            onRpeChange(
                when {
                    value >= MIN_RPE -> value.coerceAtMost(MAX_RPE)
                    rpe == null && value > 0 -> MIN_RPE
                    else -> null
                },
            )
        },
        format = { if (it == 0.0) NO_RPE else formatWeight(it) },
        parse = ::parseRpe,
        keyboardType = KeyboardType.Decimal,
        step = RPE_STEP,
        label = label,
        style = style,
        modifier = modifier,
    )
}

private const val MIN_RPE = 6.0
private const val MAX_RPE = 10.0
private const val RPE_STEP = 0.5
private const val NO_RPE = "–"

/** Blank or "–" is no RPE (0); otherwise a value on the scale, rounded to the nearest step. */
private fun parseRpe(text: String): Double? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed == NO_RPE) return 0.0
    val rpe = parseWeight(trimmed)?.let { (it / RPE_STEP).roundToInt() * RPE_STEP } ?: return null
    return rpe.takeIf { it in MIN_RPE..MAX_RPE }
}

/** `90`, `1:30` and `0:01:30` are all 90 seconds; `null` for anything else. */
private fun parseDuration(text: String): Double? {
    val parts = text.trim().split(':').map { part -> part.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
    if (parts.size > 3) return null
    return parts.fold(0.0) { total, part -> total * 60 + part }
}

/**
 * Edits a number, laid out as [style] says; outlined while typing.
 *
 * Keeps the typed text locally, so partial input like `22.` or an empty field is not
 * overwritten while typing. Only valid numbers from [min] up are reported, so the `1` of a
 * `1:30` being typed doesn't count when [min] is higher; − stops at [min]. The text is replaced
 * when [value] changes from outside (e.g. the ± buttons) and tidied up when focus leaves.
 * Focusing selects the whole number, so typing replaces it.
 */
@Composable
private fun NumberField(
    value: Double,
    onValueChange: (Double) -> Unit,
    format: (Double) -> String,
    parse: (String) -> Double?,
    keyboardType: KeyboardType,
    step: Double,
    label: String,
    style: NumberFieldStyle,
    modifier: Modifier = Modifier,
    min: Double = 0.0,
) {
    var text by remember { mutableStateOf(format(value).toFieldValue()) }
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(value) {
        val typed = parse(text.text)
        if (typed == null || abs(typed - value) > SAME_VALUE_TOLERANCE) text = format(value).toFieldValue()
    }
    // After the tap that focused the field has placed the cursor, so this selection wins.
    LaunchedEffect(isFocused) {
        if (isFocused) text = text.copy(selection = TextRange(0, text.text.length))
    }
    val textField = @Composable { textStyle: TextStyle, fieldModifier: Modifier ->
        // shortcut: the value-based overload is deprecated since Foundation 1.13; moving to
        // TextFieldState needs UI tests first, since it changes when edits get reported.
        @Suppress("DEPRECATION")
        BasicTextField(
            value = text,
            onValueChange = { raw ->
                // Also called for cursor moves: only new text is worth reporting.
                val isNewText = raw.text != text.text
                text = raw
                if (isNewText) parse(raw.text)?.takeIf { it >= min }?.let(onValueChange)
            },
            singleLine = true,
            textStyle = textStyle.copy(
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum", // equal-width digits, so the number doesn't jiggle while stepping
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = if (style is NumberFieldStyle.Cell) ImeAction.Next else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            decorationBox = { innerTextField -> Box(contentAlignment = Alignment.Center) { innerTextField() } },
            modifier = fieldModifier.onFocusChanged {
                isFocused = it.isFocused
                if (!it.isFocused) text = format(value).toFieldValue()
            },
        )
    }

    when (style) {
        is NumberFieldStyle.Stepper -> StepperCard(
            label = label,
            step = format(step),
            shape = style.shape,
            isFocused = isFocused,
            onDecrease = { onValueChange((value - step).coerceAtLeast(min)) },
            canDecrease = value > min,
            onIncrease = { onValueChange(value + step) },
            modifier = modifier,
        ) {
            textField(
                MaterialTheme.typography.displaySmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                ),
                Modifier.weight(1f),
            )
        }
        NumberFieldStyle.Cell -> Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            // Inherited, so a table row can dim its cells.
            contentColor = LocalContentColor.current,
            border = focusBorder(isFocused),
            modifier = modifier,
        ) {
            textField(
                MaterialTheme.typography.titleMedium.copy(color = LocalContentColor.current),
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .semantics { contentDescription = label },
            )
        }
    }
}

/** A card with [label] and the ±[step] on top, then −, the [field] and +. */
@Composable
private fun StepperCard(
    label: String,
    step: String,
    shape: Shape,
    isFocused: Boolean,
    onDecrease: () -> Unit,
    canDecrease: Boolean,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
    field: @Composable RowScope.() -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = focusBorder(isFocused),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "±$step",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                StepButton(onClick = onDecrease, enabled = canDecrease) {
                    Icon(
                        painter = painterResource(R.drawable.ic_remove),
                        contentDescription = stringResource(R.string.set_decrease, label),
                    )
                }
                field()
                StepButton(onClick = onIncrease) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.set_increase, label),
                    )
                }
            }
        }
    }
}

@Composable
private fun focusBorder(isFocused: Boolean): BorderStroke? =
    if (isFocused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null

/** The text with the cursor at its end. */
private fun String.toFieldValue() = TextFieldValue(text = this, selection = TextRange(length))

/** A 56dp round tonal button that squares its corners while pressed. */
@Composable
private fun StepButton(onClick: () -> Unit, enabled: Boolean = true, icon: @Composable () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shapes = IconButtonDefaults.shapes(IconButtonDefaults.mediumRoundShape, IconButtonDefaults.mediumPressedShape),
        modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
        content = icon,
    )
}
