package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * One set of a finished workout as a line: a [leading] marker (the set's number or type letter), the set's [value]
 * and optional [trailing] info.
 */
@Composable
fun SetRow(
    value: String,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 24.dp, top = 2.dp, bottom = 2.dp),
    ) {
        leading()
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = 20.dp, top = 12.dp, bottom = 12.dp),
        )
        trailing()
    }
}

/** The set's marker in a small circle: its number or type letter. */
@Composable
fun SetMarker(label: String, modifier: Modifier = Modifier) {
    // 48dp wide like a tick box's touch target, so marked and tickable rows line up.
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(48.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SetRowPreview() {
    AppTheme {
        SetRow(value = "80 kg × 8", leading = { SetMarker(label = "2") }) { PrTag() }
    }
}
