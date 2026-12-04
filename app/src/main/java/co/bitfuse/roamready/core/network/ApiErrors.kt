package co.bitfuse.roamready.core.network

import co.bitfuse.roamready.core.network.dto.ApiErrorDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * Network failures as errors the UI can show (7A, from DevJourney Android).
 *
 * The ViewModels already show `throwable.message` in a snackbar or under a
 * form, so these exceptions carry a message written for the USER (the
 * server's `detail`), plus the machine-readable `code` for the code.
 */

/** The server answered with an error (4xx / 5xx), parsed from its JSON body. */
class ApiException(
    val httpStatus: Int,
    /** Stable code from the API: NOT_FOUND, RATE_LIMITED, ACCOUNT_SUSPENDED, SERVER_BUSY, ... */
    val code: String,
    message: String,
    /** Quote it in a bug report: the same id is in the server's logs. */
    val requestId: String?,
    val fieldErrors: Map<String, String> = emptyMap(),
    /** 429 RATE_LIMITED / 503 SERVER_BUSY: how many seconds to wait (`Retry-After`). */
    val retryAfterSeconds: Long? = null,
) : Exception(message)

/** No answer at all: no connection, timeout, server down. */
class NetworkException(cause: Throwable) :
    Exception("Can't reach RoamReady. Check your connection and try again.", cause)

/**
 * Wrap every API call:  `apiCall(json) { api.getFeed("everyone") }`
 *
 *   HttpException (4xx/5xx)  -> ApiException with the server's `detail`
 *   IOException (no network) -> NetworkException
 *   anything else            -> unchanged (bugs crash loudly in development)
 *
 * CancellationException isn't an IOException: coroutine cancellation always propagates.
 */
suspend fun <T> apiCall(json: Json, block: suspend () -> T): T =
    try {
        block()
    } catch (error: HttpException) {
        throw error.toApiException(json)
    } catch (error: IOException) {
        throw NetworkException(error)
    }

/**
 * For endpoints declared as Response<Unit> (204 No Content): Retrofit does
 * NOT throw on an error status there, so this turns 4xx/5xx into the same
 * HttpException (then ApiException, inside apiCall) as everywhere else.
 */
fun <T> Response<T>.orThrow(): Response<T> {
    if (!isSuccessful) throw HttpException(this)
    return this
}

fun HttpException.toApiException(json: Json): ApiException {
    val status = code()
    val body = response()?.errorBody()?.string()
    val retryAfterSeconds = response()?.headers()?.get("Retry-After")?.toLongOrNull()
    val parsed = body?.let {
        try {
            json.decodeFromString<ApiErrorDto>(it)
        } catch (notOurFormat: SerializationException) {
            null // e.g. an HTML error page from a proxy
        } catch (notOurFormat: IllegalArgumentException) {
            null
        }
    }
    if (parsed == null) {
        return ApiException(
            status,
            "HTTP_$status",
            "The server returned an error (HTTP $status).",
            requestId = null,
            retryAfterSeconds = retryAfterSeconds,
        )
    }
    val fieldErrors = mutableMapOf<String, String>()
    for (fieldError in parsed.errors.orEmpty()) {
        fieldErrors[fieldError.field ?: "request"] = fieldError.message
    }
    // "Some fields are invalid." alone isn't helpful: add the first problem.
    val message = if (parsed.code == "VALIDATION_ERROR" && fieldErrors.isNotEmpty()) {
        val first = fieldErrors.entries.first()
        "${parsed.detail} ${first.key}: ${first.value}"
    } else if (retryAfterSeconds != null && status == 429) {
        "${parsed.detail} (Try again in $retryAfterSeconds s.)"
    } else {
        parsed.detail
    }
    return ApiException(status, parsed.code, message, parsed.requestId, fieldErrors, retryAfterSeconds)
}
