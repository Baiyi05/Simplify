package com.simplify.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.simplify.app.R
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.motion.LocalReceiptPrint
import com.simplify.app.ui.motion.countUp
import com.simplify.app.ui.theme.SimplifyTheme

/** Design rule: up to 7 characters at 50sp ("842.60"), 8 at 42sp ("1,104.00"), longer at 36sp. */
@Composable
fun heroAmountStyle(amount: String): TextStyle = when {
    amount.length <= 7 -> SimplifyTheme.type.amountHero
    amount.length == 8 -> SimplifyTheme.type.amountLarge
    else -> SimplifyTheme.type.amountMedium
}

/**
 * "RM 842.60" — small mono RM, big slab number, sharing a baseline.
 * Size follows [heroAmountStyle]; if it still doesn't fit (very large font setting),
 * it steps down further instead of overlapping what's beside it.
 */
@Composable
fun HeroAmount(
    amount: String,
    color: Color,
    modifier: Modifier = Modifier,
    currencyColor: Color = SimplifyTheme.colors.text,
    /** Overrides the length-based size (Payment detail uses a fixed 44sp). */
    style: TextStyle = heroAmountStyle(amount),
) {
    val description = stringResource(R.string.amount_spent_description, amount)
    // Counts up while the Summary receipt prints; the size and TalkBack use the final amount.
    val shown = countUp(amount, LocalReceiptPrint.current.grow)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.sm),
    ) {
        Text(
            stringResource(R.string.currency_rm),
            style = SimplifyTheme.type.currency,
            color = currencyColor,
            modifier = Modifier.alignByBaseline().clearAndSetSemantics { },
        )
        BasicText(
            shown,
            style = style.copy(color = color),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
            modifier = Modifier.weight(1f, fill = false).alignByBaseline().clearAndSetSemantics { },
        )
    }
}

@Immutable
data class SummaryStat(val value: String, val label: String)

/** One number + UPPERCASE label ("357.40 / RM LEFT"). [large] = 24sp (Last week). */
@Composable
fun StatBlock(stat: SummaryStat, modifier: Modifier = Modifier, large: Boolean = false) {
    Column(
        modifier.semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.xs),
    ) {
        val style = SimplifyTheme.type.stat.let { if (large) it.copy(fontSize = SimplifyTheme.type.screenTitle.fontSize) else it }
        OneLineText(countUp(stat.value, LocalReceiptPrint.current.grow), style, SimplifyTheme.colors.text)
        OneLineText(stat.label.uppercase(), SimplifyTheme.type.label, SimplifyTheme.colors.textSecondary)
    }
}

/**
 * The Summary receipt: title, hero amount, budget bar, status in words, three stats,
 * and the rotated stamp in the top-right corner.
 *
 * The title and amount rows stop short of the stamp ([stampReserve]), so a long
 * amount like 1,200.00 shrinks instead of running under LIMIT REACHED.
 */
@Composable
fun SpentSummaryCard(
    title: String,
    amount: String,
    status: BudgetStatus,
    stats: List<SummaryStat>,
    modifier: Modifier = Modifier,
    /** Changes when the budget state really changed: the stamp thumps. */
    thumpToken: Int = 0,
) {
    val c = SimplifyTheme.colors
    val s = SimplifyTheme.spacing
    val stampInsetEnd = s.xl
    val stampInsetTop = s.md
    val reserve: Dp = SimplifyTheme.sizes.stamp + stampInsetEnd - s.cardPadding + s.sm
    // Design: green while on track, ink once near/at/over the limit.
    val amountColor = if (status.level == BudgetLevel.OnTrack) c.heading else c.text

    Box(modifier.fillMaxWidth()) {
        ReceiptCard {
            Text(title, style = SimplifyTheme.type.bodySmall, color = c.textSecondary, modifier = Modifier.padding(end = reserve))
            HeroAmount(amount, amountColor, Modifier.padding(top = s.xs, end = reserve))
            BudgetBar(status, Modifier.padding(top = s.xl), size = BudgetBarSize.Summary)
            BudgetStatusLabel(status, Modifier.padding(top = s.sm))
            Row(Modifier.fillMaxWidth().padding(top = s.xl), horizontalArrangement = Arrangement.spacedBy(s.md)) {
                stats.forEach { StatBlock(it, Modifier.weight(1f)) }
            }
        }
        Stamp(status.level, Modifier.align(Alignment.TopEnd).padding(end = stampInsetEnd, top = stampInsetTop), thumpToken)
    }
}

/**
 * First-run Summary receipt: "RM 0.00", budget NOT SET (or the saved amount once the
 * user has set one), and a Set budget button. No stamp: no spending to judge yet.
 */
@Composable
fun EmptySummaryCard(
    title: String,
    amount: String,
    budgetLabel: String,
    notSetLabel: String,
    setBudgetLabel: String,
    onSetBudget: () -> Unit,
    modifier: Modifier = Modifier,
    budgetValue: String? = null,
) {
    val c = SimplifyTheme.colors
    val s = SimplifyTheme.spacing
    ReceiptCard(modifier) {
        Text(title, style = SimplifyTheme.type.bodySmall, color = c.textSecondary)
        HeroAmount(amount, c.heading, Modifier.padding(top = s.xs), currencyColor = c.textSecondary)
        Row(
            Modifier.fillMaxWidth().padding(top = s.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.md),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.md)) {
                Text(budgetLabel, style = SimplifyTheme.type.bodySmall, color = c.text)
                if (budgetValue == null) Tag(notSetLabel, style = TagStyle.Muted, large = true)
                else Tag(budgetValue, style = TagStyle.Positive, large = true)
            }
            SecondaryButton(setBudgetLabel, onSetBudget)
        }
    }
}
