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
     */
    fun plan(
        now: Instant,
        result: WindowResult,
        enabled: Boolean,
        testUntil: Instant? = null,
        earlyStart: Duration = Duration.ZERO,
    ): Plan {
        val window = (result as? WindowResult.Found)?.window
        val unavailable = result as? WindowResult.Unavailable

        if (testUntil != null && now.isBefore(testUntil)) {
            return Plan(active = true, wakeAt = testUntil, window = window, unavailable = unavailable, testing = true)
        }
        if (!enabled || window == null) {
            return Plan(active = false, wakeAt = null, window = window, unavailable = unavailable)
        }

        val effectiveStart = window.start.minus(earlyStart)
        return if (!now.isBefore(effectiveStart) && now.isBefore(window.end)) {
            Plan(active = true, wakeAt = window.end, window = window, unavailable = null)
        } else {
            Plan(active = false, wakeAt = effectiveStart, window = window, unavailable = null)
        }
    }
}
