package com.simplify.app.data.repo

import android.content.Context
import androidx.room.Room
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.session.Session
import com.simplify.app.data.session.SessionMode
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The open account. The demo account and every signed-in account have their own
 * database file, so switching never mixes their data.
 */
object Accounts {
    private var factory: ((String) -> AccountDatabase)? = null
    private var open: Pair<String, AccountRepository>? = null

    /** The signed-in (or demo) account. Screens take it when they are created. */
    val current: AccountRepository
        get() = open?.second ?: error("No account is open")

    fun init(context: Context) {
        if (factory != null) return
        val app = context.applicationContext
        factory = { name -> Room.databaseBuilder(app, AccountDatabase::class.java, name)
            .addMigrations(AccountDatabase.MIGRATION_1_2, AccountDatabase.MIGRATION_2_3, AccountDatabase.MIGRATION_3_4, AccountDatabase.MIGRATION_4_5, AccountDatabase.MIGRATION_5_6).build() }
    }

    /** Tests: in-memory or temporary databases. */
    fun initForTests(f: (String) -> AccountDatabase) {
        closeCurrent()
        factory = f
    }

    /**
     * Opens [session]'s account (closing the previous one). [seedDemo]: "Try the demo account"
     * fills an empty demo database with the 46 payments and the earlier months.
     */
    fun open(session: Session, seedDemo: Boolean = false) {
        val name = fileFor(session)
        if (name == null) {
            closeCurrent()
            return
        }
        if (open?.first != name) {
            closeCurrent()
            val f = factory ?: error("Accounts.init was not called")
            val clock: () -> LocalDateTime =
                if (session.mode == SessionMode.Demo) { { DemoSeed.TODAY.atTime(LocalTime.now().withSecond(0).withNano(0)) } }
                else { { LocalDateTime.now().withNano(0) } }
            val db = f(name)
            if (seedDemo) runBlocking(Dispatchers.IO) { AccountRepository.seedIfEmpty(db) }
            open = name to AccountRepository(db, clock, CoroutineScope(SupervisorJob() + Dispatchers.IO + logErrors))
        } else if (seedDemo) {
            runBlocking(Dispatchers.IO) { open!!.second.seedIfEmptyNow() }
        }
    }

    /** A failed background read is logged, never a crash. */
    private val logErrors = CoroutineExceptionHandler { _, e -> android.util.Log.e("Simplify", "Account data error", e) }

    fun closeCurrent() {
        open?.second?.close()
        open = null
    }

    fun isCurrent(repository: AccountRepository): Boolean = open?.second === repository

    /** Database file per account. Signed-in accounts are keyed by a hash, not the name itself. */
    internal fun fileFor(s: Session): String? = when (s.mode) {
        SessionMode.None -> null
        SessionMode.Demo -> "simplify-demo.db"
        SessionMode.Google -> "simplify-user-" + MessageDigest.getInstance("SHA-256")
            .digest((s.userId?.let { "supabase:$it" } ?: s.name.trim().lowercase()).toByteArray())
            .take(8).joinToString("") { "%02x".format(it) } + ".db"
    }
}
