package pl.clipbridge.app.preview

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.util.Log
import android.util.Pair
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import pl.clipbridge.app.R
import pl.clipbridge.app.background.TAG
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.engine.MediaType
import pl.clipbridge.app.share.videoExists

private const val MAX_LOOPED_SEC = 60

/** GIF-y i krótkie klipy odtwarzają się w kółko. */
internal val Download.loops: Boolean
    get() = mediaType == MediaType.GIF || durationSec?.let { it <= MAX_LOOPED_SEC } == true

/** Miejsce w filmie, zapamiętane na czas, gdy odtwarzacz nie istnieje. */
class Playback(var position: Long = 0, var playing: Boolean = true) {
    companion object {
        val SAVER = listSaver<Playback, Any>(
            save = { listOf(it.position, it.playing) },
            restore = { (position, playing) -> Playback(position as Long, playing as Boolean) },
        )
    }
}

/** Zaczyna grać od razu. Po powrocie do ekranu i po obrocie telefonu wznawia w tym samym miejscu. */
@Composable
fun VideoPlayer(video: Uri, download: Download, playback: Playback, modifier: Modifier = Modifier) {
    val loops = download.loops
    val context = LocalContext.current
    val view = remember { playerView(context, video, loops) }

    // Odtwarzacz zajmuje dekoder telefonu, więc istnieje tylko, gdy ekran jest widoczny.
    LifecycleStartEffect(video) {
        val player = ExoPlayer.Builder(context)
            // GIF nie ma dźwięku, więc nie przerywa muzyki z innej aplikacji.
            .setAudioAttributes(MOVIE, download.mediaType != MediaType.GIF)
            // Po odłączeniu słuchawek film nie zaczyna grać z głośnika.
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.repeatMode = if (loops) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.addListener(KeepScreenOn(view))
        player.setMediaItem(MediaItem.fromUri(video), playback.position)
        player.playWhenReady = playback.playing
        view.player = player
        player.prepare()
        onStopOrDispose {
            playback.position = player.currentPosition
            playback.playing = player.playWhenReady
            view.player = null
            view.keepScreenOn = false
            player.release()
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

private val MOVIE = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()

/** Ekran nie gaśnie w trakcie filmu, ale zapętlony klip podtrzymuje go tylko za pierwszym razem. */
private class KeepScreenOn(private val view: PlayerView) : Player.Listener {
    private var looped = false

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        view.keepScreenOn = isPlaying && !looped
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
        looped = true
        view.keepScreenOn = false
    }
}

@OptIn(UnstableApi::class)
private fun playerView(context: Context, video: Uri, loops: Boolean) = PlayerView(context).apply {
    setBackgroundColor(Color.BLACK)
    setShowPreviousButton(false)
    setShowNextButton(false)
    setShowRewindButton(!loops)
    setShowFastForwardButton(!loops)
    // Krótki klip pokazuje przyciski dopiero po dotknięciu, bo zasłaniałyby go w całości.
    controllerAutoShow = !loops
    controllerShowTimeoutMs = 2_500
    setErrorMessageProvider { error ->
        Log.w(TAG, "Film się nie odtwarza", error)
        val message = if (videoExists(context.contentResolver, video)) R.string.preview_failed else R.string.send_file_missing
        Pair(error.errorCode, context.getString(message))
    }
}
