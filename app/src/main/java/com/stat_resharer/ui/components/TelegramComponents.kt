package com.stat_resharer.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stat_resharer.data.MediaSource
import com.stat_resharer.data.SortOrder
import com.stat_resharer.data.StatusItem
import com.stat_resharer.data.StatusMediaUtils
import com.stat_resharer.data.TelegramFolder
import com.stat_resharer.data.TelegramFolderSummary
import com.stat_resharer.share.ShareTarget

@Composable
fun TelegramFolderGrid(
    summaries: List<TelegramFolderSummary>,
    hideImages: Boolean,
    onToggleHideImages: () -> Unit,
    onOpenFolder: (TelegramFolder) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Folders",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilterChip(
                selected = hideImages,
                onClick = onToggleHideImages,
                label = { Text(if (hideImages) "No Images ✓" else "Show Images") }
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(summaries, key = { it.folder.key }) { summary ->
                TelegramFolderCard(
                    summary = summary,
                    onClick = { onOpenFolder(summary.folder) }
                )
            }
        }
    }
}

@Composable
private fun TelegramFolderCard(
    summary: TelegramFolderSummary,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForTelegramFolder(summary.folder),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = summary.itemCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = summary.folder.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summary.folder.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TelegramControlBar(
    sortOrder: SortOrder,
    hideImages: Boolean,
    showNoImagesChip: Boolean,
    onSelectSort: (SortOrder) -> Unit,
    onToggleHideImages: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box {
            OutlinedButton(
                onClick = { sortMenuExpanded = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("Sort: ${sortOrder.label}", style = MaterialTheme.typography.labelMedium)
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false }
            ) {
                SortOrder.entries.forEach { order ->
                    DropdownMenuItem(
                        text = { Text(order.label) },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSort(order)
                        },
                        trailingIcon = if (order == sortOrder) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }
        }

        if (showNoImagesChip) {
            FilterChip(
                selected = hideImages,
                onClick = onToggleHideImages,
                label = { Text(if (hideImages) "No Images ✓" else "Images On") }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListRow(
    item: StatusItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickShare: () -> Unit,
    onSave: () -> Unit
) {
    val ext = remember(item.displayName) { StatusMediaUtils.fileExtensionBadge(item.displayName) }
    val sizeText = remember(item.size) { StatusMediaUtils.formatFileSize(item.size) }
    val badgeColor = colorForExtension(ext)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected) 2.dp else 0.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = ext,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sizeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.isSaved && item.source != MediaSource.SAVED) {
                        Text(
                            text = "• Saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF2E7D32)
                        )
                    }
                }
            }

            if (!isSelectionMode) {
                if (item.source != MediaSource.SAVED) {
                    IconButton(onClick = onSave, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (item.isSaved) Icons.Filled.Check else AppIcons.Download,
                            contentDescription = if (item.isSaved) "Saved" else "Save file",
                            tint = if (item.isSaved) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onQuickShare, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share file",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionSheet(
    item: StatusItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: (ShareTarget) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${StatusMediaUtils.fileExtensionBadge(item.displayName)} • ${StatusMediaUtils.formatFileSize(item.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SheetIconAction(
                    icon = AppIcons.OpenExternal,
                    description = "Open externally",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        onDismiss()
                        onOpenExternal()
                    }
                )
                SheetIconAction(
                    icon = AppIcons.WhatsApp,
                    description = "WhatsApp",
                    tint = Color(0xFF25D366),
                    onClick = {
                        onDismiss()
                        onShare(ShareTarget.WHATSAPP)
                    }
                )
                SheetIconAction(
                    icon = AppIcons.Telegram,
                    description = "Telegram",
                    tint = Color(0xFF2AABEE),
                    onClick = {
                        onDismiss()
                        onShare(ShareTarget.TELEGRAM)
                    }
                )
                SheetIconAction(
                    icon = Icons.Filled.Share,
                    description = "Share",
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        onDismiss()
                        onShare(ShareTarget.SYSTEM)
                    }
                )
                if (item.source == MediaSource.SAVED) {
                    SheetIconAction(
                        icon = Icons.Filled.Delete,
                        description = "Delete",
                        tint = Color(0xFFD32F2F),
                        onClick = {
                            onDismiss()
                            onDelete()
                        }
                    )
                } else {
                    SheetIconAction(
                        icon = if (item.isSaved) Icons.Filled.Check else AppIcons.Download,
                        description = if (item.isSaved) "Saved" else "Save",
                        tint = if (item.isSaved) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            onSave()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SheetIconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

private fun iconForTelegramFolder(folder: TelegramFolder): ImageVector = when (folder) {
    TelegramFolder.VIDEO -> AppIcons.Play
    TelegramFolder.DOCUMENTS -> AppIcons.Folder
    TelegramFolder.AUDIO -> AppIcons.VolumeOn
    TelegramFolder.PUBLIC_DOWNLOADS -> AppIcons.Download
    TelegramFolder.CACHE -> AppIcons.Telegram
    TelegramFolder.CUSTOM_SAF -> AppIcons.Folder
    TelegramFolder.IMAGES -> AppIcons.Saved
}

private fun colorForExtension(ext: String): Color = when (ext) {
    "PDF" -> Color(0xFFD32F2F)
    "APK" -> Color(0xFF388E3C)
    "ZIP", "RAR", "7Z" -> Color(0xFFF57C00)
    "MP3", "OGG", "M4A", "WAV", "FLAC" -> Color(0xFF7B1FA2)
    "DOC", "DOCX", "TXT", "EPUB" -> Color(0xFF1976D2)
    "XLS", "XLSX", "CSV" -> Color(0xFF2E7D32)
    else -> Color(0xFF455A64)
}
