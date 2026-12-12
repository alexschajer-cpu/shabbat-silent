package app.shabbatsilent.engine

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests the sync against a model of how Android 15+ treats an app's mode (ZenModeConfig.ZenRule
 * and ZenModeHelper in AOSP): the app's condition, a separate override for switches made by
 * hand, and the condition being dropped when the app updates the rule or the user re-enables it.
 */
class ModeSyncTest {

    private class FakeAndroidMode : ModeControl {
        enum class Override { NONE, ACTIVATE, DEACTIVATE }

        var condition: Boolean? = null
        var override = Override.NONE
        var name = "Shabbat"
        var line: ModeLine? = null

        override val isOn: Boolean
            get() = when (override) {
                Override.ACTIVATE -> true
                Override.DEACTIVATE -> false
                Override.NONE -> condition == true
            }

        override fun setOn(on: Boolean) {
            if (condition == on) return // Android skips an identical condition.
            condition = on
            // reconsiderConditionOverride: the owner takes over once both agree.
            if (override == Override.ACTIVATE && on) override = Override.NONE
            if (override == Override.DEACTIVATE && !on) override = Override.NONE
        }

        override fun setLabels(name: String, line: ModeLine): Boolean {
            if (this.name == name && this.line == line) return false
            this.name = name
            this.line = line
            condition = null // An app-origin updateAutomaticZenRule drops the condition.
            return true
        }

        /** Tapping the mode in Quick Settings. */
        fun userSwitch(on: Boolean) {
            override = Override.NONE
            if (on && !isOn) override = Override.ACTIVATE
            if (!on && isOn) override = Override.DEACTIVATE
        }

        /** "Allow Shabbat mode" switched off and on again in Settings. */
        fun userReEnables() {
            condition = null
            override = Override.NONE
        }
    }

    private val start = Instant.parse("2026-12-11T15:33:00Z")
    private val end = Instant.parse("2026-12-12T16:50:00Z")
    private val window = QuietWindow(start, end, emptyList())

    private fun planAt(now: Instant, testUntil: Instant? = null) =
        SchedulePlanner.plan(now, WindowResult.Found(window), enabled = true, testUntil = testUntil)

    private val tuesday = Instant.parse("2026-12-08T20:00:00Z")
    private val friday = Instant.parse("2026-12-11T15:33:00Z")
    private val saturday = Instant.parse("2026-12-12T10:00:00Z")
    private val afterHavdalah = Instant.parse("2026-12-12T16:50:00Z")

    private fun FakeAndroidMode.sync(now: Instant, testUntil: Instant? = null) =
        ModeSync.apply(planAt(now, testUntil), this, "Shabbat Mikeitz", automatic = true)

    @Test fun turnsOnAtCandleLightingAndStaysOnWhenTheLineChanges() {
        // The 0.3.x bug: the line changed straight after switching on, which dropped the state.
        val mode = FakeAndroidMode()
        mode.sync(tuesday)
        assertFalse(mode.isOn)
        mode.sync(friday)
        assertTrue(mode.isOn)
        assertEquals(ModeLine.Until(end), mode.line)
        mode.sync(saturday)
        assertTrue(mode.isOn)
        mode.sync(afterHavdalah)
        assertFalse(mode.isOn)
    }

    @Test fun testTurnsOnAndOff() {
        val mode = FakeAndroidMode()
        mode.sync(tuesday)
        val until = tuesday.plusSeconds(120)
        mode.sync(tuesday, testUntil = until)
        assertTrue(mode.isOn)
        assertEquals(ModeLine.Test(until, turnedOff = false), mode.line)
        mode.sync(until, testUntil = until)
        assertFalse(mode.isOn)
    }

    @Test fun turnedOffByHandDuringShabbatStaysOff() {
        val mode = FakeAndroidMode()
        mode.sync(friday)
        mode.userSwitch(false)
        repeat(3) { mode.sync(saturday) }
        assertFalse(mode.isOn)
        assertEquals(ModeLine.TurnedOffByHand, mode.line)
        // And next week it works again.
        mode.sync(afterHavdalah)
        mode.sync(friday)
        assertTrue(mode.isOn)
    }

    @Test fun turnedOnByHandOnAWeekdayStaysOn() {
        val mode = FakeAndroidMode()
        mode.sync(tuesday)
        mode.userSwitch(true)
        repeat(3) { mode.sync(tuesday) }
        assertTrue(mode.isOn)
        assertEquals(ModeLine.TurnedOnByHand, mode.line)
        // Shabbat takes over, and havdalah ends it.
        mode.sync(friday)
        assertTrue(mode.isOn)
        mode.sync(afterHavdalah)
        assertFalse(mode.isOn)
    }

    @Test fun reEnabledInSettingsDuringShabbatComesBackOn() {
        // Review finding: re-enabling drops the state; the old "send only on change" never resent it.
        val mode = FakeAndroidMode()
        mode.sync(friday)
        mode.userReEnables()
        assertFalse(mode.isOn)
        mode.sync(saturday)
        assertTrue(mode.isOn)
    }

    @Test fun lineWhereAndroidCantReportTheState() {
        val plan = planAt(friday)
        assertEquals(ModeLine.Until(end), ModeSync.line(plan, isOn = null, automatic = true))
        assertEquals(ModeLine.Range(start, end), ModeSync.line(planAt(tuesday), isOn = null, automatic = true))
        assertEquals(ModeLine.Paused, ModeSync.line(planAt(tuesday), isOn = null, automatic = false))
    }
}
