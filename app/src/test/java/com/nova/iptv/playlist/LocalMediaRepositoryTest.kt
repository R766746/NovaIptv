package com.nova.iptv.playlist

import com.nova.iptv.data.local.media.LocalMediaItem
import com.nova.iptv.data.local.media.LocalMediaRepository
import com.nova.iptv.data.local.media.formatFileSize
import com.nova.iptv.data.local.media.formatMediaDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMediaRepositoryTest {

    @Test
    fun testFormatMediaDuration() {
        assertEquals("00:00", formatMediaDuration(0L))
        assertEquals("00:00", formatMediaDuration(-500L))
        assertEquals("00:45", formatMediaDuration(45_000L))
        assertEquals("02:05", formatMediaDuration(125_000L))
        assertEquals("1:01:01", formatMediaDuration(3_661_000L))
        assertEquals("2:30:15", formatMediaDuration(9_015_000L))
    }

    @Test
    fun testFormatFileSize() {
        assertEquals("0 B", formatFileSize(0L))
        assertEquals("0 B", formatFileSize(-10L))
        assertEquals("500 B", formatFileSize(500L))
        assertEquals("1.0 KB", formatFileSize(1024L))
        assertEquals("1.5 KB", formatFileSize(1536L))
        assertEquals("1.0 MB", formatFileSize(1024L * 1024L))
        assertEquals("2.5 MB", formatFileSize((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.5 GB", formatFileSize((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun testSupportedMediaExtensions() {
        assertTrue(LocalMediaRepository.isSupportedExtension("mp4"))
        assertTrue(LocalMediaRepository.isSupportedExtension("MP4"))
        assertTrue(LocalMediaRepository.isSupportedExtension("mkv"))
        assertTrue(LocalMediaRepository.isSupportedExtension("ts"))
        assertTrue(LocalMediaRepository.isSupportedExtension("mp3"))
        assertTrue(LocalMediaRepository.isSupportedExtension("flac"))
        assertTrue(LocalMediaRepository.isSupportedExtension("m3u"))
        assertTrue(LocalMediaRepository.isSupportedExtension("m3u8"))

        assertFalse(LocalMediaRepository.isSupportedExtension("apk"))
        assertFalse(LocalMediaRepository.isSupportedExtension("exe"))
        assertFalse(LocalMediaRepository.isSupportedExtension("txt"))
        assertFalse(LocalMediaRepository.isSupportedExtension("jpg"))
    }

    @Test
    fun testLocalMediaItemProperties() {
        val item = LocalMediaItem(
            id = 123L,
            uri = "content://media/external/video/media/123",
            title = "Test Movie",
            displayName = "test_movie.mp4",
            mimeType = "video/mp4",
            durationMs = 7_200_000L, // 2 hours
            sizeBytes = 1024L * 1024L * 500L, // 500 MB
            isVideo = true,
            bucketName = "Movies",
        )

        assertEquals("2:00:00", item.formattedDuration)
        assertEquals("500.0 MB", item.formattedSize)
        assertTrue(item.isVideo)
        assertEquals("Movies", item.bucketName)
    }
}
