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
import com.simplify.app.data.db.PaymentTemplateEntity
import com.simplify.app.data.session.SessionStore
import com.simplify.app.util.Money

object BillNotifications {
    const val CHANNEL = "monthly_bills"
    private const val PREFIX = "bill:"
    fun channel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Monthly bill reminders", NotificationManager.IMPORTANCE_DEFAULT).apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE })
    }
    fun allowed(context: Context): Boolean {
        channel(context)
        return (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() && context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    fun post(context: Context, bill: PaymentTemplateEntity, owner: String, generation: Long): Boolean {
        if (generation != SessionStore.generation || !allowed(context)) return false
        val intent = AppEntryRequests.intent(context, AppEntryRequests.SPENDING, owner = owner)
            .setData(Uri.parse("simplify://bills/$owner/${bill.id}"))
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val public = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Simplify").setContentText("A bill reminder is available. Unlock to view.").build()
        val tag = "$PREFIX$owner:${bill.id}"
        return try {
            NotificationManagerCompat.from(context).notify(tag, 0, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification).setContentTitle("${bill.title} is due")
                .setContentText("RM ${Money.format(bill.amountSen)} · ${bill.nextDate}. Open Templates & bills to confirm payment.")
                .setContentIntent(pending).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).build())
            if (generation != SessionStore.generation) { NotificationManagerCompat.from(context).cancel(tag, 0); false } else true
        } catch (_: SecurityException) { false }
    }
    fun cancelVisible(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.tag?.startsWith(PREFIX) == true }.forEach { manager.cancel(it.tag, it.id) }
    }
    fun cancelInactive(context: Context, owner: String, dueIds: Set<String>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val prefix = "$PREFIX$owner:"
        manager.activeNotifications.filter { it.tag?.startsWith(prefix) == true && it.tag.removePrefix(prefix) !in dueIds }
            .forEach { manager.cancel(it.tag, it.id) }
    }
}
