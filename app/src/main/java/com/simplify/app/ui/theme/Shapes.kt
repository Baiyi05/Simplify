package com.simplify.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class TornEdge { Bottom, Top }

/**
 * Torn-receipt paper: one straight edge, one zigzag edge.
 * Matches the design's clip-path — 20 teeth across the width, 8dp deep.
 * [TornEdge.Bottom] for cards, [TornEdge.Top] for bottom sheets.
 */
class ReceiptShape(
    private val edge: TornEdge = TornEdge.Bottom,
    private val teeth: Int = 20,
    private val toothDepth: Dp = 8.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val depth = with(density) { toothDepth.toPx() }
        val half = size.width / (teeth * 2)
        val path = Path()
        when (edge) {
            TornEdge.Bottom -> path.apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                // right → left: valley, point, valley, point …
                for (i in 1..teeth * 2) {
                    lineTo(size.width - half * i, if (i % 2 == 1) size.height - depth else size.height)
                }
                close()
            }
            TornEdge.Top -> path.apply {
                moveTo(0f, 0f)
                // left → right: valley, point, valley, point …
                for (i in 1..teeth * 2) {
                    lineTo(half * i, if (i % 2 == 1) depth else 0f)
                }
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
        }
        return Outline.Generic(path)
    }
}

/**
 * The design is square-cornered almost everywhere (receipt paper, buttons, chips, inputs).
 * Rounding is reserved for icon tiles, toggles, the stamp and the Android widget.
 */
@Immutable
data class SimplifyShapes(
    val none: Shape = RectangleShape,               // buttons, chips, inputs, bars, cards
    val receipt: Shape = ReceiptShape(),            // receipt cards
    val receiptTop: Shape = ReceiptShape(TornEdge.Top), // bottom sheets
    val tileLarge: Shape = RoundedCornerShape(10.dp), // 32–34dp category / feature tiles
    val tileSmall: Shape = RoundedCornerShape(8.dp),  // 30dp tiles in Summary rows
    val tileWidget: Shape = RoundedCornerShape(7.dp), // 26dp tiles inside the widget
    val toggle: Shape = RoundedCornerShape(14.dp),
    val pill: Shape = CircleShape,                  // stamp, toggle thumb, nav dot
    val widget: Shape = RoundedCornerShape(18.dp),  // home-screen widget / notification
)

private val Square = RoundedCornerShape(0.dp)

internal val MaterialShapes = Shapes(
    extraSmall = Square,
    small = Square,
    medium = Square,
    large = Square,
    extraLarge = Square,
)
