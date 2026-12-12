package app.shabbatsilent.engine

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SchedulePlannerTest {

    private val start = Instant.parse("2026-12-11T15:33:00Z")
    private val end = Instant.parse("2026-12-12T16:50:00Z")
    private val found = WindowResult.Found(QuietWindow(start, end, listOf(LocalDate.of(2026, 12, 12))))
    private val minute = Duration.ofMinutes(1)

    @Test fun `before the window the mode is off and wakes at candle lighting`() {
        val p = SchedulePlanner.plan(start.minus(Duration.ofDays(2)), found, enabled = true)
        assertFalse(p.active)
        assertEquals(start, p.wakeAt)
    }

    @Test fun `at candle lighting the mode is on and wakes at havdalah`() {
        val p = SchedulePlanner.plan(start, found, enabled = true)
        assertTrue(p.active)
        assertEquals(end, p.wakeAt)
    }

    @Test fun `one millisecond early is still off, and wakes again at the start`() {
        val p = SchedulePlanner.plan(start.minusMillis(1), found, enabled = true)
        assertFalse(p.active)
        assertEquals(start, p.wakeAt)
    }

    @Test fun `without exact alarms the window may start a little early`() {
        val early = Duration.ofMinutes(10)
        val p = SchedulePlanner.plan(start.minus(Duration.ofMinutes(5)), found, enabled = true, earlyStart = early)
        assertTrue(p.active)
        val before = SchedulePlanner.plan(start.minus(Duration.ofDays(1)), found, enabled = true, earlyStart = early)
        assertEquals(start.minus(early), before.wakeAt)
    }

    @Test fun `automatic off means off with nothing to wake for`() {
        val p = SchedulePlanner.plan(start.plus(minute), found, enabled = false)
        assertFalse(p.active)
        assertNull(p.wakeAt)
    }

    @Test fun `a test activation turns on now and wakes when it ends`() {
        val now = start.minus(Duration.ofDays(2))
        val p = SchedulePlanner.plan(now, found, enabled = true, testUntil = now.plus(Duration.ofMinutes(2)))
        assertTrue(p.active)
        assertTrue(p.testing)
        assertEquals(now.plus(Duration.ofMinutes(2)), p.wakeAt)
    }

    @Test fun `a finished test is ignored`() {
        val now = start.minus(Duration.ofDays(2))
        val p = SchedulePlanner.plan(now, found, enabled = true, testUntil = now.minus(minute))
        assertFalse(p.active)
        assertFalse(p.testing)
        assertEquals(start, p.wakeAt)
    }

    @Test fun `tests work even with automatic off`() {
        val now = start.minus(Duration.ofDays(2))
        assertTrue(SchedulePlanner.plan(now, found, enabled = false, testUntil = now.plus(minute)).active)
    }

    @Test fun `unavailable times mean off and are reported`() {
        val r = WindowResult.Unavailable(LocalDate.of(2026, 12, 11), WindowResult.Reason.NO_SUNSET)
        val p = SchedulePlanner.plan(start, r, enabled = true)
        assertFalse(p.active)
        assertNull(p.wakeAt)
        assertEquals(r, p.unavailable)
    }

    @Test fun `walking a real month of wake-ups toggles exactly at each window edge`() {
        val london = Place("London", 51.5074, -0.1278, ZoneId.of("Europe/London"), inIsrael = false)
        var now = Instant.parse("2026-09-01T00:00:00Z")
        val transitions = mutableListOf<Pair<Instant, Boolean>>()
        var lastActive = false
        while (now.isBefore(Instant.parse("2026-10-15T00:00:00Z"))) {
            val p = SchedulePlanner.plan(now, ShabbatWindows.next(now, london, Settings()), enabled = true)
            if (p.active != lastActive) transitions += now to p.active
            lastActive = p.active
            now = p.wakeAt ?: break
        }
        // Alternates on/off, and every "on" is matched by an "off".
        transitions.zipWithNext().forEach { (a, b) -> assertTrue(a.second != b.second) }
        assertTrue(transitions.first().second)
        // Sept 1 to Oct 15 2026 in London: Sep 5, Sep 12-13 (Rosh Hashana), Sep 19,
        // Sep 21 (Yom Kippur), Sep 26-27 (Sukkot), Oct 3-4 (Shemini Atzeret), Oct 10 = 7 windows.
        assertEquals(7 * 2, transitions.size, transitions.joinToString("\n"))
    }
}

class WindowLockTest {
    private val london = Place("London", 51.5074, -0.1278, ZoneId.of("Europe/London"), inIsrael = false)
    private val newYork = Place("New York", 40.7128, -74.0060, ZoneId.of("America/New_York"), inIsrael = false)

    @Test fun `moving mid-Shabbat to where it ends later extends the window`() {
        val londonWindow = (ShabbatWindows.next(Instant.parse("2026-12-08T12:00:00Z"), london, Settings()) as WindowResult.Found).window
        // Saturday morning, after flying to New York, where Shabbat ends hours later.
        val now = Instant.parse("2026-12-12T15:00:00Z")
        val nyResult = ShabbatWindows.next(now, newYork, Settings()) as WindowResult.Found
        val p = SchedulePlanner.plan(now, nyResult, enabled = true, locked = londonWindow)
        assertTrue(p.active)
        assertEquals(nyResult.window.end, p.wakeAt)
        assertEquals(londonWindow.start, p.window?.start)
    }

    @Test fun `moving mid-Shabbat to where it ends earlier keeps the window`() {
        val nyWindow = (ShabbatWindows.next(Instant.parse("2026-12-08T12:00:00Z"), newYork, Settings()) as WindowResult.Found).window
        // Saturday, after flying to London, where Shabbat ended hours before New York's.
        val now = Instant.parse("2026-12-12T18:00:00Z")
        val p = SchedulePlanner.plan(now, ShabbatWindows.next(now, london, Settings()), enabled = true, locked = nyWindow)
        assertTrue(p.active)
        assertEquals(nyWindow.end, p.wakeAt)
    }

    @Test fun `after the locked window ends the new place takes over`() {
        val londonWindow = (ShabbatWindows.next(Instant.parse("2026-12-08T12:00:00Z"), london, Settings()) as WindowResult.Found).window
        val now = londonWindow.end
        val nyResult = ShabbatWindows.next(now, newYork, Settings())
        val p = SchedulePlanner.plan(now, nyResult, enabled = true, locked = londonWindow)
        // New York's Shabbat is still on at London's havdalah (16:50 GMT = 11:50 in New York).
        assertTrue(p.active)
        assertEquals((nyResult as WindowResult.Found).window, p.window)
    }

    @Test fun `a lock never turns the mode on outside its own window`() {
        val londonWindow = (ShabbatWindows.next(Instant.parse("2026-12-08T12:00:00Z"), london, Settings()) as WindowResult.Found).window
        val now = londonWindow.start.minus(Duration.ofHours(1))
        val p = SchedulePlanner.plan(now, ShabbatWindows.next(now, london, Settings()), enabled = true, locked = londonWindow)
        assertFalse(p.active)
    }

    @Test fun `with no place chosen, a lock still carries Shabbat through`() {
        val londonWindow = (ShabbatWindows.next(Instant.parse("2026-12-08T12:00:00Z"), london, Settings()) as WindowResult.Found).window
        val noPlace = WindowResult.Unavailable(LocalDate.of(2026, 12, 12), WindowResult.Reason.NO_PLACE)
        assertTrue(SchedulePlanner.plan(londonWindow.start.plusSeconds(60), noPlace, enabled = true, locked = londonWindow).active)
        assertFalse(SchedulePlanner.plan(londonWindow.end, noPlace, enabled = true, locked = londonWindow).active)
    }
}
