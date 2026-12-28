package pl.clipbridge.app.guide

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.clipbridge.app.R

private class Step(@get:StringRes val title: Int, @get:StringRes val text: Int, val picture: @Composable () -> Unit)

private val STEPS = listOf(
    Step(R.string.guide_share_title, R.string.guide_share_text) { PostPicture() },
    Step(R.string.guide_via_title, R.string.guide_via_text) { ShareMenuPicture() },
    Step(R.string.guide_app_title, R.string.guide_app_text) { AppsPicture() },
    Step(R.string.guide_done_title, R.string.guide_done_text) { NotificationsPicture() },
)

/** Jak używać aplikacji, krok po kroku. [firstRun] zapowiada pytanie o powiadomienia, które pojawi się po [onDone]. */
@Composable
fun GuideScreen(firstRun: Boolean, onDone: () -> Unit) {
    val pager = rememberPagerState { STEPS.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == STEPS.lastIndex
    fun show(page: Int) = scope.launch { pager.animateScrollToPage(page) }
    BackHandler(pager.currentPage > 0) { show(pager.currentPage - 1) }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.weight(1f)) { page -> Page(STEPS[page], firstRun && page == STEPS.lastIndex) }
            Dots(pager.currentPage)
            Row(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                if (pager.currentPage > 0) {
                    TextButton({ show(pager.currentPage - 1) }) { Text(stringResource(R.string.action_back)) }
                } else {
                    Box(Modifier)
                }
                Button({ if (last) onDone() else show(pager.currentPage + 1) }) {
                    Text(stringResource(if (last) R.string.guide_start else R.string.guide_next))
                }
            }
        }
    }
}

@Composable
private fun Page(step: Step, announcePermission: Boolean) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Obrazek powtarza to, co mówi tekst, więc czytnik ekranu go pomija.
        Box(Modifier.widthIn(max = 340.dp).clearAndSetSemantics {}) { step.picture() }
        Text(
            stringResource(step.title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        listOfNotNull(step.text, R.string.guide_permission.takeIf { announcePermission }).forEach {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
        }
    }
}

@Composable
private fun Dots(current: Int) {
    val description = stringResource(R.string.guide_progress, current + 1, STEPS.size)
    Row(Modifier.clearAndSetSemantics { contentDescription = description }, Arrangement.spacedBy(8.dp)) {
        repeat(STEPS.size) {
            val color = if (it == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.size(8.dp).background(color, CircleShape))
        }
    }
}
