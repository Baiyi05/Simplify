package com.simplify.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.simplify.app.data.model.Category

/**
 * The one way to pick a category (Quick add, Payment detail, Review import):
 * the six categories as chips with their icons, two per row so every label fits on one
 * line. Selected = mustard and pressed in. [selected] may be null when nothing is picked yet.
 */
@Composable
fun CategoryChips(
    selected: Category?,
    onSelect: (Category) -> Unit,
    modifier: Modifier = Modifier,
    /** Read by TalkBack for the group, e.g. "Category for DUITNOW QR 88213". */
    groupLabel: String? = null,
) {
    Column(
        modifier
            .padding(top = 4.dp)
            .then(if (groupLabel != null) Modifier.semantics { contentDescription = groupLabel } else Modifier)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Category.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { cat ->
                    SelectChip(
                        stringResource(cat.labelRes), cat == selected, { onSelect(cat) },
                        Modifier.weight(1f), category = cat, minHeight = 48.dp,
                    )
                }
            }
        }
    }
}
