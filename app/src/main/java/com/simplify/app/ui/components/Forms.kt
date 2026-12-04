package com.simplify.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.simplify.app.R
import com.simplify.app.ui.theme.SimplifyTheme
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Bar pinned to the bottom of a form (Quick add, Payment detail): paper, tan rule on top,
 * room for the gesture bar below.
 */
@Composable
fun BottomActionBar(
    modifier: Modifier = Modifier,
    /** false when a tab bar sits below it (that bar already clears the gesture area). */
    insets: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val c = SimplifyTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.surface)
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(c.divider, Offset(0f, w / 2), Offset(size.width, w / 2), strokeWidth = w)
            }
            // Sits above the gesture bar, and above the keyboard while typing.
            .then(if (insets) Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** Ink-outlined paper box for a question inside a form ("Always put Shopee in Shopping?"). No shadow. */
@Composable
fun OutlinedBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(SimplifyTheme.colors.surface)
            .border(SimplifyTheme.sizes.hairline, SimplifyTheme.colors.borderStrong)
            .padding(12.dp),
        content = content,
    )
}

/**
 * Row that opens and closes a section below it (Payment detail › Date).
 * Tan rules above and below; chevron turns 90° (snaps when animations are off).
 */
@Composable
fun DisclosureRow(label: String, value: String, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    val turn by animateFloatAsState(if (expanded) 90f else 0f, SimplifyTheme.motion.standard(), label = "chevron")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = SimplifyTheme.sizes.listRowMin)
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(c.divider, Offset(0f, w / 2), Offset(size.width, w / 2), w)
                drawLine(c.divider, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
            }
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = SimplifyTheme.type.bodySmall, color = c.textSecondary, modifier = Modifier.width(92.dp))
        Text(value, style = SimplifyTheme.type.body, color = c.text, modifier = Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp).rotate(turn), tint = c.text)
    }
}

/** Looks like a text field, but opens a picker when tapped (date and time). */
@Composable
fun PickerField(
    value: String,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    emphasis: Boolean = false,
) {
    val c = SimplifyTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = SimplifyTheme.sizes.touchTarget)
            .background(c.surface)
            .border(SimplifyTheme.sizes.hairline, if (emphasis) c.borderStrong else c.inputBorder)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(value, style = SimplifyTheme.type.body, color = c.text)
    }
}

/** Material date picker, then time picker. Calls [onPicked] with both, or [onDismiss]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerDialogs(
    initial: LocalDateTime,
    onPicked: (LocalDateTime) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickedDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = initial.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
    )
    val timeState = rememberTimePickerState(initial.hour, initial.minute, is24Hour = false)

    if (pickedDate == null) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextLinkButton("OK", {
                    pickedDate = dateState.selectedDateMillis
                        ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        ?: initial.toLocalDate()
                }, Modifier.padding(end = 12.dp), color = SimplifyTheme.colors.heading)
            },
            dismissButton = { TextLinkButton("Cancel", onDismiss, Modifier.padding(end = 12.dp), color = SimplifyTheme.colors.heading) },
        ) { DatePicker(dateState) }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Column(
                Modifier
                    .background(SimplifyTheme.colors.surface)
                    .border(SimplifyTheme.sizes.hairline, SimplifyTheme.colors.borderStrong)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TimePicker(timeState)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextLinkButton("Cancel", onDismiss, color = SimplifyTheme.colors.heading)
                    TextLinkButton("OK", { onPicked(pickedDate!!.atTime(timeState.hour, timeState.minute)) }, color = SimplifyTheme.colors.heading)
                }
            }
        }
    }
}

/** Calendar-only selection for filters and bill dates; no unnecessary time step. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateOnlyPicker(initial: java.time.LocalDate, onPicked: (java.time.LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = { TextLinkButton("OK", {
            onPicked(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: initial)
        }, color = SimplifyTheme.colors.heading) },
        dismissButton = { TextLinkButton("Cancel", onDismiss, color = SimplifyTheme.colors.heading) }) {
        DatePicker(state)
    }
}

/** Centered confirmation card with wrapping actions and scrollable content. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(SimplifyTheme.colors.surface)
                .border(SimplifyTheme.sizes.hairline, SimplifyTheme.colors.borderStrong)
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 18.dp),
        ) {
            Text(title, style = SimplifyTheme.type.dialogTitle.copy(fontSize = SimplifyTheme.type.stat.fontSize), color = SimplifyTheme.colors.heading)
            Text(body, style = SimplifyTheme.type.bodyMedium, color = SimplifyTheme.colors.text, modifier = Modifier.padding(top = 8.dp))
            FlowRow(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipButton(dismissLabel, onDismiss)
                HardShadowButton(confirmLabel, onConfirm, kind = if (destructive) ButtonKind.DestructiveFilled else ButtonKind.Primary)
            }
        }
    }
}
