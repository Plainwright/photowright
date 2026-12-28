package app.plainwright.photo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.plainwright.photo.R
import app.plainwright.photo.model.NARROWEST
import app.plainwright.photo.model.Side
import app.plainwright.photo.model.longer
import app.plainwright.photo.model.sized

/**
 * Asks how big a copy of a [width] by [height] picture should be. [onPick] gets its longer side, or null for full size. Only sizes smaller
 * than the picture are offered.
 */
@Composable
fun SizeMenu(open: Boolean, width: Int, height: Int, onClose: () -> Unit, onPick: (Int?) -> Unit) {
    var own by rememberSaveable { mutableStateOf(false) }
    DropdownMenu(open, onDismissRequest = onClose) {
        val choice = @Composable { name: Int, side: Int? ->
            val (w, h) = sized(width, height, side)
            DropdownMenuItem(
                text = {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(stringResource(name), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.pixels, w, h), style = MaterialTheme.typography.bodySmall)
                    }
                },
                onClick = { onClose(); onPick(side) },
            )
        }
        choice(R.string.full_size, null)
        Side.entries.filter { it.most < maxOf(width, height) }.forEach {
            choice(when (it) { Side.LARGE -> R.string.large; Side.MEDIUM -> R.string.medium; Side.SMALL -> R.string.small }, it.most)
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.own_size), fontWeight = FontWeight.Bold) }, onClick = { onClose(); own = true })
    }
    if (own) OwnSize(width, height, onClose = { own = false }) { own = false; onPick(it) }
}

@Composable
private fun OwnSize(width: Int, height: Int, onClose: () -> Unit, onDone: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(minOf(width, 800).toString()) }
    val side = text.toIntOrNull()?.takeIf { it in minOf(NARROWEST, width)..width }?.let { longer(width, height, it) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.own_size)) },
        text = {
            OutlinedTextField(
                text, onValueChange = { text = it.filter(Char::isDigit).take(5) }, singleLine = true, isError = side == null, label = { Text(stringResource(R.string.width)) },
                supportingText = {
                    Text(if (side == null) stringResource(R.string.width_range, minOf(NARROWEST, width), width) else sized(width, height, side).let { (w, h) -> stringResource(R.string.pixels, w, h) })
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { side?.let(onDone) }, enabled = side != null) { Text(stringResource(R.string.done)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
