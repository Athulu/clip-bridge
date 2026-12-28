package pl.clipbridge.app.history

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import pl.clipbridge.app.R

/** Pliku nie da się odzyskać, więc każde usunięcie filmu wymaga potwierdzenia. */
@Composable
fun DeleteDialog(onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = { Text(stringResource(R.string.delete_text)) },
        confirmButton = { DangerButton(R.string.action_delete, onDelete, onDismiss) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun ClearDialog(onClear: (files: Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_title)) },
        text = { Text(stringResource(R.string.clear_text)) },
        // Trzy długie przyciski nie mieszczą się obok siebie.
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                DangerButton(R.string.clear_with_files, { onClear(true) }, onDismiss)
                TextButton({ onDismiss(); onClear(false) }) { Text(stringResource(R.string.clear_history_only)) }
                TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun DangerButton(label: Int, action: () -> Unit, onDismiss: () -> Unit) {
    TextButton({ onDismiss(); action() }) { Text(stringResource(label), color = MaterialTheme.colorScheme.error) }
}
