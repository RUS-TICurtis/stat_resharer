package com.resharer.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.resharer.audio.ConvertedMp3Item
import com.resharer.data.MediaType
import com.resharer.data.MultiShareAdvice
import com.resharer.data.StatusItem
import java.io.File

enum class ShareTarget(val label: String) {
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    INSTAGRAM_STORIES("IG Story"),
    SNAPCHAT("Snapchat"),
    SYSTEM("Share")
}

sealed interface ShareResult {
    data object Success : ShareResult
    data class AppNotInstalled(val appName: String) : ShareResult
    data class Error(val message: String) : ShareResult
}

object ShareHelper {
    private const val PKG_WHATSAPP = "com.whatsapp"
    private const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    private const val PKG_TELEGRAM = "org.telegram.messenger"
    private const val PKG_INSTAGRAM = "com.instagram.android"
    private const val PKG_SNAPCHAT = "com.snapchat.android"
    private const val ACTION_INSTAGRAM_STORY = "com.instagram.share.ADD_TO_STORY"

    fun analyzeMultiShareCompatibility(
        items: List<StatusItem>,
        target: ShareTarget
    ): MultiShareAdvice = analyzeMultiShareTypes(items.map { it.type }, target)

    internal fun analyzeMultiShareTypes(
        types: List<MediaType>,
        target: ShareTarget
    ): MultiShareAdvice {
        if (types.size <= 1) return MultiShareAdvice(supportsBatch = true)
        return when (target) {
            ShareTarget.INSTAGRAM_STORIES -> MultiShareAdvice(
                supportsBatch = false,
                reason = "Instagram Stories accepts one item at a time. Send step-by-step in queue order?"
            )
            ShareTarget.SNAPCHAT -> MultiShareAdvice(
                supportsBatch = false,
                reason = "Snapchat handles multi-media best one item at a time. Send step-by-step?"
            )
            ShareTarget.WHATSAPP, ShareTarget.TELEGRAM, ShareTarget.SYSTEM -> {
                val hasMixed = types.toSet().size > 1
                if (hasMixed) {
                    MultiShareAdvice(
                        supportsBatch = true,
                        reason = "Mixed photos, videos, or files detected. Batch send is available, or send 1-by-1 to keep exact order."
                    )
                } else {
                    MultiShareAdvice(supportsBatch = true)
                }
            }
        }
    }

    fun shareSingle(
        context: Context,
        item: StatusItem,
        target: ShareTarget,
        caption: String? = null
    ): ShareResult {
        val cleanCaption = caption?.trim()?.takeIf { it.isNotEmpty() }
        return when (target) {
            ShareTarget.WHATSAPP -> {
                val pkg = resolveWhatsAppPackage(context)
                    ?: return ShareResult.AppNotInstalled("WhatsApp")
                launchSingleSend(context, item, targetPackage = pkg, chooserTitle = null, caption = cleanCaption)
            }

            ShareTarget.TELEGRAM -> {
                if (!isPackageInstalled(context, PKG_TELEGRAM)) {
                    return ShareResult.AppNotInstalled("Telegram")
                }
                launchSingleSend(context, item, targetPackage = PKG_TELEGRAM, chooserTitle = null, caption = cleanCaption)
            }

            ShareTarget.INSTAGRAM_STORIES -> {
                if (!isPackageInstalled(context, PKG_INSTAGRAM)) {
                    return ShareResult.AppNotInstalled("Instagram")
                }
                launchInstagramStory(context, item, caption = cleanCaption)
            }

            ShareTarget.SNAPCHAT -> {
                if (!isPackageInstalled(context, PKG_SNAPCHAT)) {
                    return ShareResult.AppNotInstalled("Snapchat")
                }
                launchSingleSend(context, item, targetPackage = PKG_SNAPCHAT, chooserTitle = null, caption = cleanCaption)
            }

            ShareTarget.SYSTEM -> {
                launchSingleSend(context, item, targetPackage = null, chooserTitle = "Reshare status", caption = cleanCaption)
            }
        }
    }

    fun shareMultiple(
        context: Context,
        items: List<StatusItem>,
        target: ShareTarget,
        caption: String? = null
    ): ShareResult {
        if (items.isEmpty()) return ShareResult.Error("No items selected")
        if (items.size == 1) return shareSingle(context, items.first(), target, caption = caption)

        val cleanCaption = caption?.trim()?.takeIf { it.isNotEmpty() }
        val targetPackage = when (target) {
            ShareTarget.WHATSAPP -> resolveWhatsAppPackage(context)
                ?: return ShareResult.AppNotInstalled("WhatsApp")

            ShareTarget.TELEGRAM -> {
                if (!isPackageInstalled(context, PKG_TELEGRAM)) {
                    return ShareResult.AppNotInstalled("Telegram")
                }
                PKG_TELEGRAM
            }

            ShareTarget.INSTAGRAM_STORIES -> {
                if (!isPackageInstalled(context, PKG_INSTAGRAM)) {
                    return ShareResult.AppNotInstalled("Instagram")
                }
                PKG_INSTAGRAM
            }

            ShareTarget.SNAPCHAT -> {
                if (!isPackageInstalled(context, PKG_SNAPCHAT)) {
                    return ShareResult.AppNotInstalled("Snapchat")
                }
                PKG_SNAPCHAT
            }

            ShareTarget.SYSTEM -> null
        }

        val uris = ArrayList<Uri>(items.size)
        items.forEach { uris.add(it.uri) }

        val commonMime = resolveCommonMimeType(items)
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = commonMime
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            if (cleanCaption != null) {
                putExtra(Intent.EXTRA_TEXT, cleanCaption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = buildClipData(uris)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }

        return runCatching {
            val launchIntent = if (targetPackage == null) {
                Intent.createChooser(intent, "Reshare ${items.size} items").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                intent
            }
            context.startActivity(launchIntent)
            ShareResult.Success
        }.getOrElse { e ->
            ShareResult.Error(e.localizedMessage ?: "Unable to share selected items")
        }
    }

    fun shareAudio(
        context: Context,
        item: ConvertedMp3Item,
        target: ShareTarget = ShareTarget.SYSTEM
    ): ShareResult {
        val shareUri = resolveShareableUri(context, item.uri)
        val statusShim = StatusItem(
            id = item.id,
            uri = shareUri,
            displayName = item.displayName,
            mimeType = "audio/mpeg",
            type = com.resharer.data.MediaType.FILE,
            lastModified = item.dateAddedSec * 1000L,
            size = item.sizeBytes,
            source = com.resharer.data.MediaSource.MP3_CONVERTER
        )
        return shareSingle(context, statusShim, target)
    }

    private fun resolveShareableUri(context: Context, uri: Uri): Uri {
        if (uri.scheme == "file") {
            val path = uri.path ?: return uri
            val authority = "${context.packageName}.fileprovider"
            return runCatching {
                FileProvider.getUriForFile(context, authority, File(path))
            }.getOrDefault(uri)
        }
        return uri
    }

    fun openExternally(context: Context, item: StatusItem): ShareResult {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Open with"))
            ShareResult.Success
        }.getOrElse { e ->
            ShareResult.Error(e.localizedMessage ?: "No app available to open this file")
        }
    }

    private fun launchSingleSend(
        context: Context,
        item: StatusItem,
        targetPackage: String?,
        chooserTitle: String?,
        caption: String? = null
    ): ShareResult {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, item.uri)
            if (!caption.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(item.displayName, item.uri)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }

        return runCatching {
            val launchIntent = if (chooserTitle != null) {
                Intent.createChooser(intent, chooserTitle).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                intent
            }
            context.startActivity(launchIntent)
            ShareResult.Success
        }.getOrElse { e ->
            ShareResult.Error(e.localizedMessage ?: "Unable to launch share target")
        }
    }

    private fun launchInstagramStory(
        context: Context,
        item: StatusItem,
        caption: String? = null
    ): ShareResult {
        val storyIntent = Intent(ACTION_INSTAGRAM_STORY).apply {
            setDataAndType(item.uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage(PKG_INSTAGRAM)
        }
        return try {
            context.grantUriPermission(
                PKG_INSTAGRAM,
                item.uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            if (storyIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(storyIntent)
                ShareResult.Success
            } else {
                launchSingleSend(context, item, targetPackage = PKG_INSTAGRAM, chooserTitle = null, caption = caption)
            }
        } catch (_: Exception) {
            launchSingleSend(context, item, targetPackage = PKG_INSTAGRAM, chooserTitle = null, caption = caption)
        }
    }

    private fun resolveWhatsAppPackage(context: Context): String? {
        return when {
            isPackageInstalled(context, PKG_WHATSAPP) -> PKG_WHATSAPP
            isPackageInstalled(context, PKG_WHATSAPP_BUSINESS) -> PKG_WHATSAPP_BUSINESS
            else -> null
        }
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun resolveCommonMimeType(items: List<StatusItem>): String {
        val allImages = items.all { it.mimeType.startsWith("image/") }
        val allVideos = items.all { it.mimeType.startsWith("video/") }
        return when {
            allImages -> "image/*"
            allVideos -> "video/*"
            else -> "*/*"
        }
    }

    private fun buildClipData(uris: List<Uri>): ClipData {
        val first = uris.first()
        val clip = ClipData.newRawUri("statuses", first)
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        return clip
    }
}
