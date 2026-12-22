package pl.clipbridge.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.UpdateOutcome
import java.io.File

/** Tymczasowy ekran do prób silnika. Zastąpi go ekran Historii. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrialScreen(model: TrialViewModel, versionName: String) {
    val state by model.state.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    var link by rememberSaveable { mutableStateOf("") }
    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                label = { Text(stringResource(R.string.trial_link)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.running) {
                OutlinedButton(onClick = model::cancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.trial_cancel))
                }
            } else {
                Button(
                    onClick = {
                        keyboard?.hide()
                        model.download(link)
                    },
                    enabled = link.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.trial_download))
                }
            }
            state.progress?.let { Progress(it) }
            state.error?.let {
                Text(stringResource(R.string.trial_failed, it.name), color = MaterialTheme.colorScheme.error)
            }
            state.result?.let { result ->
                Text(stringResource(R.string.trial_done, result.summary()))
                result.thumbnail?.let { Thumbnail(it) }
            }
            Engine(state, model::updateEngine)
            Text(
                text = stringResource(R.string.version, versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Progress(progress: EngineProgress) {
    val fraction = progress.fraction
    val percent = ((fraction ?: 0f) * 100).toInt()
    Text(
        when (progress) {
            is EngineProgress.Downloading ->
                if (fraction == null) stringResource(R.string.trial_downloading) else stringResource(R.string.trial_downloading_percent, percent)
            is EngineProgress.Processing ->
                if (fraction == null) stringResource(R.string.trial_processing) else stringResource(R.string.trial_processing_percent, percent)
        },
    )
    if (fraction == null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Thumbnail(file: File) {
    val image by produceState<ImageBitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = stringResource(R.string.trial_thumbnail),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp),
        )
    }
}

@Composable
private fun Engine(state: TrialState, onUpdate: () -> Unit) {
    Text(
        text = stringResource(R.string.trial_engine, state.engineVersion ?: stringResource(R.string.trial_engine_unknown)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TextButton(onClick = onUpdate, enabled = !state.updating && !state.running) {
        Text(stringResource(R.string.trial_update))
    }
    state.updateOutcome?.let {
        Text(
            stringResource(
                when (it) {
                    UpdateOutcome.UPDATED -> R.string.trial_updated
                    UpdateOutcome.UP_TO_DATE -> R.string.trial_up_to_date
                    UpdateOutcome.FAILED -> R.string.trial_update_failed
                },
            ),
        )
    }
}
