package com.simplify.app

import android.content.Context
import androidx.lifecycle.*
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.ai.*
import com.simplify.app.data.db.*
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.*
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.spending.*
import com.simplify.app.ui.screens.budget.BudgetMath
import com.simplify.app.ui.screens.summary.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LedgerFeaturesTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val store = ViewModelStore()
    private val repo get() = Accounts.current
    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        Accounts.initForTests { name -> Room.databaseBuilder(context, AccountDatabase::class.java, folder.root.resolve(name).path).build() }
        SessionStore.start(object : SessionStorage {
            override fun read() = Session(SessionMode.None)
            override fun write(s: Session) = Unit
        })
        SessionStore.signedIn("Ledger tester", "d315d616-41f5-4be5-a50e-7bf4a6e79543")
    }
    @After fun cleanup() { store.clear(); SessionStore.signOut(); Accounts.closeCurrent(); Dispatchers.resetMain() }
    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean) = withTimeout(5_000) { first(predicate) }
    private fun payment(sen: Long = 2000, category: Category = Category.Food) = Payment(0, "Test cafe", sen, category, repo.now(), source = PaymentSource.Manual)

    @Test fun customCategorySurvivesRenameArchiveAndAccountRestartWithBudgetsAndAi() = runBlocking<Unit> {
        val pets = repo.saveCategory(null, "Aquarium", "Other")
        repo.categories.await { it.any { c -> c.id == pets.name } }
        repo.addConfirmed(payment(category = pets))
        repo.payments.await { it.size == 1 }
        repo.setLimitConfirmed(repo.currentMonth(), pets, 10000)
        repo.budgets.await { it.forMonth(repo.currentMonth()).limit(pets) == 10000L }
        assertEquals(pets, repo.saveCategory(pets.name, "Pet care", "Shopping"))
        repo.categories.await { it.any { c -> c.title == "Pet care" } }
        assertEquals(pets, repo.payments.value.single().category)
        assertEquals(2000L, BudgetMath.rows(repo.budgets.value.forMonth(repo.currentMonth()), repo.payments.value, repo.currentMonth()).first { it.category == pets }.spentSen)
        val request = AiRequestBuilder.ask("Pets?", repo.payments.value, repo.today(), null) { null }
        assertEquals(20.0, request.by_category.first { it.category == pets.name }.spent, 0.0)
        assertEquals("Pet care", request.categories.first { it.id == pets.name }.name)
        try { repo.saveCategory(null, "pet care", "Food"); fail("Duplicate category accepted") } catch (_: IllegalArgumentException) { }
        repo.archiveCategory(pets.name, true)
        repo.categories.await { it.first { c -> c.id == pets.name }.archived }
        assertNull(repo.resolveCategory("Pet care"))
        assertEquals(pets, repo.payments.value.single().category)
        SessionStore.signOut()
        SessionStore.signedIn("Ledger tester", "d315d616-41f5-4be5-a50e-7bf4a6e79543")
        assertEquals("Pet care", repo.categoryTitle(pets))
        assertEquals(pets, repo.payments.value.single().category)
        assertEquals(10000L, repo.budgets.value.forMonth(repo.currentMonth()).limit(pets))
    }

    @Test fun completeEditsAndTransactionTypesNeverInflateSpending() = runBlocking<Unit> {
        repo.addConfirmed(payment())
        repo.payments.await { it.size == 1 }
        val old = repo.payments.value.single()
        val vm = PaymentDetailViewModel(SavedStateHandle(mapOf("id" to old.id)))
        store.put("detail", vm)
        vm.onAmount("35.50"); vm.onMerchant("Own savings"); vm.onKind(PaymentKind.Transfer); vm.onNote("Moved money")
        vm.save()
        repo.payments.await { it.single().kind == PaymentKind.Transfer }
        assertEquals(3550L, repo.payments.value.single().amountSen)
        assertEquals("Own savings", repo.payments.value.single().merchant)
        repo.addConfirmed(payment(5000).copy(kind = PaymentKind.Income))
        repo.addConfirmed(payment(1250))
        repo.payments.await { it.size == 3 }
        val summary = SummaryStateFactory.build(repo.payments.value, BudgetBook(), repo.currentMonth(), repo.today()) as SummaryUiState.FirstRun
        assertEquals("12.50", summary.amount)
        assertEquals(1, summary.paymentCount)
        assertEquals(12.5, AiRequestBuilder.ask("Spent?", repo.payments.value, repo.today(), null) { null }.spent, 0.0)
        assertEquals(1250L, BudgetMath.rows(Budget.EMPTY, repo.payments.value, repo.currentMonth()).sumOf { it.spentSen })
        assertEquals(1, AiRequestBuilder.insights(repo.today().minusDays(1), repo.payments.value).transactions.size)
    }

    @Test fun filtersCombineInclusiveDatesCategoryAmountsTypeAndSearchWithTotals() = runBlocking<Unit> {
        val pets = repo.saveCategory(null, "Aquarium", "Other")
        val today = repo.today()
        repo.addAllConfirmed(listOf(payment(1000, pets).copy(merchant = "Pet shop", time = today.atTime(0, 0)),
            payment(2000, pets).copy(merchant = "Pet clinic", time = today.atTime(23, 59)),
            payment(3000, pets).copy(time = today.minusDays(1).atTime(12, 0)), payment(1000, pets).copy(kind = PaymentKind.Transfer)))
        repo.payments.await { it.size == 4 }
        val vm = SpendingViewModel(); store.put("spending", vm)
        vm.setFilters(LedgerFilters(today, today, pets, 1000, 2000, PaymentKind.Expense))
        val filtered = vm.state.await { it.count == 2 }
        assertEquals(3000L, filtered.expenseSen)
        assertEquals(0L, filtered.transferSen)
        vm.setQuery("clinic")
        assertEquals("clinic", vm.state.value.query)
        assertEquals(2000L, vm.state.await { it.count == 1 }.expenseSen)
        vm.setQuery(""); vm.setFilters(LedgerFilters(kind = PaymentKind.Transfer))
        assertEquals(1000L, vm.state.await { it.transferSen == 1000L }.transferSen)
        assertFalse(LedgerFilters(today, today.minusDays(1)).valid())
        assertFalse(LedgerFilters(minSen = 2000, maxSen = 1000).valid())
    }

    @Test fun splitIsAtomicPreservesTotalAndCanBeUndone() = runBlocking<Unit> {
        val pets = repo.saveCategory(null, "Aquarium", "Other")
        repo.addConfirmed(payment(10000))
        repo.payments.await { it.size == 1 }
        val original = repo.payments.value.single()
        try { repo.splitConfirmed(original, listOf(Category.Food to 6000L, pets to 3000L)); fail("Mismatched split accepted") } catch (_: IllegalArgumentException) { }
        assertEquals(1, repo.payments.value.size)
        val undo = repo.splitConfirmed(original, listOf(Category.Food to 7000L, pets to 3000L))
        repo.payments.await { it.size == 2 }
        assertEquals(10000L, repo.payments.value.sumOf { it.amountSen })
        assertEquals(1, repo.payments.value.paymentCount())
        assertEquals(1, SummaryStateFactory.build(repo.payments.value, BudgetBook(), repo.currentMonth(), repo.today()).paymentCount)
        assertEquals(1, repo.payments.value.map { it.splitGroup }.distinct().size)
        assertNotNull(repo.payments.value.first().splitGroup)
        assertEquals(3000L, repo.payments.value.first { it.category == pets }.amountSen)
        undo(); repo.flush()
        repo.payments.await { it.size == 1 && it.single() == original }
    }

    @Test fun monthlyBillConfirmationAndReminderAreDeduplicatedAndPauseIsRespected() = runBlocking<Unit> {
        val due = repo.today()
        val id = repo.saveTemplate(payment(5500), "Phone bill", due)
        repo.templates.await { it.size == 1 }
        val generation = SessionStore.generation
        assertEquals(0, repo.deliverBillReminders(due.atTime(9, 0), generation) { false })
        assertEquals(1, repo.deliverBillReminders(due.atTime(9, 0), generation) { true })
        assertEquals(0, repo.deliverBillReminders(due.atTime(10, 0), generation) { fail("Duplicate reminder"); true })
        repo.pauseTemplate(id, true)
        assertFalse(repo.confirmBill(id, due.toString()))
        repo.pauseTemplate(id, false)
        assertTrue(repo.confirmBill(id, due.toString()))
        assertFalse(repo.confirmBill(id, due.toString()))
        repo.payments.await { it.size == 1 }
        repo.templates.await { it.single().nextDate != due.toString() }
        assertEquals(5500L, repo.payments.value.single().amountSen)
        assertTrue(LocalDate.parse(repo.templates.value.single().nextDate) > due)
        assertEquals(LocalDate.of(2027, 2, 28), AccountRepository.nextBillDate(LocalDate.of(2027, 1, 31), 31, 1))
        assertEquals(LocalDate.of(2027, 3, 31), AccountRepository.nextBillDate(LocalDate.of(2027, 2, 28), 31, 1))
    }
}
