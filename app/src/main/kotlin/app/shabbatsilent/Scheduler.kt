package app.shabbatsilent

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import app.shabbatsilent.engine.ModeSync
import app.shabbatsilent.engine.Plan
import app.shabbatsilent.engine.SchedulePlanner
import app.shabbatsilent.engine.ShabbatWindows
import app.shabbatsilent.engine.WindowNames
import app.shabbatsilent.engine.WindowResult
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Brings the system in line with the plan: switches the mode and sets the next alarm.
 * Called on every wake-up (alarm, boot, time change, daily check, app opened). It is safe
 * to call any number of times.
 */
object Scheduler {

    /**
     * Without the exact-alarm permission Android may deliver alarms late, so the start alarm
     * is set this much early. Turning on a few minutes early is the safe direction.
     */
    private val INEXACT_EARLY_START: Duration = Duration.ofMinutes(10)

    /**
     * Only one run at a time: the daily check runs on a background thread while alarms,
     * system events and the screen run on the main thread.
     */
    @Synchronized
    fun run(context: Context, trigger: Trigger = Trigger.BACKGROUND): Plan {
        val app = context.applicationContext
        val prefs = AppPrefs(app)
        val mode = ShabbatMode(app)
        val alarms = app.getSystemService(AlarmManager::class.java)
        val exact = alarms.canScheduleExactAlarms()
        val now = Instant.now()

        // Did anything go wrong since the last run? A changed clock can make an alarm look
        // missed when it's about to go off, so that check is skipped then.
        AppHealth.noticeStall(app, now)
        if (trigger != Trigger.CLOCK_CHANGED) AppHealth.noticeMissedAlarm(app, prefs.alarmDue, now, exact)

        val plan = plan(app)
        if (!plan.testing) prefs.testUntil = null

        // Remember the active window (and whose it was) until it ends.
        if (plan.active && !plan.testing) {
            val lock = prefs.lockedWindow
            if (lock?.start != plan.window?.start || lock?.end != plan.window?.end ||
                lock?.candleLighting != plan.window?.candleLighting
            ) {
                prefs.lockedWindow = plan.window
                prefs.lockedPlaceName = prefs.place?.name
            }
        } else if (!plan.testing) {
            prefs.lockedWindow = null
            prefs.lockedPlaceName = null
        }

        // Without access Android removes the mode; once access is back, it's recreated.
        if (!mode.hasAccess) mode.deletedByUser = false
        if (mode.hasAccess) {
            mode.ensureRule() // Recreates the mode if it's missing, unless the user deleted it.
            ModeSync.apply(plan, mode, title(app, plan), prefs.automatic)
        }
        setAlarm(app, alarms, plan.wakeAt, exact)
        prefs.alarmDue = plan.wakeAt
        AppHealth.check(app, plan, post = trigger != Trigger.APP)
        Log.i(TAG, "active=${plan.active} wakeAt=${plan.wakeAt} exact=$exact")
        return plan
    }

    /** What the coming (or current) window is, e.g. "Shabbat Miketz". */
    fun title(context: Context, plan: Plan): String {
        val window = plan.window ?: return context.getString(R.string.mode_name)
        val prefs = AppPrefs(context)
        val settings = prefs.settings
        val israel = prefs.place?.let(settings::israelCalendar) ?: false
        return WindowNames.title(window.days, israel, settings)
    }

    /** The current plan, without changing anything. */
    fun plan(context: Context): Plan {
        val prefs = AppPrefs(context)
        val now = Instant.now()
        val exact = context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        val place = prefs.place
        val result = if (place != null) {
            ShabbatWindows.next(now, place, prefs.settings)
        } else {
            WindowResult.Unavailable(LocalDate.now(), WindowResult.Reason.NO_PLACE)
        }
        return SchedulePlanner.plan(
            now = now,
            result = result,
            enabled = prefs.automatic,
            testUntil = prefs.testUntil,
            earlyStart = if (exact) Duration.ZERO else INEXACT_EARLY_START,
            locked = prefs.lockedWindow,
        )
    }

    private fun setAlarm(context: Context, alarms: AlarmManager, at: Instant?, exact: Boolean) {
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        when {
            at == null -> alarms.cancel(intent)
            exact -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        }
    }

    /** What started a run. */
    enum class Trigger {
        /** The app's screen. Problems are shown there rather than notified. */
        APP,
        /** The user or network changed the clock. */
        CLOCK_CHANGED,
        BACKGROUND,
    }

    private const val TAG = "ShabbatScheduler"
}
