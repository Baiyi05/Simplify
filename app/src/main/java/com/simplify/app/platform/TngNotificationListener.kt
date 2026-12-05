package com.simplify.app.platform

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.simplify.app.data.autolog.AutoLogRuntime
import com.simplify.app.data.autolog.TngNotificationParser
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId

class TngNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    override fun onCreate() { super.onCreate(); BackgroundBootstrap.ensure(this) }
    override fun onListenerConnected() {
        AutoLogRuntime.connection(this, true)
        // Reconnect only catches currently visible, recent events; it cannot recover dismissed history.
        runCatching { activeNotifications?.forEach { onNotificationPosted(it) } }
    }
    override fun onListenerDisconnected() { AutoLogRuntime.connection(this, false) }
    override fun onDestroy() { scope.cancel(); AutoLogRuntime.connection(this, false); super.onDestroy() }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != TngNotificationParser.PACKAGE) return
        val n = sbn.notification
        if (n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val now = System.currentTimeMillis()
        if (sbn.postTime !in (now - 15 * 60_000)..(now + 60_000)) return
        val session = SessionStore.session.value
        if (session.mode != SessionMode.Google || session.userId == null) return
        if (sbn.postTime < session.captureSince) return
        val repo = Accounts.current
        val generation = SessionStore.generation
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val expense = TngNotificationParser.parse(sbn.packageName, title, body) ?: return
        if (n.`when` > 0 && n.`when` !in (sbn.postTime - 15 * 60_000)..(sbn.postTime + 60_000)) return
        val time = n.`when`.takeIf { it > 0 } ?: sbn.postTime
        if (time < session.captureSince) return
        val fingerprint = TngNotificationParser.fingerprint(sbn.key, time, expense)
        val owner = AppEntryRequests.owner(session)
        scope.launch {
            try {
                val payment = Payment(0, expense.merchant, expense.amountSen,
                    repo.categoryRuleFor(expense.merchant) ?: TngNotificationParser.categoryFor(expense.merchant) ?: Category.Other,
                    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDateTime(),
                    if (expense.transfer) "DuitNow transfer" else "", PaymentSource.AutoLog, needsTypeReview = expense.transfer)
                val saved = repo.captureNotification(fingerprint, payment, sbn.postTime, generation, time) ?: return@launch
                if (generation != SessionStore.generation || !Accounts.isCurrent(repo)) return@launch
                AutoLogRuntime.report(this@TngNotificationListener, "Saved a TNG expense")
                CaptureNotifications.saved(this@TngNotificationListener, saved, fingerprint, owner)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (generation == SessionStore.generation && Accounts.isCurrent(repo))
                    AutoLogRuntime.report(this@TngNotificationListener, "Couldn't save. Open Simplify to check storage.")
            }
        }
    }
}
