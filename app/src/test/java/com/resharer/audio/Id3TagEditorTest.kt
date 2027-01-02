package com.resharer.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Id3TagEditorTest {

    @Test
    fun writeAndReadTags_roundTripsMetadataAndCoverWhilePreservingAudio() {
        val fakeAudio = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 1, 2, 3, 4, 5)
        val fakeCover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 9, 8, 7)

        val meta = Id3Metadata(
            title = "Summer Vibe",
            artist = "Stat Resharer",
            album = "My Statuses",
            coverBytes = fakeCover,
            coverMimeType = "image/jpeg"
        )

        val tagged = Id3TagEditor.writeTags(fakeAudio, meta)
        assertTrue("Tagged file must start with ID3 header", tagged[0] == 'I'.code.toByte())

        val readBack = Id3TagEditor.readTags(tagged)
        assertEquals("Summer Vibe", readBack.title)
        assertEquals("Stat Resharer", readBack.artist)
        assertEquals("My Statuses", readBack.album)
        assertEquals("image/jpeg", readBack.coverMimeType)
        assertArrayEquals(fakeCover, readBack.coverBytes)

        val tagSize = Id3TagEditor.findId3v2TotalSize(tagged)
        assertArrayEquals(fakeAudio, tagged.copyOfRange(tagSize, tagged.size))
    }

    @Test
    fun writeTags_replacesPreviousId3HeaderWithoutDuplicatingAudio() {
        val fakeAudio = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00, 42, 43)
        val first = Id3TagEditor.writeTags(fakeAudio, Id3Metadata(title = "Old"))
        val second = Id3TagEditor.writeTags(first, Id3Metadata(title = "New Title", artist = "Artist"))

        val readBack = Id3TagEditor.readTags(second)
        assertEquals("New Title", readBack.title)
        assertEquals("Artist", readBack.artist)
        val tagSize = Id3TagEditor.findId3v2TotalSize(second)
        assertArrayEquals(fakeAudio, second.copyOfRange(tagSize, second.size))
    }
}
