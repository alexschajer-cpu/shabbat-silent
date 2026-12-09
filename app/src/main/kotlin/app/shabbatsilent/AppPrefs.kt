package app.shabbatsilent

import android.content.Context
import androidx.core.content.edit
import app.shabbatsilent.engine.Place
import app.shabbatsilent.engine.QuietWindow
import java.time.Instant
import java.time.LocalDate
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

    enum class PlaceSource { CURRENT_LOCATION, CITY }

    /** Where times are calculated for. Null until the user chooses. */
    val place: Place?
        get() {
            val zone = prefs.getString("place_zone", null)
                ?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: return null
            return Place(
                name = prefs.getString("place_name", "") ?: "",
                latitude = Double.fromBits(prefs.getLong("place_lat", 0L)),
                longitude = Double.fromBits(prefs.getLong("place_lon", 0L)),
                zoneId = zone,
                inIsrael = prefs.getBoolean("place_israel", false),
            )
        }

    val placeSource: PlaceSource?
        get() = prefs.getString("place_source", null)?.let { runCatching { PlaceSource.valueOf(it) }.getOrNull() }

    /** When the place was last set or confirmed. */
    val placeUpdated: Instant?
        get() = prefs.getLong("place_updated", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    fun setPlace(place: Place, source: PlaceSource) = prefs.edit {
        putString("place_name", place.name)
        putLong("place_lat", place.latitude.toRawBits())
        putLong("place_lon", place.longitude.toRawBits())
        putString("place_zone", place.zoneId.id)
        putBoolean("place_israel", place.inIsrael)
        putString("place_source", source.name)
        putLong("place_updated", Instant.now().toEpochMilli())
    }

    /**
     * The window that is currently active, kept so a location change during Shabbat can't
     * end it early. Cleared once it's over.
     */
    var lockedWindow: QuietWindow?
        get() {
            val start = prefs.getLong("lock_start", 0L).takeIf { it > 0 } ?: return null
            val end = prefs.getLong("lock_end", 0L)
            val days = (prefs.getString("lock_days", "") ?: "").split(',').filter { it.isNotBlank() }
                .map { runCatching { LocalDate.parse(it) }.getOrNull() ?: return null }
            if (end <= start) return null
            return QuietWindow(Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), days)
        }
        set(value) = prefs.edit {
            putLong("lock_start", value?.start?.toEpochMilli() ?: 0L)
            putLong("lock_end", value?.end?.toEpochMilli() ?: 0L)
            putString("lock_days", value?.days?.joinToString(",") ?: "")
        }

    /** The place the locked window was calculated for, to explain why a new one isn't used yet. */
    var lockedPlaceName: String?
        get() = prefs.getString("lock_place", null)
        set(value) = prefs.edit { putString("lock_place", value) }

    /** The user dismissed the "travel reminders" card. */
    var travelRemindersDismissed: Boolean
        get() = prefs.getBoolean("travel_dismissed", false)
        set(value) = prefs.edit { putBoolean("travel_dismissed", value) }
}
