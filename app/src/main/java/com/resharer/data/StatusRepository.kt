package com.resharer.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.resharer.shizuku.ShizukuBridge
import com.resharer.shizuku.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class StatusRepository(
    private val context: Context,
    private val preferences: SourcePreferences
) {
    private val contentResolver = context.contentResolver

    fun currentSaveDestinationLabel(): String {
        val customUri = preferences.getCustomSaveTreeUri()
        return if (customUri != null) {
            SourcePreferences.formatTreeUriDisplayPath(customUri)
        } else {
            "Gallery (${preferences.getGallerySubfolderName()})"
        }
    }

    fun hasWhatsAppMediaFolderAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return hasMediaStoreReadPermission()
        }
        val mainTree = preferences.getTreeUri(MediaSource.WHATSAPP)
        if (mainTree != null && !isStatusesOnlyTree(mainTree)) return true
        if (preferences.getIncludeWhatsAppBusiness()) {
            val bizTree = preferences.getWaBusinessTreeUri()
            if (bizTree != null && !isStatusesOnlyTree(bizTree)) return true
        }
        return false
    }

    private fun isStatusesOnlyTree(treeUri: Uri): Boolean {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            docId.endsWith("/.Statuses", ignoreCase = true) || docId.endsWith(":.Statuses", ignoreCase = true)
        }.getOrDefault(false)
    }

    suspend fun loadWhatsAppFolderItems(folder: WhatsAppFolder): List<StatusItem> = withContext(Dispatchers.IO) {
        val savedNames = loadSavedItemsInternal().mapTo(HashSet()) { it.displayName }
        val rawItems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val primary = preferences.getTreeUri(MediaSource.WHATSAPP)?.let {
                scanWhatsAppTreeForFolder(it, folder)
            }.orEmpty()
            val business = if (preferences.getIncludeWhatsAppBusiness()) {
                preferences.getWaBusinessTreeUri()?.let {
                    scanWhatsAppTreeForFolder(it, folder)
                }.orEmpty()
            } else {
                emptyList()
            }
            primary + business
        } else {
            val primaryPaths = listOf(
                "WhatsApp/Media/${folder.subfolderName}",
                "Android/media/com.whatsapp/WhatsApp/Media/${folder.subfolderName}"
            )
            val primary = scanLegacyRelPaths(primaryPaths, MediaSource.WHATSAPP, includeFiles = folder.includeFiles)
                .map { it.copy(isEphemeral = folder.isEphemeral24h) }
            val business = if (preferences.getIncludeWhatsAppBusiness()) {
                val bizPaths = listOf(
                    "WhatsApp Business/Media/${folder.subfolderName}",
                    "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/${folder.subfolderName}"
                )
                scanLegacyRelPaths(bizPaths, MediaSource.WHATSAPP, includeFiles = folder.includeFiles)
                    .map { it.copy(isEphemeral = folder.isEphemeral24h) }
            } else {
                emptyList()
            }
            primary + business
        }
        val filtered = if (folder.isFileCentric) rawItems else rawItems.filter { it.type != MediaType.FILE }
        StatusMediaUtils.applySavedFlagsAndSort(filtered, savedNames)
    }

    private fun scanWhatsAppTreeForFolder(treeUri: Uri, folder: WhatsAppFolder): List<StatusItem> {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val statusesOnly = isStatusesOnlyTree(treeUri)
        val targetDocId = when {
            statusesOnly && folder == WhatsAppFolder.STATUSES -> rootDocId
            statusesOnly -> return emptyList()
            else -> findSafChildDirDocId(treeUri, rootDocId, folder.subfolderName) ?: return emptyList()
        }
        val results = mutableListOf<StatusItem>()
        querySafFolder(
            treeUri = treeUri,
            parentDocId = targetDocId,
            source = MediaSource.WHATSAPP,
            includeFiles = folder.includeFiles,
            depth = 0,
            maxDepth = if (folder.recursive) 2 else 0,
            out = results,
            isEphemeral = folder.isEphemeral24h,
            skipDirNames = if (folder == WhatsAppFolder.STATUSES) emptySet() else WHATSAPP_SKIP_DIRS
        )
        return results
    }

    private fun findSafChildDirDocId(treeUri: Uri, parentDocId: String, targetName: String): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        return try {
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    if (idIdx < 0 || nameIdx < 0) continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val name = cursor.getString(nameIdx) ?: continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR && name.equals(targetName, ignoreCase = true)) {
                        return@use cursor.getString(idIdx)
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadItems(source: MediaSource): List<StatusItem> = withContext(Dispatchers.IO) {
        val savedItems = loadSavedItemsInternal()
        if (source == MediaSource.SAVED) {
            return@withContext savedItems.sortedByDescending { it.lastModified }
        }
        if (source == MediaSource.MP3_CONVERTER || source == MediaSource.RESHARE) {
            return@withContext emptyList()
        }

        val savedNames = savedItems.mapTo(HashSet()) { it.displayName }

        val rawItems = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val primary = preferences.getTreeUri(source)?.let {
                scanSafTree(it, source, includeFiles = false)
            }.orEmpty()
            val business = if (source == MediaSource.WHATSAPP && preferences.getIncludeWhatsAppBusiness()) {
                preferences.getWaBusinessTreeUri()?.let {
                    scanSafTree(it, MediaSource.WHATSAPP, includeFiles = false)
                }.orEmpty()
            } else {
                emptyList()
            }
            primary + business
        } else {
            val primary = scanLegacyPaths(source, includeFiles = false)
            val business = if (source == MediaSource.WHATSAPP && preferences.getIncludeWhatsAppBusiness()) {
                scanLegacyRelPaths(SourcePreferences.WA_BUSINESS_LEGACY_PATHS, MediaSource.WHATSAPP, includeFiles = false)
            } else {
                emptyList()
            }
            primary + business
        }

        StatusMediaUtils.applySavedFlagsAndSort(rawItems, savedNames)
    }

    suspend fun loadTelegramFolderSummaries(): List<TelegramFolderSummary> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<TelegramFolder, Int>()
        TelegramFolder.entries.forEach { counts[it] = 0 }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // 1. Shizuku folder counts (fast, no full file transfer)
            if (ShizukuBridge.getStatus(context) == ShizukuStatus.GRANTED) {
                val shizukuCounts = ShizukuBridge.listTelegramFolderSummaries(context)
                for ((key, count) in shizukuCounts) {
                    val folder = TelegramFolder.fromKey(key) ?: continue
                    counts[folder] = (counts[folder] ?: 0) + count
                }
            }
            // 2. Public MediaStore Downloads / Movies / Pictures Telegram count
            if (hasMediaStoreReadPermission()) {
                counts[TelegramFolder.PUBLIC_DOWNLOADS] = countMediaStoreTelegramPublic()
            }
            // 3. Optional Custom SAF folder count
            preferences.getTreeUri(MediaSource.TELEGRAM)?.let { treeUri ->
                counts[TelegramFolder.CUSTOM_SAF] = scanSafTree(treeUri, MediaSource.TELEGRAM, includeFiles = true).size
            }
        } else {
            // Legacy Android 7-10 direct folder counts
            for (folder in TelegramFolder.entries) {
                if (folder == TelegramFolder.CUSTOM_SAF) continue
                counts[folder] = scanLegacyTelegramFolder(folder, includeImages = true).size
            }
        }

        TelegramFolder.entries.map { folder ->
            TelegramFolderSummary(folder = folder, itemCount = counts[folder] ?: 0)
        }
    }

    suspend fun loadTelegramFolderItems(
        folder: TelegramFolder,
        includeImages: Boolean
    ): List<StatusItem> = withContext(Dispatchers.IO) {
        val savedNames = loadSavedItemsInternal().mapTo(HashSet()) { it.displayName }
        val effectiveIncludeImages = includeImages || folder == TelegramFolder.IMAGES

        val rawItems: List<StatusItem> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (folder) {
                TelegramFolder.VIDEO,
                TelegramFolder.DOCUMENTS,
                TelegramFolder.AUDIO,
                TelegramFolder.IMAGES,
                TelegramFolder.CACHE -> {
                    if (ShizukuBridge.getStatus(context) == ShizukuStatus.GRANTED) {
                        val entries = ShizukuBridge.listTelegramFolderItems(
                            context = context,
                            folderKey = folder.key,
                            includeImages = effectiveIncludeImages
                        )
                        val allowFiles = folder.isFileCentric || folder == TelegramFolder.CACHE
                        entries.mapNotNull { entry ->
                            val mediaType = StatusMediaUtils.detectMediaType(
                                displayName = entry.displayName,
                                mimeType = null,
                                includeFiles = allowFiles
                            ) ?: return@mapNotNull null
                            if (!effectiveIncludeImages && mediaType == MediaType.IMAGE) return@mapNotNull null
                            StatusItem(
                                id = "TELEGRAM:SHIZUKU:${entry.absolutePath}",
                                uri = ShizukuBridge.buildMediaUri(context, entry.absolutePath),
                                displayName = entry.displayName,
                                mimeType = StatusMediaUtils.inferMimeType(entry.displayName, null),
                                type = mediaType,
                                lastModified = entry.lastModified,
                                size = entry.size,
                                source = MediaSource.TELEGRAM
                            )
                        }
                    } else {
                        emptyList()
                    }
                }

                TelegramFolder.PUBLIC_DOWNLOADS -> {
                    if (hasMediaStoreReadPermission()) {
                        queryMediaStoreTelegramPublic(includeImages = effectiveIncludeImages)
                    } else {
                        emptyList()
                    }
                }

                TelegramFolder.CUSTOM_SAF -> {
                    preferences.getTreeUri(MediaSource.TELEGRAM)?.let { treeUri ->
                        scanSafTree(treeUri, MediaSource.TELEGRAM, includeFiles = true)
                    }.orEmpty()
                }
            }
        } else {
            scanLegacyTelegramFolder(folder, includeImages = effectiveIncludeImages)
        }

        val deduped = StatusMediaUtils.deduplicateByNameAndSize(rawItems)
        StatusMediaUtils.applySavedFlagsAndSort(deduped, savedNames)
    }

    suspend fun resolveInboundUris(uris: List<Uri>): List<StatusItem> = withContext(Dispatchers.IO) {
        val savedNames = loadSavedItemsInternal().mapTo(HashSet()) { it.displayName }
        uris.mapIndexedNotNull { idx, uri ->
            var displayName = "shared_${System.currentTimeMillis()}_$idx"
            var size = 0L
            runCatching {
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        if (sizeIdx >= 0) {
                            size = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }
            val rawMime = runCatching { contentResolver.getType(uri) }.getOrNull()
            val mediaType = StatusMediaUtils.detectMediaType(displayName, rawMime, includeFiles = true)
                ?: return@mapIndexedNotNull null
            val mimeType = StatusMediaUtils.inferMimeType(displayName, rawMime)
            if (!displayName.contains('.')) {
                val ext = when (mediaType) {
                    MediaType.VIDEO -> "mp4"
                    MediaType.IMAGE -> "jpg"
                    MediaType.FILE -> "bin"
                }
                displayName = "$displayName.$ext"
            }
            StatusItem(
                id = "INBOUND:$idx:$uri",
                uri = uri,
                displayName = displayName,
                mimeType = mimeType,
                type = mediaType,
                lastModified = System.currentTimeMillis(),
                size = size,
                source = MediaSource.TELEGRAM,
                isSaved = displayName in savedNames,
                isInbound = true
            )
        }
    }

    suspend fun saveStatus(item: StatusItem): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val existingSaved = loadSavedItemsInternal().firstOrNull { it.displayName == item.displayName }
            if (existingSaved != null) {
                return@runCatching existingSaved.uri
            }

            val customSaveTree = preferences.getCustomSaveTreeUri()
            when {
                customSaveTree != null -> saveToCustomSafFolder(customSaveTree, item)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> saveWithMediaStore(item)
                else -> saveLegacyFile(item)
            }
        }
    }

    suspend fun deleteSavedStatus(item: StatusItem): Boolean = withContext(Dispatchers.IO) {
        if (item.source != MediaSource.SAVED) return@withContext false
        runCatching {
            val customSaveTree = preferences.getCustomSaveTreeUri()
            when {
                customSaveTree != null -> DocumentsContract.deleteDocument(contentResolver, item.uri)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> contentResolver.delete(item.uri, null, null) > 0
                else -> item.filePath?.let(::File)?.delete() == true
            }
        }.getOrDefault(false)
    }

    private fun hasMediaStoreReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun countMediaStoreTelegramPublic(): Int {
        return queryMediaStoreTelegramPublic(includeImages = true).size
    }

    private fun queryMediaStoreTelegramPublic(includeImages: Boolean): List<StatusItem> {
        val results = mutableListOf<StatusItem>()
        val relativePrefixes = listOf(
            "${Environment.DIRECTORY_PICTURES}/Telegram%",
            "${Environment.DIRECTORY_MOVIES}/Telegram%",
            "${Environment.DIRECTORY_DOWNLOADS}/Telegram%"
        )
        if (includeImages) {
            results.addAll(
                queryMediaStoreByRelativePrefixes(
                    collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    fallbackType = MediaType.IMAGE,
                    relativePrefixes = relativePrefixes,
                    source = MediaSource.TELEGRAM
                )
            )
        }
        results.addAll(
            queryMediaStoreByRelativePrefixes(
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                fallbackType = MediaType.VIDEO,
                relativePrefixes = relativePrefixes,
                source = MediaSource.TELEGRAM
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            results.addAll(
                queryMediaStoreByRelativePrefixes(
                    collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    fallbackType = MediaType.FILE,
                    relativePrefixes = listOf("${Environment.DIRECTORY_DOWNLOADS}/Telegram%"),
                    source = MediaSource.TELEGRAM
                )
            )
        }
        return StatusMediaUtils.deduplicateByNameAndSize(results)
    }

    private fun queryMediaStoreByRelativePrefixes(
        collection: Uri,
        fallbackType: MediaType,
        relativePrefixes: List<String>,
        source: MediaSource
    ): List<StatusItem> {
        val items = mutableListOf<StatusItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.SIZE
        )
        val selection = relativePrefixes.joinToString(" OR ") {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        }
        val selectionArgs = relativePrefixes.toTypedArray()

        try {
            contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)

                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(idIdx)
                    val displayName = cursor.getString(nameIdx) ?: continue
                    val rawMime = cursor.getString(mimeIdx)
                    val detectedType = StatusMediaUtils.detectMediaType(
                        displayName = displayName,
                        mimeType = rawMime,
                        includeFiles = fallbackType == MediaType.FILE
                    ) ?: fallbackType
                    val mimeType = StatusMediaUtils.inferMimeType(displayName, rawMime)
                    val lastModifiedMs = cursor.getLong(modIdx) * 1000L
                    val size = cursor.getLong(sizeIdx)
                    val itemUri = ContentUris.withAppendedId(collection, rowId)

                    items.add(
                        StatusItem(
                            id = "${source.name}:MS:$rowId:$displayName",
                            uri = itemUri,
                            displayName = displayName,
                            mimeType = mimeType,
                            type = detectedType,
                            lastModified = lastModifiedMs,
                            size = size,
                            source = source,
                            isSaved = source == MediaSource.SAVED
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Return partial results if query fails.
        }
        return items
    }

    private fun scanSafTree(treeUri: Uri, source: MediaSource, includeFiles: Boolean): List<StatusItem> {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val results = mutableListOf<StatusItem>()
        val maxDepth = if (source.recursive) 2 else 0
        querySafFolder(
            treeUri = treeUri,
            parentDocId = rootDocId,
            source = source,
            includeFiles = includeFiles,
            depth = 0,
            maxDepth = maxDepth,
            out = results
        )
        return results
    }

    private fun querySafFolder(
        treeUri: Uri,
        parentDocId: String,
        source: MediaSource,
        includeFiles: Boolean,
        depth: Int,
        maxDepth: Int,
        out: MutableList<StatusItem>,
        isEphemeral: Boolean = source.isEphemeral24h,
        skipDirNames: Set<String> = emptySet()
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )

        val childDirs = mutableListOf<String>()

        try {
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    if (idIdx < 0 || nameIdx < 0) continue
                    val docId = cursor.getString(idIdx) ?: continue
                    val displayName = cursor.getString(nameIdx) ?: continue
                    val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val lastModified = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L

                    if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val skip = skipDirNames.any { it.equals(displayName, ignoreCase = true) }
                        if (depth < maxDepth && !displayName.startsWith(".") && !skip) {
                            childDirs.add(docId)
                        }
                        continue
                    }

                    val mediaType = StatusMediaUtils.detectMediaType(displayName, mimeType, includeFiles = includeFiles)
                        ?: continue
                    val resolvedMime = StatusMediaUtils.inferMimeType(displayName, mimeType)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

                    out.add(
                        StatusItem(
                            id = "${source.name}:$docId",
                            uri = docUri,
                            displayName = displayName,
                            mimeType = resolvedMime,
                            type = mediaType,
                            lastModified = lastModified,
                            size = size,
                            source = source,
                            isSaved = source == MediaSource.SAVED,
                            isEphemeral = isEphemeral
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission may have been revoked externally.
        } catch (_: Exception) {
            // Ignore unreadable folders.
        }

        for (dirId in childDirs) {
            querySafFolder(
                treeUri = treeUri,
                parentDocId = dirId,
                source = source,
                includeFiles = includeFiles,
                depth = depth + 1,
                maxDepth = maxDepth,
                out = out,
                isEphemeral = isEphemeral,
                skipDirNames = skipDirNames
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun scanLegacyTelegramFolder(folder: TelegramFolder, includeImages: Boolean): List<StatusItem> {
        val relPaths = when (folder) {
            TelegramFolder.VIDEO -> listOf(
                "Android/data/org.telegram.messenger/files/Telegram/Telegram Video",
                "Telegram/Telegram Video"
            )
            TelegramFolder.DOCUMENTS -> listOf(
                "Android/data/org.telegram.messenger/files/Telegram/Telegram Documents",
                "Android/data/org.telegram.messenger/files/Telegram/Telegram Files",
                "Telegram/Telegram Documents"
            )
            TelegramFolder.AUDIO -> listOf(
                "Android/data/org.telegram.messenger/files/Telegram/Telegram Audio",
                "Telegram/Telegram Audio"
            )
            TelegramFolder.PUBLIC_DOWNLOADS -> listOf(
                "Download/Telegram",
                "Movies/Telegram",
                "Pictures/Telegram"
            )
            TelegramFolder.CACHE -> listOf(
                "Android/data/org.telegram.messenger/cache"
            )
            TelegramFolder.IMAGES -> listOf(
                "Android/data/org.telegram.messenger/files/Telegram/Telegram Images",
                "Telegram/Telegram Images"
            )
            TelegramFolder.CUSTOM_SAF -> emptyList()
        }
        val allowFiles = folder.isFileCentric || folder == TelegramFolder.CACHE || folder == TelegramFolder.PUBLIC_DOWNLOADS
        return scanLegacyRelPaths(relPaths, MediaSource.TELEGRAM, includeFiles = allowFiles).filter {
            includeImages || it.type != MediaType.IMAGE
        }
    }

    @Suppress("DEPRECATION")
    private fun scanLegacyPaths(source: MediaSource, includeFiles: Boolean): List<StatusItem> {
        return scanLegacyRelPaths(source.legacyRelativePaths, source, includeFiles)
    }

    @Suppress("DEPRECATION")
    private fun scanLegacyRelPaths(
        relPaths: List<String>,
        source: MediaSource,
        includeFiles: Boolean
    ): List<StatusItem> {
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        val authority = "${context.packageName}.fileprovider"
        val results = mutableListOf<StatusItem>()
        val seenPaths = HashSet<String>()

        for (relPath in relPaths) {
            val dir = File(root, relPath)
            if (!dir.exists() || !dir.isDirectory) continue

            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile || !seenPaths.add(file.absolutePath)) continue
                val mediaType = StatusMediaUtils.detectMediaType(file.name, null, includeFiles = includeFiles)
                    ?: continue
                val mimeType = StatusMediaUtils.inferMimeType(file.name, null)
                val uri = runCatching {
                    FileProvider.getUriForFile(context, authority, file)
                }.getOrNull() ?: continue

                results.add(
                    StatusItem(
                        id = "${source.name}:${file.absolutePath}",
                        uri = uri,
                        displayName = file.name,
                        mimeType = mimeType,
                        type = mediaType,
                        lastModified = file.lastModified(),
                        size = file.length(),
                        source = source,
                        filePath = file.absolutePath
                    )
                )
            }
        }
        return results
    }

    private fun loadSavedItemsInternal(): List<StatusItem> {
        val customSaveTree = preferences.getCustomSaveTreeUri()
        if (customSaveTree != null) {
            return scanSafTree(customSaveTree, MediaSource.SAVED, includeFiles = true)
        }
        val subfolder = preferences.getGallerySubfolderName()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val picturesRel = "${Environment.DIRECTORY_PICTURES}/$subfolder/"
            val moviesRel = "${Environment.DIRECTORY_MOVIES}/$subfolder/"
            val downloadsRel = "${Environment.DIRECTORY_DOWNLOADS}/$subfolder/"
            queryMediaStoreByRelativePrefixes(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaType.IMAGE, listOf("$picturesRel%"), MediaSource.SAVED) +
                queryMediaStoreByRelativePrefixes(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaType.VIDEO, listOf("$moviesRel%"), MediaSource.SAVED) +
                queryMediaStoreByRelativePrefixes(MediaStore.Downloads.EXTERNAL_CONTENT_URI, MediaType.FILE, listOf("$downloadsRel%"), MediaSource.SAVED)
        } else {
            scanLegacySavedDirs(subfolder)
        }
    }

    @Suppress("DEPRECATION")
    private fun scanLegacySavedDirs(subfolder: String): List<StatusItem> {
        val authority = "${context.packageName}.fileprovider"
        val dirs = listOf(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), subfolder) to MediaType.IMAGE,
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), subfolder) to MediaType.VIDEO,
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), subfolder) to MediaType.FILE
        )
        val results = mutableListOf<StatusItem>()
        for ((dir, expectedType) in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile) continue
                val detectedType = StatusMediaUtils.detectMediaType(file.name, null, includeFiles = true) ?: expectedType
                val mimeType = StatusMediaUtils.inferMimeType(file.name, null)
                val uri = runCatching {
                    FileProvider.getUriForFile(context, authority, file)
                }.getOrNull() ?: continue

                results.add(
                    StatusItem(
                        id = "SAVED:${file.absolutePath}",
                        uri = uri,
                        displayName = file.name,
                        mimeType = mimeType,
                        type = detectedType,
                        lastModified = file.lastModified(),
                        size = file.length(),
                        source = MediaSource.SAVED,
                        isSaved = true,
                        filePath = file.absolutePath
                    )
                )
            }
        }
        return results
    }

    private fun saveToCustomSafFolder(treeUri: Uri, item: StatusItem): Uri {
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val targetUri = DocumentsContract.createDocument(
            contentResolver,
            parentDocUri,
            item.mimeType,
            item.displayName
        ) ?: error("Could not create file in custom folder")

        try {
            contentResolver.openInputStream(item.uri)?.use { input ->
                contentResolver.openOutputStream(targetUri)?.use { output ->
                    input.copyTo(output)
                } ?: error("Could not open output stream for custom folder")
            } ?: error("Could not read source status")
            return targetUri
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(contentResolver, targetUri) }
            throw e
        }
    }

    private fun saveWithMediaStore(item: StatusItem): Uri {
        val subfolder = preferences.getGallerySubfolderName()
        val (collection, relPath) = when (item.type) {
            MediaType.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_MOVIES}/$subfolder/"
            MediaType.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_PICTURES}/$subfolder/"
            MediaType.FILE -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_DOWNLOADS}/$subfolder/"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val targetUri = contentResolver.insert(collection, values)
            ?: error("Could not create MediaStore entry for ${item.displayName}")

        try {
            contentResolver.openInputStream(item.uri)?.use { input ->
                contentResolver.openOutputStream(targetUri)?.use { output ->
                    input.copyTo(output)
                } ?: error("Could not open output stream for $targetUri")
            } ?: error("Could not open input stream for ${item.uri}")

            val doneValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            contentResolver.update(targetUri, doneValues, null, null)
            return targetUri
        } catch (e: Exception) {
            contentResolver.delete(targetUri, null, null)
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyFile(item: StatusItem): Uri {
        val subfolder = preferences.getGallerySubfolderName()
        val baseDir = when (item.type) {
            MediaType.VIDEO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            MediaType.IMAGE -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            MediaType.FILE -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }
        val targetDir = File(baseDir, subfolder).apply { mkdirs() }
        val targetFile = File(targetDir, item.displayName)

        contentResolver.openInputStream(item.uri)?.use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Could not read ${item.displayName}")

        MediaScannerConnection.scanFile(
            context,
            arrayOf(targetFile.absolutePath),
            arrayOf(item.mimeType),
            null
        )

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
    }

    companion object {
        private val WHATSAPP_SKIP_DIRS = setOf("Sent", "Private")
    }
}
