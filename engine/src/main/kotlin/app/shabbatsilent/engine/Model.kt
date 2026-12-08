package app.shabbatsilent.engine

import java.time.Instant
import java.time.LocalDate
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
enum class HavdalahOpinion {
    /** Sun 8.5 degrees below the horizon (tzeit hakochavim). The common default. */
    DEGREES_8_5,
    /** Fixed minutes after sea-level sunset. */
    MINUTES_42,
    MINUTES_50,
    MINUTES_72,
}

data class Settings(
    /**
     * Minutes before sunset that the quiet window starts.
     * null means automatic: 40 in Jerusalem, 18 everywhere else.
     */
    val candleLightingMinutes: Int? = null,
    val havdalah: HavdalahOpinion = HavdalahOpinion.DEGREES_8_5,
    /** When false, only Shabbat is silenced, never Yom Tov. */
    val includeYomTov: Boolean = true,
)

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
) {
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
