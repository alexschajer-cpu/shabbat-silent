package app.shabbatsilent

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Safety net: once a day, re-plan. Repairs anything the other triggers missed, such as an
 * alarm cleared by a battery optimiser or an app update that didn't deliver its broadcast.
 * Also a heartbeat: a long gap between checks means something stopped the app (AppHealth).
 */
class DailyCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Scheduler.run(applicationContext)
        AppPrefs(applicationContext).lastDailyCheck = java.time.Instant.now()
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily-check",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyCheckWorker>(1, TimeUnit.DAYS).build(),
            )
        }
    }
}
