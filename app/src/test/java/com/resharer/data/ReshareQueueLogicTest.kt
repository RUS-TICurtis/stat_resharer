package com.resharer.data

import com.resharer.share.ShareHelper
import com.resharer.share.ShareTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReshareQueueLogicTest {

    @Test
    fun analyzeMultiShareTypes_singleItemAlwaysSupportsBatch() {
        val advice = ShareHelper.analyzeMultiShareTypes(
            listOf(MediaType.VIDEO),
            ShareTarget.INSTAGRAM_STORIES
        )
        assertTrue(advice.supportsBatch)
        assertNull(advice.reason)
    }

    @Test
    fun analyzeMultiShareTypes_instagramStoriesRecommendsStepByStep() {
        val advice = ShareHelper.analyzeMultiShareTypes(
            listOf(MediaType.IMAGE, MediaType.IMAGE),
            ShareTarget.INSTAGRAM_STORIES
        )
        assertFalse(advice.supportsBatch)
        assertNotNull(advice.reason)
    }

    @Test
    fun analyzeMultiShareTypes_snapchatRecommendsStepByStep() {
        val advice = ShareHelper.analyzeMultiShareTypes(
            listOf(MediaType.IMAGE, MediaType.VIDEO),
            ShareTarget.SNAPCHAT
        )
        assertFalse(advice.supportsBatch)
        assertNotNull(advice.reason)
    }

    @Test
    fun analyzeMultiShareTypes_mixedBatchOnWhatsAppAllowsBatchWithHint() {
        val advice = ShareHelper.analyzeMultiShareTypes(
            listOf(MediaType.IMAGE, MediaType.VIDEO),
            ShareTarget.WHATSAPP
        )
        assertTrue(advice.supportsBatch)
        assertNotNull(advice.reason)
    }

    @Test
    fun analyzeMultiShareTypes_sameTypeBatchOnTelegramHasNoWarning() {
        val advice = ShareHelper.analyzeMultiShareTypes(
            listOf(MediaType.IMAGE, MediaType.IMAGE),
            ShareTarget.TELEGRAM
        )
        assertTrue(advice.supportsBatch)
        assertNull(advice.reason)
    }

    @Test
    fun prependHistory_capsAtMaxAndDeduplicatesByUriAndTarget() {
        val existing = (1..20).map { i ->
            ReshareHistoryEntry(
                id = "id_$i",
                uriString = "content://media/$i",
                displayName = "file_$i.jpg",
                mimeType = "image/jpeg",
                type = MediaType.IMAGE,
                size = 100L,
                source = MediaSource.WHATSAPP,
                targetLabel = "WhatsApp",
                sharedAt = i.toLong()
            )
        }
        val newEntry = ReshareHistoryEntry(
            id = "id_new",
            uriString = "content://media/new",
            displayName = "new.jpg",
            mimeType = "image/jpeg",
            type = MediaType.IMAGE,
            size = 200L,
            source = MediaSource.SAVED,
            targetLabel = "Telegram",
            sharedAt = 999L
        )
        val duplicate = existing.first().copy(sharedAt = 1000L)

        val result = ReshareQueueUtils.prependHistory(existing, listOf(newEntry, duplicate))
        assertEquals(ReshareQueueUtils.MAX_HISTORY_ENTRIES, result.size)
        assertEquals("content://media/new", result.first().uriString)
        assertEquals(1, result.count { it.uriString == "content://media/1" && it.targetLabel == "WhatsApp" })
    }
}
