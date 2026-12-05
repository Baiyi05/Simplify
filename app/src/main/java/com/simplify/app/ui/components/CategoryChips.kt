package com.simplify.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.db.CategoryEntity
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simplify.app.data.model.Category

/**
 * The one way to pick a category (Quick add, Payment detail, Review import):
 * the account's active categories as chips, with inline creation and management.
 * Selected = mustard and pressed in. [selected] may be null when nothing is picked yet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryChips(
    selected: Category?,
    onSelect: (Category) -> Unit,
    modifier: Modifier = Modifier,
    /** Read by TalkBack for the group, e.g. "Category for DUITNOW QR 88213". */
    groupLabel: String? = null,
    allowManage: Boolean = true,
    /** When set, an "All" chip comes first, selected while [selected] is null (filters). */
    onSelectAll: (() -> Unit)? = null,
) {
    val repo = Accounts.current
    val catalogue by repo.categories.collectAsStateWithLifecycle()
    var manage by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column(
        modifier
            .padding(top = 4.dp)
            .then(if (groupLabel != null) Modifier.semantics { contentDescription = groupLabel } else Modifier)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onSelectAll != null) SelectChip("All", selected == null, onSelectAll, Modifier, minHeight = 40.dp, compact = true)
                catalogue.filter { !it.archived || it.id == selected?.name }.map { Category(it.id) }.forEach { cat ->
                    SelectChip(
                        com.simplify.app.ui.components.categoryLabel(cat), cat == selected, { onSelect(cat) },
                        Modifier, category = cat, minHeight = 40.dp, compact = true,
                    )
                }
        }
        if (allowManage) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("+ Category", { focus.clearFocus(); create = true }, Modifier.weight(1f))
            SecondaryButton("Manage", { focus.clearFocus(); manage = true }, Modifier.weight(1f))
        }
    }
    if (create) CategoryEditor(null, { create = false }, { onSelect(it); create = false })
    if (manage) CategoryManager { manage = false }
}

@Composable
fun CategoryManager(onDismiss: () -> Unit) {
    val repo = Accounts.current
    val catalogue by repo.categories.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var create by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    ReceiptSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text("Categories", style = SimplifyTheme.type.dialogTitle, color = SimplifyTheme.colors.heading)
            Text("Changes apply throughout this account. Archived categories stay on old records.", style = SimplifyTheme.type.bodySmall)
            PrimaryButton("New category", { create = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
            error?.let { Text(it, color = SimplifyTheme.colors.destructive) }
            catalogue.forEach { cat ->
                Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(cat.title + if (cat.archived) " · archived" else "", style = SimplifyTheme.type.bodyStrong)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Rename / icon", { editing = cat }, Modifier.weight(1f))
                        if (cat.id != Category.Other.name) SecondaryButton(if (cat.archived) "Restore" else "Archive", {
                            scope.launch { try { repo.archiveCategory(cat.id, !cat.archived); error = null }
                            catch (e: Exception) { error = e.message ?: "Couldn't update category." } }
                        }, Modifier.weight(1f))
                    }
                }
            }
            SecondaryButton("Done", onDismiss, Modifier.fillMaxWidth().padding(top = 14.dp))
        }
    }
    if (create || editing != null) CategoryEditor(editing, { create = false; editing = null }, { create = false; editing = null })
}

@Composable
private fun CategoryEditor(existing: CategoryEntity?, onDismiss: () -> Unit, onSaved: (Category) -> Unit) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var icon by remember(existing?.id) { mutableStateOf(existing?.icon ?: "Other") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val repo = Accounts.current
    ReceiptSheet(onDismiss = { if (!saving) onDismiss() }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(if (existing == null) "New category" else "Edit category", style = SimplifyTheme.type.sectionTitle)
            SimplifyTextField(title, { title = it.take(40); error = null }, label = "Category name", error = error)
            Text("Icon", style = SimplifyTheme.type.bodyStrong, modifier = Modifier.padding(top = 10.dp))
            Category.entries.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { c -> Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    IconTile(c.iconRes, c.colors, Modifier.padding(top = 6.dp), TileSize.Small)
                    SelectChip(c.name, icon == c.name, { icon = c.name }, Modifier.fillMaxWidth())
                } }
            } }
            PrimaryButton(if (saving) "Saving…" else "Save category", {
                saving = true
                scope.launch {
                    try { val saved = repo.saveCategory(existing?.id, title, icon); onSaved(saved) }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { error = e.message ?: "Couldn't save category." }
                    finally { saving = false }
                }
            }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = title.isNotBlank() && !saving)
            SecondaryButton("Cancel", onDismiss, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !saving)
        }
    }
}
