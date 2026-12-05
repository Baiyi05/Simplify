package com.simplify.app.ui.screens.ask

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import com.simplify.app.ui.components.ReceiptSheet
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.util.Money
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import com.simplify.app.ui.components.PlainIconButton
import com.simplify.app.ui.components.DashedDivider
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
import com.simplify.app.ui.components.TextLinkButton
import com.simplify.app.ui.components.UserBubble
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.aiAnswerText
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.theme.SimplifyTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskRoute(
    openLastWeek: () -> Unit,
    openSpending: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: AskViewModel = viewModel(),
    openPayment: ((Long) -> Unit)? = null,
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val list = rememberLazyListState()
    val reduced = SimplifyTheme.motion.reduced
    var evidence by remember(s.conversationId) { mutableStateOf<Set<Long>?>(null) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var previousConversation by remember { mutableStateOf<String?>(null) }
    var previousQuestion by remember { mutableStateOf<String?>(null) }

    // Questions sent from other screens arrive once (one-shot), while this tab is shown.
    LaunchedEffect(viewModel) { AskRequests.events.flow.collect { viewModel.send(it) } }
    // Keep the newest message in view, down to its last line (also when an answer
    // replaces the waiting card).
    LaunchedEffect(s.conversationId, s.items.lastOrNull()?.key, (s.items.lastOrNull() as? ChatItem.Answer)?.text?.length, s.loadingHistory) {
        if (s.loadingHistory) return@LaunchedEffect
        val question = s.items.filterIsInstance<ChatItem.Question>().lastOrNull()?.key
        val shouldScroll = previousConversation != s.conversationId || previousQuestion != question || !list.canScrollForward
        previousConversation = s.conversationId
        previousQuestion = question
        val last = s.items.lastIndex + (if (s.canLoadEarlier) 1 else 0) + (if (s.historyError != null) 1 else 0)
        if (last < 0) return@LaunchedEffect
        if (shouldScroll) {
            if (reduced) list.scrollToItem(last) else list.animateScrollToItem(last)
        }
    }

    val suggestions = listOf(
        stringResource(R.string.ask_chip_october) to stringResource(R.string.ask_q_october),
        stringResource(R.string.ask_chip_toll) to stringResource(R.string.ask_q_toll),
        stringResource(R.string.ask_chip_saving) to stringResource(R.string.ask_q_saving),
    )

    LazyScreenScaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PlainIconButton(R.drawable.ic_chat_history, "Chat history", { showHistory = true })
                    Text("Simplify AI", style = t.sectionTitle, color = c.heading, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    PlainIconButton(R.drawable.ic_pencil, "New conversation", viewModel::newConversation)
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.conversationTitle, style = t.bodySmall, color = c.textSecondary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                    SecondaryButton(
                        stringResource(R.string.ask_last_week) + " ›",
                        openLastWeek,
                        Modifier.testTag("last-week-button"),
                        height = 44.dp,
                    )
                }
                DashedDivider()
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
                    enabled = !s.loadingHistory,
                    pending = s.busy,
                    onStop = viewModel::stop,
                )
                if (!WindowInsets.isImeVisible) bottomBar()
            }
        },
        listState = list,
    ) {
        if (s.historyError != null) item(key = "local-error") {
            WarningCallout(androidx.compose.ui.text.AnnotatedString(s.historyError!!))
        }
        if (s.canLoadEarlier) item(key = "load-earlier") {
            TextLinkButton(if (s.loadingHistory) "Loading…" else "Load earlier messages", viewModel::loadEarlier)
        }
        if (s.loadingHistory && s.items.any { it is ChatItem.Intro }) item(key = "loading") {
            Text("Loading conversation…", style = t.bodySmall, color = c.textSecondary)
        }
        items(s.items, key = { it.key }) { item ->
            Box(Modifier.fillMaxWidth()
                .then(if (item is ChatItem.Intro && !s.loadingHistory) Modifier.fillParentMaxHeight(0.95f) else Modifier)
                .padding(top = if (item is ChatItem.Stamp) 14.dp else 10.dp),
                contentAlignment = if (item is ChatItem.Intro) Alignment.Center else Alignment.TopStart) {
                when (item) {
                    is ChatItem.Intro -> if (!s.loadingHistory) NewChatStarters(s.hasPayments, suggestions,
                        enabled = !s.busy, onSuggestion = viewModel::send)
                    is ChatItem.Stamp -> Text(
                        item.text, style = t.amountSmall.copy(fontWeight = t.meta.fontWeight), color = c.textSecondary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    is ChatItem.Question -> UserBubble(item.text)
                    is ChatItem.Answer -> AiAnswerCard(item.time) {
                        SelectionContainer { Text(aiAnswerText(item.text, item.highlight), style = t.body.copy(lineHeight = t.bodySmall.lineHeight), color = c.text) }
                        if (item.table.isNotEmpty()) AnswerTable(item.table)
                        if (item.key == s.actionKey) {
                            s.actionStatus?.let { Text(it, style = t.bodySmall, color = c.textSecondary) }
                            if (s.canConfirm) {
                                PrimaryButton("Confirm changes", { viewModel.applyAction() }, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !s.busy)
                                SecondaryButton("Cancel", viewModel::cancelAction, Modifier.fillMaxWidth().padding(top = 10.dp))
                            }
                            if (s.canUndo) SecondaryButton("Undo", { viewModel.applyAction(true) }, Modifier.fillMaxWidth(), enabled = !s.busy)
                            if (s.actionBusy) Text("Saving…", style = t.meta)
                        }
                        if (item.changePreview && item.key != s.actionKey) {
                            Text(item.changeStatus ?: "Preview expired. Send the request again to review it.", style = t.bodySmall, color = c.textSecondary)
                        }
                        if (item.streaming) Text("Writing…", style = t.meta, color = c.textSecondary)
                        if (!item.changePreview && !item.streaming) FlowRow(
                            Modifier.fillMaxWidth().padding(top = if (item.table.isEmpty()) 8.dp else 0.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.ask_based_on, item.basedOn, item.monthName),
                                style = t.amountSmall.copy(fontWeight = t.meta.fontWeight), color = c.textSecondary,
                            )
                            TextLinkButton(stringResource(R.string.ask_see_payments), {
                                if (item.ids == null || openPayment == null) openSpending() else evidence = item.ids.toSet()
                            }, chevron = true)
                        }
                    }
                    is ChatItem.Waiting -> AiWaitingCard(
                        stringResource(R.string.ask_waiting_header, item.time),
                        stringResource(R.string.ask_waiting, item.payments),
                    )
                    is ChatItem.Failed -> WarningCallout(
                        if (item.stopped) androidx.compose.ui.text.AnnotatedString("Response stopped. You can retry this question.") else boldLead(stringResource(R.string.ask_error_lead), stringResource(R.string.ask_error_rest)),
                        Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        actionLabel = stringResource(R.string.ask_retry),
                        onAction = { viewModel.retry(item.key) },
                    )
                }
            }
        }
    }
    evidence?.let { ids ->
        val payments by viewModel.payments.collectAsStateWithLifecycle()
        val matches = remember(ids, payments) { payments.filter { it.id in ids } }
        ReceiptSheet({ evidence = null }) {
            Text("Matching records · ${matches.size}", style = t.dialogTitle)
            Text("Current values. Deleted records are omitted.", style = t.bodySmall)
            LazyColumn {
                items(matches, key = { it.id }) { p ->
                    Column(Modifier.fillMaxWidth().clickable { evidence = null; openPayment?.invoke(p.id) }.padding(vertical = 10.dp)) {
                        Text("${p.merchant} · RM ${Money.format(p.amountSen)}", style = t.amountSmall)
                        Text("${p.time.toLocalDate()} · ${p.kind}", style = t.bodySmall)
                    }
                }
            }
        }
    }
    if (showHistory) ChatHistorySheet(s, viewModel) { showHistory = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewChatStarters(hasPayments: Boolean, suggestions: List<Pair<String, String>>, enabled: Boolean, onSuggestion: (String) -> Unit) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val description = stringResource(R.string.ask_suggestions)
    Column(Modifier.widthIn(max = 360.dp).fillMaxWidth().testTag("chat-starters"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.ask_intro_lead), style = t.sectionTitle, color = c.primary.copy(alpha = 0.65f), textAlign = TextAlign.Center)
        Text(stringResource(if (hasPayments) R.string.ask_intro_rest else R.string.ask_intro_empty_rest),
            style = t.bodySmall, color = c.textSecondary.copy(alpha = 0.8f), textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp))
        FlowRow(Modifier.fillMaxWidth().semantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            suggestions.forEach { (label, question) ->
                Box(Modifier.defaultMinSize(minHeight = 44.dp)
                    .border(1.dp, c.primary.copy(alpha = 0.15f))
                    .clickable(enabled = enabled, role = Role.Button) { onSuggestion(question) }
                    .padding(horizontal = 10.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = t.bodySmall, color = c.primary.copy(alpha = if (enabled) 0.65f else 0.35f))
                }
            }
        }
    }
}
