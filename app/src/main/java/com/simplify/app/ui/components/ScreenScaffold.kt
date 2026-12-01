package com.simplify.app.ui.components

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Every screen's frame. Handles edge-to-edge:
 *  - a green [topBar] paints behind the status bar (it pads itself with [BrandTopBar]);
 *  - the scrolling body is clipped *below* the top bar / status bar, so content never
 *    scrolls under the status-bar icons;
 *  - the bottom inset is padding *inside* the scroll, so the last item clears the nav bar.
 *
 * [statusBarOnGreen]: true when the top bar is green (light status-bar icons),
 * false on cream screens (dark icons).
 */
@Composable
fun ScreenScaffold(
    modifier: Modifier = Modifier,
    statusBarOnGreen: Boolean = false,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    StatusBarIcons(light = statusBarOnGreen)
    val colors = SimplifyTheme.colors
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        containerColor = colors.background,
        contentColor = colors.text,
    ) { inner ->
        ScrollingBody(inner, content)
    }
}

@Composable
private fun ScrollingBody(inner: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = inner.calculateTopPadding())   // outside the scroll: clips below status bar
            .consumeWindowInsets(inner)
            .verticalScroll(rememberScrollState())
            .padding(bottom = inner.calculateBottomPadding()) // inside the scroll
            .padding(horizontal = SimplifyTheme.spacing.screenGutter),
        content = content,
    )
}

/**
 * Green brand bar (Summary-style): SIMPLIFY on the left, [trailing] on the right,
 * checker strip underneath. The green runs up behind the status bar.
 */
@Composable
fun BrandTopBar(modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val colors = SimplifyTheme.colors
    val spacing = SimplifyTheme.spacing
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.header)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = spacing.screenGutter, end = spacing.screenGutter, top = spacing.xl, bottom = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "SIMPLIFY",
                style = SimplifyTheme.type.wordmark,
                color = colors.onHeader,
                modifier = Modifier.semantics { heading() },
            )
            trailing()
        }
        CheckerStrip()
    }
}

@Composable
private fun StatusBarIcons(light: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !light
    }
}
