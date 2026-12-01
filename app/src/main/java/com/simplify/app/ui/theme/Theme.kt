package com.simplify.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Motion tokens. When the user has turned animations off (Developer options or
 * Accessibility › Remove animations), [reduced] is true and every spec snaps.
 */
@Immutable
data class SimplifyMotion(val reduced: Boolean) {
    /** Design easing: cubic-bezier(0.16, 1, 0.3, 1) — quick out, soft landing. */
    val easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val short = 200
    val medium = 320

    fun <T> standard(durationMs: Int = short): AnimationSpec<T> =
        if (reduced) snap() else tween(durationMs, easing = easing)
}

private val LocalColors = staticCompositionLocalOf { SimplifyColors() }
private val LocalTypography = staticCompositionLocalOf { SimplifyTypography() }
private val LocalShapes = staticCompositionLocalOf { SimplifyShapes() }
private val LocalSpacing = staticCompositionLocalOf { SimplifySpacing() }
private val LocalSizes = staticCompositionLocalOf { SimplifySizes() }
private val LocalShadows = staticCompositionLocalOf { SimplifyColors().shadows() }
private val LocalMotion = staticCompositionLocalOf { SimplifyMotion(reduced = false) }

/** Entry point for every design token: `SimplifyTheme.colors.primary`, `SimplifyTheme.type.label` … */
object SimplifyTheme {
    val colors: SimplifyColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: SimplifyTypography @Composable @ReadOnlyComposable get() = LocalTypography.current
    val shapes: SimplifyShapes @Composable @ReadOnlyComposable get() = LocalShapes.current
    val spacing: SimplifySpacing @Composable @ReadOnlyComposable get() = LocalSpacing.current
    val sizes: SimplifySizes @Composable @ReadOnlyComposable get() = LocalSizes.current
    val shadows: SimplifyShadows @Composable @ReadOnlyComposable get() = LocalShadows.current
    val motion: SimplifyMotion @Composable @ReadOnlyComposable get() = LocalMotion.current
}

/**
 * Simplify is light-only: the receipt-paper look has no dark variant in the design,
 * and dynamic (wallpaper) colour is off so the brand palette always shows.
 */
@Composable
fun SimplifyTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val colors = remember { SimplifyColors() }
    val typography = remember { SimplifyTypography() }
    val sizes = remember { SimplifySizes() }

    val materialColors = lightColorScheme(
        primary = colors.primary,
        onPrimary = colors.onPrimary,
        secondary = colors.accent,
        onSecondary = colors.onAccent,
        tertiary = colors.chip,
        onTertiary = colors.onChip,
        background = colors.background,
        onBackground = colors.text,
        surface = colors.surface,
        onSurface = colors.text,
        surfaceVariant = colors.surfaceSunken,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainer = colors.surface,
        surfaceContainerLow = colors.surface,
        surfaceContainerHigh = colors.surface,
        outline = colors.border,
        outlineVariant = colors.divider,
        error = colors.warning,
        onError = colors.onWarning,
        scrim = colors.text.copy(alpha = 0.5f),
    )

    CompositionLocalProvider(
        LocalColors provides colors,
        LocalTypography provides typography,
        LocalShapes provides remember { SimplifyShapes() },
        LocalSpacing provides remember { SimplifySpacing() },
        LocalSizes provides sizes,
        LocalShadows provides remember(colors) { colors.shadows() },
        LocalMotion provides SimplifyMotion(reducedMotion),
        LocalMinimumInteractiveComponentSize provides sizes.touchTarget,
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = remember(typography) { typography.toMaterial() },
            shapes = MaterialShapes,
            content = content,
        )
    }
}
