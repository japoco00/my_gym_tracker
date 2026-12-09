package com.jacopo.mygymtracker.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.supersetLetters
import com.jacopo.mygymtracker.ui.theme.AppTheme

private val SupersetBarWidth = 4.dp

/** Clear of the set markers, which start 16dp in. */
private val SupersetBarInset = 6.dp

/**
 * Lets the user pick the exercise to do in a superset with [exerciseKey], among the other [exercises].
 * One already in a superset shows its label, as [exerciseKey] would join it.
 */
@Composable
fun SupersetPickerSheet(
    exercises: List<ExerciseUiState>,
    exerciseKey: String,
    onPick: (withKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) { hideThen ->
        SupersetPickerContent(
            exercises = exercises,
            exerciseKey = exerciseKey,
            onPick = { withKey -> hideThen { onPick(withKey) } },
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** The ⋮ menu item that opens the [SupersetPickerSheet]; [close] closes the menu first. */
@Composable
fun SupersetWithMenuItem(close: () -> Unit, onClick: () -> Unit) {
    SupersetMenuItem(text = R.string.superset_with, icon = R.drawable.ic_link, close = close, onClick = onClick)
}

/** The ⋮ menu item that takes an exercise out of its superset; [close] closes the menu first. */
@Composable
fun RemoveFromSupersetMenuItem(close: () -> Unit, onClick: () -> Unit) {
    SupersetMenuItem(text = R.string.superset_remove, icon = R.drawable.ic_link_off, close = close, onClick = onClick)
}

/** Tells supersets apart: A, B and C get the theme's primary, tertiary and secondary colours, then round again. */
@Composable
@ReadOnlyComposable
fun supersetColor(letter: Char): Color {
    val colors = MaterialTheme.colorScheme
    return when ((letter - 'A') % 3) {
        0 -> colors.primary
        1 -> colors.tertiary
        else -> colors.secondary
    }
}

/** Marks an exercise of a superset with a bar of its [color] along the start edge; none when [color] is null. */
fun Modifier.supersetBar(color: Color?): Modifier =
    if (color == null) {
        this
    } else {
        drawBehind {
            val width = SupersetBarWidth.toPx()
            val inset = SupersetBarInset.toPx()
            val x = if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset - width
            drawRoundRect(
                color = color,
                topLeft = Offset(x, 0f),
                size = Size(width, size.height),
                cornerRadius = CornerRadius(width / 2),
            )
        }
    }

@Composable
private fun SupersetMenuItem(@StringRes text: Int, @DrawableRes icon: Int, close: () -> Unit, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(text)) },
        leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null) },
        onClick = {
            close()
            onClick()
        },
    )
}

@Composable
private fun SupersetPickerContent(
    exercises: List<ExerciseUiState>,
    exerciseKey: String,
    onPick: (withKey: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val exerciseName = exercises.find { it.key == exerciseKey }?.exercise?.name ?: return
    val letters = exercises.map { it.key }.zip(exercises.map { it.supersetId }.supersetLetters()).toMap()
    Column(modifier = modifier.padding(bottom = 24.dp)) {
        Text(
            text = stringResource(R.string.superset_picker_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Text(
            text = stringResource(R.string.superset_picker_hint, exerciseName),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            segmentedItems(items = exercises.supersetCandidates(exerciseKey), key = { it.key }) { candidate, shapes ->
                val letter = letters[candidate.key]
                SegmentedListItem(
                    onClick = { onPick(candidate.key) },
                    shapes = shapes,
                    supportingContent = letter?.let {
                        { Text(text = stringResource(R.string.superset_label, it.toString()), color = supersetColor(it)) }
                    },
                ) {
                    Text(text = candidate.exercise.name)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SupersetPickerContentPreview() {
    val exercises = listOf(
        ExerciseUiState(exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)),
        ExerciseUiState(exercise = Exercise(id = 2, name = "Barbell Row", category = Category.BACK), supersetId = 1),
        ExerciseUiState(exercise = Exercise(id = 3, name = "Biceps Curl", category = Category.BICEPS), supersetId = 1),
        ExerciseUiState(exercise = Exercise(id = 4, name = "Triceps Pushdown", category = Category.TRICEPS)),
    )
    AppTheme {
        Surface {
            SupersetPickerContent(exercises = exercises, exerciseKey = exercises.first().key, onPick = {})
        }
    }
}
