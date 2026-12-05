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
import com.simplify.app.data.auth.AuthProvider
import com.simplify.app.data.fake.FakeLogStatus
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.components.ButtonKind
import com.simplify.app.ui.components.ConfirmDialog
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.HardShadowButton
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
import kotlinx.coroutines.CancellationException
import java.io.IOException

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    /** "Saved 46 payments as CSV." Cleared when leaving. */
    private val _exported = MutableStateFlow<Int?>(null)
    val exported: StateFlow<Int?> = _exported.asStateFlow()
    private val _exportFailed = MutableStateFlow(false)
    val exportFailed: StateFlow<Boolean> = _exportFailed.asStateFlow()
    private val _deleteFailed = MutableStateFlow(false)
    val deleteFailed: StateFlow<Boolean> = _deleteFailed.asStateFlow()
    private var deleting = false
    private var signingOut = false
    private val _autoLogFailed = MutableStateFlow(false)
    val autoLogFailed = _autoLogFailed.asStateFlow()

    private val repo = Accounts.current
    val payments = repo.payments

    fun setAutoLog(on: Boolean) {
        if (SessionStore.session.value.mode == SessionMode.Demo) { FakeLogStatus.setAutoLog(on); return }
        viewModelScope.launch {
            try {
                _autoLogFailed.value = false
                com.simplify.app.data.autolog.AutoLogRuntime.setEnabled(getApplication(), on)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { _autoLogFailed.value = true }
        }
    }

    fun export(uri: Uri) {
        val payments = repo.payments.value
        viewModelScope.launch {
            _exportFailed.value = false
            _exported.value = null
            try {
                withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: throw IOException("No export destination")
                    stream.use { it.write(PaymentsCsv.build(payments, repo::categoryTitle).toByteArray(Charsets.UTF_8)) }
                }
                _exported.value = payments.size
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _exportFailed.value = true
            }
        }
    }

    fun clearExported() { _exported.value = null }

    fun signOut() {
        if (signingOut) return
        signingOut = true
        viewModelScope.launch {
            try { AuthProvider.auth.signOut() }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) { /* Always leave the local account, including when offline. */ }
            finally { SessionStore.signOut() }
        }
    }

    fun deleteAll(onDeleted: () -> Unit) {
        if (deleting) return
        deleting = true
        _deleteFailed.value = false
        viewModelScope.launch {
            try {
                repo.clearAllConfirmed()
                onDeleted()
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _deleteFailed.value = true }
            finally { deleting = false }
        }
    }
}

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onCheckSetup: () -> Unit,
    onDeleted: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val session by SessionStore.session.collectAsStateWithLifecycle()
    val demoAutoLogOn by FakeLogStatus.autoLogOn.collectAsStateWithLifecycle()
    val autoStatus by com.simplify.app.data.autolog.AutoLogRuntime.status.collectAsStateWithLifecycle()
    val autoLogOn = if (session.mode == SessionMode.Demo) demoAutoLogOn else autoStatus.enabled
    val autoLogFailed by viewModel.autoLogFailed.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val exported by viewModel.exported.collectAsStateWithLifecycle()
    val exportFailed by viewModel.exportFailed.collectAsStateWithLifecycle()
    val deleteFailed by viewModel.deleteFailed.collectAsStateWithLifecycle()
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
                OneLineText(stringResource(if (google && session.userId != null) R.string.settings_signed_in_google
                    else if (google) R.string.settings_local_profile else R.string.settings_no_sign_in), t.meta, c.textSecondary)
            }
            SecondaryButton(stringResource(R.string.settings_sign_out), viewModel::signOut)
        }

        // Auto-log
        SectionHeader(stringResource(R.string.settings_autolog), Modifier.padding(top = 18.dp))
        ToggleRow(stringResource(R.string.settings_read_tng), autoLogOn, { enabled ->
            if (enabled && session.mode != SessionMode.Demo && (!autoStatus.access || session.userId == null)) onCheckSetup()
            else viewModel.setAutoLog(enabled)
        }, divider = true)
        if (autoLogFailed) com.simplify.app.ui.components.WarningCallout(AnnotatedString("Couldn't save the auto-log setting. Try again."))
        if (autoLogOn && (session.mode == SessionMode.Demo || autoStatus.listening)) {
            StatusRow(
                R.drawable.ic_bell, if (session.mode == SessionMode.Demo) "Demo auto-log preview" else stringResource(R.string.settings_working), if (session.mode == SessionMode.Demo) "DEMO" else stringResource(R.string.settings_ok),
                if (session.mode == SessionMode.Demo) "Sample status only. No notifications are captured in Demo."
                    else "${autoStatus.captured} payments saved · ${autoStatus.message}", divider = true,
            )
        } else {
            StatusRow(
                R.drawable.ic_bell, if (autoLogOn) "Waiting for Android" else stringResource(R.string.settings_paused), if (autoLogOn) "WAITING" else stringResource(R.string.settings_off),
                if (autoLogOn) "Open setup to reconnect the listener." else stringResource(R.string.settings_not_reading), tagStyle = TagStyle.Muted, divider = true,
            )
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = SimplifyTheme.sizes.listRowMin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OneLineText(stringResource(R.string.settings_widget), t.body, c.text, Modifier.weight(1f))
            if (if (session.mode == SessionMode.Demo) FakeLogStatus.WIDGET_ADDED else autoStatus.widgetAdded) Tag(stringResource(R.string.settings_added), style = TagStyle.Positive)
        }
        Text(stringResource(R.string.settings_remind), style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        SecondaryButton(stringResource(R.string.settings_check_setup), onCheckSetup)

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
        if (exportFailed) {
            com.simplify.app.ui.components.WarningCallout(AnnotatedString(stringResource(R.string.settings_export_failed)))
        }
        if (deleteFailed) com.simplify.app.ui.components.WarningCallout(AnnotatedString(stringResource(R.string.delete_data_failed)))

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
                viewModel.deleteAll(onDeleted)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
