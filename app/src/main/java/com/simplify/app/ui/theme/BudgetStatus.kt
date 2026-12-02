package com.simplify.app.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.simplify.app.R

/**
 * The one budget rule. Bars, flags, labels and the Summary stamp all read a
 * [BudgetStatus] built by [budgetStatus], so they can never disagree.
 *
 *   < 80 %   ON TRACK       tan bar
 *   80–99 %  NEAR LIMIT     mustard bar
 *   = 100 %  LIMIT REACHED  red bar
 *   > 100 %  OVER BUDGET    red bar
 */
enum class BudgetLevel(@StringRes val label: Int, @StringRes val stampText: Int) {
    OnTrack(R.string.budget_on_track, R.string.stamp_on_track),
    NearLimit(R.string.budget_near_limit, R.string.stamp_near_limit),
    LimitReached(R.string.budget_limit_reached, R.string.stamp_limit_reached),
    Over(R.string.budget_over, R.string.stamp_over),
}

@Immutable
data class BudgetStatus(
    val level: BudgetLevel,
    /** Whole percent to show, always consistent with [level]. "100%" only when exactly at the limit. */
    val percent: Int,
    /** How much of the bar to fill, 0f..1f. */
    val barFraction: Float,
)

/**
 * Decides the level from exact amounts in sen (RM 1 = 100 sen), not a rounded
 * percent, so RM 999.99 of RM 1,000 is NEAR LIMIT and RM 1,000.01 is OVER BUDGET.
 */
fun budgetStatus(spentSen: Long, limitSen: Long): BudgetStatus {
    if (limitSen <= 0) {
        return if (spentSen > 0) BudgetStatus(BudgetLevel.Over, 100, 1f)
        else BudgetStatus(BudgetLevel.OnTrack, 0, 0f)
    }
    val level = when {
        spentSen > limitSen -> BudgetLevel.Over
        spentSen == limitSen -> BudgetLevel.LimitReached
        spentSen * 100 >= limitSen * 80 -> BudgetLevel.NearLimit
        else -> BudgetLevel.OnTrack
    }
    val exact = spentSen * 100.0 / limitSen
    // Rounded like the design ("98.7 %" → 99 %), but clamped so the number never
    // contradicts the state: on track ≤ 79, near 80–99, exactly 100, over ≥ 101.
    val rounded = kotlin.math.round(exact).toInt()
    val percent = when (level) {
        BudgetLevel.OnTrack -> rounded.coerceAtMost(79)
        BudgetLevel.NearLimit -> rounded.coerceIn(80, 99)
        BudgetLevel.LimitReached -> 100
        BudgetLevel.Over -> rounded.coerceAtLeast(101)
    }
    return BudgetStatus(level, percent, (spentSen.toFloat() / limitSen).coerceIn(0f, 1f))
}

fun SimplifyColors.budgetBar(level: BudgetLevel): Color = when (level) {
    BudgetLevel.OnTrack -> budgetOk
    BudgetLevel.NearLimit -> budgetNear
    BudgetLevel.LimitReached, BudgetLevel.Over -> budgetOver
}

/** The big bar on the Summary receipt: green while on track, then mustard / red like the rest. */
fun SimplifyColors.summaryBar(level: BudgetLevel): Color =
    if (level == BudgetLevel.OnTrack) budgetOkSummary else budgetBar(level)

fun SimplifyColors.stamp(level: BudgetLevel): StampColors = when (level) {
    BudgetLevel.OnTrack -> stampOnTrack
    BudgetLevel.NearLimit -> stampNearLimit
    BudgetLevel.LimitReached, BudgetLevel.Over -> stampOver
}
