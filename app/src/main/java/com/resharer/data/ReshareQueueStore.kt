package com.resharer.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists the cross-source Reshare queue and recent reshare history (last 20 items)
 * in SharedPreferences as JSON without adding external dependencies.
 */
class ReshareQueueStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadQueue(): List<StatusItem> {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uriStr = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    val type = runCatching {
                        MediaType.valueOf(obj.optString("type", MediaType.FILE.name))
                    }.getOrDefault(MediaType.FILE)
                    val source = runCatching {
                        MediaSource.valueOf(obj.optString("source", MediaSource.SAVED.name))
                    }.getOrDefault(MediaSource.SAVED)
                    add(
                        StatusItem(
                            id = obj.optString("id", uriStr),
                            uri = Uri.parse(uriStr),
                            displayName = obj.optString("displayName", "shared_item"),
                            mimeType = obj.optString("mimeType", "*/*"),
                            type = type,
                            lastModified = obj.optLong("lastModified", 0L),
                            size = obj.optLong("size", 0L),
                            source = source,
                            filePath = obj.optString("filePath").takeIf { it.isNotBlank() },
                            isSaved = obj.optBoolean("isSaved", false),
                            isInbound = obj.optBoolean("isInbound", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveQueue(items: List<StatusItem>) {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("uri", item.uri.toString())
                    put("displayName", item.displayName)
                    put("mimeType", item.mimeType)
                    put("type", item.type.name)
                    put("lastModified", item.lastModified)
                    put("size", item.size)
                    put("source", item.source.name)
                    if (!item.filePath.isNullOrBlank()) {
                        put("filePath", item.filePath)
                    }
                    put("isSaved", item.isSaved)
                    put("isInbound", item.isInbound)
                }
            )
        }
        prefs.edit().putString(KEY_QUEUE, array.toString()).apply()
    }

    fun loadHistory(): List<ReshareHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uriStr = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    val type = runCatching {
                        MediaType.valueOf(obj.optString("type", MediaType.FILE.name))
                    }.getOrDefault(MediaType.FILE)
                    val source = runCatching {
                        MediaSource.valueOf(obj.optString("source", MediaSource.SAVED.name))
                    }.getOrDefault(MediaSource.SAVED)
                    add(
                        ReshareHistoryEntry(
                            id = obj.optString("id", uriStr),
                            uriString = uriStr,
                            displayName = obj.optString("displayName", "shared_item"),
                            mimeType = obj.optString("mimeType", "*/*"),
                            type = type,
                            size = obj.optLong("size", 0L),
                            source = source,
                            targetLabel = obj.optString("targetLabel", "Share"),
                            sharedAt = obj.optLong("sharedAt", 0L),
                            caption = obj.optString("caption", ""),
                            isInbound = obj.optBoolean("isInbound", false)
                        )
                    )
                }
            }.take(ReshareQueueUtils.MAX_HISTORY_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun saveHistory(entries: List<ReshareHistoryEntry>) {
        val array = JSONArray()
        for (entry in entries.take(ReshareQueueUtils.MAX_HISTORY_ENTRIES)) {
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("uri", entry.uriString)
                    put("displayName", entry.displayName)
                    put("mimeType", entry.mimeType)
                    put("type", entry.type.name)
                    put("size", entry.size)
                    put("source", entry.source.name)
                    put("targetLabel", entry.targetLabel)
                    put("sharedAt", entry.sharedAt)
                    put("caption", entry.caption)
                    put("isInbound", entry.isInbound)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "resharer_prefs"
        private const val KEY_QUEUE = "reshare_queue_json"
        private const val KEY_HISTORY = "reshare_history_json"
    }
}
