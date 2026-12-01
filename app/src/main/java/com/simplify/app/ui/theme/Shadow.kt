package com.simplify.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hard, offset, zero-blur shadow — the design never uses elevation.
 *
 * Who gets one (design rule):
 *  - buttons and chips with a border or fill → [SimplifyShadows.small] / [SimplifyShadows.large]
 *  - big receipt cards only (Summary, Budget, Welcome, sheets) → [SimplifyShadows.receipt]
 *  - never: icon-only buttons, list rows, tabs, toggles, icon tiles, bars
 *  - never on dark green surfaces (e.g. the toast's Undo button)
 *  - never on AI answer cards or chat bubbles
 */
@Immutable
data class HardShadow(val offset: Dp, val color: Color)

@Immutable
data class SimplifyShadows(
    val small: HardShadow,        // outlined buttons, chips, back button
    val large: HardShadow,        // filled primary button
    val smallInk: HardShadow,     // small filled buttons on cream (Delete everything)
    val destructive: HardShadow,  // "Delete" outlined button
    val receipt: HardShadow,      // receipt cards
    val receiptOnGreen: HardShadow,
    val illustration: HardShadow, // drawn behind the spot illustrations
    val pressOffset: Dp = 2.dp,   // pressed / selected: shadow gone, element moves this far
)

internal fun SimplifyColors.shadows() = SimplifyShadows(
    small = HardShadow(2.dp, shadowSmall),
    large = HardShadow(4.dp, shadowLarge),
    smallInk = HardShadow(2.dp, shadowLarge),
    destructive = HardShadow(2.dp, shadowDestructive),
    receipt = HardShadow(4.dp, receiptShadow),
    receiptOnGreen = HardShadow(4.dp, receiptShadowOnGreen),
    illustration = HardShadow(3.dp, illustrationShadow),
)

/**
 * Draws [shadow] as a copy of [shape] offset down-right, behind the content.
 * When [pressed] the shadow disappears and the element shifts by [pressOffset],
 * so it looks pushed into the page.
 *
 * Drawn with drawWithCache (no extra layer, no blur) so long lists stay smooth.
 */
fun Modifier.hardShadow(
    shadow: HardShadow,
    shape: Shape = RectangleShape,
    pressed: Boolean = false,
    pressOffset: Dp = 2.dp,
): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val shift = if (pressed) pressOffset.roundToPx() else 0
        layout(placeable.width, placeable.height) { placeable.place(shift, shift) }
    }
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val d = shadow.offset.toPx()
        onDrawBehind {
            if (!pressed) translate(d, d) { drawOutline(outline, shadow.color) }
        }
    }
