package co.bitfuse.roamready.core.network.dto

import kotlinx.serialization.Serializable

/**
 * The API's ONE error shape, for every 4xx/5xx (from Momentum):
 *   {"detail": "...", "code": "NOT_FOUND", "requestId": "5f2c...",
 *    "errors": [{"field": "name", "location": "body", "message": "..."}]}
 */
@Serializable
data class ApiErrorDto(
    val detail: String,
    val code: String,
    val requestId: String? = null,
    val errors: List<FieldErrorDto>? = null,
)

@Serializable
data class FieldErrorDto(
    val field: String? = null,
    val location: String? = null,
    val message: String,
)
