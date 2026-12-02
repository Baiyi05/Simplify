package com.simplify.app.data.session

import android.content.Context
import androidx.room.Room
import com.simplify.app.data.db.AppDatabase
import com.simplify.app.data.db.SessionEntity
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.fake.FakeLogStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/** How the user is in the app. None = show Welcome. */
enum class SessionMode { None, Google, Demo }

data class Session(val mode: SessionMode, val name: String = "")

/** Where the session is kept: the app database in the app, memory in some tests. */
interface SessionStorage {
    fun read(): Session
    fun write(s: Session)
}

/** One row in the app database. Read and written straight away (a tiny table). */
class RoomSessionStorage(private val db: AppDatabase) : SessionStorage {
    override fun read(): Session = runBlocking(Dispatchers.IO) {
        db.session().get()?.let { e ->
            Session(runCatching { SessionMode.valueOf(e.mode) }.getOrDefault(SessionMode.None), e.name)
        } ?: Session(SessionMode.None)
    }

    override fun write(s: Session) = runBlocking(Dispatchers.IO) { db.session().put(SessionEntity(0, s.mode.name, s.name)) }

    fun close() = db.close()

    companion object {
        fun open(context: Context, name: String = "simplify-app.db") =
            RoomSessionStorage(Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name).build())
    }
}

/**
 * Who is signed in, kept across restarts, and which account's database is open:
 * the demo account (46 sample payments, no sign-in) or a signed-in account (starts empty).
 * The account is opened before [session] changes, so new screens read the right data.
 */
object SessionStore {
    private var storage: SessionStorage? = null
    private val _session = MutableStateFlow(Session(SessionMode.None))
    val session: StateFlow<Session> = _session.asStateFlow()

    /** Call once at start-up. */
    fun init(context: Context) {
        if (storage != null) return
        Accounts.init(context)
        start(RoomSessionStorage.open(context))
    }

    /** Start from [s] (app start-up; tests use it to simulate a restart). */
    fun start(s: SessionStorage) {
        storage = s
        val session = s.read()
        Accounts.open(session)
        FakeLogStatus.useDemo(session.mode == SessionMode.Demo)
        _session.value = session
    }

    /** Google sign-in finished. The account keeps its own data between sign-ins. */
    fun signedIn(name: String) = save(Session(SessionMode.Google, name))

    /** "Try the demo account": no sign-in; the 46 sample payments on first use. */
    fun startDemo() = save(Session(SessionMode.Demo), seedDemo = true)

    fun signOut() = save(Session(SessionMode.None))

    /** Settings › Delete all my data: the current account only. The user stays signed in. */
    fun deleteAllData() = Accounts.current.clearAll()

    private fun save(s: Session, seedDemo: Boolean = false) {
        storage?.write(s)
        Accounts.open(s, seedDemo)
        FakeLogStatus.useDemo(s.mode == SessionMode.Demo)
        _session.value = s
    }
}
