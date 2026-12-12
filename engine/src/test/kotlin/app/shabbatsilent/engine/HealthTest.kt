package app.shabbatsilent.engine

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HealthTest {
    private val now = Instant.parse("2026-12-10T12:00:00Z")
    private fun ago(h: Long) = now.minus(Duration.ofHours(h))
    private fun later(h: Long) = now.plus(Duration.ofHours(h))

    private val healthy = HealthInput(
        automatic = true, hasAccess = true, modeDeleted = false, disabledInSettings = false, exactAlarms = true,
        mayBePaused = false, batteryOptimised = false, backgroundRestricted = false, stalled = null, alarmLate = null,
    )

    @Test fun `nothing wrong`() = assertEquals(emptyList(), Health.problems(healthy))

    @Test fun `nothing is a problem while switching is off`() =
        assertEquals(emptyList(), Health.problems(healthy.copy(automatic = false, hasAccess = false)))

    @Test fun `setup advice is not serious`() {
        val p = Health.problems(healthy.copy(exactAlarms = false, mayBePaused = true, batteryOptimised = true))
        assertEquals(listOf(Problem.InexactAlarms, Problem.MayBePaused, Problem.BatteryOptimised), p)
        assertTrue(p.none { it.serious })
    }

    @Test fun `lost access and restrictions are serious`() {
        val p = Health.problems(healthy.copy(hasAccess = false, backgroundRestricted = true))
        assertTrue(p.all { it.serious })
    }

    @Test fun `a deleted mode is serious`() {
        val p = Health.problems(healthy.copy(modeDeleted = true))
        assertEquals(listOf<Problem>(Problem.ModeDeleted), p)
        assertTrue(p.single().serious)
    }

    @Test fun `without access, only the access problem`() =
        assertEquals(listOf<Problem>(Problem.NoAccess), Health.problems(healthy.copy(hasAccess = false, modeDeleted = true)))

    @Test fun `a deleted mode doesn't matter while switching is off`() =
        assertEquals(emptyList(), Health.problems(healthy.copy(automatic = false, modeDeleted = true)))

    // Daily check

    @Test fun `a day or two without a check is normal`() =
        assertFalse(Health.stalled(lastCheck = ago(60), bootedAt = ago(500), now = now))

    @Test fun `over three days without a check is a stall`() =
        assertTrue(Health.stalled(lastCheck = ago(80), bootedAt = ago(500), now = now))

    @Test fun `time the phone was off doesn't count`() =
        assertFalse(Health.stalled(lastCheck = ago(200), bootedAt = ago(10), now = now))

    // Alarms

    @Test fun `an alarm a few minutes overdue isn't missed yet`() =
        assertFalse(Health.missed(due = now.minusSeconds(600), now = now, bootedAt = ago(100), exact = true))

    @Test fun `an exact alarm 15 minutes overdue is missed`() =
        assertTrue(Health.missed(due = now.minusSeconds(16 * 60), now = now, bootedAt = ago(100), exact = true))

    @Test fun `an inexact alarm gets an hour`() {
        assertFalse(Health.missed(due = ago(0).minusSeconds(30 * 60), now = now, bootedAt = ago(100), exact = false))
        assertTrue(Health.missed(due = ago(2), now = now, bootedAt = ago(100), exact = false))
    }

    @Test fun `not missed if the phone was off when it was due`() =
        assertFalse(Health.missed(due = ago(5), now = now, bootedAt = ago(1), exact = true))

    @Test fun `no alarm, nothing missed`() =
        assertFalse(Health.missed(due = null, now = now, bootedAt = ago(100), exact = true))

    @Test fun `lateness is reported only for exact alarms over 5 minutes`() {
        assertNull(Health.lateness(now, now.plusSeconds(120), exact = true))
        assertEquals(12, Health.lateness(now, now.plusSeconds(12 * 60), exact = true))
        assertNull(Health.lateness(now, now.plusSeconds(30 * 60), exact = false))
    }

    // Warnings

    private val lost = listOf<Problem>(Problem.NoAccess)

    @Test fun `warn when a problem appears`() =
        assertTrue(Health.shouldWarn(lost, active = false, nextStart = later(100), now = now, lastKey = null, lastAt = null))

    @Test fun `never warn during Shabbat`() =
        assertFalse(Health.shouldWarn(lost, active = true, nextStart = null, now = now, lastKey = null, lastAt = null))

    @Test fun `no warning without a serious problem`() =
        assertFalse(Health.shouldWarn(emptyList(), active = false, nextStart = later(5), now = now, lastKey = null, lastAt = null))

    @Test fun `don't repeat the same warning midweek`() =
        assertFalse(Health.shouldWarn(lost, false, later(100), now, lastKey = Health.key(lost), lastAt = ago(30)))

    @Test fun `remind once in the day before Shabbat`() {
        assertTrue(Health.shouldWarn(lost, false, later(10), now, lastKey = Health.key(lost), lastAt = ago(30)))
        assertFalse(Health.shouldWarn(lost, false, later(10), now, lastKey = Health.key(lost), lastAt = ago(3)))
    }

    @Test fun `a new problem warns again`() {
        val more = lost + Problem.BackgroundRestricted
        assertTrue(Health.shouldWarn(more, false, later(100), now, lastKey = Health.key(lost), lastAt = ago(1)))
    }
}
