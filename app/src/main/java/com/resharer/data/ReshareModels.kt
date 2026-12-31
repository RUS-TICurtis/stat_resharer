package com.resharer.data

import android.net.Uri
import com.resharer.share.ShareTarget

data class ReshareHistoryEntry(
    val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val type: MediaType,
    val size: Long,
    val source: MediaSource,
    val targetLabel: String,
    val sharedAt: Long,
    val caption: String = "",
    val isInbound: Boolean = false
) {
    fun toStatusItem(): StatusItem = StatusItem(
        id = id,
        uri = Uri.parse(uriString),
        displayName = displayName,
        mimeType = mimeType,
        type = type,
        lastModified = sharedAt,
        size = size,
        source = source,
        isInbound = isInbound
    )
}

data class StepByStepShareState(
    val target: ShareTarget,
    val items: List<StatusItem>,
    val currentIndex: Int = 0,
    val caption: String = ""
) {
    val currentItem: StatusItem?
        get() = items.getOrNull(currentIndex)

    val isLastItem: Boolean
        get() = currentIndex >= items.lastIndex

    val progressLabel: String
        get() = "${(currentIndex + 1).coerceAtMost(items.size)} of ${items.size}"
}

data class MultiShareAdvice(
    val supportsBatch: Boolean,
    val reason: String? = null
)

object ReshareQueueUtils {
    const val MAX_HISTORY_ENTRIES = 20

    fun moveItem(items: List<StatusItem>, fromIndex: Int, toIndex: Int): List<StatusItem> {
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) {
            return items
        }
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    fun appendUnique(existing: List<StatusItem>, additions: List<StatusItem>): List<StatusItem> {
        if (additions.isEmpty()) return existing
        val seenUris = existing.mapTo(HashSet()) { it.uri.toString() }
        val result = existing.toMutableList()
        for (item in additions) {
            val key = item.uri.toString()
            if (seenUris.add(key)) {
                result.add(item)
            }
        }
        return result
    }

    fun prependHistory(
        existing: List<ReshareHistoryEntry>,
        newEntries: List<ReshareHistoryEntry>,
        maxEntries: Int = MAX_HISTORY_ENTRIES
    ): List<ReshareHistoryEntry> {
        if (newEntries.isEmpty()) return existing
        val combined = newEntries + existing
        val deduped = ArrayList<ReshareHistoryEntry>(maxEntries)
        val seenKeys = HashSet<String>()
        for (entry in combined) {
            val key = "${entry.uriString}|${entry.targetLabel}"
            if (seenKeys.add(key)) {
                deduped.add(entry)
                if (deduped.size >= maxEntries) break
            }
        }
        return deduped
    }
}
