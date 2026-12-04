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

    @Before fun setup() {
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build() }
        session = RoomSessionStorage(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build())
        SessionStore.start(session)
        SessionStore.signedIn("Chat tester", "18d873d6-41f5-4be5-a50e-7bf4a6e79543")
    }
    @After fun cleanup() {
        store.clear(); SessionStore.signOut(); Accounts.closeCurrent(); session.close()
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
