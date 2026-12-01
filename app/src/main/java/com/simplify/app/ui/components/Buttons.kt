package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.ui.theme.HardShadow
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.hardShadow

/**
 * Every bordered or filled button in the design.
 *
 * | kind              | look                                   | shadow        |
 * |-------------------|----------------------------------------|---------------|
 * | Primary           | green fill, cream UPPERCASE, 50dp      | 4dp ink       |
 * | Secondary         | paper fill, green border + text, 44dp  | 2dp green     |
 * | Chip              | sand fill, green border, ink text      | 2dp green     |
 * | Ink               | ink fill, white text ("Yes, always")   | 2dp green     |
 * | Destructive       | paper fill, dark-red border + text     | 2dp dark red  |
 * | DestructiveFilled | dark-red fill, white text ("Delete")   | 2dp ink       |
 *
 * Pressed: shadow gone, button moves 2dp. Disabled: sand fill, dashed grey border, no shadow.
 */
enum class ButtonKind { Primary, Secondary, Chip, Ink, Destructive, DestructiveFilled }

private data class ButtonLook(
    val fill: Color,
    val content: Color,
    val border: Color?,
    val shadow: HardShadow,
    val text: TextStyle,
    val uppercase: Boolean,
    val height: Dp,
    val padding: PaddingValues,
)

@Composable
private fun lookFor(kind: ButtonKind): ButtonLook {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val sh = SimplifyTheme.shadows
    val sz = SimplifyTheme.sizes
    val std = PaddingValues(horizontal = 14.dp)
    val chip = PaddingValues(start = 12.dp, end = 16.dp)
    return when (kind) {
        ButtonKind.Primary -> ButtonLook(c.primary, c.onPrimary, null, sh.large, t.buttonPrimary, true, sz.buttonPrimary, PaddingValues(horizontal = 20.dp))
        ButtonKind.Secondary -> ButtonLook(c.secondary, c.onSecondary, c.border, sh.small, t.buttonSecondary, false, sz.buttonSecondary, std)
        ButtonKind.Chip -> ButtonLook(c.chip, c.onChip, c.border, sh.small, t.buttonChip, false, sz.buttonSecondary, chip)
        ButtonKind.Ink -> ButtonLook(c.text, c.onDestructive, null, sh.small, t.buttonChip, false, sz.buttonSecondary, chip)
        ButtonKind.Destructive -> ButtonLook(c.surface, c.destructive, c.destructive, sh.destructive, t.buttonStrong, false, sz.listRowMin, std)
        ButtonKind.DestructiveFilled -> ButtonLook(c.destructive, c.onDestructive, null, sh.smallInk, t.buttonChip, false, sz.buttonSecondary, PaddingValues(start = 14.dp, end = 18.dp))
    }
}

@Composable
fun HardShadowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Secondary,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    height: Dp? = null,
) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val look = lookFor(kind)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val content = if (enabled) look.content else c.textSecondary

    val surface = if (enabled) {
        Modifier
            .hardShadow(look.shadow, pressed = pressed, pressOffset = SimplifyTheme.shadows.pressOffset)
            .background(look.fill)
            .then(if (look.border != null) Modifier.border(sz.border, look.border) else Modifier)
    } else {
        Modifier.background(c.surfaceSunken).dashedBorder(sz.border, c.textSecondary)
    }

    Row(
        modifier
            .height(height ?: look.height)
            .then(surface)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(look.padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(sz.icon), tint = content)
        Text(
            if (look.uppercase) text.uppercase() else text,
            style = look.text, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null, height: Dp? = null) =
    HardShadowButton(text, onClick, modifier, ButtonKind.Primary, enabled, icon, height)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null, height: Dp? = null) =
    HardShadowButton(text, onClick, modifier, ButtonKind.Secondary, enabled, icon, height)

@Composable
fun ChipButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null) =
    HardShadowButton(text, onClick, modifier, ButtonKind.Chip, enabled, icon)

/** Square 44dp outlined back button — bordered, so it gets the hard shadow. */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .size(sz.touchTarget)
            .hardShadow(SimplifyTheme.shadows.small, pressed = pressed, pressOffset = SimplifyTheme.shadows.pressOffset)
            .background(c.background)
            .border(sz.border, c.border)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back), Modifier.size(sz.icon), tint = c.border)
    }
}

/** Icon-only button (gear, close, ?). No border, no shadow. */
@Composable
fun PlainIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = SimplifyTheme.colors.heading,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier
            .size(SimplifyTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription, Modifier.size(iconSize), tint = tint)
    }
}

/** Text-only action ("See payments ›", "Show 7 more", "Change category"). No border, no shadow. */
@Composable
fun TextLinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = SimplifyTheme.colors.text,
    chevron: Boolean = false,
) {
    Row(
        modifier
            .defaultMinSize(minHeight = SimplifyTheme.sizes.touchTarget)
            .heightIn(min = SimplifyTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text, style = SimplifyTheme.type.buttonChip, color = color)
        if (chevron) Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp), tint = color)
    }
}
