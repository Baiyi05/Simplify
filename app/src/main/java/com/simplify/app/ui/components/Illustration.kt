package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simplify.app.R
import com.simplify.app.ui.motion.Motion
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Text inside an illustration (VectorDrawables can't hold text), placed in the SVG's own
 * coordinates: centred on [x], baseline at [y], [size] in viewBox units.
 */
@Immutable
data class IllustrationLabel(val text: String, val x: Float, val y: Float, val size: Float, val onDark: Boolean = false)

/**
 * Spot illustration (a VectorDrawable converted from the design) with the design's flat
 * tan offset silhouette behind it. Decoration only: hidden from TalkBack.
 * [labels] are drawn in the slab font on top, in the design's colours.
 */
@Composable
fun Illustration(
    @DrawableRes drawable: Int,
    modifier: Modifier = Modifier,
    labels: List<IllustrationLabel> = emptyList(),
) {
    val painter = painterResource(drawable)
    val shadow = SimplifyTheme.shadows.illustration
    val measurer = rememberTextMeasurer()
    val c = SimplifyTheme.colors
    val font = SimplifyTheme.type.sectionTitle.fontFamily
    val viewportWidth = painter.intrinsicSize.width
    Box(modifier.clearAndSetSemantics { }) {
        Image(painter, null, Modifier.offset(shadow.offset, shadow.offset), colorFilter = ColorFilter.tint(shadow.color))
        Image(
            painter, null,
            Modifier.drawWithContent {
                drawContent()
                if (labels.isEmpty()) return@drawWithContent
                // The painter is drawn at its intrinsic dp size; viewBox units map 1:1 to dp.
                val unit = size.width / (viewportWidth / density)
                labels.forEach { l ->
                    val layout = measurer.measure(
                        l.text,
                        TextStyle(fontFamily = font, fontSize = (l.size * unit / density / fontScale).sp, color = if (l.onDark) c.onHeader else c.heading),
                    )
                    drawText(layout, topLeft = Offset(l.x * unit - layout.size.width / 2f, l.y * unit - layout.firstBaseline))
                }
            },
        )
    }
}

/**
 * Reading statement: teh tarik being pulled from cup to glass. The foam runs down the
 * stream (the design's `pour` animation); still when animations are off.
 */
@Composable
fun TehTarikIllustration(modifier: Modifier = Modifier) {
    val back = painterResource(R.drawable.illus_teh_tarik_back)
    val front = painterResource(R.drawable.illus_teh_tarik_front)
    val shadow = SimplifyTheme.shadows.illustration
    val foam = SimplifyTheme.colors.illustrationFoam
    val reduced = SimplifyTheme.motion.reduced
    val phase by if (reduced) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "pour").animateFloat(
            initialValue = 0f, targetValue = 24f,
            animationSpec = infiniteRepeatable(tween(Motion.POUR_LOOP, easing = LinearEasing), RepeatMode.Restart),
            label = "pourPhase",
        )
    }
    val stream = remember { PathParser().parsePathString("M67 53C84 66 124 44 136 84").toPath() }

    Box(modifier.clearAndSetSemantics { }) {
        listOf(back, front).forEach {
            Image(it, null, Modifier.offset(shadow.offset, shadow.offset), colorFilter = ColorFilter.tint(shadow.color))
        }
        Image(
            back, null,
            Modifier.drawWithContent {
                drawContent()
                val s = size.width / 200f // viewBox is 200 wide
                scale(s, s, pivot = Offset.Zero) {
                    drawPath(
                        stream, foam,
                        style = Stroke(
                            width = 2f, cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f), phase),
                        ),
                    )
                }
            },
        )
        Image(front, null)
    }
}

/** Round "?" help button (26dp ring in a 44dp target). Icon-style: no shadow. */
@Composable
fun HelpButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    Box(
        modifier
            .size(SimplifyTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .border(SimplifyTheme.sizes.border, c.heading, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("?", style = SimplifyTheme.type.sectionTitle.copy(fontSize = 14.sp), color = c.heading, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}
