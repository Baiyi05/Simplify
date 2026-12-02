package com.simplify.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hard, offset, zero-blur shadow — the design never uses elevation.
 *
 * Who gets one (design rule):
 *  - buttons and chips with a border or fill → [SimplifyShadows.small] / [SimplifyShadows.large]
 *  - big receipt cards only (Summary, Budget, Welcome) → [SimplifyShadows.receipt]; sheets stay flat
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
 *
 * [pressProgress] 0 → 1 pushes the element into its shadow: the element moves by
 * [pressOffset] while the shadow stays where it was and fades out, so at 1 there is
 * no shadow and the element sits 2dp lower-right. Callers animate it (see
 * `pressableHardShadow` in ui/components).
 *
 * Drawn with drawWithCache in a graphics layer (no blur, no elevation), so long lists stay smooth.
 */
fun Modifier.hardShadow(
    shadow: HardShadow,
    shape: Shape = RectangleShape,
    pressProgress: Float = 0f,
    pressOffset: Dp = 2.dp,
): Modifier = this
    .graphicsLayer {
        val shift = pressOffset.toPx() * pressProgress
        translationX = shift
        translationY = shift
    }
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val d = shadow.offset.toPx()
        val shift = pressOffset.toPx() * pressProgress
        val alpha = 1f - pressProgress
        onDrawBehind {
            // The layer has moved by `shift`; draw the shadow back at its resting place.
            if (alpha > 0f) translate(d - shift, d - shift) { drawOutline(outline, shadow.color, alpha = alpha) }
        }
    }
