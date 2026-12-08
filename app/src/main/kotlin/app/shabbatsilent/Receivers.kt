package app.shabbatsilent

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at candle lighting, havdalah and the end of a test. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.run(context)
    }
}

/** Re-plans whenever something happens that can invalidate the alarm. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // Alarms are wiped on reboot, and the system may have forgotten the mode state.
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                Scheduler.run(context, force = true)
            Intent.ACTION_TIMEZONE_CHANGED -> {
                Scheduler.run(context)
                TravelNotifier.check(context)
            }
            // The mode was switched or changed outside the app, for example by hand in Quick
            // Settings: update its description. Not on removal: if the user deleted the mode,
            // it comes back at the next check rather than instantly in front of them.
            NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED -> {
                val status = intent.getIntExtra(NotificationManager.EXTRA_AUTOMATIC_ZEN_RULE_STATUS, -1)
                if (status != NotificationManager.AUTOMATIC_RULE_STATUS_REMOVED) Scheduler.run(context)
            }
            Intent.ACTION_TIME_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                Scheduler.run(context)
        }
    }
}
