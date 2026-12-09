package app.shabbatsilent.engine

import java.time.Duration
import java.time.Instant

/** Something that may stop the phone being silenced, or silenced on time. */
sealed interface Problem {
    /** The app no longer has Modes (Do Not Disturb) access. */
    data object NoAccess : Problem

    /** The user deleted the mode. The app doesn't recreate it without asking. */
    data object ModeDeleted : Problem

    /** "Allow Shabbat mode" is switched off in the phone's Modes settings. */
    data object DisabledInSettings : Problem

    /** The phone restricts the app in the background (battery "Restricted"). */
    data object BackgroundRestricted : Problem

    /** The daily check didn't run from [since] until [noticed]: something stopped the app. */
    data class Stalled(val since: Instant, val noticed: Instant) : Problem

    /** The alarm due at [due] went off [minutesLate] minutes late, or not at all (null). */
    data class AlarmLate(val due: Instant, val minutesLate: Long?) : Problem

    /** No exact-alarm permission: the switch can be minutes late (the app starts early to compensate). */
    data object InexactAlarms : Problem

    /** Android may pause the app if it isn't opened for a few months, which cancels its alarms. */
    data object MayBePaused : Problem

    /** Battery optimisation is on: some phones then put the app to sleep and drop its alarms. */
    data object BatteryOptimised : Problem

    /** Problems worth a notification. The others are setup advice, shown in the app. */
    val serious: Boolean get() = this !in SETUP

    companion object {
        /** Phone settings the setup step asks for. */
        val SETUP: Set<Problem> = setOf(InexactAlarms, MayBePaused, BatteryOptimised)
    }
}

data class HealthInput(
    val automatic: Boolean,
    val hasAccess: Boolean,
    val modeDeleted: Boolean,
    val disabledInSettings: Boolean,
    val exactAlarms: Boolean,
    val mayBePaused: Boolean,
    val batteryOptimised: Boolean,
    val backgroundRestricted: Boolean,
    /** Stored notices, kept until the user dismisses them. */
    val stalled: Problem.Stalled?,
    val alarmLate: Problem.AlarmLate?,
)

/** Decides what counts as a problem and when to warn. No Android here, so it can be tested. */
object Health {
    /** The daily check normally runs every day; standby can push it to about two. */
    val STALL_AFTER: Duration = Duration.ofDays(3)

    /** An exact alarm later than this is reported. */
    val LATE_EXACT: Duration = Duration.ofMinutes(5)

    /** An alarm that hasn't gone off this long after it was due counts as missed. */
    val MISSED_EXACT: Duration = Duration.ofMinutes(15)
    val MISSED_INEXACT: Duration = Duration.ofMinutes(60)

    private val REMIND_BEFORE: Duration = Duration.ofHours(24)

    fun problems(i: HealthInput): List<Problem> {
        if (!i.automatic) return emptyList()
        return buildList {
            if (!i.hasAccess) add(Problem.NoAccess)
            if (i.hasAccess && i.modeDeleted) add(Problem.ModeDeleted)
            if (i.disabledInSettings) add(Problem.DisabledInSettings)
            if (i.backgroundRestricted) add(Problem.BackgroundRestricted)
            i.stalled?.let(::add)
            i.alarmLate?.let(::add)
            if (!i.exactAlarms) add(Problem.InexactAlarms)
            if (i.mayBePaused) add(Problem.MayBePaused)
            if (i.batteryOptimised) add(Problem.BatteryOptimised)
        }
    }

    /**
     * Whether the daily check has stopped: it last ran at [lastCheck]. Time before the phone
     * last started ([bootedAt]) doesn't count, since the phone may simply have been off.
     */
    fun stalled(lastCheck: Instant, bootedAt: Instant, now: Instant): Boolean =
        Duration.between(maxOf(lastCheck, bootedAt), now) > STALL_AFTER

    /**
     * Whether the alarm due at [due] has been missed: it should have gone off by [now] and
     * hasn't. Not if the phone started after it was due (it was off, or restarting).
     */
    fun missed(due: Instant?, now: Instant, bootedAt: Instant, exact: Boolean): Boolean =
        due != null && due.isAfter(bootedAt) &&
            now.isAfter(due.plus(if (exact) MISSED_EXACT else MISSED_INEXACT))

    /** Minutes late, if an alarm due at [due] that went off at [firedAt] is late enough to report. */
    fun lateness(due: Instant, firedAt: Instant, exact: Boolean): Long? {
        if (!exact) return null // Inexact alarms are allowed to be late; the app starts early instead.
        val late = Duration.between(due, firedAt)
        return if (late > LATE_EXACT) late.toMinutes() else null
    }

    /** Identifies a set of problems, to tell whether it's changed since the last warning. */
    fun key(problems: List<Problem>): String = problems.map { it.toString() }.sorted().joinToString("|")

    /**
     * Whether to post a warning now. Never during Shabbat ([active]). Otherwise as soon as the
     * set of serious problems changes, and once more in the day before the next Shabbat
     * ([nextStart]) if they still aren't fixed.
     */
    fun shouldWarn(
        serious: List<Problem>,
        active: Boolean,
        nextStart: Instant?,
        now: Instant,
        lastKey: String?,
        lastAt: Instant?,
    ): Boolean {
        if (serious.isEmpty() || active) return false
        if (key(serious) != lastKey) return true
        val soon = nextStart != null && nextStart.isAfter(now) && Duration.between(now, nextStart) <= REMIND_BEFORE
        val remindedRecently = lastAt != null && Duration.between(lastAt, now) <= REMIND_BEFORE
        return soon && !remindedRecently
    }
}
