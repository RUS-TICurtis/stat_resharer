package com.stat_resharer.ui

import com.stat_resharer.audio.ConversionJobState
import com.stat_resharer.audio.ConvertedMp3Item
import com.stat_resharer.audio.Mp3Bitrate
import com.stat_resharer.data.AppSettings
import com.stat_resharer.data.MediaFilter
import com.stat_resharer.data.MediaSource
import com.stat_resharer.data.MediaType
import com.stat_resharer.data.SortOrder
import com.stat_resharer.data.StatusItem
import com.stat_resharer.data.StatusMediaUtils
import com.stat_resharer.data.TelegramFolder
import com.stat_resharer.data.TelegramFolderSummary
import com.stat_resharer.shizuku.ShizukuStatus

enum class InboundShareAction {
    NONE,
    OPEN_VIEWER,
    ASK_VIDEO_CHOICE
}

internal fun classifyInboundShare(items: List<StatusItem>): InboundShareAction =
    classifyInboundTypes(items.map { it.type })

internal fun classifyInboundTypes(types: List<MediaType>): InboundShareAction = when {
    types.isEmpty() -> InboundShareAction.NONE
    types.any { it == MediaType.VIDEO } -> InboundShareAction.ASK_VIDEO_CHOICE
    else -> InboundShareAction.OPEN_VIEWER
}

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
    val inboundVideoChoiceItems: List<StatusItem> = emptyList(),
    val mp3Items: List<ConvertedMp3Item> = emptyList(),
    val mp3JobState: ConversionJobState = ConversionJobState(),
    val mp3Bitrate: Mp3Bitrate = Mp3Bitrate.KBPS_192,
    val hasWaBusinessAccess: Boolean = false,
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
        get() = if (selectedSource == MediaSource.TELEGRAM) {
            activeTelegramFolder?.let { telegramFolderItems[it] }.orEmpty()
        } else {
            itemsBySource[selectedSource].orEmpty()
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
        get() = hasAccessBySource[selectedSource] ?: !selectedSource.requiresFolderAccess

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
