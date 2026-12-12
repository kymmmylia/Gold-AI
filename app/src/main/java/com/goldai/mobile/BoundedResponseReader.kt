package com.goldai.mobile

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * Reads a UTF-8 HTTP response with a strict byte ceiling.
 *
 * The caller owns and closes the stream. The reader consumes at most
 * maxBytes + 1 bytes, so an oversized payload is rejected without buffering
 * the entire response in memory.
 */
internal object BoundedResponseReader {
    const val MAX_MARKET_DATA_BYTES = 2 * 1024 * 1024
    const val MAX_CALENDAR_BYTES = 1 * 1024 * 1024
    const val MAX_ERROR_BODY_BYTES = 16 * 1024

    fun readUtf8(input: InputStream, maxBytes: Int, description: String): String {
        require(maxBytes > 0) { "maxBytes must be greater than zero." }
        require(description.isNotBlank()) { "description must not be blank." }

        val output = ByteArrayOutputStream(minOf(maxBytes, 8 * 1024))
        val buffer = ByteArray(8 * 1024)
        var totalBytes = 0

        while (true) {
            val remainingWithOverflowCheck = maxBytes.toLong() - totalBytes.toLong() + 1L
            val requestedBytes = minOf(buffer.size.toLong(), remainingWithOverflowCheck).toInt()
            val count = input.read(buffer, 0, requestedBytes)
            if (count < 0) break
            if (count == 0) continue

            totalBytes += count
            if (totalBytes > maxBytes) {
                throw IOException("$description exceeded the configured $maxBytes-byte limit.")
            }
            output.write(buffer, 0, count)
        }

        return String(output.toByteArray(), Charsets.UTF_8)
    }
}
