package pl.clipbridge.app.preview

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.history.DeleteDialog
import pl.clipbridge.app.label
import pl.clipbridge.app.share.SignalShare

@Composable
fun PreviewScreen(
    download: Download,
    video: Uri,
    signalInstalled: Boolean,
    onBack: () -> Unit,
    onSend: () -> Unit,
    onOpenLink: () -> Unit,
    onDelete: () -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (deleting) DeleteDialog(onDelete) { deleting = false }
    val askToDelete = { deleting = true }
    // Musi być ponad podziałem na układy, bo inaczej pion i poziom pamiętałyby miejsce osobno.
    val playback = rememberSaveable(saver = Playback.SAVER) { Playback() }
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            // W poziomie przyciski stoją obok filmu, bo pod nim zabrałyby mu prawie całą wysokość.
            if (maxWidth > maxHeight) {
                Row {
                    VideoPlayer(video, download, playback, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(240.dp).fillMaxHeight()) {
                        Title(download.platform, onBack)
                        Spacer(Modifier.weight(1f))
                        Buttons(signalInstalled, onSend, onOpenLink, askToDelete)
                    }
                }
            } else {
                Column {
                    Title(download.platform, onBack)
                    VideoPlayer(video, download, playback, Modifier.weight(1f).fillMaxWidth())
                    Buttons(signalInstalled, onSend, onOpenLink, askToDelete)
                }
            }
        }
    }
}

@Composable
private fun Title(platform: Platform, onBack: () -> Unit) {
    Row(Modifier.padding(4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
        Text(stringResource(platform.label), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Buttons(signalInstalled: Boolean, onSend: () -> Unit, onOpenLink: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Button(onSend, Modifier.fillMaxWidth()) {
            Text(stringResource(SignalShare.label(signalInstalled)), textAlign = TextAlign.Center)
        }
        OutlinedButton(onOpenLink, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_open_original), textAlign = TextAlign.Center)
        }
        TextButton(onDelete, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
        }
    }
}
