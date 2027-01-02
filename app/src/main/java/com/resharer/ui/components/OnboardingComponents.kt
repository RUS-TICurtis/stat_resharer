package com.resharer.ui.components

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.resharer.data.MediaFilter
import com.resharer.data.MediaSource
import com.resharer.shizuku.ShizukuStatus

@Composable
internal fun ShizukuPromptBanner(
    status: ShizukuStatus,
    onAction: () -> Unit,
    onGuideClick: () -> Unit
) {
    val message = when (status) {
        ShizukuStatus.NEEDS_PERMISSION -> "Shizuku is running — allow access to read Telegram Android/data"
        ShizukuStatus.NOT_RUNNING -> "Shizuku paused — using MediaStore fallback"
        ShizukuStatus.NOT_INSTALLED -> "Set up Shizuku (no root) to read Telegram Android/data directly"
        ShizukuStatus.GRANTED -> return
    }
    val actionLabel = when (status) {
        ShizukuStatus.NEEDS_PERMISSION -> "Allow"
        ShizukuStatus.NOT_RUNNING -> "Start"
        ShizukuStatus.NOT_INSTALLED -> "Guide"
        ShizukuStatus.GRANTED -> return
    }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (status != ShizukuStatus.NOT_INSTALLED) {
                TextButton(onClick = onGuideClick) {
                    Text("Guide")
                }
            }
            Button(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun FolderOnboardingCard(
    source: MediaSource,
    isSaf: Boolean,
    shizukuStatus: ShizukuStatus,
    onGrantFolderClick: () -> Unit,
    onGrantMediaClick: () -> Unit,
    onShizukuActionClick: () -> Unit,
    onShizukuGuideClick: () -> Unit
) {
    val isTelegramModern = source == MediaSource.TELEGRAM && isSaf

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = iconForSource(source),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Connect ${source.label}",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        isTelegramModern -> {
                            "Use Shizuku (no root) to read /Android/data/org.telegram.messenger/files/Telegram directly, or allow MediaStore access for public Telegram folders."
                        }
                        isSaf -> {
                            "Tap the button below and select \"Use this folder\" to grant one-time read access to:\n${source.safRelativePath}\n\nThis lets Resharer browse Statuses, Docs, Images, Videos, Audio & Voice Notes."
                        }
                        else -> {
                            "Grant storage permission so Resharer can list locally cached media from ${source.label}."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                if (isTelegramModern) {
                    val shizukuBtnLabel = when (shizukuStatus) {
                        ShizukuStatus.NEEDS_PERMISSION -> "Allow Shizuku Access"
                        ShizukuStatus.NOT_RUNNING -> "Open Shizuku to Start"
                        ShizukuStatus.NOT_INSTALLED -> "Set Up Shizuku (Android/data)"
                        ShizukuStatus.GRANTED -> "Refresh Shizuku"
                    }
                    Button(
                        onClick = onShizukuActionClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(shizukuBtnLabel)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onGrantMediaClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow Gallery / MediaStore Access")
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onGrantFolderClick) {
                            Text("Pick Folder")
                        }
                        TextButton(onClick = onShizukuGuideClick) {
                            Text("Setup Guide")
                        }
                    }
                } else {
                    Button(onClick = onGrantFolderClick) {
                        Text(if (isSaf) "Grant Folder Access" else "Allow Storage Access")
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyStateView(
    source: MediaSource,
    filter: MediaFilter,
    whatsAppFolderLabel: String? = null
) {
    val isNonStatusWa = source == MediaSource.WHATSAPP &&
        !whatsAppFolderLabel.isNullOrBlank() &&
        !whatsAppFolderLabel.equals("Statuses", ignoreCase = true)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = iconForSource(source),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = when {
                    source == MediaSource.SAVED -> "No saved ${filter.label.lowercase()} yet"
                    isNonStatusWa -> "No ${whatsAppFolderLabel!!.lowercase()} found in WhatsApp"
                    else -> "No ${filter.label.lowercase()} found in ${source.label}"
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    source == MediaSource.SAVED -> "Save statuses from any tab and they will stay here even after 24 hours."
                    source == MediaSource.TELEGRAM -> "Enable Telegram's \"Save to Gallery\" setting for automatic syncing, or tap Share → Resharer directly inside Telegram."
                    isNonStatusWa -> "Received ${whatsAppFolderLabel!!.lowercase()} in WhatsApp will appear here. Pull down to refresh."
                    else -> "View statuses in ${source.label} first, then return here or pull down to refresh."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
