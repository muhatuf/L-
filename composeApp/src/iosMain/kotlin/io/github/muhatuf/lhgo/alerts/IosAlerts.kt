package io.github.muhatuf.lhgo.alerts

import io.github.muhatuf.lhgo.data.Alerts
import io.github.muhatuf.lhgo.data.Notice
import io.github.muhatuf.lhgo.i18n.LangPrefs
import io.github.muhatuf.lhgo.util.nowParis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

/**
 * Alerts on iPhone. iOS wakes the app now and then for a short background
 * refresh: iOSApp.swift registers it and asks for the next one each time the
 * app goes to the background, and iOS alone decides when, from how often the
 * app is used. Each wake runs the same checks as Android's AlertsWorker and
 * shows what is new as local notifications. No server, no push.
 */
object IosAlerts {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var running: Job? = null

    /** Whether to ask iOS for background checks at all. */
    val enabled: Boolean get() = Alerts.enabled

    /** One check; [done] is called exactly once, with true when it went through. */
    fun check(done: (Boolean) -> Unit) {
        running?.cancel()
        running = scope.launch {
            val ok = try {
                notifyNews()
                true
            } catch (e: CancellationException) {
                false   // iOS ended the background time first
            } catch (e: Throwable) {
                false
            }
            done(ok)
        }
    }

    /** iOS is ending the background time: stop now. */
    fun cancel() {
        running?.cancel()
    }

    private suspend fun notifyNews() {
        if (!Alerts.enabled || !allowed()) return
        val t = nowParis()
        val notices = Alerts.pending(LangPrefs.load(), t.hour, t.date.toString())
        notices.take(3).forEach(::post)
        // Anything beyond three is marked seen too: no backlog of stale alerts.
        Alerts.markSeen(notices.map { it.key })
    }

    private suspend fun allowed(): Boolean = suspendCancellableCoroutine { cont ->
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            val status = settings?.authorizationStatus
            cont.resume(status == UNAuthorizationStatusAuthorized || status == UNAuthorizationStatusProvisional)
        }
    }

    private fun post(n: Notice) {
        val content = UNMutableNotificationContent().apply {
            setTitle(n.title)
            setBody(n.body)
            setSound(UNNotificationSound.defaultSound)
        }
        // The key as identifier: the same news never shows twice, even if posted again.
        val request = UNNotificationRequest.requestWithIdentifier(n.key, content, null)
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request, null)
    }
}
