package com.resharer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.resharer.data.MediaType
import com.resharer.data.ReshareHistoryEntry
import com.resharer.data.StatusItem
import com.resharer.data.StatusMediaUtils
import com.resharer.data.StepByStepShareState
import com.resharer.share.ShareTarget
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReshareQueueScreen(
    queue: List<StatusItem>,
    caption: String,
    history: List<ReshareHistoryEntry>,
    stepByStepShare: StepByStepShareState?,
    onCaptionChange: (String) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveItem: (itemId: String) -> Unit,
    onPreviewItem: (index: Int) -> Unit,
    onClearQueue: () -> Unit,
    onShareToTarget: (ShareTarget) -> Unit,
    onSaveAll: () -> Unit,
    onConvertVideosToMp3: () -> Unit,
    onRequeueHistory: (ReshareHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onSendCurrentStep: () -> Unit,
    onDismissStepByStep: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val videoCount = queue.count { it.type == MediaType.VIDEO }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (queue.isEmpty()) {
            item(key = "empty_queue") {
                ReshareEmptyState()
            }
        } else {
            item(key = "queue_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reshare Queue (${queue.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = buildQueueSummary(queue),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onClearQueue) {
                        Text("Clear")
                    }
                }
            }

            itemsIndexed(
                items = queue,
                key = { _, item -> item.id }
            ) { index, item ->
                ReshareQueueRow(
                    item = item,
                    index = index,
                    totalCount = queue.size,
                    onPreview = { onPreviewItem(index) },
                    onMoveItem = onMoveItem,
                    onMoveUp = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoveItem(index, index - 1)
                    },
                    onMoveDown = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoveItem(index, index + 1)
                    },
                    onRemove = { onRemoveItem(item.id) }
                )
            }

            item(key = "caption_field") {
                OutlinedTextField(
                    value = caption,
                    onValueChange = onCaptionChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Optional caption") },
                    placeholder = { Text("Add a note sent with your share") },
                    singleLine = false,
                    maxLines = 3,
                    trailingIcon = if (caption.isNotEmpty()) {
                        {
                            IconButton(onClick = { onCaptionChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear caption"
                                )
                            }
                        }
                    } else null
                )
            }

            item(key = "target_bar") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Send to",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ShareTarget.entries) { target ->
                            FilledTonalButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShareToTarget(target)
                                }
                            ) {
                                Icon(
                                    imageVector = when (target) {
                                        ShareTarget.WHATSAPP -> AppIcons.WhatsApp
                                        ShareTarget.TELEGRAM -> AppIcons.Telegram
                                        ShareTarget.INSTAGRAM_STORIES -> AppIcons.Instagram
                                        ShareTarget.SNAPCHAT -> AppIcons.Snapchat
                                        ShareTarget.SYSTEM -> Icons.Filled.Share
                                    },
                                    contentDescription = target.label,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(target.label, maxLines = 1)
                            }
                        }
                    }
                }
            }

            item(key = "batch_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveAll,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = AppIcons.Download,
                            contentDescription = "Save all",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save All", maxLines = 1)
                    }
                    if (videoCount > 0) {
                        OutlinedButton(
                            onClick = onConvertVideosToMp3,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = AppIcons.Mp3,
                                contentDescription = "Convert videos to MP3",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (videoCount == 1) "To MP3" else "MP3 ($videoCount)",
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item(key = "history_divider") {
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
            }
            item(key = "history_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Reshares",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onClearHistory) {
                        Text("Clear")
                    }
                }
            }
            items(
                items = history,
                key = { "${it.uriString}|${it.targetLabel}|${it.sharedAt}" }
            ) { entry ->
                ReshareHistoryRow(
                    entry = entry,
                    onRequeue = { onRequeueHistory(entry) }
                )
            }
        }
    }

    if (stepByStepShare != null) {
        val current = stepByStepShare.currentItem
        if (current != null) {
            AlertDialog(
                onDismissRequest = onDismissStepByStep,
                title = {
                    Text("Send ${stepByStepShare.progressLabel} to ${stepByStepShare.target.label}")
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QueueThumbnail(item = current, sizeDp = 56)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = current.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current.type.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = onSendCurrentStep) {
                        Text(if (stepByStepShare.isLastItem) "Send Last" else "Send Next")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissStepByStep) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun ReshareEmptyState() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Reshare,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "Your Reshare Queue is empty",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Select items in WhatsApp, Telegram, or Saved and tap Queue, or share any photo, video, or file to Resharer from another app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReshareQueueRow(
    item: StatusItem,
    index: Int,
    totalCount: Int,
    onPreview: () -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val spacingPx = with(LocalDensity.current) { 12.dp.toPx() }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val currentIndex by rememberUpdatedState(index)
    val currentTotal by rememberUpdatedState(totalCount)
    val currentOnMoveItem by rememberUpdatedState(onMoveItem)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDragging) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .onSizeChanged { rowHeightPx = it.height.toFloat() }
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                shadowElevation = if (isDragging) 14f else 0f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
            .clickable(enabled = !isDragging, onClick = onPreview)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 44.dp)
                    .pointerInput(item.id) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                isDragging = true
                                dragOffsetY = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = {
                                isDragging = false
                                dragOffsetY = 0f
                            },
                            onDragCancel = {
                                isDragging = false
                                dragOffsetY = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount
                                val stepPx = (rowHeightPx + spacingPx).coerceAtLeast(1f)
                                val threshold = stepPx * 0.55f
                                if (dragOffsetY > threshold && currentIndex < currentTotal - 1) {
                                    currentOnMoveItem(currentIndex, currentIndex + 1)
                                    dragOffsetY -= stepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (dragOffsetY < -threshold && currentIndex > 0) {
                                    currentOnMoveItem(currentIndex, currentIndex - 1)
                                    dragOffsetY += stepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.DragHandle,
                    contentDescription = "Drag to reorder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            QueueThumbnail(item = item, sizeDp = 52)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${index + 1} • ${item.type.name.lowercase().replaceFirstChar { it.uppercase() }} • ${StatusMediaUtils.formatFileSize(item.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onMoveUp,
                enabled = index > 0,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "Move up",
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = index < totalCount - 1,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Move down",
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Remove from queue",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ReshareHistoryRow(
    entry: ReshareHistoryEntry,
    onRequeue: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueThumbnail(item = entry.toStatusItem(), sizeDp = 42)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "To ${entry.targetLabel} • ${formatHistoryTime(entry.sharedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onRequeue) {
                Text("Queue")
            }
        }
    }
}

@Composable
private fun QueueThumbnail(item: StatusItem, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (item.type == MediaType.FILE) {
            Icon(
                imageVector = AppIcons.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((sizeDp / 2).dp)
            )
        } else {
            AsyncImage(
                model = item.uri,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.type == MediaType.VIDEO) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Play,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

private fun buildQueueSummary(items: List<StatusItem>): String {
    val photos = items.count { it.type == MediaType.IMAGE }
    val videos = items.count { it.type == MediaType.VIDEO }
    val files = items.count { it.type == MediaType.FILE }
    return buildList {
        if (photos > 0) add("$photos photo${if (photos == 1) "" else "s"}")
        if (videos > 0) add("$videos video${if (videos == 1) "" else "s"}")
        if (files > 0) add("$files file${if (files == 1) "" else "s"}")
    }.joinToString(" • ")
}

private fun formatHistoryTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "recently"
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
}
