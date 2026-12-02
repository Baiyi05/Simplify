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

data class Session(val mode: SessionMode, val name: String = "", val userId: String? = null, val captureSince: Long = 0)

/** Where the session is kept: the app database in the app, memory in some tests. */
interface SessionStorage {
    fun read(): Session
    fun write(s: Session)
}

/** One row in the app database. Read and written straight away (a tiny table). */
class RoomSessionStorage(private val db: AppDatabase) : SessionStorage {
    override fun read(): Session = runBlocking(Dispatchers.IO) {
        db.session().get()?.let { e ->
            Session(runCatching { SessionMode.valueOf(e.mode) }.getOrDefault(SessionMode.None), e.name, e.userId, e.captureSince)
        } ?: Session(SessionMode.None)
    }

    override fun write(s: Session) = runBlocking(Dispatchers.IO) { db.session().put(SessionEntity(0, s.mode.name, s.name, s.userId, s.captureSince)) }

    fun close() = db.close()

    companion object {
        fun open(context: Context, name: String = "simplify-app.db") =
            RoomSessionStorage(Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build())
    }
}

/**
 * Who is signed in, kept across restarts, and which account's database is open:
 * the demo account (46 sample payments, no sign-in) or a signed-in account (starts empty).
 * The account is opened before [session] changes, so new screens read the right data.
 */
object SessionStore {
    @Volatile var generation: Long = 0
        private set

    fun requireGeneration(expected: Long) {
        if (generation != expected) throw kotlinx.coroutines.CancellationException("Account changed")
    }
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
        generation++
        AccountSessionEffects.clear()
        storage = s
        val session = s.read()
        Accounts.open(session)
        FakeLogStatus.useDemo(session.mode == SessionMode.Demo)
        _session.value = session
    }

    /** Google sign-in finished. The account keeps its own data between sign-ins. */
    fun signedIn(name: String, userId: String? = null) {
        val previous = _session.value
        val since = when {
            userId == null -> 0L
            previous.mode == SessionMode.Google && previous.userId == userId -> previous.captureSince
            else -> System.currentTimeMillis()
        }
        save(Session(SessionMode.Google, name, userId, since))
    }

    /** "Try the demo account": no sign-in; the 46 sample payments on first use. */
    fun startDemo() = save(Session(SessionMode.Demo), seedDemo = true)

    fun signOut() = save(Session(SessionMode.None))

    /** Settings › Delete all my data: the current account only. The user stays signed in. */
    fun deleteAllData() = Accounts.current.clearAll()

    private fun save(s: Session, seedDemo: Boolean = false) {
        storage?.write(s)
        val previous = _session.value
        fun identity(session: Session) = session.mode to
            (if (session.mode == SessionMode.Google) session.userId ?: session.name.trim().lowercase() else "")
        if (identity(previous) != identity(s)) {
            generation++
            AccountSessionEffects.clear()
        }
        Accounts.open(s, seedDemo)
        FakeLogStatus.useDemo(s.mode == SessionMode.Demo)
        _session.value = s
    }
}
