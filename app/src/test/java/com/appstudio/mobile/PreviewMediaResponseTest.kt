package com.appstudio.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class PreviewMediaResponseTest {
    @Test
    fun servesRequestedVideoByteRange() {
        val file = Files.createTempFile("appstudio-preview", ".mp4").toFile()
        try {
            file.writeBytes(ByteArray(10) { it.toByte() })
            val response = PreviewMediaResponse.create(file, "bytes=2-5")

            assertEquals(206, response.statusCode)
            assertEquals("video/mp4", response.mimeType)
            assertEquals("video/mp4", response.responseHeaders["Content-Type"])
            assertEquals("bytes 2-5/10", response.responseHeaders["Content-Range"])
            assertEquals("4", response.responseHeaders["Content-Length"])
            assertArrayEquals(byteArrayOf(2, 3, 4, 5), response.data.readBytes())
        } finally {
            file.delete()
        }
    }

    @Test
    fun servesEntireVideoWhenNoRangeIsRequested() {
        val file = Files.createTempFile("appstudio-preview", ".webm").toFile()
        try {
            val payload = byteArrayOf(4, 8, 15, 16, 23, 42)
            file.writeBytes(payload)
            val response = PreviewMediaResponse.create(file, null)

            assertEquals(200, response.statusCode)
            assertEquals("video/webm", response.mimeType)
            assertEquals("video/webm", response.responseHeaders["Content-Type"])
            assertEquals(payload.size.toString(), response.responseHeaders["Content-Length"])
            assertArrayEquals(payload, response.data.readBytes())
        } finally {
            file.delete()
        }
    }

    @Test
    fun servesSuffixRangesForVideoSeeking() {
        val file = Files.createTempFile("appstudio-preview", ".mp4").toFile()
        try {
            file.writeBytes(ByteArray(10) { it.toByte() })
            val response = PreviewMediaResponse.create(file, "bytes=-3")

            assertEquals(206, response.statusCode)
            assertEquals("bytes 7-9/10", response.responseHeaders["Content-Range"])
            assertArrayEquals(byteArrayOf(7, 8, 9), response.data.readBytes())
        } finally {
            file.delete()
        }
    }
}
