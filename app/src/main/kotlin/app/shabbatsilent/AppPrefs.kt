package app.shabbatsilent

import android.content.Context
import androidx.core.content.edit
import app.shabbatsilent.engine.Place
import java.time.Instant
import java.time.ZoneId

/** The app's own small settings and state. */
class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** The user's "switch automatically" setting. */
    var automatic: Boolean
        get() = prefs.getBoolean("automatic", true)
        set(value) = prefs.edit { putBoolean("automatic", value) }

    /** End of a manual test activation, if one is running. */
    var testUntil: Instant?
        get() = prefs.getLong("test_until", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        set(value) = prefs.edit { putLong("test_until", value?.toEpochMilli() ?: 0L) }

    val place: Place get() = FIXED_PLACE

    companion object {
        /** Until location arrives (milestone 4), all times are for London. */
        val FIXED_PLACE = Place("London", 51.5074, -0.1278, ZoneId.of("Europe/London"), inIsrael = false)
    }
}
