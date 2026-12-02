package com.simplify.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.simplify.app.R
import com.simplify.app.data.autolog.AutoLogRuntime
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.platform.AppEntryRequests
import com.simplify.app.platform.BackgroundBootstrap
import com.simplify.app.util.Money
import kotlinx.coroutines.*

object SimplifyWidgets {
    const val RECONNECT = "com.simplify.app.widget.RECONNECT"
    const val RESUME = "com.simplify.app.widget.RESUME"
    private val providers = listOf(QuickAddWidget::class.java, TodayWidget::class.java, ListenerWidget::class.java)
    fun hasWidgets(context: Context): Boolean = providers.any {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it)).isNotEmpty()
    }
    fun pin(context: Context, type: Int = 0): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(context, providers[type.coerceIn(0, 2)]), null, null)
    }
    private fun activity(context: Context, action: String) = PendingIntent.getActivity(context, action.hashCode(),
        AppEntryRequests.intent(context, action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val session = SessionStore.session.value
        val repo = if (session.mode != SessionMode.None) runCatching { Accounts.current }.getOrNull() else null
        val signedIn = repo != null
        val owner = if (!signedIn) "Sign in to Simplify" else if (session.mode == SessionMode.Demo) "DEMO ACCOUNT" else session.name
        val today = repo?.today()
        val payments = repo?.payments?.value.orEmpty().filter { it.time.toLocalDate() == today }
        providers.forEachIndexed { type, provider ->
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            if (ids.isEmpty()) return@forEachIndexed
            val layout = when (type) { 0 -> R.layout.widget_quick_add; 1 -> R.layout.widget_today; else -> R.layout.widget_listener }
            val views = RemoteViews(context.packageName, layout)
            views.setOnClickPendingIntent(R.id.widget_root, activity(context, if (type == 2) AppEntryRequests.SETUP else AppEntryRequests.QUICK_ADD))
            when (type) {
                0 -> views.setTextViewText(R.id.widget_action, if (signedIn) "+ ADD PAYMENT" else "SIGN IN TO ADD")
                1 -> {
                    views.setTextViewText(R.id.widget_owner, owner)
                    views.setTextViewText(R.id.widget_amount, if (signedIn) "RM ${Money.format(payments.sumOf { it.amountSen })}" else "RM —")
                    views.setTextViewText(R.id.widget_meta, if (signedIn) "${payments.size} ${if (payments.size == 1) "PAYMENT" else "PAYMENTS"} · ON THIS PHONE" else "YOUR LOCAL SPENDING")
                    views.setOnClickPendingIntent(R.id.widget_add, activity(context, AppEntryRequests.QUICK_ADD))
                    views.setOnClickPendingIntent(R.id.widget_view, activity(context, AppEntryRequests.SPENDING))
                }
                else -> {
                    val status = AutoLogRuntime.status.value
                    val label = when {
                        !signedIn -> "Sign in to enable"
                        session.mode == SessionMode.Demo -> "Demo · sign in to auto-log"
                        !status.access -> "Notification access needed"
                        !status.enabled -> "Paused for this account"
                        status.connected -> "Listening · ${status.captured} saved"
                        else -> "Waiting for Android to connect"
                    }
                    views.setTextViewText(R.id.widget_status, label)
                    val canOperate = signedIn && session.userId != null && status.access
                    val reconnect = canOperate && status.enabled
                    views.setTextViewText(R.id.widget_action, if (reconnect) "RECONNECT" else if (canOperate) "RESUME" else "SET UP")
                    val action = if (reconnect) RECONNECT else RESUME
                    val ownerKey = AppEntryRequests.owner(session)
                    val click = if (canOperate) PendingIntent.getBroadcast(context, 70,
                        Intent(context, ListenerWidget::class.java).setAction(action).putExtra("owner", ownerKey)
                            .setData(android.net.Uri.parse("simplify://widget/$ownerKey/$action")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    else activity(context, AppEntryRequests.SETUP)
                    views.setOnClickPendingIntent(R.id.widget_action, click)
                }
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}

open class SimplifyWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        BackgroundBootstrap.ensure(context)
        val owned = intent.getStringExtra("owner") == AppEntryRequests.owner()
        if (intent.action == SimplifyWidgets.RECONNECT && owned) {
            AutoLogRuntime.reconnect(context)
            android.widget.Toast.makeText(context, "Reconnect requested. Android will report the connection status.", android.widget.Toast.LENGTH_SHORT).show()
        }
        if (intent.action == SimplifyWidgets.RESUME && owned) {
            val pending = goAsync()
            val owner = AppEntryRequests.owner()
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                try {
                    withTimeout(8_000) {
                        if (owner == AppEntryRequests.owner()) AutoLogRuntime.setEnabled(context, true)
                    }
                } catch (_: Exception) { AutoLogRuntime.report(context, "Open setup to resume automatic saving") }
                finally { pending?.finish() }
            }
        }
        super.onReceive(context, intent)
        AutoLogRuntime.refresh(context)
    }
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { AutoLogRuntime.refresh(context) }
    override fun onEnabled(context: Context) { AutoLogRuntime.refresh(context) }
    override fun onDisabled(context: Context) { AutoLogRuntime.refresh(context) }
}
class QuickAddWidget : SimplifyWidgetProvider()
class TodayWidget : SimplifyWidgetProvider()
class ListenerWidget : SimplifyWidgetProvider()
