package com.simplify.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale taken from the design's paddings and gaps (CSS px → dp). */
@Immutable
data class SimplifySpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 6.dp,
    val md: Dp = 8.dp,
    val lg: Dp = 10.dp,
    val xl: Dp = 12.dp,
    val xxl: Dp = 14.dp,
    val xxxl: Dp = 16.dp,
    val huge: Dp = 24.dp,

    val screenGutter: Dp = 16.dp,       // left/right padding of every screen
    val welcomeGutter: Dp = 18.dp,
    val cardPadding: Dp = 16.dp,        // receipt card inner padding (sides)
    val cardPaddingTop: Dp = 14.dp,
    val cardPaddingBottom: Dp = 24.dp,  // leaves room above the zigzag
    val rowGap: Dp = 10.dp,             // icon tile → text in a list row
)

/** Fixed sizes: touch targets, controls, tiles, bars, strokes. */
@Immutable
data class SimplifySizes(
    // Touch targets / controls
    val touchTarget: Dp = 44.dp,
    val buttonPrimary: Dp = 50.dp,
    val buttonSecondary: Dp = 44.dp,
    val listRowMin: Dp = 48.dp,
    val tag: Dp = 20.dp,
    val tagLarge: Dp = 22.dp,
    val toggleWidth: Dp = 46.dp,
    val toggleHeight: Dp = 28.dp,
    val toggleThumb: Dp = 19.dp,
    val bottomBar: Dp = 83.dp,
    val navIcon: Dp = 26.dp,

    // Icon tiles
    val tileFeature: Dp = 34.dp,
    val tileLarge: Dp = 32.dp,
    val tileSmall: Dp = 30.dp,
    val tileWidget: Dp = 26.dp,
    val iconInTileLarge: Dp = 19.dp,
    val iconInTileSmall: Dp = 17.dp,
    val icon: Dp = 18.dp,

    // Bars
    val barSummary: Dp = 12.dp,   // bordered total bar on Summary
    val barCategory: Dp = 6.dp,   // thin category bars

    // Decoration
    val stamp: Dp = 66.dp,
    val checkerHeight: Dp = 10.dp, // green/cream strip under the header
    val checkerTile: Dp = 12.dp,   // one 2×2 checker repeat (6dp squares)

    // Strokes
    val hairline: Dp = 1.dp,       // dashed dividers, inputs, tags
    val border: Dp = 1.5.dp,       // buttons, chips, tiles, bottom bar
    val borderHeavy: Dp = 2.dp,    // stamp ring
    val dash: Dp = 4.dp,           // dashed-divider dash length
    val dashGap: Dp = 3.dp,
)
