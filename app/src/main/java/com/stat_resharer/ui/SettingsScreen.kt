package com.stat_resharer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stat_resharer.data.AppSettings
import com.stat_resharer.data.MediaSource
import com.stat_resharer.data.SortOrder
import com.stat_resharer.data.TelegramFolder
import com.stat_resharer.shizuku.ShizukuStatus
import com.stat_resharer.ui.components.AppIcons

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    isSafRequired: Boolean,
    shizukuStatus: ShizukuStatus,
    hasAccessBySource: Map<MediaSource, Boolean>,
    hasWaBusinessAccess: Boolean,
    onBack: () -> Unit,
    onPickCustomSaveFolder: () -> Unit,
    onResetSaveFolder: () -> Unit,
    onUpdateGallerySubfolder: (String) -> Unit,
    onPickSourceFolder: (MediaSource) -> Unit,
    onDisconnectSource: (MediaSource) -> Unit,
    onSetIncludeWhatsAppBusiness: (Boolean) -> Unit,
    onPickWaBusinessFolder: () -> Unit,
    onDisconnectWaBusiness: () -> Unit,
    onShizukuAction: () -> Unit,
    onOpenShizukuGuide: () -> Unit,
    onSetGridColumns: (Int) -> Unit,
    onSetShowExpiryBadges: (Boolean) -> Unit,
    onSetAutoRefreshOnResume: (Boolean) -> Unit,
    onSetHideTelegramImagesByDefault: (Boolean) -> Unit,
    onToggleVisibleTelegramFolder: (TelegramFolder) -> Unit,
    onSetTelegramDefaultSort: (SortOrder) -> Unit,
    onSetOpenFilesDirectlyOnTap: (Boolean) -> Unit
) {
    BackHandler(onBack = onBack)

    var showSubfolderDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Save Destination Section
            SettingsSectionTitle("Save Directory")
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.customSaveTreeUri != null) {
                                    "Custom Save Folder"
                                } else {
                                    "Default Gallery Folders"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = settings.customSaveDisplayPath
                                    ?: "Pictures/${settings.gallerySubfolderName} & Movies/${settings.gallerySubfolderName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickCustomSaveFolder,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Choose Folder", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showSubfolderDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Gallery Name", maxLines = 1)
                        }
                    }

                    if (settings.customSaveTreeUri != null) {
                        TextButton(
                            onClick = onResetSaveFolder,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Reset to Default Gallery")
                        }
                    }
                }
            }

            // 2. Media Sources Section
            SettingsSectionTitle("Media Sources")
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val configurableSources = listOf(
                        MediaSource.WHATSAPP,
                        MediaSource.TELEGRAM
                    )
                    configurableSources.forEachIndexed { idx, source ->
                        val connected = hasAccessBySource[source] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.label,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (isSafRequired) {
                                        if (connected) "Connected" else "Not connected"
                                    } else {
                                        if (connected) "Legacy storage active" else "Storage permission needed"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (connected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (isSafRequired) {
                                if (connected) {
                                    TextButton(onClick = { onDisconnectSource(source) }) {
                                        Text("Clear")
                                    }
                                }
                                OutlinedButton(onClick = { onPickSourceFolder(source) }) {
                                    Text(if (connected) "Change" else "Connect")
                                }
                            }
                        }
                        if (source == MediaSource.WHATSAPP) {
                            HorizontalDivider(modifier = Modifier.padding(start = 32.dp, end = 16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 28.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Include WhatsApp Business",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = "Show WA Business statuses inside the WhatsApp tab",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.includeWhatsAppBusiness,
                                    onCheckedChange = onSetIncludeWhatsAppBusiness
                                )
                            }
                            if (settings.includeWhatsAppBusiness && isSafRequired) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 28.dp, end = 16.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "WA Business folder",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = if (hasWaBusinessAccess) "Connected" else "Not connected",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (hasWaBusinessAccess) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    if (hasWaBusinessAccess) {
                                        TextButton(onClick = onDisconnectWaBusiness) {
                                            Text("Clear")
                                        }
                                    }
                                    OutlinedButton(onClick = onPickWaBusinessFolder) {
                                        Text(if (hasWaBusinessAccess) "Change" else "Connect")
                                    }
                                }
                            }
                        }
                        if (idx < configurableSources.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            // 2.5 Telegram Deep Access (Shizuku)
            if (isSafRequired) {
                SettingsSectionTitle("Telegram Deep Access (Shizuku)")
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when (shizukuStatus) {
                                ShizukuStatus.GRANTED -> "Active — reading /Android/data/org.telegram.messenger/files/Telegram"
                                ShizukuStatus.NEEDS_PERMISSION -> "Shizuku is running — tap Allow to grant access"
                                ShizukuStatus.NOT_RUNNING -> "Shizuku installed but paused — start via Wireless Debugging"
                                ShizukuStatus.NOT_INSTALLED -> "Not installed — optional for reading Telegram Android/data cache"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (shizukuStatus == ShizukuStatus.GRANTED) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (shizukuStatus != ShizukuStatus.GRANTED) {
                                Button(
                                    onClick = onShizukuAction,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        when (shizukuStatus) {
                                            ShizukuStatus.NEEDS_PERMISSION -> "Allow"
                                            ShizukuStatus.NOT_RUNNING -> "Open Shizuku"
                                            else -> "Get Shizuku"
                                        }
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenShizukuGuide,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Setup Guide")
                            }
                        }
                    }
                }
            }

            // 2.6 Telegram Organization & Files
            SettingsSectionTitle("Telegram Organization & Files")
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hide Images by default",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Keep massive Telegram image caches out of the way unless enabled",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.hideTelegramImagesByDefault,
                            onCheckedChange = onSetHideTelegramImagesByDefault
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Open files directly on tap",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Launch default app immediately instead of showing the file action sheet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.openFilesDirectlyOnTap,
                            onCheckedChange = onSetOpenFilesDirectlyOnTap
                        )
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default Telegram Sort",
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SortOrder.entries.forEach { order ->
                                FilterChip(
                                    selected = settings.telegramDefaultSort == order,
                                    onClick = { onSetTelegramDefaultSort(order) },
                                    label = { Text(order.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Visible Telegram Folders",
                            style = MaterialTheme.typography.titleSmall
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TelegramFolder.entries
                                .filter { it != TelegramFolder.CUSTOM_SAF }
                                .forEach { folder ->
                                    val selected = folder in settings.visibleTelegramFolders
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onToggleVisibleTelegramFolder(folder) },
                                        label = { Text(folder.label) }
                                    )
                                }
                        }
                    }
                }
            }

            // 3. Display & Behavior Section
            SettingsSectionTitle("Display & Behavior")
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Grid Columns",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3, 4).forEach { cols ->
                                FilterChip(
                                    selected = settings.gridColumns == cols,
                                    onClick = { onSetGridColumns(cols) },
                                    label = { Text("$cols cols") }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show 24h expiry countdown",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Display remaining time on unsaved WhatsApp statuses",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.showExpiryBadges,
                            onCheckedChange = onSetShowExpiryBadges
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-refresh on return",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Scan for newly viewed statuses when returning to the app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoRefreshOnResume,
                            onCheckedChange = onSetAutoRefreshOnResume
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Stat Resharer v1.0 • 100% local & offline",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showSubfolderDialog) {
        var draftName by remember(settings.gallerySubfolderName) {
            mutableStateOf(settings.gallerySubfolderName)
        }
        AlertDialog(
            onDismissRequest = { showSubfolderDialog = false },
            title = { Text("Gallery Subfolder Name") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Photos save to Pictures/<name> and videos save to Movies/<name>.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        label = { Text("Folder name") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateGallerySubfolder(draftName)
                        showSubfolderDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubfolderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp)
    )
}
