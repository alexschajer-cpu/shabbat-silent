package app.shabbatsilent.engine

import java.time.Duration
import java.time.Instant

/**
 * What the app should do right now: whether the mode should be on, and when to wake up next.
 *
 * The app never "remembers" where it is in the week. Every time it wakes (an alarm, a reboot,
 * a time zone change, the daily check) it asks the planner afresh, so a missed or duplicated
 * alarm corrects itself at the next wake-up.
 */
data class Plan(
    val active: Boolean,
    /** When to wake up and plan again. Null when there's nothing to wait for. */
    val wakeAt: Instant?,
    /** The window the plan is about (current or next), for display. */
    val window: QuietWindow?,
    /** Set when times can't be calculated here. */
    val unavailable: WindowResult.Unavailable?,
    /** True while a short test activation is running. */
    val testing: Boolean = false,
)

object SchedulePlanner {

    /**
     * @param enabled the user's "automatic" switch.
     * @param testUntil end of a manual test activation, if one is running.
     * @param earlyStart how much earlier than candle lighting to treat the window as started.
     *   Zero with exact alarms. Without them Android may deliver the start alarm up to this
     *   much early, and turning on a little early is the safe direction.
     * @param locked the window that was active at the last wake-up. From its candle lighting
     *   until it ends it wins over [result], so a change of place or settings during Shabbat
     *   can never end it early; it can only make it longer. Shorter times apply from the next
     *   window.
     */
    fun plan(
        now: Instant,
        result: WindowResult,
        enabled: Boolean,
        testUntil: Instant? = null,
        earlyStart: Duration = Duration.ZERO,
        locked: QuietWindow? = null,
    ): Plan {
        val window = (result as? WindowResult.Found)?.window
        val unavailable = result as? WindowResult.Unavailable

        if (testUntil != null && now.isBefore(testUntil)) {
            return Plan(active = true, wakeAt = testUntil, window = window, unavailable = unavailable, testing = true)
        }
        if (!enabled) {
            return Plan(active = false, wakeAt = null, window = window, unavailable = unavailable)
        }
        // Never end Shabbat early: from candle lighting to havdalah the locked window holds,
        // and a change can only make it longer (when the new calculation is for the same days
        // and ends later). Before candle lighting, the new calculation decides, so switching
        // early Shabbat off takes effect.
        if (locked != null && !now.isBefore(locked.candleLighting) && now.isBefore(locked.end)) {
            val longer = window?.takeIf { w -> w.days.any { it in locked.days } && w.end.isAfter(locked.end) }
            val held = if (longer != null) locked.copy(end = longer.end) else locked
            return Plan(active = true, wakeAt = held.end, window = held, unavailable = null)
        }
        if (window == null) {
            return Plan(active = false, wakeAt = null, window = null, unavailable = unavailable)
        }

        val effectiveStart = window.start.minus(earlyStart)
        return if (!now.isBefore(effectiveStart) && now.isBefore(window.end)) {
            Plan(active = true, wakeAt = window.end, window = window, unavailable = null)
        } else {
            Plan(active = false, wakeAt = effectiveStart, window = window, unavailable = null)
        }
    }
}
