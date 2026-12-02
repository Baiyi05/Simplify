package com.simplify.app.data.session

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoScenarioStore
import com.simplify.app.data.fake.FakeBudgetStore
import com.simplify.app.data.fake.FakePaymentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the user is in the app. None = show Welcome. */
enum class SessionMode { None, Google, Demo }

data class Session(val mode: SessionMode, val name: String = "")

/**
 * Who is signed in (kept across restarts) and the data that goes with it:
 * the demo account has the 46 sample payments; a new Google account starts empty
 * (first-run Summary). Step 4 moves the data into Room.
 */
object SessionStore {
    private lateinit var prefs: SharedPreferences
    private val _session = MutableStateFlow(Session(SessionMode.None))
    val session: StateFlow<Session> = _session.asStateFlow()

    /** Call once at start-up. */
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)
        val mode = runCatching { SessionMode.valueOf(prefs.getString(KEY_MODE, null)!!) }.getOrDefault(SessionMode.None)
        _session.value = Session(mode, prefs.getString(KEY_NAME, "").orEmpty())
        if (mode == SessionMode.Google) startEmpty() // in-memory data starts as the demo's
    }

    fun signedIn(name: String) {
        save(Session(SessionMode.Google, name))
        startEmpty()
    }

    /** "Try the demo account": no sign-in, the 46 sample payments. */
    fun startDemo() {
        save(Session(SessionMode.Demo))
        FakePaymentRepository.resetDemo()
        FakeBudgetStore.resetDemo()
        DemoScenarioStore.set(DemoScenario.OnTrack)
    }

    fun signOut() = save(Session(SessionMode.None))

    /** Settings › Delete all my data. The user stays signed in, with nothing kept. */
    fun deleteAllData() = startEmpty()

    private fun startEmpty() {
        FakePaymentRepository.clearAll()
        FakeBudgetStore.clear()
        DemoScenarioStore.set(DemoScenario.FirstRun)
    }

    private fun save(s: Session) {
        prefs.edit { putString(KEY_MODE, s.mode.name); putString(KEY_NAME, s.name) }
        _session.value = s
    }

    private const val KEY_MODE = "mode"
    private const val KEY_NAME = "name"
}
