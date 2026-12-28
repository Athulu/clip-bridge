package pl.clipbridge.app.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.label

/** To, co użytkownik może zrobić na kartach i w górnym pasku. */
@Immutable
class HistoryActions(
    val cancel: (Download) -> Unit,
    val retry: (Download) -> Unit,
    val removeFailed: (Download) -> Unit,
    val play: (Download) -> Unit,
    val send: (Download) -> Unit,
    val openLink: (Download) -> Unit,
    val openSettings: () -> Unit,
    /** Pobiera film z wklejonego linku. */
    val add: (link: String) -> Unit,
    /** Usuwa ukończony wpis razem z plikiem, bez pytania. */
    val delete: (Download) -> Unit,
    /** Usuwa ukończone i nieudane wpisy, a gdy wartość to true, także pliki. */
    val clear: (Boolean) -> Unit,
)

/** Główny ekran aplikacji. Zanim baza odpowie, [history] jest null i lista się nie pokazuje. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    history: History?,
    actions: HistoryActions,
    signalInstalled: Boolean,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val clearable = history != null && (history.finished.isNotEmpty() || history.current.any { it.status == DownloadStatus.FAILED })
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                navigationIcon = {
                    IconButton(onClick = { adding = true }) {
                        Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_title))
                    }
                },
                actions = {
                    if (clearable) {
                        IconButton(onClick = { clearing = true }) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.action_clear))
                        }
                    }
                    IconButton(onClick = actions.openSettings) {
                        Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        when {
            history == null -> Unit
            history.current.isEmpty() && history.finished.isEmpty() -> Empty(Modifier.padding(padding))
            // Wcięcia są w środku listy, żeby karty przewijały się pod paskiem nawigacji.
            else -> Downloads(history, actions, { deleting = it.id }, signalInstalled, Modifier.fillMaxSize(), padding)
        }
    }

    if (adding) AddLinkDialog(actions.add) { adding = false }
    if (clearing) ClearDialog(actions.clear) { clearing = false }
    // Wpis mógł w tym czasie zniknąć, na przykład przez automatyczne usuwanie.
    history?.finished?.firstOrNull { it.id == deleting }?.let { film ->
        DeleteDialog({ actions.delete(film) }) { deleting = null }
    }
}

@Composable
private fun Empty(modifier: Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            stringResource(R.string.history_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Downloads(
    history: History,
    actions: HistoryActions,
    onDelete: (Download) -> Unit,
    signalInstalled: Boolean,
    modifier: Modifier,
    padding: PaddingValues,
) {
    var chosen by rememberSaveable { mutableStateOf<Platform?>(null) }
    // Po zniknięciu ostatniego filmu z wybranego serwisu wracają wszystkie.
    val filter = chosen?.takeIf { it in history.platforms }
    val finished = remember(history.finished, filter) { history.finished.filter { filter == null || it.platform == filter } }

    LazyColumn(modifier, contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        // Lista trzyma się pierwszego widocznego elementu. Dzięki temu na górze listy nowe zadanie od razu widać.
        item(key = "top") { Spacer(Modifier.height(4.dp)) }
        if (history.current.isNotEmpty()) {
            item(key = "current", contentType = "header") { Header(stringResource(R.string.history_current), Modifier.animateItem()) }
            items(history.current, key = { it.id }, contentType = { "current" }) {
                CurrentCard(it, actions, Modifier.animateItem())
            }
        }
        if (history.finished.isNotEmpty()) {
            item(key = "finished", contentType = "header") { Header(stringResource(R.string.history_finished), Modifier.animateItem()) }
            if (history.platforms.size > 1) {
                item(key = "filter") { Filter(history.platforms, filter, { chosen = it }, Modifier.animateItem()) }
            }
            items(finished, key = { it.id }, contentType = { "finished" }) {
                FinishedCard(it, actions, onDelete, signalInstalled, Modifier.animateItem())
            }
        }
        item(key = "bottom") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun Header(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .cardWidth()
            .padding(start = 4.dp, top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Filter(platforms: List<Platform>, selected: Platform?, onSelect: (Platform?) -> Unit, modifier: Modifier) {
    Row(
        modifier.cardWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf(null) + platforms).forEach { platform ->
            FilterChip(
                selected = platform == selected,
                onClick = { onSelect(platform) },
                label = { Text(stringResource(platform?.label ?: R.string.history_all)) },
            )
        }
    }
}
