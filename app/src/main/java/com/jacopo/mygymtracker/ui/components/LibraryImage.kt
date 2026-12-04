package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * next to it. The APK bundles the stills (`tools/exdb/build_library.py --thumbs`); a build without them, such as one
 * from a fresh clone, loads them online instead.
 */
@Composable
fun LibraryThumbnail(entry: LibraryExercise, modifier: Modifier = Modifier) {
    var model by remember(entry.id) { mutableStateOf("file:///android_asset/exdb/thumbs/${entry.id}.jpg") }
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { model = entry.imageUrl },
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/** A 40 dp tile for a row: the still of [entry], or a dumbbell for an exercise that isn't from the library. */
@Composable
fun ExerciseThumbnail(entry: LibraryExercise?, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (entry != null) {
            LibraryThumbnail(entry = entry, modifier = Modifier.matchParentSize())
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_fitness_center),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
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
