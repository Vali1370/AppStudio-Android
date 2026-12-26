package com.appstudio.mobile

import android.webkit.WebResourceResponse
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream

/**
 * Serves project-local video files to the preview WebView with explicit media
 * headers and byte-range support for Chromium metadata reads and seeking.
 */
internal object PreviewMediaResponse {
    private data class ByteRange(val start: Long, val end: Long)

    fun create(file: File, rangeHeader: String?): WebResourceResponse {
        val length = file.length()
        val mimeType = when (file.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            else -> "application/octet-stream"
        }
        val range = parseRange(rangeHeader, length)
        val headers = linkedMapOf(
            "Content-Type" to mimeType,
            "Accept-Ranges" to "bytes",
            "Cache-Control" to "no-store",
            "Content-Disposition" to "inline",
            // Keep media requests readable when the preview document is hosted
            // by WebViewAssetLoader's appassets.androidplatform.net origin.
            "Access-Control-Allow-Origin" to "*"
        )

        if (range == null) {
            headers["Content-Length"] = length.toString()
            return WebResourceResponse(mimeType, null, 200, "OK", headers, file.inputStream())
        }

        val count = range.end - range.start + 1
        headers["Content-Length"] = count.toString()
        headers["Content-Range"] = "bytes ${range.start}-${range.end}/$length"
        val stream = FileInputStream(file).apply { channel.position(range.start) }
        return WebResourceResponse(
            mimeType,
            null,
            206,
            "Partial Content",
            headers,
            LimitedInputStream(stream, count)
        )
    }

    private fun parseRange(header: String?, totalLength: Long): ByteRange? {
        if (header.isNullOrBlank() || totalLength <= 0L) return null
        val match = Regex("^bytes=(\\d*)-(\\d*)$").matchEntire(header.trim()) ?: return null
        val first = match.groupValues[1]
        val last = match.groupValues[2]
        return try {
            val start: Long
            val end: Long
            if (first.isBlank()) {
                val suffixLength = last.toLong()
                if (suffixLength <= 0L) return null
                start = (totalLength - suffixLength).coerceAtLeast(0L)
                end = totalLength - 1L
            } else {
                start = first.toLong()
                end = if (last.isBlank()) totalLength - 1L else last.toLong().coerceAtMost(totalLength - 1L)
            }
            if (start < 0L || start >= totalLength || end < start) null else ByteRange(start, end)
        } catch (_: NumberFormatException) {
            null
        }
    }

    private class LimitedInputStream(input: InputStream, limit: Long) : FilterInputStream(input) {
        private var remaining = limit

        override fun read(): Int {
            if (remaining <= 0L) return -1
            val value = super.read()
            if (value >= 0) remaining--
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining <= 0L) return -1
            val allowed = minOf(length.toLong(), remaining).toInt()
            val count = super.read(buffer, offset, allowed)
            if (count > 0) remaining -= count.toLong()
            return count
        }
    }
}
