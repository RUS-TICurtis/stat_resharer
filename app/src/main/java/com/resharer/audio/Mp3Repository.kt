package com.resharer.audio

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages converting videos into public `Music/Resharer/` MP3 files and querying/deleting them.
 */
class Mp3Repository(private val context: Context) {

    private val contentResolver = context.contentResolver

    suspend fun convertAndSaveToMusic(
        sourceUri: Uri,
        suggestedName: String?,
        bitrate: Mp3Bitrate,
        onProgress: (Float) -> Unit
    ): ConvertedMp3Item = withContext(Dispatchers.IO) {
        val baseName = sanitizeBaseName(suggestedName ?: resolveDisplayName(sourceUri))
        val fileName = "${baseName}.mp3"
        val tempFile = File(context.cacheDir, "mp3_tmp_${System.currentTimeMillis()}.mp3")

        try {
            VideoToMp3Converter.convertToTempFile(
                context = context,
                sourceUri = sourceUri,
                bitrate = bitrate,
                outputTempFile = tempFile,
                onProgress = onProgress
            )
            publishToMusic(tempFile, fileName)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun loadConvertedMp3s(): List<ConvertedMp3Item> = withContext(Dispatchers.IO) {
        val items = mutableListOf<ConvertedMp3Item>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATE_ADDED
            )
            val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("%$OUTPUT_SUBFOLDER%")
            val sort = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    items.add(
                        ConvertedMp3Item(
                            id = id.toString(),
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "audio.mp3",
                            sizeBytes = cursor.getLong(sizeCol),
                            durationMs = cursor.getLong(durCol),
                            dateAddedSec = cursor.getLong(dateCol)
                        )
                    )
                }
            }
        } else {
            val dir = legacyOutputDir()
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles { f -> f.isFile && f.extension.equals("mp3", ignoreCase = true) }
                    ?.sortedByDescending { it.lastModified() }
                    ?.forEach { file ->
                        items.add(
                            ConvertedMp3Item(
                                id = file.absolutePath,
                                uri = Uri.fromFile(file),
                                displayName = file.name,
                                sizeBytes = file.length(),
                                durationMs = readDurationMs(file),
                                dateAddedSec = file.lastModified() / 1000L
                            )
                        )
                    }
            }
        }
        items
    }

    suspend fun deleteMp3(item: ConvertedMp3Item): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (item.uri.scheme == "file") {
                File(item.uri.path ?: return@runCatching false).delete()
            } else {
                contentResolver.delete(item.uri, null, null) > 0
            }
        }.getOrDefault(false)
    }

    suspend fun readTags(item: ConvertedMp3Item): Id3Metadata = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = if (item.uri.scheme == "file") {
                File(item.uri.path ?: return@withContext Id3Metadata()).readBytes()
            } else {
                contentResolver.openInputStream(item.uri)?.use { it.readBytes() } ?: return@withContext Id3Metadata()
            }
            Id3TagEditor.readTags(bytes)
        }.getOrDefault(Id3Metadata(title = item.displayName.substringBeforeLast('.')))
    }

    suspend fun updateFileAndTags(
        item: ConvertedMp3Item,
        newBaseName: String,
        metadata: Id3Metadata
    ): ConvertedMp3Item = withContext(Dispatchers.IO) {
        val currentBytes = if (item.uri.scheme == "file") {
            File(item.uri.path ?: throw IllegalStateException("Invalid file path")).readBytes()
        } else {
            contentResolver.openInputStream(item.uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read MP3 file")
        }

        val updatedBytes = Id3TagEditor.writeTags(currentBytes, metadata)

        if (item.uri.scheme == "file") {
            val oldFile = File(item.uri.path ?: throw IllegalStateException("Invalid file path"))
            oldFile.writeBytes(updatedBytes)
            val desiredName = "${sanitizeBaseName(newBaseName)}.mp3"
            val targetFile = if (!oldFile.name.equals(desiredName, ignoreCase = false)) {
                val unique = resolveUniqueLegacyFile(oldFile.parentFile ?: legacyOutputDir(), desiredName)
                if (oldFile.renameTo(unique)) unique else oldFile
            } else {
                oldFile
            }
            MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf("audio/mpeg"), null)
            item.copy(
                id = targetFile.absolutePath,
                uri = Uri.fromFile(targetFile),
                displayName = targetFile.name,
                sizeBytes = targetFile.length()
            )
        } else {
            contentResolver.openOutputStream(item.uri, "wt")?.use { out ->
                out.write(updatedBytes)
            } ?: throw IllegalStateException("Unable to write MP3 file")

            val desiredName = "${sanitizeBaseName(newBaseName)}.mp3"
            val values = ContentValues().apply {
                if (metadata.title.isNotBlank()) put(MediaStore.Audio.Media.TITLE, metadata.title.trim())
                if (metadata.artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, metadata.artist.trim())
                if (metadata.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, metadata.album.trim())
            }
            val finalName = if (desiredName != item.displayName) {
                val unique = makeUniqueFileName(desiredName)
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, unique)
                unique
            } else {
                item.displayName
            }
            if (values.size() > 0) {
                runCatching { contentResolver.update(item.uri, values, null, null) }
            }
            item.copy(
                displayName = finalName,
                sizeBytes = updatedBytes.size.toLong()
            )
        }
    }

    private fun publishToMusic(tempFile: File, desiredName: String): ConvertedMp3Item {
        val durationMs = readDurationMs(tempFile)
        val sizeBytes = tempFile.length()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uniqueName = makeUniqueFileName(desiredName)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, uniqueName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$OUTPUT_SUBFOLDER")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create Music entry")

            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Unable to write to Music entry")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, doneValues, null, null)
            } catch (t: Throwable) {
                runCatching { contentResolver.delete(uri, null, null) }
                throw t
            }

            return ConvertedMp3Item(
                id = uri.lastPathSegment ?: uniqueName,
                uri = uri,
                displayName = uniqueName,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                dateAddedSec = System.currentTimeMillis() / 1000L
            )
        } else {
            val dir = legacyOutputDir()
            if (!dir.exists()) dir.mkdirs()
            val target = resolveUniqueLegacyFile(dir, desiredName)
            tempFile.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("audio/mpeg"), null)
            return ConvertedMp3Item(
                id = target.absolutePath,
                uri = Uri.fromFile(target),
                displayName = target.name,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                dateAddedSec = target.lastModified() / 1000L
            )
        }
    }

    private fun makeUniqueFileName(desiredName: String): String =
        resolveUniqueFileName(desiredName) { mediaStoreNameExists(it) }

    private fun mediaStoreNameExists(displayName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf(displayName, "%$OUTPUT_SUBFOLDER%")
        return contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            null
        )?.use { it.moveToFirst() } == true
    }

    private fun resolveUniqueLegacyFile(dir: File, desiredName: String): File {
        val name = resolveUniqueFileName(desiredName) { File(dir, it).exists() }
        return File(dir, name)
    }

    private fun resolveDisplayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx) ?: "audio"
            }
        }
        return uri.lastPathSegment ?: "audio_${System.currentTimeMillis()}"
    }

    private fun sanitizeBaseName(raw: String): String {
        val noExt = raw.substringBeforeLast('.')
        val cleaned = noExt.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").trim()
        return cleaned.ifEmpty { "converted_${System.currentTimeMillis()}" }
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun legacyOutputDir(): File {
        @Suppress("DEPRECATION")
        return File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), OUTPUT_SUBFOLDER)
    }

    companion object {
        const val OUTPUT_SUBFOLDER = "Resharer"

        internal fun resolveUniqueFileName(
            desiredName: String,
            nowMs: Long = System.currentTimeMillis(),
            exists: (String) -> Boolean
        ): String {
            if (!exists(desiredName)) return desiredName
            val base = desiredName.substringBeforeLast('.')
            for (i in 1..99) {
                val candidate = "$base ($i).mp3"
                if (!exists(candidate)) return candidate
            }
            return "${base}_${nowMs % 100000}.mp3"
        }
    }
}
