package pl.clipbridge.app.history

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.icon
import pl.clipbridge.app.formatMoment
import pl.clipbridge.app.label
import pl.clipbridge.app.message
import pl.clipbridge.app.share.SignalShare
import pl.clipbridge.app.shortLink
import pl.clipbridge.app.statusText

/** Wysokość z marginesami jest równa wysokości tekstów z przyciskiem, więc obrazek wypełnia kartę od góry do dołu. */
private val THUMBNAIL = DpSize(80.dp, 120.dp)

/** Wspólna szerokość elementów listy. Na szerokim ekranie karty się nie rozciągają. */
fun Modifier.cardWidth(): Modifier = widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp)

/** Zadanie trwające albo nieudane. */
@Composable
fun CurrentCard(
    download: Download,
    actions: HistoryActions,
    modifier: Modifier = Modifier,
) {
    val failed = download.status == DownloadStatus.FAILED
    // Zapisu do galerii nie da się już przerwać.
    val cancellable = !failed && download.status != DownloadStatus.SAVING
    Card(modifier.cardWidth().padding(vertical = 4.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = if (failed || cancellable) 4.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.fillMaxWidth().openLink(download, actions), Arrangement.spacedBy(4.dp)) {
                Source(download.platform)
                Link(download.sourceUrl)
            }
            if (failed) {
                Text(
                    stringResource(R.string.status_failed),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                download.errorCode?.let { Text(stringResource(it.message), style = MaterialTheme.typography.bodyMedium) }
            } else {
                Text(download.statusText(LocalResources.current).orEmpty(), style = MaterialTheme.typography.bodyMedium)
                if (download.status != DownloadStatus.QUEUED) Progress(download.progress)
            }
            Row(Modifier.align(Alignment.End)) {
                if (failed) {
                    TextButton(onClick = { actions.removeFailed(download) }) { Text(stringResource(R.string.action_remove)) }
                    TextButton(onClick = { actions.retry(download) }) { Text(stringResource(R.string.action_retry)) }
                } else if (cancellable) {
                    TextButton(onClick = { actions.cancel(download) }) { Text(stringResource(R.string.action_cancel)) }
                }
            }
        }
    }
}

@Composable
private fun Progress(fraction: Float?) {
    val modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    if (fraction == null) LinearProgressIndicator(modifier) else LinearProgressIndicator({ fraction }, modifier)
}

@Composable
private fun Modifier.openLink(download: Download, actions: HistoryActions): Modifier =
    clickable(onClickLabel = stringResource(R.string.action_open_link)) { actions.openLink(download) }

/**
 * Film zapisany w galerii. Obrazek otwiera podgląd, a reszta karty oryginalny post.
 * [onDelete] najpierw pyta, więc karta przesunięta na bok wraca na miejsce.
 */
@Composable
fun FinishedCard(
    download: Download,
    actions: HistoryActions,
    onDelete: (Download) -> Unit,
    signalInstalled: Boolean,
    modifier: Modifier = Modifier,
) {
    // Bez pliku nie ma czego żałować ani o co pytać.
    val delete = { if (download.fileMissing) actions.delete(download) else onDelete(download) }
    val swipe = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = swipe,
        modifier = modifier.cardWidth().padding(vertical = 4.dp),
        backgroundContent = { DeleteBackground(swipe.dismissDirection) },
        onDismiss = {
            scope.launch { swipe.reset() }
            delete()
        },
    ) {
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                if (download.fileMissing) {
                    Thumbnail(download, THUMBNAIL, Modifier.padding(12.dp).size(THUMBNAIL).clip(MaterialTheme.shapes.small).alpha(0.4f))
                } else {
                    PlayableThumbnail(download, actions)
                }
                Column(Modifier.weight(1f)) {
                    // Ikona ma 2 dp zapasu w swoim wierszu. Dzięki temu zaczyna się równo z obrazkiem.
                    Column(
                        Modifier.fillMaxWidth().openLink(download, actions).padding(top = 10.dp, end = 12.dp),
                        Arrangement.spacedBy(4.dp),
                    ) {
                        Source(download.platform)
                        Link(download.sourceUrl)
                        if (download.fileMissing) {
                            Text(
                                stringResource(R.string.file_missing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            Details(download)
                        }
                    }
                    FlowRow(Modifier.align(Alignment.End).padding(end = 4.dp, bottom = 4.dp), Arrangement.End) {
                        if (download.fileMissing) {
                            TextButton(delete) { Text(stringResource(R.string.action_remove)) }
                            TextButton({ actions.retry(download) }) { Text(stringResource(R.string.action_download_again)) }
                        } else {
                            TextButton(delete) { Text(stringResource(R.string.action_delete)) }
                            TextButton({ actions.send(download) }) { Text(stringResource(SignalShare.label(signalInstalled))) }
                        }
                    }
                }
            }
        }
    }
}

/** Widać je spod przesuwanej karty. */
@Composable
private fun DeleteBackground(direction: SwipeToDismissBoxValue) {
    if (direction == SwipeToDismissBoxValue.Settled) return
    Box(
        Modifier.fillMaxSize().clip(CardDefaults.shape).background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
    }
}

@Composable
private fun Details(download: Download) {
    val context = LocalContext.current
    Detail(
        listOfNotNull(
            download.mediaType?.let { stringResource(it.label) },
            download.fileSizeBytes?.let { Formatter.formatShortFileSize(context, it) },
            download.durationSec?.let { DateUtils.formatElapsedTime(it.toLong()) },
        ).joinToString(" · "),
    )
    Detail(formatMoment(context, download.completedAt ?: download.createdAt))
}

@Composable
private fun PlayableThumbnail(download: Download, actions: HistoryActions) {
    val description = stringResource(R.string.action_play)
    Box(
        Modifier
            .clickable { actions.play(download) }
            .semantics { contentDescription = description }
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Thumbnail(download, THUMBNAIL, Modifier.size(THUMBNAIL).clip(MaterialTheme.shapes.small))
        Icon(
            painterResource(R.drawable.ic_play),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(4.dp),
        )
    }
}

@Composable
private fun Source(platform: Platform) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(platform.icon), contentDescription = null, modifier = Modifier.size(16.dp))
        Text(stringResource(platform.label), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Link(url: String) {
    Text(
        shortLink(url),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
