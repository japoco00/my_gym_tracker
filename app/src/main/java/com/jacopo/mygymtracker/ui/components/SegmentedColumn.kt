package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Collects the rows of a [SegmentedColumn]; each one is handed the shapes of its position. */
class SegmentedColumnScope internal constructor() {
    internal val rows = mutableListOf<@Composable (ListItemShapes) -> Unit>()

    fun row(content: @Composable (shapes: ListItemShapes) -> Unit) {
        rows += content
    }
}

/**
 * The rows that [content] adds, [ListItemDefaults.SegmentedGap] apart and shaped as one segmented card.
 * Positions are counted here, so a row shown only sometimes still leaves the right corners rounded.
 */
@Composable
fun SegmentedColumn(modifier: Modifier = Modifier, content: SegmentedColumnScope.() -> Unit) {
    val rows = SegmentedColumnScope().apply(content).rows
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap), modifier = modifier) {
        rows.forEachIndexed { index, row -> row(ListItemDefaults.segmentedShapes(index = index, count = rows.size)) }
    }
}
