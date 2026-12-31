package com.resharer.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.resharer.data.MediaType
import com.resharer.data.StatusItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboundShareSheet(
    items: List<StatusItem>,
    saveDestinationLabel: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onReshare: () -> Unit,
    onConvertToMp3: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    val videoCount = items.count { it.type == MediaType.VIDEO }

    val title = when {
        items.size > 1 -> "Shared ${items.size} Items"
        items.firstOrNull()?.type == MediaType.VIDEO -> "Shared Video"
        items.firstOrNull()?.type == MediaType.IMAGE -> "Shared Photo"
        else -> "Shared File"
    }

    val subtitle = when {
        items.size == 1 -> items.first().displayName
        else -> {
            val parts = buildList {
                val photos = items.count { it.type == MediaType.IMAGE }
                val files = items.count { it.type == MediaType.FILE }
                if (photos > 0) add("$photos photo${if (photos == 1) "" else "s"}")
                if (videoCount > 0) add("$videoCount video${if (videoCount == 1) "" else "s"}")
                if (files > 0) add("$files file${if (files == 1) "" else "s"}")
            }
            parts.joinToString(" • ")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            InboundActionRow(
                icon = AppIcons.Download,
                label = if (items.size > 1) "Save All" else "Save",
                description = "Save to $saveDestinationLabel",
                highlighted = true,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSave()
                }
            )

            InboundActionRow(
                icon = AppIcons.Reshare,
                label = "Reshare",
                description = "Add to Reshare queue to preview, reorder, or send",
                highlighted = false,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onReshare()
                }
            )

            if (videoCount > 0) {
                InboundActionRow(
                    icon = AppIcons.Mp3,
                    label = "Convert to MP3",
                    description = if (videoCount == 1) {
                        "Extract audio to Music/Resharer"
                    } else {
                        "Extract audio from $videoCount videos to Music/Resharer"
                    },
                    highlighted = false,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConvertToMp3()
                    }
                )
            }
        }
    }
}

@Composable
private fun InboundActionRow(
    icon: ImageVector,
    label: String,
    description: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = contentColor
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f)
                )
            }
        }
    }
}
