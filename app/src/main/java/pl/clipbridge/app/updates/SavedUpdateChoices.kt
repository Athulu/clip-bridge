package pl.clipbridge.app.updates

import android.content.Context
import androidx.core.content.edit

/** [UpdateChoices] w ustawieniach aplikacji. */
class SavedUpdateChoices(context: Context) : UpdateChoices {
    private val preferences = context.getSharedPreferences("aktualizacje", Context.MODE_PRIVATE)

    override var automatic: Boolean
        get() = preferences.getBoolean(AUTOMATIC, true)
        set(value) = preferences.edit { putBoolean(AUTOMATIC, value) }

    override var declined: Int
        get() = preferences.getInt(DECLINED, 0)
        set(value) = preferences.edit { putInt(DECLINED, value) }

    private companion object {
        const val AUTOMATIC = "automatic"
        const val DECLINED = "declined"
    }
}
