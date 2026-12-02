package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Add-tab option: 44dp ink-outlined icon box, bold title, mono meta, then a chevron or
 * [trailing]. A list row, so no shadow.
 */
@Composable
fun OptionRow(
    @DrawableRes icon: Int,
    title: String,
    meta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = SimplifyTheme.colors
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(SimplifyTheme.sizes.touchTarget).border(SimplifyTheme.sizes.hairline, c.borderStrong), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), null, Modifier.size(24.dp), tint = c.text)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = SimplifyTheme.type.body.copy(fontSize = SimplifyTheme.type.currency.fontSize, fontWeight = FontWeight.Bold), color = c.text)
                    OneLineText(meta, SimplifyTheme.type.meta, c.textSecondary, Modifier.padding(top = 3.dp))
                }
                if (trailing == null) Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp), tint = c.text)
            }
            trailing?.invoke()
        }
        if (divider) DashedDivider()
    }
}

/** "Auto-log  ON  /  46 CAUGHT │ LAST 2 MIN AGO   [Manage]" — feature tile, title, tag, meta, action. */
@Composable
fun StatusRow(
    @DrawableRes icon: Int,
    title: String,
    tag: String,
    meta: String,
    modifier: Modifier = Modifier,
    tagStyle: TagStyle = TagStyle.Positive,
    divider: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val c = SimplifyTheme.colors
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FeatureTile(icon)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = SimplifyTheme.type.bodyStrong, color = c.text)
                    Tag(tag, style = tagStyle, large = true)
                }
                OneLineText(meta, SimplifyTheme.type.meta, c.textSecondary, Modifier.padding(top = 3.dp))
            }
            action?.invoke()
        }
        if (divider) DashedDivider()
    }
}

enum class StepState { Done, Now, Waiting }

/** One line of a progress checklist ("Find transactions   NOW"). Announced as text. */
@Composable
fun StepStatusRow(label: String, state: StepState, doneLabel: String, nowLabel: String, waitingLabel: String, divider: Boolean = true) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 11.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(label, style = SimplifyTheme.type.body, color = SimplifyTheme.colors.text, modifier = Modifier.weight(1f))
            when (state) {
                StepState.Done -> Tag(doneLabel, style = TagStyle.Positive, large = true)
                StepState.Now -> Tag(nowLabel, style = TagStyle.Accent, large = true)
                StepState.Waiting -> Tag(waitingLabel, style = TagStyle.Muted, large = true)
            }
        }
        if (divider) DashedDivider()
    }
}

/**
 * Numbered setup step ("01  Allow notification access   NOW"): big slab number, title,
 * status tag, description, and the action button while it is the current step.
 */
@Composable
fun SetupStepRow(
    number: String,
    title: String,
    description: String,
    state: StepState,
    statusLabel: String,
    actionLabel: String,
    onAction: () -> Unit,
    divider: Boolean = true,
) {
    val c = SimplifyTheme.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(number, style = SimplifyTheme.type.stepNumber, color = c.heading, modifier = Modifier.width(40.dp).clearAndSetSemantics { })
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(title, style = SimplifyTheme.type.bodyStrong.copy(fontWeight = FontWeight.Bold), color = c.text, modifier = Modifier.weight(1f))
                    Tag(
                        statusLabel,
                        style = when (state) {
                            StepState.Done -> TagStyle.Outline
                            StepState.Now -> TagStyle.Accent
                            StepState.Waiting -> TagStyle.Dashed
                        },
                    )
                }
                Text(description, style = SimplifyTheme.type.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 3.dp))
                if (state == StepState.Now) ChipButton(actionLabel, onAction, Modifier.padding(top = 10.dp))
            }
        }
        if (divider) DashedDivider()
    }
}

/** 14dp progress bar, outlined and filled in green (Reading statement). No shadow. */
@Composable
fun ProgressBarLarge(fraction: Float, description: String, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 14.dp) {
    val c = SimplifyTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(c.surface)
            .border(SimplifyTheme.sizes.border, c.border)
            .clearAndSetSemantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
            }
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(c.primary))
    }
}

/**
 * Short labels (meta lines, tags, stats) stay on one line, also on 360dp phones:
 * they step down in size (to 10sp) instead of wrapping.
 */
@Composable
fun OneLineText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier,
        style = style.copy(color = color),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}
