package co.bitfuse.roamready.core.navigation

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Links that open the app at a place (7B):
 *
 *   roamready://invite/<token>    an invite link a friend shared (the
 *                                 share sheet, a chat app): "Join this trip?"
 *   push data {tripId: …}         a notification tap: open that trip
 *
 * MainActivity hands every Intent here; the app shell acts on it once
 * someone is signed in (it lives inside SessionGate), then calls consume*().
 * So a link tapped while signed out is not lost: it waits for the sign-in.
 *
 * Android analogy: a tiny event bus, like a SingleLiveEvent for deep links.
 */
object DeepLinks {
    const val EXTRA_TRIP_ID = "tripId"
    private const val INVITE_PREFIX = "roamready://invite/"

    private val invite = MutableStateFlow<String?>(null)
    private val trip = MutableStateFlow<String?>(null)

    /** An invite token waiting to be previewed, or null. */
    val inviteToken: StateFlow<String?> = invite.asStateFlow()

    /** A trip to open, or null. */
    val tripId: StateFlow<String?> = trip.asStateFlow()

    fun handle(intent: Intent?) {
        if (intent == null) return
        inviteTokenFrom(intent.dataString)?.let { invite.value = it }
        intent.data = null // a rotation re-delivers the Intent: act on it once
        intent.getStringExtra(EXTRA_TRIP_ID)?.takeIf { it.isNotBlank() }?.let {
            trip.value = it
            intent.removeExtra(EXTRA_TRIP_ID)
        }
    }

    /** A link pasted by hand ("Join with a link"): the same path as a tapped one. */
    fun openInvite(text: String): Boolean {
        val token = inviteTokenFrom(text.trim()) ?: return false
        invite.value = token
        return true
    }

    fun consumeInvite() {
        invite.value = null
    }

    fun consumeTrip() {
        trip.value = null
    }

    /** "roamready://invite/Q2x5…" -> "Q2x5…"; anything else -> null. */
    fun inviteTokenFrom(text: String?): String? {
        if (text == null || !text.startsWith(INVITE_PREFIX)) return null
        return text.removePrefix(INVITE_PREFIX).trim().trimEnd('/').takeIf { it.isNotEmpty() }
    }
}
