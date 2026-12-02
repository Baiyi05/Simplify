package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.ui.motion.PressScale
import com.simplify.app.ui.theme.SimplifyTheme

/** "**Saved RM 6.50** to Food & mamak." — bold lead, plain rest. */
fun boldLead(lead: String, rest: String = "", separator: String = " "): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(lead) }
    if (rest.isNotEmpty()) {
        append(separator)
        append(rest)
    }
}

/**
 * Dark green toast with a mustard stripe, Undo and dismiss.
 * Announced politely by TalkBack. Undo is outlined but has no shadow:
 * nothing on a dark green surface gets a hard shadow.
 */
@Composable
fun SimplifyToast(
    message: AnnotatedString,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = stringResource(R.string.action_undo),
    onAction: (() -> Unit)? = null,
) {
    val c = SimplifyTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .height(IntrinsicSize.Min)
            .background(c.toast)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(end = SimplifyTheme.spacing.sm, top = SimplifyTheme.spacing.sm, bottom = SimplifyTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.md),
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(c.toastStripe))
        Text(message, style = SimplifyTheme.type.bodyMedium, color = c.onToast, modifier = Modifier.weight(1f).padding(start = SimplifyTheme.spacing.sm))
        if (actionLabel != null && onAction != null) {
            Box(
                Modifier
                    .height(SimplifyTheme.sizes.touchTarget)
                    .border(SimplifyTheme.sizes.hairline, c.toastAction)
                    .clickable(interactionSource = null, indication = PressScale(SimplifyTheme.motion.reduced), role = Role.Button, onClick = onAction) // dark green: no sand flash
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(actionLabel, style = SimplifyTheme.type.buttonChip, color = c.toastAction) }
        }
        PlainIconButton(R.drawable.ic_close, stringResource(R.string.action_dismiss), onDismiss, tint = c.toastAction, iconSize = 18.dp)
    }
}

/**
 * Red warning callout ("Toll is 2× your usual this week.  [Ask]").
 * Red is for warnings only, so this is the one card style that uses it.
 */
@Composable
fun WarningCallout(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = SimplifyTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(c.surface)
            .border(SimplifyTheme.sizes.border, c.warning),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp).fillMaxHeight().background(c.warning), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_alert), null, Modifier.size(16.dp), tint = c.onWarning)
        }
        Text(
            text, style = SimplifyTheme.type.bodySmall, color = c.text,
            modifier = Modifier.weight(1f).padding(horizontal = SimplifyTheme.spacing.xl, vertical = SimplifyTheme.spacing.lg),
        )
        if (actionLabel != null && onAction != null) {
            // Inset on every side, with room right and below for the 2dp shadow.
            SecondaryButton(actionLabel, onAction, Modifier.padding(start = 4.dp, top = 6.dp, end = 8.dp, bottom = 8.dp))
        }
    }
}

/** Dashed green box for confirmations ("It works. Saved just now:"). */
@Composable
fun NoteBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(SimplifyTheme.colors.surface)
            .dashedBorder(SimplifyTheme.sizes.border, SimplifyTheme.colors.border)
            .padding(horizontal = SimplifyTheme.spacing.xxxl, vertical = SimplifyTheme.spacing.xxl),
        content = content,
    )
}
