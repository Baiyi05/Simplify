package com.simplify.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.graphics.Color as AndroidColor
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.navigation.SimplifyApp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.simplify.app.data.auth.AuthProvider
import com.simplify.app.data.auth.AuthRestoration
import com.simplify.app.data.auth.SupabaseAuthService
import com.simplify.app.data.session.SessionMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    private var authReady by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.simplify.app.platform.BackgroundBootstrap.ensure(this)
        if (savedInstanceState == null) com.simplify.app.platform.AppEntryRequests.accept(intent)
        AuthProvider.attach(this)
        lifecycleScope.launch {
            val auth = AuthProvider.auth
            val saved = SessionStore.session.value
            val user = try { withTimeoutOrNull(15_000) { auth.restoreUser() } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
            val restored = AuthRestoration.reconcile(saved, user)
            if (restored.mode == SessionMode.None && saved.userId != null) SessionStore.signOut()
            else if (restored.userId != null) SessionStore.signedIn(restored.name, restored.userId)
            authReady = true
            if (auth is SupabaseAuthService) {
                auth.invalidated.collect { invalid ->
                    if (invalid && SessionStore.session.value.userId != null) SessionStore.signOut()
                }
            }
        }
        // Light-only app. Each screen sets its status-bar icons (ScreenScaffold):
        // light over the green header, dark over cream. Start with light (Summary).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            SimplifyTheme {
                if (authReady) SimplifyApp()
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }

    override fun onDestroy() {
        AuthProvider.detach(this)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        com.simplify.app.data.autolog.AutoLogRuntime.refresh(this)
        com.simplify.app.platform.BudgetReminderRuntime.checkNow(this)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.simplify.app.platform.AppEntryRequests.accept(intent)
    }
}
