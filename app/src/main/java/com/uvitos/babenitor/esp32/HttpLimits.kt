package com.uvitos.babenitor.esp32

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.cancellation.CancellationException

/**
 * Limits on what the boards may send, so a faulty board cannot fill the app's memory.
 * Pure Kotlin so it can be unit tested.
 */
object HttpLimits {
    /** `/status` and `/info` are a few hundred bytes. */
    const val MAX_JSON_BYTES = 16 * 1024

    /** `/capture` is a 320×240 grayscale JPEG of about 10–20 KiB. */
    const val MAX_IMAGE_BYTES = 512 * 1024

    /**
     * Reads the whole stream, or throws [IOException] as soon as it passes [maxBytes].
     * A body of exactly [maxBytes] is accepted.
     */
    fun readAtMost(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return out.toByteArray()
            if (out.size() + read > maxBytes) throw IOException("response larger than $maxBytes bytes")
            out.write(buffer, 0, read)
        }
    }
}

/**
 * Like [runCatching], but lets coroutine cancellation through: stopping the
 * monitor must not count as a failed request.
 */
internal inline fun <T> catchingFailures(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
