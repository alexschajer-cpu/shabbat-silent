package app.shabbatsilent.engine

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Where the zmanim are calculated for. */
data class Place(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: ZoneId,
    /** Israel keeps one day of Yom Tov, the diaspora two. */
    val inIsrael: Boolean,
)

/** When Shabbat / Yom Tov ends. */
sealed interface Havdalah {
    /** When the sun is this many degrees below the horizon. */
    data class Degrees(val degrees: Double) : Havdalah

    /** A fixed number of minutes after sea-level sunset. */
    data class Minutes(val minutes: Int) : Havdalah

    companion object {
        /** Tzeit hakochavim, 8.5 degrees: the common default (Google, very close to Chabad). */
        val DEFAULT: Havdalah = Degrees(8.5)

        /** The choices offered in settings, besides a custom number of minutes. */
        val CHOICES: List<Havdalah> = listOf(
            Degrees(8.5), Degrees(7.083), Degrees(16.1),
            Minutes(42), Minutes(50), Minutes(60), Minutes(72),
        )
    }
}

/** How many days of Yom Tov to keep. */
enum class YomTovDays {
    /** From the location: one in Israel, two elsewhere. */
    AUTOMATIC,
    /** One day everywhere (Israelis abroad). */
    ONE,
    /** Two days everywhere (visitors to Israel). */
    TWO,
}

/** How names are spelled: "Shabbat Mikeitz, Sukkot" or "Shabbos Mikeitz, Succos". */
enum class Spelling { MODERN, ASHKENAZI }

data class Settings(
    /**
     * Minutes before sunset that the quiet window starts.
     * null means automatic: 40 in Jerusalem, 18 everywhere else.
     */
    val candleLightingMinutes: Int? = null,
    val havdalah: Havdalah = Havdalah.DEFAULT,
    /** Extra quiet minutes after Shabbat ends. */
    val extraMinutesAfter: Int = 0,
    /**
     * Early Shabbat: on an ordinary Friday night the window starts at this local time if it
     * is earlier than candle lighting. null when off.
     */
    val earlyShabbat: LocalTime? = null,
    /** When false, only Shabbat is silenced, never Yom Tov. */
    val includeYomTov: Boolean = true,
    val yomTovDays: YomTovDays = YomTovDays.AUTOMATIC,
    val spelling: Spelling = Spelling.MODERN,
    /** Add "(Chanukah)", "(Shekalim)" and so on to the name of a Shabbat. */
    val specialShabbatTags: Boolean = true,
) {
    /** Whether to keep one day of Yom Tov (the Israel calendar) at [place]. */
    fun israelCalendar(place: Place): Boolean = when (yomTovDays) {
        YomTovDays.AUTOMATIC -> place.inIsrael
        YomTovDays.ONE -> true
        YomTovDays.TWO -> false
    }
}

/**
 * One continuous quiet period, from candle lighting to havdalah.
 * Back-to-back days (for example Yom Tov running into Shabbat) are merged into one window.
 */
data class QuietWindow(
    val start: Instant,
    val end: Instant,
    /** The civil dates whose daytime falls inside the window (Shabbat / Yom Tov days). */
    val days: List<LocalDate>,
    /**
     * True when the chosen havdalah opinion could not be calculated (in high-latitude summers
     * the sun never gets 8.5 degrees below the horizon) and 72 minutes after sunset was used
     * instead. The app should tell the user.
     */
    val havdalahFallback: Boolean = false,
    /**
     * Candle lighting for this window. Usually the same as [start]; later than it when early
     * Shabbat moved the start earlier. "Never end Shabbat early" protects from here on.
     */
    val candleLighting: Instant = start,
) {
    /** True when early Shabbat moved the start before candle lighting. */
    val earlyStart: Boolean get() = start.isBefore(candleLighting)

    init { require(end.isAfter(start)) { "Window must end after it starts: $start .. $end" } }

    operator fun contains(t: Instant): Boolean = !t.isBefore(start) && t.isBefore(end)
}

sealed interface WindowResult {
    data class Found(val window: QuietWindow) : WindowResult

    /**
     * Times cannot be calculated, for example near the poles where the sun does not set.
     * The app must tell the user instead of silently doing nothing.
     */
    data class Unavailable(val date: LocalDate, val reason: Reason) : WindowResult

    enum class Reason {
        NO_SUNSET,
        NOTHING_IN_RANGE,
        /** The user hasn't chosen a place yet. */
        NO_PLACE,
    }
}
