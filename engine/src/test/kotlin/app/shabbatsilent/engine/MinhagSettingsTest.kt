package app.shabbatsilent.engine

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The minhag settings in docs/minhag-settings.md. */
class MinhagSettingsTest {
    private val london = Place("London", 51.5074, -0.1278, ZoneId.of("Europe/London"), inIsrael = false)
    private val jerusalem = Place("Jerusalem", 31.7683, 35.2137, ZoneId.of("Asia/Jerusalem"), inIsrael = true)

    private fun window(now: String, settings: Settings, place: Place = london): QuietWindow =
        assertIs<WindowResult.Found>(ShabbatWindows.next(Instant.parse(now), place, settings)).window

    private fun local(t: Instant, place: Place = london): ZonedDateTime = t.atZone(place.zoneId)

    // --- Early Shabbat ------------------------------------------------------------------

    private val seven = Settings(earlyShabbat = LocalTime.of(19, 0))

    @Test fun earlyShabbatHasNoEffectInWinter() {
        val normal = window("2026-12-08T12:00:00Z", Settings())
        val early = window("2026-12-08T12:00:00Z", seven)
        assertEquals(normal, early)
        assertFalse(early.earlyStart)
    }

    @Test fun earlyShabbatMovesTheStartInSummer() {
        // Shabbat Korach, 3 July 2027: London candle lighting is about 21:03.
        val normal = window("2027-06-29T12:00:00Z", Settings())
        val early = window("2027-06-29T12:00:00Z", seven)
        assertEquals(LocalTime.of(19, 0), local(early.start).toLocalTime())
        assertEquals(LocalDate.of(2027, 7, 2), local(early.start).toLocalDate())
        assertEquals(normal.start, early.candleLighting)
        assertEquals(normal.end, early.end)
        assertTrue(early.earlyStart)
    }

    @Test fun earlyShabbatNotWhenSaturdayIsYomTov() {
        // Rosh Hashana 5787 starts Friday night 11 September 2026 (Saturday is Yom Tov).
        // London candle lighting is about 19:07, so 19:00 would otherwise move it.
        val normal = window("2026-09-08T12:00:00Z", Settings())
        val early = window("2026-09-08T12:00:00Z", seven)
        assertEquals(listOf(LocalDate.of(2026, 9, 12), LocalDate.of(2026, 9, 13)), early.days)
        assertTrue(local(normal.start).toLocalTime().isAfter(LocalTime.of(19, 0)))
        assertEquals(normal.start, early.start)
        assertFalse(early.earlyStart)
    }

    @Test fun earlyShabbatOnTheFridayBeforeRoshHashanaWeek() {
        // The ordinary Shabbat before, 5 September 2026: candle lighting about 19:20.
        val early = window("2026-09-01T12:00:00Z", seven)
        assertEquals(listOf(LocalDate.of(2026, 9, 5)), early.days)
        assertTrue(early.earlyStart)
    }

    @Test fun earlyShabbatNotWhenTheWindowStartsWithYomTovOnFriday() {
        // Pesach 5787: Thursday and Friday 22-23 April 2027 are Yom Tov, then Shabbat.
        val early = window("2027-04-19T12:00:00Z", seven)
        assertEquals(LocalDate.of(2027, 4, 22), early.days.first())
        assertFalse(early.earlyStart)
    }

    @Test fun switchingEarlyShabbatOffBeforeCandleLightingEndsTheSilence() {
        val early = window("2027-06-29T12:00:00Z", seven)
        val normal = WindowResult.Found(window("2027-06-29T12:00:00Z", Settings()))
        val at1930 = early.start.plusSeconds(30 * 60)
        val plan = SchedulePlanner.plan(at1930, normal, enabled = true, locked = early)
        assertFalse(plan.active)
        assertEquals(early.candleLighting, plan.wakeAt)
    }

    @Test fun switchingEarlyShabbatOffAfterCandleLightingChangesNothing() {
        val early = window("2027-06-29T12:00:00Z", seven)
        val afterCandles = early.candleLighting.plusSeconds(60)
        val normal = ShabbatWindows.next(afterCandles, london, Settings())
        val plan = SchedulePlanner.plan(afterCandles, normal, enabled = true, locked = early)
        assertTrue(plan.active)
        assertEquals(early.end, plan.wakeAt)
    }

    // --- Never end Shabbat early ----------------------------------------------------------

    @Test fun aShorterEndDuringShabbatWaitsForNextWeek() {
        val locked = window("2026-12-08T12:00:00Z", Settings()) // ends 16:50
        val shorter = Settings(havdalah = Havdalah.Minutes(42))
        for (now in listOf("2026-12-12T16:30:00Z", "2026-12-12T16:40:00Z")) {
            val t = Instant.parse(now)
            val plan = SchedulePlanner.plan(t, ShabbatWindows.next(t, london, shorter), enabled = true, locked = locked)
            assertTrue(plan.active, now)
            assertEquals(locked.end, plan.wakeAt, now)
        }
    }

    @Test fun aLaterEndDuringShabbatAppliesAtOnce() {
        val locked = window("2026-12-08T12:00:00Z", Settings())
        val later = Settings(havdalah = Havdalah.Minutes(72))
        val t = Instant.parse("2026-12-12T16:30:00Z")
        val fresh = ShabbatWindows.next(t, london, later)
        val plan = SchedulePlanner.plan(t, fresh, enabled = true, locked = locked)
        assertTrue(plan.active)
        assertEquals(assertIs<WindowResult.Found>(fresh).window.end, plan.wakeAt)
        assertTrue(plan.wakeAt!!.isAfter(locked.end))
    }

    // --- Candle lighting, havdalah, margin ------------------------------------------------

    @Test fun candleLightingMinutes() {
        val w18 = window("2026-12-08T12:00:00Z", Settings())
        val w30 = window("2026-12-08T12:00:00Z", Settings(candleLightingMinutes = 30))
        assertEquals(12 * 60L, w18.start.epochSecond - w30.start.epochSecond)
    }

    @Test fun havdalahByDegreesMatchesTheOldDefault() {
        // 15:33 to 16:50 for London this week, matching Google.
        val w = window("2026-12-08T12:00:00Z", Settings(havdalah = Havdalah.Degrees(8.5)))
        assertEquals(LocalTime.of(15, 33), local(w.start).toLocalTime())
        assertEquals(LocalTime.of(16, 50), local(w.end).toLocalTime())
    }

    @Test fun havdalahChoicesAreInOrder() {
        fun end(h: Havdalah) = window("2026-12-08T12:00:00Z", Settings(havdalah = h)).end
        val byDegrees = listOf(7.083, 8.5, 16.1).map { end(Havdalah.Degrees(it)) }
        val byMinutes = listOf(42, 50, 60, 72).map { end(Havdalah.Minutes(it)) }
        assertEquals(byDegrees.sorted(), byDegrees)
        assertEquals(byMinutes.sorted(), byMinutes)
        assertEquals(10 * 60L, byMinutes[2].epochSecond - byMinutes[1].epochSecond)
    }

    @Test fun safetyMarginExtendsTheEnd() {
        val w0 = window("2026-12-08T12:00:00Z", Settings())
        val w10 = window("2026-12-08T12:00:00Z", Settings(extraMinutesAfter = 10))
        assertEquals(w0.start, w10.start)
        assertEquals(10 * 60L, w10.end.epochSecond - w0.end.epochSecond)
    }

    @Test fun fallbackStillFlaggedWithTheMargin() {
        val reykjavik = Place("Reykjavik", 64.1466, -21.9426, ZoneId.of("Atlantic/Reykjavik"), inIsrael = false)
        val w = window("2027-06-14T12:00:00Z", Settings(extraMinutesAfter = 5), reykjavik)
        assertTrue(w.havdalahFallback)
    }

    // --- Yom Tov days ---------------------------------------------------------------------

    @Test fun yomTovDaysOverrideLocation() {
        // Shemini Atzeret 5787 is Saturday 3 October 2026; abroad, Simchat Torah is Sunday too.
        val now = "2026-09-29T12:00:00Z"
        assertEquals(1, window(now, Settings(), jerusalem).days.size)
        assertEquals(2, window(now, Settings(yomTovDays = YomTovDays.TWO), jerusalem).days.size)
        assertEquals(2, window(now, Settings()).days.size)
        assertEquals(1, window(now, Settings(yomTovDays = YomTovDays.ONE)).days.size)
    }

    // --- Names ----------------------------------------------------------------------------

    @Test fun spellingAndTags() {
        val days = listOf(LocalDate.of(2026, 12, 12))
        assertEquals("Shabbat Mikeitz (Chanukah)", WindowNames.title(days, false))
        assertEquals("Shabbos Mikeitz (Chanukah)", WindowNames.title(days, false, Settings(spelling = Spelling.ASHKENAZI)))
        assertEquals("Shabbat Mikeitz", WindowNames.title(days, false, Settings(specialShabbatTags = false)))
        assertEquals("Shavuos", WindowNames.title(listOf(LocalDate.of(2027, 6, 12)), false, Settings(spelling = Spelling.ASHKENAZI)))
        // Shabbat Hagadol 5787 is 17 April 2027 (Metzora).
        assertEquals("Shabbat Metzora (Hagadol)", WindowNames.title(listOf(LocalDate.of(2027, 4, 17)), false))
    }
}
