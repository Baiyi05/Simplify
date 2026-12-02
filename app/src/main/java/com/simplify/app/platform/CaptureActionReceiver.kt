package com.simplify.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import kotlinx.coroutines.*

/** Non-exported. Immutable notification PendingIntents can only undo the matching current user's capture. */
class CaptureActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        BackgroundBootstrap.ensure(context)
        if (intent.action != CaptureNotifications.UNDO || SessionStore.session.value.mode == SessionMode.None) return
        val owner = intent.getStringExtra("owner") ?: return
        if (owner != AppEntryRequests.owner()) return
        val id = intent.getLongExtra("paymentId", 0)
        val fingerprint = intent.getStringExtra("fingerprint") ?: return
        val pending = goAsync()
        val repo = Accounts.current
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            try {
                withTimeout(8_000) { repo.undoCapture(fingerprint, id) }
                NotificationManagerCompat.from(context).cancel("capture:$owner", id.hashCode())
            } catch (_: Exception) { /* Nothing is reported as undone until the database commits. */ }
            finally { pending.finish() }
        }
    }
}
