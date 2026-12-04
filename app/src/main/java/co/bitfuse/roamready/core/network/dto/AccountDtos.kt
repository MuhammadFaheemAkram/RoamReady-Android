package co.bitfuse.roamready.core.network.dto

import kotlinx.serialization.Serializable

/**
 * 7B: the account's settings on the SERVER (they drive what the server
 * does: which pushes to send). GET /settings, PATCH /settings with only the
 * fields that changed.
 */
@Serializable
data class AccountSettingsDto(
    val timeZone: String,
    /** KM or MI: how distances are SHOWN. The API always sends metres. */
    val distanceUnit: String,
    /** Push me when someone else changes a trip I share. */
    val collaboratorAlerts: Boolean,
    /** "Your trip starts tomorrow", at 18:00 in the trip's city. */
    val tripReminders: Boolean,
)

/** PUT /me/devices/{installationId}: where this installation's pushes go (7B). */
@Serializable
data class DeviceRegisterDto(
    val platform: String = "ANDROID",
    /** The FCM token; null = notifications are off on this phone. */
    val pushToken: String?,
    val appVersion: String? = null,
    val osVersion: String? = null,
    val locale: String? = null,
    val timeZone: String? = null,
)

/** GET /places/nearby: a place and how far it is from the point sent (7B). */
@Serializable
data class NearbyPlaceDto(
    val id: String,
    val cityId: String,
    val cityName: String,
    val name: String,
    val description: String,
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val latitude: Double,
    val longitude: Double,
    val distanceM: Int,
)
