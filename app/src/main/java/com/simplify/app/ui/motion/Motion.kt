package com.simplify.app.ui.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * Every duration, easing, spring and haptic in the app. Screens and components never
 * write their own numbers: they read [Motion] (constants) or [SimplifyMotion]
 * (`SimplifyTheme.motion`, which knows about reduced motion).
 *
 * Reduced motion (Developer options › Animator scale off, or Accessibility › Remove
 * animations): every spec snaps, transitions are None, and things show their end state.
 */
object Motion {
    // --- Easing ---
    /** Design easing: cubic-bezier(0.16, 1, 0.3, 1) — quick out, soft landing. */
    val easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    /** For things leaving: gentle start, quick finish. */
    val exitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    // --- Durations (ms) ---
    const val SHORT = 200
    const val MEDIUM = 320
    /** Hard-shadow press: the 2dp sink and shadow fade. */
    const val PRESS = 80
    /** How long a pressed look stays after a quick tap is released (buttons, chips, rows, icons). */
    const val HOLD_AFTER_RELEASE = 120L
    /** Row / link flash to the sunken colour. */
    const val FLASH_IN = 40
    const val FLASH_OUT = 160
    /** Tab switch: quick fade + rise. */
    const val TAB = 150
    val TAB_RISE = 8.dp
    /** Detail screens slide in from the right. */
    const val DETAIL = 280
    /** What the screen under a detail screen fades to while it is covered. */
    const val UNDER_DETAIL_ALPHA = 0.6f
    /** Tap the current tab: scroll to the top. */
    const val SCROLL_TO_TOP = 360

    // --- Loops and waits ---
    /** Reading statement: pauses so each finished step is seen, and the percent tick while the AI works. */
    const val READ_STEP_LONG = 400L
    const val READ_STEP = 350L
    const val READ_STEP_SHORT = 300L
    const val READ_PERCENT_TICK = 120L
    /** Teh tarik pour (Reading statement): one dash cycle. */
    const val POUR_LOOP = 700
    /** Kopi steam rising (Ask AI waiting). */
    const val STEAM_LOOP = 2400
    /** Ask AI waiting bar creeps to 90 % over about the usual answer time. */
    const val AI_WAIT = 1800

    // --- Summary receipt "prints" (first open, month change) ---
    /** The receipt card slides down from under the header, like paper out of a till. */
    const val PRINT = 250
    /** Big amounts count up from 0; budget bars grow from 0. */
    const val COUNT_UP = 400

    // --- Stamp thump (budget state really changed) ---
    const val STAMP_FROM_SCALE = 1.4f
    /** Extra tilt (degrees) it lands with, settling back to its resting angle. */
    const val STAMP_TILT = 9f
    const val STAMP_LAND = 220
    /** Lands fast and hard: a sharp ease-in. */
    val stampLandEasing = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)
    val stampSettle: AnimationSpec<Float> = spring(dampingRatio = 0.45f, stiffness = 700f)
    const val STAMP_SHAKE = 200
    val STAMP_SHAKE_DISTANCE = 3.dp

    // --- Spending rows stagger in (first load only) ---
    const val STAGGER_STEP = 35
    /** Rows after this many all start together. */
    const val STAGGER_MAX_ROWS = 10
    const val STAGGER_ROW = 220
    val STAGGER_RISE = 10.dp
    /** Rows composed after this (scrolling later) appear without animation. */
    const val STAGGER_WINDOW = 700L

    // --- Toasts pop up above the bottom bar ---
    val TOAST_RISE = 24.dp
    const val TOAST_FROM_SCALE = 0.92f
    val toastPop: AnimationSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 500f)

    // --- Thin hard shadow under the checker strip once content scrolls ---
    val SCROLL_SHADOW = 3.dp

    // --- Press feedback ---
    /** Icon-only buttons shrink to this while pressed, then spring back. */
    const val ICON_PRESS_SCALE = 0.9f
    val iconPressIn: AnimationSpec<Float> = tween(PRESS, easing = easing)
    val iconSpringBack: AnimationSpec<Float> = spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)

    // --- Bottom bar ---
    /** The newly selected tab's icon pops to this scale and bounces back. */
    const val NAV_BOUNCE_SCALE = 1.18f
    val navBounce: AnimationSpec<Float> = spring(dampingRatio = 0.35f, stiffness = 600f)
    /** The mustard dot sliding to the new tab. */
    val navDot: AnimationSpec<Float> = spring(dampingRatio = 0.75f, stiffness = 500f)
}

/**
 * Motion that respects reduced motion: `SimplifyTheme.motion`. When [reduced] is true every
 * spec snaps and every transition is None, so the end state shows at once.
 */
@Immutable
data class SimplifyMotion(val reduced: Boolean) {
    val easing get() = Motion.easing
    val short get() = Motion.SHORT
    val medium get() = Motion.MEDIUM

    fun <T> standard(durationMs: Int = Motion.SHORT): AnimationSpec<T> =
        if (reduced) snap() else tween(durationMs, easing = Motion.easing)

    fun <T> spec(spec: AnimationSpec<T>): AnimationSpec<T> = if (reduced) snap() else spec

    // --- Screen transitions (NavHost) ---

    /** Tab switch in: fade + 8dp rise. No sideways slide. */
    fun tabEnter(density: Density): EnterTransition = if (reduced) EnterTransition.None else
        fadeIn(tween(Motion.TAB, easing = Motion.easing)) +
            slideInVertically(tween(Motion.TAB, easing = Motion.easing)) { with(density) { Motion.TAB_RISE.roundToPx() } }

    fun tabExit(): ExitTransition = if (reduced) ExitTransition.None else fadeOut(tween(Motion.TAB * 2 / 3, easing = Motion.exitEasing))

    /** Detail screen in: from the right, with fade. */
    fun detailEnter(): EnterTransition = if (reduced) EnterTransition.None else
        slideInHorizontally(tween(Motion.DETAIL, easing = Motion.easing)) { it } + fadeIn(tween(Motion.DETAIL / 2))

    /** Back from a detail screen: the reverse. */
    fun detailExit(): ExitTransition = if (reduced) ExitTransition.None else
        slideOutHorizontally(tween(Motion.DETAIL, easing = Motion.easing)) { it } + fadeOut(tween(Motion.DETAIL, easing = Motion.exitEasing))

    /** The bottom bar slides away under detail screens and back up after. */
    fun barEnter(): EnterTransition = if (reduced) EnterTransition.None else
        slideInVertically(tween(Motion.DETAIL, easing = Motion.easing)) { it }

    fun barExit(): ExitTransition = if (reduced) ExitTransition.None else
        slideOutVertically(tween(Motion.DETAIL, easing = Motion.easing)) { it }

    /** The screen under a detail screen dims while covered, and comes back on Back. */
    fun underDetailExit(): ExitTransition = if (reduced) ExitTransition.None else
        fadeOut(tween(Motion.DETAIL, easing = Motion.easing), targetAlpha = Motion.UNDER_DETAIL_ALPHA)

    fun underDetailEnter(): EnterTransition = if (reduced) EnterTransition.None else
        fadeIn(tween(Motion.DETAIL, easing = Motion.easing), initialAlpha = Motion.UNDER_DETAIL_ALPHA)
}

/**
 * Light haptic ticks: primary buttons, toggles, chip selection; a firmer one when the stamp lands.
 * Haptics follow the phone's own touch-feedback setting, not reduced motion.
 */
class Haptics(private val feedback: HapticFeedback) {
    /** Primary buttons, chip selection, tabs. */
    fun tick() = feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** Toggles: a different feel for on and off. */
    fun toggle(on: Boolean) = feedback.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /** The Summary stamp landing after the budget state changed. */
    fun thump() = feedback.performHapticFeedback(HapticFeedbackType.Confirm)
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { Haptics(feedback) }
}
