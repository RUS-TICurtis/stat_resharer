package com.stat_resharer.shizuku

import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import java.io.File
import kotlin.system.exitProcess

@Keep
class TelegramShizukuUserService : ITelegramShizukuService.Stub() {

    private val allowedBasePrefix = "/storage/emulated/0/Android/data/org.telegram.messenger/"
    private val telegramFilesRoot = "${allowedBasePrefix}files/Telegram"

    private val folderPaths: Map<String, List<String>> = mapOf(
        "VIDEO" to listOf("$telegramFilesRoot/Telegram Video"),
        "DOCUMENTS" to listOf(
            "$telegramFilesRoot/Telegram Documents",
            "$telegramFilesRoot/Telegram Files"
        ),
        "AUDIO" to listOf("$telegramFilesRoot/Telegram Audio"),
        "IMAGES" to listOf("$telegramFilesRoot/Telegram Images"),
        "CACHE" to listOf("${allowedBasePrefix}cache")
    )

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
    private val videoExtensions = setOf("mp4", "mkv", "webm", "3gp", "mov", "m4v")

    override fun destroy() {
        exitProcess(0)
    }

    override fun listTelegramMedia(): List<String> {
        return listTelegramFolderItems("VIDEO", false)
    }

    override fun listTelegramFolderSummaries(): List<String> {
        val out = ArrayList<String>(folderPaths.size)
        for ((key, paths) in folderPaths) {
            var count = 0
            val includeFiles = key in setOf("DOCUMENTS", "AUDIO", "CACHE")
            val maxDepth = if (key == "CACHE") 0 else 2
            for (path in paths) {
                val dir = File(path)
                if (!dir.exists() || !dir.isDirectory) continue
                count += countEligibleFiles(dir, 0, maxDepth, includeFiles, includeImages = key == "IMAGES")
            }
            out.add("$key\t$count")
        }
        return out
    }

    override fun listTelegramFolderItems(folderKey: String?, includeImages: Boolean): List<String> {
        val key = folderKey.orEmpty()
        val paths = folderPaths[key] ?: return emptyList()
        val includeFiles = key in setOf("DOCUMENTS", "AUDIO", "CACHE")
        val maxDepth = if (key == "CACHE") 0 else 2
        val effectiveIncludeImages = includeImages || key == "IMAGES"

        val found = ArrayList<File>()
        val seenPaths = HashSet<String>()
        for (path in paths) {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory) continue
            collectFiles(dir, 0, maxDepth, includeFiles, effectiveIncludeImages, seenPaths, found)
        }

        found.sortByDescending { it.lastModified() }
        val limit = found.size.coerceAtMost(MAX_ITEMS)
        val out = ArrayList<String>(limit)
        for (i in 0 until limit) {
            val f = found[i]
            out.add("${f.absolutePath}\t${f.name}\t${f.lastModified()}\t${f.length()}")
        }
        return out
    }

    override fun openFileReadOnly(path: String?): ParcelFileDescriptor? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return null
        if (!canonical.startsWith(allowedBasePrefix)) return null
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }.getOrNull()
    }

    private fun countEligibleFiles(
        dir: File,
        depth: Int,
        maxDepth: Int,
        includeFiles: Boolean,
        includeImages: Boolean
    ): Int {
        val children = dir.listFiles() ?: return 0
        var total = 0
        for (child in children) {
            val name = child.name
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                if (depth < maxDepth) {
                    total += countEligibleFiles(child, depth + 1, maxDepth, includeFiles, includeImages)
                }
            } else if (child.isFile && child.length() > 0L && isAllowedFile(name, includeFiles, includeImages)) {
                total++
            }
        }
        return total
    }

    private fun collectFiles(
        dir: File,
        depth: Int,
        maxDepth: Int,
        includeFiles: Boolean,
        includeImages: Boolean,
        seen: MutableSet<String>,
        out: MutableList<File>
    ) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            val name = child.name
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                if (depth < maxDepth) {
                    collectFiles(child, depth + 1, maxDepth, includeFiles, includeImages, seen, out)
                }
            } else if (child.isFile && child.length() > 0L && isAllowedFile(name, includeFiles, includeImages)) {
                if (seen.add(child.absolutePath)) {
                    out.add(child)
                }
            }
        }
    }

    private fun isAllowedFile(name: String, includeFiles: Boolean, includeImages: Boolean): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in videoExtensions) return true
        if (ext in imageExtensions) return includeImages
        return includeFiles && ext.isNotEmpty()
    }

    companion object {
        private const val MAX_ITEMS = 1200
    }
}
