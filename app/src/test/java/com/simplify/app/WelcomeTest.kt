package com.simplify.app

import com.simplify.app.data.auth.AuthService
import com.simplify.app.data.auth.FakeAuthService
import com.simplify.app.data.auth.User
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.Session
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStorage
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.screens.welcome.WelcomeUiState
import com.simplify.app.ui.screens.welcome.WelcomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Welcome must come back fresh after Sign out, and never stay in "Signing in…". */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WelcomeTest {
    private val dispatcher = StandardTestDispatcher()

    private class MemoryStorage : SessionStorage {
        var saved = Session(SessionMode.None)
        override fun read() = saved
        override fun write(s: Session) { saved = s }
    }

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        // Each account opens a fresh in-memory database.
        val context = ApplicationProvider.getApplicationContext<Context>()
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(context, AccountDatabase::class.java).build() }
        SessionStore.start(MemoryStorage())
    }

    @After fun tearDown() {
        SessionStore.signOut() // closes the account (Main still set)
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private fun TestScope.welcome(auth: AuthService = FakeAuthService(1_200), timeout: Long = 30_000) =
        WelcomeViewModel(auth, timeout).also { runCurrent() }

    @Test fun signIn_signOut_signInAgain() = runTest(dispatcher) {
        val vm = welcome()
        vm.continueWithGoogle()
        assertTrue(vm.state.value.signingIn)
        advanceUntilIdle()
        assertEquals(Session(SessionMode.Google, "Aiman"), SessionStore.session.value)
        assertTrue(Accounts.current.payments.value.isEmpty())   // new account: first run

        SessionStore.signOut()
        runCurrent()
        assertEquals(WelcomeUiState(), vm.state.value)                 // fresh: both buttons work

        vm.continueWithGoogle()                                       // Google works again
        assertTrue(vm.state.value.signingIn)
        advanceUntilIdle()
        assertEquals(SessionMode.Google, SessionStore.session.value.mode)

        SessionStore.signOut()
        runCurrent()
        vm.tryDemo()                                                  // and so does the demo
        runCurrent()
        assertEquals(SessionMode.Demo, SessionStore.session.value.mode)
        assertEquals(46, Accounts.current.payments.value.count { it.time.monthValue == 11 })
        assertEquals(WelcomeUiState(), vm.state.value)
    }

    @Test fun failedSignIn_endsSigningIn() = runTest(dispatcher) {
        val vm = welcome(object : AuthService {
            override suspend fun signInWithGoogle(): User = error("cancelled")
            override suspend fun signOut() = Unit
        })
        vm.continueWithGoogle()
        advanceUntilIdle()
        assertEquals(WelcomeUiState(failed = true), vm.state.value)
        assertEquals(SessionMode.None, SessionStore.session.value.mode)
    }

    @Test fun googleCancellationIsNotShownAsLoginFailure() = runTest(dispatcher) {
        val vm = welcome(object : AuthService {
            override suspend fun signInWithGoogle(): User = throw com.simplify.app.data.auth.SignInCancelledException()
            override suspend fun signOut() = Unit
        })
        vm.continueWithGoogle()
        advanceUntilIdle()
        assertEquals(WelcomeUiState(), vm.state.value)
        assertEquals(SessionMode.None, SessionStore.session.value.mode)
    }

    @Test fun verifiedGoogleUserIdIsStoredWithProfile() = runTest(dispatcher) {
        val uid = "18d873d6-41f5-4be5-a50e-7bf4a6e79543"
        val vm = welcome(object : AuthService {
            override suspend fun signInWithGoogle() = User("Google name", uid)
            override suspend fun signOut() = Unit
        })
        vm.continueWithGoogle()
        advanceUntilIdle()
        assertEquals(uid, SessionStore.session.value.userId)
    }

    @Test fun unconfiguredGoogleCannotPretendToAuthenticate_andDemoStillOpens() = runTest(dispatcher) {
        val vm = welcome(com.simplify.app.data.auth.UnconfiguredAuthService())
        assertEquals(false, vm.signInAvailable)
        vm.continueWithGoogle()
        advanceUntilIdle()
        assertEquals(SessionMode.None, SessionStore.session.value.mode)
        assertEquals(false, vm.state.value.signingIn)
        vm.tryDemo()
        advanceUntilIdle()
        assertEquals(SessionMode.Demo, SessionStore.session.value.mode)
    }

    @Test fun signInThatNeverAnswers_timesOut() = runTest(dispatcher) {
        val vm = welcome(object : AuthService {
            override suspend fun signInWithGoogle(): User = awaitCancellation()
            override suspend fun signOut() = Unit
        }, timeout = 5_000)
        vm.continueWithGoogle()
        advanceTimeBy(4_000)
        assertTrue(vm.state.value.signingIn)
        advanceTimeBy(1_500)
        assertEquals(WelcomeUiState(failed = true), vm.state.value)
    }

    @Test fun demo_whileGoogleSignInRuns_wins() = runTest(dispatcher) {
        val vm = welcome()
        vm.continueWithGoogle()
        runCurrent()
        vm.tryDemo()
        advanceUntilIdle()
        assertEquals(SessionMode.Demo, SessionStore.session.value.mode)
        assertEquals(WelcomeUiState(), vm.state.value)
    }
}
