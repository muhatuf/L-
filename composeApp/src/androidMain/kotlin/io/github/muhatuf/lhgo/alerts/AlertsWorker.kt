package io.github.muhatuf.lhgo.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.muhatuf.lhgo.MainActivity
import io.github.muhatuf.lhgo.R
import io.github.muhatuf.lhgo.data.Alerts
import io.github.muhatuf.lhgo.data.Notice
import io.github.muhatuf.lhgo.i18n.LangPrefs
import io.github.muhatuf.lhgo.platform.AndroidApp
import io.github.muhatuf.lhgo.util.nowParis

const val ALERTS_CHANNEL = "lhgo-alerts"

/** Checks every 30 minutes for news worth a notification (see [Alerts]). */
class AlertsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AndroidApp.context = applicationContext
        if (!Alerts.enabled || !canPost(applicationContext)) return Result.success()
        val t = nowParis()
        val notices = runCatching { Alerts.pending(LangPrefs.load(), t.hour, t.date.toString()) }.getOrElse { return Result.retry() }
        notices.take(3).forEach { post(applicationContext, it) }
        // Anything beyond three is marked seen too: no backlog of stale alerts.
        Alerts.markSeen(notices.map { it.key })
        return Result.success()
    }
}

fun canPost(ctx: Context): Boolean =
    (Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(ctx).areNotificationsEnabled()

fun ensureChannel(ctx: Context, fr: Boolean) {
    if (Build.VERSION.SDK_INT < 26) return
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
        NotificationChannel(ALERTS_CHANNEL, if (fr) "Alertes LH GO" else "LH GO alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = if (fr) "Perturbations sur vos lignes, vos événements du soir, jours de plage"
            else "Disruptions on your lines, your events tonight, beach days"
        },
    )
}

@android.annotation.SuppressLint("MissingPermission") // checked by canPost()
private fun post(ctx: Context, n: Notice) {
    val open = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val notification = NotificationCompat.Builder(ctx, ALERTS_CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_lhgo)
        .setContentTitle(n.title)
        .setContentText(n.body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
        .setContentIntent(open)
        .setAutoCancel(true)
        .build()
    NotificationManagerCompat.from(ctx).notify(n.key.hashCode(), notification)
}
