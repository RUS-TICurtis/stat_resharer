package com.stat_resharer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stat_resharer.shizuku.ShizukuStatus

@Composable
fun ShizukuGuideDialog(
    status: ShizukuStatus,
    onPrimaryAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val statusBadgeText = when (status) {
        ShizukuStatus.GRANTED -> "Active • Reading Telegram Android/data"
        ShizukuStatus.NEEDS_PERMISSION -> "Shizuku Running • Tap Allow below"
        ShizukuStatus.NOT_RUNNING -> "Installed • Needs Start in Shizuku"
        ShizukuStatus.NOT_INSTALLED -> "Optional • Shizuku Not Installed"
    }

    val primaryButtonText = when (status) {
        ShizukuStatus.GRANTED -> "Done"
        ShizukuStatus.NEEDS_PERMISSION -> "Allow Shizuku"
        ShizukuStatus.NOT_RUNNING -> "Open Shizuku"
        ShizukuStatus.NOT_INSTALLED -> "Get Shizuku"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Telegram Deep Access (Shizuku)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (status == ShizukuStatus.GRANTED) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (status == ShizukuStatus.GRANTED) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = "Android 11+ restricts direct access to /Android/data/org.telegram.messenger/. Shizuku lets Stat Resharer read your Telegram cache & channel downloads directly without root:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                GuideStepRow("1", "Install Shizuku from Play Store or shizuku.rikka.app.")
                GuideStepRow("2", "Enable Developer Options → Wireless Debugging on your phone.")
                GuideStepRow("3", "Open Shizuku, pair once, and tap Start via Wireless Debugging.")
                GuideStepRow("4", "Return here and tap Allow Shizuku to grant access.")

                Text(
                    text = "No worries after reboots: if Shizuku isn't started yet, Stat Resharer automatically falls back to public Telegram folders (MediaStore) and Share → Stat Resharer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (status == ShizukuStatus.GRANTED) {
                        onDismiss()
                    } else {
                        onPrimaryAction()
                    }
                }
            ) {
                Text(primaryButtonText)
            }
        },
        dismissButton = {
            if (status != ShizukuStatus.GRANTED) {
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        }
    )
}

@Composable
private fun GuideStepRow(step: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$step.",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
