package co.bitfuse.roamready.core.push

import co.bitfuse.roamready.core.sync.SyncScheduler
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Firebase Cloud Messaging on the phone (7B).
 *
 * APP IN THE BACKGROUND (or closed): the server's pushes carry a
 * notification part, so ANDROID shows them itself, in the push's channel.
 * This class isn't called; the tap opens MainActivity with the data as extras.
 *
 * APP IN THE FOREGROUND: onMessageReceived gets the push; the app shows it
 * (PushNotifier) and syncs at once, so the trip on screen updates by itself.
 *
 * onNewToken: Firebase rotated the token (reinstall, data cleared, expiry).
 * It must reach the server, or the pushes go to a dead token.
 */
@AndroidEntryPoint
class RoamReadyMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: PushRegistrar
    @Inject lateinit var notifier: PushNotifier
    @Inject lateinit var syncScheduler: SyncScheduler

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        scope.launch { registrar.register(token = token, force = true) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // "Ali added Belém Tower": the trip changed on the server; fetch it now.
        if (message.data["type"] == "TRIP_ACTIVITY") syncScheduler.syncNow()
        val notification = message.notification ?: return
        notifier.show(
            title = notification.title ?: return,
            body = notification.body.orEmpty(),
            channelId = notification.channelId,
            tag = notification.tag ?: message.data["tripId"] ?: "roamready",
            data = message.data,
        )
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
