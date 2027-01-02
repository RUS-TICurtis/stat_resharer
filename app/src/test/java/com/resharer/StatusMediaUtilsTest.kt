package com.resharer

import com.resharer.data.MediaSource
import com.resharer.data.MediaType
import com.resharer.data.SortOrder
import com.resharer.data.SourcePreferences
import com.resharer.data.StatusMediaUtils
import com.resharer.data.TelegramFolder
import com.resharer.shizuku.ShizukuBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusMediaUtilsTest {

    @Test
    fun detectMediaType_skipsHiddenAndNonMediaFiles() {
        assertNull(StatusMediaUtils.detectMediaType(".nomedia", null))
        assertNull(StatusMediaUtils.detectMediaType(".hidden.jpg", "image/jpeg"))
        assertNull(StatusMediaUtils.detectMediaType("", "image/jpeg"))
        assertNull(StatusMediaUtils.detectMediaType("notes.txt", "text/plain"))
    }

    @Test
    fun detectMediaType_detectsImagesAndVideosByMimeAndExtension() {
        assertEquals(MediaType.IMAGE, StatusMediaUtils.detectMediaType("IMG_001.jpg", null))
        assertEquals(MediaType.IMAGE, StatusMediaUtils.detectMediaType("photo.webp", "image/webp"))
        assertEquals(MediaType.VIDEO, StatusMediaUtils.detectMediaType("VID_001.mp4", null))
        assertEquals(MediaType.VIDEO, StatusMediaUtils.detectMediaType("clip", "video/mp4"))
    }

    @Test
    fun inferMimeType_fallsBackToExtensionWhenRawMimeMissingOrGeneric() {
        assertEquals("image/jpeg", StatusMediaUtils.inferMimeType("status.jpg", null))
        assertEquals("video/mp4", StatusMediaUtils.inferMimeType("status.mp4", "application/octet-stream"))
        assertEquals("image/png", StatusMediaUtils.inferMimeType("status.bin", "image/png"))
    }

    @Test
    fun mediaSources_configureExpectedPathsAndRecursion() {
        assertFalse(MediaSource.WHATSAPP.recursive)
        assertFalse(MediaSource.MP3_CONVERTER.recursive)
        assertFalse(MediaSource.MP3_CONVERTER.requiresFolderAccess)
        assertTrue(MediaSource.TELEGRAM.recursive)
        assertFalse(MediaSource.SAVED.requiresFolderAccess)
        assertTrue(MediaSource.WHATSAPP.safRelativePath.endsWith("/Media"))
        assertTrue(MediaSource.WHATSAPP.isEphemeral24h)
        assertFalse(MediaSource.MP3_CONVERTER.isEphemeral24h)
        assertFalse(MediaSource.TELEGRAM.isEphemeral24h)
        assertFalse(MediaSource.SAVED.isEphemeral24h)
    }

    @Test
    fun computeExpiry_calculates24hCountdownForUnsavedWhatsAppStatuses() {
        val now = 1_700_000_000_000L
        val tenHoursAgo = now - (10L * 60L * 60L * 1000L) - (15L * 60L * 1000L)
        val info = StatusMediaUtils.computeExpiry(MediaSource.WHATSAPP, isSaved = false, lastModifiedMs = tenHoursAgo, nowMs = now)
        assertEquals("13h", info?.compactLabel)
        assertEquals("13h 45m left", info?.detailedLabel)
        assertFalse(info!!.isUrgent)

        val urgentTime = now - (23L * 60L * 60L * 1000L) - (20L * 60L * 1000L)
        val urgentInfo = StatusMediaUtils.computeExpiry(MediaSource.WHATSAPP, isSaved = false, lastModifiedMs = urgentTime, nowMs = now)
        assertEquals("40m", urgentInfo?.compactLabel)
        assertEquals("40m left", urgentInfo?.detailedLabel)
        assertTrue(urgentInfo!!.isUrgent)

        // Saved items and non-ephemeral sources return null
        assertNull(StatusMediaUtils.computeExpiry(MediaSource.WHATSAPP, isSaved = true, lastModifiedMs = tenHoursAgo, nowMs = now))
        assertNull(StatusMediaUtils.computeExpiry(MediaSource.WHATSAPP, isSaved = false, lastModifiedMs = tenHoursAgo, nowMs = now, isEphemeral = false))
        assertNull(StatusMediaUtils.computeExpiry(MediaSource.TELEGRAM, isSaved = false, lastModifiedMs = tenHoursAgo, nowMs = now))
        assertNull(StatusMediaUtils.computeExpiry(MediaSource.SAVED, isSaved = true, lastModifiedMs = tenHoursAgo, nowMs = now))
    }

    @Test
    fun sanitizeFolderName_handlesInvalidCharactersAndBlankInput() {
        assertEquals("My_Statuses", SourcePreferences.sanitizeFolderName("  My/Statuses  "))
        assertEquals("WA_2026", SourcePreferences.sanitizeFolderName("WA:2026"))
        assertEquals(SourcePreferences.DEFAULT_GALLERY_SUBFOLDER, SourcePreferences.sanitizeFolderName("   ...  "))
    }

    @Test
    fun telegramSource_supportsModernPublicAndLegacyDataPaths() {
        assertEquals("Download/Telegram", MediaSource.TELEGRAM.safRelativePath)
        assertEquals("Android/data/org.telegram.messenger/files/Telegram", MediaSource.TELEGRAM.safLegacyDataPath)
        assertTrue(MediaSource.TELEGRAM.legacyRelativePaths.contains("Android/data/org.telegram.messenger/files/Telegram/Telegram Video"))
        assertTrue(MediaSource.TELEGRAM.legacyRelativePaths.contains("Download/Telegram"))
    }

    @Test
    fun shizukuBridge_parsesValidRowsAndSkipsMalformed() {
        val rows = listOf(
            "/storage/emulated/0/Android/data/org.telegram.messenger/files/Telegram/Telegram Video/clip.mp4\tclip.mp4\t1700000000000\t204800",
            "malformed_row",
            "\tmissing_path.jpg\t1000\t50"
        )
        val parsed = ShizukuBridge.parseServiceRows(rows)
        assertEquals(1, parsed.size)
        assertEquals("clip.mp4", parsed[0].displayName)
        assertEquals(204800L, parsed[0].size)
        assertEquals(1700000000000L, parsed[0].lastModified)
    }

    @Test
    fun fileDetectionFormattingAndTelegramDefaults_workAsExpected() {
        assertEquals(MediaType.FILE, StatusMediaUtils.detectMediaType("report.pdf", null, includeFiles = true))
        assertEquals(MediaType.FILE, StatusMediaUtils.detectMediaType("app-release.apk", null, includeFiles = true))
        assertNull(StatusMediaUtils.detectMediaType("report.pdf", null, includeFiles = false))
        assertEquals("application/pdf", StatusMediaUtils.inferMimeType("report.pdf", null))
        assertEquals("application/vnd.android.package-archive", StatusMediaUtils.inferMimeType("app.apk", null))
        assertEquals("PDF", StatusMediaUtils.fileExtensionBadge("report.pdf"))
        assertEquals("1.5 MB", StatusMediaUtils.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("512 B", StatusMediaUtils.formatFileSize(512))

        assertTrue(TelegramFolder.VIDEO in TelegramFolder.defaultVisibleSet)
        assertTrue(TelegramFolder.DOCUMENTS in TelegramFolder.defaultVisibleSet)
        assertFalse(TelegramFolder.IMAGES in TelegramFolder.defaultVisibleSet)

        val summaries = ShizukuBridge.parseSummaryRows(listOf("VIDEO\t12", "DOCUMENTS\t45", "bad"))
        assertEquals(12, summaries["VIDEO"])
        assertEquals(45, summaries["DOCUMENTS"])
    }

    @Test
    fun sortOrders_smallestNameDescAndTypeAscDesc_workAsExpected() {
        assertEquals(SortOrder.SMALLEST, SortOrder.fromName("SMALLEST"))
        assertEquals(SortOrder.NAME_DESC, SortOrder.fromName("NAME_DESC"))
        assertEquals(SortOrder.TYPE_ASC, SortOrder.fromName("TYPE_ASC"))
        assertEquals(SortOrder.TYPE_DESC, SortOrder.fromName("TYPE_DESC"))
        assertEquals(8, SortOrder.entries.size)
    }
}
