package com.simplify.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.view.View
import android.net.Uri
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.simplify.app.R
import com.simplify.app.data.autolog.AutoLogRuntime
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.paymentCount
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.platform.AppEntryRequests
import com.simplify.app.platform.BackgroundBootstrap
import com.simplify.app.util.Money
import kotlinx.coroutines.*

object SimplifyWidgets {
    const val RECONNECT = "com.simplify.app.widget.RECONNECT"
    const val RESUME = "com.simplify.app.widget.RESUME"
    data class Spec(val provider: Class<out AppWidgetProvider>, val label: String, val layout: Int, val preview: Int, val width: Int, val height: Int)
    val catalog = listOf(
        Spec(QuickAddWidget::class.java, "Quick add · 2 × 1", R.layout.widget_quick_add, R.layout.widget_quick_add_preview, 180, 76),
        Spec(TodayWidget::class.java, "Today's spending · 4 × 2", R.layout.widget_today, R.layout.widget_today_preview, 360, 160),
        Spec(ListenerWidget::class.java, "TNG listener · 4 × 1", R.layout.widget_listener, R.layout.widget_listener_preview, 360, 82),
        Spec(BudgetWidget::class.java, "Budget remaining · 4 × 2", R.layout.widget_budget, R.layout.widget_budget_preview, 360, 180),
        Spec(MonthWidget::class.java, "This month's spending · 4 × 2", R.layout.widget_month, R.layout.widget_month_preview, 360, 180),
        Spec(RecentWidget::class.java, "Recent payments · 4 × 2", R.layout.widget_recent, R.layout.widget_recent_preview, 360, 180),
        Spec(ShortcutsWidget::class.java, "Money shortcuts · 4 × 1", R.layout.widget_shortcuts, R.layout.widget_shortcuts_preview, 360, 82),
    )
    private var previewsRequested = false
    /** Picker previews always use examples; never publish the signed-in account's ledger. */
    fun publishPreviews(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 35 || previewsRequested) return
        previewsRequested = true
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val preferences = app.getSharedPreferences("widget_picker_previews", Context.MODE_PRIVATE)
            val manager = AppWidgetManager.getInstance(app)
            catalog.forEach { spec ->
                val key = spec.provider.name
                if (preferences.getInt(key, 0) == 1) return@forEach
                // Android can rate-limit preview publishing. XML and PNG remain fallbacks.
                val accepted = runCatching { manager.setWidgetPreview(ComponentName(app, spec.provider),
                    android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, RemoteViews(app.packageName, spec.preview)) }.getOrDefault(false)
                if (accepted) preferences.edit().putInt(key, 1).apply()
            }
        }
    }
    fun hasWidgets(context: Context): Boolean = catalog.any {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it.provider)).isNotEmpty()
    }
    fun pin(context: Context, type: Int = 0): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val spec = catalog[type.coerceIn(catalog.indices)]
        val extras = android.os.Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, RemoteViews(context.packageName, spec.preview)) }
        return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(context, spec.provider), extras, null)
    }
    private fun activity(context: Context, action: String, id: Long = 0): PendingIntent {
        val owner = AppEntryRequests.owner()
        return PendingIntent.getActivity(context, 0,
            AppEntryRequests.intent(context, action, id, owner).setData(Uri.parse("simplify://widget/$owner/$action/$id")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val session = SessionStore.session.value
        val repo = if (session.mode != SessionMode.None) runCatching { Accounts.current }.getOrNull() else null
        val signedIn = repo != null
        val owner = if (!signedIn) "Sign in to Simplify" else if (session.mode == SessionMode.Demo) "DEMO ACCOUNT" else session.name
        val today = repo?.today()
        val payments = repo?.expenses?.value.orEmpty().filter { it.time.toLocalDate() == today }
        val monthPayments = repo?.expenses?.value.orEmpty().filter { YearMonth.from(it.time) == today?.let(YearMonth::from) }
        val spent = monthPayments.sumOf { it.amountSen }
        catalog.forEachIndexed { type, spec ->
            val ids = manager.getAppWidgetIds(ComponentName(context, spec.provider))
            if (ids.isEmpty()) return@forEachIndexed
            val views = RemoteViews(context.packageName, spec.layout)
            val open = when(type) { 2 -> AppEntryRequests.SETUP; 3 -> AppEntryRequests.BUDGET; 1, 4, 5 -> AppEntryRequests.SPENDING; else -> AppEntryRequests.QUICK_ADD }
            views.setOnClickPendingIntent(R.id.widget_root, activity(context, open))
            when (type) {
                0 -> views.setTextViewText(R.id.widget_action, if (signedIn) "+ ADD PAYMENT" else "SIGN IN TO ADD")
                1 -> {
                    views.setTextViewText(R.id.widget_owner, owner)
                    views.setTextViewText(R.id.widget_amount, if (signedIn) "RM ${Money.format(payments.sumOf { it.amountSen })}" else "RM —")
                    views.setTextViewText(R.id.widget_meta, if (signedIn) "${payments.paymentCount()} ${if (payments.paymentCount() == 1) "PAYMENT" else "PAYMENTS"} · ON THIS PHONE" else "YOUR LOCAL SPENDING")
                    views.setOnClickPendingIntent(R.id.widget_add, activity(context, AppEntryRequests.QUICK_ADD))
                    views.setOnClickPendingIntent(R.id.widget_view, activity(context, AppEntryRequests.SPENDING))
                }
                2 -> {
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
                3 -> {
                    val budget = repo?.budgets?.value?.forMonth(repo.currentMonth())?.monthlySen
                    val remaining = budget?.minus(spent)
                    views.setTextViewText(R.id.widget_owner, owner)
                    views.setTextViewText(R.id.widget_heading, when { !signedIn -> "MONTHLY BUDGET"; budget == null -> "NO BUDGET SET"; remaining!! < 0 -> "OVER BUDGET"; else -> "BUDGET REMAINING" })
                    views.setTextViewText(R.id.widget_amount, if (signedIn && remaining != null) "RM ${Money.format(if (remaining < 0) -remaining else remaining)}" else "RM —")
                    views.setTextColor(R.id.widget_amount, android.graphics.Color.parseColor(if (remaining != null && remaining < 0) "#A33724" else "#173F33"))
                    views.setTextViewText(R.id.widget_meta, if (signedIn && budget != null) "RM ${Money.format(spent)} spent / ${Money.format(budget)} budget" else if (signedIn) "Set a budget to track what is left" else "Sign in to see your budget")
                    val progress = if (budget == null) 0 else if (budget == 0L) { if (spent > 0) 100 else 0 } else ((spent.toDouble() / budget * 100).coerceIn(0.0, 100.0)).toInt()
                    views.setProgressBar(R.id.widget_progress, 100, progress, false)
                    views.setTextViewText(R.id.widget_action, if (budget == null) "SET BUDGET →" else "OPEN BUDGET →")
                    views.setOnClickPendingIntent(R.id.widget_action, activity(context, AppEntryRequests.BUDGET))
                }
                4 -> {
                    views.setTextViewText(R.id.widget_heading, if (today != null) "${today.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)).uppercase()} / SPENDING" else "THIS MONTH / SPENDING")
                    views.setTextViewText(R.id.widget_amount, if (signedIn) "RM ${Money.format(spent)}" else "RM —")
                    val categories = monthPayments.groupBy { it.category }.mapValues { (_, p) -> p.sumOf { it.amountSen } }.entries.sortedByDescending { it.value }.take(3)
                    val rows = listOf(R.id.widget_category_1, R.id.widget_category_2, R.id.widget_category_3)
                    rows.forEachIndexed { index, row ->
                        val entry = categories.getOrNull(index)
                        views.setTextViewText(row, entry?.let { "${it.key.name}   ·   RM ${Money.format(it.value)}" } ?: if (index == 0) { if (signedIn) "No payments this month" else "Sign in to see spending" } else "")
                    }
                    views.setOnClickPendingIntent(R.id.widget_action, activity(context, AppEntryRequests.SPENDING))
                }
                5 -> {
                    val recent = repo?.expenses?.value.orEmpty().sortedWith(compareByDescending<com.simplify.app.data.model.Payment> { it.time }.thenByDescending { it.id }).take(3)
                    views.setTextViewText(R.id.widget_meta, if (recent.isNotEmpty()) "Tap a payment to view or edit" else if (signedIn) "No payments yet · tap to add one" else "Sign in to see recent payments")
                    val rows = listOf(R.id.widget_recent_1, R.id.widget_recent_2, R.id.widget_recent_3)
                    val names = listOf(R.id.widget_name_1, R.id.widget_name_2, R.id.widget_name_3)
                    val amounts = listOf(R.id.widget_value_1, R.id.widget_value_2, R.id.widget_value_3)
                    rows.forEachIndexed { index, row ->
                        val payment = recent.getOrNull(index)
                        views.setViewVisibility(row, if (payment == null) View.GONE else View.VISIBLE)
                        views.setTextViewText(names[index], payment?.merchant.orEmpty())
                        views.setTextViewText(amounts[index], payment?.let { "RM ${Money.format(it.amountSen)}" }.orEmpty())
                        views.setOnClickPendingIntent(row, activity(context, if (payment == null) AppEntryRequests.QUICK_ADD else AppEntryRequests.PAYMENT, payment?.id ?: 0))
                        views.setContentDescription(row, payment?.let { "${it.merchant}, RM ${Money.format(it.amountSen)}, ${it.time.toLocalDate()}. View payment" } ?: "No payment")
                    }
                    views.setOnClickPendingIntent(R.id.widget_root, activity(context, if (recent.isEmpty()) AppEntryRequests.QUICK_ADD else AppEntryRequests.SPENDING))
                }
                6 -> {
                    views.setOnClickPendingIntent(R.id.widget_add, activity(context, AppEntryRequests.QUICK_ADD))
                    views.setOnClickPendingIntent(R.id.widget_ask, activity(context, AppEntryRequests.ASK))
                    views.setOnClickPendingIntent(R.id.widget_budget, activity(context, AppEntryRequests.BUDGET))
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
class BudgetWidget : SimplifyWidgetProvider()
class MonthWidget : SimplifyWidgetProvider()
class RecentWidget : SimplifyWidgetProvider()
class ShortcutsWidget : SimplifyWidgetProvider()
