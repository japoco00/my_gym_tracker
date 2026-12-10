package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.jacopo.mygymtracker.R

/** A note typed in place. It wraps onto as many lines as it needs, and Done closes the keyboard. */
@Composable
fun NoteField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    BorderlessTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(R.string.note_hint),
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        singleLine = false,
        modifier = modifier,
    )
}

/** A saved note, read-only, styled like the [NoteField] it was typed in. */
@Composable
fun NoteText(note: String, modifier: Modifier = Modifier) {
    Text(
        text = note,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** The ⋮ menu item that adds a note; [close] closes the menu first. */
@Composable
fun AddNoteMenuItem(close: () -> Unit, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.note_add)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Edit, contentDescription = null) },
        onClick = {
            close()
            onClick()
        },
    )
}

/** A note as it's saved: trimmed, and null when there's nothing in it. */
fun String?.toSavedNote(): String? = this?.trim()?.ifEmpty { null }
