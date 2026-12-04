package com.simplify.app

import android.Manifest
import android.app.*
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.*
import androidx.work.testing.*
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.platform.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.*

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BudgetReminderIntegrationTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val dispatcher = UnconfinedTestDispatcher()
    private val uid = "18d873d6-41f5-4be5-a50e-7bf4a6e79543"
    private val storage = object : SessionStorage {
        var saved = Session(SessionMode.None)
        override fun read() = saved
        override fun write(s: Session) { saved = s }
    }
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val now = LocalDateTime.of(2026, 12, 4, 12, 0)
    private fun open() {
        Accounts.initForTests { name -> Room.databaseBuilder(context, AccountDatabase::class.java, folder.root.resolve(name).path)
            .addMigrations(AccountDatabase.MIGRATION_1_2, AccountDatabase.MIGRATION_2_3, AccountDatabase.MIGRATION_3_4, AccountDatabase.MIGRATION_4_5).build() }
        SessionStore.start(storage)
    }
    @Before fun setup() {
        Dispatchers.setMain(dispatcher); open(); SessionStore.signedIn("Reminder user", uid)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(true)
    }
    @After fun teardown() { SessionStore.signOut(); Accounts.closeCurrent(); Dispatchers.resetMain() }
    private suspend fun prepare() {
        Accounts.current.setMonthlyConfirmed(YearMonth.from(now), 10000)
        Accounts.current.addConfirmed(Payment(0, "Cafe", 8000, Category.Food, now, "", PaymentSource.Manual))
    }
    @Test fun committedDataTriggersPrivateNotificationOnceAcrossRestartAndConcurrentChecks() = runBlocking {
        prepare()
        val counts = coroutineScope { List(3) { async { BudgetReminderRuntime.evaluate(context, now) } }.awaitAll() }
        assertEquals(1, counts.sum())
        val notification = shadowOf(manager).allNotifications.single()
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("80%"))
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertFalse(notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("80.00"))
        notification.contentIntent.send()
        assertEquals(AppEntryRequests.BUDGET, shadowOf(context).nextStartedActivity.action)
        Accounts.closeCurrent(); open()
        assertEquals(0, BudgetReminderRuntime.evaluate(context, now))
    }
    @Test fun deniedPermissionAndBlockedChannelDoNotConsumeReminderReceipt() = runBlocking {
        prepare()
        manager.createNotificationChannel(NotificationChannel(BudgetNotifications.BUDGET_CHANNEL, "Budget at 80%", NotificationManager.IMPORTANCE_NONE))
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(0, BudgetReminderRuntime.evaluate(context, now))
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(0, BudgetReminderRuntime.evaluate(context, now))
        assertEquals(0, shadowOf(manager).size())
    }
    @Test fun grantingPermissionLaterActuallyDeliversThePreviouslyBlockedAlert() = runBlocking {
        prepare()
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(0, BudgetReminderRuntime.evaluate(context, now))
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(1, BudgetReminderRuntime.evaluate(context, now))
    }
    @Test fun togglesOffStopDeliveryAndDifferentUsersHaveIndependentReceipts() = runBlocking {
        prepare()
        Accounts.current.setAlertAt80Confirmed(false)
        assertEquals(0, BudgetReminderRuntime.evaluate(context, now))
        Accounts.current.setAlertAt80Confirmed(true)
        assertEquals(1, BudgetReminderRuntime.evaluate(context, now))
        SessionStore.signedIn("Another", "2b5a2bab-897a-4398-967e-d9ccbd77522c")
        assertEquals(0, BudgetReminderRuntime.evaluate(context, now))
        prepare()
        assertEquals(1, BudgetReminderRuntime.evaluate(context, now))
    }
    @Test fun weeklyReceiptSurvivesRestartAndDisabledSundayDoesNotPost() = runBlocking {
        val sunday = LocalDateTime.of(2026, 12, 6, 20, 0)
        Accounts.current.setSundaySummaryConfirmed(false)
        assertEquals(0, BudgetReminderRuntime.evaluate(context, sunday))
        Accounts.current.setSundaySummaryConfirmed(true)
        assertEquals(1, BudgetReminderRuntime.evaluate(context, sunday))
        Accounts.closeCurrent(); open()
        assertEquals(0, BudgetReminderRuntime.evaluate(context, sunday.plusHours(1)))
        assertEquals(1, BudgetReminderRuntime.evaluate(context, sunday.plusWeeks(1)))
    }
    @Test fun backgroundWorkerUsesCurrentLocalAccountAndRespectsTheOffSwitch() = runBlocking {
        val date = LocalDateTime.now()
        Accounts.current.setMonthlyConfirmed(YearMonth.from(date), 10000)
        Accounts.current.addConfirmed(Payment(0, "Cafe", 8000, Category.Food, date, "", PaymentSource.Manual))
        Accounts.current.setSundaySummaryConfirmed(false)
        val worker = TestListenableWorkerBuilder<BudgetReminderWorker>(context).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        assertEquals(1, shadowOf(manager).size())
        Accounts.current.setAlertAt80Confirmed(false)
        assertEquals(ListenableWorker.Result.success(), TestListenableWorkerBuilder<BudgetReminderWorker>(context).build().doWork())
        assertEquals(1, shadowOf(manager).size())
    }
    @Test fun schedulingIsUniqueAndCancelsWhenBothPreferencesAreOff() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
        BudgetReminderScheduler.update(context, true)
        BudgetReminderScheduler.update(context, true)
        val work = WorkManager.getInstance(context)
        val active = work.getWorkInfosForUniqueWork(BudgetReminderScheduler.WORK_NAME).get().filter { !it.state.isFinished }
        assertEquals(1, active.size)
        BudgetReminderScheduler.update(context, false)
        assertTrue(work.getWorkInfosForUniqueWork(BudgetReminderScheduler.WORK_NAME).get().all { it.state.isFinished })
    }
}
