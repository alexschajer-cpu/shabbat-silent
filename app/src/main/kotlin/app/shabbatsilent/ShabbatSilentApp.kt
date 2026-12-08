package app.shabbatsilent

import android.app.Application

class ShabbatSilentApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DailyCheckWorker.enqueue(this)
    }
}
