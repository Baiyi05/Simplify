package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.ui.theme.SimplifyTheme

/** Your question: green block on the right, up to 80% wide. Square, no shadow (dark green surface). */
@Composable
fun UserBubble(text: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text,
            style = SimplifyTheme.type.body.copy(lineHeight = SimplifyTheme.type.bodySmall.lineHeight),
            color = SimplifyTheme.colors.onPrimary,
            modifier = Modifier
                .widthIn(max = maxWidth * 0.8f)
                .background(SimplifyTheme.colors.primary)
                .padding(horizontal = SimplifyTheme.spacing.xl, vertical = 9.dp),
        )
    }
}

/** Mustard highlight for key numbers inside AI answers. */
@Composable
fun highlightStyle(): SpanStyle = SpanStyle(background = SimplifyTheme.colors.highlight, fontWeight = FontWeight.Bold)

/**
 * Simplify AI's answer: a receipt with "SIMPLIFY AI ····· 09:41" across the top.
 * Flat, like the design — the receipt shadow is only for the big receipt cards.
 */
@Composable
fun AiAnswerCard(time: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val t = SimplifyTheme.type
    ReceiptCard(
        modifier,
        shadow = false,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 22.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = SimplifyTheme.spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.ai_answer_header),
                style = t.amountSmall.copy(fontWeight = FontWeight.Bold),
                color = SimplifyTheme.colors.heading,
            )
            Text(time, style = t.amountSmall, color = SimplifyTheme.colors.textSecondary)
        }
        DashedDivider(tone = DividerTone.Ink)
        Column(Modifier.padding(top = SimplifyTheme.spacing.md), content = content)
    }
}

/**
 * Answer text: `**…**` becomes bold, and [highlight] (a key number) gets the mustard
 * marker and bold, as in the design.
 */
@Composable
fun aiAnswerText(text: String, highlight: String?): AnnotatedString {
    val marker = highlightStyle()
    return buildAnnotatedString {
        val parts = text.split("**")
        parts.forEachIndexed { i, part ->
            val start = length
            if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
            if (highlight != null) {
                val at = part.indexOf(highlight)
                if (at >= 0) addStyle(marker, start + at, start + at + highlight.length)
            }
        }
    }
}
