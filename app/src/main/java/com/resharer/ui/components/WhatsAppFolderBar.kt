package com.resharer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.resharer.data.WhatsAppFolder

@Composable
fun WhatsAppFolderBar(
    selectedFolder: WhatsAppFolder,
    onSelectFolder: (WhatsAppFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(WhatsAppFolder.entries, key = { it.name }) { folder ->
            FilterChip(
                selected = folder == selectedFolder,
                onClick = { onSelectFolder(folder) },
                label = { Text(folder.label, maxLines = 1) }
            )
        }
    }
}
