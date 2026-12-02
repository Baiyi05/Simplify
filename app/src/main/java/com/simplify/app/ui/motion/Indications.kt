package com.simplify.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * No Material ripple anywhere. Two replacements:
 *  - SunkenFlash (app-wide LocalIndication): list rows and links flash to the sunken colour.
 *  - PressScale: icon-only buttons shrink to 0.9 and spring back.
 * Hard-shadow buttons and chips use neither: they sink 2dp (pressableHardShadow).
 *
 * Both hold the pressed look at least Motion.HOLD_AFTER_RELEASE after a quick tap, so a
 * tap inside a scrolling list (where the press is reported late) still shows.
 */

/** Shared press tracking: [onPress] on press, [onRelease] at least the hold time after it. */
private abstract class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var job: Job? = null
    private var pressedAt = 0L

    abstract suspend fun onPress()
    abstract suspend fun onRelease()

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { i: Interaction ->
                when (i) {
                    is PressInteraction.Press -> {
                        pressedAt = System.currentTimeMillis()
                        job?.cancel()
                        job = coroutineScope.launch { onPress() }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        job?.cancel()
                        job = coroutineScope.launch {
                            val wait = Motion.HOLD_AFTER_RELEASE - (System.currentTimeMillis() - pressedAt)
                            if (wait > 0) delay(wait)
                            onRelease()
                        }
                    }
                }
            }
        }
    }
}

/** List rows and links: the background flashes to [color] while pressed. Snaps when [reduced]. */
data class SunkenFlash(val color: Color, val reduced: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, color, reduced)

    private class Node(source: InteractionSource, val color: Color, val reduced: Boolean) : PressNode(source) {
        private val alpha = Animatable(0f)

        override suspend fun onPress() = if (reduced) alpha.snapTo(1f) else alpha.animateTo(1f, tween(Motion.FLASH_IN)).let { }
        override suspend fun onRelease() = if (reduced) alpha.snapTo(0f) else alpha.animateTo(0f, tween(Motion.FLASH_OUT, easing = Motion.easing)).let { }

        override fun ContentDrawScope.draw() {
            if (alpha.value > 0f) drawRect(color, alpha = alpha.value)
            drawContent()
        }
    }
}

/** Icon-only buttons (back arrow, gear, close): scale to 0.9 while pressed, spring back. */
data class PressScale(val reduced: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, reduced)

    private class Node(source: InteractionSource, val reduced: Boolean) : PressNode(source) {
        private val scale = Animatable(1f)

        override suspend fun onPress() =
            if (reduced) scale.snapTo(Motion.ICON_PRESS_SCALE) else scale.animateTo(Motion.ICON_PRESS_SCALE, Motion.iconPressIn).let { }
        override suspend fun onRelease() = if (reduced) scale.snapTo(1f) else scale.animateTo(1f, Motion.iconSpringBack).let { }

        override fun ContentDrawScope.draw() {
            val s = scale.value
            if (s == 1f) drawContent() else scale(s) { this@draw.drawContent() }
        }
    }
}
