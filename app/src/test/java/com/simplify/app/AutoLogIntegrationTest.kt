package com.simplify.app

import android.Manifest
import android.app.*
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.autolog.*
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.PaymentSource
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.platform.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoLogIntegrationTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val dispatcher = UnconfinedTestDispatcher()
    private val uid = "18d873d6-41f5-4be5-a50e-7bf4a6e79543"
    private val storage = object : SessionStorage {
        var session = Session(SessionMode.None)
        override fun read() = session
        override fun write(s: Session) { session = s }
    }
    private lateinit var controller: ServiceController<TngNotificationListener>
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private suspend fun <T> StateFlow<T>.await(ok: (T) -> Boolean) = withTimeout(5_000) { first(ok) }
    private fun open() {
        Accounts.initForTests { name -> Room.databaseBuilder(context, AccountDatabase::class.java, folder.root.resolve(name).path)
            .addMigrations(AccountDatabase.MIGRATION_1_2, AccountDatabase.MIGRATION_2_3, AccountDatabase.MIGRATION_3_4, AccountDatabase.MIGRATION_4_5).build() }
        SessionStore.start(storage)
    }
    @Before fun setup() = runBlocking {
        Dispatchers.setMain(dispatcher)
        open()
        SessionStore.signedIn("Local user", uid)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(true)
        shadowOf(manager).setNotificationListenerAccessGranted(ComponentName(context, TngNotificationListener::class.java), true)
        Accounts.current.setAutoLogEnabled(true, System.currentTimeMillis() - 30_000)
        Accounts.current.settings.await { it.autoLogEnabled }
        controller = Robolectric.buildService(TngNotificationListener::class.java).create()
    }
    @After fun teardown() {
        controller.destroy()
        SessionStore.signOut()
        Accounts.closeCurrent()
        Dispatchers.resetMain()
    }
    private fun notification(whenAt: Long = System.currentTimeMillis(), posted: Long = whenAt, pkg: String = TngNotificationParser.PACKAGE): StatusBarNotification {
        val notification = Notification.Builder(context, "tng-fixture").setSmallIcon(R.drawable.ic_notification)
            .setWhen(whenAt).setContentTitle("DuitNow Transfer is successful!")
            .setContentText("You have successfully transferred RM 29.42 to Test Recipient.").build()
        return StatusBarNotification(pkg, pkg, 1, null, 10001, 0, 0, notification, UserHandle.getUserHandleForUid(10001), posted)
    }
    private suspend fun savedNotification(): Notification = withTimeout(5_000) {
        while (shadowOf(manager).allNotifications.none { it.actions?.size == 2 }) delay(5)
        shadowOf(manager).allNotifications.first { it.actions?.size == 2 }
    }

    @Test fun listenerCommitsOnceAndPostsPrivateViewAndUndoActions() = runBlocking {
        val source = notification()
        controller.get().onNotificationPosted(source)
        controller.get().onNotificationPosted(notification(source.notification.`when`, source.postTime + 100))
        val payment = Accounts.current.payments.await { it.size == 1 }.single()
        Accounts.current.flush()
        assertEquals(2942L, payment.amountSen)
        assertEquals("Test Recipient", payment.merchant)
        assertEquals(Category.Other, payment.category)
        assertEquals(PaymentSource.AutoLog, payment.source)
        assertEquals("DuitNow transfer", payment.note)
        val confirmation = savedNotification()
        assertEquals(Notification.VISIBILITY_PRIVATE, confirmation.visibility)
        assertNotNull(confirmation.publicVersion)
        assertFalse(confirmation.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("29.42"))
        assertEquals(2, confirmation.actions.size)
        confirmation.actions[1].actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        Accounts.current.payments.await { it.isEmpty() }
        controller.get().onNotificationPosted(source)
        Accounts.current.flush()
        assertTrue(Accounts.current.payments.value.isEmpty())
    }

    @Test fun permissionDenialDoesNotLoseTheSavedExpense() = runBlocking {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(false)
        controller.get().onNotificationPosted(notification())
        Accounts.current.payments.await { it.size == 1 }
        Accounts.current.flush()
        assertEquals(0, shadowOf(manager).size())
    }

    @Test fun pauseAndAccountSwitchRejectCaptureAndAnOldUsersUndo() = runBlocking {
        val source = notification()
        controller.get().onNotificationPosted(source)
        Accounts.current.payments.await { it.size == 1 }
        val confirmation = savedNotification()
        SessionStore.signedIn("Another user", "2b5a2bab-897a-4398-967e-d9ccbd77522c")
        assertFalse(Accounts.current.settings.value.autoLogEnabled)
        controller.get().onNotificationPosted(source)
        Accounts.current.flush()
        assertTrue(Accounts.current.payments.value.isEmpty())
        confirmation.actions[1].actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        SessionStore.signedIn("Renamed", uid)
        assertEquals(1, Accounts.current.payments.value.size)
        Accounts.current.setAutoLogEnabled(false)
        controller.get().onNotificationPosted(notification(source.postTime + 2000))
        Accounts.current.flush()
        assertEquals(1, Accounts.current.payments.value.size)
    }

    @Test fun rebindAndRestartDoNotReinsertPreviouslyCapturedNotification() = runBlocking {
        val source = notification()
        controller.get().onNotificationPosted(source)
        Accounts.current.payments.await { it.size == 1 }
        Accounts.current.flush()
        controller.destroy()
        Accounts.closeCurrent()
        open()
        controller = Robolectric.buildService(TngNotificationListener::class.java).create()
        controller.get().onNotificationPosted(source)
        Accounts.current.flush()
        assertEquals(1, Accounts.current.payments.value.size)
    }

    @Test fun foreignAndOldNotificationsCannotAddExpenses() = runBlocking {
        controller.get().onNotificationPosted(notification(pkg = context.packageName))
        controller.get().onNotificationPosted(notification(System.currentTimeMillis() - 16 * 60_000))
        Accounts.current.flush()
        assertTrue(Accounts.current.payments.value.isEmpty())
    }

    @Test fun freshRepostsFromBeforeThisUsersLoginAreNotBackfilled() = runBlocking {
        val previousSessionEvent = SessionStore.session.value.captureSince - 1000
        controller.get().onNotificationPosted(notification(previousSessionEvent, System.currentTimeMillis()))
        Accounts.current.flush()
        assertTrue(Accounts.current.payments.value.isEmpty())
    }

    // --- One TNG purchase, two notifications ---

    private val tngPaid = "Payment" to "You have paid RM50.00 for Touch 'n Go Sdn. Bhd."
    private val my50Paid = "Payment successful" to "Travel Pass: You have paid RM 50.00 for your My50 Pass. View your updated pass details now."

    private fun tng(content: Pair<String, String>, id: Int, posted: Long): StatusBarNotification {
        val n = Notification.Builder(context, "tng-fixture").setSmallIcon(R.drawable.ic_notification)
            .setWhen(posted).setContentTitle(content.first).setContentText(content.second).build()
        val pkg = TngNotificationParser.PACKAGE
        return StatusBarNotification(pkg, pkg, id, null, 10001, 0, 0, n, UserHandle.getUserHandleForUid(10001), posted)
    }

    private suspend fun postInOrder(first: Pair<String, String>, second: Pair<String, String>) {
        val now = System.currentTimeMillis()
        controller.get().onNotificationPosted(tng(first, 1, now))
        Accounts.current.payments.await { it.size == 1 }
        controller.get().onNotificationPosted(tng(second, 2, now + 20_000))
        Accounts.current.flush()
    }

    private suspend fun assertOneMy50Pass() {
        val payment = Accounts.current.payments.await { it.singleOrNull()?.merchant == "My50 Pass" }.single()
        assertEquals(5000L, payment.amountSen)
        assertEquals("My50 Pass", payment.merchant)
        assertEquals(Category.Transport, payment.category)
        assertEquals(PaymentSource.AutoLog, payment.source)
    }

    @Test fun tngCompanyThenPass_isOnePassPayment_andUndoRemovesIt() = runBlocking {
        postInOrder(tngPaid, my50Paid)
        assertOneMy50Pass()
        // The "Saved" notification was replaced by the pass one; its Undo removes the single payment.
        val isPass = { n: Notification -> n.actions?.size == 2 && n.extras.getCharSequence(Notification.EXTRA_TEXT)?.contains("My50 Pass") == true }
        val confirmation = withTimeout(5_000) {
            while (shadowOf(manager).allNotifications.none(isPass)) delay(5)
            shadowOf(manager).allNotifications.first(isPass)
        }
        assertEquals(1, shadowOf(manager).allNotifications.count { it.actions?.size == 2 })
        confirmation.actions[1].actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        Accounts.current.payments.await { it.isEmpty() }
        Unit
    }

    @Test fun passThenTngCompany_isOnePassPayment() = runBlocking {
        postInOrder(my50Paid, tngPaid)
        assertOneMy50Pass()
    }

    @Test fun twoRealMerchantsWithTheSameAmount_stayTwoPayments() = runBlocking {
        postInOrder("Payment" to "You have paid RM50.00 for Cleanpro Express Sdn Bhd.", "DuitNow Payment" to "You have paid RM50.00 to ROIYARU SUSHI.")
        assertEquals(setOf("Cleanpro Express Sdn Bhd", "ROIYARU SUSHI"), Accounts.current.payments.await { it.size == 2 }.map { it.merchant }.toSet())
    }

    @Test fun tngCompanyAndATransferWithTheSameAmount_stayTwoPayments() = runBlocking {
        postInOrder(tngPaid, "DuitNow Transfer is successful!" to "You have successfully transferred RM 50.00 to Test Recipient.")
        assertEquals(2, Accounts.current.payments.await { it.size == 2 }.size)
    }

    @Test fun tngCompanyAndPassMoreThanThreeMinutesApart_stayTwoPayments() = runBlocking {
        val repo = Accounts.current
        val now = System.currentTimeMillis()
        val time = java.time.LocalDateTime.now()
        fun payment(merchant: String, category: Category) = com.simplify.app.data.model.Payment(0, merchant, 5000, category, time, "", PaymentSource.AutoLog)
        assertNotNull(repo.captureNotification("a", payment("Touch 'n Go Sdn. Bhd", Category.Other), now, SessionStore.generation))
        assertNotNull(repo.captureNotification("b", payment("My50 Pass", Category.Transport), now + 3 * 60_000 + 1_000, SessionStore.generation))
        repo.flush()
        assertEquals(setOf("Touch 'n Go Sdn. Bhd", "My50 Pass"), repo.payments.await { it.size == 2 }.map { it.merchant }.toSet())
    }
}
