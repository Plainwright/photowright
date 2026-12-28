package app.plainwright.photo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.plainwright.photo.R

/** The colours for text and borders. */
val COLOURS = listOf(
    0xFFFFFFFF.toInt() to R.string.white, 0xFFF2EEE6.toInt() to R.string.cream, 0xFF9CA3AF.toInt() to R.string.grey, 0xFF15130F.toInt() to R.string.black, 0xFFDC2626.toInt() to R.string.red,
    0xFFEA580C.toInt() to R.string.orange, 0xFFFDE047.toInt() to R.string.yellow, 0xFF16A34A.toInt() to R.string.green, 0xFF0D9488.toInt() to R.string.teal, 0xFF38BDF8.toInt() to R.string.light_blue,
    0xFF2563EB.toInt() to R.string.blue, 0xFF7C3AED.toInt() to R.string.violet, 0xFFDB2777.toInt() to R.string.pink, 0xFFFBCFE8.toInt() to R.string.light_pink, 0xFF92603A.toInt() to R.string.brown,
)

@Composable
fun Colours(chosen: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        COLOURS.forEach { (colour, name) ->
            val spoken = stringResource(name)
            val on = colour == chosen
            Box(Modifier.size(46.dp).clip(CircleShape).clickable(role = Role.RadioButton) { onPick(colour) }.semantics { contentDescription = spoken; selected = on }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(34.dp).background(Color(colour), CircleShape).border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape))
            }
        }
    }
}

@Composable
fun WordsDialog(text: String, isNew: Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (isNew) R.string.add_text else R.string.edit)) },
        text = { OutlinedTextField(value, onValueChange = { value = it }, Modifier.fillMaxWidth().focusRequester(focus), maxLines = 5, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) },
        confirmButton = { TextButton(onClick = { onDone(value.text) }) { Text(stringResource(R.string.done)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
