package com.simplify.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.model.Category
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.budget.BudgetRoute
import com.simplify.app.ui.theme.SimplifyTheme
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class BudgetInputTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    @Volatile private var delayWrites = false
    private val writesAllowed = CountDownLatch(1)

    @Before fun setup() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(context,
            androidx.work.Configuration.Builder().setExecutor(androidx.work.testing.SynchronousExecutor()).build())
        Accounts.initForTests {
            Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java)
                .setQueryCallback(object : RoomDatabase.QueryCallback {
                    override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                        if (delayWrites && sqlQuery.contains("month_budgets") && sqlQuery.startsWith("INSERT"))
                            check(writesAllowed.await(10, TimeUnit.SECONDS)) { "Test did not release budget writes" }
                    }
                }, Executor { it.run() }).build()
        }
        SessionStore.start(object : SessionStorage {
            override fun read() = Session(SessionMode.None)
            override fun write(s: Session) = Unit
        })
        SessionStore.startDemo()
    }
    @After fun cleanup() {
        writesAllowed.countDown()
        SessionStore.signOut()
        Accounts.closeCurrent()
    }
    private fun assertCursor(field: SemanticsNodeInteraction, position: Int) =
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(position)))

    @Test fun monthlyTypingAndMiddleEditsKeepTheirCursorEvenWhenRoomWritesAreDelayed() {
        compose.setContent { SimplifyTheme { BudgetRoute({}) } }
        val field = compose.onNodeWithContentDescription("Monthly budget (RM)")
        delayWrites = true
        field.performClick().performTextClearance()
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")))
        var typed = ""
        for (digit in "1234") {
            typed += digit
            field.performTextInput(digit.toString())
            field.assertTextEquals(typed)
            assertCursor(field, typed.length)
        }
        writesAllowed.countDown()
        compose.waitUntil(5_000) {
            field.fetchSemanticsNode()
            Accounts.current.budgets.value.forMonth(Accounts.current.currentMonth()).monthlySen == 123400L
        }
        field.assertTextEquals("1234")
        assertCursor(field, 4)
        field.performTextInputSelection(TextRange(1))
        field.performTextInput("9")
        field.assertTextEquals("19234")
        assertCursor(field, 2)
        field.performTextInputSelection(TextRange(1, 2))
        field.performTextInput("")
        field.assertTextEquals("1234")
        assertCursor(field, 1)
    }

    @Test fun categoryTypingAndStepUndoKeepDisplayedAndSavedAmountsConsistent() {
        compose.setContent { SimplifyTheme { BudgetRoute({}) } }
        val field = compose.onNodeWithContentDescription("Limit (RM)")
        field.performScrollTo().performClick().performTextClearance()
        for ((index, digit) in "450".withIndex()) {
            field.performTextInput(digit.toString())
            field.assertTextEquals("450".take(index + 1))
            assertCursor(field, index + 1)
        }
        compose.waitUntil(5_000) {
            field.fetchSemanticsNode()
            Accounts.current.budgets.value.forMonth(Accounts.current.currentMonth()).limit(Category.Food) == 45000L
        }
        compose.onNodeWithContentDescription("Raise limit by RM 50").performClick()
        compose.waitUntil(5_000) { field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text == "500" }
        compose.onNode(hasText("Undo", ignoreCase = true) and hasClickAction()).performClick()
        compose.waitUntil(5_000) { field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text == "450" }
    }
}
