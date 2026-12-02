package com.simplify.app.ui.screens.settings

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.auth.AuthProvider
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoScenarioStore
import com.simplify.app.data.fake.FakeBudgetStore
import com.simplify.app.data.fake.FakeLogStatus
import com.simplify.app.data.fake.FakePaymentRepository
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.components.ButtonKind
import com.simplify.app.ui.components.ConfirmDialog
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.HardShadowButton
import com.simplify.app.ui.components.LeaderRow
import com.simplify.app.ui.components.OneLineText
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.SimplifyToast
import com.simplify.app.ui.components.StatusRow
import com.simplify.app.ui.components.Tag
import com.simplify.app.ui.components.TagStyle
import com.simplify.app.ui.components.ToggleRow
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.PaymentsCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val _aiOffline = MutableStateFlow(AiApiProvider.fake.alwaysFail)
    val aiOffline: StateFlow<Boolean> = _aiOffline.asStateFlow()

    /** "Saved 46 payments as CSV." Cleared when leaving. */
    private val _exported = MutableStateFlow<Int?>(null)
    val exported: StateFlow<Int?> = _exported.asStateFlow()

    /** "First run" shows a new account (no budget); the other states use the demo's budget. */
    fun showScenario(scenario: DemoScenario) {
        if (scenario == DemoScenario.FirstRun) FakeBudgetStore.clear()
        else if (!FakeBudgetStore.budget.value.isSet) FakeBudgetStore.resetDemo()
        DemoScenarioStore.set(scenario)
    }
    fun setAutoLog(on: Boolean) = FakeLogStatus.setAutoLog(on)

    /** Demo: make every Simplify AI call fail, to show the error screens. */
    fun setAiOffline(offline: Boolean) {
        AiApiProvider.fake.alwaysFail = offline
        _aiOffline.value = offline
    }

    fun export(uri: Uri) {
        val payments = FakePaymentRepository.payments.value
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(PaymentsCsv.build(payments).toByteArray()) }
            }
            _exported.value = payments.size
        }
    }

    fun clearExported() { _exported.value = null }

    fun signOut() {
        viewModelScope.launch { AuthProvider.auth.signOut() }
        SessionStore.signOut()
    }

    fun deleteAll() = SessionStore.deleteAllData()
}

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onScenarioShown: () -> Unit,
    onCheckSetup: () -> Unit,
    onDeleted: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val session by SessionStore.session.collectAsStateWithLifecycle()
    val autoLogOn by FakeLogStatus.autoLogOn.collectAsStateWithLifecycle()
    val payments by FakePaymentRepository.payments.collectAsStateWithLifecycle()
    val aiOffline by viewModel.aiOffline.collectAsStateWithLifecycle()
    val exported by viewModel.exported.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val a11y = LocalAccessibilityManager.current
    LaunchedEffect(exported) {
        if (exported == null) return@LaunchedEffect
        delay(a11y?.calculateRecommendedTimeoutMillis(4_000, containsText = true) ?: 4_000)
        viewModel.clearExported()
    }
    DisposableEffect(viewModel) { onDispose { viewModel.clearExported() } }

    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.settings_title), onBack = onBack) },
        bottomBar = bottomBar,
        toast = {
            exported?.let { n ->
                SimplifyToast(AnnotatedString(stringResource(R.string.settings_exported, n)), onDismiss = viewModel::clearExported, actionLabel = null)
            }
        },
    ) {
        // Account
        SectionHeader(stringResource(R.string.settings_account), Modifier.padding(top = 18.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = SimplifyTheme.sizes.listRowMin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                val google = session.mode == SessionMode.Google
                OneLineText(if (google) session.name else stringResource(R.string.settings_demo_account), t.bodyStrong, c.text)
                OneLineText(stringResource(if (google) R.string.settings_signed_in_google else R.string.settings_no_sign_in), t.meta, c.textSecondary)
            }
            SecondaryButton(stringResource(R.string.settings_sign_out), viewModel::signOut)
        }

        // Auto-log
        SectionHeader(stringResource(R.string.settings_autolog), Modifier.padding(top = 18.dp))
        ToggleRow(stringResource(R.string.settings_read_tng), autoLogOn, viewModel::setAutoLog, divider = true)
        if (autoLogOn) {
            StatusRow(
                R.drawable.ic_bell, stringResource(R.string.settings_working), stringResource(R.string.settings_ok),
                stringResource(R.string.settings_last_caught, FakeLogStatus.LAST_CAUGHT_MINUTES_AGO), divider = true,
            )
        } else {
            StatusRow(
                R.drawable.ic_bell, stringResource(R.string.settings_paused), stringResource(R.string.settings_off),
                stringResource(R.string.settings_not_reading), tagStyle = TagStyle.Muted, divider = true,
            )
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = SimplifyTheme.sizes.listRowMin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OneLineText(stringResource(R.string.settings_widget), t.body, c.text, Modifier.weight(1f))
            if (FakeLogStatus.WIDGET_ADDED) Tag(stringResource(R.string.settings_added), style = TagStyle.Positive)
        }
        Text(stringResource(R.string.settings_remind), style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        SecondaryButton(stringResource(R.string.settings_check_setup), onCheckSetup)

        // What Simplify keeps (same list as the privacy promise in CLAUDE.md)
        SectionHeader(stringResource(R.string.settings_keeps), Modifier.padding(top = 22.dp))
        val kept = stringResource(R.string.keep_kept)
        val never = stringResource(R.string.keep_never)
        listOf(R.string.keep_date, R.string.keep_amount, R.string.keep_merchant, R.string.keep_category).forEach {
            LeaderRow(stringResource(it), kept)
        }
        listOf(R.string.keep_wallet, R.string.keep_phone, R.string.keep_bank, R.string.keep_pdf, R.string.keep_notification, R.string.keep_other_apps).forEach {
            LeaderRow(stringResource(it), never)
        }

        // Your data
        SectionHeader(stringResource(R.string.settings_your_data), Modifier.padding(top = 22.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = SimplifyTheme.sizes.listRowMin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OneLineText(stringResource(R.string.settings_export_csv), t.body, c.text, Modifier.weight(1f))
            SecondaryButton(stringResource(R.string.settings_export), { exportLauncher.launch("simplify-payments.csv") }, enabled = payments.isNotEmpty())
        }
        HardShadowButton(
            stringResource(R.string.settings_delete_all), { confirmDelete = true },
            Modifier.fillMaxWidth().padding(top = 10.dp), kind = ButtonKind.Destructive, icon = R.drawable.ic_delete,
        )

        // Demo data (for the judges)
        SectionHeader(stringResource(R.string.settings_demo_data), Modifier.padding(top = 22.dp))
        Text(
            stringResource(R.string.settings_demo_hint),
            style = t.bodySmall, color = c.textSecondary,
            modifier = Modifier.padding(bottom = SimplifyTheme.spacing.md),
        )
        val options = listOf(
            DemoScenario.OnTrack to R.string.demo_on_track,
            DemoScenario.NearLimit to R.string.demo_near_limit,
            DemoScenario.Over to R.string.demo_over,
            DemoScenario.FirstRun to R.string.demo_first_run,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (scenario, label) ->
                        SecondaryButton(
                            stringResource(label),
                            {
                                viewModel.showScenario(scenario)
                                onScenarioShown()
                            },
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        ToggleRow(
            stringResource(R.string.demo_ai_offline), aiOffline, viewModel::setAiOffline,
            Modifier.padding(top = 12.dp),
            supporting = stringResource(R.string.demo_ai_offline_hint),
        )
        DashedDivider(Modifier.padding(top = 12.dp))
        Text(
            stringResource(R.string.settings_version),
            style = t.meta, color = c.textSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.settings_delete_title),
            body = pluralStringResource(R.plurals.settings_delete_body, payments.size, payments.size),
            confirmLabel = stringResource(R.string.settings_delete_everything),
            dismissLabel = stringResource(R.string.settings_keep_data),
            onConfirm = {
                confirmDelete = false
                viewModel.deleteAll()
                onDeleted()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
