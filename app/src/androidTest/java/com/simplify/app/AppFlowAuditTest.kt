package com.simplify.app

import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.simplify.app.data.ai.*
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.navigation.SimplifyApp
import com.simplify.app.ui.screens.add.*
import com.simplify.app.ui.theme.SimplifyTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Runs real Compose navigation, Android IME and local Room on an emulator/device. */
@RunWith(AndroidJUnit4::class)
class AppFlowAuditTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun setup() {
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build() }
        SessionStore.start(object : SessionStorage {
            override fun read() = Session(SessionMode.None)
            override fun write(s: Session) = Unit
        })
        SessionStore.startDemo()
        AiApiProvider.testOverride = FakeAiApi(0)
        compose.runOnUiThread {
            compose.activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false)
        }
    }
    @After fun cleanup() {
        AiApiProvider.testOverride = null
        ImportSession.plan = null
        ImportSession.pendingUri = null
        compose.runOnIdle { SessionStore.signOut() }
        compose.waitForIdle()
        Accounts.closeCurrent()
    }
    private fun start() = compose.setContent { SimplifyTheme { SimplifyApp() } }
    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntil(15_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    private fun click(text: String) = compose.onAllNodes(hasText(text, ignoreCase = true) and hasClickAction()).onFirst().performClick()
    private fun tab(text: String) = compose.onNode(hasText(text) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
    private fun hideKeyboard() {
        compose.runOnUiThread {
            // Bottom sheets have their own window. Do not ask Espresso to match a
            // focused Activity root while the IME or a dialog owns window focus.
            val roots = if (android.os.Build.VERSION.SDK_INT >= 29)
                android.view.inspector.WindowInspector.getGlobalWindowViews()
            else listOf(compose.activity.window.decorView)
            roots.forEach { root ->
                root.findFocus()?.clearFocus()
                androidx.core.view.ViewCompat.getWindowInsetsController(root)?.hide(WindowInsetsCompat.Type.ime())
            }
        }
        compose.waitForIdle()
    }

    @Test fun customCategoryAndFullEditingKeepTransfersOutOfSummary() {
        start(); tab("Spending"); click("Add")
        compose.onNodeWithContentDescription("Amount (RM)").performTextInput("18.50")
        compose.onNodeWithContentDescription("Merchant").performTextInput("Native Pet Shop")
        hideKeyboard()
        compose.onNodeWithText("+ Category", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Category name").performTextInput("Native Pets")
        hideKeyboard()
        compose.onNodeWithText("Save category", ignoreCase = true).performScrollTo().performClick()
        waitFor(hasText("Native Pets", ignoreCase = true))
        click("Save RM 18.50")
        waitFor(hasText("Spending") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        waitFor(hasText("Native Pet Shop"))
        val repo = Accounts.current
        val saved = repo.payments.value.single { it.merchant == "Native Pet Shop" }
        assertEquals("Native Pets", repo.categoryTitle(saved.category))
        click("Native Pet Shop")
        compose.onNodeWithContentDescription("Amount (RM)").performTextReplacement("24.50")
        compose.onNodeWithContentDescription("Merchant").performTextReplacement("Native Own Transfer")
        hideKeyboard()
        compose.onNodeWithText("Transfer", ignoreCase = true).performScrollTo().performClick()
        click("Save changes")
        waitFor(hasText("Spending") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        waitFor(hasText("Native Own Transfer"))
        assertEquals(2450L, repo.payments.value.single { it.id == saved.id }.amountSen)
        assertEquals(com.simplify.app.data.model.PaymentKind.Transfer, repo.payments.value.single { it.id == saved.id }.kind)
        tab("Summary")
        compose.onNodeWithContentDescription("RM 842.60 spent").assertIsDisplayed()
    }

    @Test fun manualAddEditDeleteActuallyUpdatesTheLedger() {
        start(); tab("Spending"); click("Add")
        compose.onNodeWithContentDescription("Amount (RM)").performTextInput("12.34")
        compose.onNodeWithContentDescription("Merchant").performTextInput("Audit Cafe")
        hideKeyboard(); click("Save RM 12.34")
        waitFor(hasText("Spending") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        waitFor(hasText("Audit Cafe"))
        assertEquals(1234L, Accounts.current.payments.value.single { it.merchant == "Audit Cafe" }.amountSen)
        click("Audit Cafe")
        compose.onNodeWithContentDescription("Note").performScrollTo().performTextInput("Edited on emulator")
        hideKeyboard(); click("Save changes")
        waitFor(hasText("Spending") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        waitFor(hasText("Audit Cafe"))
        compose.waitUntil(5_000) { Accounts.current.payments.value.any { it.note == "Edited on emulator" } }
        click("Audit Cafe")
        compose.onNode(hasText("Delete this payment", ignoreCase = true)).performScrollTo().performClick()
        click("Delete")
        waitFor(hasText("Spending") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        compose.waitUntil(5_000) { Accounts.current.payments.value.none { it.merchant == "Audit Cafe" } }
    }

    @Test fun chatKeyboardDoesNotCoverSendAndHistoryCanRenameAndDelete() {
        var calls = 0
        AiApiProvider.testOverride = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse {
                calls++; return AskResponse("Emulator audit answer", null, emptyList(), request.recent.size)
            }
        }
        start(); tab("Ask AI")
        compose.onNodeWithContentDescription("Ask about your spending").performClick().performTextInput("Review my spending")
        compose.runOnUiThread { WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView).show(WindowInsetsCompat.Type.ime()) }
        compose.waitUntil(10_000) { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithContentDescription("Send").assertIsDisplayed().performClick()
        waitFor(hasText("Emulator audit answer"))
        hideKeyboard()
        compose.onNodeWithContentDescription("Chat history").performClick()
        compose.onNodeWithContentDescription("Options for Review my spending").performClick()
        click("Rename")
        compose.onNodeWithContentDescription("Conversation title").performTextReplacement("My audit chat")
        hideKeyboard(); click("Save")
        waitFor(hasText("My audit chat"))
        compose.onNodeWithContentDescription("Options for My audit chat").performClick()
        click("Delete"); click("Delete")
        waitFor(hasText("No saved conversations yet."))
        assertEquals(1, calls)
    }

    @Test fun budgetEditingPersistsAndSetupOffersAllSevenRealWidgetButtons() {
        start(); tab("Budget")
        compose.onNodeWithContentDescription("Monthly budget (RM)").performTextReplacement("1500")
        hideKeyboard()
        compose.waitUntil(5_000) { Accounts.current.budgets.value.forMonth(Accounts.current.currentMonth()).monthlySen == 150000L }
        tab("Summary")
        compose.onNodeWithContentDescription("Settings and privacy").performClick()
        compose.onNode(hasText("Check setup", ignoreCase = true)).performScrollTo().performClick()
        waitFor(hasText("TNG auto-log"))
        compose.onNode(hasText("Reconnect", ignoreCase = true)).assertDoesNotExist()
        compose.onNode(hasText("+ More options", ignoreCase = true)).performScrollTo().performClick()
        com.simplify.app.widget.SimplifyWidgets.catalog.forEach { spec ->
            compose.onNode(hasText("Add ${spec.label}", ignoreCase = true)).performScrollTo().assertHasClickAction()
        }
    }

    @Test fun budgetDigitsStayInOrderAndCursorCanEditTheMiddle() {
        start(); tab("Budget")
        val field = compose.onNodeWithContentDescription("Monthly budget (RM)")
        field.performClick().performTextClearance()
        for ((index, digit) in "1200".withIndex()) {
            field.performTextInput(digit.toString())
            field.assertTextEquals("1200".take(index + 1))
            field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(index + 1)))
        }
        compose.waitUntil(5_000) { Accounts.current.budgets.value.forMonth(Accounts.current.currentMonth()).monthlySen == 120000L }
        field.assertTextEquals("1200")
        field.performTextInputSelection(TextRange(1))
        field.performTextInput("5")
        field.assertTextEquals("15200")
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(2)))
        hideKeyboard()
    }

    @Test fun importReviewSelectionAndConfirmationWritesOnlyChosenPayments() {
        val date = Accounts.current.today()
        val originalIds = Accounts.current.payments.value.map { it.id }.toSet()
        ImportSession.plan = ImportPlan("audit.pdf",
            listOf(StatementRow("unclear", date, "Audit merchant", 750, null)), emptyList(),
            listOf(StatementRow("sorted", date, "Audit toll", 350, com.simplify.app.data.model.Category.Toll)))
        var imported = false
        compose.setContent { SimplifyTheme { ImportReviewRoute({ imported = true }, {}) } }
        compose.onNode(hasText("Food & mamak") and hasClickAction()).performScrollTo().performClick()
        click("Import 2 payments")
        // The insert commits before Room's observable query publishes its new snapshot.
        compose.waitUntil(10_000) { imported && Accounts.current.payments.value.any { it.id !in originalIds } }
        val added = Accounts.current.payments.value.filter { it.id !in originalIds }
        assertEquals(2, added.size)
        val food = added.single { it.merchant == "Audit merchant" }
        assertEquals(750L, food.amountSen)
        assertEquals(com.simplify.app.data.model.Category.Food, food.category)
        val toll = added.single { it.merchant == "Audit toll" }
        assertEquals(350L, toll.amountSen)
        assertEquals(com.simplify.app.data.model.Category.Toll, toll.category)
        assertNull(ImportSession.plan)
    }
}
