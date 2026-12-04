package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun PaymentKindChips(kind: PaymentKind, onSelect: (PaymentKind) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PaymentKind.entries.forEach { value -> SelectChip(value.name, value == kind, { onSelect(value) }, Modifier.weight(1f)) }
    }
    if (kind == PaymentKind.Transfer) Text("Moving your own money. Excluded from spending and budgets.", style = SimplifyTheme.type.bodySmall)
    if (kind == PaymentKind.Income) Text("Money received. Excluded from spending and budgets.", style = SimplifyTheme.type.bodySmall)
}

@Composable
fun PaymentTools(payment: Payment, enabled: Boolean, onCopy: (() -> Unit)?, onSplit: ((List<Pair<Category, Long>>) -> Unit)?) {
    var template by remember { mutableStateOf<Boolean?>(null) }
    var split by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    SectionHeader("Use this transaction", Modifier.padding(top = 18.dp))
    if (onCopy != null) SecondaryButton("Record again", onCopy, Modifier.fillMaxWidth(), enabled = enabled)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton("Save template", { template = false }, Modifier.weight(1f), enabled = enabled)
        SecondaryButton("Monthly bill", { template = true }, Modifier.weight(1f), enabled = enabled)
    }
    if (onSplit != null && payment.kind == PaymentKind.Expense) SecondaryButton("Split saved expense", { split = true }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = enabled)
    message?.let { Text(it, style = SimplifyTheme.type.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
    template?.let { recurring -> TemplateEditor(payment, recurring, { template = null }, {
        message = if (recurring) "Monthly bill saved. Manage it under Spending → Templates & bills." else "Template saved. Find it under Spending → Templates & bills."
        template = null
    }) }
    if (split && onSplit != null) SplitExpenseSheet(payment, { split = false }, { parts -> split = false; onSplit(parts) })
}

@Composable
private fun TemplateEditor(payment: Payment, recurring: Boolean, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val repo = Accounts.current
    var title by remember { mutableStateOf(payment.merchant) }
    var due by remember { mutableStateOf(repo.today().plusMonths(1)) }
    var pick by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    ReceiptSheet({ if (!busy) onDismiss() }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(if (recurring) "Monthly bill" else "Save template", style = SimplifyTheme.type.dialogTitle)
            Text("${payment.merchant} · RM ${Money.format(payment.amountSen)} · ${payment.kind.name}", style = SimplifyTheme.type.body)
            SimplifyTextField(title, { title = it.take(80) }, label = "Template name")
            if (recurring) {
                PickerField(due.toString(), { pick = true }, "First due date", Modifier.padding(top = 10.dp))
                Text("Remind monthly on day ${due.dayOfMonth}. Short months use their last day. No expense is added until you confirm payment.", style = SimplifyTheme.type.bodySmall)
            }
            error?.let { Text(it, color = SimplifyTheme.colors.destructive) }
            PrimaryButton(if (busy) "Saving…" else "Save template", {
                busy = true
                scope.launch {
                    try { repo.saveTemplate(payment, title, due.takeIf { recurring }); onSaved() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "Couldn't save. Check the name and amount, then retry." }
                    finally { busy = false }
                }
            }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !busy && title.isNotBlank())
            SecondaryButton("Cancel", onDismiss, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !busy)
        }
    }
    if (pick) DateOnlyPicker(due, { due = it; pick = false }, { pick = false })
}

@Composable
fun TemplatesSheet(onDismiss: () -> Unit, onUse: (Payment) -> Unit) {
    val repo = Accounts.current
    val templates by repo.templates.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun change(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch { try { block() } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Couldn't save changes. Try again." } finally { busy = false } }
    }
    ReceiptSheet({ if (!busy) onDismiss() }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text("Templates & bills", style = SimplifyTheme.type.dialogTitle)
            Text("Create a template or monthly bill from any transaction's detail. Bills only become real records after confirmation.", style = SimplifyTheme.type.bodySmall)
            BillNotificationSettings()
            message?.let { Text(it, style = SimplifyTheme.type.bodySmall) }
            if (templates.isEmpty()) Text("No templates yet. Open a transaction to create one.", modifier = Modifier.padding(vertical = 18.dp))
            templates.forEach { t ->
                Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Text(t.title, style = SimplifyTheme.type.bodyStrong)
                    Text("RM ${Money.format(t.amountSen)} · ${categoryLabel(t.category)} · ${t.kind}", style = SimplifyTheme.type.bodySmall)
                    if (t.intervalMonths > 0) {
                        Text("${if (t.paused) "Paused" else "Due"} · ${t.nextDate} · monthly", style = SimplifyTheme.type.bodySmall)
                        PrimaryButton("Confirm paid", { change {
                            val saved = repo.confirmBill(t.id, t.nextDate)
                            message = if (saved) "Payment recorded. Next due date updated." else "This bill isn't due, is paused, or was already confirmed."
                        } }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !busy && !t.paused && LocalDate.parse(t.nextDate) <= repo.today())
                        SecondaryButton(if (t.paused) "Resume" else "Pause", { change { repo.pauseTemplate(t.id, !t.paused) } }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !busy)
                    } else SecondaryButton("Use template", {
                        onUse(Payment(0, t.merchant, t.amountSen, t.category, repo.now(), t.note, PaymentSource.Manual, PaymentKind.valueOf(t.kind)))
                    }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !busy)
                    SecondaryButton("Delete template", { change { repo.deleteTemplate(t.id) } }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !busy)
                    DashedDivider(Modifier.padding(top = 12.dp))
                }
            }
            SecondaryButton("Done", onDismiss, Modifier.fillMaxWidth().padding(top = 14.dp), enabled = !busy)
        }
    }
}

@Composable
private fun SplitExpenseSheet(payment: Payment, onDismiss: () -> Unit, onSplit: (List<Pair<Category, Long>>) -> Unit) {
    var parts by remember { mutableStateOf(listOf(payment.category to Money.format(payment.amountSen), Category.Other to "")) }
    var choosing by remember { mutableStateOf<Int?>(null) }
    val parsed = parts.map { it.first to parseSen(it.second) }
    val sum = parsed.sumOf { it.second ?: 0L }
    ReceiptSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text("Split saved expense", style = SimplifyTheme.type.dialogTitle)
            Text("${payment.merchant} · saved total RM ${Money.format(payment.amountSen)}. Save other edits before splitting.", style = SimplifyTheme.type.bodySmall)
            parts.forEachIndexed { index, part ->
                Text("Part ${index + 1}", style = SimplifyTheme.type.bodyStrong, modifier = Modifier.padding(top = 12.dp))
                SimplifyTextField(part.second, { value -> parts = parts.mapIndexed { i, p -> if (i == index) p.first to value else p } },
                    label = "Part ${index + 1} amount", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                SecondaryButton(categoryLabel(part.first), { choosing = index }, Modifier.fillMaxWidth())
                if (parts.size > 2) SecondaryButton("Remove part ${index + 1}", { parts = parts.filterIndexed { i, _ -> i != index } }, Modifier.fillMaxWidth())
            }
            Text("Allocated RM ${Money.format(sum)} / RM ${Money.format(payment.amountSen)}", style = SimplifyTheme.type.bodyStrong, modifier = Modifier.padding(top = 12.dp))
            if (parts.size < 20) SecondaryButton("Add part", { parts = parts + (Category.Other to "") }, Modifier.fillMaxWidth().padding(top = 8.dp))
            PrimaryButton("Confirm split", { onSplit(parsed.map { it.first to requireNotNull(it.second) }) }, Modifier.fillMaxWidth().padding(top = 8.dp),
                enabled = parsed.all { it.second != null } && sum == payment.amountSen)
            SecondaryButton("Cancel", onDismiss, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
    choosing?.let { index -> ReceiptSheet({ choosing = null }) {
        Column(Modifier.verticalScroll(rememberScrollState())) { CategoryChips(parts[index].first, { c ->
            parts = parts.mapIndexed { i, p -> if (i == index) c to p.second else p }; choosing = null
        }, allowManage = false) }
    } }
}

/** Permission and channel settings stay visible where monthly bills are managed. */
@Composable
private fun BillNotificationSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var granted by remember { mutableStateOf(com.simplify.app.platform.BillNotifications.allowed(context)) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                granted = com.simplify.app.platform.BillNotifications.allowed(context)
                com.simplify.app.platform.BudgetReminderRuntime.checkNow(context)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        granted = com.simplify.app.platform.BillNotifications.allowed(context)
    }
    Text(if (granted) "Reminders enabled · due checks from 09:00; battery settings can delay delivery." else "Allow notifications to receive bill reminders.",
        style = SimplifyTheme.type.bodySmall, modifier = Modifier.padding(top = 10.dp))
    SecondaryButton("Notification settings", {
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else context.startActivity(android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, com.simplify.app.platform.BillNotifications.CHANNEL))
    }, Modifier.fillMaxWidth().padding(top = 6.dp))
}
