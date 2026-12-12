package com.goldai.mobile

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class BoundedResponseReaderTest {
    @Test
    fun acceptsAResponseExactlyAtTheConfiguredLimit() {
        val result = BoundedResponseReader.readUtf8(
            ByteArrayInputStream("12345".toByteArray()),
            maxBytes = 5,
            description = "test response"
        )

        assertEquals("12345", result)
    }

    @Test
    fun rejectsAResponseOneByteOverTheConfiguredLimit() {
        try {
            BoundedResponseReader.readUtf8(
                ByteArrayInputStream("123456".toByteArray()),
                maxBytes = 5,
                description = "test response"
            )
            fail("An oversized response must be rejected.")
        } catch (expected: IOException) {
            assertEquals(
                "test response exceeded the configured 5-byte limit.",
                expected.message
            )
        }
    }

    @Test
    fun readsUtf8PayloadsAcrossMultipleBufferChunks() {
        val expected = "Gold AI – XAUUSD • stability".repeat(700)
        val result = BoundedResponseReader.readUtf8(
            ByteArrayInputStream(expected.toByteArray(Charsets.UTF_8)),
            maxBytes = expected.toByteArray(Charsets.UTF_8).size,
            description = "test response"
        )

        assertEquals(expected, result)
    }

    @Test
    fun rejectsAZeroByteLimit() {
        try {
            BoundedResponseReader.readUtf8(
                ByteArrayInputStream(byteArrayOf()),
                maxBytes = 0,
                description = "test response"
            )
            fail("A zero-byte limit must be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertEquals("maxBytes must be greater than zero.", expected.message)
        }
    }
}
