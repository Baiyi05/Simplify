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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplify.app.data.autolog.*
import com.simplify.app.data.session.SessionStore
import com.simplify.app.platform.CaptureNotifications
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.widget.SimplifyWidgets
import kotlinx.coroutines.launch

@Composable
fun RealAutoLogSetupRoute(onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val status by AutoLogRuntime.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val session by SessionStore.session.collectAsStateWithLifecycle()
    var failed by remember { mutableStateOf(false) }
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
    ScreenScaffold(topBar = { ScreenHeader("TNG auto-log", subtitle = "ON THIS PHONE", onBack = onBack) },
        bottomBar = { BottomActionBar { PrimaryButton("Done", onDone, Modifier.weight(1f)) } }) {
        Text("Catch payments as you pay.", style = t.sectionTitle, color = c.heading, modifier = Modifier.padding(top = 18.dp))
        Text("Only successful outgoing TNG payments and DuitNow transfers are recognised. Amount, payee and category are saved in your local account. Notification text is never stored or sent to AI.",
            style = t.body, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
        if (session.userId == null) {
            WarningCallout(AnnotatedString("Sign in with a real Google account to enable automatic capture. Your existing local profile stays separate."))
        }
        StatusRow(com.simplify.app.R.drawable.ic_bell, "Notification access", if (status.access) "ALLOWED" else "NEEDED", "Android must allow Simplify to read TNG notifications.",
            action = { SecondaryButton("Open settings", { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) })
        if (session.userId != null) ToggleRow("Automatically save TNG expenses", status.enabled, { if (status.access) enable(it) else open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            supporting = "Enabled for this account only. Pausing stops new entries.", divider = true)
        StatusRow(com.simplify.app.R.drawable.ic_bell, "Listener connection", if (status.listening) "LISTENING" else "NOT READY", status.message,
            action = { SecondaryButton("Reconnect", { AutoLogRuntime.reconnect(context) }, enabled = status.access && status.enabled) })
        if (!status.access || !status.enabled) Text("Allow access, return here, then turn on automatic saving. Reconnect requests a connection from Android; this screen updates when Android actually connects.", style = t.bodySmall, color = c.textSecondary)
        StatusRow(com.simplify.app.R.drawable.ic_bell, "Saved-payment notifications", if (status.canNotify) "ON" else "OFF", "Allow reminders to see View / edit and Undo after a payment is saved.",
            action = { SecondaryButton("Allow", {
                allowNotifications()
            }) })
        SecondaryButton("Test Simplify notification", {
            if (CaptureNotifications.allowed(context)) CaptureNotifications.test(context)
            else { pendingTest = true; allowNotifications() }
        }, Modifier.padding(top = 8.dp))
        Text("The test only checks Simplify reminders; it does not add a bill. A real TNG payment is needed to test the listener.", style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
        SecondaryButton("TNG notification settings", { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, TngNotificationParser.PACKAGE)) }, Modifier.padding(top = 12.dp))
        SecondaryButton("Background / battery settings", { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }, Modifier.padding(top = 8.dp))
        Text("If your phone restricts background apps, allow Simplify to run in the background. Reconnect can inspect recent notifications still visible; dismissed notifications need a statement import.", style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
        SectionHeader("Home screen shortcuts", Modifier.padding(top = 18.dp))
        SimplifyWidgets.catalog.forEachIndexed { index, widget ->
            val name = widget.label
            SecondaryButton("Add $name", {
                if (!SimplifyWidgets.pin(context, index)) Toast.makeText(context, "Long-press your home screen → Widgets → Simplify", Toast.LENGTH_LONG).show()
            }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (failed) WarningCallout(AnnotatedString("Couldn't save the setting. Try again."), Modifier.padding(top = 12.dp))
        if (!status.canNotify) Text("Automatic saving can still work with access enabled, but Android will hide Simplify's saved-payment reminders until notifications are allowed.", style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(20.dp))
    }
}
