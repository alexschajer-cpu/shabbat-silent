package app.shabbatsilent

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/** Fires at candle lighting, havdalah and the end of a test. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = AppPrefs(context)
        val due = prefs.alarmDue
        prefs.alarmDue = null // It went off: not missed.
        EventLog(context).add("Alarm went off")
        AppHealth.alarmWentOff(context, due, java.time.Instant.now())
        Scheduler.run(context)
    }
}

/** Re-plans whenever something happens that can invalidate the alarm. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // Alarms are wiped on reboot, and the system may have forgotten the mode state.
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                EventLog(context).add(
                    when {
                        intent.action != Intent.ACTION_BOOT_COMPLETED -> "App updated"
                        // Android 15+ also sends this when an app that was force stopped is
                        // opened again; then the phone has been running for a while.
                        SystemClock.elapsedRealtime() > 15 * 60_000L -> "App restarted after being stopped"
                        else -> "Phone restarted"
                    },
                )
                Scheduler.run(context)
            }
            Intent.ACTION_TIMEZONE_CHANGED -> {
                Scheduler.run(context)
                EventLog(context).add("Time zone changed")
                TravelNotifier.check(context)
            }
            // The mode was switched or changed outside the app, for example by hand in Quick
            // Settings or re-enabled in Settings: bring it back in line. If the user deleted the
            // mode, it isn't recreated: the app tells them and offers to restore it. (Android
            // also removes it when Modes access is revoked; that isn't the user deleting it.)
            NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED -> {
                val status = intent.getIntExtra(NotificationManager.EXTRA_AUTOMATIC_ZEN_RULE_STATUS, -1)
                EventLog(context).add(
                    when (status) {
                        NotificationManager.AUTOMATIC_RULE_STATUS_ACTIVATED -> "Android reports: mode on"
                        NotificationManager.AUTOMATIC_RULE_STATUS_DEACTIVATED -> "Android reports: mode off"
                        NotificationManager.AUTOMATIC_RULE_STATUS_ENABLED -> "Android: mode allowed in settings"
                        NotificationManager.AUTOMATIC_RULE_STATUS_DISABLED -> "Android: mode disallowed in settings"
                        NotificationManager.AUTOMATIC_RULE_STATUS_REMOVED -> "Android: mode deleted"
                        else -> "Android: mode status $status"
                    },
                )
                // Switching the mode off by hand during a test ends the test. The state is read
                // back rather than trusting the broadcast, which can arrive late: when the app
                // updates the mode's name, Android briefly drops it to off and the app turns it
                // straight back on.
                val prefs = AppPrefs(context)
                if (status == NotificationManager.AUTOMATIC_RULE_STATUS_DEACTIVATED &&
                    prefs.testUntil != null && !ShabbatMode(context).isActive
                ) {
                    prefs.testUntil = null
                    EventLog(context).add("Test stopped: mode turned off by hand")
                }
                if (status == NotificationManager.AUTOMATIC_RULE_STATUS_REMOVED) {
                    val mode = ShabbatMode(context)
                    if (mode.hasAccess && mode.ruleId == null) mode.deletedByUser = true
                }
                Scheduler.run(context)
            }
            Intent.ACTION_TIME_CHANGED -> Scheduler.run(context, Scheduler.Trigger.CLOCK_CHANGED)
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> Scheduler.run(context)
        }
    }
}
