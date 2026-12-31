package dev.dimension.flare.ui.screen.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction

/** Navigation mode is a plain focusable button, never a text editor. Only OK
 * starts text input. After the IME is dismissed, Up/Down exits editing and
 * resumes ordinary D-pad traversal instead of moving the text cursor. */
@Composable
internal fun TvListTextField(
    state: TextFieldState,
    label: String,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    tag: String,
    onDone: () -> Unit = {},
) {
    var editing by remember { mutableStateOf(false) }
    var returnFocus by remember { mutableStateOf(false) }
    var nextDirection by remember { mutableStateOf<FocusDirection?>(null) }
    var editorFocused by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    fun finish(direction: FocusDirection? = null) {
        keyboard?.hide()
        returnFocus = true
        nextDirection = direction
        editing = false
    }
    BackHandler(enabled = editing) { finish() }

    if (!editing) {
        OutlinedButton(
            onClick = { editorFocused = false; editing = true },
            enabled = enabled,
            modifier = modifier.focusRequester(fieldFocus).testTag(tag),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(state.text.toString().ifBlank { placeholder })
            }
        }
        LaunchedEffect(returnFocus) {
            if (returnFocus) {
                withFrameNanos { }
                fieldFocus.requestFocus()
                nextDirection?.let { focusManager.moveFocus(it) }
                nextDirection = null
                returnFocus = false
            }
        }
    } else {
        OutlinedTextField(
            state = state,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            enabled = enabled,
            lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { finish(); onDone() },
            modifier = modifier.focusRequester(fieldFocus).testTag("$tag-editor")
                .onFocusChanged {
                    if (it.isFocused) editorFocused = true
                    else if (editorFocused && editing) {
                        keyboard?.hide()
                        editing = false
                    }
                }
                .onPreviewKeyEvent { event ->
                    val direction = when (event.key) {
                        Key.DirectionUp -> FocusDirection.Up
                        Key.DirectionDown -> FocusDirection.Down
                        else -> null
                    }
                    if (direction == null) false
                    else {
                        if (event.type == KeyEventType.KeyUp) finish(direction)
                        true
                    }
                },
        )
        LaunchedEffect(Unit) {
            withFrameNanos { }
            fieldFocus.requestFocus()
            keyboard?.show()
        }
    }
}
