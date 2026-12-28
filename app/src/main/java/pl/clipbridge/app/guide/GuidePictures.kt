package pl.clipbridge.app.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
        POST_ICONS.forEach { Icon(painterResource(it), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline) }
        Tap(CircleShape) { Icon(painterResource(R.drawable.ic_share), null, Modifier.padding(10.dp).size(22.dp)) }
    }
}

/** Przyciski pod postem w X, w tej kolejności. Udostępnianie jest po nich, ostatnie. */
private val POST_ICONS = listOf(
    R.drawable.ic_post_reply,
    R.drawable.ic_post_repost,
    R.drawable.ic_post_like,
    R.drawable.ic_post_grok,
    R.drawable.ic_post_bookmark,
)

/** Menu udostępniania w samym X: rząd okrągłych przycisków na dole. */
@Composable
internal fun ShareMenuPicture() = Phone {
    Film(Modifier.padding(16.dp).fillMaxWidth().height(90.dp))
    Sheet {
        // Nad przyciskami X pokazuje co innego u każdego: rozmowy albo zachętę do czatu.
        Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Line(150.dp)
            Line(210.dp)
        }
        HorizontalDivider()
        TileRow {
            Tap(RoundedCornerShape(16.dp)) {
                Tile(R.string.guide_picture_share_via) { RoundButton(R.drawable.ic_share) }
            }
            Tile(R.string.guide_picture_copy_link) { RoundButton(R.drawable.ic_link) }
            repeat(3) { Tile { Blank(CircleShape) } }
        }
    }
}

/** Systemowe menu: link, pod nim kontakty, a na dole aplikacje. */
@Composable
internal fun AppsPicture() = Phone {
    Film(Modifier.padding(16.dp).fillMaxWidth().height(60.dp))
    Sheet {
        Text(
            stringResource(R.string.guide_picture_sharing_link),
            Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        HorizontalDivider()
        SharedLink()
        HorizontalDivider()
        TileRow { repeat(5) { Tile { Contact() } } }
        HorizontalDivider()
        TileRow {
            Tile { Blank(appShape) }
            Tap(RoundedCornerShape(16.dp)) { Tile(R.string.app_name) { AppIcon(TILE_ICON, appShape) } }
            repeat(3) { Tile { Blank(appShape) } }
        }
    }
}

@Composable
private fun SharedLink() {
    Surface(Modifier.padding(horizontal = 12.dp), RoundedCornerShape(12.dp), color = faint) {
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).background(Color.Black, RoundedCornerShape(8.dp)), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_platform_x), null, Modifier.size(22.dp), tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("X", style = MaterialTheme.typography.bodyMedium)
                Text("https://x.com/…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_copy), null, Modifier.size(22.dp))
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
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.spacedBy(12.dp), content = content)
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

private val TILE_ICON = 48.dp

/** Kształt ikon aplikacji na telefonach Samsunga. */
private val appShape = RoundedCornerShape(16.dp)

/** Rząd, który przewija się w bok, więc ostatni element jest ucięty krawędzią ekranu. */
@Composable
private fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clipToBounds().wrapContentWidth(Alignment.Start, unbounded = true).padding(start = 8.dp),
        content = content,
    )
}

@Composable
private fun Tile(name: Int? = null, icon: @Composable () -> Unit) {
    Column(Modifier.width(86.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        icon()
        if (name == null) {
            Line(44.dp)
        } else {
            Text(stringResource(name), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
        }
    }
}

/** Przycisk X: ciemny znak na białym kole, także w ciemnym motywie. */
@Composable
private fun RoundButton(icon: Int) {
    Box(Modifier.size(TILE_ICON).background(Color.White, CircleShape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = Color.Black)
    }
}

@Composable
private fun Blank(shape: Shape) = Box(Modifier.size(TILE_ICON).background(faint, shape))

/** Kontakt ze znaczkiem aplikacji, w której się z nim rozmawia. */
@Composable
private fun Contact() {
    Box {
        Blank(CircleShape)
        Box(Modifier.align(Alignment.BottomEnd).size(18.dp).background(MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)))
    }
}

/** Ikona aplikacji taka, jak na ekranie telefonu. */
@Composable
private fun AppIcon(size: Dp, shape: Shape = CircleShape) {
    Box(Modifier.size(size).clip(shape).background(colorResource(R.color.ic_launcher_background)), Alignment.Center) {
        // Pierwszy plan ikony ma wokół siebie margines, który system przycina.
        Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.5f), tint = Color.Unspecified)
    }
}
