package com.resharer.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.resharer.audio.ConversionJobState
import com.resharer.audio.ConvertedMp3Item
import com.resharer.audio.Id3Metadata
import com.resharer.audio.Mp3Bitrate
import com.resharer.audio.Mp3Repository
import com.resharer.audio.NoAudioTrackException
import com.resharer.data.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.resharer.data.MediaFilter
import com.resharer.data.MediaSource
import com.resharer.data.MediaType
import com.resharer.data.ReshareHistoryEntry
import com.resharer.data.ReshareQueueStore
import com.resharer.data.ReshareQueueUtils
import com.resharer.data.SortOrder
import com.resharer.data.SourcePreferences
import com.resharer.data.StatusItem
import com.resharer.data.StatusMediaUtils
import com.resharer.data.StatusRepository
import com.resharer.data.StepByStepShareState
import com.resharer.data.TelegramFolder
import com.resharer.data.TelegramFolderSummary
import com.resharer.data.WhatsAppFolder
import com.resharer.share.ShareTarget
import com.resharer.shizuku.ShizukuBridge
import com.resharer.shizuku.ShizukuStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class StatusViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = SourcePreferences(application)
    private val repository = StatusRepository(application, preferences)
    private val mp3Repository = Mp3Repository(application)
    private val reshareStore = ReshareQueueStore(application)
    private var conversionJob: Job? = null

    private val initialSettings = preferences.loadSettings()
    private val _uiState = MutableStateFlow(
        MainUiState(
            settings = initialSettings,
            mp3Bitrate = Mp3Bitrate.fromKbps(initialSettings.mp3BitrateKbps),
            telegramSortOrder = initialSettings.telegramDefaultSort,
            telegramHideImages = initialSettings.hideTelegramImagesByDefault,
            reshareQueue = reshareStore.loadQueue(),
            reshareHistory = reshareStore.loadHistory()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuBridge.PERMISSION_REQUEST_CODE) {
            refreshShizukuStatus()
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                showMessage("Shizuku granted — reading Telegram folders directly")
                refreshTelegramData(showSpinner = true)
            } else {
                showMessage("Shizuku permission denied — using MediaStore fallback")
            }
        }
    }

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshShizukuStatus()
        if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
            refreshTelegramData(showSpinner = false)
        }
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        refreshShizukuStatus()
    }

    init {
        runCatching {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener)
            Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        }
        refreshShizukuStatus()
        refreshAccessFlags()
        refreshSource(MediaSource.WHATSAPP, showSpinner = true)
    }

    override fun onCleared() {
        runCatching {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener)
            Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
        }
        super.onCleared()
    }

    fun isSafRequired(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun buildInitialFolderUri(source: MediaSource): Uri = preferences.buildInitialFolderUri(source)

    fun buildInitialSaveFolderUri(): Uri = preferences.buildInitialPicturesUri()

    fun refreshShizukuStatus() {
        val status = ShizukuBridge.getStatus(getApplication())
        _uiState.update {
            it.copy(
                shizukuStatus = status,
                hasAccessBySource = computeAccessMap(status)
            )
        }
    }

    fun requestShizukuPermission() {
        val status = ShizukuBridge.getStatus(getApplication())
        refreshShizukuStatus()
        when (status) {
            ShizukuStatus.GRANTED -> {
                showMessage("Shizuku is already active")
                refreshTelegramData(showSpinner = true)
            }
            ShizukuStatus.NEEDS_PERMISSION -> {
                if (!ShizukuBridge.requestPermission()) {
                    showMessage("Could not open Shizuku permission prompt")
                }
            }
            ShizukuStatus.NOT_RUNNING -> {
                showMessage("Start Shizuku via Wireless Debugging first")
                ShizukuBridge.openShizukuAppOrGuide(getApplication())
            }
            ShizukuStatus.NOT_INSTALLED -> {
                ShizukuBridge.openShizukuAppOrGuide(getApplication())
            }
        }
    }

    fun openShizukuGuide() {
        refreshShizukuStatus()
        _uiState.update { it.copy(showShizukuGuideDialog = true) }
    }

    fun dismissShizukuGuide() {
        preferences.markShizukuGuideSeen()
        _uiState.update { it.copy(showShizukuGuideDialog = false) }
    }

    fun openSettings() {
        refreshAccessFlags()
        _uiState.update {
            it.copy(
                isSettingsOpen = true,
                selectedIds = emptySet(),
                settings = preferences.loadSettings()
            )
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun onCustomSaveFolderGranted(treeUri: Uri) {
        preferences.saveCustomSaveTreeUri(treeUri)
        val updated = preferences.loadSettings()
        _uiState.update { it.copy(settings = updated) }
        showMessage("Save folder set to ${updated.customSaveDisplayPath ?: "Custom Folder"}")
        refreshAllLoadedSourcesAfterSaveConfigChange()
    }

    fun resetSaveFolderToDefaultGallery() {
        preferences.clearCustomSaveTreeUri()
        val updated = preferences.loadSettings()
        _uiState.update { it.copy(settings = updated) }
        showMessage("Save location reset to Gallery (${updated.gallerySubfolderName})")
        refreshAllLoadedSourcesAfterSaveConfigChange()
    }

    fun updateGallerySubfolderName(rawName: String) {
        val sanitized = preferences.setGallerySubfolderName(rawName)
        preferences.clearCustomSaveTreeUri()
        _uiState.update { it.copy(settings = preferences.loadSettings()) }
        showMessage("Gallery subfolder set to $sanitized")
        refreshAllLoadedSourcesAfterSaveConfigChange()
    }

    fun disconnectSource(source: MediaSource) {
        if (!source.requiresFolderAccess) return
        preferences.clearTreeUri(source)
        refreshAccessFlags()
        _uiState.update { state ->
            val updatedMap = state.itemsBySource.toMutableMap().apply { remove(source) }
            state.copy(itemsBySource = updatedMap)
        }
        showMessage("${source.label} folder disconnected")
    }

    fun setGridColumns(columns: Int) {
        preferences.setGridColumns(columns)
        _uiState.update { it.copy(settings = preferences.loadSettings()) }
    }

    fun setShowExpiryBadges(enabled: Boolean) {
        preferences.setShowExpiryBadges(enabled)
        _uiState.update { it.copy(settings = preferences.loadSettings()) }
    }

    fun setAutoRefreshOnResume(enabled: Boolean) {
        preferences.setAutoRefreshOnResume(enabled)
        _uiState.update { it.copy(settings = preferences.loadSettings()) }
    }

    fun setHideTelegramImagesByDefault(hide: Boolean) {
        preferences.setHideTelegramImagesByDefault(hide)
        _uiState.update {
            it.copy(
                settings = preferences.loadSettings(),
                telegramHideImages = hide
            )
        }
    }

    fun toggleVisibleTelegramFolder(folder: TelegramFolder) {
        val current = preferences.getVisibleTelegramFolders().toMutableSet()
        if (!current.add(folder)) {
            if (current.size > 1) current.remove(folder)
        }
        preferences.setVisibleTelegramFolders(current)
        _uiState.update { it.copy(settings = preferences.loadSettings()) }
    }

    fun setTelegramDefaultSort(sortOrder: SortOrder) {
        preferences.setTelegramDefaultSort(sortOrder)
        _uiState.update {
            it.copy(
                settings = preferences.loadSettings(),
                telegramSortOrder = sortOrder
            )
        }
    }

    fun setOpenFilesDirectlyOnTap(direct: Boolean) {
        preferences.setOpenFilesDirectlyOnTap(direct)
        _uiState.update { it.copy(settings = preferences.loadSettings()) }
    }

    fun setTelegramSortOrder(sortOrder: SortOrder) {
        _uiState.update { it.copy(telegramSortOrder = sortOrder) }
    }

    fun toggleTelegramHideImages() {
        val nextHide = !_uiState.value.telegramHideImages
        _uiState.update { state ->
            val adjustedFilter = if (nextHide && state.selectedFilter == MediaFilter.PHOTOS) {
                MediaFilter.ALL
            } else {
                state.selectedFilter
            }
            state.copy(
                telegramHideImages = nextHide,
                selectedFilter = adjustedFilter
            )
        }
        val activeFolder = _uiState.value.activeTelegramFolder
        if (activeFolder != null) {
            loadTelegramFolder(activeFolder, showSpinner = false)
        }
    }

    fun openTelegramFolder(folder: TelegramFolder) {
        _uiState.update {
            it.copy(
                activeTelegramFolder = folder,
                selectedFilter = MediaFilter.ALL,
                selectedIds = emptySet(),
                viewerStartIndex = null
            )
        }
        val cached = _uiState.value.telegramFolderItems.containsKey(folder)
        loadTelegramFolder(folder, showSpinner = !cached)
    }

    fun closeTelegramFolder() {
        _uiState.update {
            it.copy(
                activeTelegramFolder = null,
                selectedIds = emptySet(),
                viewerStartIndex = null,
                activeFileSheetItem = null
            )
        }
    }

    fun openFileSheet(item: StatusItem) {
        _uiState.update { it.copy(activeFileSheetItem = item) }
    }

    fun closeFileSheet() {
        _uiState.update { it.copy(activeFileSheetItem = null) }
    }

    fun selectSource(source: MediaSource) {
        if (_uiState.value.selectedSource == source) return
        val status = ShizukuBridge.getStatus(getApplication())
        val shouldShowFirstTimeGuide = source == MediaSource.TELEGRAM &&
            isSafRequired() &&
            status != ShizukuStatus.GRANTED &&
            !preferences.hasSeenShizukuGuide()
        if (shouldShowFirstTimeGuide) {
            preferences.markShizukuGuideSeen()
        }
        _uiState.update {
            it.copy(
                selectedSource = source,
                selectedFilter = MediaFilter.ALL,
                selectedIds = emptySet(),
                viewerStartIndex = null,
                activeFileSheetItem = null,
                shizukuStatus = status,
                showShizukuGuideDialog = shouldShowFirstTimeGuide
            )
        }
        refreshAccessFlags()
        when (source) {
            MediaSource.TELEGRAM -> {
                val hasSummaries = _uiState.value.telegramFolderSummaries.isNotEmpty()
                refreshTelegramData(showSpinner = !hasSummaries)
            }
            MediaSource.RESHARE -> Unit
            else -> {
                val hasCached = _uiState.value.itemsBySource.containsKey(source)
                refreshSource(source, showSpinner = !hasCached)
            }
        }
    }

    fun selectFilter(filter: MediaFilter) {
        _uiState.update {
            it.copy(
                selectedFilter = filter,
                selectedIds = emptySet(),
                viewerStartIndex = null
            )
        }
    }

    fun onFolderGranted(source: MediaSource, treeUri: Uri) {
        preferences.saveTreeUri(source, treeUri)
        refreshAccessFlags()
        if (source == MediaSource.TELEGRAM) {
            refreshTelegramData(showSpinner = true)
        } else {
            refreshSource(source, showSpinner = true)
        }
        showMessage("${source.label} folder connected")
    }

    fun onLegacyPermissionResult(granted: Boolean) {
        refreshAccessFlags()
        if (granted) {
            if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
                refreshTelegramData(showSpinner = true)
            } else {
                refreshSource(_uiState.value.selectedSource, showSpinner = true)
            }
            if (_uiState.value.selectedSource != MediaSource.SAVED) {
                refreshSource(MediaSource.SAVED, showSpinner = false)
            }
        } else {
            showMessage("Media permission is needed to scan public folders")
        }
    }

    fun currentSaveDestinationLabel(): String = repository.currentSaveDestinationLabel()

    fun handleInboundSharedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = repository.resolveInboundUris(uris)
            if (resolved.isEmpty()) {
                showMessage("Unsupported shared media format")
                return@launch
            }
            when (classifyInboundShare(resolved)) {
                InboundShareAction.NONE -> showMessage("Unsupported shared media format")
                InboundShareAction.SHOW_ACTION_SHEET -> {
                    _uiState.update {
                        it.copy(
                            inboundChoiceItems = resolved,
                            viewerStartIndex = null,
                            resharePreviewIndex = null,
                            isSettingsOpen = false
                        )
                    }
                }
            }
        }
    }

    fun dismissInboundChoice() {
        _uiState.update { it.copy(inboundChoiceItems = emptyList()) }
    }

    fun chooseInboundSave() {
        val items = _uiState.value.inboundChoiceItems
        if (items.isEmpty()) return
        _uiState.update {
            it.copy(
                inboundChoiceItems = emptyList(),
                selectedSource = MediaSource.SAVED,
                selectedFilter = MediaFilter.ALL,
                selectedIds = emptySet(),
                viewerStartIndex = null
            )
        }
        viewModelScope.launch {
            var savedCount = 0
            var lastError: String? = null
            for (item in items) {
                val result = repository.saveStatus(item)
                if (result.isSuccess) {
                    savedCount++
                } else {
                    lastError = result.exceptionOrNull()?.localizedMessage
                }
            }
            val dest = repository.currentSaveDestinationLabel()
            when {
                savedCount == 0 -> showMessage("Failed to save: ${lastError ?: "unknown error"}")
                items.size == 1 -> showMessage("Saved to $dest")
                else -> showMessage("Saved $savedCount of ${items.size} items to $dest")
            }
            refreshSource(MediaSource.SAVED, showSpinner = false)
        }
    }

    fun chooseInboundReshare() {
        val items = _uiState.value.inboundChoiceItems
        _uiState.update { it.copy(inboundChoiceItems = emptyList()) }
        if (items.isNotEmpty()) {
            addToReshareQueue(items, openTab = true)
        }
    }

    fun chooseInboundConvertToMp3() {
        val videos = _uiState.value.inboundChoiceItems.filter { it.type == MediaType.VIDEO }
        _uiState.update {
            it.copy(
                inboundChoiceItems = emptyList(),
                selectedSource = MediaSource.MP3_CONVERTER
            )
        }
        if (videos.isNotEmpty()) {
            convertStatusItemsToMp3(videos)
        } else {
            showMessage("No video found in shared items")
        }
    }

    fun addToReshareQueue(items: List<StatusItem>, openTab: Boolean = false) {
        if (items.isEmpty()) return
        val updated = ReshareQueueUtils.appendUnique(_uiState.value.reshareQueue, items)
        val addedCount = updated.size - _uiState.value.reshareQueue.size
        reshareStore.saveQueue(updated)
        _uiState.update {
            it.copy(
                reshareQueue = updated,
                selectedSource = if (openTab) MediaSource.RESHARE else it.selectedSource,
                selectedIds = if (openTab) emptySet() else it.selectedIds
            )
        }
        val msg = when {
            addedCount == 0 -> "Already in Reshare queue"
            addedCount == 1 -> "Added to Reshare queue"
            else -> "Added $addedCount items to Reshare queue"
        }
        showMessage(msg)
    }

    fun removeFromReshareQueue(itemId: String) {
        val updated = _uiState.value.reshareQueue.filterNot { it.id == itemId }
        reshareStore.saveQueue(updated)
        _uiState.update { it.copy(reshareQueue = updated) }
    }

    fun moveReshareQueueItem(fromIndex: Int, toIndex: Int) {
        val updated = ReshareQueueUtils.moveItem(_uiState.value.reshareQueue, fromIndex, toIndex)
        if (updated == _uiState.value.reshareQueue) return
        reshareStore.saveQueue(updated)
        _uiState.update { it.copy(reshareQueue = updated) }
    }

    fun clearReshareQueue() {
        reshareStore.saveQueue(emptyList())
        _uiState.update {
            it.copy(
                reshareQueue = emptyList(),
                reshareCaption = "",
                stepByStepShare = null,
                resharePreviewIndex = null
            )
        }
    }

    fun updateReshareCaption(caption: String) {
        _uiState.update { it.copy(reshareCaption = caption) }
    }

    fun openResharePreview(index: Int) {
        if (index in _uiState.value.reshareQueue.indices) {
            _uiState.update { it.copy(resharePreviewIndex = index) }
        }
    }

    fun closeResharePreview() {
        _uiState.update { it.copy(resharePreviewIndex = null) }
    }

    fun saveReshareQueue() {
        val items = _uiState.value.reshareQueue
        if (items.isEmpty()) return
        viewModelScope.launch {
            var savedCount = 0
            for (item in items) {
                if (repository.saveStatus(item).isSuccess) {
                    savedCount++
                }
            }
            val dest = repository.currentSaveDestinationLabel()
            showMessage("Saved $savedCount of ${items.size} items to $dest")
            if (_uiState.value.itemsBySource.containsKey(MediaSource.SAVED)) {
                refreshSource(MediaSource.SAVED, showSpinner = false)
            }
        }
    }

    fun convertReshareQueueVideosToMp3() {
        val videos = _uiState.value.reshareQueue.filter { it.type == MediaType.VIDEO }
        if (videos.isEmpty()) {
            showMessage("No videos in the Reshare queue")
            return
        }
        _uiState.update { it.copy(selectedSource = MediaSource.MP3_CONVERTER) }
        convertStatusItemsToMp3(videos)
    }

    fun recordReshareHistory(items: List<StatusItem>, target: ShareTarget, caption: String) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        val entries = items.map { item ->
            ReshareHistoryEntry(
                id = item.id,
                uriString = item.uri.toString(),
                displayName = item.displayName,
                mimeType = item.mimeType,
                type = item.type,
                size = item.size,
                source = item.source,
                targetLabel = target.label,
                sharedAt = now,
                caption = caption.trim(),
                isInbound = item.isInbound
            )
        }
        val updated = ReshareQueueUtils.prependHistory(_uiState.value.reshareHistory, entries)
        reshareStore.saveHistory(updated)
        _uiState.update { it.copy(reshareHistory = updated) }
    }

    fun reshareFromHistory(entry: ReshareHistoryEntry) {
        addToReshareQueue(listOf(entry.toStatusItem()), openTab = false)
    }

    fun clearReshareHistory() {
        reshareStore.saveHistory(emptyList())
        _uiState.update { it.copy(reshareHistory = emptyList()) }
    }

    fun startStepByStepShare(target: ShareTarget, items: List<StatusItem>, caption: String) {
        if (items.isEmpty()) return
        _uiState.update {
            it.copy(
                stepByStepShare = StepByStepShareState(
                    target = target,
                    items = items,
                    currentIndex = 0,
                    caption = caption
                )
            )
        }
    }

    fun advanceStepByStepShare() {
        val current = _uiState.value.stepByStepShare ?: return
        if (current.isLastItem) {
            _uiState.update { it.copy(stepByStepShare = null) }
            showMessage("Finished sending ${current.items.size} items to ${current.target.label}")
        } else {
            _uiState.update {
                it.copy(stepByStepShare = current.copy(currentIndex = current.currentIndex + 1))
            }
        }
    }

    fun dismissStepByStepShare() {
        _uiState.update { it.copy(stepByStepShare = null) }
    }

    fun dismissInboundViewer() {
        _uiState.update { it.copy(inboundItems = emptyList()) }
    }

    fun setMp3Bitrate(bitrate: Mp3Bitrate) {
        preferences.setMp3BitrateKbps(bitrate.kbps)
        _uiState.update {
            it.copy(
                mp3Bitrate = bitrate,
                settings = it.settings.copy(mp3BitrateKbps = bitrate.kbps)
            )
        }
    }

    fun convertStatusItemsToMp3(items: List<StatusItem>) {
        val videos = items.filter { it.type == MediaType.VIDEO }
        if (videos.isEmpty()) {
            showMessage("Select a video to convert to MP3")
            return
        }
        convertVideosToMp3(
            uris = videos.map { it.uri },
            suggestedNames = videos.map { it.displayName }
        )
    }

    fun convertVideosToMp3(uris: List<Uri>, suggestedNames: List<String?> = emptyList()) {
        if (uris.isEmpty()) return
        if (_uiState.value.mp3JobState.isConverting) {
            showMessage("A conversion is already in progress")
            return
        }
        val bitrate = _uiState.value.mp3Bitrate
        _uiState.update { it.copy(selectedSource = MediaSource.MP3_CONVERTER) }

        conversionJob = viewModelScope.launch {
            var successCount = 0
            var lastError: String? = null
            try {
                for ((idx, uri) in uris.withIndex()) {
                    val name = suggestedNames.getOrNull(idx) ?: "Video ${idx + 1}"
                    _uiState.update {
                        it.copy(
                            mp3JobState = ConversionJobState(
                                isConverting = true,
                                currentFileName = name,
                                currentIndex = idx + 1,
                                totalCount = uris.size,
                                progress = 0f
                            )
                        )
                    }
                    try {
                        mp3Repository.convertAndSaveToMusic(
                            sourceUri = uri,
                            suggestedName = suggestedNames.getOrNull(idx),
                            bitrate = bitrate,
                            onProgress = { p ->
                                _uiState.update { st ->
                                    st.copy(mp3JobState = st.mp3JobState.copy(progress = p))
                                }
                            }
                        )
                        successCount++
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: NoAudioTrackException) {
                        lastError = e.message ?: "Video has no audio track"
                    } catch (e: Throwable) {
                        lastError = e.localizedMessage ?: "Conversion failed"
                    }
                }
                val updated = mp3Repository.loadConvertedMp3s()
                _uiState.update { it.copy(mp3Items = updated) }
                when {
                    successCount > 0 && lastError == null -> {
                        val msg = if (successCount == 1) "Saved MP3 to Music/Resharer" else "Saved $successCount MP3s to Music/Resharer"
                        showMessage(msg)
                    }
                    successCount > 0 && lastError != null -> showMessage("Converted $successCount; 1 failed ($lastError)")
                    lastError != null -> showMessage(lastError)
                }
            } catch (_: CancellationException) {
                showMessage("Conversion cancelled")
            } finally {
                _uiState.update { it.copy(mp3JobState = ConversionJobState()) }
            }
        }
    }

    fun cancelMp3Conversion() {
        conversionJob?.cancel()
        conversionJob = null
    }

    fun openEditMp3Dialog(item: ConvertedMp3Item) {
        viewModelScope.launch {
            val tags = mp3Repository.readTags(item)
            val fallbackTitle = tags.title.ifBlank { item.displayName.substringBeforeLast('.') }
            _uiState.update {
                it.copy(
                    editingMp3Item = item,
                    editingMp3Metadata = tags.copy(title = fallbackTitle)
                )
            }
        }
    }

    fun dismissEditMp3Dialog() {
        _uiState.update { it.copy(editingMp3Item = null, editingMp3Metadata = null) }
    }

    fun saveMp3Edit(item: ConvertedMp3Item, newBaseName: String, metadata: Id3Metadata) {
        viewModelScope.launch {
            runCatching {
                mp3Repository.updateFileAndTags(item, newBaseName, metadata)
            }.onSuccess { updated ->
                _uiState.update { st ->
                    st.copy(
                        editingMp3Item = null,
                        editingMp3Metadata = null,
                        mp3Items = st.mp3Items.map { if (it.id == item.id) updated else it }
                    )
                }
                showMessage("Saved tags for ${updated.displayName}")
            }.onFailure { e ->
                showMessage(e.localizedMessage ?: "Could not update MP3 tags")
            }
        }
    }

    fun deleteMp3(item: ConvertedMp3Item) {
        viewModelScope.launch {
            val ok = mp3Repository.deleteMp3(item)
            if (ok) {
                _uiState.update { st ->
                    st.copy(mp3Items = st.mp3Items.filterNot { it.id == item.id })
                }
                showMessage("Deleted ${item.displayName}")
            } else {
                showMessage("Could not delete MP3")
            }
        }
    }

    fun refreshMp3s() {
        viewModelScope.launch {
            val list = mp3Repository.loadConvertedMp3s()
            _uiState.update { it.copy(mp3Items = list) }
        }
    }

    fun setIncludeWhatsAppBusiness(enabled: Boolean) {
        preferences.setIncludeWhatsAppBusiness(enabled)
        _uiState.update {
            it.copy(
                settings = it.settings.copy(includeWhatsAppBusiness = enabled),
                hasWaBusinessAccess = computeWaBusinessAccess()
            )
        }
        if (_uiState.value.selectedSource == MediaSource.WHATSAPP) {
            refreshSource(MediaSource.WHATSAPP, showSpinner = true)
        }
    }

    fun onWaBusinessTreePicked(treeUri: Uri) {
        preferences.saveWaBusinessTreeUri(treeUri)
        _uiState.update { it.copy(hasWaBusinessAccess = computeWaBusinessAccess()) }
        if (_uiState.value.settings.includeWhatsAppBusiness && _uiState.value.selectedSource == MediaSource.WHATSAPP) {
            refreshSource(MediaSource.WHATSAPP, showSpinner = true)
        }
        showMessage("WhatsApp Business folder connected")
    }

    fun disconnectWaBusiness() {
        preferences.clearWaBusinessTreeUri()
        _uiState.update { it.copy(hasWaBusinessAccess = computeWaBusinessAccess()) }
        if (_uiState.value.settings.includeWhatsAppBusiness && _uiState.value.selectedSource == MediaSource.WHATSAPP) {
            refreshSource(MediaSource.WHATSAPP, showSpinner = false)
        }
        showMessage("WhatsApp Business disconnected")
    }

    fun buildWaBusinessInitialUri(): Uri = preferences.buildWaBusinessInitialFolderUri()

    fun onResumeRefresh() {
        refreshShizukuStatus()
        if (!_uiState.value.settings.autoRefreshOnResume) return
        refreshAccessFlags()
        val current = _uiState.value.selectedSource
        if (_uiState.value.hasActiveAccess) {
            if (current == MediaSource.TELEGRAM) {
                refreshTelegramData(showSpinner = false)
            } else {
                refreshSource(current, showSpinner = false)
            }
        }
    }

    fun pullToRefresh() {
        refreshAccessFlags()
        if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
            refreshTelegramData(showSpinner = false, isPullRefresh = true)
        } else {
            refreshSource(_uiState.value.selectedSource, showSpinner = false, isPullRefresh = true)
        }
    }

    fun refreshActiveSource() {
        refreshAccessFlags()
        if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
            refreshTelegramData(showSpinner = true)
        } else {
            refreshSource(_uiState.value.selectedSource, showSpinner = true)
        }
    }

    private fun refreshTelegramData(showSpinner: Boolean, isPullRefresh: Boolean = false) {
        val activeFolder = _uiState.value.activeTelegramFolder
        if (activeFolder != null) {
            loadTelegramFolder(activeFolder, showSpinner = showSpinner, isPullRefresh = isPullRefresh)
            return
        }
        val accessMap = computeAccessMap()
        if (accessMap[MediaSource.TELEGRAM] != true) {
            _uiState.update { it.copy(hasAccessBySource = accessMap, isLoading = false, isRefreshing = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    hasAccessBySource = accessMap,
                    isLoading = if (showSpinner) true else it.isLoading,
                    isRefreshing = if (isPullRefresh) true else it.isRefreshing
                )
            }
            val summaries = repository.loadTelegramFolderSummaries()
            _uiState.update {
                it.copy(
                    telegramFolderSummaries = summaries,
                    isLoading = false,
                    isRefreshing = false
                )
            }
        }
    }

    private fun loadTelegramFolder(
        folder: TelegramFolder,
        showSpinner: Boolean,
        isPullRefresh: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = if (showSpinner) true else it.isLoading,
                    isRefreshing = if (isPullRefresh) true else it.isRefreshing
                )
            }
            val includeImages = !_uiState.value.telegramHideImages || folder == TelegramFolder.IMAGES
            val items = repository.loadTelegramFolderItems(folder, includeImages = includeImages)
            _uiState.update { state ->
                val updatedMap = state.telegramFolderItems.toMutableMap().apply {
                    put(folder, items)
                }
                val validIds = items.mapTo(HashSet()) { it.id }
                state.copy(
                    telegramFolderItems = updatedMap,
                    selectedIds = state.selectedIds.intersect(validIds),
                    isLoading = false,
                    isRefreshing = false
                )
            }
        }
    }

    fun selectWhatsAppFolder(folder: WhatsAppFolder) {
        if (_uiState.value.activeWhatsAppFolder == folder && _uiState.value.whatsappFolderItems.containsKey(folder)) {
            _uiState.update { it.copy(selectedFilter = MediaFilter.ALL, selectedIds = emptySet()) }
            return
        }
        _uiState.update {
            it.copy(
                activeWhatsAppFolder = folder,
                selectedFilter = MediaFilter.ALL,
                selectedIds = emptySet()
            )
        }
        refreshSource(MediaSource.WHATSAPP, showSpinner = true)
    }

    private fun refreshAllLoadedSourcesAfterSaveConfigChange() {
        if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
            refreshTelegramData(showSpinner = false)
        } else {
            refreshSource(_uiState.value.selectedSource, showSpinner = false)
        }
        if (_uiState.value.selectedSource != MediaSource.SAVED) {
            refreshSource(MediaSource.SAVED, showSpinner = false)
        }
    }

    private fun refreshSource(
        source: MediaSource,
        showSpinner: Boolean,
        isPullRefresh: Boolean = false
    ) {
        if (source == MediaSource.RESHARE) return
        val accessMap = computeAccessMap()
        val canRead = accessMap[source] ?: !source.requiresFolderAccess
        if (!canRead) {
            _uiState.update {
                it.copy(
                    hasAccessBySource = accessMap,
                    isLoading = false,
                    isRefreshing = false
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    hasAccessBySource = accessMap,
                    isLoading = if (showSpinner) true else it.isLoading,
                    isRefreshing = if (isPullRefresh) true else it.isRefreshing
                )
            }

            if (source == MediaSource.MP3_CONVERTER) {
                val mp3s = mp3Repository.loadConvertedMp3s()
                _uiState.update {
                    it.copy(
                        mp3Items = mp3s,
                        isLoading = false,
                        isRefreshing = false
                    )
                }
                return@launch
            }

            if (source == MediaSource.WHATSAPP) {
                val folder = _uiState.value.activeWhatsAppFolder
                val hasMediaAccess = repository.hasWhatsAppMediaFolderAccess()
                val items = repository.loadWhatsAppFolderItems(folder)
                _uiState.update { state ->
                    val updatedWaMap = state.whatsappFolderItems.toMutableMap().apply {
                        put(folder, items)
                    }
                    val validIds = items.mapTo(HashSet()) { it.id }
                    state.copy(
                        hasWhatsAppMediaFolderAccess = hasMediaAccess,
                        whatsappFolderItems = updatedWaMap,
                        selectedIds = if (state.selectedSource == MediaSource.WHATSAPP) {
                            state.selectedIds.intersect(validIds)
                        } else {
                            state.selectedIds
                        },
                        isLoading = false,
                        isRefreshing = false
                    )
                }
                return@launch
            }

            val items = repository.loadItems(source)
            _uiState.update { state ->
                val updatedMap = state.itemsBySource.toMutableMap().apply {
                    put(source, items)
                }
                val validIds = items.mapTo(HashSet()) { it.id }
                state.copy(
                    itemsBySource = updatedMap,
                    selectedIds = if (state.selectedSource == source) {
                        state.selectedIds.intersect(validIds)
                    } else {
                        state.selectedIds
                    },
                    isLoading = false,
                    isRefreshing = false
                )
            }
        }
    }

    fun toggleSelection(item: StatusItem) {
        _uiState.update { state ->
            val updated = state.selectedIds.toMutableSet()
            if (!updated.add(item.id)) {
                updated.remove(item.id)
            }
            state.copy(selectedIds = updated)
        }
    }

    fun selectAllVisible() {
        _uiState.update { state ->
            val allIds = state.visibleItems.mapTo(HashSet()) { it.id }
            state.copy(selectedIds = allIds)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun openViewer(index: Int) {
        if (index in _uiState.value.visibleItems.indices) {
            _uiState.update { it.copy(viewerStartIndex = index) }
        }
    }

    fun closeViewer() {
        _uiState.update { it.copy(viewerStartIndex = null) }
    }

    fun saveItem(item: StatusItem) {
        viewModelScope.launch {
            val result = repository.saveStatus(item)
            if (result.isSuccess) {
                showMessage("Saved to ${repository.currentSaveDestinationLabel()}")
                if (item.isInbound) {
                    _uiState.update { state ->
                        state.copy(
                            inboundItems = state.inboundItems.map {
                                if (it.id == item.id) it.copy(isSaved = true) else it
                            }
                        )
                    }
                }
                if (_uiState.value.activeFileSheetItem?.id == item.id) {
                    _uiState.update { it.copy(activeFileSheetItem = item.copy(isSaved = true)) }
                }
                if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
                    refreshTelegramData(showSpinner = false)
                } else {
                    refreshSource(_uiState.value.selectedSource, showSpinner = false)
                }
                if (_uiState.value.itemsBySource.containsKey(MediaSource.SAVED)) {
                    refreshSource(MediaSource.SAVED, showSpinner = false)
                }
            } else {
                showMessage("Failed to save: ${result.exceptionOrNull()?.localizedMessage ?: "unknown error"}")
            }
        }
    }

    fun saveSelected() {
        val items = _uiState.value.selectedItems
        if (items.isEmpty()) return
        viewModelScope.launch {
            var savedCount = 0
            for (item in items) {
                if (repository.saveStatus(item).isSuccess) {
                    savedCount++
                }
            }
            clearSelection()
            showMessage("Saved $savedCount of ${items.size} items to ${repository.currentSaveDestinationLabel()}")
            if (_uiState.value.selectedSource == MediaSource.TELEGRAM) {
                refreshTelegramData(showSpinner = false)
            } else {
                refreshSource(_uiState.value.selectedSource, showSpinner = false)
            }
            if (_uiState.value.itemsBySource.containsKey(MediaSource.SAVED)) {
                refreshSource(MediaSource.SAVED, showSpinner = false)
            }
        }
    }

    fun deleteSavedItem(item: StatusItem) {
        viewModelScope.launch {
            val deleted = repository.deleteSavedStatus(item)
            if (deleted) {
                showMessage("Deleted from Saved")
                closeViewer()
                closeFileSheet()
                refreshSource(MediaSource.SAVED, showSpinner = false)
            } else {
                showMessage("Could not delete file")
            }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun refreshAccessFlags() {
        _uiState.update {
            it.copy(
                hasAccessBySource = computeAccessMap(),
                hasWaBusinessAccess = computeWaBusinessAccess(),
                hasWhatsAppMediaFolderAccess = repository.hasWhatsAppMediaFolderAccess(),
                hasAudioReadPermission = hasAudioReadPermission()
            )
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasAudioReadPermission = granted || hasAudioReadPermission()) }
        if (granted) {
            refreshMp3s()
        }
    }

    fun hasAudioReadPermission(): Boolean {
        val app = getApplication<Application>()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(app, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun computeWaBusinessAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            preferences.getWaBusinessTreeUri() != null
        } else {
            hasMediaStoreReadPermission()
        }
    }

    private fun computeAccessMap(
        shizukuStatus: ShizukuStatus = ShizukuBridge.getStatus(getApplication())
    ): Map<MediaSource, Boolean> {
        val hasMediaRead = hasMediaStoreReadPermission()
        return MediaSource.entries.associateWith { source ->
            when {
                !source.requiresFolderAccess -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || hasMediaRead
                source == MediaSource.TELEGRAM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    shizukuStatus == ShizukuStatus.GRANTED || hasMediaRead || preferences.getTreeUri(source) != null
                }
                source == MediaSource.WHATSAPP && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    preferences.getTreeUri(source) != null ||
                        (preferences.getIncludeWhatsAppBusiness() && preferences.getWaBusinessTreeUri() != null)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> preferences.getTreeUri(source) != null
                else -> hasMediaRead
            }
        }
    }

    fun hasMediaStoreReadPermission(): Boolean {
        val app = getApplication<Application>()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(app, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }
}
