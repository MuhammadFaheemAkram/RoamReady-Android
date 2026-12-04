package co.bitfuse.roamready.core.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Notification CHANNELS (7B), one per kind the server sends (the push's
 * channel_id, see the API's trip_jobs.py and reminder_jobs.py). Android 8+
 * lets the user mute each one in the system settings. A push for a channel
 * that doesn't exist lands in "Miscellaneous", so they are created at app
 * start (RoamReadyApp).
 */
object PushChannels {
    const val TRIPS = "trips" // someone else changed a trip I share
    const val REMINDERS = "reminders" // "your trip starts tomorrow"

    fun create(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(TRIPS, "Shared trip changes", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "When someone you share a trip with adds, moves or ticks a stop."
                },
                NotificationChannel(REMINDERS, "Trip reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "The evening before a trip starts."
                },
            ),
        )
    }

    /** A channel id from the server, or the default one if this app version doesn't know it. */
    fun orDefault(channelId: String?): String = if (channelId == REMINDERS) REMINDERS else TRIPS
}
