package com.simplify.app.data.ai

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

object AiUploads {
    const val MAX_BYTES = 4 * 1024 * 1024

    fun validateSize(size: Int) {
        if (size == 0 || size > MAX_BYTES) throw AiException("Upload must be between 1 byte and 4 MiB")
    }

    fun read(stream: InputStream): ByteArray {
        try {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size() + count > MAX_BYTES) throw AiException("Upload exceeds 4 MiB")
                output.write(buffer, 0, count)
            }
            return output.toByteArray().also { validateSize(it.size) }
        } catch (error: IOException) { throw AiException("Couldn't read file", error) }
    }

    fun imageMime(bytes: ByteArray): String {
        validateSize(bytes.size)
        if (bytes.take(8) == listOf(137, 80, 78, 71, 13, 10, 26, 10).map { it.toByte() }) return "image/png"
        if (bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte()) return "image/jpeg"
        if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP") return "image/webp"
        throw AiException("Use a PNG, JPEG or WebP screenshot")
    }
}

object AiDates {
    /** Backend receipts contain a date only; preserve it rather than replacing it with today. */
    fun receiptTime(value: String): LocalDateTime? =
        runCatching { OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.ofHours(8)).toLocalDateTime() }.getOrNull()
            ?: runCatching { LocalDate.parse(value).atStartOfDay() }.getOrNull()
}
