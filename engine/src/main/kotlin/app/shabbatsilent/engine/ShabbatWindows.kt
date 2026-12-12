package app.shabbatsilent.engine

import com.kosherjava.zmanim.AstronomicalCalendar
import com.kosherjava.zmanim.ZmanimCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.util.GeoLocation
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object ShabbatWindows {

    /** Far enough back to catch being inside a three-day Yom Tov + Shabbat block. */
    private const val LOOK_BACK_DAYS = 3L

    /** Used when the chosen havdalah opinion never occurs (high-latitude summers). */
    private const val FALLBACK_MINUTES = 72L

    /**
     * The quiet window that contains [now], or else the next one to start.
     *
     * Times are rounded the safe way: the start down to the minute, the end up to the minute.
     */
    fun next(now: Instant, place: Place, settings: Settings, searchDays: Int = 400): WindowResult {
        val today = now.atZone(place.zoneId).toLocalDate()
        val firstDay = today.minusDays(LOOK_BACK_DAYS)
        val lastDay = today.plusDays(searchDays.toLong())

        var day = firstDay
        while (!day.isAfter(lastDay)) {
            if (!isQuietDay(day, place, settings)) {
                day = day.plusDays(1)
                continue
            }
            // Collect a run of consecutive quiet days.
            val run = mutableListOf(day)
            while (isQuietDay(run.last().plusDays(1), place, settings)) run += run.last().plusDays(1)

            // A run whose last day was before yesterday is certainly over, even where havdalah
            // falls after midnight. Skip it without calculating: near the poles its times may be
            // undefined, and that must not block finding the next window.
            if (run.last().isBefore(today.minusDays(1))) {
                day = run.last().plusDays(1)
                continue
            }

            val eve = run.first().minusDays(1)
            val candles = candleLighting(eve, place, settings)
                ?: return WindowResult.Unavailable(eve, WindowResult.Reason.NO_SUNSET)
            val start = earlyStart(run, place, settings)?.takeIf { it.isBefore(candles) } ?: candles
            val (havdalah, fallback) = havdalah(run.last(), place, settings)
                ?: return WindowResult.Unavailable(run.last(), WindowResult.Reason.NO_SUNSET)
            val end = havdalah.plus(settings.extraMinutesAfter.toLong(), ChronoUnit.MINUTES)

            if (end.isAfter(now)) return WindowResult.Found(QuietWindow(start, end, run, fallback, candles))
            day = run.last().plusDays(1)
        }
        return WindowResult.Unavailable(lastDay, WindowResult.Reason.NOTHING_IN_RANGE)
    }

    /** True if [date]'s daytime is Shabbat, or Yom Tov when Yom Tov is included. */
    fun isQuietDay(date: LocalDate, place: Place, settings: Settings): Boolean =
        if (settings.includeYomTov) {
            JewishCalendar(date).apply { inIsrael = settings.israelCalendar(place) }.isAssurBemelacha
        } else {
            date.dayOfWeek == DayOfWeek.SATURDAY
        }

    /**
     * Early Shabbat applies only to an ordinary Friday night: the window starts on a Saturday
     * that isn't Yom Tov. Windows that start with Yom Tov (including Shavuot) don't move.
     */
    private fun earlyStart(run: List<LocalDate>, place: Place, settings: Settings): Instant? {
        val time = settings.earlyShabbat ?: return null
        val first = run.first()
        if (first.dayOfWeek != DayOfWeek.SATURDAY) return null
        val yomTov = JewishCalendar(first).apply { inIsrael = settings.israelCalendar(place) }.isYomTovAssurBemelacha
        if (yomTov) return null
        return first.minusDays(1).atTime(time).atZone(place.zoneId).toInstant().truncatedTo(ChronoUnit.MINUTES)
    }

    fun candleLightingMinutes(place: Place, settings: Settings): Int =
        settings.candleLightingMinutes ?: if (isJerusalem(place)) 40 else 18

    private fun calendar(date: LocalDate, place: Place) =
        ZmanimCalendar(GeoLocation(place.name, place.latitude, place.longitude, place.zoneId))
            .apply { localDate = date }

    private fun candleLighting(date: LocalDate, place: Place, settings: Settings): Instant? =
        calendar(date, place)
            .apply { candleLightingOffset = candleLightingMinutes(place, settings).toDouble() }
            .candleLighting
            ?.truncatedTo(ChronoUnit.MINUTES)

    /**
     * Havdalah for [date] (before the safety margin), and whether the 72-minute fallback was used.
     * Null only when there is no sunset at all.
     */
    private fun havdalah(date: LocalDate, place: Place, settings: Settings): Pair<Instant, Boolean>? {
        val cal = calendar(date, place)
        val sunset = cal.seaLevelSunset ?: return null
        val chosen = when (val h = settings.havdalah) {
            is Havdalah.Degrees -> cal.getSunsetOffsetByDegrees(AstronomicalCalendar.GEOMETRIC_ZENITH + h.degrees)
            is Havdalah.Minutes -> sunset.plus(h.minutes.toLong(), ChronoUnit.MINUTES)
        }
        return if (chosen != null) ceilToMinute(chosen) to false
        else ceilToMinute(sunset.plus(FALLBACK_MINUTES, ChronoUnit.MINUTES)) to true
    }

    private fun ceilToMinute(t: Instant): Instant {
        val floor = t.truncatedTo(ChronoUnit.MINUTES)
        return if (floor == t) t else floor.plus(1, ChronoUnit.MINUTES)
    }

    private fun isJerusalem(place: Place): Boolean =
        place.inIsrael && distanceKm(place.latitude, place.longitude, 31.7683, 35.2137) < 20.0

    private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
