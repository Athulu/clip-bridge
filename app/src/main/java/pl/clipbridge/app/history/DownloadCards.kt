package pl.clipbridge.app.history

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.icon
import pl.clipbridge.app.label
import pl.clipbridge.app.shortLink
import pl.clipbridge.app.statusText

private val THUMBNAIL = DpSize(72.dp, 96.dp)

/** Wspólna szerokość elementów listy. Na szerokim ekranie karty się nie rozciągają. */
fun Modifier.cardWidth(): Modifier = widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp)

/** Zadanie trwające albo nieudane. */
@Composable
fun CurrentCard(
    download: Download,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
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
            Source(download.platform)
            Link(download.sourceUrl)
            if (failed) {
                Text(
                    stringResource(R.string.status_failed),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                download.errorMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            } else {
                Text(download.statusText(LocalResources.current).orEmpty(), style = MaterialTheme.typography.bodyMedium)
                if (download.status != DownloadStatus.QUEUED) Progress(download.progress)
            }
            Row(Modifier.align(Alignment.End)) {
                if (failed) {
                    TextButton(onClick = { onRemove(download.id) }) { Text(stringResource(R.string.action_remove)) }
                    TextButton(onClick = { onRetry(download.id) }) { Text(stringResource(R.string.action_retry)) }
                } else if (cancellable) {
                    TextButton(onClick = { onCancel(download.id) }) { Text(stringResource(R.string.action_cancel)) }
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

/** Film zapisany w galerii. */
@Composable
fun FinishedCard(download: Download, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Czytnik ekranu czyta kartę jednym ciągiem.
    Card(modifier.cardWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Thumbnail(download, THUMBNAIL, Modifier.size(THUMBNAIL).clip(MaterialTheme.shapes.small))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Source(download.platform)
                Link(download.sourceUrl)
                Detail(
                    listOfNotNull(
                        download.mediaType?.let { stringResource(it.label) },
                        download.fileSizeBytes?.let { Formatter.formatShortFileSize(context, it) },
                        download.durationSec?.let { DateUtils.formatElapsedTime(it.toLong()) },
                    ).joinToString(" · "),
                )
                Detail(
                    DateUtils.formatDateTime(
                        context,
                        download.completedAt ?: download.createdAt,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                    ),
                )
            }
        }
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
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
