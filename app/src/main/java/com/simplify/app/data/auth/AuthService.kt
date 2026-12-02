package com.simplify.app.data.auth

import kotlinx.coroutines.delay
import com.simplify.app.BuildConfig

data class User(val name: String, val id: String? = null)

/**
 * Google identity verified by Supabase. FakeAuthService is only for explicit demos/tests.
 */
interface AuthService {
    val available: Boolean get() = true
    /** Shows Google sign-in and returns the signed-in user, or throws if cancelled/failed. */
    suspend fun signInWithGoogle(): User
    suspend fun signOut()
    suspend fun restoreUser(): User? = null
}

class SignInCancelledException : Exception("Sign-in cancelled")

/** Never pretend to authenticate a production user while OAuth is not configured. */
class UnconfiguredAuthService : AuthService {
    override val available = false
    override suspend fun signInWithGoogle(): User = error("Google sign-in is not configured")
    override suspend fun signOut() = Unit
}

/** Signs in as "Aiman" (the design's account) after a short pause. */
class FakeAuthService(private val delayMs: Long = 1_200) : AuthService {
    override suspend fun signInWithGoogle(): User {
        delay(delayMs)
        return User("Aiman")
    }

    override suspend fun signOut() = Unit
}

/** The one place that picks the implementation. */
object AuthProvider {
    private var currentActivity = java.lang.ref.WeakReference<android.app.Activity>(null)
    var auth: AuthService = if (BuildConfig.USE_FAKE_AUTH) FakeAuthService() else UnconfiguredAuthService()
        private set

    fun attach(activity: android.app.Activity) {
        currentActivity = java.lang.ref.WeakReference(activity)
        if (auth is UnconfiguredAuthService && AuthConfig.configured) {
            auth = SupabaseAuthService(activity.applicationContext) { currentActivity.get() }
        }
    }

    fun detach(activity: android.app.Activity) {
        if (currentActivity.get() === activity) currentActivity.clear()
    }
}
