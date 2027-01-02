package com.resharer.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.resharer.data.MediaFilter
import com.resharer.data.MediaSource
import com.resharer.data.MediaType
import com.resharer.data.MultiShareAdvice
import com.resharer.data.TelegramFolder
import com.resharer.data.WhatsAppFolder
import com.resharer.share.ShareHelper
import com.resharer.share.ShareResult
import com.resharer.share.ShareTarget
import com.resharer.shizuku.ShizukuStatus
import com.resharer.ui.components.AppIcons
import com.resharer.ui.components.EmptyStateView
import com.resharer.ui.components.FileActionSheet
import com.resharer.ui.components.FileListRow
import com.resharer.ui.components.FolderOnboardingCard
import com.resharer.ui.components.InboundShareSheet
import com.resharer.ui.components.MediaFilterTabs
import com.resharer.ui.components.Mp3ConverterContent
import com.resharer.ui.components.Mp3EditTagDialog
import com.resharer.ui.components.MultiSelectActionBar
import com.resharer.ui.components.ReshareQueueScreen
import com.resharer.ui.components.ShizukuGuideDialog
import com.resharer.ui.components.ShizukuPromptBanner
import com.resharer.ui.components.StatusGridTile
import com.resharer.ui.components.TelegramControlBar
import com.resharer.ui.components.TelegramFolderGrid
import com.resharer.ui.components.WhatsAppFolderBar
import com.resharer.ui.components.iconForSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: StatusViewModel = viewModel(),
    isInPipMode: Boolean = false,
    onEnterPip: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPickerSource by remember { mutableStateOf<MediaSource?>(null) }
    var pendingConvertUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingMultiShare by remember { mutableStateOf<Pair<ShareTarget, MultiShareAdvice>?>(null) }

    val legacyWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val uris = pendingConvertUris
        pendingConvertUris = emptyList()
        if (granted && uris.isNotEmpty()) {
            viewModel.convertVideosToMp3(uris)
        } else if (!granted) {
            viewModel.showMessage("Storage write permission is required to save MP3s")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Playback continues in background regardless; granting enables the shade notification on API 33+.
    }

    val mp3VideoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val needsLegacyWrite = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            if (needsLegacyWrite) {
                pendingConvertUris = uris
                legacyWriteLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                viewModel.convertVideosToMp3(uris)
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val target = pendingPickerSource ?: uiState.selectedSource
        pendingPickerSource = null
        if (uri != null) {
            viewModel.onFolderGranted(target, uri)
        }
    }

    val saveFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onCustomSaveFolderGranted(uri)
        }
    }

    val waBusinessPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onWaBusinessTreePicked(uri)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onAudioPermissionResult(granted)
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        viewModel.onLegacyPermissionResult(granted)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResumeRefresh()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearMessage()
    }

    BackHandler(enabled = uiState.isSelectionMode && uiState.viewerStartIndex == null) {
        viewModel.clearSelection()
    }

    BackHandler(
        enabled = !uiState.isSelectionMode &&
            uiState.viewerStartIndex == null &&
            uiState.inboundItems.isEmpty() &&
            !uiState.isSettingsOpen &&
            uiState.selectedSource == MediaSource.TELEGRAM &&
            uiState.activeTelegramFolder != null
    ) {
        viewModel.closeTelegramFolder()
    }

    fun requestMediaReadPermissions() {
        val perms = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        legacyPermissionLauncher.launch(perms)
    }

    fun requestAccessForSource(source: MediaSource) {
        if (viewModel.isSafRequired()) {
            pendingPickerSource = source
            val initialUri = viewModel.buildInitialFolderUri(source)
            folderPickerLauncher.launch(initialUri)
        } else {
            requestMediaReadPermissions()
        }
    }

    fun requestAccessForActiveSource() = requestAccessForSource(uiState.selectedSource)

    fun handleShareResult(result: ShareResult) {
        when (result) {
            ShareResult.Success -> Unit
            is ShareResult.AppNotInstalled -> viewModel.showMessage("${result.appName} is not installed")
            is ShareResult.Error -> viewModel.showMessage(result.message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (uiState.isSelectionMode) {
                    TopAppBar(
                        title = { Text("${uiState.selectedIds.size} selected") },
                        navigationIcon = {
                            IconButton(onClick = { viewModel.clearSelection() }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                            }
                        },
                        actions = {
                            IconButton(onClick = { viewModel.selectAllVisible() }) {
                                Icon(AppIcons.SelectAll, contentDescription = "Select all")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                } else {
                    val activeTgFolder = if (uiState.selectedSource == MediaSource.TELEGRAM) {
                        uiState.activeTelegramFolder
                    } else null
                    TopAppBar(
                        title = {
                            Text(
                                text = activeTgFolder?.label ?: uiState.selectedSource.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            if (activeTgFolder != null) {
                                IconButton(onClick = { viewModel.closeTelegramFolder() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to Telegram folders"
                                    )
                                }
                            }
                        },
                        actions = {
                            if (viewModel.isSafRequired() && uiState.selectedSource.requiresFolderAccess && uiState.hasActiveAccess) {
                                IconButton(onClick = { requestAccessForActiveSource() }) {
                                    Icon(
                                        imageVector = AppIcons.Folder,
                                        contentDescription = "Change folder"
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.refreshActiveSource() }) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Refresh"
                                )
                            }
                            IconButton(onClick = { viewModel.openSettings() }) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Settings"
                                )
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (uiState.isSelectionMode) {
                    MultiSelectActionBar(
                        onWhatsApp = {
                            handleShareResult(
                                ShareHelper.shareMultiple(context, uiState.selectedItems, ShareTarget.WHATSAPP)
                            )
                        },
                        onTelegram = {
                            handleShareResult(
                                ShareHelper.shareMultiple(context, uiState.selectedItems, ShareTarget.TELEGRAM)
                            )
                        },
                        onShareAll = {
                            handleShareResult(
                                ShareHelper.shareMultiple(context, uiState.selectedItems, ShareTarget.SYSTEM)
                            )
                        },
                        onQueue = {
                            val selected = uiState.selectedItems
                            viewModel.clearSelection()
                            viewModel.addToReshareQueue(selected, openTab = false)
                        },
                        onConvertToMp3 = if (uiState.selectedItems.any { it.type == MediaType.VIDEO }) {
                            {
                                val selected = uiState.selectedItems
                                viewModel.clearSelection()
                                viewModel.convertStatusItemsToMp3(selected)
                            }
                        } else null,
                        onSaveAll = if (uiState.selectedSource != MediaSource.SAVED) {
                            { viewModel.saveSelected() }
                        } else null
                    )
                } else {
                    NavigationBar {
                        MediaSource.entries.forEach { source ->
                            NavigationBarItem(
                                selected = uiState.selectedSource == source,
                                onClick = { viewModel.selectSource(source) },
                                icon = {
                                    if (source == MediaSource.RESHARE && uiState.reshareQueue.isNotEmpty()) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(
                                                        text = uiState.reshareQueue.size.toString(),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = iconForSource(source),
                                                contentDescription = source.label,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = iconForSource(source),
                                            contentDescription = source.label,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = source.shortLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (
                    uiState.selectedSource == MediaSource.MP3_CONVERTER &&
                    !uiState.isSettingsOpen &&
                    !uiState.isSelectionMode
                ) {
                    FloatingActionButton(
                        onClick = {
                            mp3VideoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add video to convert"
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isMp3Tab = uiState.selectedSource == MediaSource.MP3_CONVERTER
                val isReshareTab = uiState.selectedSource == MediaSource.RESHARE
                val isWhatsAppTab = uiState.selectedSource == MediaSource.WHATSAPP
                val isTelegramLanding = uiState.selectedSource == MediaSource.TELEGRAM && uiState.activeTelegramFolder == null

                if (isWhatsAppTab) {
                    WhatsAppFolderBar(
                        selectedFolder = uiState.activeWhatsAppFolder,
                        onSelectFolder = { folder -> viewModel.selectWhatsAppFolder(folder) }
                    )
                }

                val showFilterTabs = !isTelegramLanding && !isMp3Tab && !isReshareTab &&
                    (!isWhatsAppTab || uiState.activeWhatsAppFolder == WhatsAppFolder.STATUSES)
                if (showFilterTabs) {
                    val showFilesTab = uiState.selectedSource == MediaSource.TELEGRAM || uiState.fileCount > 0
                    val hidePhotosTab = uiState.selectedSource == MediaSource.TELEGRAM &&
                        uiState.telegramHideImages &&
                        uiState.activeTelegramFolder != TelegramFolder.IMAGES
                    MediaFilterTabs(
                        selectedFilter = uiState.selectedFilter,
                        allCount = uiState.activeRawItems.size,
                        photoCount = uiState.photoCount,
                        videoCount = uiState.videoCount,
                        fileCount = uiState.fileCount,
                        showFilesTab = showFilesTab,
                        hidePhotosTab = hidePhotosTab,
                        onSelectFilter = { viewModel.selectFilter(it) }
                    )
                }

                if (uiState.selectedSource == MediaSource.TELEGRAM && uiState.activeTelegramFolder != null && uiState.hasActiveAccess) {
                    TelegramControlBar(
                        sortOrder = uiState.telegramSortOrder,
                        hideImages = uiState.telegramHideImages,
                        showNoImagesChip = uiState.activeTelegramFolder != TelegramFolder.IMAGES,
                        onSelectSort = { viewModel.setTelegramSortOrder(it) },
                        onToggleHideImages = { viewModel.toggleTelegramHideImages() }
                    )
                }

                if (
                    uiState.selectedSource == MediaSource.TELEGRAM &&
                    viewModel.isSafRequired() &&
                    uiState.hasActiveAccess &&
                    uiState.shizukuStatus != ShizukuStatus.GRANTED
                ) {
                    ShizukuPromptBanner(
                        status = uiState.shizukuStatus,
                        onAction = {
                            if (uiState.shizukuStatus == ShizukuStatus.NOT_INSTALLED) {
                                viewModel.openShizukuGuide()
                            } else {
                                viewModel.requestShizukuPermission()
                            }
                        },
                        onGuideClick = { viewModel.openShizukuGuide() }
                    )
                }

                when {
                    !uiState.hasActiveAccess -> {
                        FolderOnboardingCard(
                            source = uiState.selectedSource,
                            isSaf = viewModel.isSafRequired(),
                            shizukuStatus = uiState.shizukuStatus,
                            onGrantFolderClick = { requestAccessForActiveSource() },
                            onGrantMediaClick = { requestMediaReadPermissions() },
                            onShizukuActionClick = {
                                if (uiState.shizukuStatus == ShizukuStatus.NOT_INSTALLED) {
                                    viewModel.openShizukuGuide()
                                } else {
                                    viewModel.requestShizukuPermission()
                                }
                            },
                            onShizukuGuideClick = { viewModel.openShizukuGuide() }
                        )
                    }

                    isReshareTab -> {
                        ReshareQueueScreen(
                            queue = uiState.reshareQueue,
                            caption = uiState.reshareCaption,
                            history = uiState.reshareHistory,
                            stepByStepShare = uiState.stepByStepShare,
                            onCaptionChange = { viewModel.updateReshareCaption(it) },
                            onMoveItem = { from, to -> viewModel.moveReshareQueueItem(from, to) },
                            onRemoveItem = { viewModel.removeFromReshareQueue(it) },
                            onPreviewItem = { viewModel.openResharePreview(it) },
                            onClearQueue = { viewModel.clearReshareQueue() },
                            onShareToTarget = { target ->
                                val items = uiState.reshareQueue
                                if (items.isNotEmpty()) {
                                    val advice = ShareHelper.analyzeMultiShareCompatibility(items, target)
                                    if (advice.reason != null && items.size > 1) {
                                        pendingMultiShare = target to advice
                                    } else {
                                        val res = ShareHelper.shareMultiple(context, items, target, uiState.reshareCaption)
                                        handleShareResult(res)
                                        if (res is ShareResult.Success) {
                                            viewModel.recordReshareHistory(items, target, uiState.reshareCaption)
                                        }
                                    }
                                }
                            },
                            onSaveAll = { viewModel.saveReshareQueue() },
                            onConvertVideosToMp3 = { viewModel.convertReshareQueueVideosToMp3() },
                            onRequeueHistory = { viewModel.reshareFromHistory(it) },
                            onClearHistory = { viewModel.clearReshareHistory() },
                            onSendCurrentStep = {
                                val step = uiState.stepByStepShare
                                val item = step?.currentItem
                                if (step != null && item != null) {
                                    val res = ShareHelper.shareSingle(context, item, step.target, step.caption)
                                    handleShareResult(res)
                                    if (res is ShareResult.Success) {
                                        viewModel.recordReshareHistory(listOf(item), step.target, step.caption)
                                        viewModel.advanceStepByStepShare()
                                    }
                                }
                            },
                            onDismissStepByStep = { viewModel.dismissStepByStepShare() }
                        )
                    }

                    isMp3Tab -> {
                        Mp3ConverterContent(
                            items = uiState.mp3Items,
                            jobState = uiState.mp3JobState,
                            selectedBitrate = uiState.mp3Bitrate,
                            hasAudioReadPermission = uiState.hasAudioReadPermission,
                            onRequestAudioPermission = {
                                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Manifest.permission.READ_MEDIA_AUDIO
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                audioPermissionLauncher.launch(perm)
                            },
                            onBeforePlay = {
                                if (
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onSelectBitrate = { viewModel.setMp3Bitrate(it) },
                            onCancelConversion = { viewModel.cancelMp3Conversion() },
                            onEditMp3 = { mp3 -> viewModel.openEditMp3Dialog(mp3) },
                            onShareMp3 = { mp3 ->
                                handleShareResult(ShareHelper.shareAudio(context, mp3, ShareTarget.SYSTEM))
                            },
                            onDeleteMp3 = { mp3 -> viewModel.deleteMp3(mp3) }
                        )
                    }

                    uiState.isLoading && (if (isTelegramLanding) uiState.telegramFolderSummaries.isEmpty() else uiState.visibleItems.isEmpty()) -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    else -> {
                        PullToRefreshBox(
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = { viewModel.pullToRefresh() },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (isTelegramLanding) {
                                TelegramFolderGrid(
                                    summaries = uiState.visibleTelegramFolders,
                                    hideImages = uiState.telegramHideImages,
                                    onToggleHideImages = { viewModel.toggleTelegramHideImages() },
                                    onOpenFolder = { folder -> viewModel.openTelegramFolder(folder) }
                                )
                            } else if (uiState.visibleItems.isEmpty()) {
                                EmptyStateView(
                                    source = uiState.selectedSource,
                                    filter = uiState.selectedFilter,
                                    whatsAppFolderLabel = if (isWhatsAppTab) uiState.activeWhatsAppFolder.label else null
                                )
                            } else {
                                val showAsFileList = uiState.selectedFilter == MediaFilter.FILES ||
                                    uiState.activeTelegramFolder?.isFileCentric == true ||
                                    (isWhatsAppTab && uiState.activeWhatsAppFolder.isFileCentric) ||
                                    uiState.visibleItems.all { it.type == MediaType.FILE }

                                if (showAsFileList) {
                                    LazyColumn(
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(
                                            items = uiState.visibleItems,
                                            key = { it.id }
                                        ) { item ->
                                            val isSelected = item.id in uiState.selectedIds
                                            FileListRow(
                                                item = item,
                                                isSelected = isSelected,
                                                isSelectionMode = uiState.isSelectionMode,
                                                onClick = {
                                                    if (uiState.isSelectionMode) {
                                                        viewModel.toggleSelection(item)
                                                    } else if (item.type == MediaType.FILE) {
                                                        if (uiState.settings.openFilesDirectlyOnTap) {
                                                            handleShareResult(ShareHelper.openExternally(context, item))
                                                        } else {
                                                            viewModel.openFileSheet(item)
                                                        }
                                                    } else {
                                                        val idx = uiState.visibleItems.indexOf(item)
                                                        if (idx >= 0) viewModel.openViewer(idx)
                                                    }
                                                },
                                                onLongClick = { viewModel.toggleSelection(item) },
                                                onQuickShare = {
                                                    handleShareResult(
                                                        ShareHelper.shareSingle(context, item, ShareTarget.SYSTEM)
                                                    )
                                                },
                                                onSave = { viewModel.saveItem(item) }
                                            )
                                        }
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(uiState.settings.gridColumns),
                                        contentPadding = PaddingValues(6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        itemsIndexed(
                                            items = uiState.visibleItems,
                                            key = { _, item -> item.id }
                                        ) { index, item ->
                                            val isSelected = item.id in uiState.selectedIds
                                            StatusGridTile(
                                                item = item,
                                                isSelected = isSelected,
                                                isSelectionMode = uiState.isSelectionMode,
                                                showExpiryBadge = uiState.settings.showExpiryBadges,
                                                onClick = {
                                                    if (uiState.isSelectionMode) {
                                                        viewModel.toggleSelection(item)
                                                    } else if (item.type == MediaType.FILE) {
                                                        if (uiState.settings.openFilesDirectlyOnTap) {
                                                            handleShareResult(ShareHelper.openExternally(context, item))
                                                        } else {
                                                            viewModel.openFileSheet(item)
                                                        }
                                                    } else {
                                                        viewModel.openViewer(index)
                                                    }
                                                },
                                                onLongClick = { viewModel.toggleSelection(item) },
                                                onQuickShare = {
                                                    handleShareResult(
                                                        ShareHelper.shareSingle(context, item, ShareTarget.SYSTEM)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val viewerIndex = uiState.viewerStartIndex
        val resharePreviewIndex = uiState.resharePreviewIndex
        if (uiState.inboundItems.isNotEmpty()) {
            FullScreenViewer(
                items = uiState.inboundItems,
                initialIndex = 0,
                showExpiryBadges = false,
                isInPipMode = isInPipMode,
                onEnterPip = onEnterPip,
                onClose = { viewModel.dismissInboundViewer() },
                onShare = { item, target ->
                    handleShareResult(ShareHelper.shareSingle(context, item, target))
                },
                onSave = { item -> viewModel.saveItem(item) },
                onDelete = { _ -> Unit },
                onOpenExternal = { item ->
                    handleShareResult(ShareHelper.openExternally(context, item))
                },
                onConvertToMp3 = { item ->
                    viewModel.dismissInboundViewer()
                    viewModel.convertStatusItemsToMp3(listOf(item))
                }
            )
        } else if (resharePreviewIndex != null && uiState.reshareQueue.isNotEmpty()) {
            FullScreenViewer(
                items = uiState.reshareQueue,
                initialIndex = resharePreviewIndex.coerceIn(0, uiState.reshareQueue.lastIndex),
                showExpiryBadges = false,
                isInPipMode = isInPipMode,
                onEnterPip = onEnterPip,
                onClose = { viewModel.closeResharePreview() },
                onShare = { item, target ->
                    val res = ShareHelper.shareSingle(context, item, target, uiState.reshareCaption)
                    handleShareResult(res)
                    if (res is ShareResult.Success) {
                        viewModel.recordReshareHistory(listOf(item), target, uiState.reshareCaption)
                    }
                },
                onSave = { item -> viewModel.saveItem(item) },
                onDelete = { item -> viewModel.removeFromReshareQueue(item.id) },
                onOpenExternal = { item ->
                    handleShareResult(ShareHelper.openExternally(context, item))
                },
                onConvertToMp3 = { item ->
                    viewModel.closeResharePreview()
                    viewModel.convertStatusItemsToMp3(listOf(item))
                }
            )
        } else if (viewerIndex != null) {
            FullScreenViewer(
                items = uiState.visibleItems,
                initialIndex = viewerIndex,
                showExpiryBadges = uiState.settings.showExpiryBadges,
                isInPipMode = isInPipMode,
                onEnterPip = onEnterPip,
                onClose = { viewModel.closeViewer() },
                onShare = { item, target ->
                    handleShareResult(ShareHelper.shareSingle(context, item, target))
                },
                onSave = { item -> viewModel.saveItem(item) },
                onDelete = { item -> viewModel.deleteSavedItem(item) },
                onOpenExternal = { item ->
                    handleShareResult(ShareHelper.openExternally(context, item))
                },
                onConvertToMp3 = { item ->
                    viewModel.closeViewer()
                    viewModel.convertStatusItemsToMp3(listOf(item))
                }
            )
        }

        if (uiState.inboundChoiceItems.isNotEmpty()) {
            InboundShareSheet(
                items = uiState.inboundChoiceItems,
                saveDestinationLabel = viewModel.currentSaveDestinationLabel(),
                onDismiss = { viewModel.dismissInboundChoice() },
                onSave = { viewModel.chooseInboundSave() },
                onReshare = { viewModel.chooseInboundReshare() },
                onConvertToMp3 = { viewModel.chooseInboundConvertToMp3() }
            )
        }

        val multiSharePrompt = pendingMultiShare
        if (multiSharePrompt != null) {
            val (target, advice) = multiSharePrompt
            AlertDialog(
                onDismissRequest = { pendingMultiShare = null },
                title = { Text("Share to ${target.label}") },
                text = { Text(advice.reason.orEmpty()) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingMultiShare = null
                            viewModel.startStepByStepShare(target, uiState.reshareQueue, uiState.reshareCaption)
                        }
                    ) {
                        Text("Send 1-by-1")
                    }
                },
                dismissButton = {
                    if (advice.supportsBatch) {
                        TextButton(
                            onClick = {
                                pendingMultiShare = null
                                val items = uiState.reshareQueue
                                val res = ShareHelper.shareMultiple(context, items, target, uiState.reshareCaption)
                                handleShareResult(res)
                                if (res is ShareResult.Success) {
                                    viewModel.recordReshareHistory(items, target, uiState.reshareCaption)
                                }
                            }
                        ) {
                            Text("Send Batch")
                        }
                    } else {
                        TextButton(onClick = { pendingMultiShare = null }) {
                            Text("Cancel")
                        }
                    }
                }
            )
        }

        if (uiState.isSettingsOpen) {
            SettingsScreen(
                settings = uiState.settings,
                isSafRequired = viewModel.isSafRequired(),
                shizukuStatus = uiState.shizukuStatus,
                hasAccessBySource = uiState.hasAccessBySource,
                hasWaBusinessAccess = uiState.hasWaBusinessAccess,
                onBack = { viewModel.closeSettings() },
                onPickCustomSaveFolder = {
                    saveFolderPickerLauncher.launch(viewModel.buildInitialSaveFolderUri())
                },
                onResetSaveFolder = { viewModel.resetSaveFolderToDefaultGallery() },
                onUpdateGallerySubfolder = { name -> viewModel.updateGallerySubfolderName(name) },
                onPickSourceFolder = { source -> requestAccessForSource(source) },
                onDisconnectSource = { source -> viewModel.disconnectSource(source) },
                onSetIncludeWhatsAppBusiness = { enabled -> viewModel.setIncludeWhatsAppBusiness(enabled) },
                onPickWaBusinessFolder = { waBusinessPickerLauncher.launch(viewModel.buildWaBusinessInitialUri()) },
                onDisconnectWaBusiness = { viewModel.disconnectWaBusiness() },
                onShizukuAction = { viewModel.requestShizukuPermission() },
                onOpenShizukuGuide = { viewModel.openShizukuGuide() },
                onSetGridColumns = { cols -> viewModel.setGridColumns(cols) },
                onSetShowExpiryBadges = { enabled -> viewModel.setShowExpiryBadges(enabled) },
                onSetAutoRefreshOnResume = { enabled -> viewModel.setAutoRefreshOnResume(enabled) },
                onSetHideTelegramImagesByDefault = { hide -> viewModel.setHideTelegramImagesByDefault(hide) },
                onToggleVisibleTelegramFolder = { folder -> viewModel.toggleVisibleTelegramFolder(folder) },
                onSetTelegramDefaultSort = { sort -> viewModel.setTelegramDefaultSort(sort) },
                onSetOpenFilesDirectlyOnTap = { direct -> viewModel.setOpenFilesDirectlyOnTap(direct) }
            )
        }

        val sheetFile = uiState.activeFileSheetItem
        if (sheetFile != null) {
            FileActionSheet(
                item = sheetFile,
                onDismiss = { viewModel.closeFileSheet() },
                onOpenExternal = {
                    handleShareResult(ShareHelper.openExternally(context, sheetFile))
                },
                onShare = { target ->
                    handleShareResult(ShareHelper.shareSingle(context, sheetFile, target))
                },
                onSave = { viewModel.saveItem(sheetFile) },
                onDelete = { viewModel.deleteSavedItem(sheetFile) }
            )
        }

        if (uiState.showShizukuGuideDialog) {
            ShizukuGuideDialog(
                status = uiState.shizukuStatus,
                onPrimaryAction = {
                    viewModel.dismissShizukuGuide()
                    viewModel.requestShizukuPermission()
                },
                onDismiss = { viewModel.dismissShizukuGuide() }
            )
        }

        val editingItem = uiState.editingMp3Item
        val editingMeta = uiState.editingMp3Metadata
        if (editingItem != null && editingMeta != null) {
            Mp3EditTagDialog(
                initialFileName = editingItem.displayName,
                initialMetadata = editingMeta,
                onDismiss = { viewModel.dismissEditMp3Dialog() },
                onSave = { newName, meta ->
                    viewModel.saveMp3Edit(editingItem, newName, meta)
                }
            )
        }
    }
}
