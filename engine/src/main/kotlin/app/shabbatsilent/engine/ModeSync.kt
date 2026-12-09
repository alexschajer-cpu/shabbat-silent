package app.shabbatsilent.engine

import java.time.Instant

/** The app's system mode, as far as syncing it is concerned. Implemented by the Android app. */
interface ModeControl {
    /**
     * Whether the mode is on right now, including a switch made by hand in Quick Settings.
     * Null where Android can't report it (before Android 15).
     */
    val isOn: Boolean?

    /** Asks Android for the mode to be on or off. A switch made by hand still wins. */
    fun setOn(on: Boolean)

    /**
     * Sets the mode's name and the line under it. Returns true if anything changed.
     * Careful: on Android, changing them makes the system forget what [setOn] last sent.
     */
    fun setLabels(name: String, line: ModeLine): Boolean
}

/** What the line under the mode's name says. The app turns it into text. */
sealed interface ModeLine {
    data class Test(val until: Instant, val turnedOff: Boolean) : ModeLine
    data object TurnedOnByHand : ModeLine
    data object TurnedOffByHand : ModeLine
    data object Paused : ModeLine
    data object NoTimes : ModeLine
    data class Until(val end: Instant) : ModeLine
    data class Range(val start: Instant, val end: Instant) : ModeLine
}

object ModeSync {

    /**
     * Brings the mode in line with [plan].
     *
     * The wanted state is sent every time, not only when it changes. Android ignores a repeat
     * of the same state, and keeps a switch made by hand as a separate override that a
     * repeat doesn't undo. Sending every time repairs any case where Android has dropped the
     * state (for example when the mode is re-enabled in Settings), without the app having to
     * know about it.
     */
    fun apply(plan: Plan, mode: ModeControl, name: String, automatic: Boolean) {
        mode.setOn(plan.active)
        val changed = mode.setLabels(name, line(plan, mode.isOn, automatic))
        // Changing the labels made Android forget the state: send it again.
        if (changed) mode.setOn(plan.active)
    }

    /** @param isOn the mode's real state, or null where Android can't report it. */
    fun line(plan: Plan, isOn: Boolean?, automatic: Boolean): ModeLine {
        val window = plan.window
        return when {
            plan.testing && plan.wakeAt != null -> ModeLine.Test(plan.wakeAt, turnedOff = isOn == false)
            isOn == true && !plan.active -> ModeLine.TurnedOnByHand
            isOn == false && plan.active -> ModeLine.TurnedOffByHand
            !automatic -> ModeLine.Paused
            window == null -> ModeLine.NoTimes
            plan.active -> ModeLine.Until(window.end)
            else -> ModeLine.Range(window.start, window.end)
        }
    }
}
