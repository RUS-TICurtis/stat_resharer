package com.stat_resharer.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class Mp3RepositoryTest {

    @Test
    fun resolveUniqueFileName_keepsOriginalWhenNoCollision() {
        val result = Mp3Repository.resolveUniqueFileName("song.mp3") { false }
        assertEquals("song.mp3", result)
    }

    @Test
    fun resolveUniqueFileName_appendsNumberedSuffixOnCollision() {
        val existing = setOf("song.mp3", "song (1).mp3", "song (2).mp3")
        val result = Mp3Repository.resolveUniqueFileName("song.mp3") { it in existing }
        assertEquals("song (3).mp3", result)
    }

    @Test
    fun resolveUniqueFileName_fallsBackToTimestampWhen1To99Exist() {
        val existing = HashSet<String>().apply {
            add("song.mp3")
            for (i in 1..99) add("song ($i).mp3")
        }
        val result = Mp3Repository.resolveUniqueFileName("song.mp3", nowMs = 123456L) { it in existing }
        assertEquals("song_23456.mp3", result)
    }
}
