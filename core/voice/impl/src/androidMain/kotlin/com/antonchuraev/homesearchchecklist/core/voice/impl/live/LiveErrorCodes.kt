package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveErrorCode
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PermissionMissingException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServiceDisabledException
import java.io.IOException

/**
 * [LiveErrorCode] of a Live connect or session failure (port of AiTeacher `data/voice/LiveErrorCodes.kt`). firebase-ai
 * 18.2.0 does not wrap the WebSocket handshake into typed errors: a refused upgrade is Ktor's "expected status code 101
 * but was <status>", a refusal after the upgrade is `ServiceConnectionHandshakeFailedException` with the server's close
 * reason in the message. So the cause chain is read by type first, then by the status and the close reason.
 */
internal fun liveErrorCode(error: Throwable): String {
    val chain = generateSequence(error) { cause -> cause.cause?.takeIf { it !== cause } }.take(MAX_CHAIN).toList()
    val text = chain.joinToString(" | ") { it.message.orEmpty() }
    val status = HANDSHAKE_STATUS.find(text)?.groupValues?.get(1)?.toIntOrNull()
    return when {
        chain.any { it is PermissionMissingException || it is SecurityException } -> LiveErrorCode.PERMISSION
        APP_CHECK_REASON.containsMatchIn(text) -> LiveErrorCode.APP_CHECK
        // UNVERIFIED: the AI Logic proxy answers an App Check / Auth token it rejects with 401.
        status == HTTP_UNAUTHORIZED -> LiveErrorCode.APP_CHECK
        // IAM refused the model call: before the generic PERMISSION_DENIED of an API that is off.
        IAM_DENIED_REASON.containsMatchIn(text) -> LiveErrorCode.PERMISSION_DENIED
        chain.any { it is ServiceDisabledException || it is APINotConfiguredException || it is InvalidAPIKeyException } ->
            LiveErrorCode.FORBIDDEN
        status == HTTP_FORBIDDEN || status == HTTP_NOT_FOUND || FORBIDDEN_REASON.containsMatchIn(text) ->
            LiveErrorCode.FORBIDDEN
        chain.any { it is QuotaExceededException } || status == HTTP_TOO_MANY -> LiveErrorCode.UNKNOWN
        chain.any { it is IOException || it is RequestTimeoutException } -> LiveErrorCode.NETWORK
        else -> LiveErrorCode.UNKNOWN
    }
}

private const val MAX_CHAIN = 8
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_TOO_MANY = 429

private val HANDSHAKE_STATUS = Regex("""status code 101 but was (\d{3})""")
private val APP_CHECK_REASON = Regex("""app ?check""", RegexOption.IGNORE_CASE)

/** `Permission 'aiplatform.endpoints.predict' denied on resource '...'` — the server's IAM wording. */
private val IAM_DENIED_REASON = Regex("""Permission '[^']+' denied""", RegexOption.IGNORE_CASE)
private val FORBIDDEN_REASON = Regex(
    """PERMISSION_DENIED|SERVICE_DISABLED|BILLING|has not been used|is disabled|not found|NOT_FOUND""",
    RegexOption.IGNORE_CASE,
)
