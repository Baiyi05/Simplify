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
import com.simplify.app.data.ai.*
import com.simplify.app.data.db.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.ask.*
import com.simplify.app.ui.components.BottomNavBar
import com.simplify.app.ui.components.BottomNavItem
import com.simplify.app.ui.navigation.Tab
import com.simplify.app.ui.theme.SimplifyTheme
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var session: RoomSessionStorage
    private val store = ViewModelStore()
    @Volatile private var delaySearch = false
    private val searchesAllowed = java.util.concurrent.CountDownLatch(1)

    @Before fun setup() {
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java)
            .setQueryCallback(object : androidx.room.RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    if (delaySearch && sqlQuery.contains("LIKE", ignoreCase = true))
                        check(searchesAllowed.await(10, java.util.concurrent.TimeUnit.SECONDS))
                }
            }, java.util.concurrent.Executor { it.run() }).build() }
        session = RoomSessionStorage(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build())
        SessionStore.start(session)
        SessionStore.signedIn("Chat tester", "18d873d6-41f5-4be5-a50e-7bf4a6e79543")
    }
    @After fun cleanup() {
        searchesAllowed.countDown()
        store.clear(); SessionStore.signOut(); Accounts.closeCurrent(); session.close()
    }

    @Test fun modelTextAppearsBeforeCompletionAndStopStaysAvailable() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val ai = object : AiApi by FakeAiApi(0), StreamingAskApi {
            override suspend fun intent(input: IntentInput) = QueryScope(input.today, input.today)
            override fun streamAsk(request: AskRequest) = kotlinx.coroutines.flow.flow {
                emit(AskStreamEvent("delta", "Your food spending"))
                gate.await()
                emit(AskStreamEvent("delta", " is RM420."))
                emit(AskStreamEvent("done", response = AskResponse("Your food spending is RM420.", "", emptyList(), 0)))
            }
        }
        lateinit var vm: AskViewModel
        compose.runOnUiThread { vm = AskViewModel(ai); store.put("stream", vm) }
        compose.setContent { SimplifyTheme { AskRoute({}, {}, {}, vm) } }
        compose.onNodeWithContentDescription("Ask about your spending").performTextInput("Explain food")
        compose.onNodeWithContentDescription("Send").performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Your food spending")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Stop response").assertIsEnabled()
        compose.onNodeWithText("Writing…").assertIsDisplayed()
        compose.onNodeWithText("Confirm changes", ignoreCase = true).assertDoesNotExist()
        capture("streaming")
        compose.runOnUiThread { gate.complete(Unit) }
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Your food spending is RM420.")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Writing…").assertDoesNotExist()
    }

    @Test fun agentPreviewCanBeConfirmedAndReversedFromChat() {
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun intent(input: IntentInput) = QueryScope(input.today, input.today,
                action = ActionSpec("budget", "Food", amount = 150.0))
        }
        lateinit var vm: AskViewModel
        compose.runOnUiThread { vm = AskViewModel(ai); store.put("agent", vm) }
        compose.setContent { SimplifyTheme { AskRoute({}, {}, {}, vm) } }
        compose.onNodeWithContentDescription("Ask about your spending").performTextInput("Set Food budget RM150")
        compose.onNodeWithContentDescription("Send").performClick()
        compose.waitUntil(10000) {
            compose.onAllNodes(hasText("Confirm changes", ignoreCase = true) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        val repo = Accounts.current
        fun limit() = repo.budgets.value.forMonth(repo.currentMonth()).limit(com.simplify.app.data.model.Category.Food)
        assertEquals(null, limit())
        capture("agent-preview")
        compose.onNodeWithText("Confirm changes", ignoreCase = true).performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Undo")).fetchSemanticsNodes().isNotEmpty() && limit() == 15000L }
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Undone.")).fetchSemanticsNodes().isNotEmpty() && limit() == null }
    }

    @Test fun mobileComposerAndHistoryOpenSavedConversationsWithoutRequestingAi() {
        var calls = 0
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse {
                calls++
                return AskResponse("You spent RM 42.50 on food this month. Your biggest purchase was lunch at the cafe. Try a weekly food budget to keep things comfortable.", "RM 42.50", emptyList(), 3)
            }
        }
        lateinit var vm: AskViewModel
        compose.runOnUiThread { vm = AskViewModel(ai); store.put("ask", vm) }
        compose.setContent { SimplifyTheme {
            val tabs = Tab.entries.map { BottomNavItem(context.getString(it.label), it.icon, it.selectedIcon) }
            AskRoute({}, {}, { BottomNavBar(tabs, 3, {}) }, vm)
        } }
        compose.onNodeWithTag("chat-starters").assertIsDisplayed()
        compose.onNodeWithText("YOUR SPENDING, EXPLAINED").assertDoesNotExist()
        val emptyComposer = compose.onNodeWithTag("chat-composer").fetchSemanticsNode().boundsInRoot
        assertTrue("Empty composer should stay compact", emptyComposer.height <= 64f)
        val starters = compose.onNodeWithTag("chat-starters").fetchSemanticsNode().boundsInRoot
        assertTrue("Suggestions belong in the chat body", starters.bottom < emptyComposer.top - 80f)
        capture("new-chat")
        compose.onNodeWithContentDescription("Send").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Ask about your spending").apply {
            // Input remains multiline: Return inserts a line rather than submitting.
            performTextInput("How much did I spend on food?\nShow my monthly total.")
        }
        compose.waitUntil(5_000) { vm.state.value.input.contains("monthly total") }
        capture("input")
        compose.onNodeWithContentDescription("Send").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("You spent RM 42.50", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNodeWithTag("chat-starters").assertDoesNotExist()
        capture("chat")
        compose.onNodeWithContentDescription("Chat history").performClick()
        compose.onNodeWithText("Your conversations").assertIsDisplayed()
        capture("history", dialog = true)
        compose.onNodeWithText("New conversation", ignoreCase = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Chat history").performClick()
        compose.onNodeWithText("How much did I spend on food? Show my monthly total.").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("You spent RM 42.50", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, calls)
    }

    @Test fun composerGrowsWithMultilineTextAndShrinksWhenCleared() {
        compose.setContent { SimplifyTheme {
            val text = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            com.simplify.app.ui.components.ChatComposer(text.value, { text.value = it }, {}, "Send", "Message")
        } }
        val composer = compose.onNodeWithTag("chat-composer")
        val field = compose.onNodeWithContentDescription("Message")
        val emptyHeight = composer.fetchSemanticsNode().boundsInRoot.height
        field.performTextInput("One line")
        assertEquals(emptyHeight, composer.fetchSemanticsNode().boundsInRoot.height, 1f)
        field.performTextReplacement("One\nTwo\nThree\nFour\nFive")
        compose.waitForIdle()
        val expandedHeight = composer.fetchSemanticsNode().boundsInRoot.height
        assertTrue(expandedHeight > emptyHeight + 30f)
        field.performTextReplacement("One\nTwo\nThree\nFour\nFive\nSix\nSeven")
        compose.waitForIdle()
        assertEquals(expandedHeight, composer.fetchSemanticsNode().boundsInRoot.height, 1f)
        field.performTextClearance()
        compose.waitForIdle()
        assertEquals(emptyHeight, composer.fetchSemanticsNode().boundsInRoot.height, 1f)
        compose.onNodeWithText("YOUR SPENDING, EXPLAINED").assertDoesNotExist()
    }

    @Test fun lostImportDraftShowsAnExitInsteadOfABlankScreen() {
        com.simplify.app.ui.screens.add.ImportSession.plan = null
        var back = false
        compose.setContent { SimplifyTheme { com.simplify.app.ui.screens.add.ImportReviewRoute({}, { back = true }) } }
        compose.onNodeWithText("This import is no longer available. Choose the statement again to continue.").assertIsDisplayed()
        compose.onNodeWithText("Go back", ignoreCase = true).performClick()
        assertEquals(true, back)
    }

    @Test fun removedPaymentShowsAnExitInsteadOfABlankScreen() {
        lateinit var vm: com.simplify.app.ui.screens.spending.PaymentDetailViewModel
        compose.runOnUiThread {
            vm = com.simplify.app.ui.screens.spending.PaymentDetailViewModel(androidx.lifecycle.SavedStateHandle(mapOf("id" to 999999L)))
            store.put("missing-payment", vm)
        }
        var back = false
        compose.setContent { SimplifyTheme { com.simplify.app.ui.screens.spending.PaymentDetailRoute({ back = true }, {}, vm) } }
        compose.onNodeWithText("Payment unavailable").assertIsDisplayed()
        compose.onNodeWithText("Go back", ignoreCase = true).performClick()
        assertEquals(true, back)
    }

    @Test fun historySearchUpdatesTypingAndCursorBeforeRoomReturns() {
        lateinit var vm: AskViewModel
        compose.runOnUiThread { vm = AskViewModel(FakeAiApi(0)); store.put("search", vm) }
        compose.setContent { SimplifyTheme { AskRoute({}, {}, {}, vm) } }
        compose.onNodeWithContentDescription("Chat history").performClick()
        delaySearch = true
        val field = compose.onNodeWithContentDescription("Search conversations")
        field.performClick()
        for ((index, letter) in "Lunch".withIndex()) {
            field.performTextInput(letter.toString())
            field.assertTextEquals("Lunch".take(index + 1))
            field.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange,
                androidx.compose.ui.text.TextRange(index + 1)))
        }
        field.performTextInputSelection(androidx.compose.ui.text.TextRange(1))
        field.performTextInput("x")
        searchesAllowed.countDown()
        compose.waitForIdle()
        field.assertTextEquals("Lxunch")
        assertEquals("Lxunch", vm.state.value.historyQuery)
    }

    @Test fun sharedMultilineFieldStartsCompactCapsHeightAndShrinks() {
        compose.setContent { SimplifyTheme {
            val text = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
            com.simplify.app.ui.components.SimplifyTextField(text.value, { text.value = it },
                label = "Description", placeholder = "A deliberately long example that should not make an empty input taller", singleLine = false)
        } }
        val field = compose.onNodeWithContentDescription("Description")
        val initial = field.fetchSemanticsNode().boundsInRoot.height
        field.performTextInput("One")
        assertEquals(initial, field.fetchSemanticsNode().boundsInRoot.height, 1f)
        field.performTextReplacement("One\nTwo\nThree\nFour\nFive")
        compose.waitForIdle()
        val expanded = field.fetchSemanticsNode().boundsInRoot.height
        assertTrue(expanded > initial + 30f)
        field.performTextReplacement("One\nTwo\nThree\nFour\nFive\nSix\nSeven")
        compose.waitForIdle()
        assertEquals(expanded, field.fetchSemanticsNode().boundsInRoot.height, 1f)
        field.performTextClearance()
        compose.waitForIdle()
        assertEquals(initial, field.fetchSemanticsNode().boundsInRoot.height, 1f)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h480dp-mdpi")
    fun confirmationActionsRemainReachableOnSmallScreensWithLargeText() {
        var confirmed = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 1.3f)) {
                SimplifyTheme { com.simplify.app.ui.components.ConfirmDialog("Delete everything?",
                    "All payments and saved conversations on this phone will be removed. ".repeat(8),
                    "Delete everything", "Keep my data", { confirmed = true }, {}) }
            }
        }
        compose.onNode(hasText("Keep my data", ignoreCase = true) and hasClickAction()).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Delete everything", ignoreCase = true) and hasClickAction()).performScrollTo().assertIsDisplayed().performClick()
        assertTrue(confirmed)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h480dp-mdpi")
    fun statementUnlockCanScrollToSubmitOnSmallScreensWithLargeText() {
        var submitted = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 1.3f)) {
                SimplifyTheme { com.simplify.app.ui.screens.add.UnlockSheet(com.simplify.app.ui.screens.add.LockState(),
                    { submitted = true }, {}, {}) }
            }
        }
        compose.onNodeWithContentDescription("Password").performScrollTo().performTextInput("0123456789")
        compose.onNode(hasText("Unlock", ignoreCase = true) and hasClickAction()).performScrollTo().assertIsDisplayed().performClick()
        assertTrue(submitted)
    }

    private fun capture(name: String, dialog: Boolean = false) {
        val file = File("build/reports/chat-previews/$name.png")
        file.parentFile!!.mkdirs()
        compose.runOnIdle {
            val view = if (dialog) ShadowDialog.getLatestDialog().window!!.decorView else compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
