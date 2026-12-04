package com.simplify.app.platform

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.simplify.app.R
import com.simplify.app.data.model.Payment
import com.simplify.app.util.Money

object CaptureNotifications {
    private const val CHANNEL = "saved_payments"
    const val UNDO = "com.simplify.app.UNDO_CAPTURE"
    fun channel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Saved payments", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Confirmation after a TNG payment is saved on this phone"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            })
    }
    fun allowed(context: Context): Boolean = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun saved(context: Context, payment: Payment, fingerprint: String, owner: String) {
        channel(context)
        if (!allowed(context)) return
        val open = AppEntryRequests.intent(context, AppEntryRequests.PAYMENT, payment.id, owner)
            .setData(Uri.parse("simplify://payment/$owner/${payment.id}"))
        val undo = Intent(context, CaptureActionReceiver::class.java).setAction(UNDO)
            .setData(Uri.parse("simplify://undo/$owner/${payment.id}"))
            .putExtra("owner", owner).putExtra("paymentId", payment.id).putExtra("fingerprint", fingerprint)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val public = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Simplify").setContentText("A payment was saved. Unlock to view.").build()
        val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Saved RM ${Money.format(payment.amountSen)}")
            .setContentText("${payment.merchant} · ${runCatching { com.simplify.app.data.repo.Accounts.current.categoryTitle(payment.category) }.getOrDefault(payment.category.name)}" + if (payment.needsTypeReview) " · Review expense / transfer" else "")
            .setContentIntent(PendingIntent.getActivity(context, 0, open, flags)).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
            .addAction(0, "View / edit", PendingIntent.getActivity(context, 0, open, flags))
            .addAction(0, "Undo", PendingIntent.getBroadcast(context, 0, undo, flags)).build()
        try { NotificationManagerCompat.from(context).notify("capture:$owner", payment.id.hashCode(), notification) }
        catch (_: SecurityException) { /* The payment remains committed if notification permission changed. */ }
    }

    fun test(context: Context) {
        channel(context)
        if (!allowed(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Simplify notification test")
            .setContentText("Reminders work. No expense was created; make a real TNG payment to test capture.")
            .setAutoCancel(true).build()
        try { NotificationManagerCompat.from(context).notify("setup-test", 0, notification) } catch (_: SecurityException) { }
    }
}
