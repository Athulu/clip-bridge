package pl.clipbridge.app.history

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.findTypedLink

/** Pobieranie z wklejonego linku, bez menu Udostępnij. */
@Composable
fun AddLinkDialog(onAdd: (link: String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }

    fun change(value: String) {
        text = value
        wrong = false
    }

    fun download() {
        val link = findTypedLink(text)
        wrong = link == null
        if (link != null) {
            onDismiss()
            onAdd(link)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = ::change,
                label = { Text(stringResource(R.string.add_link)) },
                trailingIcon = {
                    // Schowek czytamy dopiero po dotknięciu, bo Android zgłasza każdy odczyt.
                    TextButton({ context.copiedText()?.let(::change) }) { Text(stringResource(R.string.action_paste)) }
                },
                supportingText = { Text(stringResource(if (wrong) R.string.error_invalid_url else R.string.add_hint)) },
                isError = wrong,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { download() }),
            )
        },
        confirmButton = {
            TextButton(::download, enabled = text.isNotBlank()) { Text(stringResource(R.string.action_download)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private fun Context.copiedText(): String? =
    getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
