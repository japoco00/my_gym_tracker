package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.LibraryExercise

/**
 * The still of a library entry, cropped to the size [modifier] gives it. It's decorative: the entry's name is always
 * next to it. Every build bundles the stills (the `downloadLibraryThumbs` task in `app/build.gradle.kts`); the
 * equipment glyph underneath shows while a still loads and stays if it can't, so the tile is never a blank square.
 */
@Composable
fun LibraryThumbnail(entry: LibraryExercise, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        EquipmentGlyph(isBarbell = entry.isBarbell, modifier = Modifier.fillMaxSize(0.5f))
        AsyncImage(
            model = "file:///android_asset/exdb/thumbs/${entry.id}.jpg",
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/**
 * A 40 dp slot for a row: the still of [entry], or a bare barbell or dumbbell glyph, by [isBarbell], for an exercise
 * that isn't from the library.
 */
@Composable
fun ExerciseThumbnail(entry: LibraryExercise?, isBarbell: Boolean, modifier: Modifier = Modifier) {
    if (entry != null) {
        LibraryThumbnail(entry = entry, modifier = modifier.size(40.dp))
    } else {
        Box(contentAlignment = Alignment.Center, modifier = modifier.size(40.dp)) {
            EquipmentGlyph(isBarbell = isBarbell, modifier = Modifier.size(24.dp))
        }
    }
}

/** Plates on a bar for a barbell exercise, a dumbbell for the rest. */
@Composable
private fun EquipmentGlyph(isBarbell: Boolean, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(if (isBarbell) R.drawable.ic_barbell else R.drawable.ic_fitness_center),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** The credit Gym visual's terms require wherever its pictures are shown. */
@Composable
fun GymVisualCredit(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.library_media_credit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
