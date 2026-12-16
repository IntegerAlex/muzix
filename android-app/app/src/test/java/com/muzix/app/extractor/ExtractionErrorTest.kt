package com.muzix.app.extractor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.HttpResponseException
import java.io.IOException
import java.net.SocketTimeoutException

class ExtractionErrorTest {

    private fun httpError(code: Int, reason: String = "Error") = HttpResponseException(
        Response(code, reason, emptyMap(), "", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
    )

    @Test
    fun `http 429 is a bot check`() {
        assertEquals(ExtractionErrorKind.BOT_CHECK, classifyExtractionError(httpError(429, "Too Many Requests")))
    }

    @Test
    fun `bot message is a bot check`() {
        val error = RuntimeException("Sign in to confirm you're not a bot. This helps protect our community.")

        assertEquals(ExtractionErrorKind.BOT_CHECK, classifyExtractionError(error))
    }

    @Test
    fun `age restriction is an age gate`() {
        val error = RuntimeException("This video is age-restricted and cannot be played.")

        assertEquals(ExtractionErrorKind.AGE_GATE, classifyExtractionError(error))
    }

    @Test
    fun `unavailable message is unavailable`() {
        val error = RuntimeException("This video is unavailable")

        assertEquals(ExtractionErrorKind.UNAVAILABLE, classifyExtractionError(error))
    }

    @Test
    fun `http 404 is unavailable`() {
        assertEquals(ExtractionErrorKind.UNAVAILABLE, classifyExtractionError(httpError(404, "Not Found")))
    }

    @Test
    fun `private video is unavailable`() {
        val error = RuntimeException("Private video. Sign in if you've been granted access.")

        assertEquals(ExtractionErrorKind.UNAVAILABLE, classifyExtractionError(error))
    }

    @Test
    fun `socket timeout is a network error`() {
        assertEquals(
            ExtractionErrorKind.NETWORK,
            classifyExtractionError(SocketTimeoutException("timeout")),
        )
    }

    @Test
    fun `io failure wrapped in another exception is a network error`() {
        val error = RuntimeException("extraction failed", IOException("connection reset"))

        assertEquals(ExtractionErrorKind.NETWORK, classifyExtractionError(error))
    }

    @Test
    fun `unknown failure is unknown`() {
        assertEquals(
            ExtractionErrorKind.UNKNOWN,
            classifyExtractionError(IllegalStateException("something odd happened")),
        )
    }

    @Test
    fun `server error without a known message is unknown`() {
        assertEquals(ExtractionErrorKind.UNKNOWN, classifyExtractionError(httpError(500, "Internal Server Error")))
    }

    @Test
    fun `toExtractionException keeps the kind and the cause`() {
        val cause = IOException("timeout")

        val wrapped = cause.toExtractionException()

        assertEquals(ExtractionErrorKind.NETWORK, wrapped.kind)
        assertSame(cause, wrapped.cause)
    }
}
