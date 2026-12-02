package com.simplify.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.ai.FakeAiApi
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.db.AppDatabase
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentSource
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.RoomSessionStorage
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.screens.ask.InsightsViewModel
import com.simplify.app.ui.screens.budget.BudgetViewModel
import com.simplify.app.ui.screens.spending.QuickAddViewModel
import com.simplify.app.ui.screens.spending.SpendingItem
import com.simplify.app.ui.screens.spending.SpendingViewModel
import com.simplify.app.ui.screens.summary.SummaryUiState
import com.simplify.app.ui.screens.summary.SummaryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * Room: every screen updates live from the database, the data survives a restart, and the
 * demo account and a signed-in account never mix.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sessionDbs = mutableListOf<RoomSessionStorage>()

    /** Database files in a temporary folder, as on the phone. */
    private fun startApp() {
        Accounts.initForTests { name ->
            Room.databaseBuilder(context, AccountDatabase::class.java, folder.root.resolve(name).path).build()
        }
        val storage = RoomSessionStorage(Room.databaseBuilder(context, AppDatabase::class.java, folder.root.resolve("app.db").path).build())
        sessionDbs += storage
        SessionStore.start(storage)
    }

    /** The process ends: everything is closed, nothing is kept in memory. */
    private fun killApp() {
        Accounts.closeCurrent()
        sessionDbs.forEach { it.close() }
        sessionDbs.clear()
    }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        startApp()
    }

    @After fun tearDown() {
        killApp()
        Dispatchers.resetMain()
    }

    private suspend fun <T> StateFlow<T>.await(what: String, ok: (T) -> Boolean): T =
        try {
            withTimeout(5_000) { first(ok) }
        } catch (e: Exception) {
            throw AssertionError("Timed out waiting for $what; last value: $value", e)
        }

    private val repo get() = Accounts.current
    private fun amount(s: SummaryUiState) = (s as? SummaryUiState.Content)?.amount

    private val kopi = Payment(0, "Kopi Tiam Ah Seng", 1_000, Category.Food, LocalDateTime.of(2026, 11, 20, 9, 0), "", PaymentSource.Manual)

    @Test fun demoAccount_isSeededOnFirstUse() = runBlocking<Unit> {
        SessionStore.startDemo()
        val p = repo.payments.value
        assertEquals(46, p.count { it.time.monthValue == 11 })
        assertEquals(38, p.count { it.time.monthValue == 10 })
        assertEquals(49, p.count { it.time.monthValue == 9 })
        assertEquals(120_000L, repo.budgets.value.forMonth(DemoSeed.NOVEMBER).monthlySen)
    }

    @Test fun addEditDeleteUndo_updateEveryScreenAtOnce() = runBlocking<Unit> {
        SessionStore.startDemo()
        val summary = SummaryViewModel()
        val spending = SpendingViewModel()
        val budget = BudgetViewModel()
        val lastWeek = InsightsViewModel(ai = FakeAiApi(delayMs = 0))
        summary.state.await("842.60") { amount(it) == "842.60" }

        // Add (as Quick add does), on 20 Nov: inside last week
        val undoAdd = repo.add(kopi)
        summary.state.await("Summary total") { amount(it) == "852.60" }
        spending.state.await("Spending row") { s -> s.items.any { it is SpendingItem.Row && it.merchant == kopi.merchant } }
        budget.state.await("Budget food") { s -> s.rows.first { it.category == Category.Food }.spentSen == 32_240L }
        lastWeek.state.await("Last week") { it.week.spent == "319.40" }

        // Undo the add
        undoAdd()
        summary.state.await("undo add") { amount(it) == "842.60" }
        lastWeek.state.await("Last week after undo") { it.week.spent == "309.40" }

        // Edit (as Payment detail does): Unifi 100.00 -> 120.00 makes Bills 120.00
        val unifi = repo.payments.value.first { it.merchant == "Unifi" && it.time.monthValue == 11 }
        val undoEdit = repo.update(unifi.copy(amountSen = 12_000))
        summary.state.await("edit") { amount(it) == "862.60" }
        budget.state.await("Budget bills") { s -> s.rows.first { it.category == Category.Bills }.spentSen == 12_000L }
        undoEdit()
        summary.state.await("undo edit") { amount(it) == "842.60" }

        // Delete, then Undo brings it back
        val undoDelete = repo.delete(unifi.id)
        summary.state.await("delete") { amount(it) == "742.60" }
        spending.state.await("row gone") { s -> s.items.none { it is SpendingItem.Row && it.id == unifi.id } }
        undoDelete()
        summary.state.await("undo delete") { amount(it) == "842.60" }
        spending.state.await("row back") { s -> s.items.any { it is SpendingItem.Row && it.id == unifi.id } }

        // Import (as Review import does): one batch, one Undo
        val undoImport = repo.addAll(listOf(kopi, kopi.copy(merchant = "Grab", category = Category.Transport, amountSen = 2_000)))
        summary.state.await("import") { amount(it) == "872.60" }
        undoImport()
        summary.state.await("undo import") { amount(it) == "842.60" }
    }

    @Test fun budgetEdit_showsOnSummary_andUndoes() = runBlocking<Unit> {
        SessionStore.startDemo()
        val summary = SummaryViewModel()
        summary.state.await("start") { amount(it) == "842.60" }
        val undo = repo.setLimit(DemoSeed.NOVEMBER, Category.Shopping, 20_000)
        repo.setMonthly(DemoSeed.NOVEMBER, 100_000)
        summary.state.await("new budget") { s -> s is SummaryUiState.Content && s.stats[1].value == "1,000" && s.rows.first { it.category == Category.Shopping }.status.percent == 75 }
        undo() // undoes the limit only; the monthly budget stays
        summary.state.await("undo limit") { s -> s is SummaryUiState.Content && s.rows.first { it.category == Category.Shopping }.status.percent == 100 }
    }

    @Test fun quickAdd_doubleTap_savesOnce() = runBlocking<Unit> {
        SessionStore.startDemo()
        val before = repo.payments.value.size
        val vm = QuickAddViewModel()
        vm.onAmount("6.50")
        vm.onCategory(Category.Food)
        vm.save()
        vm.save()
        repo.flush()
        repo.payments.await("one new payment") { it.size == before + 1 }
        assertEquals(Unit, vm.done.flow.first())
    }

    @Test fun everythingSurvivesARestart() = runBlocking<Unit> {
        SessionStore.startDemo()
        repo.add(kopi)
        repo.setMonthly(DemoSeed.NOVEMBER, 150_000)
        repo.saveRule("Shopee", Category.Other, moveEarlier = false)
        repo.setAlertAt80(false)
        repo.flush()

        killApp()
        startApp() // a new process: only what is in the database files is left

        assertEquals(SessionMode.Demo, SessionStore.session.value.mode)
        assertTrue(repo.payments.value.any { it.merchant == kopi.merchant && it.amountSen == 1_000L })
        assertEquals(150_000L, repo.budgets.value.forMonth(DemoSeed.NOVEMBER).monthlySen)
        assertEquals(Category.Other, repo.categoryRuleFor("shopee"))
        assertEquals(false, repo.settings.value.alertAt80)
        val summary = SummaryViewModel()
        summary.state.await("after restart") { s -> amount(s) == "852.60" && (s as SummaryUiState.Content).stats[1].value == "1,500" }
    }

    @Test fun signedInAccount_survivesARestart_andSignOutShowsWelcome() = runBlocking<Unit> {
        SessionStore.signedIn("Aiman")
        repo.add(kopi)
        repo.flush()
        killApp()
        startApp()
        assertEquals(SessionMode.Google, SessionStore.session.value.mode)
        assertEquals("Aiman", SessionStore.session.value.name)
        assertEquals(listOf(kopi.merchant), repo.payments.value.map { it.merchant })

        SessionStore.signOut()
        killApp()
        startApp()
        assertEquals(SessionMode.None, SessionStore.session.value.mode)
    }

    @Test fun demoAndSignedIn_neverMix_andDeleteAllClearsOnlyTheCurrentOne() = runBlocking<Unit> {
        SessionStore.startDemo()
        val demoCount = repo.payments.value.size

        SessionStore.signOut()
        SessionStore.signedIn("Aiman")
        assertTrue(repo.payments.value.isEmpty())                       // a new account starts empty
        assertEquals(null, repo.budgets.value.forMonth(repo.currentMonth()).monthlySen)
        repo.add(kopi)
        repo.flush()

        SessionStore.signOut()
        SessionStore.startDemo()
        assertEquals(demoCount, repo.payments.value.size)               // no Aiman payment, not seeded twice
        SessionStore.deleteAllData()
        repo.flush()
        repo.payments.await("demo emptied") { it.isEmpty() }

        SessionStore.signOut()
        SessionStore.signedIn("Aiman")
        assertEquals(listOf(kopi.merchant), repo.payments.value.map { it.merchant }) // untouched

        SessionStore.signOut()
        SessionStore.startDemo()                                        // emptied demo: filled again
        assertEquals(demoCount, repo.payments.value.size)
    }

    @Test fun demoStates_rebuildTheDemoAccount() = runBlocking<Unit> {
        SessionStore.startDemo()
        val summary = SummaryViewModel()
        repo.applyScenario(DemoScenario.NearLimit)
        summary.state.await("near") { amount(it) == "1,104.00" }
        repo.applyScenario(DemoScenario.Over)
        summary.state.await("over") { amount(it) == "1,268.40" }
        repo.applyScenario(DemoScenario.FirstRun)
        summary.state.await("first run") { it is SummaryUiState.FirstRun }
        repo.applyScenario(DemoScenario.OnTrack)
        summary.state.await("on track") { amount(it) == "842.60" }
    }
}
