package com.simplify.app.ui.screens.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.data.auth.AuthProvider
import com.simplify.app.data.auth.AuthService
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.components.BrandHero
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.DividerTone
import com.simplify.app.ui.components.FeatureTile
import com.simplify.app.ui.components.Illustration
import com.simplify.app.ui.components.IllustrationLabel
import com.simplify.app.ui.components.LeaderRow
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ReceiptCard
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.data.session.SessionMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WelcomeUiState(val signingIn: Boolean = false, val failed: Boolean = false)

/**
 * Welcome lives outside the tab graph, so this ViewModel outlives a sign-in. It must
 * never stay in "Signing in…": success, failure, timeout and leaving all end it, and
 * Welcome is fresh again whenever someone is signed in (so after Sign out too).
 */
class WelcomeViewModel(
    private val auth: AuthService = AuthProvider.auth,
    private val timeoutMs: Long = SIGN_IN_TIMEOUT_MS,
) : ViewModel() {
    private val _state = MutableStateFlow(WelcomeUiState())
    val state: StateFlow<WelcomeUiState> = _state.asStateFlow()
    val signInAvailable: Boolean get() = auth.available
    private var signIn: Job? = null

    init {
        viewModelScope.launch {
            SessionStore.session.collect { if (it.mode != SessionMode.None) reset() }
        }
    }

    /** Google sign-in; on success the app shows the new account's first-run Summary. */
    fun continueWithGoogle() {
        if (!auth.available) {
            _state.value = WelcomeUiState(failed = true)
            return
        }
        if (signIn?.isActive == true) return
        _state.value = WelcomeUiState(signingIn = true)
        signIn = viewModelScope.launch {
            val user = try {
                withTimeout(timeoutMs) { auth.signInWithGoogle() }
            } catch (e: com.simplify.app.data.auth.SignInCancelledException) {
                _state.value = WelcomeUiState()
                return@launch
            } catch (e: TimeoutCancellationException) {
                null
            } catch (e: CancellationException) {
                _state.value = WelcomeUiState()
                throw e
            } catch (e: Exception) {
                null
            }
            if (user == null) _state.value = WelcomeUiState(failed = true)
            else SessionStore.signedIn(user.name, user.id) // resets this screen via init's collector
        }
    }

    /** No sign-in: the 46 sample payments. Also cancels a Google sign-in still running. */
    fun tryDemo() {
        signIn?.cancel()
        SessionStore.startDemo()
    }

    private fun reset() {
        signIn?.cancel()
        signIn = null
        _state.value = WelcomeUiState()
    }

    companion object {
        const val SIGN_IN_TIMEOUT_MS = 120_000L
    }
}

/** First launch only (and after Sign out). */
@Composable
fun WelcomeRoute(viewModel: WelcomeViewModel = viewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type

    ScreenScaffold(statusBarOnGreen = true, topBar = { BrandHero() }) {
        Illustration(
            R.drawable.illus_shophouse,
            Modifier.padding(top = 16.dp).width(230.dp).align(Alignment.CenterHorizontally),
            labels = listOf(
                IllustrationLabel("KOPITIAM", 67f, 82f, 8.5f),
                IllustrationLabel("KEDAI", 155f, 82f, 8.5f, onDark = true),
                IllustrationLabel("RM", 22f, 18.24f, 9f),
            ),
        )
        ReceiptCard(Modifier.padding(top = 10.dp)) {
            Text(stringResource(R.string.welcome_what_you_get), style = t.meta, color = c.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            DashedDivider(Modifier.padding(top = 8.dp, bottom = 2.dp), tone = DividerTone.Ink)
            LeaderRow(stringResource(R.string.welcome_logs), stringResource(R.string.welcome_logs_value), leading = { FeatureTile(R.drawable.ic_bell) })
            LeaderRow(stringResource(R.string.welcome_history), stringResource(R.string.welcome_history_value), leading = { FeatureTile(R.drawable.ic_doc) })
            LeaderRow(stringResource(R.string.welcome_ask), stringResource(R.string.welcome_ask_value), leading = { FeatureTile(R.drawable.ic_chat) })
            DashedDivider(Modifier.padding(top = 6.dp, bottom = 10.dp), tone = DividerTone.Ink)
            Text(stringResource(R.string.welcome_tagline), style = t.sectionTitle, color = c.heading, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Text(stringResource(R.string.welcome_privacy), style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 14.dp))
        if (s.failed) WarningCallout(AnnotatedString(stringResource(R.string.welcome_sign_in_failed)), Modifier.padding(top = 12.dp))
        if (!viewModel.signInAvailable) WarningCallout(AnnotatedString(stringResource(R.string.welcome_google_unavailable)), Modifier.padding(top = 12.dp))
        Column(Modifier.padding(top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                stringResource(if (s.signingIn) R.string.welcome_signing_in else R.string.welcome_google),
                viewModel::continueWithGoogle, Modifier.fillMaxWidth(), height = 50.dp, // taps ignored while signing in
                enabled = viewModel.signInAvailable && !s.signingIn,
            )
            SecondaryButton(stringResource(R.string.welcome_demo), viewModel::tryDemo, Modifier.fillMaxWidth(), height = 46.dp)
        }
    }
}
