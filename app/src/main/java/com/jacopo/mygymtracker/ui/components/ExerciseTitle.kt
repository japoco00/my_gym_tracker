package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R

/**
 * The head of an exercise section: its [name] over a small [subtitle], then an optional [trailing] action.
 * An exercise done in a superset gets its [supersetLetter] on top, e.g. "Superset A".
 */
@Composable
fun ExerciseTitle(
    name: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    supersetLetter: Char? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(start = 20.dp, end = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (supersetLetter != null) {
                Text(
                    text = stringResource(R.string.superset_label, supersetLetter.toString()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = supersetColor(supersetLetter),
                )
            }
            Text(text = name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing()
    }
}
