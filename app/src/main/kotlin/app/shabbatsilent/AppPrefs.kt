package app.shabbatsilent

import android.content.Context
import androidx.core.content.edit
import app.shabbatsilent.engine.Havdalah
import app.shabbatsilent.engine.Place
import app.shabbatsilent.engine.Problem
import app.shabbatsilent.engine.QuietWindow
import app.shabbatsilent.engine.Settings
import app.shabbatsilent.engine.Spelling
import app.shabbatsilent.engine.YomTovDays
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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
            val candles = prefs.getLong("lock_candles", 0L).takeIf { it in start until end } ?: start
            return QuietWindow(
                Instant.ofEpochMilli(start), Instant.ofEpochMilli(end), days,
                candleLighting = Instant.ofEpochMilli(candles),
            )
        }
        set(value) = prefs.edit {
            putLong("lock_start", value?.start?.toEpochMilli() ?: 0L)
            putLong("lock_end", value?.end?.toEpochMilli() ?: 0L)
            putString("lock_days", value?.days?.joinToString(",") ?: "")
            putLong("lock_candles", value?.candleLighting?.toEpochMilli() ?: 0L)
        }

    /** The place the locked window was calculated for, to explain why a new one isn't used yet. */
    var lockedPlaceName: String?
        get() = prefs.getString("lock_place", null)
        set(value) = prefs.edit { putString("lock_place", value) }

    /** The minhag settings. */
    var settings: Settings
        get() = Settings(
            candleLightingMinutes = prefs.getInt("cl_minutes", -1).takeIf { it >= 0 },
            havdalah = when (prefs.getString("hav_type", null)) {
                "deg" -> Havdalah.Degrees(Double.fromBits(prefs.getLong("hav_degrees", 0L)))
                "min" -> Havdalah.Minutes(prefs.getInt("hav_minutes", 72))
                else -> Havdalah.DEFAULT
            },
            extraMinutesAfter = prefs.getInt("extra_after", 0),
            earlyShabbat = earlyShabbatTime.takeIf { prefs.getBoolean("early_on", false) },
            includeYomTov = prefs.getBoolean("include_yt", true),
            yomTovDays = enumOr(prefs.getString("yt_days", null), YomTovDays.AUTOMATIC),
            spelling = enumOr(prefs.getString("spelling", null), Spelling.MODERN),
            specialShabbatTags = prefs.getBoolean("tags", true),
        )
        set(value) = prefs.edit {
            putInt("cl_minutes", value.candleLightingMinutes ?: -1)
            when (val h = value.havdalah) {
                is Havdalah.Degrees -> { putString("hav_type", "deg"); putLong("hav_degrees", h.degrees.toRawBits()) }
                is Havdalah.Minutes -> { putString("hav_type", "min"); putInt("hav_minutes", h.minutes) }
            }
            putInt("extra_after", value.extraMinutesAfter)
            putBoolean("early_on", value.earlyShabbat != null)
            value.earlyShabbat?.let { putInt("early_time", it.toSecondOfDay()) }
            putBoolean("include_yt", value.includeYomTov)
            putString("yt_days", value.yomTovDays.name)
            putString("spelling", value.spelling.name)
            putBoolean("tags", value.specialShabbatTags)
        }

    /** The early Shabbat time, remembered while early Shabbat is switched off. */
    val earlyShabbatTime: LocalTime
        get() = runCatching { LocalTime.ofSecondOfDay(prefs.getInt("early_time", 19 * 3600).toLong()) }
            .getOrDefault(LocalTime.of(19, 0))

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    /** The user dismissed the "travel reminders" card. */
    var travelRemindersDismissed: Boolean
        get() = prefs.getBoolean("travel_dismissed", false)
        set(value) = prefs.edit { putBoolean("travel_dismissed", value) }

    /** The user chose "Not now" on the run-on-time setup step. */
    var setupSkipped: Boolean
        get() = prefs.getBoolean("setup_skipped", false)
        set(value) = prefs.edit { putBoolean("setup_skipped", value) }

    /** When the next alarm is due, to tell later whether it went off. */
    var alarmDue: Instant?
        get() = instant("alarm_due")
        set(value) = prefs.edit { putLong("alarm_due", value?.toEpochMilli() ?: 0L) }

    /** When the daily check last ran (or when watching started). */
    var lastDailyCheck: Instant?
        get() = instant("daily_check")
        set(value) = prefs.edit { putLong("daily_check", value?.toEpochMilli() ?: 0L) }

    /** A late or missed alarm, kept until the user dismisses it. */
    var alarmLate: Problem.AlarmLate?
        get() = instant("late_due")?.let { Problem.AlarmLate(it, prefs.getLong("late_minutes", -1L).takeIf { m -> m >= 0 }) }
        set(value) = prefs.edit {
            putLong("late_due", value?.due?.toEpochMilli() ?: 0L)
            putLong("late_minutes", value?.minutesLate ?: -1L)
        }

    /** A gap in the daily check, kept until the user dismisses it. */
    var stalled: Problem.Stalled?
        get() {
            val since = instant("stall_since") ?: return null
            return Problem.Stalled(since, instant("stall_noticed") ?: since)
        }
        set(value) = prefs.edit {
            putLong("stall_since", value?.since?.toEpochMilli() ?: 0L)
            putLong("stall_noticed", value?.noticed?.toEpochMilli() ?: 0L)
        }

    /** The last warning notification: which problems, and when. */
    var warnedKey: String?
        get() = prefs.getString("warned_key", null)
        set(value) = prefs.edit { putString("warned_key", value) }
    var warnedAt: Instant?
        get() = instant("warned_at")
        set(value) = prefs.edit { putLong("warned_at", value?.toEpochMilli() ?: 0L) }

    private fun instant(key: String): Instant? =
        prefs.getLong(key, 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
}
