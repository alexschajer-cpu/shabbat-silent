package app.shabbatsilent

import android.app.AlarmManager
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
            Intent.ACTION_TIME_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                Scheduler.run(context)
        }
    }
}
