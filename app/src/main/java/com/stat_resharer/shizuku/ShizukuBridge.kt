package com.stat_resharer.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    NEEDS_PERMISSION,
    GRANTED
}

data class ShizukuFileEntry(
    val absolutePath: String,
    val displayName: String,
    val lastModified: Long,
    val size: Long
)

object ShizukuBridge {
    const val PERMISSION_REQUEST_CODE = 4096
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val SHIZUKU_DOCS_URL = "https://shizuku.rikka.app/"

    @Volatile
    private var cachedService: ITelegramShizukuService? = null

    fun isShizukuInstalled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getStatus(context: Context): ShizukuStatus {
        if (!isShizukuInstalled(context)) return ShizukuStatus.NOT_INSTALLED
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuStatus.NOT_RUNNING
        val granted = runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.GRANTED else ShizukuStatus.NEEDS_PERMISSION
    }

    fun requestPermission(): Boolean {
        return runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun openShizukuAppOrGuide(context: Context) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOCS_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(webIntent) }
        }
    }

    fun buildMediaUri(context: Context, absolutePath: String): Uri {
        return Uri.Builder()
            .scheme("content")
            .authority("${context.packageName}.shizukumedia")
            .appendPath("file")
            .appendQueryParameter("path", absolutePath)
            .build()
    }

    suspend fun listTelegramMedia(context: Context): List<ShizukuFileEntry> = withContext(Dispatchers.IO) {
        if (getStatus(context) != ShizukuStatus.GRANTED) return@withContext emptyList()
        val service = getOrBindService(context) ?: return@withContext emptyList()
        val rawRows = runCatching { service.listTelegramMedia() }.getOrElse {
            cachedService = null
            return@withContext emptyList()
        }
        parseServiceRows(rawRows)
    }

    suspend fun listTelegramFolderSummaries(context: Context): Map<String, Int> = withContext(Dispatchers.IO) {
        if (getStatus(context) != ShizukuStatus.GRANTED) return@withContext emptyMap()
        val service = getOrBindService(context) ?: return@withContext emptyMap()
        val rawRows = runCatching { service.listTelegramFolderSummaries() }.getOrElse {
            cachedService = null
            return@withContext emptyMap()
        }
        parseSummaryRows(rawRows)
    }

    suspend fun listTelegramFolderItems(
        context: Context,
        folderKey: String,
        includeImages: Boolean
    ): List<ShizukuFileEntry> = withContext(Dispatchers.IO) {
        if (getStatus(context) != ShizukuStatus.GRANTED) return@withContext emptyList()
        val service = getOrBindService(context) ?: return@withContext emptyList()
        val rawRows = runCatching { service.listTelegramFolderItems(folderKey, includeImages) }.getOrElse {
            cachedService = null
            return@withContext emptyList()
        }
        parseServiceRows(rawRows)
    }

    fun parseSummaryRows(rows: List<String>): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (row in rows) {
            val parts = row.split('\t')
            if (parts.size < 2) continue
            val key = parts[0].trim()
            val count = parts[1].trim().toIntOrNull() ?: continue
            if (key.isNotEmpty()) out[key] = count
        }
        return out
    }

    fun openFileReadOnlySync(path: String): ParcelFileDescriptor? {
        val service = cachedService ?: return null
        if (!runCatching { service.asBinder().isBinderAlive }.getOrDefault(false)) {
            cachedService = null
            return null
        }
        return runCatching { service.openFileReadOnly(path) }.getOrNull()
    }

    fun parseServiceRows(rows: List<String>): List<ShizukuFileEntry> {
        return rows.mapNotNull { row ->
            val parts = row.split('\t')
            if (parts.size < 4) return@mapNotNull null
            val path = parts[0]
            val name = parts[1]
            val modified = parts[2].toLongOrNull() ?: 0L
            val size = parts[3].toLongOrNull() ?: 0L
            if (path.isBlank() || name.isBlank()) return@mapNotNull null
            ShizukuFileEntry(
                absolutePath = path,
                displayName = name,
                lastModified = modified,
                size = size
            )
        }
    }

    private suspend fun getOrBindService(context: Context): ITelegramShizukuService? {
        val existing = cachedService
        if (existing != null && runCatching { existing.asBinder().isBinderAlive }.getOrDefault(false)) {
            return existing
        }
        cachedService = null

        val deferred = CompletableDeferred<ITelegramShizukuService?>()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, TelegramShizukuUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("telegram_shizuku")
            .debuggable(false)
            .version(1)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val svc = if (binder != null && binder.pingBinder()) {
                    ITelegramShizukuService.Stub.asInterface(binder)
                } else null
                cachedService = svc
                if (!deferred.isCompleted) deferred.complete(svc)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                cachedService = null
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        return try {
            Shizuku.bindUserService(args, connection)
            withTimeoutOrNull(4_000L) { deferred.await() }
        } catch (_: Throwable) {
            null
        }
    }
}
