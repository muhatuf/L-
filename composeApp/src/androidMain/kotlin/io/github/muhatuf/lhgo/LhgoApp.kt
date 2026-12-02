package io.github.muhatuf.lhgo

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.github.muhatuf.lhgo.alerts.AlertsWorker
import io.github.muhatuf.lhgo.alerts.ensureChannel
import io.github.muhatuf.lhgo.i18n.LangPrefs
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
        // Alerts are opt-in; the worker exits at once when they are off.
        ensureChannel(this, LangPrefs.load())
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "lhgo-alerts",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AlertsWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }
}
