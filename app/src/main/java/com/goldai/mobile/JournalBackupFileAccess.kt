package com.goldai.mobile

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Bounded UTF-8 access through Android's document provider APIs.
 * No broad storage permission or direct filesystem path is required.
 */
internal object JournalBackupFileAccess {
    const val MAX_BACKUP_BYTES = 2_000_000

    fun readUtf8(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Android could not open the selected backup file.")
        val output = ByteArrayOutputStream()
        input.use { stream ->
            val buffer = ByteArray(8_192)
            var total = 0L
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count.toLong()
                require(total <= MAX_BACKUP_BYTES) { "The selected backup exceeds the supported 2 MB size limit." }
                output.write(buffer, 0, count)
            }
        }
        return Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(output.toByteArray()))
            .toString()
    }

    fun writeUtf8(context: Context, uri: Uri, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BACKUP_BYTES) { "The backup exceeds the supported 2 MB size limit." }
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalArgumentException("Android could not create the selected backup file.")
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
    }
}
