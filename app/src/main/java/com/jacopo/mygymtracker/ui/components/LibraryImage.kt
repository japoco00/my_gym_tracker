package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.LibraryExercise

/**
 * The still of a library entry, cropped to the size [modifier] gives it. It's decorative: the entry's name is always
 * next to it. Every build bundles the stills (the `downloadLibraryThumbs` task in `app/build.gradle.kts`); the grey
 * box behind it shows while a still loads.
 */
@Composable
fun LibraryThumbnail(entry: LibraryExercise, modifier: Modifier = Modifier) {
    AsyncImage(
        model = "file:///android_asset/exdb/thumbs/${entry.id}.jpg",
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/** A 40 dp slot for a row: the still of [entry], or an empty slot, so the text lines up, for an exercise that isn't from the library. */
@Composable
fun ExerciseThumbnail(entry: LibraryExercise?, modifier: Modifier = Modifier) {
    if (entry != null) {
        LibraryThumbnail(entry = entry, modifier = modifier.size(40.dp))
    } else {
        Spacer(modifier.size(40.dp))
    }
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
