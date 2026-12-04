package com.simplify.app

import android.app.Application
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.TextView
import android.widget.ProgressBar
import android.widget.RemoteViews
import android.widget.FrameLayout
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.autolog.AutoLogRuntime
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.platform.AppEntryRequests
import com.simplify.app.platform.TngNotificationListener
import com.simplify.app.widget.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNotificationListenerService
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val dispatcher = UnconfinedTestDispatcher()
    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build() }
        SessionStore.start(object : SessionStorage {
            override fun read() = Session(SessionMode.None)
            override fun write(s: Session) = Unit
        })
        SessionStore.signedIn("Your account", "18d873d6-41f5-4be5-a50e-7bf4a6e79543")
    }
    @After fun teardown() { SessionStore.signOut(); Accounts.closeCurrent(); Dispatchers.resetMain() }

    @Test fun widgetsRenderLiveSpendingLaunchTheRightScreensAndHideDataOnLogout() = runBlocking {
        val repo = Accounts.current
        repo.addConfirmed(Payment(0, "Cafe", 2350, Category.Food, repo.today().atTime(12, 0), "", PaymentSource.Manual))
        withTimeout(5_000) { repo.payments.first { it.size == 1 } }
        val manager = AppWidgetManager.getInstance(context)
        val shadow = shadowOf(manager)
        val quickId = shadow.createWidget(QuickAddWidget::class.java, R.layout.widget_quick_add)
        val todayId = shadow.createWidget(TodayWidget::class.java, R.layout.widget_today)
        val listenerId = shadow.createWidget(ListenerWidget::class.java, R.layout.widget_listener)
        SimplifyWidgets.refresh(context)
        val today = shadow.getViewFor(todayId)
        assertEquals("RM 23.50", today.findViewById<TextView>(R.id.widget_amount).text.toString())
        shadow.getViewFor(quickId).performClick()
        assertEquals(AppEntryRequests.QUICK_ADD, shadowOf(context).nextStartedActivity.action)
        today.findViewById<View>(R.id.widget_view).performClick()
        assertEquals(AppEntryRequests.SPENDING, shadowOf(context).nextStartedActivity.action)
        render(shadow.getViewFor(quickId), "quick-add", 180, 76)
        render(today, "today", 360, 160)
        render(shadow.getViewFor(listenerId), "listener", 360, 82)
        SessionStore.signOut()
        SimplifyWidgets.refresh(context)
        assertEquals("RM —", shadow.getViewFor(todayId).findViewById<TextView>(R.id.widget_amount).text.toString())
        assertEquals("Sign in to Simplify", shadow.getViewFor(todayId).findViewById<TextView>(R.id.widget_owner).text.toString())
    }

    @Test fun reconnectOnlyRequestsAndroidRebindAndDoesNotClaimItConnected() = runBlocking {
        val manager = context.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationListenerAccessGranted(ComponentName(context, TngNotificationListener::class.java), true)
        Accounts.current.setAutoLogEnabled(true, System.currentTimeMillis() - 1000)
        withTimeout(5_000) { Accounts.current.settings.first { it.autoLogEnabled } }
        AutoLogRuntime.connection(context, false)
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val id = shadow.createWidget(ListenerWidget::class.java, R.layout.widget_listener)
        SimplifyWidgets.refresh(context)
        val view = shadow.getViewFor(id)
        assertEquals("RECONNECT", view.findViewById<TextView>(R.id.widget_action).text.toString())
        val before = ShadowNotificationListenerService.getRebindRequestCount()
        view.findViewById<View>(R.id.widget_action).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(before + 1, ShadowNotificationListenerService.getRebindRequestCount())
        assertFalse(AutoLogRuntime.status.value.connected)
    }

    @Test fun pickerPreviewsRenderAllSevenActualWidgetLayouts() {
        assertEquals(7, SimplifyWidgets.catalog.size)
        SimplifyWidgets.catalog.forEach { spec ->
            val view = RemoteViews(context.packageName, spec.preview).apply(context, FrameLayout(context))
            val name = context.resources.getResourceEntryName(spec.layout).removePrefix("widget_")
            render(view, "picker-$name", spec.width, spec.height, transparent = true)
        }
    }

    @Test fun budgetMonthRecentAndShortcutsUseLocalDataAndCorrectActions() = runBlocking {
        val repo = Accounts.current
        repo.setMonthlyConfirmed(repo.currentMonth(), 10000)
        repo.addConfirmed(Payment(0, "Cafe", 6000, Category.Food, repo.today().atTime(12, 0), "", PaymentSource.Manual))
        repo.addConfirmed(Payment(0, "Old toll", 1000, Category.Toll, repo.today().minusMonths(1).atTime(12, 0), "", PaymentSource.Manual))
        withTimeout(5_000) { repo.payments.first { it.size == 2 }; repo.budgets.first { it.forMonth(repo.currentMonth()).monthlySen == 10000L } }
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val budgetId = shadow.createWidget(BudgetWidget::class.java, R.layout.widget_budget)
        val monthId = shadow.createWidget(MonthWidget::class.java, R.layout.widget_month)
        val recentId = shadow.createWidget(RecentWidget::class.java, R.layout.widget_recent)
        val shortcutId = shadow.createWidget(ShortcutsWidget::class.java, R.layout.widget_shortcuts)
        SimplifyWidgets.refresh(context)
        val budget = shadow.getViewFor(budgetId)
        assertEquals("RM 40.00", budget.findViewById<TextView>(R.id.widget_amount).text.toString())
        assertEquals(60, budget.findViewById<ProgressBar>(R.id.widget_progress).progress)
        budget.findViewById<View>(R.id.widget_action).performClick()
        assertEquals(AppEntryRequests.BUDGET, shadowOf(context).nextStartedActivity.action)
        val month = shadow.getViewFor(monthId)
        assertEquals("RM 60.00", month.findViewById<TextView>(R.id.widget_amount).text.toString())
        assertEquals("Food   ·   RM 60.00", month.findViewById<TextView>(R.id.widget_category_1).text.toString())
        val recent = shadow.getViewFor(recentId)
        assertEquals("Cafe", recent.findViewById<TextView>(R.id.widget_name_1).text.toString())
        recent.findViewById<View>(R.id.widget_recent_1).performClick()
        val opened = shadowOf(context).nextStartedActivity
        assertEquals(AppEntryRequests.PAYMENT, opened.action)
        assertEquals(repo.payments.value.single { it.merchant == "Cafe" }.id, opened.getLongExtra("paymentId", 0))
        assertEquals(AppEntryRequests.owner(), opened.getStringExtra("owner"))
        shadow.getViewFor(shortcutId).findViewById<View>(R.id.widget_ask).performClick()
        assertEquals(AppEntryRequests.ASK, shadowOf(context).nextStartedActivity.action)
        repo.setMonthlyConfirmed(repo.currentMonth(), 2000)
        withTimeout(5_000) { repo.budgets.first { it.forMonth(repo.currentMonth()).monthlySen == 2000L } }
        SimplifyWidgets.refresh(context)
        assertEquals("OVER BUDGET", shadow.getViewFor(budgetId).findViewById<TextView>(R.id.widget_heading).text.toString())
        assertEquals("RM 40.00", shadow.getViewFor(budgetId).findViewById<TextView>(R.id.widget_amount).text.toString())
        repo.setMonthlyConfirmed(repo.currentMonth(), 0)
        withTimeout(5_000) { repo.budgets.first { it.forMonth(repo.currentMonth()).monthlySen == 0L } }
        SimplifyWidgets.refresh(context)
        assertEquals(100, shadow.getViewFor(budgetId).findViewById<ProgressBar>(R.id.widget_progress).progress)
        repo.setMonthlyConfirmed(repo.currentMonth(), null)
        withTimeout(5_000) { repo.budgets.first { it.forMonth(repo.currentMonth()).monthlySen == null } }
        SimplifyWidgets.refresh(context)
        assertEquals("NO BUDGET SET", shadow.getViewFor(budgetId).findViewById<TextView>(R.id.widget_heading).text.toString())
        assertEquals("SET BUDGET →", shadow.getViewFor(budgetId).findViewById<TextView>(R.id.widget_action).text.toString())
        SessionStore.signOut()
        SimplifyWidgets.refresh(context)
        assertEquals("RM —", shadow.getViewFor(budgetId).findViewById<TextView>(R.id.widget_amount).text.toString())
        assertEquals("RM —", shadow.getViewFor(monthId).findViewById<TextView>(R.id.widget_amount).text.toString())
        assertEquals(View.GONE, shadow.getViewFor(recentId).findViewById<View>(R.id.widget_recent_1).visibility)
    }

    private fun render(view: View, name: String, width: Int, height: Int, transparent: Boolean = false) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width * 2, height * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (!transparent) canvas.drawColor(Color.rgb(234, 237, 230))
        canvas.scale(2f, 2f); view.draw(canvas)
        val dir = File("build/reports/widget-previews").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test fun pausedWidgetResumesOnlyItsOwnAccount() = runBlocking {
        val manager = context.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationListenerAccessGranted(ComponentName(context, TngNotificationListener::class.java), true)
        AutoLogRuntime.refresh(context)
        val owner = AppEntryRequests.owner()
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        val id = shadow.createWidget(ListenerWidget::class.java, R.layout.widget_listener)
        SimplifyWidgets.refresh(context)
        val button = shadow.getViewFor(id).findViewById<TextView>(R.id.widget_action)
        assertEquals("RESUME", button.text.toString())
        button.performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        withTimeout(5_000) { Accounts.current.settings.first { it.autoLogEnabled } }
        SessionStore.signedIn("Another account", "2b5a2bab-897a-4398-967e-d9ccbd77522c")
        context.sendBroadcast(android.content.Intent(context, ListenerWidget::class.java).setAction(SimplifyWidgets.RESUME).putExtra("owner", owner))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        Accounts.current.flush()
        assertFalse(Accounts.current.settings.value.autoLogEnabled)
    }
}
