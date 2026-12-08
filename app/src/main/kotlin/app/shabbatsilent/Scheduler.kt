package app.shabbatsilent

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import app.shabbatsilent.engine.Plan
import app.shabbatsilent.engine.SchedulePlanner
import app.shabbatsilent.engine.Settings
import app.shabbatsilent.engine.ShabbatWindows
import app.shabbatsilent.engine.WindowNames
import app.shabbatsilent.engine.WindowResult
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
     * @param force re-send the "on" state even if it was sent before. Used after a reboot or
     *   app update, when the system may have forgotten it.
     */
    fun run(context: Context, force: Boolean = false): Plan {
        val app = context.applicationContext
        val prefs = AppPrefs(app)
        val mode = ShabbatMode(app)
        val alarms = app.getSystemService(AlarmManager::class.java)
        val exact = alarms.canScheduleExactAlarms()

        val plan = plan(app)
        if (!plan.testing) prefs.testUntil = null

        // Remember the active window (and whose it was) until it ends.
        if (plan.active && !plan.testing) {
            val lock = prefs.lockedWindow
            if (lock?.start != plan.window?.start || lock?.end != plan.window?.end) {
                prefs.lockedWindow = plan.window
                prefs.lockedPlaceName = prefs.place?.name
            }
        } else if (!plan.testing) {
            prefs.lockedWindow = null
            prefs.lockedPlaceName = null
        }

        if (mode.hasAccess) {
            mode.ensureRule() // Recreates the mode if the user deleted it.
            val changed = plan.active != mode.lastSetActive
            // When the app is about to switch the mode, describe the state it's switching to.
            val on = if (changed) plan.active else mode.isActive
            // The description goes first: updating it makes Android forget the mode's on/off
            // state, so the state is sent again afterwards. Manual switches by the user are kept
            // by Android as an override, so re-sending doesn't undo them.
            val described = mode.setLabels(title(app, plan), describe(app, plan, on))
            if (changed || described || (force && plan.active)) mode.setActive(plan.active)
        }
        setAlarm(app, alarms, plan.wakeAt, exact)
        Log.i(TAG, "active=${plan.active} wakeAt=${plan.wakeAt} exact=$exact force=$force")
        return plan
    }

    /** The line shown under the mode's name, e.g. "Fri 15:33 – Sat 16:50". */
    private fun describe(context: Context, plan: Plan, isOn: Boolean): String {
        val window = plan.window
        // Android 15+ can tell us whether the mode is actually on, so a manual switch in
        // Quick Settings can be described as such instead of showing Shabbat times.
        val canReadState = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        val on = canReadState && isOn
        val time = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        val dayTime = DateTimeFormatter.ofPattern("EEE $time").withZone(ZoneId.systemDefault())
        val clock = DateTimeFormatter.ofPattern(time).withZone(ZoneId.systemDefault())
        return when {
            plan.testing && plan.wakeAt != null && canReadState && !on ->
                "Test until ${clock.format(plan.wakeAt)}, turned off"
            plan.testing && plan.wakeAt != null -> "Test until ${clock.format(plan.wakeAt)}"
            canReadState && on && !plan.active -> context.getString(R.string.mode_manual_on_description)
            canReadState && !on && plan.active -> context.getString(R.string.mode_manual_off_description)
            !AppPrefs(context).automatic -> context.getString(R.string.mode_paused_description)
            window == null -> context.getString(R.string.mode_trigger_description)
            plan.active -> "Until ${dayTime.format(window.end)}"
            else -> "${dayTime.format(window.start)} – ${dayTime.format(window.end)}"
        }
    }

    /** What the coming (or current) window is, e.g. "Shabbat Miketz". */
    fun title(context: Context, plan: Plan): String {
        val window = plan.window ?: return context.getString(R.string.mode_name)
        return WindowNames.title(window, AppPrefs(context).place?.inIsrael ?: false)
    }

    /** The current plan, without changing anything. */
    fun plan(context: Context): Plan {
        val prefs = AppPrefs(context)
        val now = Instant.now()
        val exact = context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        val place = prefs.place
        val result = if (place != null) {
            ShabbatWindows.next(now, place, Settings())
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

    private const val TAG = "ShabbatScheduler"
}
