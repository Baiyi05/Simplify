package com.simplify.app.ui.screens.autolog

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplify.app.data.autolog.*
import com.simplify.app.data.session.SessionStore
import com.simplify.app.platform.CaptureNotifications
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.widget.SimplifyWidgets
import kotlinx.coroutines.launch

/** One line, shrinking from bodySmall down to 12sp; if it still doesn't fit, wraps to two lines at 12sp. */
@Composable
private fun RestrictedSettingsHint(text: String, modifier: Modifier = Modifier) {
    val style = SimplifyTheme.type.bodySmall.copy(color = SimplifyTheme.colors.textSecondary)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val size = remember(text, style, width) {
            val min = 12f
            var sp = maxOf(style.fontSize.value, min)
            while (sp > min && measurer.measure(text, style.copy(fontSize = sp.sp), maxLines = 1,
                    constraints = Constraints(maxWidth = width)).hasVisualOverflow) sp = maxOf(sp - 0.5f, min)
            sp.sp
        }
        Text(text, style = style.copy(fontSize = size), maxLines = 2)
    }
}

@Composable
fun RealAutoLogSetupRoute(onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val status by AutoLogRuntime.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val session by SessionStore.session.collectAsStateWithLifecycle()
    var failed by remember { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    var pendingTest by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AutoLogRuntime.refresh(context)
        if (pendingTest && granted) CaptureNotifications.test(context)
        if (!granted) Toast.makeText(context, "Notifications are blocked. Enable them in Android app settings.", Toast.LENGTH_LONG).show()
        pendingTest = false
    }
    fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    LaunchedEffect(Unit) { AutoLogRuntime.init(context); AutoLogRuntime.refresh(context) }
    fun open(intent: Intent) {
        try { context.startActivity(intent) }
        catch (_: Exception) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
    fun enable(value: Boolean) {
        scope.launch {
            try { failed = false; AutoLogRuntime.setEnabled(context, value) }
            catch (_: Exception) { failed = true }
        }
    }
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    ScreenScaffold(topBar = { ScreenHeader("TNG auto-log", subtitle = "AUTOMATIC EXPENSES", onBack = onBack) },
        bottomBar = { BottomActionBar { PrimaryButton("Done", onDone, Modifier.weight(1f)) } }) {
        Text("Pay with TNG. Saved here.", style = t.sectionTitle, color = c.heading, modifier = Modifier.padding(top = 18.dp))
        Text("Auto-save successful TNG payments & DuitNow transfers.",
            style = t.body, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
        if (session.userId == null) {
            WarningCallout(AnnotatedString("Sign in with Google to enable auto-save."))
        }
        SectionHeader(if (status.access) "1. Notification access · Allowed" else "1. Allow notification access")
        if (!status.access) {
            SecondaryButton("Allow access", { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, Modifier.fillMaxWidth().padding(top = 8.dp))
            // Sideloaded apps (Android 13+) get "restricted settings": the access switch is greyed out until allowed.
            RestrictedSettingsHint("Switch greyed out? App info → ⋮ → Allow restricted settings", Modifier.padding(top = 8.dp))
            SecondaryButton("Open app info", {
                open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
            }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (session.userId != null) ToggleRow("2. Auto-save expenses", status.enabled, { if (status.access) enable(it) else open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            supporting = if (status.enabled) "On for this account" else "Off", divider = true)
        Text(when {
            !status.access -> "Allow access to get started"
            !status.enabled -> "Turn on auto-save to start"
            status.listening -> "● Ready for your next payment"
            else -> "○ Not connected"
        }, style = t.bodyStrong, color = c.heading, modifier = Modifier.padding(vertical = 12.dp))
        if (status.access && status.enabled && !status.connected) {
            SecondaryButton("Reconnect", { AutoLogRuntime.reconnect(context) }, Modifier.fillMaxWidth())
        }
        Text("Saved on this phone. Notification text stays private.", style = t.bodySmall, color = c.textSecondary)
        SecondaryButton(if (showMore) "− Fewer options" else "+ More options", { showMore = !showMore },
            Modifier.fillMaxWidth().padding(top = 16.dp).semantics { stateDescription = if (showMore) "Expanded" else "Collapsed" })
        if (showMore) {
            SectionHeader("Payment reminders", Modifier.padding(top = 18.dp))
            Text(if (status.canNotify) "On · View, edit or undo saved payments" else "Optional · Auto-save works without reminders", style = t.bodySmall, color = c.textSecondary)
            SecondaryButton(if (status.canNotify) "Manage reminders" else "Allow reminders", {
                allowNotifications()
            }, Modifier.fillMaxWidth().padding(top = 8.dp))
            SecondaryButton("Test reminder", {
                if (CaptureNotifications.allowed(context)) CaptureNotifications.test(context)
                else { pendingTest = true; allowNotifications() }
            }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Reminder only. No expense added.", style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
            SectionHeader("Missing a payment?", Modifier.padding(top = 18.dp))
            Text(status.message, style = t.bodySmall, color = c.textSecondary)
            SecondaryButton("TNG notifications", { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, TngNotificationParser.PACKAGE)) }, Modifier.fillMaxWidth().padding(top = 12.dp))
            SecondaryButton("Background & battery", { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Keep TNG notifications and Simplify background activity on. Test capture with a real TNG payment.", style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
            SectionHeader("Home screen shortcuts", Modifier.padding(top = 18.dp))
            SimplifyWidgets.catalog.forEachIndexed { index, widget ->
                SecondaryButton("Add ${widget.label}", {
                    if (!SimplifyWidgets.pin(context, index)) Toast.makeText(context, "Long-press your home screen → Widgets → Simplify", Toast.LENGTH_LONG).show()
                }, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            Text("Only transaction details are saved. Notification text is never stored or sent to AI.", style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 12.dp))
        }
        if (failed) WarningCallout(AnnotatedString("Couldn't save the setting. Try again."), Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(20.dp))
    }
}
