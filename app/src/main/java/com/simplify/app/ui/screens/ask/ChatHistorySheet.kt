package com.simplify.app.ui.screens.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.simplify.app.R
import com.simplify.app.data.db.AiConversationSummary
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatHistorySheet(state: AskUiState, viewModel: AskViewModel, onDismiss: () -> Unit) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val scope = rememberCoroutineScope()
    var rename by remember { mutableStateOf<AiConversationSummary?>(null) }
    var delete by remember { mutableStateOf<AiConversationSummary?>(null) }
    var title by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val height = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    ReceiptSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().height(height).testTag("chat-history-sheet")) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Your conversations", style = t.sectionTitle, color = c.heading, modifier = Modifier.weight(1f))
                PlainIconButton(R.drawable.ic_close, "Close chat history", onDismiss)
            }
            PrimaryButton("New conversation", { viewModel.newConversation(); onDismiss() }, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), icon = R.drawable.ic_plus)
            SimplifyTextField(state.historyQuery, viewModel::onHistoryQuery, Modifier.fillMaxWidth(), placeholder = "Search conversations", label = "Search conversations")
            if (state.historyError != null) Text(state.historyError, style = t.bodySmall, color = c.destructive, modifier = Modifier.padding(top = 8.dp))
            if (state.history.isEmpty()) {
                Text(if (state.historyQuery.isBlank()) "No saved conversations yet." else "No conversations found.",
                    style = t.body, color = c.textSecondary, modifier = Modifier.padding(vertical = 24.dp))
                Spacer(Modifier.weight(1f))
            } else LazyColumn(Modifier.weight(1f).padding(top = 12.dp)) {
                val grouped = state.history.groupBy { historyGroup(it.updatedAtMillis) }
                grouped.forEach { (group, entries) ->
                    item(key = "group:$group") { Text(group.uppercase(), style = t.meta, color = c.textSecondary, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                    items(entries, key = { it.id }) { entry ->
                        var menu by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth().background(if (entry.id == state.conversationId) c.chip else c.surface)
                            .clickable { viewModel.openConversation(entry.id); onDismiss() }.padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = t.bodyStrong, color = c.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(entry.lastQuestion.orEmpty(), style = t.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                                Text("${entry.turnCount} ${if (entry.turnCount == 1) "question" else "questions"} · ${historyTime(entry.updatedAtMillis)}",
                                    style = t.meta, color = c.textSecondary, modifier = Modifier.padding(top = 5.dp))
                            }
                            Box {
                                PlainIconButton(R.drawable.ic_chat_more, "Options for ${entry.title}", { menu = true })
                                DropdownMenu(menu, { menu = false }, containerColor = c.surface) {
                                    DropdownMenuItem(text = { Text("Rename", color = c.text) }, onClick = { menu = false; title = entry.title; rename = entry })
                                    DropdownMenuItem(text = { Text("Delete", color = c.destructive) }, onClick = { menu = false; delete = entry })
                                }
                            }
                        }
                        DashedDivider()
                    }
                }
            }
            Text("Saved on this phone · only in your account", style = t.meta, color = c.textSecondary, modifier = Modifier.padding(top = 14.dp))
        }
    }
    rename?.let { entry ->
        Dialog(onDismissRequest = { if (!saving) rename = null }) {
            ReceiptCard(modifier = Modifier.verticalScroll(rememberScrollState()), shadow = false) {
                Text("Rename conversation", style = t.sectionTitle, color = c.heading)
                SimplifyTextField(title, { title = it.take(80) }, Modifier.padding(top = 14.dp), label = "Conversation title")
                if (state.historyError != null) Text(state.historyError, style = t.bodySmall, color = c.destructive)
                FlowRow(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Cancel", { rename = null }, enabled = !saving)
                    PrimaryButton(if (saving) "Saving…" else "Save", {
                        scope.launch { saving = true; try { if (viewModel.renameConversation(entry.id, title)) rename = null } finally { saving = false } }
                    }, enabled = title.isNotBlank() && !saving)
                }
            }
        }
    }
    delete?.let { entry ->
        ConfirmDialog("Delete conversation?", "“${entry.title}” and its messages will be removed from this phone.", "Delete", "Cancel",
            onConfirm = { if (!saving) scope.launch { saving = true; try { if (viewModel.deleteConversation(entry.id)) delete = null } finally { saving = false } } },
            onDismiss = { if (!saving) delete = null })
    }
}

private fun historyDate(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
private fun historyGroup(time: Long): String {
    val today = LocalDate.now()
    return when {
        time <= 0 -> "Earlier"
        historyDate(time) == today -> "Today"
        historyDate(time) == today.minusDays(1) -> "Yesterday"
        historyDate(time) >= today.minusDays(7) -> "Previous 7 days"
        else -> "Earlier"
    }
}
private fun historyTime(time: Long): String = if (time <= 0) "Saved history" else Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern(if (historyDate(time) == LocalDate.now()) "HH:mm" else "d MMM", Locale.ENGLISH))
