package com.muzix.app.extractor

import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import java.io.IOException

/** Why extraction failed, so the UI can show the right message and decide whether to retry. */
enum class ExtractionErrorKind { BOT_CHECK, AGE_GATE, UNAVAILABLE, NETWORK, UNKNOWN }

class ExtractionException(
    val kind: ExtractionErrorKind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

private val HTTP_STATUS = Regex("""(?:^|\s)(\d{3})\s*-\s""")
private val AGE_GATE_TEXT = Regex(
    "age[- ]restrict|confirm your age|age verification|inappropriate for some users",
)
private val UNAVAILABLE_TEXT = Regex(
    "unavailable|removed|does not exist|private video|blocked it in your country" +
        "|not available in your country|terminated",
)
private val NETWORK_TEXT = Regex("timeout|timed out|socket|connect|network|unreachable|unknown host")

private val UNAVAILABLE_EXCEPTIONS = listOf(
    ContentNotAvailableException::class.java,
    PrivateContentException::class.java,
    GeographicRestrictionException::class.java,
    UnsupportedContentInCountryException::class.java,
    PaidContentException::class.java,
    AccountTerminatedException::class.java,
)

/**
 * Maps an extraction failure onto an [ExtractionErrorKind].
 *
 * NewPipe's `HttpResponseException` carries no status accessor, only a message shaped like
 * `Error in HTTP Response for <url>\n\t<code> - <reason>`, so the HTTP code is read from the
 * message text of the whole cause chain.
 */
fun classifyExtractionError(error: Throwable): ExtractionErrorKind {
    val chain = generateSequence(error) { it.cause }.take(8).toList()
    val text = chain.joinToString(" ") { it.message.orEmpty() }.lowercase()
    val httpStatus = HTTP_STATUS.find(text)?.groupValues?.get(1)?.toIntOrNull()

    if (chain.any { it is SignInConfirmNotBotException || it is ReCaptchaException }) {
        return ExtractionErrorKind.BOT_CHECK
    }
    if (httpStatus == 429 || "not a bot" in text || "sign in to confirm" in text) {
        return ExtractionErrorKind.BOT_CHECK
    }

    if (chain.any { it is AgeRestrictedContentException } || AGE_GATE_TEXT.containsMatchIn(text)) {
        return ExtractionErrorKind.AGE_GATE
    }

    if (chain.any { cause -> UNAVAILABLE_EXCEPTIONS.any { it.isInstance(cause) } }) {
        return ExtractionErrorKind.UNAVAILABLE
    }
    if (httpStatus == 404 || httpStatus == 410 || httpStatus == 451 ||
        UNAVAILABLE_TEXT.containsMatchIn(text)
    ) {
        return ExtractionErrorKind.UNAVAILABLE
    }

    if (chain.any { it is IOException } || NETWORK_TEXT.containsMatchIn(text)) {
        return ExtractionErrorKind.NETWORK
    }

    return ExtractionErrorKind.UNKNOWN
}

fun Throwable.toExtractionException(): ExtractionException {
    val kind = classifyExtractionError(this)
    return ExtractionException(kind, message ?: kind.name, this)
}
