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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import com.simplify.app.ui.motion.Motion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.simplify.app.R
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
    scrollState: ScrollState = rememberScrollState(),
    toast: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    StatusBarIcons(light = statusBarOnGreen)
    ScrollToTopOnRequest { if (it) scrollState.animateScrollTo(0, tween(Motion.SCROLL_TO_TOP, easing = Motion.easing)) else scrollState.scrollTo(0) }
    val colors = SimplifyTheme.colors
    CompositionLocalProvider(LocalContentScrolled provides { scrollState.value > 0 }) {
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = { ToastHost(toast) },
        containerColor = colors.background,
        contentColor = colors.text,
    ) { inner ->
        ScrollingBody(inner, scrollState, content)
    }
    }
}

/**
 * [ScreenScaffold] for long lists (Spending): same insets and clipping, but the body is
 * a LazyColumn so only the rows on screen are composed.
 */
@Composable
fun LazyScreenScaffold(
    modifier: Modifier = Modifier,
    statusBarOnGreen: Boolean = false,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    toast: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    StatusBarIcons(light = statusBarOnGreen)
    ScrollToTopOnRequest { if (it) listState.animateScrollToItem(0) else listState.scrollToItem(0) }
    val colors = SimplifyTheme.colors
    CompositionLocalProvider(LocalContentScrolled provides { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }) {
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = { ToastHost(toast) },
        containerColor = colors.background,
        contentColor = colors.text,
    ) { inner ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(top = inner.calculateTopPadding())
                .consumeWindowInsets(inner),
            state = listState,
            contentPadding = PaddingValues(
                start = SimplifyTheme.spacing.screenGutter,
                end = SimplifyTheme.spacing.screenGutter,
                bottom = inner.calculateBottomPadding() + SimplifyTheme.spacing.xl,
            ),
            content = content,
        )
    }
    }
}

/**
 * "Scroll to the top" requests for the screen on show: the bottom bar sends one when the
 * current tab is tapped again. Each tab's root screen gets its own flow (NavGraph).
 */
val LocalScrollToTop = staticCompositionLocalOf<Flow<Unit>> { emptyFlow() }

/** Whether the screen's content is scrolled away from the top (BrandTopBar shows its shadow). */
val LocalContentScrolled = compositionLocalOf<() -> Boolean> { { false } }

/** Runs [scroll] (animated = true unless reduced motion) on each request. */
@Composable
private fun ScrollToTopOnRequest(scroll: suspend (animated: Boolean) -> Unit) {
    val requests = LocalScrollToTop.current
    val reduced = SimplifyTheme.motion.reduced
    val latest by rememberUpdatedState(scroll)
    LaunchedEffect(requests, reduced) { requests.collect { latest(!reduced) } }
}

/** Toasts float 16dp in from the sides, just above the bottom bar. */
@Composable
private fun ToastHost(toast: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = SimplifyTheme.spacing.screenGutter, vertical = SimplifyTheme.spacing.xs)) { toast() }
}

@Composable
private fun ScrollingBody(inner: PaddingValues, scrollState: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = inner.calculateTopPadding())   // outside the scroll: clips below status bar
            .consumeWindowInsets(inner)
            .verticalScroll(scrollState)
            .padding(bottom = inner.calculateBottomPadding()) // inside the scroll
            .padding(horizontal = SimplifyTheme.spacing.screenGutter),
        content = content,
    )
}

/**
 * Green brand bar (Summary-style): SIMPLIFY on the left, [trailing] on the right,
 * checker strip underneath. The green runs up behind the status bar.
 * [trailing] gets only the width left after the wordmark and a 12dp gap; put
 * text there as [BrandMeta] so it shrinks instead of touching the logo.
 * Opaque and drawn above the scrolling body, so nothing shows through the strip.
 */
@Composable
fun BrandTopBar(modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val colors = SimplifyTheme.colors
    val spacing = SimplifyTheme.spacing
    // Once the content scrolls, a thin hard shadow fades in under the checker strip.
    val scrolledNow = LocalContentScrolled.current
    val scrolled by remember(scrolledNow) { derivedStateOf(scrolledNow) }
    val shadowAlpha by animateFloatAsState(if (scrolled) 1f else 0f, SimplifyTheme.motion.standard(), label = "stripShadow")
    val shadowColor = SimplifyTheme.shadows.small.color
    val shadowHeight = Motion.SCROLL_SHADOW
    Column(
        modifier
            .fillMaxWidth()
            .zIndex(1f)
            .drawWithContent {
                drawContent()
                if (shadowAlpha > 0f) {
                    drawRect(shadowColor, Offset(0f, size.height), Size(size.width, shadowHeight.toPx()), alpha = shadowAlpha)
                }
            }
            .background(colors.background),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.header)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = spacing.screenGutter, end = spacing.screenGutter, top = spacing.xl, bottom = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            Text(
                stringResource(R.string.brand_wordmark),
                style = SimplifyTheme.type.wordmark,
                color = colors.onHeader,
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { trailing() }
        }
        CheckerStrip()
    }
}

/** One line of mono text for [BrandTopBar]; steps down in size (to 9sp) rather than wrap or overlap. */
@Composable
fun BrandMeta(text: String, modifier: Modifier = Modifier) {
    val style = SimplifyTheme.type.amountSmall
    BasicText(
        text,
        modifier = modifier,
        style = style.copy(color = SimplifyTheme.colors.onHeader),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

/** Welcome header: big centred wordmark, kicker line, checker strip. */
@Composable
fun BrandHero(modifier: Modifier = Modifier) {
    val colors = SimplifyTheme.colors
    Column(modifier.fillMaxWidth().zIndex(1f).background(colors.background)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.header)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(R.string.brand_wordmark),
                style = SimplifyTheme.type.wordmarkHero,
                color = colors.onHeader,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.brand_kicker), style = SimplifyTheme.type.kicker, color = colors.onHeader, textAlign = TextAlign.Center)
        }
        CheckerStrip()
    }
}

/**
 * Cream screen header: optional back button, slab title, optional mono subtitle,
 * trailing actions, tan dashed rule underneath. Sits behind the status bar (dark icons).
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = SimplifyTheme.colors
    val spacing = SimplifyTheme.spacing
    Column(modifier.fillMaxWidth().zIndex(1f).background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            Modifier.fillMaxWidth().padding(start = spacing.screenGutter, end = spacing.screenGutter, top = spacing.xl, bottom = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            if (onBack != null) BackButton(onBack)
            Column(Modifier.weight(1f)) {
                Text(title, style = SimplifyTheme.type.screenTitle, color = colors.heading, modifier = Modifier.semantics { heading() })
                if (subtitle != null) {
                    Text(subtitle, style = SimplifyTheme.type.meta, color = colors.textSecondary, modifier = Modifier.padding(top = 3.dp))
                }
            }
            actions()
        }
        DashedDivider()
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
