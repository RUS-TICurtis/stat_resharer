package com.resharer.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.resharer.data.MediaFilter
import com.resharer.data.MediaSource
import com.resharer.data.MediaType
import com.resharer.data.StatusItem
import com.resharer.data.StatusMediaUtils

@Composable
internal fun MediaFilterTabs(
    selectedFilter: MediaFilter,
    allCount: Int,
    photoCount: Int,
    videoCount: Int,
    fileCount: Int,
    showFilesTab: Boolean,
    hidePhotosTab: Boolean,
    onSelectFilter: (MediaFilter) -> Unit
) {
    val filters = buildList {
        add(MediaFilter.ALL)
        if (!hidePhotosTab) add(MediaFilter.PHOTOS)
        add(MediaFilter.VIDEOS)
        if (showFilesTab) add(MediaFilter.FILES)
    }
    val selectedIdx = filters.indexOf(selectedFilter).coerceAtLeast(0)
    TabRow(selectedTabIndex = selectedIdx) {
        filters.forEach { filter ->
            val count = when (filter) {
                MediaFilter.ALL -> allCount
                MediaFilter.PHOTOS -> photoCount
                MediaFilter.VIDEOS -> videoCount
                MediaFilter.FILES -> fileCount
            }
            Tab(
                selected = selectedFilter == filter,
                onClick = { onSelectFilter(filter) },
                text = {
                    Text(
                        text = if (count > 0) "${filter.label} ($count)" else filter.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StatusGridTile(
    item: StatusItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    showExpiryBadge: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickShare: () -> Unit
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = if (isSelected) 3.dp else 0.dp,
                color = borderColor,
                shape = RoundedCornerShape(8.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        } else if (item.isSaved && item.source != MediaSource.SAVED) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC2E7D32)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Saved",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        if (item.type == MediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Play,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        val expiry = remember(item.id, item.isSaved, item.lastModified, showExpiryBadge, item.isEphemeral) {
            if (showExpiryBadge) {
                StatusMediaUtils.computeExpiry(
                    source = item.source,
                    isSaved = item.isSaved,
                    lastModifiedMs = item.lastModified,
                    isEphemeral = item.isEphemeral
                )
            } else null
        }
        if (expiry != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (expiry.isUrgent) Color(0xD9D84315) else Color.Black.copy(alpha = 0.62f)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = expiry.compactLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        if (!isSelectionMode) {
            IconButton(
                onClick = onQuickShare,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Quick reshare",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun MultiSelectActionBar(
    onWhatsApp: () -> Unit,
    onTelegram: () -> Unit,
    onShareAll: () -> Unit,
    onQueue: () -> Unit,
    onConvertToMp3: (() -> Unit)?,
    onSaveAll: (() -> Unit)?
) {
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionActionChip(
                icon = AppIcons.WhatsApp,
                label = "WhatsApp",
                onClick = onWhatsApp
            )
            SelectionActionChip(
                icon = AppIcons.Telegram,
                label = "Telegram",
                onClick = onTelegram
            )
            SelectionActionChip(
                icon = AppIcons.Reshare,
                label = "Queue",
                onClick = onQueue
            )
            SelectionActionChip(
                icon = Icons.Filled.Share,
                label = "Share",
                onClick = onShareAll
            )
            if (onConvertToMp3 != null) {
                SelectionActionChip(
                    icon = AppIcons.Mp3,
                    label = "MP3",
                    onClick = onConvertToMp3
                )
            }
            if (onSaveAll != null) {
                SelectionActionChip(
                    icon = AppIcons.Download,
                    label = "Save",
                    onClick = onSaveAll
                )
            }
        }
    }
}

@Composable
private fun SelectionActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

internal fun iconForSource(source: MediaSource): ImageVector = when (source) {
    MediaSource.WHATSAPP -> AppIcons.WhatsApp
    MediaSource.MP3_CONVERTER -> AppIcons.Mp3
    MediaSource.RESHARE -> AppIcons.Reshare
    MediaSource.TELEGRAM -> AppIcons.Telegram
    MediaSource.SAVED -> AppIcons.Saved
}
