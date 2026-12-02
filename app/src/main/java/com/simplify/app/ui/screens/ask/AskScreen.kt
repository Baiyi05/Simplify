package com.simplify.app.ui.screens.ask

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.AiAnswerCard
import com.simplify.app.ui.components.AiWaitingCard
import com.simplify.app.ui.components.AnswerTable
import com.simplify.app.ui.components.ChatComposer
import com.simplify.app.ui.components.LazyScreenScaffold
import com.simplify.app.ui.components.OneLineText
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.TextLinkButton
import com.simplify.app.ui.components.UserBubble
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.aiAnswerText
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.components.NoteBox
import com.simplify.app.ui.theme.SimplifyTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskRoute(
    openLastWeek: () -> Unit,
    openSpending: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: AskViewModel = viewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val list = rememberLazyListState()
    val reduced = SimplifyTheme.motion.reduced

    // Questions sent from other screens arrive once (one-shot), while this tab is shown.
    LaunchedEffect(viewModel) { AskRequests.events.flow.collect { viewModel.send(it) } }
    // Keep the newest message in view, down to its last line (also when an answer
    // replaces the waiting card).
    LaunchedEffect(s.items.lastOrNull()?.key) {
        val last = s.items.lastIndex
        if (last < 0) return@LaunchedEffect
        if (reduced) list.scrollToItem(last, Int.MAX_VALUE) else list.animateScrollToItem(last, Int.MAX_VALUE)
    }

    val suggestions = listOf(
        stringResource(R.string.ask_chip_october) to stringResource(R.string.ask_q_october),
        stringResource(R.string.ask_chip_toll) to stringResource(R.string.ask_q_toll),
        stringResource(R.string.ask_chip_saving) to stringResource(R.string.ask_q_saving),
    )

    LazyScreenScaffold(
        topBar = {
            ScreenHeader(stringResource(R.string.ask_title)) {
                SecondaryButton(stringResource(R.string.ask_last_week), openLastWeek)
            }
        },
        bottomBar = {
            // The composer rides above the keyboard; the tab bar steps aside while typing.
            Column(Modifier.imePadding()) {
                ChatComposer(
                    text = s.input,
                    onText = viewModel::onInput,
                    onSend = viewModel::sendTyped,
                    sendLabel = stringResource(R.string.ask_send),
                    placeholder = stringResource(R.string.ask_placeholder),
                    suggestions = suggestions.map { it.first },
                    onSuggestion = { label -> viewModel.send(suggestions.first { it.first == label }.second) },
                    suggestionsLabel = stringResource(R.string.ask_suggestions),
                    enabled = !s.busy,
                )
                if (!WindowInsets.isImeVisible) bottomBar()
            }
        },
        listState = list,
    ) {
        items(s.items, key = { it.key }) { item ->
            Box(Modifier.fillMaxWidth().padding(top = if (item is ChatItem.Stamp) 14.dp else 10.dp)) {
                when (item) {
                    is ChatItem.Intro -> NoteBox(Modifier.fillMaxWidth()) {
                        Text(
                            boldLead(
                                stringResource(R.string.ask_intro_lead),
                                stringResource(if (s.hasPayments) R.string.ask_intro_rest else R.string.ask_intro_empty_rest),
                            ),
                            style = t.body, color = c.text,
                        )
                    }
                    is ChatItem.Stamp -> Text(
                        item.text, style = t.amountSmall.copy(fontWeight = t.meta.fontWeight), color = c.textSecondary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    is ChatItem.Question -> UserBubble(item.text)
                    is ChatItem.Answer -> AiAnswerCard(item.time) {
                        Text(aiAnswerText(item.text, item.highlight), style = t.body.copy(lineHeight = t.bodySmall.lineHeight), color = c.text)
                        if (item.table.isNotEmpty()) AnswerTable(item.table)
                        // One line when it fits (design); on narrow phones the link drops below.
                        FlowRow(
                            Modifier.fillMaxWidth().padding(top = if (item.table.isEmpty()) 8.dp else 0.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            OneLineText(
                                stringResource(R.string.ask_based_on, item.basedOn, item.monthName),
                                t.amountSmall.copy(fontWeight = t.meta.fontWeight), c.textSecondary,
                            )
                            TextLinkButton(stringResource(R.string.ask_see_payments), openSpending, chevron = true)
                        }
                    }
                    is ChatItem.Waiting -> AiWaitingCard(
                        stringResource(R.string.ask_waiting_header, item.time),
                        stringResource(R.string.ask_waiting, item.payments),
                    )
                    is ChatItem.Failed -> WarningCallout(
                        boldLead(stringResource(R.string.ask_error_lead), stringResource(R.string.ask_error_rest)),
                        Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        actionLabel = stringResource(R.string.ask_retry),
                        onAction = { viewModel.retry(item.key) },
                    )
                }
            }
        }
    }
}
