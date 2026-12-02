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

    private fun render(view: View, name: String, width: Int, height: Int) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width * 2, height * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(234, 237, 230)); canvas.scale(2f, 2f); view.draw(canvas)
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
