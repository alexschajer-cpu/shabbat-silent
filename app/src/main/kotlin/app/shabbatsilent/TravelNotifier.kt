package app.shabbatsilent

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.ZoneId

/**
 * Without background location the app can't see that you've travelled, but Android does
 * tell it when the phone's time zone changes. When that no longer matches the saved place,
 * a notification asks the user to open the app, which updates the location.
 */
object TravelNotifier {

    private const val CHANNEL = "travel"
    private const val ID = 1

    /** True when the phone's time zone differs from the saved place's. */
    fun mismatch(context: Context): Boolean {
        val place = AppPrefs(context).place ?: return false
        return ZoneId.systemDefault().id != place.zoneId.id
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows or clears the notification to match the current state. */
    fun check(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val place = AppPrefs(context).place
        if (place == null || !mismatch(context)) {
            nm.cancel(ID)
            return
        }
        if (!canNotify(context)) return

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Travel reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When your phone's time zone changes, a reminder to update Shabbat times."
            },
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_mode_candles)
            .setContentTitle("Have you travelled?")
            .setContentText("Shabbat times are still for ${place.name}. Tap to update them.")
            .setStyle(
                android.app.Notification.BigTextStyle().bigText(
                    "Your phone's time zone changed, but Shabbat times are still for ${place.name}. " +
                        "Tap to update them for where you are now.",
                ),
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // canNotify() checked above.
        nm.notify(ID, notification)
    }
}
