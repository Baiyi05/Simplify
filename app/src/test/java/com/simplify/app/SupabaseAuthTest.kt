package com.simplify.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.auth.AuthConfig
import com.simplify.app.data.auth.AuthRestoration
import com.simplify.app.data.auth.EncryptedSessionManager
import com.simplify.app.data.auth.User
import com.simplify.app.data.auth.exchangeGoogleToken
import com.simplify.app.data.db.AppDatabase
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.Session
import com.simplify.app.data.session.SessionMode
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.content.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlin.time.ExperimentalTime::class)
class SupabaseAuthTest {
    @get:Rule val temp = TemporaryFolder()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val uid = "18d873d6-41f5-4be5-a50e-7bf4a6e79543"
    private val otherUid = "2b5a2bab-897a-4398-967e-d9ccbd77522c"

    @Test fun namesNeverChooseAnotherRealUsersDatabase() {
        val original = Session(SessionMode.Google, "Same name", uid)
        assertNotEquals(Accounts.fileFor(original), Accounts.fileFor(original.copy(userId = otherUid)))
        assertEquals(Accounts.fileFor(original), Accounts.fileFor(original.copy(name = "Renamed")))
        assertNotEquals(Accounts.fileFor(original), Accounts.fileFor(original.copy(userId = null)))
        assertNotEquals(Accounts.fileFor(original), Accounts.fileFor(Session(SessionMode.Demo)))
    }

    @Test fun roomProfileAloneCannotRestoreAuthentication() {
        val saved = Session(SessionMode.Google, "Old name", uid)
        assertEquals(SessionMode.None, AuthRestoration.reconcile(saved, null).mode)
        assertEquals(SessionMode.None, AuthRestoration.reconcile(saved, User("Other", otherUid)).mode)
        assertEquals(saved.copy(name = "Updated"), AuthRestoration.reconcile(saved, User("Updated", uid)))
        val demo = Session(SessionMode.Demo)
        assertEquals(demo, AuthRestoration.reconcile(demo, User("Stale login", uid)))
    }

    @Test fun oldLocalProfilesKeepTheirDataWithoutBecomingVerifiedGoogleUsers() {
        val legacy = Session(SessionMode.Google, "Aiman")
        assertEquals(legacy, AuthRestoration.reconcile(legacy, User("Aiman", uid)))
        assertNull(AuthRestoration.reconcile(legacy, null).userId)
    }

    @Test fun upgradingOldSessionDatabasePreservesProfile() = runBlocking {
        val file = temp.root.resolve("v1.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE session (id INTEGER NOT NULL PRIMARY KEY, mode TEXT NOT NULL, name TEXT NOT NULL)")
            it.execSQL("INSERT INTO session VALUES (0, 'Google', 'Existing user')")
            it.version = 1
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, file.path)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build()
        try {
            assertEquals("Existing user", db.session().get()?.name)
            assertNull(db.session().get()?.userId)
        } finally { db.close() }
    }

    @Test fun tokensAreEncryptedTamperingFailsClosedAndLogoutDeletesThem() = runBlocking {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val manager = EncryptedSessionManager(context) { key }
        manager.deleteSession()
        val session = UserSession(accessToken = "private-access-token", refreshToken = "private-refresh-token", expiresIn = 3600, tokenType = "bearer")
        manager.saveSession(session)
        val file = File(context.noBackupFilesDir, "supabase-session-${AuthConfig.nonceHash(BuildConfig.SUPABASE_URL).take(16)}.enc")
        assertFalse(file.readText().contains("private-refresh-token"))
        assertEquals(session, manager.loadSession())
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        file.writeBytes(bytes)
        assertNull(manager.loadSession())
        manager.saveSession(session)
        manager.deleteSession()
        assertNull(manager.loadSession())
    }

    @Test fun googleTokenIsExchangedWithSupabaseUsingRawNonceAndVerifiedUserId() = runBlocking {
        var calls = 0
        val client = createSupabaseClient("https://auth-test.supabase.co", "sb_publishable_test") {
            httpEngine = MockEngine { request ->
                calls++
                assertEquals("/auth/v1/token", request.url.encodedPath)
                assertEquals("id_token", request.url.parameters["grant_type"])
                assertEquals("sb_publishable_test", request.headers["apikey"])
                val payload = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals("google", payload["provider"]?.jsonPrimitive?.content)
                assertEquals("google-token", payload["id_token"]?.jsonPrimitive?.content)
                assertEquals("raw-nonce", payload["nonce"]?.jsonPrimitive?.content)
                respond("""{"access_token":"test-access","refresh_token":"test-refresh","expires_in":3600,"token_type":"bearer","user":{"id":"$uid","aud":"authenticated","email":"test@example.com","user_metadata":{"full_name":"Verified Name"}}}""",
                    HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
            install(Auth) {
                sessionManager = MemorySessionManager()
                codeVerifierCache = MemoryCodeVerifierCache()
                autoLoadFromStorage = false
                alwaysAutoRefresh = false
                enableLifecycleCallbacks = false
            }
        }
        try {
            assertEquals(User("Verified Name", uid), exchangeGoogleToken(client, "google-token", "raw-nonce"))
            assertEquals(1, calls)
        } finally { client.close() }
    }
}
