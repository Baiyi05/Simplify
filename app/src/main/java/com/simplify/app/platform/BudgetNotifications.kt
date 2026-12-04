package com.simplify.app.platform

import android.Manifest
import android.app.*
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.simplify.app.R
import com.simplify.app.data.reminders.*
import com.simplify.app.data.session.SessionStore

data class ReminderPermission(val budget: Boolean, val sunday: Boolean)

object BudgetNotifications {
    const val BUDGET_CHANNEL = "budget_thresholds"
    const val SUNDAY_CHANNEL = "sunday_summaries"
    private const val PREFIX = "budget-reminder:"
    fun channels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(BUDGET_CHANNEL, "Budget at 80%", NotificationManager.IMPORTANCE_DEFAULT).apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE })
        manager.createNotificationChannel(NotificationChannel(SUNDAY_CHANNEL, "Sunday spending summary", NotificationManager.IMPORTANCE_DEFAULT).apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE })
    }
    fun allowed(context: Context, kind: ReminderKind): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(channel(kind))?.importance != NotificationManager.IMPORTANCE_NONE
    }
    fun permissions(context: Context) = ReminderPermission(allowed(context, ReminderKind.Budget80), allowed(context, ReminderKind.Sunday))
    fun channel(kind: ReminderKind) = if (kind == ReminderKind.Budget80) BUDGET_CHANNEL else SUNDAY_CHANNEL

    fun post(context: Context, reminder: BudgetReminder, owner: String, generation: Long): Boolean {
        if (generation != SessionStore.generation || !allowed(context, reminder.kind)) return false
        val tag = "$PREFIX$owner:${reminder.key}"
        val action = if (reminder.kind == ReminderKind.Budget80) AppEntryRequests.BUDGET else AppEntryRequests.SPENDING
        val open = AppEntryRequests.intent(context, action, owner = owner).setData(Uri.parse("simplify://reminder/$owner/${reminder.key}"))
        val content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val public = NotificationCompat.Builder(context, channel(reminder.kind)).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Simplify").setContentText("A budget update is available. Unlock to view.").build()
        val notification = NotificationCompat.Builder(context, channel(reminder.kind)).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title).setContentText(reminder.body).setStyle(NotificationCompat.BigTextStyle().bigText(reminder.body))
            .setContentIntent(content).setAutoCancel(true).setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).build()
        return try {
            NotificationManagerCompat.from(context).notify(tag, 0, notification)
            if (generation != SessionStore.generation) {
                NotificationManagerCompat.from(context).cancel(tag, 0)
                false
            } else true
        } catch (_: SecurityException) { false }
    }
    fun cancelVisible(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.tag?.startsWith(PREFIX) == true }.forEach { manager.cancel(it.tag, it.id) }
    }
}
