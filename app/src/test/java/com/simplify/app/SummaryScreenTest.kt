package com.simplify.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.db.*
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.summary.*
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SummaryScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var session: RoomSessionStorage
    private val store = ViewModelStore()

    @Before fun setup() {
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build() }
        session = RoomSessionStorage(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build())
        SessionStore.start(session)
        SessionStore.signedIn("Summary tester", "18d873d6-41f5-4be5-a50e-7bf4a6e79543")
    }

    @After fun cleanup() {
        store.clear(); SessionStore.signOut(); Accounts.closeCurrent(); session.close()
    }

    @Test fun spendingDonutUsesRealAmountsAndResetsWhenMonthChanges() {
        val month = java.time.YearMonth.of(2026, 12)
        val custom = Category("custom_household")
        val data = listOf(Payment(1, "Cafe", 3000, Category.Food, month.atDay(2).atStartOfDay()),
            Payment(2, "Shop", 1000, custom, month.atDay(3).atStartOfDay()),
            Payment(3, "Own money", 9000, Category.Food, month.atDay(4).atStartOfDay(), kind = PaymentKind.Transfer),
            Payment(4, "Salary", 10000, Category.Other, month.atDay(4).atStartOfDay(), kind = PaymentKind.Income),
            Payment(5, "Last month", 1200, Category.Toll, month.minusMonths(1).atDay(3).atStartOfDay()))
        val selectedMonth = androidx.compose.runtime.mutableStateOf(month)
        compose.setContent { SimplifyTheme { CategoryShareChart(data, selectedMonth.value) } }
        compose.onNodeWithTag("chart-selected-amount").assertTextEquals("RM 40.00")
        compose.onNodeWithTag("chart-category-Food").performClick()
        compose.onNodeWithTag("chart-selected-amount").assertTextEquals("RM 30.00")
        compose.onNodeWithText("75.0%", substring = false).assertIsDisplayed()
        capture("category-chart")
        compose.onNodeWithTag("chart-category-custom_household").performClick()
        compose.onNodeWithTag("chart-selected-amount").assertTextEquals("RM 10.00")
        compose.runOnUiThread { selectedMonth.value = month.minusMonths(1) }
        compose.onNodeWithTag("chart-selected-amount").assertTextEquals("RM 12.00")
        compose.onNodeWithText("Total spent").assertIsDisplayed()
        compose.runOnUiThread { selectedMonth.value = month.minusMonths(2) }
        compose.onNodeWithTag("chart-selected-amount").assertTextEquals("RM 0.00")
        compose.onNodeWithText("No spending recorded for this month.").assertIsDisplayed()
    }

    @Test fun chartIncludesAllCustomCategoriesWithoutMixingSplitPayments() {
        val month = java.time.YearMonth.of(2026,12)
        val rows = (1..8).map { Payment(it.toLong(), "Shop", it * 100L, Category("custom_$it"), month.atDay(1).atStartOfDay(), splitGroup = "same") }
        assertEquals(3600L, spendingSlices(rows, month).sumOf { it.sen })
        compose.setContent { SimplifyTheme { CategoryShareChart(rows, month) } }
        compose.onNodeWithTag("chart-category-custom_1").assertDoesNotExist()
        compose.onNodeWithText("All 8 categories").performClick()
        compose.onNodeWithTag("chart-category-custom_1").assertExists()
        compose.onNodeWithTag("chart-category-custom_1").performClick()
        compose.onNodeWithTag("chart-selected-amount").assertTextEquals("RM 1.00")
    }

    @Test fun detectiveOpensTheActualPurchase() {
        val repo = Accounts.current
        val now = repo.now()
        runBlocking {
            repo.addConfirmed(Payment(0, "Cafe A", 500, Category.Food, now.minusDays(8)))
            repo.addConfirmed(Payment(0, "Cafe B", 2000, Category.Food, now))
        }
        var opened: Long? = null
        lateinit var vm: SummaryViewModel
        compose.runOnUiThread { vm = SummaryViewModel(); store.put("detective", vm) }
        compose.setContent { SimplifyTheme {
            SummaryRoute(SummaryActions({}, {}, {}, {}, {}, {}, { opened = it }), {}, vm)
        } }
        compose.waitUntil(10000) { compose.onAllNodes(hasText("RM 15.00 more", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        capture("detective")
        compose.onNodeWithText("See changes & records").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Cafe B · RM 20.00", substring = true)).performScrollTo().performClick()
        assertEquals(repo.payments.value.first { it.merchant == "Cafe B" }.id, opened)
    }

    @Test fun countAndLogUpdateWithoutBudgetAndMonthPickerShowsHistoricalPayments() {
        val repo = Accounts.current
        val month = repo.currentMonth()
        val previous = month.minusMonths(1)
        lateinit var vm: SummaryViewModel
        var opened: Long? = null
        compose.runOnUiThread { vm = SummaryViewModel(); store.put("summary", vm) }
        compose.setContent { SimplifyTheme {
            SummaryRoute(SummaryActions({}, {}, {}, {}, {}, {}, { opened = it }), {}, vm)
        } }
        compose.onNode(hasText("0 PAYMENTS", substring = true)).assertIsDisplayed()
        val lunch = Payment(0, "Lunch cafe", 2000, Category.Food, month.atDay(1).atTime(12, 0))
        runBlocking { repo.addConfirmed(lunch) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("1 PAYMENT", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Spend log").assertIsDisplayed()
        compose.onNodeWithText("Nothing here yet.").assertDoesNotExist()
        compose.onNodeWithText("Lunch cafe").assertIsDisplayed().performClick()
        assertEquals(repo.payments.value.first().id, opened)
        capture("summary-without-budget")

        runBlocking {
            repo.addConfirmed(lunch.copy(merchant = "Train fare", amountSen = 350, category = Category.Transport, time = month.atDay(1).atTime(13, 0)))
            repo.addConfirmed(lunch.copy(merchant = "Previous month cafe", amountSen = 1250, time = previous.atDay(1).atTime(12, 0)))
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("2 PAYMENTS", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(context.getString(R.string.amount_spent_description, "23.50")).assertIsDisplayed()
        compose.onNodeWithContentDescription("Change month").performClick()
        val monthLabel = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
        compose.onNodeWithText(previous.format(monthLabel), ignoreCase = true).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Previous month cafe")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(context.getString(R.string.amount_spent_description, "12.50")).assertIsDisplayed()
        compose.onNode(hasText("1 PAYMENT", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Lunch cafe").assertDoesNotExist()
        assertEquals(previous, vm.state.value.selectedMonth)
        capture("summary-history")

        compose.onNodeWithText(previous.format(monthLabel)).performClick()
        compose.onNodeWithText("Previous", ignoreCase = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("0 PAYMENTS", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(context.getString(R.string.amount_spent_description, "0.00")).assertIsDisplayed()
        compose.onNodeWithText("Previous month cafe").assertDoesNotExist()
        compose.onNodeWithContentDescription("Change month").performClick()
        compose.onNodeWithText(month.format(monthLabel), ignoreCase = true).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("2 PAYMENTS", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(context.getString(R.string.amount_spent_description, "23.50")).assertIsDisplayed()
    }

    @Test fun budgetedMonthAlsoShowsLogsAndShowMoreOpensOlderRecords() {
        val repo = Accounts.current
        val month = repo.currentMonth()
        val payments = (1L..12L).map { id -> Payment(id, "Merchant $id", 100, Category.Food, month.atDay(id.toInt()).atTime(12, 0)) }
        val state = SummaryStateFactory.build(payments, BudgetBook(mapOf(month to Budget.DEMO)), month, repo.today())
        var opened: Long? = null
        compose.setContent { SimplifyTheme {
            SummaryScreen(state, SummaryActions({}, {}, {}, {}, {}, {}, { opened = it }), {}, {})
        } }
        compose.onNode(hasText("12 PAYMENTS", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Spend log").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Merchant 1").assertDoesNotExist()
        compose.onNodeWithText("Show more (2)", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithText("Merchant 1").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1L, opened)
        compose.onNodeWithText("Show more (2)", ignoreCase = true).assertDoesNotExist()
    }

    private fun capture(name: String) {
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File("build/reports/summary-previews/$name.png").apply {
                parentFile!!.mkdirs()
                outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            bitmap.recycle()
        }
    }
}
