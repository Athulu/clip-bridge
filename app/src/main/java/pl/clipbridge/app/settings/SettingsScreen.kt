package pl.clipbridge.app.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pl.clipbridge.app.R
import pl.clipbridge.app.updates.AppRelease
import pl.clipbridge.app.updates.UpdateState
import pl.clipbridge.app.updates.UpdateStep

@Immutable
class SettingsActions(
    val back: () -> Unit,
    val setAutomatic: (Boolean) -> Unit,
    val check: () -> Unit,
    val update: () -> Unit,
)

/** Etap 7 dołoży tu pozostałe ustawienia ze specyfikacji. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(updates: UpdateState, versionName: String, actions: SettingsActions) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header(stringResource(R.string.settings_updates))
            Row(
                Modifier.fillMaxWidth().toggleable(updates.automatic, role = Role.Switch, onValueChange = actions.setAutomatic),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_automatic), style = MaterialTheme.typography.bodyLarge)
                    Detail(stringResource(R.string.settings_automatic_details))
                }
                Switch(checked = updates.automatic, onCheckedChange = null)
            }
            Updates(updates, actions)

            Header(stringResource(R.string.settings_about))
            Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.about_version, versionName), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.about_author), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun Updates(state: UpdateState, actions: SettingsActions) {
    val release = state.available
    if (release != null) Available(release)
    when (val step = state.step) {
        UpdateStep.UpToDate -> Detail(stringResource(R.string.update_none))
        UpdateStep.CheckFailed -> Problem(stringResource(R.string.update_check_failed))
        UpdateStep.DownloadFailed -> Problem(stringResource(R.string.update_download_failed))
        is UpdateStep.Downloading -> {
            Detail(stringResource(R.string.status_downloading_percent, (step.progress * 100).toInt()))
            LinearProgressIndicator(progress = { step.progress }, modifier = Modifier.fillMaxWidth())
        }
        UpdateStep.Idle, UpdateStep.Checking -> Unit
    }
    when {
        state.step is UpdateStep.Downloading -> Unit
        release != null -> Button(onClick = actions.update) { Text(stringResource(R.string.action_update)) }
        else -> OutlinedButton(onClick = actions.check, enabled = state.step != UpdateStep.Checking) {
            Text(stringResource(if (state.step == UpdateStep.Checking) R.string.update_checking else R.string.action_check_updates))
        }
    }
}

@Composable
private fun Available(release: AppRelease) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.update_available, release.versionName), style = MaterialTheme.typography.titleSmall)
        Detail(release.notes)
        Detail(stringResource(R.string.update_size, Formatter.formatShortFileSize(LocalContext.current, release.sizeBytes)))
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
    )
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Problem(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}
