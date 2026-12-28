package pl.clipbridge.app.settings

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.clipbridge.app.R
import pl.clipbridge.app.engine.UpdateOutcome
import pl.clipbridge.app.formatMoment
import pl.clipbridge.app.updates.AppRelease
import pl.clipbridge.app.updates.UpdateState
import pl.clipbridge.app.updates.UpdateStep

@Immutable
class SettingsActions(
    val back: () -> Unit,
    val setLanguage: (Language) -> Unit,
    val setTheme: (Theme) -> Unit,
    val setMobileData: (Boolean) -> Unit,
    /** Ile filmów zniknie od razu po wybraniu tej odpowiedzi. */
    val expired: suspend (AutoDelete) -> Int,
    val setAutoDelete: (AutoDelete) -> Unit,
    val openGuide: () -> Unit,
    val updateEngine: () -> Unit,
    val openNotifications: () -> Unit,
    val openApplication: () -> Unit,
    val setAutomatic: (Boolean) -> Unit,
    val check: () -> Unit,
    val update: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SettingsState,
    engine: EngineState,
    permissions: Permissions,
    updates: UpdateState,
    versionName: String,
    actions: SettingsActions,
) {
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
            Header(stringResource(R.string.guide))
            OutlinedButton(actions.openGuide) { Text(stringResource(R.string.action_open_guide)) }

            Header(stringResource(R.string.settings_language))
            Choice(Language.entries, settings.language, { stringResource(it.label) }, actions.setLanguage)

            Header(stringResource(R.string.settings_theme))
            Choice(Theme.entries, settings.theme, { stringResource(it.label) }, actions.setTheme)

            Header(stringResource(R.string.settings_downloads))
            Toggle(R.string.settings_mobile_data, R.string.settings_mobile_data_details, settings.mobileData, actions.setMobileData)

            Header(stringResource(R.string.settings_auto_delete))
            AutoDeleteChoice(settings.autoDelete, actions)

            Header(stringResource(R.string.settings_engine))
            Engine(engine, actions)

            Header(stringResource(R.string.settings_permissions))
            Permission(R.string.permission_notifications, R.string.permission_notifications_off, permissions.notifications, actions.openNotifications)
            Permission(R.string.permission_background, R.string.permission_background_off, permissions.background, actions.openApplication)

            Header(stringResource(R.string.settings_updates))
            Toggle(R.string.settings_automatic, R.string.settings_automatic_details, updates.automatic, actions.setAutomatic)
            Updates(updates, actions)

            Header(stringResource(R.string.settings_about))
            Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.about_version, versionName), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.about_author), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Jedna odpowiedź z kilku. */
@Composable
private fun <T> Choice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(option == selected, role = Role.RadioButton, onClick = { onSelect(option) }),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(label(option), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun Toggle(@StringRes title: Int, @StringRes details: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Detail(stringResource(details))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Krótszy czas może od razu skasować starsze filmy, więc wtedy najpierw pyta. */
@Composable
private fun AutoDeleteChoice(selected: AutoDelete, actions: SettingsActions) {
    var asking by rememberSaveable { mutableStateOf<AutoDelete?>(null) }
    var count by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    Choice(AutoDelete.entries, selected, { stringResource(it.label) }) { choice ->
        scope.launch {
            count = actions.expired(choice)
            if (count == 0) actions.setAutoDelete(choice) else asking = choice
        }
    }
    Detail(stringResource(R.string.auto_delete_details))
    asking?.let { choice ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.auto_delete_title)) },
            text = { Text(pluralStringResource(R.plurals.auto_delete_text, count, count)) },
            confirmButton = {
                TextButton({ asking = null; actions.setAutoDelete(choice) }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ asking = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Engine(engine: EngineState, actions: SettingsActions) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("yt-dlp ${engine.version ?: "…"}", style = MaterialTheme.typography.bodyLarge)
        engine.lastCheck?.let { Detail(stringResource(R.string.engine_checked, formatMoment(LocalContext.current, it))) }
        Detail(stringResource(R.string.engine_details))
    }
    when (engine.outcome) {
        UpdateOutcome.UPDATED -> Detail(stringResource(R.string.engine_updated))
        UpdateOutcome.UP_TO_DATE -> Detail(stringResource(R.string.engine_up_to_date))
        UpdateOutcome.FAILED -> Problem(stringResource(R.string.engine_failed))
        null -> Unit
    }
    OutlinedButton(actions.updateEngine, enabled = !engine.updating) {
        Text(stringResource(if (engine.updating) R.string.engine_updating else R.string.action_update_now))
    }
}

/** Dotknięcie otwiera ustawienia telefonu, bo tylko tam można to zmienić. */
@Composable
private fun Permission(@StringRes title: Int, @StringRes problem: Int, allowed: Boolean, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.action_open_system_settings), role = Role.Button, onClick = onOpen),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
        if (allowed) Detail(stringResource(R.string.permission_allowed)) else Problem(stringResource(problem))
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
