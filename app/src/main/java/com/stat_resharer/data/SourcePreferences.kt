package com.stat_resharer.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.net.toUri

data class AppSettings(
    val customSaveTreeUri: Uri? = null,
    val customSaveDisplayPath: String? = null,
    val gallerySubfolderName: String = SourcePreferences.DEFAULT_GALLERY_SUBFOLDER,
    val gridColumns: Int = 3,
    val showExpiryBadges: Boolean = true,
    val autoRefreshOnResume: Boolean = true,
    val hideTelegramImagesByDefault: Boolean = true,
    val visibleTelegramFolders: Set<TelegramFolder> = TelegramFolder.defaultVisibleSet,
    val telegramDefaultSort: SortOrder = SortOrder.NEWEST,
    val openFilesDirectlyOnTap: Boolean = false,
    val includeWhatsAppBusiness: Boolean = false,
    val mp3BitrateKbps: Int = 192
)

class SourcePreferences(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveTreeUri(source: MediaSource, treeUri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some OEM document providers omit persistable flags; still store URI for current session.
        }
        prefs.edit().putString(keyFor(source), treeUri.toString()).apply()
    }

    fun getTreeUri(source: MediaSource): Uri? {
        val raw = prefs.getString(keyFor(source), null) ?: return null
        val uri = raw.toUri()
        val persisted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
        return if (persisted) uri else null
    }

    fun clearTreeUri(source: MediaSource) {
        prefs.edit().remove(keyFor(source)).apply()
    }

    fun saveCustomSaveTreeUri(treeUri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Fallback for providers without persistable write flag.
        }
        prefs.edit().putString(KEY_CUSTOM_SAVE_URI, treeUri.toString()).apply()
    }

    fun getCustomSaveTreeUri(): Uri? {
        val raw = prefs.getString(KEY_CUSTOM_SAVE_URI, null) ?: return null
        val uri = raw.toUri()
        val persisted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
        return if (persisted) uri else null
    }

    fun clearCustomSaveTreeUri() {
        prefs.edit().remove(KEY_CUSTOM_SAVE_URI).apply()
    }

    fun setGallerySubfolderName(rawName: String): String {
        val sanitized = sanitizeFolderName(rawName)
        prefs.edit().putString(KEY_GALLERY_SUBFOLDER, sanitized).apply()
        return sanitized
    }

    fun getGallerySubfolderName(): String {
        val stored = prefs.getString(KEY_GALLERY_SUBFOLDER, DEFAULT_GALLERY_SUBFOLDER)
        return sanitizeFolderName(stored.orEmpty())
    }

    fun setGridColumns(columns: Int) {
        prefs.edit().putInt(KEY_GRID_COLUMNS, columns.coerceIn(2, 4)).apply()
    }

    fun getGridColumns(): Int = prefs.getInt(KEY_GRID_COLUMNS, 3).coerceIn(2, 4)

    fun setShowExpiryBadges(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_EXPIRY, enabled).apply()
    }

    fun getShowExpiryBadges(): Boolean = prefs.getBoolean(KEY_SHOW_EXPIRY, true)

    fun setAutoRefreshOnResume(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_REFRESH, enabled).apply()
    }

    fun getAutoRefreshOnResume(): Boolean = prefs.getBoolean(KEY_AUTO_REFRESH, true)

    fun setHideTelegramImagesByDefault(hide: Boolean) {
        prefs.edit().putBoolean(KEY_TG_HIDE_IMAGES, hide).apply()
    }

    fun getHideTelegramImagesByDefault(): Boolean = prefs.getBoolean(KEY_TG_HIDE_IMAGES, true)

    fun setVisibleTelegramFolders(folders: Set<TelegramFolder>) {
        val keys = folders.mapTo(HashSet()) { it.key }
        prefs.edit().putStringSet(KEY_TG_VISIBLE_FOLDERS, keys).apply()
    }

    fun getVisibleTelegramFolders(): Set<TelegramFolder> {
        val stored = prefs.getStringSet(KEY_TG_VISIBLE_FOLDERS, null) ?: return TelegramFolder.defaultVisibleSet
        val parsed = stored.mapNotNull { TelegramFolder.fromKey(it) }.toSet()
        return parsed.ifEmpty { TelegramFolder.defaultVisibleSet }
    }

    fun setTelegramDefaultSort(sortOrder: SortOrder) {
        prefs.edit().putString(KEY_TG_DEFAULT_SORT, sortOrder.name).apply()
    }

    fun getTelegramDefaultSort(): SortOrder = SortOrder.fromName(prefs.getString(KEY_TG_DEFAULT_SORT, null))

    fun setOpenFilesDirectlyOnTap(direct: Boolean) {
        prefs.edit().putBoolean(KEY_OPEN_FILES_DIRECTLY, direct).apply()
    }

    fun getOpenFilesDirectlyOnTap(): Boolean = prefs.getBoolean(KEY_OPEN_FILES_DIRECTLY, false)

    fun setIncludeWhatsAppBusiness(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_WA_BUSINESS, enabled).apply()
    }

    fun getIncludeWhatsAppBusiness(): Boolean = prefs.getBoolean(KEY_INCLUDE_WA_BUSINESS, false)

    fun setMp3BitrateKbps(kbps: Int) {
        prefs.edit().putInt(KEY_MP3_BITRATE, kbps).apply()
    }

    fun getMp3BitrateKbps(): Int = prefs.getInt(KEY_MP3_BITRATE, 192)

    fun saveWaBusinessTreeUri(treeUri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        }
        prefs.edit().putString(KEY_WA_BUSINESS_URI, treeUri.toString()).apply()
    }

    fun getWaBusinessTreeUri(): Uri? {
        val raw = prefs.getString(KEY_WA_BUSINESS_URI, null) ?: return null
        val uri = raw.toUri()
        val persisted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission
        }
        return if (persisted) uri else null
    }

    fun clearWaBusinessTreeUri() {
        prefs.edit().remove(KEY_WA_BUSINESS_URI).apply()
    }

    fun buildWaBusinessInitialFolderUri(): Uri {
        val docId = "primary:$WA_BUSINESS_SAF_PATH"
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, docId)
    }

    fun hasSeenShizukuGuide(): Boolean = prefs.getBoolean(KEY_SHIZUKU_GUIDE_SEEN, false)

    fun markShizukuGuideSeen() {
        prefs.edit().putBoolean(KEY_SHIZUKU_GUIDE_SEEN, true).apply()
    }

    fun loadSettings(): AppSettings {
        val customUri = getCustomSaveTreeUri()
        return AppSettings(
            customSaveTreeUri = customUri,
            customSaveDisplayPath = customUri?.let(::formatTreeUriDisplayPath),
            gallerySubfolderName = getGallerySubfolderName(),
            gridColumns = getGridColumns(),
            showExpiryBadges = getShowExpiryBadges(),
            autoRefreshOnResume = getAutoRefreshOnResume(),
            hideTelegramImagesByDefault = getHideTelegramImagesByDefault(),
            visibleTelegramFolders = getVisibleTelegramFolders(),
            telegramDefaultSort = getTelegramDefaultSort(),
            openFilesDirectlyOnTap = getOpenFilesDirectlyOnTap(),
            includeWhatsAppBusiness = getIncludeWhatsAppBusiness(),
            mp3BitrateKbps = getMp3BitrateKbps()
        )
    }

    fun buildInitialFolderUri(source: MediaSource): Uri {
        val targetPath = if (
            source.safLegacyDataPath != null &&
            Build.VERSION.SDK_INT in Build.VERSION_CODES.R..Build.VERSION_CODES.S_V2
        ) {
            source.safLegacyDataPath
        } else {
            source.safRelativePath
        }
        val docId = "primary:$targetPath"
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, docId)
    }

    fun buildInitialPicturesUri(): Uri {
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:Pictures")
    }

    private fun keyFor(source: MediaSource): String = "saf_uri_${source.name}"

    companion object {
        const val DEFAULT_GALLERY_SUBFOLDER = "StatResharer"
        private const val PREFS_NAME = "stat_resharer_prefs"
        private const val KEY_CUSTOM_SAVE_URI = "custom_save_tree_uri"
        private const val KEY_GALLERY_SUBFOLDER = "gallery_subfolder_name"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_SHOW_EXPIRY = "show_expiry_badges"
        private const val KEY_AUTO_REFRESH = "auto_refresh_on_resume"
        private const val KEY_TG_HIDE_IMAGES = "tg_hide_images_default"
        private const val KEY_TG_VISIBLE_FOLDERS = "tg_visible_folders"
        private const val KEY_TG_DEFAULT_SORT = "tg_default_sort"
        private const val KEY_OPEN_FILES_DIRECTLY = "open_files_directly_on_tap"
        private const val KEY_INCLUDE_WA_BUSINESS = "include_whatsapp_business"
        private const val KEY_MP3_BITRATE = "mp3_bitrate_kbps"
        private const val KEY_WA_BUSINESS_URI = "saf_uri_WHATSAPP_BUSINESS"
        private const val KEY_SHIZUKU_GUIDE_SEEN = "shizuku_first_time_guide_seen"
        const val WA_BUSINESS_SAF_PATH = "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"
        val WA_BUSINESS_LEGACY_PATHS = listOf(
            "WhatsApp Business/Media/.Statuses",
            "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"
        )
        private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

        fun sanitizeFolderName(raw: String): String {
            val cleaned = raw.trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim('.', ' ')
            return cleaned.ifEmpty { DEFAULT_GALLERY_SUBFOLDER }
        }

        fun formatTreeUriDisplayPath(treeUri: Uri): String {
            return runCatching {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                when {
                    docId.startsWith("primary:") -> {
                        val rel = docId.removePrefix("primary:").ifBlank { "Root" }
                        "Internal Storage / $rel"
                    }
                    docId.contains(":") -> {
                        val parts = docId.split(":", limit = 2)
                        "${parts[0]} / ${parts.getOrElse(1) { "" }}"
                    }
                    else -> docId
                }
            }.getOrElse { treeUri.lastPathSegment ?: "Custom Folder" }
        }
    }
}
