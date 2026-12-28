package pl.clipbridge.app.updates

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import pl.clipbridge.app.background.TAG
import pl.clipbridge.app.engine.Fetcher
import pl.clipbridge.app.engine.HttpFetcher
import pl.clipbridge.app.engine.sha256
import java.io.File
import java.io.IOException

/** Wybory użytkownika, które mają przetrwać zamknięcie aplikacji. */
interface UpdateChoices {
    /** Czy aplikacja sama sprawdza aktualizacje i o nie pyta. */
    var automatic: Boolean

    /** Numer wydania, na które użytkownik odpowiedział „Nie teraz”. */
    var declined: Int
}

data class UpdateState(
    val automatic: Boolean,
    /** Wydanie nowsze od zainstalowanej wersji. */
    val available: AppRelease? = null,
    /** Czy pokazać pytanie o [available]. */
    val asking: Boolean = false,
    val step: UpdateStep = UpdateStep.Idle,
)

sealed interface UpdateStep {
    data object Idle : UpdateStep
    data object Checking : UpdateStep
    data object UpToDate : UpdateStep
    data object CheckFailed : UpdateStep
    data class Downloading(val progress: Float) : UpdateStep
    data object DownloadFailed : UpdateStep
}

/**
 * Aktualizacje samej aplikacji z wydań na GitHubie. Instaluje je system, zawsze po zgodzie użytkownika,
 * i sam odrzuca APK z innym podpisem.
 */
class AppUpdates internal constructor(
    private val installedCode: Int,
    private val folder: File,
    private val choices: UpdateChoices,
    private val fetcher: Fetcher = HttpFetcher,
) {
    private val mutableState = MutableStateFlow(UpdateState(choices.automatic))
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private val downloaded = Channel<File>(Channel.CONFLATED)

    /** Sprawdzone pliki APK, dla których trzeba otworzyć instalator. */
    val toInstall: Flow<File> = downloaded.receiveAsFlow()

    private val downloading = Mutex()

    /** Usuwa pliki po zakończonych i przerwanych aktualizacjach. Tylko przy starcie aplikacji. */
    suspend fun cleanUp() = withContext(Dispatchers.IO) {
        folder.listFiles()?.filter { (it.name.removeSuffix(".apk").toIntOrNull() ?: 0) <= installedCode }?.forEach { it.delete() }
    }

    /** Po otwarciu aplikacji: pyta o nowe wydanie, chyba że użytkownik już je odrzucił albo wyłączył sprawdzanie. */
    suspend fun checkOnLaunch() {
        if (!state.value.automatic) return
        val release = try {
            newer()
        } catch (e: IOException) {
            // Bez internetu nie ma o co pytać. Następne otwarcie spróbuje znowu.
            Log.w(TAG, "Nie sprawdzono aktualizacji aplikacji", e)
            return
        }
        mutableState.update {
            // W trakcie sprawdzania użytkownik mógł wyłączyć pytania albo sam zacząć aktualizację.
            val ask = release != null && it.automatic && it.step !is UpdateStep.Downloading && release.versionCode != choices.declined
            it.copy(available = release, asking = ask)
        }
    }

    /** Przycisk w Ustawieniach. Działa też dla odrzuconego wydania i przy wyłączonym sprawdzaniu. */
    suspend fun check() {
        mutableState.update { it.copy(step = UpdateStep.Checking) }
        try {
            val release = newer()
            mutableState.update {
                it.copy(available = release, step = if (release == null) UpdateStep.UpToDate else UpdateStep.Idle)
            }
        } catch (e: IOException) {
            Log.w(TAG, "Nie sprawdzono aktualizacji aplikacji", e)
            mutableState.update { it.copy(step = UpdateStep.CheckFailed) }
        }
    }

    /** „Nie teraz”: o to samo wydanie już nie pytamy. */
    fun decline() {
        state.value.available?.let { choices.declined = it.versionCode }
        mutableState.update { it.copy(asking = false) }
    }

    fun setAutomatic(automatic: Boolean) {
        choices.automatic = automatic
        mutableState.update { it.copy(automatic = automatic, asking = it.asking && automatic) }
    }

    /** Pobiera [UpdateState.available] i oddaje do instalacji. Gotowego pliku nie pobiera drugi raz. */
    suspend fun download() {
        val release = state.value.available ?: return
        if (!downloading.tryLock()) return
        try {
            mutableState.update { it.copy(asking = false, step = UpdateStep.Downloading(0f)) }
            downloaded.send(withContext(Dispatchers.IO) { apk(release) })
            mutableState.update { it.copy(step = UpdateStep.Idle) }
        } catch (e: IOException) {
            Log.w(TAG, "Nie pobrano aktualizacji aplikacji", e)
            mutableState.update { it.copy(step = UpdateStep.DownloadFailed) }
        } finally {
            downloading.unlock()
        }
    }

    private suspend fun newer(): AppRelease? = withContext(Dispatchers.IO) {
        folder.mkdirs()
        // Osobny plik na każde sprawdzenie, bo to przy starcie i to z przycisku mogą się spotkać.
        val description = File.createTempFile("wersja", ".json", folder)
        try {
            fetcher.fetch(AppRelease.LATEST_URL, description)
            AppRelease.parse(description.readText()).takeIf { it.versionCode > installedCode }
        } finally {
            description.delete()
        }
    }

    private suspend fun apk(release: AppRelease): File {
        folder.mkdirs()
        val target = File(folder, "${release.versionCode}.apk")
        if (target.exists() && sha256(target) == release.sha256) return target
        folder.listFiles { file -> file.extension == "apk" }?.forEach { it.delete() }
        val part = File(folder, "${release.versionCode}.part")
        try {
            coroutineScope {
                val progress = launch {
                    while (true) {
                        val done = (part.length().toFloat() / release.sizeBytes).coerceIn(0f, 1f)
                        mutableState.update { it.copy(step = UpdateStep.Downloading(done)) }
                        delay(PROGRESS_INTERVAL_MS)
                    }
                }
                try {
                    fetcher.fetch(release.apkUrl, part)
                } finally {
                    progress.cancel()
                }
            }
            if (sha256(part) != release.sha256) throw IOException("Zła suma kontrolna aktualizacji")
            if (!part.renameTo(target)) throw IOException("Nie można zapisać aktualizacji")
            return target
        } finally {
            part.delete()
        }
    }

    private companion object {
        const val PROGRESS_INTERVAL_MS = 250L
    }
}
