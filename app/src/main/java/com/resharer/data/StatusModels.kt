package com.resharer.data

import android.net.Uri
import java.util.Locale

enum class MediaSource(
    val label: String,
    val shortLabel: String,
    val safRelativePath: String,
    val legacyRelativePaths: List<String>,
    val recursive: Boolean,
    val requiresFolderAccess: Boolean = true,
    val isEphemeral24h: Boolean = false,
    val safLegacyDataPath: String? = null
) {
    WHATSAPP(
        label = "WhatsApp",
        shortLabel = "WhatsApp",
        safRelativePath = "Android/media/com.whatsapp/WhatsApp/Media",
        legacyRelativePaths = listOf(
            "WhatsApp/Media/.Statuses",
            "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"
        ),
        recursive = false,
        isEphemeral24h = true
    ),
    MP3_CONVERTER(
        label = "MP3",
        shortLabel = "MP3",
        safRelativePath = "",
        legacyRelativePaths = emptyList(),
        recursive = false,
        requiresFolderAccess = false
    ),
    RESHARE(
        label = "Reshare",
        shortLabel = "Reshare",
        safRelativePath = "",
        legacyRelativePaths = emptyList(),
        recursive = false,
        requiresFolderAccess = false
    ),
    TELEGRAM(
        label = "Telegram",
        shortLabel = "Telegram",
        safRelativePath = "Download/Telegram",
        legacyRelativePaths = listOf(
            "Android/data/org.telegram.messenger/files/Telegram/Telegram Images",
            "Android/data/org.telegram.messenger/files/Telegram/Telegram Video",
            "Android/data/org.telegram.messenger/files/Telegram/Telegram Documents",
            "Android/data/org.telegram.messenger/files/Telegram/Telegram Audio",
            "Download/Telegram",
            "Pictures/Telegram",
            "Movies/Telegram",
            "Telegram/Telegram Images",
            "Telegram/Telegram Video",
            "Telegram/Telegram Documents",
            "Android/media/org.telegram.messenger/Telegram/Telegram Images",
            "Android/media/org.telegram.messenger/Telegram/Telegram Video"
        ),
        recursive = true,
        safLegacyDataPath = "Android/data/org.telegram.messenger/files/Telegram"
    ),
    SAVED(
        label = "Saved",
        shortLabel = "Saved",
        safRelativePath = "",
        legacyRelativePaths = emptyList(),
        recursive = false,
        requiresFolderAccess = false
    )
}

enum class WhatsAppFolder(
    val label: String,
    val subfolderName: String,
    val includeFiles: Boolean = false,
    val recursive: Boolean = false,
    val isFileCentric: Boolean = false,
    val isEphemeral24h: Boolean = false
) {
    STATUSES("Statuses", ".Statuses", includeFiles = false, recursive = false, isFileCentric = false, isEphemeral24h = true),
    DOCUMENTS("Docs", "WhatsApp Documents", includeFiles = true, recursive = false, isFileCentric = true),
    IMAGES("Images", "WhatsApp Images", includeFiles = false, recursive = false, isFileCentric = false),
    VIDEO("Video", "WhatsApp Video", includeFiles = false, recursive = false, isFileCentric = false),
    AUDIO("Audio", "WhatsApp Audio", includeFiles = true, recursive = false, isFileCentric = true),
    VOICE_NOTES("Voice Notes", "WhatsApp Voice Notes", includeFiles = true, recursive = true, isFileCentric = true)
}

enum class TelegramFolder(
    val key: String,
    val label: String,
    val subtitle: String,
    val isFileCentric: Boolean = false,
    val defaultVisible: Boolean = true
) {
    VIDEO("VIDEO", "Telegram Video", "Channel & chat videos"),
    DOCUMENTS("DOCUMENTS", "Files & Docs", "PDFs, APKs, ZIPs & documents", isFileCentric = true),
    AUDIO("AUDIO", "Audio", "Music & voice downloads", isFileCentric = true),
    PUBLIC_DOWNLOADS("PUBLIC_DOWNLOADS", "Downloads", "Saved public Telegram media", isFileCentric = false),
    CACHE("CACHE", "Cache", "Recently viewed cached items"),
    CUSTOM_SAF("CUSTOM_SAF", "Custom Folder", "Your picked SAF folder"),
    IMAGES("IMAGES", "Telegram Images", "Cached & saved photos", defaultVisible = false);

    companion object {
        val defaultVisibleSet: Set<TelegramFolder> = entries.filter { it.defaultVisible }.toSet()
        fun fromKey(key: String): TelegramFolder? = entries.firstOrNull { it.key == key }
    }
}

data class TelegramFolderSummary(
    val folder: TelegramFolder,
    val itemCount: Int
)

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    LARGEST("Largest"),
    SMALLEST("Smallest"),
    NAME("Name A–Z"),
    NAME_DESC("Name Z–A"),
    TYPE_ASC("Type A–Z"),
    TYPE_DESC("Type Z–A");

    companion object {
        fun fromName(raw: String?): SortOrder = entries.firstOrNull { it.name == raw } ?: NEWEST
    }
}

enum class MediaFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    FILES("Files")
}

enum class MediaType {
    IMAGE,
    VIDEO,
    FILE
}

data class StatusItem(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val type: MediaType,
    val lastModified: Long,
    val size: Long,
    val source: MediaSource,
    val isSaved: Boolean = false,
    val filePath: String? = null,
    val isInbound: Boolean = false,
    val isEphemeral: Boolean = source.isEphemeral24h
)

data class StatusExpiryInfo(
    val remainingMillis: Long,
    val compactLabel: String,
    val detailedLabel: String,
    val isUrgent: Boolean
)

object StatusMediaUtils {
    const val STATUS_TTL_MILLIS = 24L * 60L * 60L * 1000L
    private const val URGENT_THRESHOLD_MILLIS = 2L * 60L * 60L * 1000L

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
    private val videoExtensions = setOf("mp4", "mkv", "webm", "3gp", "mov", "m4v")

    fun computeExpiry(
        source: MediaSource,
        isSaved: Boolean,
        lastModifiedMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        isEphemeral: Boolean = source.isEphemeral24h
    ): StatusExpiryInfo? {
        if (!isEphemeral || isSaved || lastModifiedMs <= 0L) return null
        val remaining = (lastModifiedMs + STATUS_TTL_MILLIS) - nowMs
        if (remaining <= 0L) {
            return StatusExpiryInfo(
                remainingMillis = 0L,
                compactLabel = "Soon",
                detailedLabel = "Expiring soon",
                isUrgent = true
            )
        }
        val totalMinutes = remaining / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        val compact = when {
            hours >= 1L -> "${hours}h"
            minutes >= 1L -> "${minutes}m"
            else -> "<1m"
        }
        val detailed = when {
            hours >= 1L && minutes > 0L -> "${hours}h ${minutes}m left"
            hours >= 1L -> "${hours}h left"
            minutes >= 1L -> "${minutes}m left"
            else -> "<1m left"
        }
        return StatusExpiryInfo(
            remainingMillis = remaining,
            compactLabel = compact,
            detailedLabel = detailed,
            isUrgent = remaining < URGENT_THRESHOLD_MILLIS
        )
    }

    fun detectMediaType(
        displayName: String,
        mimeType: String?,
        includeFiles: Boolean = false
    ): MediaType? {
        if (displayName.isBlank() || displayName.startsWith(".")) return null

        val normalizedMime = mimeType?.lowercase().orEmpty()
        if (normalizedMime.startsWith("image/")) return MediaType.IMAGE
        if (normalizedMime.startsWith("video/")) return MediaType.VIDEO

        val ext = displayName.substringAfterLast('.', "").lowercase()
        return when {
            ext in imageExtensions -> MediaType.IMAGE
            ext in videoExtensions -> MediaType.VIDEO
            includeFiles && ext.isNotEmpty() -> MediaType.FILE
            else -> null
        }
    }

    fun inferMimeType(displayName: String, rawMimeType: String?): String {
        if (!rawMimeType.isNullOrBlank() && rawMimeType != "application/octet-stream") {
            return rawMimeType
        }
        return when (displayName.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic", "heif" -> "image/heic"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "mov" -> "video/quicktime"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "apk" -> "application/vnd.android.package-archive"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "epub" -> "application/epub+zip"
            "mp3" -> "audio/mpeg"
            "ogg", "oga" -> "audio/ogg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            else -> "application/octet-stream"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun fileExtensionBadge(displayName: String): String {
        val ext = displayName.substringAfterLast('.', "").uppercase(Locale.US)
        return if (ext.isBlank() || ext.length > 5) "FILE" else ext
    }

    fun filterItems(items: List<StatusItem>, filter: MediaFilter): List<StatusItem> {
        return when (filter) {
            MediaFilter.ALL -> items
            MediaFilter.PHOTOS -> items.filter { it.type == MediaType.IMAGE }
            MediaFilter.VIDEOS -> items.filter { it.type == MediaType.VIDEO }
            MediaFilter.FILES -> items.filter { it.type == MediaType.FILE }
        }
    }

    fun applyTelegramFiltersAndSort(
        items: List<StatusItem>,
        filter: MediaFilter,
        hideImages: Boolean,
        sortOrder: SortOrder
    ): List<StatusItem> {
        val withoutHiddenImages = if (hideImages && filter != MediaFilter.PHOTOS) {
            items.filter { it.type != MediaType.IMAGE }
        } else {
            items
        }
        val filtered = filterItems(withoutHiddenImages, filter)
        return when (sortOrder) {
            SortOrder.NEWEST -> filtered.sortedByDescending { it.lastModified }
            SortOrder.OLDEST -> filtered.sortedBy { it.lastModified }
            SortOrder.LARGEST -> filtered.sortedByDescending { it.size }
            SortOrder.SMALLEST -> filtered.sortedBy { it.size }
            SortOrder.NAME -> filtered.sortedBy { it.displayName.lowercase(Locale.US) }
            SortOrder.NAME_DESC -> filtered.sortedByDescending { it.displayName.lowercase(Locale.US) }
            SortOrder.TYPE_ASC -> filtered.sortedWith(
                compareBy<StatusItem> { it.displayName.substringAfterLast('.', "").lowercase(Locale.US) }
                    .thenBy { it.displayName.lowercase(Locale.US) }
            )
            SortOrder.TYPE_DESC -> filtered.sortedWith(
                compareByDescending<StatusItem> { it.displayName.substringAfterLast('.', "").lowercase(Locale.US) }
                    .thenBy { it.displayName.lowercase(Locale.US) }
            )
        }
    }

    fun applySavedFlagsAndSort(
        items: List<StatusItem>,
        savedNames: Set<String>
    ): List<StatusItem> {
        return items
            .map { item ->
                if (item.source == MediaSource.SAVED) {
                    item.copy(isSaved = true)
                } else {
                    item.copy(isSaved = item.displayName in savedNames)
                }
            }
            .sortedByDescending { it.lastModified }
    }

    fun deduplicateByNameAndSize(items: List<StatusItem>): List<StatusItem> {
        val seen = HashSet<String>()
        return items.filter { item ->
            val key = "${item.displayName.lowercase()}:${item.size}"
            seen.add(key)
        }
    }
}
