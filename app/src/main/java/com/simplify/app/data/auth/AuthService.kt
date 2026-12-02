package com.simplify.app.data.auth

import kotlinx.coroutines.delay

data class User(val name: String)

/**
 * Sign-in. A teammate builds the real Google sign-in behind this interface;
 * until then [FakeAuthService] stands in.
 */
interface AuthService {
    /** Shows Google sign-in and returns the signed-in user, or throws if cancelled/failed. */
    suspend fun signInWithGoogle(): User
    suspend fun signOut()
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
    val auth: AuthService by lazy { FakeAuthService() }
}
