package com.resharer.ui

import com.resharer.audio.ConversionJobState
import com.resharer.audio.ConvertedMp3Item
import com.resharer.audio.Id3Metadata
import com.resharer.audio.Mp3Bitrate
import com.resharer.data.AppSettings
import com.resharer.data.MediaFilter
import com.resharer.data.MediaSource
import com.resharer.data.MediaType
import com.resharer.data.ReshareHistoryEntry
import com.resharer.data.SortOrder
import com.resharer.data.StatusItem
import com.resharer.data.StatusMediaUtils
import com.resharer.data.StepByStepShareState
import com.resharer.data.TelegramFolder
import com.resharer.data.TelegramFolderSummary
import com.resharer.data.WhatsAppFolder
import com.resharer.shizuku.ShizukuStatus

enum class InboundShareAction {
    NONE,
    SHOW_ACTION_SHEET
}

internal fun classifyInboundShare(items: List<StatusItem>): InboundShareAction =
    classifyInboundTypes(items.map { it.type })

internal fun classifyInboundTypes(types: List<MediaType>): InboundShareAction =
    if (types.isEmpty()) InboundShareAction.NONE else InboundShareAction.SHOW_ACTION_SHEET

data class MainUiState(
    val selectedSource: MediaSource = MediaSource.WHATSAPP,
    val selectedFilter: MediaFilter = MediaFilter.ALL,
    val itemsBySource: Map<MediaSource, List<StatusItem>> = emptyMap(),
    val telegramFolderSummaries: List<TelegramFolderSummary> = emptyList(),
    val telegramFolderItems: Map<TelegramFolder, List<StatusItem>> = emptyMap(),
    val activeTelegramFolder: TelegramFolder? = null,
    val telegramSortOrder: SortOrder = SortOrder.NEWEST,
    val telegramHideImages: Boolean = true,
    val activeFileSheetItem: StatusItem? = null,
    val hasAccessBySource: Map<MediaSource, Boolean> = emptyMap(),
    val selectedIds: Set<String> = emptySet(),
    val viewerStartIndex: Int? = null,
    val inboundItems: List<StatusItem> = emptyList(),
    val inboundChoiceItems: List<StatusItem> = emptyList(),
    val reshareQueue: List<StatusItem> = emptyList(),
    val reshareCaption: String = "",
    val reshareHistory: List<ReshareHistoryEntry> = emptyList(),
    val stepByStepShare: StepByStepShareState? = null,
    val resharePreviewIndex: Int? = null,
    val mp3Items: List<ConvertedMp3Item> = emptyList(),
    val mp3JobState: ConversionJobState = ConversionJobState(),
    val mp3Bitrate: Mp3Bitrate = Mp3Bitrate.KBPS_192,
    val editingMp3Item: ConvertedMp3Item? = null,
    val editingMp3Metadata: Id3Metadata? = null,
    val hasWaBusinessAccess: Boolean = false,
    val hasWhatsAppMediaFolderAccess: Boolean = false,
    val activeWhatsAppFolder: WhatsAppFolder = WhatsAppFolder.STATUSES,
    val whatsappFolderItems: Map<WhatsAppFolder, List<StatusItem>> = emptyMap(),
    val hasAudioReadPermission: Boolean = true,
    val isSettingsOpen: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val showShizukuGuideDialog: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeRawItems: List<StatusItem>
        get() = when (selectedSource) {
            MediaSource.TELEGRAM -> activeTelegramFolder?.let { telegramFolderItems[it] }.orEmpty()
            MediaSource.WHATSAPP -> whatsappFolderItems[activeWhatsAppFolder].orEmpty()
            else -> itemsBySource[selectedSource].orEmpty()
        }

    val visibleItems: List<StatusItem>
        get() = if (selectedSource == MediaSource.TELEGRAM) {
            StatusMediaUtils.applyTelegramFiltersAndSort(
                items = activeRawItems,
                filter = selectedFilter,
                hideImages = telegramHideImages && activeTelegramFolder != TelegramFolder.IMAGES,
                sortOrder = telegramSortOrder
            )
        } else {
            StatusMediaUtils.filterItems(activeRawItems, selectedFilter)
        }

    val visibleTelegramFolders: List<TelegramFolderSummary>
        get() = telegramFolderSummaries.filter { summary ->
            val f = summary.folder
            if (f == TelegramFolder.IMAGES && telegramHideImages) return@filter false
            if (f == TelegramFolder.IMAGES) return@filter true
            if (f !in settings.visibleTelegramFolders) return@filter false
            if (f == TelegramFolder.CUSTOM_SAF && summary.itemCount == 0) return@filter false
            true
        }

    val hasActiveAccess: Boolean
        get() = if (selectedSource == MediaSource.WHATSAPP && activeWhatsAppFolder != WhatsAppFolder.STATUSES) {
            hasWhatsAppMediaFolderAccess
        } else {
            hasAccessBySource[selectedSource] ?: !selectedSource.requiresFolderAccess
        }

    val isSelectionMode: Boolean
        get() = selectedIds.isNotEmpty()

    val selectedItems: List<StatusItem>
        get() = visibleItems.filter { it.id in selectedIds }

    val photoCount: Int
        get() = activeRawItems.count { it.type == MediaType.IMAGE }

    val videoCount: Int
        get() = activeRawItems.count { it.type == MediaType.VIDEO }

    val fileCount: Int
        get() = activeRawItems.count { it.type == MediaType.FILE }
}
