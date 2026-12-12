package app.shabbatsilent

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import androidx.core.net.toUri
import app.shabbatsilent.engine.Health
import app.shabbatsilent.engine.HealthInput
import app.shabbatsilent.engine.Plan
import app.shabbatsilent.engine.Problem
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Notices when something will stop, or has stopped, the phone being silenced on time, and
 * says so: in the app, and as a notification when the app isn't open.
 */
object AppHealth {

    private const val CHANNEL = "problems"
    private const val ID = 2

    fun exactAlarms(context: Context): Boolean =
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** "Pause app activity if unused" is on: after a few months unopened, Android stops the app. */
    fun mayBePaused(context: Context): Boolean =
        runCatching { !context.packageManager.isAutoRevokeWhitelisted }.getOrDefault(false)

    /** Battery optimisation is on for the app (the default; "Unrestricted" turns it off). */
    fun batteryOptimised(context: Context): Boolean =
        !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    fun backgroundRestricted(context: Context): Boolean {
        val restricted = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted
        val bucket = context.getSystemService(UsageStatsManager::class.java).appStandbyBucket
        return restricted || bucket == UsageStatsManager.STANDBY_BUCKET_RESTRICTED
    }

    /** When the phone last started. */
    fun bootedAt(): Instant = Instant.now().minusMillis(SystemClock.elapsedRealtime())

    fun problems(context: Context): List<Problem> {
        val prefs = AppPrefs(context)
        val mode = ShabbatMode(context)
        return Health.problems(
            HealthInput(
                automatic = prefs.automatic,
                hasAccess = mode.hasAccess,
                modeDeleted = mode.deletedByUser,
                disabledInSettings = mode.hasAccess && mode.disabledInSettings,
                exactAlarms = exactAlarms(context),
                mayBePaused = mayBePaused(context),
                batteryOptimised = batteryOptimised(context),
                backgroundRestricted = backgroundRestricted(context),
                stalled = prefs.stalled,
                alarmLate = prefs.alarmLate,
            ),
        )
    }

    /**
     * Records a gap in the daily check, if there was one. Called on every run, before the
     * daily check records itself, so a gap is noticed by whatever runs first afterwards.
     */
    fun noticeStall(context: Context, now: Instant) {
        val prefs = AppPrefs(context)
        val last = prefs.lastDailyCheck
        if (last == null) {
            prefs.lastDailyCheck = now // Start watching.
        } else if (prefs.stalled == null && Health.stalled(last, bootedAt(), now)) {
            prefs.stalled = Problem.Stalled(last, now)
            EventLog(context).add("Daily check hadn't run since ${format(context, last)}")
        }
    }

    /** Records the alarm due at [due] as missed, if it should have gone off by now and hasn't. */
    fun noticeMissedAlarm(context: Context, due: Instant?, now: Instant, exact: Boolean) {
        if (!Health.missed(due, now, bootedAt(), exact)) return
        AppPrefs(context).alarmLate = Problem.AlarmLate(due!!, null)
        EventLog(context).add("Alarm due at ${format(context, due)} didn't go off")
    }

    /** Called when the alarm goes off: notes it if it was late. */
    fun alarmWentOff(context: Context, due: Instant?, now: Instant) {
        val minutes = due?.let { Health.lateness(it, now, exactAlarms(context)) } ?: return
        AppPrefs(context).alarmLate = Problem.AlarmLate(due, minutes)
        EventLog(context).add("Alarm was $minutes minutes late")
    }

    /** Clears the stored notices once the user has seen them. */
    fun dismissNotices(context: Context) {
        val prefs = AppPrefs(context)
        prefs.stalled = null
        prefs.alarmLate = null
        check(context, plan = null, post = false)
    }

    /**
     * Shows or clears the warning notification. [post] is false while the app is open (the
     * screen shows the problems); it can still clear a notification that no longer applies.
     */
    fun check(context: Context, plan: Plan?, post: Boolean) {
        val prefs = AppPrefs(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        val serious = problems(context).filter { it.serious }
        if (serious.isEmpty()) {
            nm.cancel(ID)
            prefs.warnedKey = null
            return
        }
        if (!post || plan == null) return
        val now = Instant.now()
        val nextStart = plan.window?.start
        if (!Health.shouldWarn(serious, plan.active, nextStart, now, prefs.warnedKey, prefs.warnedAt)) return
        prefs.warnedKey = Health.key(serious)
        prefs.warnedAt = now
        if (!TravelNotifier.canNotify(context)) return

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Problems", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When something would stop Shabbat Silent silencing your phone on time."
            },
        )
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val text = describe(context, serious.first())
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_mode_candles)
            .setContentTitle("Shabbat Silent needs attention")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText("$text Tap to fix it."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // canNotify() checked above.
        nm.notify(ID, notification)
        EventLog(context).add("Warned: ${serious.joinToString { it::class.simpleName ?: "" }}")
    }

    /** One sentence for a problem. */
    fun describe(context: Context, p: Problem): String = when (p) {
        Problem.NoAccess ->
            "Shabbat Silent no longer has Modes access, so it can't silence your phone."
        Problem.ModeDeleted ->
            "Shabbat mode was deleted, so Shabbat Silent can't silence your phone."
        Problem.BatteryOptimised ->
            "Some phones put apps to sleep to save battery, which stops their alarms."
        Problem.DisabledInSettings ->
            "Shabbat mode is switched off in your phone's Modes settings, so it can't turn on."
        Problem.BackgroundRestricted ->
            "Your phone is restricting Shabbat Silent in the background, so it may not switch on time."
        is Problem.Stalled -> {
            val days = Duration.between(p.since, p.noticed).toDays()
            "Your phone stopped Shabbat Silent running in the background for $days days " +
                "(from ${format(context, p.since)}). It may not switch on time."
        }
        is Problem.AlarmLate -> if (p.minutesLate == null) {
            "The alarm due at ${format(context, p.due)} didn't go off. Your phone may be stopping " +
                "Shabbat Silent in the background."
        } else {
            "The alarm due at ${format(context, p.due)} went off ${p.minutesLate} minutes late."
        }
        Problem.InexactAlarms ->
            "Without \"Alarms & reminders\", Android can delay the switch."
        Problem.MayBePaused ->
            "Android may pause Shabbat Silent if you don't open it for a few months, which stops it switching."
    }

    /** App info, where Battery and "Pause app activity if unused" are. */
    fun appInfo(context: Context) = context.openFirst(context.appDetailsIntent())

    fun openExactAlarms(context: Context) = context.openFirst(
        Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()),
        context.appDetailsIntent(),
    )

    fun openUnusedAppSettings(context: Context) = context.openFirst(
        Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, "package:${context.packageName}".toUri()),
        context.appDetailsIntent(),
    )

    private fun format(context: Context, at: Instant): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "EEE d MMM, HH:mm" else "EEE d MMM, h:mm a"
        return DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.systemDefault()).format(at)
    }
}
