package io.github.muhatuf.lhgo

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.muhatuf.lhgo.platform.AndroidApp
import io.github.muhatuf.lhgo.widget.WidgetRefreshWorker
import java.util.concurrent.TimeUnit

class LhgoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Set here, not only in MainActivity: the widget and background work
        // run without the activity ever starting.
        AndroidApp.context = applicationContext
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "lhgo-widget",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES).build(),
        )
    }
}
