package com.simplify.app.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import com.simplify.app.ui.motion.SimplifyMotion
import com.simplify.app.ui.motion.SunkenFlash
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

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
@OptIn(ExperimentalMaterial3Api::class)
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
        ) {
            // No Material ripple anywhere: rows and links flash to the sunken colour instead
            // (ui/motion). Set inside MaterialTheme, which would otherwise provide the ripple.
            CompositionLocalProvider(
                LocalIndication provides remember(reducedMotion) { SunkenFlash(colors.surfaceSunken, reducedMotion) },
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}
