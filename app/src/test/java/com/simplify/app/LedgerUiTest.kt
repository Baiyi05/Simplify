package com.simplify.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.*
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.ai.*
import com.simplify.app.data.db.*
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.spending.*
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LedgerUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var session: RoomSessionStorage
    private val store = ViewModelStore()
    @Before fun setup() {
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build() }
        session = RoomSessionStorage(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build())
        SessionStore.start(session)
        SessionStore.signedIn("Ledger UI tester", "18d873d6-41f5-4be5-a50e-7bf4a6e79543")
        AiApiProvider.testOverride = FakeAiApi(0)
    }
    @After fun cleanup() { store.clear(); SessionStore.signOut(); Accounts.closeCurrent(); session.close(); AiApiProvider.testOverride = null }

    @Test fun categoryCreatedInsideAddKeepsDraftAndSavesWithNewCategory() {
        runBlocking { Accounts.current.saveCategory("Food", "Food & mamak", "Bills") }
        lateinit var vm: QuickAddViewModel
        compose.runOnUiThread { vm = QuickAddViewModel(); store.put("add", vm) }
        var saved = false
        compose.setContent { SimplifyTheme { QuickAddRoute({}, { saved = true }, vm) } }
        compose.onNodeWithContentDescription("Amount (RM)").performScrollTo().performTextInput("18.50")
        compose.onNodeWithContentDescription("Merchant").performScrollTo().performTextInput("Pet shop")
        compose.onNodeWithText("+ Category", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Category name").performTextInput("Aquarium")
        compose.onNodeWithText("Food", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithText("Save category", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Aquarium", ignoreCase = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Aquarium", ignoreCase = true).assertIsSelected()
        assertEquals("18.50", vm.state.value.amount)
        assertEquals("Pet shop", vm.state.value.merchant)
        compose.onNodeWithText("Save RM 18.50", ignoreCase = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Aquarium", ignoreCase = true).fetchSemanticsNodes(); saved }
        val p = Accounts.current.payments.value.single()
        assertEquals("Aquarium", Accounts.current.categoryTitle(p.category))
        assertEquals("Food", Accounts.current.categories.value.single { it.id == p.category.name }.icon)
        assertEquals(1850L, p.amountSen)
    }

    @Test fun detailEditsAmountMerchantAndTypeAndRecordAgainPrefillsToday() {
        val repo = Accounts.current
        runBlocking { repo.addConfirmed(Payment(0, "Old cafe", 1000, Category.Food, repo.now().minusDays(2), source = PaymentSource.Manual)) }
        compose.waitUntil(5_000) { repo.payments.value.size == 1 }
        lateinit var vm: PaymentDetailViewModel
        compose.runOnUiThread { vm = PaymentDetailViewModel(SavedStateHandle(mapOf("id" to repo.payments.value.single().id))); store.put("detail", vm) }
        var copied = false
        compose.setContent { SimplifyTheme { PaymentDetailRoute({}, {}, vm, { copied = true }) } }
        compose.onNodeWithContentDescription("Amount (RM)").performTextReplacement("24.50")
        compose.onNodeWithContentDescription("Merchant").performTextReplacement("New cafe")
        compose.onNodeWithText("Income", ignoreCase = true).performClick()
        compose.onNodeWithText("Record again", ignoreCase = true).performScrollTo().performClick()
        assertTrue(copied)
        val prefill = com.simplify.app.ui.screens.add.QuickAddPrefill.take()!!
        assertEquals("New cafe", prefill.merchant)
        assertEquals(2450L, prefill.amountSen)
        assertEquals(PaymentKind.Income, prefill.kind)
        assertEquals(repo.today(), prefill.time!!.toLocalDate())
        compose.onNodeWithText("Save changes", ignoreCase = true).performClick()
        compose.waitUntil(5_000) { repo.payments.value.single().merchant == "New cafe" }
        assertEquals(PaymentKind.Income, repo.payments.value.single().kind)
    }

    @Test fun splitSheetRequiresExactTotalAndPersistsAllocations() {
        val repo = Accounts.current
        runBlocking { repo.addConfirmed(Payment(0, "Supermarket", 10000, Category.Food, repo.now(), source = PaymentSource.Manual)) }
        compose.waitUntil(5_000) { repo.payments.value.size == 1 }
        lateinit var vm: PaymentDetailViewModel
        compose.runOnUiThread { vm = PaymentDetailViewModel(SavedStateHandle(mapOf("id" to repo.payments.value.single().id))); store.put("detail", vm) }
        compose.setContent { SimplifyTheme { PaymentDetailRoute({}, {}, vm) } }
        compose.onNodeWithText("Split saved expense", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Part 1 amount").performScrollTo().performTextReplacement("70")
        compose.onNodeWithContentDescription("Part 2 amount").performScrollTo().performTextInput("20")
        compose.onNodeWithText("Confirm split", ignoreCase = true).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Part 2 amount").performScrollTo().performTextReplacement("30")
        compose.onNodeWithText("Confirm split", ignoreCase = true).performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(5_000) { repo.payments.value.size == 2 }
        assertEquals(10000L, repo.payments.value.sumOf { it.amountSen })
        assertEquals(setOf(Category.Food, Category.Other), repo.payments.value.map { it.category }.toSet())
    }

    @Test fun filtersAndTemplatesHaveWorkingEntryPointsAndTotals() {
        val repo = Accounts.current
        val pets = runBlocking { repo.saveCategory(null, "Aquarium", "Other") }
        val payment = Payment(0, "Pet shop", 1850, pets, repo.now(), source = PaymentSource.Manual)
        runBlocking { repo.addAllConfirmed(listOf(payment, payment.copy(merchant = "Cafe", category = Category.Food))); repo.saveTemplate(payment, "Pet food") }
        compose.waitUntil(5_000) { repo.payments.value.size == 2 && repo.categories.value.any { it.id == pets.name } }
        lateinit var vm: SpendingViewModel
        compose.runOnUiThread { vm = SpendingViewModel(); store.put("list", vm) }
        var used = false
        compose.setContent { SimplifyTheme { SpendingRoute({}, { used = true }, {}, vm) } }
        compose.onNodeWithText("Filters", ignoreCase = true).performClick()
        compose.onNode(hasText("Aquarium", ignoreCase = true) and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected)).performScrollTo().performClick()
        compose.onNodeWithText("Apply filters", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntil(5_000) { vm.state.value.count == 1 }
        compose.onNodeWithText("1 record · Spent RM 18.50").assertIsDisplayed()
        compose.onNodeWithText("Cafe").assertDoesNotExist()
        capture("filtered-ledger")
        compose.onNodeWithText("Templates & bills", ignoreCase = true).performClick()
        compose.onNodeWithText("Use template", ignoreCase = true).performScrollTo().performClick()
        assertTrue(used)
        val prefill = com.simplify.app.ui.screens.add.QuickAddPrefill.take()!!
        assertEquals(pets, prefill.category)
        assertEquals(repo.today(), prefill.time!!.toLocalDate())
    }

    @Test fun dateRangeFiltersUseCalendarWithoutAnUnnecessaryTimePicker() {
        var selected: LedgerFilters? = null
        compose.setContent { SimplifyTheme { LedgerFilterSheet(LedgerFilters(), {}, { selected = it }) } }
        compose.onNodeWithContentDescription("Filter start date").performClick()
        compose.onNode(hasText("OK", ignoreCase = true) and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Filter end date").performScrollTo().performClick()
        compose.onNode(hasText("OK", ignoreCase = true) and hasClickAction()).performClick()
        compose.onNodeWithText("Apply filters", ignoreCase = true).performScrollTo().performClick()
        assertEquals(Accounts.current.today(), selected?.from)
        assertEquals(Accounts.current.today(), selected?.to)
    }

    @Config(qualifiers = "w360dp-h740dp-mdpi")
    @Test fun filterSheetAllChipsClearDatesAmountsAndClose() {
        var selected: LedgerFilters? = null
        var dismissed = false
        compose.setContent { SimplifyTheme { LedgerFilterSheet(LedgerFilters(), { dismissed = true }, { selected = it }) } }
        val selectable = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected)
        // "All" is a chip in both groups, selected while nothing narrower is picked.
        compose.onAllNodes(hasText("All") and selectable).assertCountEquals(2).assertAll(isSelected())
        compose.onNode(hasText("Transfer") and selectable).performScrollTo().performClick().assertIsSelected()
        compose.onAllNodes(hasText("All") and selectable)[0].assertIsNotSelected()
        // Clear dates only once a date is set.
        compose.onNodeWithText("Clear dates").assertDoesNotExist()
        compose.onNodeWithContentDescription("Filter start date").performScrollTo().performClick()
        compose.onNode(hasText("OK", ignoreCase = true) and hasClickAction()).performClick()
        compose.onNodeWithText("Clear dates").performScrollTo().performClick()
        compose.onNodeWithText("Clear dates").assertDoesNotExist()
        // Min and max side by side; min > max is flagged inline.
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("20")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("10")
        compose.onNodeWithText("Below min", ignoreCase = true).assertExists()
        compose.onAllNodes(hasSetTextAction())[1].performTextClearance()
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("30")
        compose.onNodeWithText("Below min", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Apply filters", ignoreCase = true).performScrollTo().performClick()
        assertEquals(LedgerFilters(minSen = 2000, maxSen = 3000, kind = PaymentKind.Transfer), selected)
        compose.onNodeWithContentDescription("Close filters").performClick()
        assertTrue(dismissed)
    }

    private fun capture(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/reports/ledger-previews/$name.png").apply { parentFile!!.mkdirs(); outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        bitmap.recycle()
    }
}
