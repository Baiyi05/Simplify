package com.simplify.app

import com.simplify.app.data.auth.AuthService
import com.simplify.app.data.auth.FakeAuthService
import com.simplify.app.data.auth.User
import com.simplify.app.data.fake.FakePaymentRepository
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

/** Welcome must come back fresh after Sign out, and never stay in "Signing in…". */
@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeTest {
    private val dispatcher = StandardTestDispatcher()

    private class MemoryStorage : SessionStorage {
        var saved = Session(SessionMode.None)
        override fun read() = saved
        override fun write(s: Session) { saved = s }
    }

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionStore.start(MemoryStorage())
    }

    @After fun tearDown() {
        SessionStore.startDemo() // leave the demo account for other tests (Main still set)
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
        assertTrue(FakePaymentRepository.payments.value.isEmpty())   // new account: first run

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
        assertEquals(46, FakePaymentRepository.payments.value.count { it.time.monthValue == 11 })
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
