package com.jacopo.mygymtracker.ui.exercises

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.ui.components.AppBottomSheet
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.GymVisualCredit
import com.jacopo.mygymtracker.ui.components.LibraryThumbnail
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.theme.AppTheme

// A read-only sheet that closes on a short pull, below the 56 dp / 125 dp per second Material 3 uses for the editors.
private val HowToPositionalThreshold = 32.dp
private val HowToVelocityThreshold = 60.dp
private val HowToLoadingHeight = 360.dp

/** How to do the library exercise [libraryId]: its demo, the muscles it works and the steps. */
@Composable
fun ExerciseHowToSheet(libraryId: String, onDismiss: () -> Unit) {
    val viewModel: ExerciseHowToViewModel = viewModel(
        key = "how-to-$libraryId",
        factory = ExerciseHowToViewModel.factory(libraryId),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AppBottomSheet(
        onDismissRequest = onDismiss,
        positionalThreshold = HowToPositionalThreshold,
        velocityThreshold = HowToVelocityThreshold,
    ) {
        val entry = uiState.entry
        when {
            // Holds the room the content will take, so the sheet doesn't jump taller once the library has parsed.
            uiState.isLoading -> Spacer(Modifier.height(HowToLoadingHeight))
            entry == null -> EmptyStateText(
                text = stringResource(R.string.how_to_missing),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            )
            else -> ExerciseHowToContent(entry)
        }
    }
}

/** The "How to" item of an exercise's overflow menu: it [close]s the menu, then shows the sheet with [onClick]. */
@Composable
fun HowToMenuItem(close: () -> Unit, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.how_to)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Info, contentDescription = null) },
        onClick = {
            close()
            onClick()
        },
    )
}

/**
 * The title and demo stay put; only the muscles and steps scroll. A drag that starts on the fixed part moves the sheet
 * directly, like one on the handle, instead of going through a scroll container first.
 */
@Composable
private fun ExerciseHowToContent(entry: LibraryExercise) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    ) {
        Column {
            Text(text = entry.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = entry.category.label(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // The still shows at once and stays when offline; the animated demo covers it once loaded.
            // Its own layer keeps every GIF frame from redrawing the sheet around it, and no crossfade means no
            // extra animation running while the sheet is dragged.
            Box(modifier = Modifier.size(220.dp).graphicsLayer().clip(MaterialTheme.shapes.large)) {
                LibraryThumbnail(entry = entry, modifier = Modifier.matchParentSize())
                AsyncImage(
                    model = ImageRequest.Builder(LocalPlatformContext.current)
                        .data(entry.gifUrl)
                        .crossfade(false)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                )
            }
            GymVisualCredit()
        }
        // The sheet is the thing that gets pulled at the top, so the scroll area doesn't stretch there.
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            ) {
                Column {
                    HowToTitle(stringResource(R.string.how_to_muscles))
                    Text(
                        text = stringResource(R.string.how_to_target, entry.target),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (entry.secondary.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.how_to_secondary, entry.secondary.joinToString(", ")),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HowToTitle(stringResource(R.string.how_to_steps))
                    entry.steps.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.widthIn(min = 16.dp),
                            )
                            Text(text = step, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HowToTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Preview(showBackground = true)
@Composable
private fun ExerciseHowToContentPreview() {
    AppTheme {
        Surface {
            ExerciseHowToContent(
                LibraryExercise(
                    id = "0001",
                    name = "3/4 Sit Up",
                    aliases = emptyList(),
                    category = Category.CORE,
                    trackingType = TrackingType.REPS,
                    isBarbell = false,
                    target = "Abs",
                    secondary = listOf("Hip Flexors", "Lower Back"),
                    steps = listOf(
                        "Lie flat on your back with your knees bent and feet flat on the ground.",
                        "Engaging your abs, slowly lift your upper body off the ground.",
                        "Slowly lower your upper body back down to the starting position.",
                    ),
                    gifUrl = "",
                ),
            )
        }
    }
}
