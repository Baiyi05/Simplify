package com.simplify.app.data.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.simplify.app.BuildConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

class SupabaseAuthService(context: Context, private val activity: () -> Activity?) : AuthService {
    private val credentials = CredentialManager.create(context)
    private val operations = Mutex()
    private val client = createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY) {
        httpEngine = Android.create()
        install(Auth) {
            sessionManager = EncryptedSessionManager(context)
            codeVerifierCache = MemoryCodeVerifierCache() // Native ID-token flow has no browser PKCE verifier.
        }
    }

    /** Only session invalidation affects the UI; token refresh never reopens a different account. */
    val invalidated: Flow<Boolean> = client.auth.sessionStatus.map { it is SessionStatus.NotAuthenticated }

    override suspend fun restoreUser(): User? {
        client.auth.awaitInitialization()
        return client.auth.currentUserOrNull()?.toUser()
    }

    override suspend fun signInWithGoogle(): User = operations.withLock {
        client.auth.awaitInitialization()
        val host = activity()?.takeUnless { it.isFinishing || it.isDestroyed } ?: error("No active sign-in screen")
        val rawNonce = UUID.randomUUID().toString()
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setNonce(AuthConfig.nonceHash(rawNonce)).build()
        try {
            val result = credentials.getCredential(host, GetCredentialRequest.Builder().addCredentialOption(option).build())
            val credential = result.credential
            require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val user = exchangeGoogleToken(client, token, rawNonce)
            currentCoroutineContext().ensureActive()
            user
        } catch (_: GetCredentialCancellationException) {
            throw SignInCancelledException()
        } catch (error: Exception) {
            // A cancelled/timed-out request must not leave a restorable session behind.
            withContext(NonCancellable) { client.auth.clearSession() }
            throw error
        }
    }

    override suspend fun signOut(): Unit = operations.withLock {
        withContext(NonCancellable) {
            try {
                withTimeoutOrNull(5_000) { client.auth.signOut() }
            } catch (_: Exception) {
                // Offline logout still removes this device's credentials.
            } finally {
                client.auth.clearSession()
                try { credentials.clearCredentialState(ClearCredentialStateRequest()) }
                catch (_: Exception) { /* No Google session to clear on this device. */ }
            }
            Unit
        }
    }
}

internal suspend fun exchangeGoogleToken(client: io.github.jan.supabase.SupabaseClient, token: String, rawNonce: String): User {
    client.auth.signInWith(IDToken) {
        provider = Google
        idToken = token
        nonce = rawNonce
    }
    return client.auth.currentUserOrNull()?.toUser() ?: error("Supabase did not return a user")
}

private fun UserInfo.toUser(): User {
    val uid = AuthConfig.requireUserId(id)
    // Profile metadata is display-only. Authorization and database identity always use uid.
    val displayName = userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull
        ?: userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
        ?: email?.substringBefore('@') ?: "Google user"
    return User(displayName.trim().ifBlank { "Google user" }, uid)
}
