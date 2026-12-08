package app.shabbatsilent.engine

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

class ShabbatWindowsTest {

    private val london = Place("London", 51.5074, -0.1278, ZoneId.of("Europe/London"), inIsrael = false)
    private val jerusalem = Place("Jerusalem", 31.7683, 35.2137, ZoneId.of("Asia/Jerusalem"), inIsrael = true)
    private val telAviv = Place("Tel Aviv", 32.0853, 34.7818, ZoneId.of("Asia/Jerusalem"), inIsrael = true)
    private val newYork = Place("New York", 40.7128, -74.0060, ZoneId.of("America/New_York"), inIsrael = false)
    private val tromso = Place("Tromso", 69.6492, 18.9553, ZoneId.of("Europe/Oslo"), inIsrael = false)
    private val reykjavik = Place("Reykjavik", 64.1466, -21.9426, ZoneId.of("Atlantic/Reykjavik"), inIsrael = false)

    private fun at(place: Place, local: String): Instant =
        ZonedDateTime.of(java.time.LocalDateTime.parse(local), place.zoneId).toInstant()

    private fun window(place: Place, now: Instant, settings: Settings = Settings()): QuietWindow =
        when (val r = ShabbatWindows.next(now, place, settings)) {
            is WindowResult.Found -> r.window
            is WindowResult.Unavailable -> fail("Expected a window, got $r")
        }

    private fun assertNear(expected: Instant, actual: Instant, minutes: Long = 1) =
        assertTrue(
            Duration.between(expected, actual).abs() <= Duration.ofMinutes(minutes),
            "Expected about $expected, got $actual",
        )

    @Test fun `regular London Shabbat in December`() {
        val w = window(london, at(london, "2026-12-08T18:00"))
        // Sunset about 15:51, so candle lighting 15:33. Tzeit 8.5 degrees about 16:50.
        assertNear(at(london, "2026-12-11T15:33"), w.start)
        assertNear(at(london, "2026-12-12T16:50"), w.end)
        assertEquals(listOf(LocalDate.of(2026, 12, 12)), w.days)
    }

    @Test fun `times are rounded the safe way to whole minutes`() {
        val w = window(london, at(london, "2026-12-08T18:00"))
        assertEquals(0, w.start.epochSecond % 60)
        assertEquals(0, w.end.epochSecond % 60)
    }

    @Test fun `during Shabbat the current window is returned`() {
        val before = window(london, at(london, "2026-12-08T18:00"))
        assertEquals(before, window(london, at(london, "2026-12-12T12:00")))
        assertEquals(before, window(london, before.start))
    }

    @Test fun `at havdalah the next week's window is returned`() {
        val first = window(london, at(london, "2026-12-08T18:00"))
        val next = window(london, first.end)
        assertEquals(listOf(LocalDate.of(2026, 12, 19)), next.days)
    }

    @Test fun `Rosh Hashana after Shabbat merges into one window in the diaspora`() {
        val w = window(london, at(london, "2026-09-08T12:00"))
        assertEquals(listOf(LocalDate.of(2026, 9, 12), LocalDate.of(2026, 9, 13)), w.days)
        assertEquals(LocalDate.of(2026, 9, 11), w.start.atZone(london.zoneId).toLocalDate())
    }

    @Test fun `Sukkot is two days in the diaspora and one in Israel`() {
        val diaspora = window(london, at(london, "2026-09-24T12:00"))
        assertEquals(listOf(LocalDate.of(2026, 9, 26), LocalDate.of(2026, 9, 27)), diaspora.days)

        val israel = window(jerusalem, at(jerusalem, "2026-09-24T12:00"))
        assertEquals(listOf(LocalDate.of(2026, 9, 26)), israel.days)
    }

    @Test fun `Yom Kippur on a weekday is included by default`() {
        val w = window(london, at(london, "2026-09-20T12:00"))
        assertEquals(listOf(LocalDate.of(2026, 9, 21)), w.days)
    }

    @Test fun `with Yom Tov off only Shabbat is silenced`() {
        val settings = Settings(includeYomTov = false)
        // Yom Kippur (Monday) is skipped; the next window is Shabbat.
        val w = window(london, at(london, "2026-09-20T12:00"), settings)
        assertEquals(listOf(LocalDate.of(2026, 9, 26)), w.days)
        // Rosh Hashana Sunday is not merged in.
        val rh = window(london, at(london, "2026-09-08T12:00"), settings)
        assertEquals(listOf(LocalDate.of(2026, 9, 12)), rh.days)
    }

    @Test fun `candle lighting is 40 minutes in Jerusalem and 18 elsewhere`() {
        assertEquals(40, ShabbatWindows.candleLightingMinutes(jerusalem, Settings()))
        assertEquals(18, ShabbatWindows.candleLightingMinutes(telAviv, Settings()))
        assertEquals(18, ShabbatWindows.candleLightingMinutes(london, Settings()))
        assertEquals(30, ShabbatWindows.candleLightingMinutes(jerusalem, Settings(candleLightingMinutes = 30)))
    }

    @Test fun `fixed-minute havdalah opinions are measured from sunset`() {
        val now = at(london, "2026-12-08T18:00")
        val m42 = window(london, now, Settings(havdalah = HavdalahOpinion.MINUTES_42)).end
        val m72 = window(london, now, Settings(havdalah = HavdalahOpinion.MINUTES_72)).end
        assertNear(m42.plus(Duration.ofMinutes(30)), m72)
    }

    @Test fun `polar night reports no sunset for an upcoming date`() {
        val now = at(tromso, "2026-12-08T12:00")
        val r = assertIs<WindowResult.Unavailable>(ShabbatWindows.next(now, tromso, Settings()))
        assertEquals(WindowResult.Reason.NO_SUNSET, r.reason)
        assertTrue(!r.date.isBefore(LocalDate.of(2026, 12, 7)), "Should not report a past date: ${r.date}")
    }

    @Test fun `white nights fall back to 72 minutes and say so`() {
        val now = at(reykjavik, "2027-06-14T12:00")
        val fallback = window(reykjavik, now)
        assertTrue(fallback.havdalahFallback, "Should be marked as a fallback")
        val explicit72 = window(reykjavik, now, Settings(havdalah = HavdalahOpinion.MINUTES_72))
        assertEquals(explicit72.end, fallback.end)
        assertEquals(false, explicit72.havdalahFallback)
    }

    @Test fun `normal latitudes never use the fallback`() {
        var now = at(london, "2027-01-01T00:00")
        repeat(60) {
            val w = window(london, now)
            assertEquals(false, w.havdalahFallback, "London ${w.days}")
            now = w.end
        }
    }

    @Test fun `havdalah after midnight is still found from the next civil day`() {
        val settings = Settings(havdalah = HavdalahOpinion.MINUTES_72)
        val w = window(reykjavik, at(reykjavik, "2027-06-14T12:00"), settings)
        assertTrue(w.end.atZone(reykjavik.zoneId).toLocalDate().isAfter(w.days.last()), "End should be after midnight")
        val justAfterMidnight = w.end.minus(Duration.ofMinutes(10))
        assertEquals(w, window(reykjavik, justAfterMidnight, settings))
    }

    @Test fun `every window over two years is well formed`() {
        for (place in listOf(london, jerusalem, telAviv, newYork)) {
            var now = at(place, "2026-01-01T00:00")
            val stop = at(place, "2028-01-01T00:00")
            var count = 0
            while (now.isBefore(stop)) {
                val w = window(place, now)
                val hours = Duration.between(w.start, w.end).toHours()
                assertTrue(hours in 24..74, "${place.name} ${w.days}: $hours hours")
                assertEquals(
                    w.days.first().minusDays(1),
                    w.start.atZone(place.zoneId).toLocalDate(),
                    "${place.name} ${w.days}: should start the evening before",
                )
                w.days.zipWithNext().forEach { (a, b) -> assertEquals(a.plusDays(1), b, "${place.name} ${w.days}") }
                assertTrue(w.days.size <= 3, "${place.name} ${w.days}: more than 3 days")
                assertTrue(w.start.isAfter(now) || now in w, "${place.name}: window should not be in the past")
                now = w.end
                count++
            }
            // About 104 Shabbatot plus Yom Tov days that fall on weekdays.
            assertTrue(count in 104..140, "${place.name}: $count windows")
        }
    }
}
