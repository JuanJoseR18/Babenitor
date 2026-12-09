package com.uvitos.babenitor.esp32

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class HttpLimitsTest {

    private fun body(size: Int) = ByteArray(size) { (it % 251).toByte() }

    @Test
    fun readsBodiesUpToTheLimitWhole() {
        listOf(0, 1, 300, 8 * 1024, 8 * 1024 + 1, HttpLimits.MAX_JSON_BYTES).forEach { size ->
            val data = body(size)
            assertArrayEquals(data, HttpLimits.readAtMost(ByteArrayInputStream(data), HttpLimits.MAX_JSON_BYTES))
        }
    }

    @Test
    fun failsAsSoonAsTheBodyPassesTheLimit() {
        listOf(HttpLimits.MAX_JSON_BYTES + 1, HttpLimits.MAX_JSON_BYTES * 10).forEach { size ->
            assertThrows(IOException::class.java) {
                HttpLimits.readAtMost(ByteArrayInputStream(body(size)), HttpLimits.MAX_JSON_BYTES)
            }
        }
    }

    @Test
    fun aCameraFrameFitsTheImageLimit() {
        val frame = body(40_000)
        assertArrayEquals(frame, HttpLimits.readAtMost(ByteArrayInputStream(frame), HttpLimits.MAX_IMAGE_BYTES))
    }

    @Test
    fun failuresBecomeResultsButCancellationGoesThrough() {
        assertTrue(catchingFailures { throw IOException("timeout") }.isFailure)
        assertThrows(CancellationException::class.java) {
            catchingFailures { throw CancellationException("stopped") }
        }
    }
}
