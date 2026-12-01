package com.simplify.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * Simplify palette — "Receipt × Kopitiam".
 * Raw values live here only. Screens and components read colours through
 * SimplifyTheme.colors (semantic roles), never these constants directly.
 */
internal object Palette {
    // Inks
    val Ink = Color(0xFF23201A)          // body text, strong outlines, primary-button shadow
    val InkSoft = Color(0xFF4A4237)      // secondary text, meta lines, placeholders
    // Kopitiam green
    val Kopi = Color(0xFF1F5C4A)         // brand: headers, borders, headings, hard shadows
    val KopiDeep = Color(0xFF173F33)     // receipt shadow when the card sits on green (widget)
    // Paper
    val Paper = Color(0xFFF3E9D2)        // app background, text on green
    val Receipt = Color(0xFFFFFEF8)      // cards, inputs, bottom bar
    val Sand = Color(0xFFE9DDC0)         // chip fill, bar track, toggle off
    val TanRule = Color(0xFFCDB98F)      // dashed dividers, input border, illustration shadow
    val Tan = Color(0xFFB7A57C)          // budget bar < 80 %
    // Signals
    val Mustard = Color(0xFFF2C14E)      // highlight, budget bar 80–99 %
    val Chili = Color(0xFFC8102E)        // warnings only, budget ≥ 100 %
    val Danger = Color(0xFF9E1B1B)       // destructive actions (delete)
    val White = Color(0xFFFFFFFF)
    val Mist = Color(0xFFEDEDED)         // text/outline on the dark toast

    // Category tiles: background / ink
    val FoodBg = Color(0xFFF6DFA0);      val FoodInk = Color(0xFF7A5200)
    val TransportBg = Color(0xFFCFE3D8); val TransportInk = Kopi
    val TollBg = Color(0xFFE9D6C2);      val TollInk = Color(0xFF6B4A2E)
    val ShoppingBg = Color(0xFFEED9E6);  val ShoppingInk = Color(0xFF6D3F63)
    val BillsBg = Color(0xFFDCE6F2);     val BillsInk = Color(0xFF2E4A6B)
    val OtherBg = Color(0xFFE3DCC8);     val OtherInk = InkSoft
}

/** Summary stamp: [ink] draws the double ring and the words, [fill] sits behind them. */
@Immutable
data class StampColors(val ink: Color, val fill: Color)

/** Background + ink pair for one spending category's icon tile. */
@Immutable
data class CategoryColors(val container: Color, val content: Color)

@Immutable
data class SimplifyColors(
    // Surfaces
    val background: Color = Palette.Paper,
    val surface: Color = Palette.Receipt,
    val surfaceSunken: Color = Palette.Sand,
    val header: Color = Palette.Kopi,
    val onHeader: Color = Palette.Paper,

    // Text
    val text: Color = Palette.Ink,
    val textSecondary: Color = Palette.InkSoft,
    val heading: Color = Palette.Kopi,

    // Lines
    val border: Color = Palette.Kopi,
    val borderStrong: Color = Palette.Ink,
    val divider: Color = Palette.TanRule,
    val inputBorder: Color = Palette.TanRule,
    val focus: Color = Palette.Kopi,
    val caret: Color = Palette.Chili,

    // Actions
    val primary: Color = Palette.Kopi,
    val onPrimary: Color = Palette.Paper,
    val secondary: Color = Palette.Receipt,      // outlined button fill
    val onSecondary: Color = Palette.Kopi,
    val chip: Color = Palette.Sand,              // filled chip / small action
    val onChip: Color = Palette.Ink,
    val accent: Color = Palette.Mustard,
    val onAccent: Color = Palette.Ink,
    val destructive: Color = Palette.Danger,
    val onDestructive: Color = Palette.White,

    // Signals — red is for warnings only
    val warning: Color = Palette.Chili,
    val onWarning: Color = Palette.Paper,

    // Shadows
    val shadowSmall: Color = Palette.Kopi,       // 2dp hard shadow on chips / outlined buttons
    val shadowLarge: Color = Palette.Ink,        // 4dp hard shadow on filled primary button
    val shadowDestructive: Color = Palette.Danger,
    val receiptShadow: Color = Palette.Kopi,     // zigzag receipt card
    val receiptShadowOnGreen: Color = Palette.KopiDeep,
    val illustrationShadow: Color = Palette.TanRule,

    // Toast (dark snackbar)
    val toast: Color = Palette.Kopi,
    val onToast: Color = Palette.Paper,
    val toastAction: Color = Palette.Mist,
    val toastStripe: Color = Palette.Mustard,

    // Budget bars
    val barTrack: Color = Palette.Sand,
    val budgetOk: Color = Palette.Tan,            // < 80 %
    val budgetNear: Color = Palette.Mustard,      // 80–99 %
    val budgetOver: Color = Palette.Chili,        // ≥ 100 %

    // Stamp: ring + text colour, optional fill
    val stampOnTrack: StampColors = StampColors(ink = Palette.Kopi, fill = Color.Transparent),
    val stampNearLimit: StampColors = StampColors(ink = Palette.Ink, fill = Palette.Mustard),
    val stampOver: StampColors = StampColors(ink = Palette.Chili, fill = Color.Transparent),

    // Categories
    val food: CategoryColors = CategoryColors(Palette.FoodBg, Palette.FoodInk),
    val transport: CategoryColors = CategoryColors(Palette.TransportBg, Palette.TransportInk),
    val toll: CategoryColors = CategoryColors(Palette.TollBg, Palette.TollInk),
    val shopping: CategoryColors = CategoryColors(Palette.ShoppingBg, Palette.ShoppingInk),
    val bills: CategoryColors = CategoryColors(Palette.BillsBg, Palette.BillsInk),
    val other: CategoryColors = CategoryColors(Palette.OtherBg, Palette.OtherInk),
)

/** Budget level, decided once here so every bar, flag and stamp agrees. */
enum class BudgetLevel { OnTrack, NearLimit, Over }

/**
 * Bars and flags: < 80 % on track, 80–99 % near, ≥ 100 % over.
 * (The Summary stamp uses [stampLevel], which only turns red *above* 100 %.)
 */
fun budgetLevel(percentUsed: Int): BudgetLevel = when {
    percentUsed >= 100 -> BudgetLevel.Over
    percentUsed >= 80 -> BudgetLevel.NearLimit
    else -> BudgetLevel.OnTrack
}

/** Summary stamp: ON TRACK < 80 %, NEAR LIMIT 80–100 %, OVER BUDGET > 100 %. */
fun stampLevel(percentUsed: Int): BudgetLevel = when {
    percentUsed > 100 -> BudgetLevel.Over
    percentUsed >= 80 -> BudgetLevel.NearLimit
    else -> BudgetLevel.OnTrack
}

fun SimplifyColors.budgetBar(level: BudgetLevel): Color = when (level) {
    BudgetLevel.OnTrack -> budgetOk
    BudgetLevel.NearLimit -> budgetNear
    BudgetLevel.Over -> budgetOver
}

fun SimplifyColors.stamp(level: BudgetLevel): StampColors = when (level) {
    BudgetLevel.OnTrack -> stampOnTrack
    BudgetLevel.NearLimit -> stampNearLimit
    BudgetLevel.Over -> stampOver
}
