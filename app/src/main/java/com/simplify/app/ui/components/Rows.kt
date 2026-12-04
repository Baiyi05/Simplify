package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.data.model.Category
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.theme.SimplifyTheme

/*
 * List rows. None of these get a shadow (design rule: list rows, tiles, bars).
 */

/** Section title (h2) with an optional trailing action. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(bottom = SimplifyTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = SimplifyTheme.type.sectionTitle,
            color = SimplifyTheme.colors.heading,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing?.invoke()
    }
}

/** Day heading in Spending: "24 NOV │ TODAY ........ RM 6.50", heavy dashed ink rule below. */
@Composable
fun DayHeader(day: String, total: String, modifier: Modifier = Modifier) {
    val t = SimplifyTheme.type
    Column(modifier.fillMaxWidth().padding(top = SimplifyTheme.spacing.xxxl).semantics(mergeDescendants = true) { heading() }) {
        Row(Modifier.fillMaxWidth().padding(bottom = SimplifyTheme.spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(day, style = t.amount.copy(fontWeight = t.amountStrong.fontWeight), color = SimplifyTheme.colors.text)
            Text(total, style = t.amount, color = SimplifyTheme.colors.textSecondary)
        }
        DashedDivider(tone = DividerTone.Ink, thickness = SimplifyTheme.sizes.border)
    }
}

/** One payment: tile, merchant (one line), category, amount "−6.50". */
@Composable
fun TransactionRow(
    merchant: String,
    category: Category,
    amount: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    divider: Boolean = true,
    /** Second line; defaults to the category name ("19 NOV │ FOOD" on Review import). */
    meta: String? = null,
    tileSize: TileSize = TileSize.Large,
    showTile: Boolean = true,
    kind: com.simplify.app.data.model.PaymentKind = com.simplify.app.data.model.PaymentKind.Expense,
) {
    val c = SimplifyTheme.colors
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .semantics(mergeDescendants = true) { }
                .padding(vertical = SimplifyTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.rowGap),
        ) {
            if (showTile) CategoryTile(category, size = tileSize)
            Column(Modifier.weight(1f)) {
                Text(merchant, style = SimplifyTheme.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (meta != null) Text(meta, style = SimplifyTheme.type.meta, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
                else Text(com.simplify.app.ui.components.categoryLabel(category), style = SimplifyTheme.type.bodySmall, color = c.textSecondary)
            }
            Text((when (kind) { com.simplify.app.data.model.PaymentKind.Expense -> "−"; com.simplify.app.data.model.PaymentKind.Income -> "+"; com.simplify.app.data.model.PaymentKind.Transfer -> "↔" }) + amount,
                style = SimplifyTheme.type.amountStrong, color = c.text)
        }
        if (divider) DashedDivider()
    }
}

/**
 * Summary "Where it went" row. Bar length = share of this month's spending
 * ([shareOfSpending]); bar colour, sub-label and the box round the amount follow [status].
 */
@Composable
fun CategorySpendRow(
    category: Category,
    amount: String,
    status: BudgetStatus,
    shareOfSpending: Float,
    modifier: Modifier = Modifier,
    /** For OVER BUDGET rows: whole ringgit over the limit, shown as "RM 36 over". */
    overByRm: String? = null,
    divider: Boolean = true,
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val warn = status.level == BudgetLevel.LimitReached || status.level == BudgetLevel.Over
    val sub: String? = when (status.level) {
        BudgetLevel.OnTrack -> null
        BudgetLevel.NearLimit -> stringResource(R.string.budget_percent_used, status.percent)
        BudgetLevel.Over -> if (overByRm != null) stringResource(R.string.budget_over_by, overByRm) else stringResource(status.level.label)
        BudgetLevel.LimitReached -> stringResource(status.level.label)
    }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.rowGap),
        ) {
            CategoryTile(category, size = TileSize.Small)
            Column(Modifier.width(112.dp)) {
                Text(com.simplify.app.ui.components.categoryLabel(category), style = t.bodyMedium, color = c.text)
                if (sub != null) Text(sub, style = t.amountSmall, color = if (warn) c.warning else c.text)
            }
            BudgetBar(status, Modifier.weight(1f), fraction = shareOfSpending)
            Text(
                amount,
                style = t.amount,
                color = c.text,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(min = 62.dp)
                    .then(
                        when {
                            warn -> Modifier.border(SimplifyTheme.sizes.hairline, c.warning)
                            status.level == BudgetLevel.NearLimit -> Modifier.border(SimplifyTheme.sizes.hairline, c.borderStrong)
                            else -> Modifier
                        }
                    )
                    .padding(horizontal = 3.dp),
            )
        }
        if (divider) DashedDivider()
    }
}

/** Boxed link row ("Last week   16–22 NOV   RM 309.40 ›"). Bordered, but a row — no shadow. */
@Composable
fun LinkRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, meta: String? = null, value: String? = null) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = SimplifyTheme.sizes.listRowMin)
            .background(c.surface)
            .border(SimplifyTheme.sizes.border, c.border)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SimplifyTheme.spacing.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.rowGap),
    ) {
        Text(title, style = t.bodyStrong, color = c.heading, modifier = Modifier.weight(1f))
        if (meta != null) Text(meta, style = t.meta, color = c.textSecondary)
        if (value != null) Text(value, style = t.amount.copy(fontSize = t.buttonPrimary.fontSize, fontWeight = t.amountStrong.fontWeight), color = c.text)
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp), tint = c.heading)
    }
}
