package pl.clipbridge.app.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.clipbridge.app.R

/*
 * Rysowane ekrany zamiast zrzutów: są w języku i kolorach aplikacji, nie pokazują cudzych postów ani kontaktów
 * i nie starzeją się z każdą zmianą wyglądu X.
 */

/** Post z filmem w X. */
@Composable
internal fun PostPicture() = Phone {
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(faint, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Line(96.dp)
            Line(64.dp)
        }
        Box(Modifier.weight(1f), Alignment.CenterEnd) {
            Icon(painterResource(R.drawable.ic_platform_x), null, Modifier.size(18.dp))
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp)) {
        Line(240.dp)
        Line(170.dp)
    }
    Film(Modifier.padding(16.dp).fillMaxWidth().height(150.dp))
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 12.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        repeat(4) { Line(24.dp) }
        Tap(CircleShape) { Icon(painterResource(R.drawable.ic_share), null, Modifier.padding(10.dp).size(22.dp)) }
    }
}

/** Menu udostępniania w samym X. */
@Composable
internal fun ShareMenuPicture() = Phone {
    Film(Modifier.padding(16.dp).fillMaxWidth().height(90.dp))
    Sheet {
        Text(stringResource(R.string.guide_picture_share_post), style = MaterialTheme.typography.titleSmall)
        MenuRow { Line(130.dp) }
        MenuRow { Line(100.dp) }
        Tap(RoundedCornerShape(12.dp), Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_share), null, Modifier.size(22.dp))
                Text(stringResource(R.string.guide_picture_share_via), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Systemowe menu z listą aplikacji. */
@Composable
internal fun AppsPicture() = Phone {
    Film(Modifier.padding(16.dp).fillMaxWidth().height(60.dp))
    Sheet {
        Text(stringResource(R.string.action_share), style = MaterialTheme.typography.titleSmall)
        repeat(2) { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                repeat(3) { column ->
                    if (row == 0 && column == 1) {
                        Tap(RoundedCornerShape(16.dp)) { AppTile { AppIcon(48.dp) } }
                    } else {
                        AppTile(name = null) { Box(Modifier.size(48.dp).background(faint, CircleShape)) }
                    }
                }
            }
        }
    }
}

/** Powiadomienie w trakcie pobierania i po nim. */
@Composable
internal fun NotificationsPicture() = Phone {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        NotificationCard(R.string.guide_picture_downloading, action = R.string.action_cancel) {
            LinearProgressIndicator({ 0.45f }, Modifier.fillMaxWidth())
        }
        NotificationCard(R.string.notification_done, action = R.string.action_send_to_signal) {
            Text("X, 3.3 MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NotificationCard(title: Int, action: Int, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.fillMaxWidth().padding(14.dp), Arrangement.spacedBy(12.dp)) {
            AppIcon(32.dp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                content()
                Text(
                    stringResource(action),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private val faint @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

@Composable
private fun Phone(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
            .border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        content = content,
    )
}

/** Menu wysuwane od dołu ekranu. */
@Composable
private fun Sheet(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
    }
}

/** Miejsce, którego trzeba dotknąć. */
@Composable
private fun Tap(shape: RoundedCornerShape, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape, colors.primaryContainer, colors.onPrimaryContainer, border = BorderStroke(3.dp, colors.primary)) { content() }
}

/** Tekst, którego treść nie ma znaczenia. */
@Composable
private fun Line(width: Dp) = Box(Modifier.width(width).height(10.dp).background(faint, CircleShape))

@Composable
private fun MenuRow(content: @Composable () -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).background(faint, CircleShape))
        content()
    }
}

@Composable
private fun Film(modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(faint), Alignment.Center) {
        PlayBadge()
    }
}

@Composable
private fun PlayBadge() = Icon(
    painterResource(R.drawable.ic_play),
    null,
    Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(6.dp),
    tint = Color.White,
)

@Composable
private fun AppTile(name: Int? = R.string.app_name, icon: @Composable () -> Unit) {
    Column(Modifier.width(88.dp).padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        icon()
        if (name == null) {
            Line(48.dp)
        } else {
            Text(
                stringResource(name),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Ikona aplikacji taka, jak na ekranie telefonu. */
@Composable
private fun AppIcon(size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(colorResource(R.color.ic_launcher_background)), Alignment.Center) {
        // Pierwszy plan ikony ma wokół siebie margines, który system przycina.
        Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.5f), tint = Color.Unspecified)
    }
}
