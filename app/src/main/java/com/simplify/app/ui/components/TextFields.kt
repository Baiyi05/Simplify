package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simplify.app.R
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Text input with an UPPERCASE mono label above it.
 *
 * Border: 1dp tan (quiet), 1dp ink when [emphasis] (fields being edited inline),
 * 2dp green when focused, 2dp red with a message when [error] is set. No shadow.
 * [hint] is a quiet line under the field (replaced by the error when there is one).
 * The caret is red, as in the design.
 */
@Composable
fun SimplifyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    emphasis: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    inputModifier: Modifier = Modifier,
    /** Shown right of the label, e.g. a red REQUIRED tag. */
    labelTag: (@Composable () -> Unit)? = null,
) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val t = SimplifyTheme.type
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val (borderWidth, borderColor) = when {
        error != null -> sz.borderHeavy to c.warning
        focused -> sz.borderHeavy to c.focus
        emphasis -> sz.hairline to c.borderStrong
        else -> sz.hairline to c.inputBorder
    }
    val textStyle = (if (singleLine) t.body else t.body.copy(fontSize = t.currency.fontSize, lineHeight = t.bodySmall.lineHeight))
        .copy(color = c.text)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.xs)) {
        if (label != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.sm),
            ) {
                // With a tag beside it, the label steps down in size so the tag is never cut off.
                BasicText(
                    label.uppercase(),
                    Modifier.weight(1f),
                    style = t.label.copy(color = c.textSecondary),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = if (labelTag != null) TextAutoSize.StepBased(9.sp, t.label.fontSize, 0.5.sp) else null,
                )
                labelTag?.invoke()
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!singleLine && !SimplifyTheme.motion.reduced) Modifier.animateContentSize() else Modifier)
                .then(inputModifier)
                .semantics {
                    if (label != null) contentDescription = label
                    if (error != null) error(error)
                },
            textStyle = textStyle,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = source,
            cursorBrush = SolidColor(c.caret),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = sz.touchTarget)
                        .background(c.surface)
                        .border(borderWidth, borderColor)
                        .padding(horizontal = SimplifyTheme.spacing.xl, vertical = if (singleLine) 0.dp else 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = textStyle, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        if (error != null) {
            Text(error.uppercase(), style = t.amountSmall, color = c.warning)
        } else if (hint != null) {
            Text(hint, style = t.bodySmall, color = c.textSecondary)
        }
    }
}

/** Search box with a leading magnifier (Spending). */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val textStyle = SimplifyTheme.type.body.copy(color = c.text)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        textStyle = textStyle,
        singleLine = true,
        interactionSource = source,
        cursorBrush = SolidColor(c.caret),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = sz.touchTarget)
                    .background(c.surface)
                    .border(if (focused) sz.borderHeavy else sz.hairline, if (focused) c.focus else c.inputBorder)
                    .padding(horizontal = SimplifyTheme.spacing.xl),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.md),
            ) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(sz.icon), tint = c.textSecondary)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = textStyle, color = c.textSecondary)
                    inner()
                }
            }
        },
    )
}
