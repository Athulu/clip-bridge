package pl.clipbridge.app

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import pl.clipbridge.app.background.Consent
import pl.clipbridge.app.background.Removal
import pl.clipbridge.app.settings.toast

/** Usuwanie z ekranu, razem z pytaniem systemu o pliki, które nie należą już do aplikacji. Tworzyć przed startem ekranu. */
class DeleteFlow(private val activity: ComponentActivity) {
    private val app by lazy { activity.application as ClipBridgeApp }

    private val question = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { answer ->
        val ids = app.removal.awaiting
        app.removal.awaiting = emptyList()
        // Android 10 daje zgodę po jednym pliku i sam nic nie usuwa, więc usuwanie zaczyna się jeszcze raz.
        if (answer.resultCode == Activity.RESULT_OK) start { delete(ids) } else activity.toast(R.string.delete_refused)
    }

    fun start(work: suspend Removal.() -> Consent?) {
        // W zakresie aplikacji, bo zamknięcie ekranu nie może przerwać usuwania w połowie.
        val removal = app.scope.async { app.removal.work() }
        activity.lifecycleScope.launch {
            val consent = removal.await() ?: return@launch
            if (consent.sender == null) {
                activity.toast(R.string.delete_refused)
                return@launch
            }
            app.removal.awaiting = consent.ids
            question.launch(IntentSenderRequest.Builder(consent.sender).build())
        }
    }
}
