package pl.clipbridge.app.updates

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import pl.clipbridge.app.R

/** Pytanie o nowe wydanie. Dotknięcie obok go nie zamyka, bo „Nie teraz” obowiązuje aż do następnego wydania. */
@Composable
fun UpdateDialog(release: AppRelease, onUpdate: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.update_available, release.versionName)) },
        text = { Text(release.notes, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onUpdate) { Text(stringResource(R.string.action_update)) } },
        dismissButton = { TextButton(onClick = onDecline) { Text(stringResource(R.string.action_not_now)) } },
    )
}
